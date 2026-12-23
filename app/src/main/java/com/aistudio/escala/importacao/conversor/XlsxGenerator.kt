package com.aistudio.escala.importacao.conversor

import android.content.Context
import android.util.Log
import com.aistudio.escala.importacao.dados.LinhaEscala
import com.aistudio.escala.importacao.repositorio.SqliteScheduleRepository
import com.aistudio.escala.util.DateUtils
import org.apache.poi.ss.usermodel.BorderStyle
import org.apache.poi.ss.usermodel.CellStyle
import org.apache.poi.ss.usermodel.FillPatternType
import org.apache.poi.ss.usermodel.Font
import org.apache.poi.ss.usermodel.HorizontalAlignment
import org.apache.poi.ss.usermodel.IndexedColors
import org.apache.poi.ss.usermodel.Row
import org.apache.poi.ss.usermodel.Sheet
import org.apache.poi.ss.usermodel.Workbook
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.util.Locale

/**
 * Gera arquivo .xlsx padronizado no formato esperado pelo [XlsxScheduleParser].
 *
 * FORMATO DA PLANILHA INTERNA (uma aba por igreja):
 * - Linha 0: Título da escala (ex: "Escala da Comunidade São José - Setembro de 2026")
 * - Linha 1: Coordenadores (ex: "Gabrielly Cardoso e Gustavo Henrique")
 * - Linha 2: Vazia (separação)
 * - Linha 3: Header - Col A: "Serviço", Col B: "Horário", Col C+: Datas ("Domingo 06", "Quarta 09"...)
 * - Linhas 4+: Uma linha por posto/função
 *   - Col A: Função (ex: "Missal")
 *   - Col B: Horário (ex: "19:00")
 *   - Col C+: Nomes nas datas correspondentes
 *
 * O [XlsxScheduleParser] lê este formato exato.
 */
object XlsxGenerator {
    private const val TAG = "XlsxGenerator"
    private const val COL_SERVICO = 0     // Coluna A = "Serviço/Função"
    private const val COL_HORARIO = 1     // Coluna B = "Horário"
    private const val FIRST_DATA_COL = 2  // Coluna C = primeira data

    /**
     * Gera .xlsx a partir de linhas de escala já validadas.
     *
     * @param context Contexto para acessar cache
     * @param linhas Linhas de escala (vindas do Gemini ou CSV) - devem ter data ISO "YYYY-MM-DD" e horario "HH:mm"
     * @param nomeArquivo Nome base do arquivo (sem extensão)
     * @return File do .xlsx gerado no cache
     */
    @Suppress("UNUSED_PARAMETER")
    fun gerarXlsx(
        context: Context,
        linhas: List<LinhaEscala>,
        nomeArquivo: String
    ): File {
        val workbook = XSSFWorkbook()

        // Estilos
        val headerStyle = criarEstiloCabecalho(workbook)
        val tituloStyle = criarEstiloTitulo(workbook)
        val coordenadoresStyle = criarEstiloCoordenadores(workbook)
        val dataStyle = criarEstiloData(workbook)
        val normalStyle = criarEstiloNormal(workbook)

        // Agrupa por igreja e período (mês/ano)
        val grupos = linhas.groupBy { linha ->
            val ref = SqliteScheduleRepository.formatarPeriodoReferencia(linha.data)
            Pair(linha.igreja.trim(), ref)
        }

        for ((chave, linhasGrupo) in grupos) {
            val (nomeIgreja, periodoRef) = chave
            val sheet = workbook.createSheet(sanitizeSheetName(nomeIgreja))

            // Prepara dados da aba
            val dadosAba = prepararDadosAba(linhasGrupo)

            // Escreve aba
            escreverAba(
                sheet = sheet,
                nomeIgreja = nomeIgreja,
                periodoRef = periodoRef,
                dados = dadosAba,
                headerStyle = headerStyle,
                tituloStyle = tituloStyle,
                coordenadoresStyle = coordenadoresStyle,
                dataStyle = dataStyle,
                normalStyle = normalStyle
            )

            // Ajusta largura das colunas
            val lastCol = FIRST_DATA_COL + (dadosAba.datasFormatadas.lastIndex).coerceAtLeast(0)
            for (i in 0..lastCol) {
                sheet.autoSizeColumn(i)
                val width = sheet.getColumnWidth(i)
                if (width < 256 * 12) sheet.setColumnWidth(i, 256 * 12)
                if (width > 256 * 40) sheet.setColumnWidth(i, 256 * 40)
            }
        }

        // Salva no cache
        val cacheDir = context.cacheDir
        val outputFile = File(cacheDir, "${nomeArquivo}_${System.currentTimeMillis()}.xlsx")

        FileOutputStream(outputFile).use { fos ->
            workbook.write(fos)
        }
        workbook.close()

        Log.d(TAG, "XLSX gerado: ${outputFile.absolutePath} (${outputFile.length()} bytes)")
        return outputFile
    }

