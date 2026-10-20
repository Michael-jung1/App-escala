package com.aistudio.escala.sync

import android.content.Context
import android.util.Log
import com.aistudio.escala.data.DatabaseHelper
import com.aistudio.escala.data.ImportResult
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Gerenciador da Etapa 1 de sincronização entre o SQLite local criptografado (SQLCipher)
 * e a nuvem via Cloud Firestore com autenticação e App Check.
 *
 * - Leitores: autenticação anônima silenciosa (FirebaseAuth.signInAnonymously()) + App Check.
 * - Coordenadores: publicam após revisão. Escrita permitida no Firestore via verificação de UID em
 *   'coordenadores_autorizados/{uid}', sem trafegar nem expor a chave de acesso do dispositivo.
 * - Conflito: 'a última publicação vence' baseado no campo 'versao' (timestamp Unix milissegundos).
 */
class FirebaseSyncManager(
    private val context: Context,
    private val dbHelper: DatabaseHelper = DatabaseHelper.getInstance(context),
    private val auth: FirebaseAuth = run {
        try { com.google.firebase.FirebaseApp.initializeApp(context) } catch (_: Exception) {}
        FirebaseAuth.getInstance()
    },
    private val firestore: FirebaseFirestore = run {
        try { com.google.firebase.FirebaseApp.initializeApp(context) } catch (_: Exception) {}
        FirebaseFirestore.getInstance()
    }
) {

    companion object {
        private const val TAG = "FirebaseSyncManager"
        const val COLECAO_PERIODOS = "periodos"
        const val COLECAO_COORDENADORES = "coordenadores_autorizados"

        @Volatile
        private var INSTANCE: FirebaseSyncManager? = null

        fun getInstance(context: Context): FirebaseSyncManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: FirebaseSyncManager(context.applicationContext).also { INSTANCE = it }
            }
        }
    }

    /**
     * Garante que o usuário possua uma sessão ativa no Firebase Auth.
     * Caso não esteja autenticado, autentica de forma anônima silenciosa para leitura via App Check.
     */
    suspend fun garantirAutenticacao(): FirebaseUser? = withContext(Dispatchers.IO) {
        try {
            val userAtual = auth.currentUser
            if (userAtual != null) {
                return@withContext userAtual
            }
            Log.d(TAG, "Iniciando autenticação anônima para leitura no Firestore...")
            val result = auth.signInAnonymously().await()
            val user = result.user
            Log.d(TAG, "Autenticação anônima concluída com sucesso. UID: ${user?.uid}")
            user
        } catch (e: Exception) {
            Log.w(TAG, "Falha na autenticação do Firebase (leitura anônima): ${e.message}", e)
            null
        }
    }

    /**
     * Publica um período do banco local SQLite para a coleção 'periodos' do Firestore.
     * Document ID: "${igrejaId}_${yyyy-MM}".
     */
    suspend fun publicarPeriodo(
        igrejaId: Long,
        referencia: String
    ): SyncResult = withContext(Dispatchers.IO) {
        val user = garantirAutenticacao()
            ?: return@withContext SyncResult.Error("Não foi possível autenticar no Firebase para publicar.")

        try {
            val timestampVersao = System.currentTimeMillis()
            val periodoParaSubir = dbHelper.obterPeriodoParaPublicacao(
                igrejaId = igrejaId,
                referencia = referencia,
                novoTimestampVersao = timestampVersao,
                publicadoPorUid = user.uid
            ) ?: return@withContext SyncResult.Error("Período local não encontrado para a igreja $igrejaId ($referencia).")

            val docId = periodoParaSubir.id
            Log.d(TAG, "Publicando período $docId (versao $timestampVersao) no Firestore...")

            val docRef = firestore.collection(COLECAO_PERIODOS).document(docId)

            // Grava documento com 'a última publicação vence'
            docRef.set(periodoParaSubir, SetOptions.merge()).await()

            // Atualiza versão no SQLite local
            dbHelper.atualizarVersaoSyncPeriodo(igrejaId, referencia, timestampVersao)

            Log.d(TAG, "Período $docId publicado com sucesso no Firestore.")
            SyncResult.Success(
                mensagem = "Escala de '${periodoParaSubir.referencia}' publicada com sucesso na nuvem!",
                periodosProcessados = 1
            )
        } catch (e: Exception) {
            Log.e(TAG, "Erro ao publicar período no Firestore", e)
            SyncResult.Error(
                mensagem = "Falha ao publicar escala no Firestore: ${e.localizedMessage ?: e.message}",
                causa = e
            )
        }
    }

    /**
     * Baixa períodos novos ou atualizados do Firestore e salva no SQLite local (cache offline).
     * Se [igrejaIdFiltro] for fornecido, restringe o download aos períodos dessa igreja.
     */
    suspend fun baixarPeriodosNovos(
        igrejaIdFiltro: Long? = null
    ): SyncResult = withContext(Dispatchers.IO) {
        garantirAutenticacao()

        try {
            Log.d(TAG, "Buscando períodos sincronizados no Firestore...")
            val query = if (igrejaIdFiltro != null && igrejaIdFiltro > 0) {
                firestore.collection(COLECAO_PERIODOS).whereEqualTo("igrejaId", igrejaIdFiltro)
            } else {
                firestore.collection(COLECAO_PERIODOS)
            }

            val snapshot = query.get().await()
            if (snapshot.isEmpty) {
                Log.d(TAG, "Nenhum período disponível no Firestore.")
                return@withContext SyncResult.Ignorado("Nenhum período encontrado na nuvem.")
            }

            var atualizados = 0
            for (doc in snapshot.documents) {
                val periodoRemoto = doc.toObject(PeriodoSync::class.java) ?: continue

                // Compara versões: se a versão da nuvem for maior que a local, atualiza o SQLite
                val versaoLocal = dbHelper.obterVersaoLocalPeriodo(periodoRemoto.igrejaId, periodoRemoto.referencia)
                if (periodoRemoto.versao > versaoLocal) {
                    Log.d(TAG, "Atualizando período local ${doc.id}: versaoLocal=$versaoLocal < versaoRemota=${periodoRemoto.versao}")
                    val importResult = dbHelper.gravarPeriodoSincronizado(periodoRemoto)
                    if (importResult is ImportResult.Success) {
                        atualizados++
                    } else if (importResult is ImportResult.Error) {
                        Log.e(TAG, "Erro ao gravar período ${doc.id} no SQLite local: ${importResult.message}")
                    }
                } else {
                    Log.d(TAG, "Período ${doc.id} já está atualizado no SQLite local (versão $versaoLocal).")
                }
            }

            if (atualizados > 0) {
                SyncResult.Success(
                    mensagem = "$atualizados período(s) atualizado(s) a partir da nuvem.",
                    periodosProcessados = atualizados
                )
            } else {
                SyncResult.Ignorado("Todas as escalas locais já estão atualizadas com a nuvem.")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Erro ao baixar períodos do Firestore", e)
            SyncResult.Error(
                mensagem = "Não foi possível sincronizar com a nuvem no momento: ${e.localizedMessage ?: e.message}",
                causa = e
            )
        }
    }
}
