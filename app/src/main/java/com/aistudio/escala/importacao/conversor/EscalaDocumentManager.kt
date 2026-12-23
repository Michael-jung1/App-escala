package com.aistudio.escala.importacao.conversor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.util.Log
import com.aistudio.escala.data.ParsedEscala
import com.aistudio.escala.data.ParsedEscalacao
import com.aistudio.escala.data.ParsedIgreja
import com.aistudio.escala.data.ParsedPosto
import com.aistudio.escala.importacao.csv.CsvWriter
import com.aistudio.escala.importacao.captura.GradeEscala
import com.aistudio.escala.importacao.captura.OcrLocal
import com.aistudio.escala.importacao.captura.ReconstrutorDeGrade
import com.aistudio.escala.importacao.dados.HorarioMissaRepository
import com.aistudio.escala.importacao.dados.LinhaEscala
import com.aistudio.escala.importacao.dados.ResultadoExtracao
import com.aistudio.escala.importacao.extracao.ExtratorEscala
import com.aistudio.escala.importacao.extracao.FirebaseAiLogicGeminiClient
import com.aistudio.escala.importacao.parser.DetectorDeLayout
import com.aistudio.escala.importacao.parser.MetadadosEscala
import com.aistudio.escala.importacao.parser.ProcessadorGradeEscala
import com.aistudio.escala.importacao.parser.ResolvedorDatas
import com.aistudio.escala.importacao.parser.ResultadoProcessamentoGrade
import com.aistudio.escala.importacao.repositorio.SqliteScheduleRepository
import com.aistudio.escala.parser.XlsxScheduleParser
import com.aistudio.escala.parser.parseXlsxFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.text.isNotBlank
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.util.Locale

/**
 * Gerenciador unificado de processamento de documentos de escala.
 *
 * NOVA ARQUITETURA (Pipeline unificado .xlsx → Grade Processada):
 * Qualquer tipo de arquivo (imagem, PDF, Excel, CSV, texto) → converte para .xlsx padronizado
 * → XlsxScheduleParser → ParsedEscala → Grade bruta → ProcessadorGradeEscala → LinhaEscala
 *
 * Fluxo:
 * 1. Imagens (fotos de tabelas) → ExtratorEscala (Gemini) → CSV → .xlsx → XlsxScheduleParser → Grade
 * 2. .xlsx nativo → XlsxScheduleParser direto → Grade
 * 3. PDF → (futuro) conversão para imagem → volta ao fluxo 1
 * 4. CSV/Texto → Parse CSV → Grade direta
 */
object EscalaDocumentManager {
    private const val TAG = "EscalaDocumentManager"

    /**
     * Obtém o nome do arquivo a partir da URI.
     */
    fun obterNomeArquivo(context: Context, uri: Uri): String {
        return try {
            val cursor = context.contentResolver.query(uri, null, null, null, null)
            cursor?.use { c ->
                if (c.moveToFirst()) {
                    val nameIndex = c.getColumnIndexOrThrow(android.provider.OpenableColumns.DISPLAY_NAME)
                    c.getString(nameIndex)
                } else "arquivo_desconhecido"
            } ?: "arquivo_desconhecido"
        } catch (e: Exception) {
            "arquivo_desconhecido"
        }
    }

    /**
     * Gera arquivo CSV nativo no cache (substitui XlsxGenerator.gerarXlsx para evitar crash AWT).
     * Mesmo padrão do ImportacaoViewModel.gerarCsvNoCache().
     */
    private fun gerarCsvNoCache(
        context: Context,
        linhas: List<LinhaEscala>,
        nomeArquivo: String
    ): File {
        val cacheDir = context.cacheDir
        val outputFile = File(cacheDir, "${nomeArquivo}_${System.currentTimeMillis()}.csv")
        val csvContent = CsvWriter.gerarTextoCsv(linhas)
        outputFile.writeText(csvContent)
        Log.d(TAG, "CSV gerado: ${outputFile.absolutePath} (${outputFile.length()} bytes)")
        return outputFile
    }