    /**
     * Prepara estrutura de dados por aba: datas ordenadas + postos com horários e escalações.
     */
    private data class DadosAba(
        val datas: List<LocalDate>,                         // Datas ordenadas
        val datasFormatadas: List<String>,                  // "Domingo 06", "Quarta 09"...
        val postos: List<PostoComEscalacoes>                // Função + horário + mapa data->nome
    )

    private data class PostoComEscalacoes(
        val funcao: String,
        val horario: String,                                // Horário padrão do posto (ex: "19:00")
        val escalacoesPorData: Map<LocalDate, String>       // data -> pessoa
    )

    private fun prepararDadosAba(linhas: List<LinhaEscala>): DadosAba {
        // Coleta todas as datas únicas e ordena
        val datasSet = linhas.map { LocalDate.parse(it.data) }.distinct().sorted()
        val datasFormatadas = datasSet.map { formatarDataServico(it) }

        // Função auxiliar para obter horário com fallback
        fun obterHorario(linha: LinhaEscala): String {
            val h = linha.horario
            if (h == null) return "00:00"
            val trimmed = h.trim()
            return if (trimmed.isNotBlank()) trimmed else "00:00"
        }

        // Agrupa por função + horário (posto único = função + horário)
        val postosMap = linhas.groupBy { linha ->
            Pair(linha.funcao.trim(), obterHorario(linha))
        }.mapValues { (chave, linhasPosto) ->
            val (funcao, horario) = chave
            val mapa = mutableMapOf<LocalDate, String>()
            for (linha in linhasPosto) {
                val data = LocalDate.parse(linha.data)
                mapa[data] = linha.nome.trim()
            }
            PostoComEscalacoes(funcao = funcao, horario = horario, escalacoesPorData = mapa)
        }

        // Ordena postos pela primeira ocorrência na lista original (preserva ordem da planilha)
        val ordemOriginal = linhas.map { linha ->
            Pair(linha.funcao.trim(), obterHorario(linha))
        }.distinct()
        val postosOrdenados = ordemOriginal.mapNotNull { postosMap[it] }

        return DadosAba(datasSet, datasFormatadas, postosOrdenados)
    }

    private fun escreverAba(
        sheet: Sheet,
        nomeIgreja: String,
        periodoRef: String,
        dados: DadosAba,
        headerStyle: CellStyle,
        tituloStyle: CellStyle,
        coordenadoresStyle: CellStyle,
        dataStyle: CellStyle,
        normalStyle: CellStyle
    ) {
        var rowIdx = 0

        // Linha 0: Título da escala
        var row = sheet.createRow(rowIdx)
        var cell = row.createCell(COL_SERVICO)
        cell.setCellValue("Escala da Comunidade $nomeIgreja - $periodoRef")
        cell.cellStyle = tituloStyle
        val lastDataCol = FIRST_DATA_COL + (dados.datasFormatadas.lastIndex).coerceAtLeast(0)
        if (dados.datasFormatadas.isNotEmpty()) {
            sheet.addMergedRegion(
                org.apache.poi.ss.util.CellRangeAddress(rowIdx, rowIdx, COL_SERVICO, lastDataCol)
            )
        }
        rowIdx++

        // Linha 1: Coordenadores
        row = sheet.createRow(rowIdx)
        cell = row.createCell(COL_SERVICO)
        cell.setCellValue("Coordenadores: ")
        cell.cellStyle = coordenadoresStyle
        if (dados.datasFormatadas.isNotEmpty()) {
            sheet.addMergedRegion(
                org.apache.poi.ss.util.CellRangeAddress(rowIdx, rowIdx, COL_SERVICO, lastDataCol)
            )
        }
        rowIdx++

        // Linha 2: Vazia (separação)
        sheet.createRow(rowIdx)
        rowIdx++

        // Linha 3: Header da tabela
        row = sheet.createRow(rowIdx)
        // Coluna A: "Serviço"
        cell = row.createCell(COL_SERVICO)
        cell.setCellValue("Serviço")
        cell.cellStyle = headerStyle
        // Coluna B: "Horário"
        cell = row.createCell(COL_HORARIO)
        cell.setCellValue("Horário")
        cell.cellStyle = headerStyle
        // Colunas C+: Datas formatadas
        dados.datasFormatadas.forEachIndexed { idx, dataFmt ->
            cell = row.createCell(FIRST_DATA_COL + idx)
            cell.setCellValue(dataFmt)
            cell.cellStyle = headerStyle
        }
        rowIdx++

        // Linhas 4+: Postos/Funções
        for (posto in dados.postos) {
            row = sheet.createRow(rowIdx)
            // Coluna A: Função
            cell = row.createCell(COL_SERVICO)
            cell.setCellValue(posto.funcao)
            cell.cellStyle = normalStyle
            // Coluna B: Horário
            cell = row.createCell(COL_HORARIO)
            cell.setCellValue(posto.horario)
            cell.cellStyle = normalStyle
            // Colunas C+: Nomes por data
            dados.datas.forEachIndexed { idx, data ->
                cell = row.createCell(FIRST_DATA_COL + idx)
                val nome = posto.escalacoesPorData[data] ?: ""
                cell.setCellValue(nome)
                cell.cellStyle = normalStyle
            }
            rowIdx++
        }
    }

