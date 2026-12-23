package com.aistudio.escala.sync

import com.aistudio.escala.data.ParsedEscala
import com.aistudio.escala.data.ParsedEscalacao
import com.aistudio.escala.data.ParsedIgreja
import com.aistudio.escala.data.ParsedPosto
import com.aistudio.escala.util.DateUtils
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

/**
 * Representa uma escalação individual no documento sincronizado do Firestore.
 */
@IgnoreExtraProperties
data class EscalacaoSync(
    val data: String = "",
    val pessoa: String = ""
)

/**
 * Representa um posto de serviço e suas escalações no documento sincronizado do Firestore.
 */
@IgnoreExtraProperties
data class PostoSync(
    val funcao: String = "",
    val horario: String = "",
    val ordem: Int = 0,
    val escalacoes: List<EscalacaoSync> = emptyList()
)

/**
 * Modelo de dados unificado do período para sincronização na coleção 'periodos'.
 * Document ID no formato: "${igrejaId}_${yyyy-MM}" (ex: "1_2026-10").
 */
@IgnoreExtraProperties
data class PeriodoSync(
    @DocumentId
    val id: String = "",
    val igrejaId: Long = 0L,
    val igrejaNome: String = "",
    val referencia: String = "",
    val mesAno: String = "",
    val titulo: String? = null,
    val coordenadores: String? = null,
    val arquivoOrigem: String? = null,
    val versao: Long = 0L,
    val publicadoPorUid: String = "",
    @ServerTimestamp
    val publicadoEm: Timestamp? = null,
    val postos: List<PostoSync> = emptyList()
) {
    companion object {
        /**
         * Gera o ID padrão do documento: "${igrejaId}_${yyyy-MM}"
         */
        fun gerarDocumentId(igrejaId: Long, mesAno: String): String {
            return "${igrejaId}_$mesAno"
        }

        /**
         * Extrai "yyyy-MM" a partir da string de referência (ex: "Setembro de 2026" -> "2026-09").
         */
        fun formatarMesAno(referencia: String): String {
            val mesAno = DateUtils.extrairMesAno(referencia)
            return if (mesAno != null) {
                val (mes, ano) = mesAno
                "%04d-%02d".format(ano, mes)
            } else {
                referencia.replace(" ", "_")
            }
        }
    }

    /**
     * Converte o documento do Firestore para o modelo [ParsedEscala] reconhecido pelo DatabaseHelper.
     */
    fun toParsedEscala(): ParsedEscala {
        val parsedPostos = postos.sortedBy { it.ordem }.map { p ->
            ParsedPosto(
                funcao = p.funcao,
                horario = p.horario,
                escalacoes = p.escalacoes.map { e ->
                    ParsedEscalacao(
                        data = e.data,
                        pessoa = e.pessoa
                    )
                }
            )
        }

        val todasDatas = postos.flatMap { it.escalacoes.map { e -> e.data } }.distinct()

        val parsedIgreja = ParsedIgreja(
            nome = igrejaNome,
            titulo = titulo,
            coordenadores = coordenadores,
            datas = todasDatas,
            postos = parsedPostos
        )

        return ParsedEscala(
            periodo = referencia,
            arquivoOrigem = arquivoOrigem ?: "firestore_sync_$id",
            igrejas = listOf(parsedIgreja),
            avisos = emptyList()
        )
    }
}

sealed class SyncResult {
    data class Success(val mensagem: String, val periodosProcessados: Int = 1) : SyncResult()
    data class Ignorado(val motivo: String) : SyncResult()
    data class Error(val mensagem: String, val causa: Throwable? = null) : SyncResult()
}
