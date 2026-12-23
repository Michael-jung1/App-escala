package com.aistudio.escala.importacao.conversor

import com.aistudio.escala.data.ParsedEscala
import com.aistudio.escala.data.ParsedEscalacao
import com.aistudio.escala.data.ParsedIgreja
import com.aistudio.escala.data.ParsedPosto
import com.aistudio.escala.importacao.dados.Confianca
import com.aistudio.escala.importacao.dados.LinhaEscala
import com.aistudio.escala.util.DateUtils
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * Converte [ParsedEscala] (resultado do XlsxScheduleParser) para [List<LinhaEscala>]
 * para uso na validação/revisão e importação no SQLite.
 *
 * LÓGICA DE CONVERSÃO DE DATAS:
 * - ParsedEscala tem: periodo (ex: "Setembro de 2026"), igrejas[i].datas (ex: ["Domingo 06", "Quarta 09"])
 * - ParsedPosto tem: escalacoes com data (ex: "Domingo 06") e pessoa
 * - Precisamos converter "Domingo 06" + "Setembro de 2026" → "2026-09-06" (ISO)
 */
object ParsedToLinhaConverter {

    private val ISO_FORMAT = DateTimeFormatter.ISO_LOCAL_DATE

    /**
     * Converte ParsedEscala completo para lista de LinhaEscala.
     *
     * @param parsedEscala Resultado do parser do .xlsx
     * @return Lista de linhas prontas para validação/revisão
     */
    fun converter(parsedEscala: ParsedEscala): List<LinhaEscala> {
        val linhas = mutableListOf<LinhaEscala>()

        for (igreja in parsedEscala.igrejas) {
            // Mapa: data formatada ("Domingo 06") → LocalDate
            val mapaDataParaLocalDate = construirMapaDatas(igreja.datas, parsedEscala.periodo)

            for (posto in igreja.postos) {
                for (escalacao in posto.escalacoes) {
                    val localDate = mapaDataParaLocalDate[escalacao.data]
                    if (localDate == null) continue

                    val dataIso = localDate.format(ISO_FORMAT)
                    val horario = posto.horario.ifBlank { "00:00" }

                    linhas.add(LinhaEscala(
                        data = dataIso,
                        horario = horario,
                        igreja = igreja.nome,
                        funcao = posto.funcao,
                        nome = escalacao.pessoa,
                        confianca = Confianca.MEDIA, // Default, será ajustado na revisão
                        observacao = ""
                    ))
                }
            }
        }

        return linhas
    }

    /**
     * Constrói mapa de "Domingo 06" → LocalDate usando o período de referência.
     */
    private fun construirMapaDatas(datasFormatadas: List<String>, periodo: String): Map<String, LocalDate> {
        val mapa = mutableMapOf<String, LocalDate>()
        val anoMes = extrairAnoMesDoPeriodo(periodo)

        for (dataFmt in datasFormatadas) {
            val localDate = parseDataFormatada(dataFmt, anoMes)
            if (localDate != null) {
                mapa[dataFmt] = localDate
            }
        }

        return mapa
    }

    /**
     * Extrai ano e mês do período (ex: "Setembro de 2026" → Pair(2026, 9)).
     */
    private fun extrairAnoMesDoPeriodo(periodo: String): Pair<Int, Int> {
        val meses = mapOf(
            "janeiro" to 1, "fevereiro" to 2, "março" to 3, "marco" to 3,
            "abril" to 4, "maio" to 5, "junho" to 6, "julho" to 7,
            "agosto" to 8, "setembro" to 9, "outubro" to 10,
            "novembro" to 11, "dezembro" to 12
        )

        val lower = periodo.lowercase()
        for ((mesStr, mesNum) in meses) {
            if (lower.contains(mesStr)) {
                val anoMatch = Regex("20[2-3][0-9]").find(periodo)
                val ano = anoMatch?.value?.toInt() ?: LocalDate.now().year
                return Pair(ano, mesNum)
            }
        }

        // Fallback: mês/ano atual
        val now = LocalDate.now()
        return Pair(now.year, now.monthValue)
    }

    /**
     * Parseia "Domingo 06" sabendo o mês/ano alvo.
     */
    private fun parseDataFormatada(dataFmt: String, anoMes: Pair<Int, Int>): LocalDate? {
        val (ano, mes) = anoMes
        val lower = dataFmt.lowercase().trim()

        // Extrai número do dia
        val diaMatch = Regex("\\d+").find(dataFmt)
        val dia = diaMatch?.value?.toIntOrNull() ?: return null

        // Valida dia válido para o mês
        return try {
            LocalDate.of(ano, mes, dia)
        } catch (e: Exception) {
            null
        }
    }
}