    // ===== Estilos =====

    private fun criarEstiloCabecalho(workbook: Workbook): CellStyle {
        val style = workbook.createCellStyle()
        val font = workbook.createFont()
        font.bold = true
        font.color = IndexedColors.WHITE.index
        font.fontHeightInPoints = 11
        style.setFont(font)
        style.setFillForegroundColor(IndexedColors.DARK_BLUE.index)
        style.fillPattern = FillPatternType.SOLID_FOREGROUND
        style.alignment = HorizontalAlignment.CENTER
        style.setBorderBottom(BorderStyle.THIN)
        style.setBorderTop(BorderStyle.THIN)
        style.setBorderLeft(BorderStyle.THIN)
        style.setBorderRight(BorderStyle.THIN)
        return style
    }

    private fun criarEstiloTitulo(workbook: Workbook): CellStyle {
        val style = workbook.createCellStyle()
        val font = workbook.createFont()
        font.bold = true
        font.fontHeightInPoints = 14
        font.color = IndexedColors.DARK_BLUE.index
        style.setFont(font)
        style.alignment = HorizontalAlignment.CENTER
        return style
    }

    private fun criarEstiloCoordenadores(workbook: Workbook): CellStyle {
        val style = workbook.createCellStyle()
        val font = workbook.createFont()
        font.italic = true
        font.fontHeightInPoints = 11
        font.color = IndexedColors.GREY_50_PERCENT.index
        style.setFont(font)
        style.alignment = HorizontalAlignment.LEFT
        return style
    }

    private fun criarEstiloData(workbook: Workbook): CellStyle {
        val style = workbook.createCellStyle()
        val font = workbook.createFont()
        font.bold = true
        font.fontHeightInPoints = 10
        style.setFont(font)
        style.alignment = HorizontalAlignment.CENTER
        style.setBorderBottom(BorderStyle.THIN)
        style.setBorderTop(BorderStyle.THIN)
        style.setBorderLeft(BorderStyle.THIN)
        style.setBorderRight(BorderStyle.THIN)
        return style
    }

    private fun criarEstiloNormal(workbook: Workbook): CellStyle {
        val style = workbook.createCellStyle()
        val font = workbook.createFont()
        font.fontHeightInPoints = 11
        style.setFont(font)
        style.alignment = HorizontalAlignment.LEFT
        style.setBorderBottom(BorderStyle.THIN)
        style.setBorderTop(BorderStyle.THIN)
        style.setBorderLeft(BorderStyle.THIN)
        style.setBorderRight(BorderStyle.THIN)
        return style
    }

    // ===== Utilitários =====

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

    private fun sanitizeSheetName(name: String): String {
        var clean = name.replace(Regex("""[\[\]\*\?/\\]"""), "")
        if (clean.length > 31) clean = clean.substring(0, 31)
        return clean.ifBlank { "Igreja" }
    }
}