package com.aistudio.escala.data

import android.content.ContentValues
import android.content.Context
import android.util.Log
import com.aistudio.escala.sync.EscalacaoSync
import com.aistudio.escala.sync.PeriodoSync
import com.aistudio.escala.sync.PostoSync
import com.aistudio.escala.util.DateUtils
import com.aistudio.escala.util.SearchUtils
import com.aistudio.escala.util.SecurityUtils
import net.zetetic.database.sqlcipher.SQLiteDatabase
import net.zetetic.database.sqlcipher.SQLiteOpenHelper
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.nio.charset.StandardCharsets

class DatabaseHelper(private val context: Context) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    companion object {
        private const val TAG = "DatabaseHelper"
        const val DB_NAME = "escala.db"
        const val DB_VERSION = 4

        @Volatile
        private var INSTANCE: DatabaseHelper? = null

        const val MAX_NOME_LENGTH = 100
        const val MAX_FUNCAO_LENGTH = 80
        const val MAX_IGREJA_LENGTH = 120
        const val MAX_DATA_LENGTH = 50
        const val MAX_PERIODO_LENGTH = 60
        const val MAX_CHAVE_LENGTH = 64

        fun sanitizeInput(input: String?, maxLength: Int): String {
            if (input == null) return ""
            val limpo = input.replace(Regex("[\\p{Cntrl}&&[^\r\n\t]]"), "").trim()
            return if (limpo.length > maxLength) limpo.substring(0, maxLength).trim() else limpo
        }

        fun escapeSqliteLike(input: String): String {
            return input
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_")
        }

        fun isPlaintextDatabase(file: File): Boolean {
            if (!file.exists() || file.length() < 16) return false
            return try {
                file.inputStream().use { input ->
                    val header = ByteArray(16)
                    val bytesRead = input.read(header)
                    if (bytesRead == 16) {
                        val headerStr = String(header, StandardCharsets.US_ASCII)
                        headerStr.startsWith("SQLite format 3")
                    } else {
                        false
                    }
                }
            } catch (e: Exception) {
                false
            }
        }