    /**
     * Processa qualquer arquivo suportado e retorna ParsedEscala (formato legado para compatibilidade).
     * Para o novo pipeline, use processarParaGrade().
     */
    @Suppress("UNUSED_PARAMETER", "DEPRECATION")
    suspend fun processarArquivo(context: Context, uri: Uri): ParsedEscala {
        val fileName = obterNomeArquivo(context, uri)
        val mimeType = context.contentResolver.getType(uri) ?: ""

        return when {
            isImagem(mimeType) -> processarImagem(context, uri, fileName)
            isExcel(mimeType, fileName) -> processarExcel(context, uri, fileName)
            isPdf(mimeType, fileName) -> processarPdf(context, uri, fileName)
            isCsvOuTexto(mimeType, fileName) -> processarCsvOuTexto(context, uri, fileName)
            else -> throw IllegalArgumentException(
                "Formato de arquivo não suportado: $fileName ($mimeType). " +
                "Suportados: imagens (JPG/PNG), Excel (.xlsx), PDF, CSV, TXT."
            )
        }
    }

    /**
     * NOVO: Processa arquivo e retorna grade bruta para o novo pipeline (ProcessadorGradeEscala).
     * Retorna sealed ResultadoProcessamentoGrade que pode ser:
     * - Sucesso: linhas prontas para validação
     * - PrecisaMetadados: precisa da tela de complemento
     * - Erro: falha no processamento
     *
     * @param horarioMissaRepo Repositório opcional de horários de missa padrão para preencher horários ausentes
     * @param igrejaId ID da igreja (necessário se horarioMissaRepo for fornecido)
     */
    suspend fun processarParaGrade(
        context: Context,
        uri: Uri,
        igrejasCadastradas: List<String> = emptyList(),
        funcoesBanco: Set<String> = emptySet(),
        horarioMissaRepo: HorarioMissaRepository? = null,
        igrejaId: Long? = null
    ): ResultadoProcessamentoGrade {
        val fileName = obterNomeArquivo(context, uri)
        val mimeType = context.contentResolver.getType(uri) ?: ""

        return when {
            isImagem(mimeType) -> processarImagemComOcrLocal(context, uri, fileName, igrejasCadastradas, funcoesBanco, horarioMissaRepo, igrejaId)
            isExcel(mimeType, fileName) -> processarExcelParaGrade(context, uri, fileName, igrejasCadastradas, funcoesBanco, horarioMissaRepo, igrejaId)
            isPdf(mimeType, fileName) -> processarPdfParaGrade(context, uri, fileName, igrejasCadastradas, funcoesBanco, horarioMissaRepo, igrejaId)
            isCsvOuTexto(mimeType, fileName) -> processarCsvOuTextoParaGrade(context, uri, fileName, igrejasCadastradas, funcoesBanco, horarioMissaRepo, igrejaId)
            else -> throw IllegalArgumentException(
                "Formato não suportado: $fileName ($mimeType). Suportados: imagens, .xlsx, .pdf, .csv, .txt"
            )
        }
    }

    /**
     * Processa imagem usando OCR local (ML Kit) → Grade → Pipeline unificado.
     * Substitui a extração via Gemini por OCR on-device.
     */
    private suspend fun processarImagemComOcrLocal(
        context: Context,
        uri: Uri,
        fileName: String,
        igrejasCadastradas: List<String>,
        funcoesBanco: Set<String>,
        horarioMissaRepo: HorarioMissaRepository? = null,
        igrejaId: Long? = null
    ): ResultadoProcessamentoGrade {
        Log.i(TAG, "Processando imagem via OCR local (ML Kit): $fileName")

        // 1. Executa OCR local
        val resultadoOcr = OcrLocal.processarImagem(context, uri)

        // 2. Reconstrói grade a partir das caixas do OCR
        val gradeEscala = ReconstrutorDeGrade.reconstruir(
            caixas = resultadoOcr.caixas,
            larguraImagem = resultadoOcr.larguraImagem,
            alturaImagem = resultadoOcr.alturaImagem
        )

        // 3. Processa grade com pipeline unificado
        if (horarioMissaRepo != null && igrejaId != null) {
            return ProcessadorGradeEscala.processarComGradeEscala(
                gradeEscala = gradeEscala,
                horarioMissaRepo = horarioMissaRepo,
                igrejaId = igrejaId,
                igrejasCadastradas = igrejasCadastradas,
                funcoesBanco = funcoesBanco
            )
        }
        return ProcessadorGradeEscala.processarComGradeEscala(
            gradeEscala = gradeEscala,
            igrejasCadastradas = igrejasCadastradas,
            funcoesBanco = funcoesBanco
        )
    }