        fun getInstance(context: Context): DatabaseHelper {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: DatabaseHelper(context.applicationContext).also { INSTANCE = it }
            }
        }

        fun agoraISO(): String {
            return LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
        }

        fun formatarDataServicoNativo(isoDateStr: String): String {
            val localDate = try {
                LocalDate.parse(isoDateStr.trim(), DateTimeFormatter.ISO_LOCAL_DATE)
            } catch (e: Exception) {
                return isoDateStr.trim()
            }
            val nomeDiaSemana = when (localDate.dayOfWeek.value) {
                1 -> "Segunda"
                2 -> "Terça"
                3 -> "Quarta"
                4 -> "Quinta"
                5 -> "Sexta"
                6 -> "Sábado"
                7 -> "Domingo"
                else -> ""
            }
            return "%s %02d".format(Locale.ROOT, nomeDiaSemana, localDate.dayOfMonth)
        }
    }

    val passphrase: String
        get() = SecurityUtils.getDatabasePassphrase(context)

    // SQLCipher 4.6+: não existe mais getWritableDatabase(String password).
    // Usamos openOrCreateDatabase diretamente com a senha.
    // Sobrescreve as propriedades da classe base SQLiteOpenHelper.
    override val writableDatabase: SQLiteDatabase
        get() = SQLiteDatabase.openOrCreateDatabase(
            context.getDatabasePath(DB_NAME).absolutePath,
            passphrase,
            null,
            null
        )

    override val readableDatabase: SQLiteDatabase
        get() = SQLiteDatabase.openOrCreateDatabase(
            context.getDatabasePath(DB_NAME).absolutePath,
            passphrase,
            null,
            null
        )

    init {
        try {
            System.loadLibrary("sqlcipher")
        } catch (e: Throwable) {
            Log.e(TAG, "Falha ao carregar biblioteca nativa do SQLCipher", e)
        }
        ensureEncryptedDatabase()
    }

    private fun ensureEncryptedDatabase() {
        val dbFile = context.getDatabasePath(DB_NAME)
        dbFile.parentFile?.mkdirs()

        val tempPlainFile = File(context.cacheDir, "temp_escala_plain.db")
        try {
            if (!dbFile.exists()) {
                Log.d(TAG, "Primeira execução: copiando escala.db de assets e criptografando com SQLCipher...")
                context.assets.open(DB_NAME).use { input ->
                    FileOutputStream(tempPlainFile).use { output ->
                        input.copyTo(output)
                    }
                }
                encryptPlaintextDatabase(tempPlainFile, dbFile, passphrase)
                val db = writableDatabase
                onCreate(db)
                Log.d(TAG, "Banco escala.db criado e criptografado com sucesso em repouso.")
            } else if (isPlaintextDatabase(dbFile)) {
                Log.d(TAG, "Detectado escala.db em texto puro. Migrando dados para formato criptografado SQLCipher...")
                if (tempPlainFile.exists()) tempPlainFile.delete()
                val renamed = dbFile.renameTo(tempPlainFile)
                if (!renamed) {
                    dbFile.inputStream().use { input ->
                        FileOutputStream(tempPlainFile).use { output ->
                            input.copyTo(output)
                        }
                    }
                    dbFile.delete()
                }
                encryptPlaintextDatabase(tempPlainFile, dbFile, passphrase)
                Log.d(TAG, "Migração para banco criptografado SQLCipher concluída com sucesso.")
            } else {
                Log.d(TAG, "Banco escala.db já está devidamente criptografado com SQLCipher.")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Erro durante a inicialização/criptografia do banco de dados", e)
        } finally {
            if (tempPlainFile.exists()) {
                try {
                    tempPlainFile.writeBytes(ByteArray(minOf(tempPlainFile.length().toInt(), 4096)))
                } catch (_: Exception) {}
                tempPlainFile.delete()
            }
            File(dbFile.parentFile, "$DB_NAME-wal").delete()
            File(dbFile.parentFile, "$DB_NAME-shm").delete()
            File(dbFile.parentFile, "$DB_NAME-journal").delete()
        }
    }

    private fun encryptPlaintextDatabase(sourcePlainFile: File, targetEncryptedFile: File, key: String) {
        if (targetEncryptedFile.exists()) {
            targetEncryptedFile.delete()
        }
        val plainDb = SQLiteDatabase.openOrCreateDatabase(sourcePlainFile.absolutePath, "", null, null)
        try {
            val escapedPath = targetEncryptedFile.absolutePath.replace("'", "''")
            val escapedKey = key.replace("'", "''")
            plainDb.execSQL("ATTACH DATABASE '$escapedPath' AS encrypted KEY '$escapedKey';")
            plainDb.execSQL("SELECT sqlcipher_export('encrypted');")
            plainDb.execSQL("DETACH DATABASE encrypted;")
        } finally {
            plainDb.close()
        }
    }

    override fun onCreate(db: SQLiteDatabase) {
        garantirColunaIsAdmin(db)
        garantirColunaVersaoSync(db)
        garantirColunaHorario(db)
        criarTabelaHorarioMissa(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        Log.d(TAG, "Upgrading database from version $oldVersion to $newVersion")
        if (oldVersion < 2) {
            garantirColunaIsAdmin(db)
        }
        if (oldVersion < 3) {
            garantirColunaHorario(db)
        }
        if (oldVersion < 4) {
            criarTabelaHorarioMissa(db)
        }
        garantirColunaVersaoSync(db)
    }

    override fun onOpen(db: SQLiteDatabase) {
        super.onOpen(db)
        garantirColunaIsAdmin(db)
        garantirColunaVersaoSync(db)
        garantirColunaHorario(db)
        garantirMigracaoHashes(db)
    }

    private fun garantirMigracaoHashes(db: SQLiteDatabase) {
        try {
            val cursor = db.rawQuery("SELECT id, chave_acesso FROM coordenador", null)
            val pendentes = mutableListOf<Pair<Long, String>>()
            cursor.use { c ->
                while (c.moveToNext()) {
                    val id = c.getLong(0)
                    val chave = c.getString(1) ?: ""
                    if (chave.isNotBlank() && !SecurityUtils.isHash(chave)) {
                        pendentes.add(Pair(id, chave))
                    }
                }
            }
            for ((id, plain) in pendentes) {
                val hashed = SecurityUtils.hashAccessCode(plain.uppercase())
                val cv = ContentValues().apply {
                    put("chave_acesso", hashed)
                }
                db.update("coordenador", cv, "id = ?", arrayOf(id.toString()))
                Log.d(TAG, "Chave do coordenador id=$id migrada para hash PBKDF2 com sucesso.")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Erro ao migrar hashes de coordenadores", e)
        }
    }

    private fun garantirColunaIsAdmin(db: SQLiteDatabase) {
        try {
            var columnExists = false
            val cursor = db.rawQuery("PRAGMA table_info(coordenador)", null)
            cursor.use { c ->
                while (c.moveToNext()) {
                    val colName = c.getString(1)
                    if (colName.equals("is_admin", ignoreCase = true)) {
                        columnExists = true
                        break
                    }
                }
            }
            if (!columnExists) {
                db.execSQL("ALTER TABLE coordenador ADD COLUMN is_admin INTEGER DEFAULT 0")
                Log.d(TAG, "Coluna is_admin adicionada com sucesso à tabela coordenador.")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Erro ao garantir coluna is_admin", e)
        }
    }

    private fun garantirColunaVersaoSync(db: SQLiteDatabase) {
        try {
            var columnExists = false
            val cursor = db.rawQuery("PRAGMA table_info(periodo_escala)", null)
            cursor.use { c ->
                while (c.moveToNext()) {
                    val colName = c.getString(1)
                    if (colName.equals("versao_sync", ignoreCase = true)) {
                        columnExists = true
                        break
                    }
                }
            }
            if (!columnExists) {
                db.execSQL("ALTER TABLE periodo_escala ADD COLUMN versao_sync INTEGER DEFAULT 0")
                Log.d(TAG, "Coluna versao_sync adicionada com sucesso à tabela periodo_escala.")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Erro ao garantir coluna versao_sync", e)
        }
    }

    private fun garantirColunaHorario(db: SQLiteDatabase) {
        try {
            var columnExists = false
            val cursor = db.rawQuery("PRAGMA table_info(posto)", null)
            cursor.use { c ->
                while (c.moveToNext()) {
                    val colName = c.getString(1)
                    if (colName.equals("horario", ignoreCase = true)) {
                        columnExists = true
                        break
                    }
                }
            }
            if (!columnExists) {
                db.execSQL("ALTER TABLE posto ADD COLUMN horario TEXT DEFAULT ''")
                Log.d(TAG, "Coluna horario adicionada com sucesso à tabela posto.")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Erro ao garantir coluna horario", e)
        }
    }

    fun listarIgrejas(): List<Igreja> {
        val list = mutableListOf<Igreja>()
        val db = readableDatabase
        val cursor = db.rawQuery(
            "SELECT id, nome, titulo_escala, coordenadores FROM igreja ORDER BY nome",
            null
        )
        cursor.use { c ->
            while (c.moveToNext()) {
                list.add(
                    Igreja(
                        id = c.getLong(0),
                        nome = c.getString(1),
                        tituloEscala = if (c.isNull(2)) null else c.getString(2),
                        coordenadores = if (c.isNull(3)) null else c.getString(3)
                    )
                )
            }
        }
        return list
    }

    fun listarPessoas(): List<String> {
        val list = mutableListOf<String>()
        val db = readableDatabase
        val cursor = db.rawQuery(
            """
            SELECT DISTINCT TRIM(pessoa_nome) AS pessoa_nome
            FROM escalacao
            WHERE pessoa_nome IS NOT NULL
              AND TRIM(pessoa_nome) != ''
            ORDER BY pessoa_nome COLLATE NOCASE
            """.trimIndent(),
            null
        )
        cursor.use { c ->
            while (c.moveToNext()) {
                val nome = c.getString(0)
                if (!nome.isNullOrBlank()) {
                    list.add(nome.trim())
                }
            }
        }
        return list
    }

    fun buscarEscalaPessoa(nomeBusca: String, apenasFuturas: Boolean = true): List<EscalacaoPessoa> {
        val trimmed = nomeBusca.trim()
        if (trimmed.isEmpty()) return emptyList()

        val list = mutableListOf<EscalacaoPessoa>()
        val db = readableDatabase
        val hoje = LocalDate.now()

        val cursor = db.rawQuery(
            """
            SELECT
                escalacao.id AS escalacao_id,
                igreja.nome AS igreja,
                posto.funcao AS funcao,
                escalacao.data_servico AS data,
                periodo_escala.referencia AS periodo,
                escalacao.pessoa_nome AS pessoa
            FROM escalacao
            JOIN posto ON posto.id = escalacao.posto_id
            JOIN periodo_escala ON periodo_escala.id = posto.periodo_escala_id
            JOIN igreja ON igreja.id = periodo_escala.igreja_id
            WHERE escalacao.pessoa_nome LIKE ? ESCAPE '\' COLLATE NOCASE
            """.trimIndent(),
            arrayOf("%${escapeSqliteLike(trimmed)}%")
        )

        cursor.use { c ->
            while (c.moveToNext()) {
                val escalacaoId = c.getLong(0)
                val igreja = c.getString(1)
                val funcao = c.getString(2)
                val data = c.getString(3)
                val periodo = c.getString(4)

                val localDate = DateUtils.converterDataServico(data, periodo)
                val dataReal = localDate?.let { DateUtils.formatarISO(it.year, it.monthValue, it.dayOfMonth) }

                if (apenasFuturas && localDate != null && localDate.isBefore(hoje)) {
                    continue
                }

                list.add(
                    EscalacaoPessoa(
                        escalacaoId = escalacaoId,
                        igreja = igreja,
                        funcao = funcao,
                        data = data,
                        periodo = periodo,
                        dataReal = dataReal,
                        localDate = localDate
                    )
                )
            }
        }

        if (list.isEmpty()) {
            val cursorAll = db.rawQuery(
                """
                SELECT
                    escalacao.id AS escalacao_id,
                    igreja.nome AS igreja,
                    posto.funcao AS funcao,
                    escalacao.data_servico AS data,
                    periodo_escala.referencia AS periodo,
                    escalacao.pessoa_nome AS pessoa
                FROM escalacao
                JOIN posto ON posto.id = escalacao.posto_id
                JOIN periodo_escala ON periodo_escala.id = posto.periodo_escala_id
                JOIN igreja ON igreja.id = periodo_escala.igreja_id
                """.trimIndent(),
                null
            )

            cursorAll.use { c ->
                while (c.moveToNext()) {
                    val escalacaoId = c.getLong(0)
                    val igreja = c.getString(1)
                    val funcao = c.getString(2)
                    val data = c.getString(3)
                    val periodo = c.getString(4)
                    val pessoa = c.getString(5) ?: ""

                    val localDate = DateUtils.converterDataServico(data, periodo)
                    val dataReal = localDate?.let { DateUtils.formatarISO(it.year, it.monthValue, it.dayOfMonth) }

                    if (apenasFuturas && localDate != null && localDate.isBefore(hoje)) {
                        continue
                    }

                    if (SearchUtils.normalizarTexto(pessoa).contains(SearchUtils.normalizarTexto(trimmed), ignoreCase = true)) {
                        list.add(
                            EscalacaoPessoa(
                                escalacaoId = escalacaoId,
                                igreja = igreja,
                                funcao = funcao,
                                data = data,
                                periodo = periodo,
                                dataReal = dataReal,
                                localDate = localDate
                            )
                        )
                    }
                }
            }
        }

        return list
    }

    fun buscarEscalaDoDia(dataServico: String): List<EscalacaoDia> {
        val list = mutableListOf<EscalacaoDia>()
        val db = readableDatabase
        val cursor = db.rawQuery(
            """
            SELECT
                escalacao.id,
                igreja.nome AS igreja,
                posto.funcao,
                escalacao.pessoa_nome,
                escalacao.pessoa_user_id,
                periodo_escala.referencia AS periodo
            FROM escalacao
            JOIN posto ON posto.id = escalacao.posto_id
            JOIN periodo_escala ON periodo_escala.id = posto.periodo_escala_id
            JOIN igreja ON igreja.id = periodo_escala.igreja_id
            WHERE escalacao.data_servico = ? COLLATE NOCASE
            ORDER BY posto.ordem_na_planilha, igreja.nome
            """.trimIndent(),
            arrayOf(dataServico)
        )
        cursor.use { c ->
            while (c.moveToNext()) {
                list.add(
                    EscalacaoDia(
                        escalacaoId = c.getLong(0),
                        igreja = c.getString(1),
                        funcao = c.getString(2),
                        pessoa = c.getString(3)
                    )
                )
            }
        }
        return list
    }

    fun listarDatasDisponiveis(): List<DataDisponivel> {
        val list = mutableListOf<DataDisponivel>()
        val db = readableDatabase
        val cursor = db.rawQuery(
            """
            SELECT DISTINCT
                escalacao.data_servico AS data,
                periodo_escala.referencia AS periodo
            FROM escalacao
            JOIN posto ON posto.id = escalacao.posto_id
            JOIN periodo_escala ON periodo_escala.id = posto.periodo_escala_id
            ORDER BY escalacao.data_servico
            """.trimIndent(),
            null
        )
        cursor.use { c ->
            while (c.moveToNext()) {
                val data = c.getString(0)
                val periodo = c.getString(1)
                val localDate = DateUtils.converterDataServico(data, periodo)
                val dataReal = localDate?.let { DateUtils.formatarISO(it.year, it.monthValue, it.dayOfMonth) }
                if (localDate != null) {
                    list.add(
                        DataDisponivel(
                            dataServico = data,
                            periodo = periodo,
                            dataReal = dataReal,
                            localDate = localDate
                        )
                    )
                }
            }
        }
        return list
    }

    // --- Autenticação de Coordenador ---

    fun validarSenhaCoordenador(chaveDigitada: String): ValidacaoSenhaResult {
        val db = readableDatabase
        val cursor = db.rawQuery(
            "SELECT id, chave_acesso, is_admin FROM coordenador",
            null
        )
        cursor.use { c ->
            while (c.moveToNext()) {
                val storedHash = c.getString(1) ?: ""
                if (SecurityUtils.verifyAccessCode(chaveDigitada.uppercase(), storedHash)) {
                    val isAdmin = c.getInt(2) == 1
                    return ValidacaoSenhaResult(isValid = true, isAdmin = isAdmin)
                }
            }
        }
        return ValidacaoSenhaResult(isValid = false, isAdmin = false)
    }

    fun autenticarCoordenador(chaveAcesso: String): Coordenador? {
        val db = readableDatabase
        val cursor = db.rawQuery(
            """
            SELECT c.id, c.nome, c.chave_acesso, c.is_admin
            FROM coordenador c
            ORDER BY c.nome
            """.trimIndent(),
            null
        )
        cursor.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val nome = c.getString(1)
                val storedHash = c.getString(2) ?: ""
                val isAdmin = c.getInt(3) == 1
                if (SecurityUtils.verifyAccessCode(chaveAcesso.uppercase(), storedHash)) {
                    val igrejas = listarIgrejasDoCoordenador(id)
                    return Coordenador(id, nome, storedHash, igrejas, isAdmin)
                }
            }
        }
        return null
    }

    fun obterSenhaCoordenador(): String {
        val db = readableDatabase
        val cursor = db.rawQuery("SELECT chave_acesso FROM coordenador WHERE is_admin = 1 LIMIT 1", null)
        cursor.use { c ->
            if (c.moveToNext()) {
                return c.getString(0) ?: ""
            }
        }
        return ""
    }

    fun listarTodosCoordenadores(): List<Coordenador> {
        return listarCoordenadores()
    }

    fun isTabelaCoordenadorVazia(): Boolean {
        val db = readableDatabase
        val cursor = db.rawQuery("SELECT COUNT(*) FROM coordenador", null)
        cursor.use { c ->
            if (c.moveToNext()) {
                return c.getInt(0) == 0
            }
        }
        return true
    }

    fun salvarCoordenadorAcesso(nome: String, chave: String, isAdmin: Boolean): Boolean {
        val hashed = SecurityUtils.hashAccessCode(chave.uppercase())
        val cv = ContentValues().apply {
            put("nome", nome)
            put("chave_acesso", hashed)
            put("is_admin", if (isAdmin) 1 else 0)
        }
        return try {
            writableDatabase.insert("coordenador", null, cv) > 0
        } catch (e: Exception) {
            Log.e(TAG, "Erro ao salvar coordenador", e)
            false
        }
    }

    fun atualizarCoordenadorAcesso(id: Long, nome: String, chave: String, isAdmin: Boolean): Boolean {
        val cv = ContentValues().apply {
            put("nome", nome)
            put("chave_acesso", SecurityUtils.hashAccessCode(chave.uppercase()))
            put("is_admin", if (isAdmin) 1 else 0)
        }
        return try {
            writableDatabase.update("coordenador", cv, "id = ?", arrayOf(id.toString())) > 0
        } catch (e: Exception) {
            Log.e(TAG, "Erro ao atualizar coordenador", e)
            false
        }
    }

    fun excluirCoordenadorAcesso(id: Long): Boolean {
        return try {
            writableDatabase.delete("coordenador", "id = ?", arrayOf(id.toString())) > 0
        } catch (e: Exception) {
            Log.e(TAG, "Erro ao excluir coordenador", e)
            false
        }
    }

    fun listarCoordenadores(): List<Coordenador> {
        val list = mutableListOf<Coordenador>()
        val db = readableDatabase
        val cursor = db.rawQuery(
            """
            SELECT c.id, c.nome, c.chave_acesso, c.is_admin
            FROM coordenador c
            ORDER BY c.nome
            """.trimIndent(),
            null
        )
        cursor.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val nome = c.getString(1)
                val chaveAcesso = c.getString(2) ?: ""
                val isAdmin = c.getInt(3) == 1
                val igrejas = listarIgrejasDoCoordenador(id)
                list.add(Coordenador(id, nome, chaveAcesso, igrejas, isAdmin))
            }
        }
        return list
    }

    private fun listarIgrejasDoCoordenador(coordenadorId: Long): List<Igreja> {
        val list = mutableListOf<Igreja>()
        val db = readableDatabase
        val cursor = db.rawQuery(
            """
            SELECT i.id, i.nome, i.titulo_escala, i.coordenadores
            FROM igreja i
            JOIN coordenador_igreja ci ON ci.igreja_id = i.id
            WHERE ci.coordenador_id = ?
            ORDER BY i.nome
            """.trimIndent(),
            arrayOf(coordenadorId.toString())
        )
        cursor.use { c ->
            while (c.moveToNext()) {
                list.add(
                    Igreja(
                        id = c.getLong(0),
                        nome = c.getString(1),
                        tituloEscala = if (c.isNull(2)) null else c.getString(2),
                        coordenadores = if (c.isNull(3)) null else c.getString(3)
                    )
                )
            }
        }
        return list
    }

    fun criarCoordenador(nome: String, chaveAcesso: String, isAdmin: Boolean = false): Long {
        val hashed = SecurityUtils.hashAccessCode(chaveAcesso.uppercase())
        val cv = ContentValues().apply {
            put("nome", nome)
            put("chave_acesso", hashed)
            put("is_admin", if (isAdmin) 1 else 0)
        }
        return writableDatabase.insert("coordenador", null, cv)
    }

    fun atualizarCoordenador(id: Long, nome: String, chaveAcesso: String?, isAdmin: Boolean) {
        val cv = ContentValues().apply {
            put("nome", nome)
            if (chaveAcesso != null && chaveAcesso.isNotBlank()) {
                put("chave_acesso", SecurityUtils.hashAccessCode(chaveAcesso.uppercase()))
            }
            put("is_admin", if (isAdmin) 1 else 0)
        }
        writableDatabase.update("coordenador", cv, "id = ?", arrayOf(id.toString()))
    }

    fun deletarCoordenador(id: Long) {
        writableDatabase.delete("coordenador", "id = ?", arrayOf(id.toString()))
    }

    fun vincularCoordenadorIgreja(coordenadorId: Long, igrejaId: Long) {
        val cv = ContentValues().apply {
            put("coordenador_id", coordenadorId)
            put("igreja_id", igrejaId)
        }
        writableDatabase.insertWithOnConflict("coordenador_igreja", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
    }

    fun desvincularCoordenadorIgreja(coordenadorId: Long, igrejaId: Long) {
        writableDatabase.delete("coordenador_igreja", "coordenador_id = ? AND igreja_id = ?", arrayOf(coordenadorId.toString(), igrejaId.toString()))
    }

    fun criarIgreja(nome: String, tituloEscala: String? = null, coordenadores: String? = null): Long {
        val cv = ContentValues().apply {
            put("nome", nome)
            if (tituloEscala != null) put("titulo_escala", tituloEscala)
            if (coordenadores != null) put("coordenadores", coordenadores)
        }
        return writableDatabase.insert("igreja", null, cv)
    }

    fun atualizarIgreja(id: Long, nome: String, tituloEscala: String?, coordenadores: String?) {
        val cv = ContentValues().apply {
            put("nome", nome)
            if (tituloEscala != null) put("titulo_escala", tituloEscala) else putNull("titulo_escala")
            if (coordenadores != null) put("coordenadores", coordenadores) else putNull("coordenadores")
        }
        writableDatabase.update("igreja", cv, "id = ?", arrayOf(id.toString()))
    }

    fun deletarIgreja(id: Long) {
        writableDatabase.delete("igreja", "id = ?", arrayOf(id.toString()))
    }

    // --- Postos e Escalações ---

    fun listarPostosDaIgreja(igrejaId: Long, apenasFuturas: Boolean): List<DiaComPostos> {
        val resultado = mutableMapOf<LocalDate, MutableList<PostoComEscalacoes>>()
        val db = readableDatabase
        val hoje = LocalDate.now()

        val cursor = db.rawQuery(
            """
            SELECT
                escalacao.id AS escalacao_id,
                escalacao.data_servico AS data_servico,
                periodo_escala.referencia AS periodo,
                posto.funcao AS funcao,
                posto.horario AS horario,
                posto.ordem_na_planilha AS ordem,
                escalacao.pessoa_nome AS pessoa_nome,
                escalacao.pessoa_user_id AS pessoa_user_id
            FROM escalacao
            JOIN posto ON posto.id = escalacao.posto_id
            JOIN periodo_escala ON periodo_escala.id = posto.periodo_escala_id
            WHERE periodo_escala.igreja_id = ?
            ORDER BY escalacao.data_servico, posto.ordem_na_planilha
            """.trimIndent(),
            arrayOf(igrejaId.toString())
        )

        cursor.use { c ->
            while (c.moveToNext()) {
                val dataServico = c.getString(1)
                val periodo = c.getString(2)
                val funcao = c.getString(3)
                val horario = c.getString(4)
                val ordem = c.getInt(5)
                val pessoaNome = c.getString(6)
                val pessoaUserId = if (c.isNull(7)) null else c.getLong(7)

                val localDate = DateUtils.converterDataServico(dataServico, periodo)
                if (localDate == null) continue
                if (apenasFuturas && localDate.isBefore(hoje)) continue

                val postoNome = if (horario.isNotBlank()) "$funcao $horario" else funcao
                val escalacao = EscalacaoComPessoa(
                    escalacaoId = c.getLong(0),
                    funcao = postoNome,
                    pessoaNome = pessoaNome,
                    pessoaUserId = pessoaUserId
                )

                resultado.getOrPut(localDate) { mutableListOf() }.also { lista ->
                    var posto = lista.find { it.funcao == postoNome }
                    if (posto == null) {
                        posto = PostoComEscalacoes(funcao = postoNome, ordem = ordem, escalacoes = mutableListOf())
                        lista.add(posto)
                    }
                    posto.escalacoes.add(escalacao)
                }
            }
        }

        return resultado.toList().sortedBy { it.first }.map { (data, postos) ->
            DiaComPostos(
                dataServico = formatarDataServicoNativo(data.toString()),
                dataReal = DateUtils.formatarISO(data.year, data.monthValue, data.dayOfMonth),
                localDate = data,
                postos = postos.sortedBy { it.ordem }.map { posto ->
                    PostoItem(
                        escalacaoId = posto.escalacoes.firstOrNull()?.escalacaoId ?: 0L,
                        funcao = posto.funcao,
                        pessoaNome = posto.escalacoes.firstOrNull()?.pessoaNome ?: "",
                        horario = ""
                    )
                }
            )
        }
    }

    fun atualizarEscalacao(escalacaoId: Long, novoNome: String, coordenadorId: Long): Boolean {
        val cv = ContentValues().apply {
            put("pessoa_nome", novoNome.trim())
            put("pessoa_user_id", coordenadorId)
        }
        return try {
            writableDatabase.update("escalacao", cv, "id = ?", arrayOf(escalacaoId.toString())) > 0
        } catch (e: Exception) {
            Log.e(TAG, "Erro ao atualizar escalação", e)
            false
        }
    }

    fun verificarOutrasEscalacoesNaData(
        nome: String,
        dataServico: LocalDate,
        igrejaId: Long,
        escalacaoIdAtual: Long? = null
    ): List<String> {
        val dataStr = DateUtils.formatarISO(dataServico.year, dataServico.monthValue, dataServico.dayOfMonth)
        val db = readableDatabase
        val cursor = db.rawQuery(
            """
            SELECT DISTINCT posto.funcao
            FROM escalacao
            JOIN posto ON posto.id = escalacao.posto_id
            JOIN periodo_escala ON periodo_escala.id = posto.periodo_escala_id
            WHERE escalacao.pessoa_nome = ? COLLATE NOCASE
              AND escalacao.data_servico = ?
              AND periodo_escala.igreja_id = ?
              ${if (escalacaoIdAtual != null) "AND escalacao.id != $escalacaoIdAtual" else ""}
            """.trimIndent(),
            arrayOf(nome.trim(), dataStr, igrejaId.toString())
        )
        val funcoes = mutableListOf<String>()
        cursor.use { c ->
            while (c.moveToNext()) {
                funcoes.add(c.getString(0))
            }
        }
        return funcoes
    }

    // --- Importação e Sync ---

    fun listarPeriodos(): List<String> {
        val list = mutableListOf<String>()
        val db = readableDatabase
        val cursor = db.rawQuery(
            "SELECT DISTINCT referencia FROM periodo_escala ORDER BY referencia DESC",
            null
        )
        cursor.use { c ->
            while (c.moveToNext()) {
                list.add(c.getString(0))
            }
        }
        return list
    }

    fun importarEscalaCompleta(resultado: ParsedEscala): ImportResult {
        val db = writableDatabase
        var inseridos = 0
        var atualizados = 0
        var substituidos = 0

        db.beginTransaction()
        try {
            for (igreja in resultado.igrejas) {
                val igrejaId = obterOuCriarIgreja(db, igreja.nome)
                atualizarIgrejaSeNecessario(db, igrejaId, igreja)

                for (posto in igreja.postos) {
                    val periodoRef = resultado.periodo
                    val periodoId = obterOuCriarPeriodo(db, igrejaId, periodoRef)
                    val postoId = obterOuCriarPosto(db, periodoId, posto.funcao, posto.horario)

                    for (esc in posto.escalacoes) {
                        val dataServico = formatarDataServicoNativo(esc.data)
                        val cursor = db.rawQuery(
                            "SELECT id, pessoa_nome FROM escalacao WHERE posto_id = ? AND data_servico = ? LIMIT 1",
                            arrayOf(postoId.toString(), dataServico)
                        )
                        var escalacaoId: Long? = null
                        var pessoaExistente: String? = null
                        cursor.use { c ->
                            if (c.moveToNext()) {
                                escalacaoId = c.getLong(0)
                                pessoaExistente = c.getString(1)
                            }
                        }

                        if (escalacaoId == null) {
                            val cv = ContentValues().apply {
                                put("posto_id", postoId)
                                put("data_servico", dataServico)
                                put("pessoa_nome", esc.pessoa.trim())
                                putNull("pessoa_user_id")
                                put("arquivo_origem", resultado.arquivoOrigem)
                                put("importado_em", agoraISO())
                            }
                            db.insertOrThrow("escalacao", null, cv)
                            inseridos++
                        } else {
                            val mesmoNome = pessoaExistente?.trim().equals(esc.pessoa.trim(), ignoreCase = true) == true
                            val cv = ContentValues().apply {
                                put("pessoa_nome", esc.pessoa.trim())
                                putNull("pessoa_user_id")
                            }
                            db.update("escalacao", cv, "id = ?", arrayOf(escalacaoId.toString()))
                            if (mesmoNome) atualizados++ else substituidos++
                        }
                    }
                }
            }
            db.setTransactionSuccessful()
            return ImportResult.Success(
                periodo = resultado.periodo,
                totalIgrejas = resultado.igrejas.size,
                totalEscalacoes = inseridos + atualizados + substituidos,
                totalPostos = resultado.igrejas.sumOf { it.postos.size },
                avisosConflito = emptyList()
            )
        } catch (e: Exception) {
            return ImportResult.Error("Erro na importação: ${e.message}")
        } finally {
            db.endTransaction()
        }
    }

    private fun obterOuCriarIgreja(db: SQLiteDatabase, nome: String): Long {
        val cursor = db.rawQuery("SELECT id FROM igreja WHERE nome = ? COLLATE NOCASE LIMIT 1", arrayOf(nome))
        cursor.use { c ->
            if (c.moveToNext()) return c.getLong(0)
        }
        val cv = ContentValues().apply {
            put("nome", nome)
            put("titulo_escala", "Escala $nome")
            put("criado_em", agoraISO())
        }
        return db.insertOrThrow("igreja", null, cv)
    }

    private fun atualizarIgrejaSeNecessario(db: SQLiteDatabase, igrejaId: Long, parsed: ParsedIgreja) {
        val cv = ContentValues()
        var temMudanca = false
        if (parsed.titulo != null) { cv.put("titulo_escala", parsed.titulo); temMudanca = true }
        if (parsed.coordenadores != null) { cv.put("coordenadores", parsed.coordenadores); temMudanca = true }
        if (temMudanca) db.update("igreja", cv, "id = ?", arrayOf(igrejaId.toString()))
    }

    private fun obterOuCriarPeriodo(db: SQLiteDatabase, igrejaId: Long, referencia: String): Long {
        val cursor = db.rawQuery(
            "SELECT id FROM periodo_escala WHERE igreja_id = ? AND referencia = ? COLLATE NOCASE LIMIT 1",
            arrayOf(igrejaId.toString(), referencia)
        )
        cursor.use { c ->
            if (c.moveToNext()) return c.getLong(0)
        }
        val cv = ContentValues().apply {
            put("igreja_id", igrejaId)
            put("referencia", referencia)
            put("arquivo_origem", "importacao_foto")
            put("importado_em", agoraISO())
        }
        return db.insertOrThrow("periodo_escala", null, cv)
    }

    private fun obterOuCriarPosto(db: SQLiteDatabase, periodoId: Long, funcao: String, horario: String): Long {
        val cursor = db.rawQuery(
            "SELECT id FROM posto WHERE periodo_escala_id = ? AND funcao = ? COLLATE NOCASE AND (horario = ? OR horario IS NULL OR horario = '') LIMIT 1",
            arrayOf(periodoId.toString(), funcao, horario)
        )
        cursor.use { c ->
            if (c.moveToNext()) return c.getLong(0)
        }
        val cursorLegado = db.rawQuery(
            "SELECT id FROM posto WHERE periodo_escala_id = ? AND funcao = ? COLLATE NOCASE LIMIT 1",
            arrayOf(periodoId.toString(), funcao)
        )
        cursorLegado.use { c ->
            if (c.moveToNext()) {
                val postoId = c.getLong(0)
                if (horario.isNotBlank()) {
                    val cv = ContentValues().apply { put("horario", horario) }
                    db.update("posto", cv, "id = ?", arrayOf(postoId.toString()))
                }
                return postoId
            }
        }
        val cursorOrdem = db.rawQuery(
            "SELECT COALESCE(MAX(ordem_na_planilha), 0) FROM posto WHERE periodo_escala_id = ?",
            arrayOf(periodoId.toString())
        )
        val proximaOrdem = cursorOrdem.use { c ->
            if (c.moveToNext()) c.getInt(0) + 1 else 1
        }
        val cv = ContentValues().apply {
            put("periodo_escala_id", periodoId)
            put("funcao", funcao)
            put("horario", horario)
            put("ordem_na_planilha", proximaOrdem)
        }
        return db.insertOrThrow("posto", null, cv)
    }

    fun obterVersaoLocalPeriodo(igrejaId: Long, referencia: String): Long {
        val db = readableDatabase
        val cursor = db.rawQuery(
            "SELECT versao_sync FROM periodo_escala WHERE igreja_id = ? AND referencia = ? COLLATE NOCASE LIMIT 1",
            arrayOf(igrejaId.toString(), referencia)
        )
        return cursor.use { c ->
            if (c.moveToNext()) c.getLong(0) else 0L
        }
    }

    // --- Sync methods for FirebaseSyncManager ---

    fun obterPeriodoParaPublicacao(
        igrejaId: Long,
        referencia: String,
        novoTimestampVersao: Long,
        publicadoPorUid: String
    ): PeriodoSync? {
        val db = readableDatabase
        val cursorPeriodo = db.rawQuery(
            "SELECT id FROM periodo_escala WHERE igreja_id = ? AND referencia = ? COLLATE NOCASE LIMIT 1",
            arrayOf(igrejaId.toString(), referencia)
        )
        val periodoId = cursorPeriodo.use { c ->
            if (c.moveToNext()) c.getLong(0) else return@use null
        }

        val cursorIgreja = db.rawQuery(
            "SELECT nome FROM igreja WHERE id = ? LIMIT 1",
            arrayOf(igrejaId.toString())
        )
        val igrejaNome = cursorIgreja.use { c ->
            if (c.moveToNext()) c.getString(0) else ""
        }

        val cursorPostos = db.rawQuery(
            """
            SELECT id, funcao, horario, ordem_na_planilha
            FROM posto
            WHERE periodo_escala_id = ?
            ORDER BY ordem_na_planilha
            """.trimIndent(),
            arrayOf(periodoId.toString())
        )

        val postos = mutableListOf<PostoSync>()
        cursorPostos.use { c ->
            while (c.moveToNext()) {
                val postoId = c.getLong(0)
                val funcao = c.getString(1)
                val horario = if (c.isNull(2)) "" else c.getString(2)
                val ordem = c.getInt(3)

                val cursorEsc = db.rawQuery(
                    "SELECT data_servico, pessoa_nome FROM escalacao WHERE posto_id = ? ORDER BY data_servico",
                    arrayOf(postoId.toString())
                )
                val escalacoes = mutableListOf<EscalacaoSync>()
                cursorEsc.use { ec ->
                    while (ec.moveToNext()) {
                        escalacoes.add(EscalacaoSync(
                            data = ec.getString(0),
                            pessoa = ec.getString(1)
                        ))
                    }
                }

                postos.add(PostoSync(
                    funcao = funcao,
                    horario = horario,
                    ordem = ordem,
                    escalacoes = escalacoes
                ))
            }
        }

        if (postos.isEmpty()) return null

        val mesAno = PeriodoSync.formatarMesAno(referencia)
        val docId = PeriodoSync.gerarDocumentId(igrejaId, mesAno)

        return PeriodoSync(
            id = docId,
            igrejaId = igrejaId,
            igrejaNome = igrejaNome,
            referencia = referencia,
            mesAno = mesAno,
            titulo = null,
            coordenadores = null,
            arquivoOrigem = null,
            versao = novoTimestampVersao,
            publicadoPorUid = publicadoPorUid,
            postos = postos
        )
    }

    fun atualizarVersaoSyncPeriodo(igrejaId: Long, referencia: String, timestampVersao: Long) {
        val db = writableDatabase
        val cv = ContentValues().apply {
            put("versao_sync", timestampVersao)
        }
        db.update("periodo_escala", cv, "igreja_id = ? AND referencia = ?", arrayOf(igrejaId.toString(), referencia))
    }

    fun gravarPeriodoSincronizado(periodoRemoto: PeriodoSync): ImportResult {
        val db = writableDatabase
        var inseridos = 0
        var atualizados = 0
        var substituidos = 0

        db.beginTransaction()
        try {
            val igrejaId = obterOuCriarIgreja(db, periodoRemoto.igrejaNome)

            val periodoId = obterOuCriarPeriodo(db, igrejaId, periodoRemoto.referencia)
            val cvPeriodo = ContentValues().apply { put("versao_sync", periodoRemoto.versao) }
            db.update("periodo_escala", cvPeriodo, "id = ?", arrayOf(periodoId.toString()))

            for (posto in periodoRemoto.postos) {
                val postoId = obterOuCriarPosto(db, periodoId, posto.funcao, posto.horario)

                for (esc in posto.escalacoes) {
                    val dataServico = formatarDataServicoNativo(esc.data)
                    val cursor = db.rawQuery(
                        "SELECT id, pessoa_nome FROM escalacao WHERE posto_id = ? AND data_servico = ? LIMIT 1",
                        arrayOf(postoId.toString(), dataServico)
                    )
                    var escalacaoId: Long? = null
                    var pessoaExistente: String? = null
                    cursor.use { c ->
                        if (c.moveToNext()) {
                            escalacaoId = c.getLong(0)
                            pessoaExistente = c.getString(1)
                        }
                    }

                    if (escalacaoId == null) {
                        val cv = ContentValues().apply {
                            put("posto_id", postoId)
                            put("data_servico", dataServico)
                            put("pessoa_nome", esc.pessoa.trim())
                            putNull("pessoa_user_id")
                            put("arquivo_origem", "firestore_sync")
                            put("importado_em", agoraISO())
                        }
                        db.insertOrThrow("escalacao", null, cv)
                        inseridos++
                    } else {
                        val mesmoNome = pessoaExistente?.trim().equals(esc.pessoa.trim(), ignoreCase = true) == true
                        val cv = ContentValues().apply {
                            put("pessoa_nome", esc.pessoa.trim())
                            putNull("pessoa_user_id")
                        }
                        db.update("escalacao", cv, "id = ?", arrayOf(escalacaoId.toString()))
                        if (mesmoNome) atualizados++ else substituidos++
                    }
                }
            }

            db.setTransactionSuccessful()
            return ImportResult.Success(
                periodo = periodoRemoto.referencia,
                totalIgrejas = 1,
                totalEscalacoes = inseridos + atualizados + substituidos,
                totalPostos = periodoRemoto.postos.size,
                avisosConflito = emptyList()
            )
        } catch (e: Exception) {
            return ImportResult.Error("Erro ao gravar período sincronizado: ${e.message}")
        } finally {
            db.endTransaction()
        }
    }

    // --- Horários de Missa ---

    private fun criarTabelaHorarioMissa(db: SQLiteDatabase) {
        try {
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS horario_missa (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    igreja_id INTEGER NOT NULL,
                    dia_semana INTEGER NOT NULL,
                    horario TEXT NOT NULL,
                    FOREIGN KEY(igreja_id) REFERENCES igreja(id) ON DELETE CASCADE
                )
            """.trimIndent())
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_horario_missa_igreja_dia ON horario_missa(igreja_id, dia_semana)")
            Log.d(TAG, "Tabela horario_missa criada/verificada com sucesso.")
        } catch (e: Exception) {
            Log.e(TAG, "Erro ao criar tabela horario_missa", e)
        }
    }

    fun listarHorariosMissaPorIgreja(igrejaId: Long): Map<Int, List<String>> {
        val result = mutableMapOf<Int, MutableList<String>>()
        val db = readableDatabase
        val cursor = db.rawQuery(
            "SELECT dia_semana, horario FROM horario_missa WHERE igreja_id = ? ORDER BY dia_semana, horario",
            arrayOf(igrejaId.toString())
        )
        cursor.use { c ->
            while (c.moveToNext()) {
                val diaSemana = c.getInt(0)
                val horario = c.getString(1)
                result.getOrPut(diaSemana) { mutableListOf() }.add(horario)
            }
        }
        return result.mapValues { it.value.toList() }
    }

    fun listarHorariosMissa(igrejaId: Long, diaSemana: Int): List<String> {
        val list = mutableListOf<String>()
        val db = readableDatabase
        val cursor = db.rawQuery(
            "SELECT horario FROM horario_missa WHERE igreja_id = ? AND dia_semana = ? ORDER BY horario",
            arrayOf(igrejaId.toString(), diaSemana.toString())
        )
        cursor.use { c ->
            while (c.moveToNext()) {
                list.add(c.getString(0))
            }
        }
        return list
    }

    fun salvarHorarioMissa(igrejaId: Long, diaSemana: Int, horario: String): Boolean {
        val db = writableDatabase
        val cv = ContentValues().apply {
            put("igreja_id", igrejaId)
            put("dia_semana", diaSemana)
            put("horario", horario)
        }
        return try {
            db.insertWithOnConflict("horario_missa", null, cv, SQLiteDatabase.CONFLICT_REPLACE) >= 0
        } catch (e: Exception) {
            Log.e(TAG, "Erro ao salvar horário de missa", e)
            false
        }
    }

    fun removerHorarioMissa(igrejaId: Long, diaSemana: Int, horario: String): Boolean {
        return try {
            writableDatabase.delete("horario_missa", "igreja_id = ? AND dia_semana = ? AND horario = ?", arrayOf(igrejaId.toString(), diaSemana.toString(), horario)) > 0
        } catch (e: Exception) {
            Log.e(TAG, "Erro ao remover horário de missa", e)
            false
        }
    }

    fun limparHorariosMissaIgreja(igrejaId: Long): Boolean {
        return try {
            writableDatabase.delete("horario_missa", "igreja_id = ?", arrayOf(igrejaId.toString())) > 0
        } catch (e: Exception) {
            Log.e(TAG, "Erro ao limpar horários de missa", e)
            false
        }
    }

    fun inserirHorariosPadraoExemplo(igrejaId: Long): Boolean {
        // Mantido para uso manual pela UI (botão "Inserir padrões de exemplo")
        val padroes = mapOf(
            2 to "07:00",
            3 to "07:00",
            4 to "07:00",
            5 to "07:00",
            6 to "07:00",
            7 to "08:00",
            1 to "08:00"
        )
        val db = writableDatabase
        var ok = true
        padroes.forEach { (dia, horario) ->
            val cv = ContentValues().apply {
                put("igreja_id", igrejaId)
                put("dia_semana", dia)
                put("horario", horario)
            }
            if (db.insertWithOnConflict("horario_missa", null, cv, SQLiteDatabase.CONFLICT_IGNORE) < 0) {
                ok = false
            }
        }
        return ok
    }
}

// --- Local helper data classes for listarPostosDaIgreja ---
data class PostoComEscalacoes(
    val funcao: String,
    val ordem: Int,
    val escalacoes: MutableList<EscalacaoComPessoa> = mutableListOf()
)

data class EscalacaoComPessoa(
    val escalacaoId: Long,
    val funcao: String,
    val pessoaNome: String,
    val pessoaUserId: Long?
)