    /**
     * Processa Excel nativo e retorna ResultadoProcessamentoGrade diretamente.
     */
    private suspend fun processarExcelParaGrade(
        context: Context,
        uri: Uri,
        fileName: String,
        igrejasCadastradas: List<String>,
        funcoesBanco: Set<String>,
        horarioMissaRepo: HorarioMissaRepository? = null,
        igrejaId: Long? = null
    ): ResultadoProcessamentoGrade {
        Log.i(TAG, "Processando Excel nativo: $fileName")

        val tempFile = File(context.cacheDir, "temp_${fileName}_${System.currentTimeMillis()}.xlsx")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(tempFile).use { output ->
                input.copyTo(output)
            }
        }

        val parsedEscala = parsearXlsx(context, tempFile, fileName)
        val grade = parsedEscalaParaGrade(parsedEscala)

        if (horarioMissaRepo != null && igrejaId != null) {
            return ProcessadorGradeEscala.processarComGradeEscala(
                gradeEscala = GradeEscala(grade, emptySet()),
                horarioMissaRepo = horarioMissaRepo,
                igrejaId = igrejaId,
                igrejasCadastradas = igrejasCadastradas,
                funcoesBanco = funcoesBanco
            )
        }
        return ProcessadorGradeEscala.processar(grade, igrejasCadastradas, funcoesBanco)
    }

    /**
     * Processa PDF usando PdfRenderer (~2x DPI, máx 10 páginas) → OCR local → Pipeline unificado.
     */
    private suspend fun processarPdfParaGrade(
        context: Context,
        uri: Uri,
        fileName: String,
        igrejasCadastradas: List<String>,
        funcoesBanco: Set<String>,
        horarioMissaRepo: HorarioMissaRepository? = null,
        igrejaId: Long? = null
    ): ResultadoProcessamentoGrade {
        Log.i(TAG, "Processando PDF via PdfRenderer + OCR local: $fileName")

        return withContext(Dispatchers.IO) {
            val pfd = context.contentResolver.openFileDescriptor(uri, "r")
                ?: throw IllegalStateException("Não foi possível abrir PDF: $fileName")

            val renderer = PdfRenderer(pfd)
            val todasCaixas = mutableListOf<OcrLocal.CaixaTexto>()
            var larguraMax = 0
            var alturaMax = 0

            try {
                val pageCount = renderer.pageCount.coerceAtMost(10) // Máx 10 páginas
                for (pageIndex in 0 until pageCount) {
                    val page = renderer.openPage(pageIndex)
                    // Renderiza em ~2x DPI (72 * 2 = 144 DPI)
                    val scale = 2.0f
                    val width = (page.width * scale).toInt()
                    val height = (page.height * scale).toInt()
                    larguraMax = maxOf(larguraMax, width)
                    alturaMax = maxOf(alturaMax, height)

                    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                    // OCR na página renderizada
                    val resultadoOcr = OcrLocal.processarBitmap(bitmap)
                    todasCaixas.addAll(resultadoOcr.caixas)

                    bitmap.recycle()
                    page.close()
                }
            } finally {
                renderer.close()
                pfd.close()
            }

            if (todasCaixas.isEmpty()) {
                return@withContext ResultadoProcessamentoGrade.Erro("Nenhum texto detectado no PDF.")
            }

            // Reconstrói grade mesclando todas as páginas
            val gradeEscala = ReconstrutorDeGrade.reconstruir(
                caixas = todasCaixas,
                larguraImagem = larguraMax,
                alturaImagem = alturaMax
            )

            // Processa grade com pipeline unificado
            if (horarioMissaRepo != null && igrejaId != null) {
                ProcessadorGradeEscala.processarComGradeEscala(
                    gradeEscala = gradeEscala,
                    horarioMissaRepo = horarioMissaRepo,
                    igrejaId = igrejaId,
                    igrejasCadastradas = igrejasCadastradas,
                    funcoesBanco = funcoesBanco
                )
            } else {
                ProcessadorGradeEscala.processarComGradeEscala(
                    gradeEscala = gradeEscala,
                    igrejasCadastradas = igrejasCadastradas,
                    funcoesBanco = funcoesBanco
                )
            }
        }
    }

    /**
     * Processa CSV/Texto e retorna ResultadoProcessamentoGrade diretamente.
     */
    private suspend fun processarCsvOuTextoParaGrade(
        context: Context,
        uri: Uri,
        fileName: String,
        igrejasCadastradas: List<String>,
        funcoesBanco: Set<String>,
        horarioMissaRepo: HorarioMissaRepository? = null,
        igrejaId: Long? = null
    ): ResultadoProcessamentoGrade {
        Log.i(TAG, "Processando CSV/Texto: $fileName")

        val texto = context.contentResolver.openInputStream(uri)?.bufferedReader()?.readText()
            ?: throw IllegalStateException("Não foi possível ler o arquivo: $fileName")

        val linhas = com.aistudio.escala.importacao.csv.CsvReader.parsearTextoCsv(texto)

        if (linhas.isEmpty()) {
            return ResultadoProcessamentoGrade.Erro("Arquivo CSV vazio ou sem dados válidos.")
        }

        // Converte LinhaEscala direto para Grade (sem XLSX intermediário)
        val grade = linhasEscalaParaGrade(linhas)

        if (horarioMissaRepo != null && igrejaId != null) {
            return ProcessadorGradeEscala.processarComGradeEscala(
                gradeEscala = GradeEscala(grade, emptySet()),
                horarioMissaRepo = horarioMissaRepo,
                igrejaId = igrejaId,
                igrejasCadastradas = igrejasCadastradas,
                funcoesBanco = funcoesBanco
            )
        }
        return ProcessadorGradeEscala.processar(grade, igrejasCadastradas, funcoesBanco)
    }

    /**
     * Processa após usuário confirmar metadados na tela de complemento.
     */
    suspend fun processarComMetadadosConfirmados(
        detecao: ResultadoProcessamentoGrade.PrecisaMetadados,
        metadadosConfirmados: MetadadosEscala,
        funcoesBanco: Set<String> = emptySet(),
        horarioMissaRepo: HorarioMissaRepository? = null,
        igrejaId: Long? = null
    ): ResultadoProcessamentoGrade {
        if (horarioMissaRepo != null && igrejaId != null) {
            return ProcessadorGradeEscala.processarComMetadadosConfirmados(
                detecao = detecao,
                metadadosConfirmados = metadadosConfirmados,
                horarioMissaRepo = horarioMissaRepo,
                igrejaId = igrejaId,
                funcoesBanco = funcoesBanco
            )
        }
        return ProcessadorGradeEscala.processarComMetadadosConfirmados(detecao, metadadosConfirmados, funcoesBanco)
    }

    // ===== Conversão ParsedEscala → Grade Bruta =====

    private fun parsedEscalaParaGrade(parsed: ParsedEscala): List<List<String>> {
        val grade = mutableListOf<List<String>>()

        for (igreja in parsed.igrejas) {
            // Adiciona título da igreja como primeira linha (metadados)
            if (igreja.titulo != null) {
                grade.add(listOf(igreja.titulo!!))
            }
            if (igreja.coordenadores != null) {
                grade.add(listOf("Coordenadores: ${igreja.coordenadores}"))
            }

            // Cabeçalho: Nº | Serviço | Horário (se houver) | Datas...
            val cabecalho = mutableListOf<String>()
            cabecalho.add("Nº")
            cabecalho.add("Serviço")
            var temHorario = false
            for (posto in igreja.postos) {
                if (posto.horario.isNotBlank()) {
                    temHorario = true
                    break
                }
            }
            if (temHorario) cabecalho.add("Horário")
            cabecalho.addAll(igreja.datas)
            grade.add(cabecalho)

            // Linhas de dados: uma por posto
            for ((postoIdx, posto) in igreja.postos.withIndex()) {
                val linha = mutableListOf<String>()
                linha.add((postoIdx + 1).toString()) // Nº
                linha.add(posto.funcao) // Serviço
                if (temHorario) linha.add(posto.horario)
                // Preenche nomes por data
                for (data in igreja.datas) {
                    val escalacao = posto.escalacoes.find { it.data == data }
                    linha.add(escalacao?.pessoa ?: "")
                }
                grade.add(linha)
            }
        }

        return grade
    }

    // ===== Processadores por tipo =====

    private suspend fun processarImagem(context: Context, uri: Uri, fileName: String): ParsedEscala {
        Log.i(TAG, "Processando imagem via Gemini: $fileName")

        val imagemBytes = context.contentResolver.openInputStream(uri)?.readBytes()
            ?: throw IllegalStateException("Não foi possível ler a imagem: $fileName")

        val extrator = ExtratorEscala(FirebaseAiLogicGeminiClient())
        val resultado = extrator.extrair(context, imagemBytes)

        return when (resultado) {
            is ResultadoExtracao.Sucesso -> {
                Log.i(TAG, "Extração Gemini OK: ${resultado.linhas.size} linhas, CSV: ${resultado.csvPath}")

                // Converte LinhaEscala direto para ParsedEscala (sem XLSX intermediário)
                parsearCsv(resultado.linhas, fileName)
            }
            is ResultadoExtracao.Erro -> {
                throw IllegalStateException("Falha na extração por IA: ${resultado.tipo} - ${resultado.mensagemDetalhada}")
            }
        }
    }

    private suspend fun processarExcel(context: Context, uri: Uri, fileName: String): ParsedEscala {
        Log.i(TAG, "Processando Excel nativo: $fileName")

        val tempFile = File(context.cacheDir, "temp_${fileName}_${System.currentTimeMillis()}.xlsx")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(tempFile).use { output ->
                input.copyTo(output)
            }
        }

        return parsearXlsx(context, tempFile, fileName)
    }

    private suspend fun processarPdf(context: Context, uri: Uri, fileName: String): ParsedEscala {
        Log.i(TAG, "Processando PDF: $fileName")
        // TODO: Implementar conversão PDF → Imagem (usar PdfRenderer ou biblioteca externa)
        // Por enquanto, lança erro amigável
        throw IllegalArgumentException(
            "PDF ainda não suportado diretamente. Converta para imagem (print) ou Excel e tente novamente."
        )
    }

    private suspend fun processarCsvOuTexto(context: Context, uri: Uri, fileName: String): ParsedEscala {
        Log.i(TAG, "Processando CSV/Texto: $fileName")

        val texto = context.contentResolver.openInputStream(uri)?.bufferedReader()?.readText()
            ?: throw IllegalStateException("Não foi possível ler o arquivo: $fileName")

        // Parseia CSV para LinhaEscala
        val linhas = com.aistudio.escala.importacao.csv.CsvReader.parsearTextoCsv(texto)

        if (linhas.isEmpty()) {
            throw IllegalStateException("Arquivo CSV vazio ou sem dados válidos.")
        }

        // Converte LinhaEscala direto para ParsedEscala (sem XLSX intermediário)
        return parsearCsv(linhas, fileName)
    }

    // ===== Helpers =====

    private fun isImagem(mimeType: String): Boolean = mimeType.startsWith("image/")

    private fun isExcel(mimeType: String, fileName: String): Boolean {
        return mimeType == "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" ||
               mimeType == "application/vnd.ms-excel" ||
               fileName.lowercase().endsWith(".xlsx") ||
               fileName.lowercase().endsWith(".xls")
    }

    private fun isPdf(mimeType: String, fileName: String): Boolean {
        return mimeType == "application/pdf" || fileName.lowercase().endsWith(".pdf")
    }

    private fun isCsvOuTexto(mimeType: String, fileName: String): Boolean {
        return mimeType.startsWith("text/") ||
               fileName.lowercase().endsWith(".csv") ||
               fileName.lowercase().endsWith(".txt")
    }

    private fun formatarDataServico(data: LocalDate): String {
        val nomeDia = when (data.dayOfWeek.value) {
            1 -> "Segunda"
            2 -> "Terça"
            3 -> "Quarta"
            4 -> "Quinta"
            5 -> "Sexta"
            6 -> "Sábado"
            7 -> "Domingo"
            else -> ""
        }
        return "%s %02d".format(Locale.ROOT, nomeDia, data.dayOfMonth)
    }

    private fun converterCsvParaCsv(
        context: Context,
        linhas: List<LinhaEscala>,
        fileName: String
    ): File {
        return gerarCsvNoCache(context, linhas, fileName)
    }

    private fun parsearXlsx(context: Context, xlsxFile: File, fileName: String): ParsedEscala {
        val parsedEscala = parseXlsxFile(xlsxFile.absolutePath)

        val escalaComOrigem = if (parsedEscala.arquivoOrigem.isBlank()) {
            parsedEscala.copy(arquivoOrigem = fileName)
        } else {
            parsedEscala
        }

        // Limpa arquivo temporário
        xlsxFile.delete()

        return escalaComOrigem
    }

    private fun parsearCsv(linhas: List<LinhaEscala>, fileName: String): ParsedEscala {
        // Reusa a mesma lógica do XLSX: LinhaEscala -> Grade -> ParsedEscala
        val grade = linhasEscalaParaGrade(linhas)
        val parsedEscala = gradeParaParsedEscala(grade, fileName)
        return parsedEscala
    }

    private fun linhasEscalaParaGrade(linhas: List<LinhaEscala>): List<List<String>> {
        // Mesma estrutura que parsedEscalaParaGrade, mas a partir de LinhaEscala direto
        val grade = mutableListOf<List<String>>()

        // Agrupa por igreja e período (mês/ano) igual ao XlsxGenerator
        val grupos: Map<Pair<String, String>, List<LinhaEscala>> = linhas.groupBy { linha ->
            val ref = SqliteScheduleRepository.formatarPeriodoReferencia(linha.data)
            Pair(linha.igreja.trim(), ref)
        }

        for ((chave, linhasGrupo) in grupos) {
            val (nomeIgreja, periodoRef) = chave

            // Título da igreja
            grade.add(listOf("Escala da Comunidade $nomeIgreja - $periodoRef"))
            // Coordenadores (primeira ocorrência)
            // LinhaEscala não tem campo coordenadores; omite essa linha
            grade.add(listOf("")) // Linha vazia

            // Cabeçalho: Nº | Serviço | Horário (se houver) | Datas...
            val cabecalho = mutableListOf<String>()
            cabecalho.add("Nº")
            cabecalho.add("Serviço")
            var temHorario = false
            for (posto in linhasGrupo) {
                if (posto.horario != null && posto.horario.isNotBlank()) {
                    temHorario = true
                    break
                }
            }
            if (temHorario) cabecalho.add("Horário")

            // Coleta datas únicas ordenadas
            val datas = linhasGrupo.map { LocalDate.parse(it.data) }.distinct().sorted()
            val datasFormatadas = datas.map { formatarDataServico(it) }
            cabecalho.addAll(datasFormatadas)
            grade.add(cabecalho)

            // Agrupa por função + horário (posto único = função + horário)
            fun obterHorario(linha: LinhaEscala): String {
                val h = linha.horario
                if (h == null) return "00:00"
                val trimmed = h.trim()
                return if (trimmed.isNotBlank()) trimmed else "00:00"
            }

            val postosMap: Map<Pair<String, String>, Triple<String, String, MutableMap<LocalDate, String>>> = linhasGrupo.groupBy { linha ->
                Pair(linha.funcao.trim(), obterHorario(linha))
            }.mapValues { (chave, linhasPosto) ->
                val (funcao, horario) = chave
                val mapa = mutableMapOf<LocalDate, String>()
                for (linha in linhasPosto) {
                    val data = LocalDate.parse(linha.data)
                    mapa[data] = linha.nome.trim()
                }
                Triple(funcao, horario, mapa)
            }

            // Ordena postos pela primeira ocorrência na lista original
            val ordemOriginal: List<Pair<String, String>> = linhasGrupo.map { linha ->
                Pair(linha.funcao.trim(), obterHorario(linha))
            }.distinct()
            val postosOrdenados = ordemOriginal.mapNotNull { postosMap[it] }

            // Linhas de dados: uma por posto
            for ((postoIdx, posto) in postosOrdenados.withIndex()) {
                val linha = mutableListOf<String>()
                linha.add((postoIdx + 1).toString()) // Nº
                linha.add(posto.first) // Função
                if (temHorario) linha.add(posto.second) // Horário
                // Preenche nomes por data
                for (data in datas) {
                    val escalacao = posto.third[data]
                    linha.add(escalacao ?: "")
                }
                grade.add(linha)
            }
        }

        return grade
    }

    private fun gradeParaParsedEscala(grade: List<List<String>>, fileName: String): ParsedEscala {
        // Reusa o parser XLSX existente criando CSV temporário e parseando
        // Mas para evitar complexidade, usamos o parseXlsxFile com um arquivo CSV convertido
        // Como parseXlsxFile espera XLSX, criamos um wrapper simples
        // Na prática, o legacy pipeline usa ParsedEscala apenas para UI de revisão antiga
        // Aqui criamos estrutura mínima compatível
        val igrejas = mutableListOf<ParsedIgreja>()
        var i = 0
        while (i < grade.size) {
            val linha = grade[i]
            if (linha.firstOrNull()?.startsWith("Escala da Comunidade ") == true) {
                val titulo = linha[0]
                val coordenadores = if (i + 1 < grade.size && grade[i + 1][0].startsWith("Coordenadores: ")) {
                    grade[i + 1][0].removePrefix("Coordenadores: ").trim()
                } else null
                var headerIdx = i + 2
                if (headerIdx < grade.size && grade[headerIdx].isEmpty()) headerIdx++ // pula linha vazia
                if (headerIdx >= grade.size) break
                val header = grade[headerIdx]
                val temHorario = header.size > 2 && header[2] == "Horário"
                val dataStartIdx = if (temHorario) 3 else 2
                val datas = header.drop(dataStartIdx)
                val postos = mutableListOf<ParsedPosto>()
                var rowIdx = headerIdx + 1
                while (rowIdx < grade.size) {
                    val row = grade[rowIdx]
                    if (row.firstOrNull()?.startsWith("Escala da Comunidade ") == true) break
                    if (row.size < dataStartIdx) { rowIdx++; continue }
                    val funcao = row.getOrNull(1) ?: ""
                    val horario = if (temHorario) row.getOrNull(2)?.ifBlank { null } else null
                    val escalacoes = mutableListOf<ParsedEscalacao>()
                    for (idx in datas.indices) {
                        val nome = row.getOrNull(dataStartIdx + idx) ?: ""
                        if (nome.isNotBlank()) {
                            escalacoes.add(ParsedEscalacao(data = datas[idx], pessoa = nome))
                        }
                    }
                    if (funcao.isNotBlank()) {
                        postos.add(ParsedPosto(funcao = funcao, horario = horario ?: "", escalacoes = escalacoes))
                    }
                    rowIdx++
                }
                igrejas.add(ParsedIgreja(
                    nome = titulo.removePrefix("Escala da Comunidade ").split(" - ").firstOrNull() ?: "Igreja",
                    titulo = titulo,
                    coordenadores = coordenadores,
                    datas = datas,
                    postos = postos
                ))
                i = rowIdx
            } else {
                i++
            }
        }
        // Extrai período do primeiro grupo (formato: "Escala da Comunidade X - YYYY-MM")
        val periodo = igrejas.firstOrNull()?.titulo?.split(" - ")?.getOrNull(1) ?: "desconhecido"
        return ParsedEscala(periodo = periodo, arquivoOrigem = fileName, igrejas = igrejas)
    }

    /**
     * Limpa arquivos temporários de processamento.
     */
    fun limparTemporarios(context: Context) {
        try {
            val cacheDir = context.cacheDir
            val arquivos = cacheDir.listFiles { _, name ->
                name.startsWith("temp_") && name.endsWith(".xlsx") ||
                name.startsWith("escala_extraida_") && name.endsWith(".csv") ||
                name.contains("_") && name.endsWith(".xlsx") && name.contains("XlsxGenerator")
            }
            arquivos?.forEach { it.delete() }
            ExtratorEscala().limparCsvsTemporarios(context)
        } catch (e: Exception) {
            Log.w(TAG, "Falha ao limpar temporários: ${e.message}")
        }
    }
}