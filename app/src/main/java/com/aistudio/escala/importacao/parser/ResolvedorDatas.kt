package com.aistudio.escala.importacao.parser

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs

/**
 * Resultado da resolução de uma data textual ("Domingo 04") para LocalDate.
 */
data class DataResolvida(
    val data: LocalDate,
    val certa: Boolean,           // true = dia da semana bate com a data; false = inconsistente
    val inferida: Boolean,        // true = mês/ano não veio do arquivo, foi inferido
    val mensagem: String = ""     // Explicação para UI ("inferido — confirme", "dia da semana não bate")
)

/**
 * Resolvedor puro de datas textuais para LocalDate.
 * "Domingo 04" + mês/ano conhecido -> LocalDate + validação
 * "Sábado 24" sem mês/ano -> candidatos próximos (até 2 meses), marcados como inferidos
 */
object ResolvedorDatas {

    val REGEX_DATA_TEXTO = Regex("(?i)(domingo|segunda|ter[cç]a|quarta|quinta|sexta|s[aá]bado)\\s+(\\d{1,2})")
    private val MESES_PT = mapOf(
        "janeiro" to 1, "fevereiro" to 2, "março" to 3, "marco" to 3,
        "abril" to 4, "maio" to 5, "junho" to 6, "julho" to 7,
        "agosto" to 8, "setembro" to 9, "outubro" to 10,
        "novembro" to 11, "dezembro" to 12
    )

    private val DIAS_SEMANA_PT = mapOf(
        "domingo" to DayOfWeek.SUNDAY,
        "segunda" to DayOfWeek.MONDAY,
        "terça" to DayOfWeek.TUESDAY, "terca" to DayOfWeek.TUESDAY,
        "quarta" to DayOfWeek.WEDNESDAY,
        "quinta" to DayOfWeek.THURSDAY,
        "sexta" to DayOfWeek.FRIDAY,
        "sábado" to DayOfWeek.SATURDAY, "sabado" to DayOfWeek.SATURDAY
    )

    /**
     * Resolve uma data textual ("Domingo 04") com mês/ano conhecidos.
     * Valida se o dia da semana bate.
     */
    fun resolverComMesAno(
        dataTexto: String,
        mes: Int,
        ano: Int
    ): DataResolvida? {
        val match = REGEX_DATA_TEXTO.find(dataTexto.trim().lowercase(Locale.ROOT))
            ?: return null

        val diaSemanaStr = match.groupValues[1]
        val diaStr = match.groupValues[2]
        val dia = diaStr.toIntOrNull() ?: return null
        val diaSemanaEsperado = DIAS_SEMANA_PT[diaSemanaStr] ?: return null

        val data = try {
            LocalDate.of(ano, mes, dia)
        } catch (_: Exception) {
            return null
        }

        val diaSemanaReal = data.dayOfWeek
        val bate = diaSemanaReal == diaSemanaEsperado

        return DataResolvida(
            data = data,
            certa = bate,
            inferida = false,
            mensagem = if (bate) "" else "Dia da semana não confere (esperado $diaSemanaStr, calculado ${diaSemanaReal.getDisplayName(TextStyle.FULL, Locale.forLanguageTag("pt-BR"))})"
        )
    }

    /**
     * Gera candidatos de data para "Sábado 24" sem mês/ano.
     * Busca até 2 meses à frente/atrás da data atual.
     * Retorna lista ordenada por proximidade da data atual.
     */
    fun gerarCandidatos(dataTexto: String, dataReferencia: LocalDate = LocalDate.now()): List<DataResolvida> {
        val match = REGEX_DATA_TEXTO.find(dataTexto.trim().lowercase(Locale.ROOT))
            ?: return emptyList()

        val diaSemanaStr = match.groupValues[1]
        val diaStr = match.groupValues[2]
        val dia = diaStr.toIntOrNull() ?: return emptyList()
        val diaSemanaAlvo = DIAS_SEMANA_PT[diaSemanaStr] ?: return emptyList()

        val candidatos = mutableListOf<DataResolvida>()
        val inicio = dataReferencia.minusMonths(2).withDayOfMonth(1)
        val fim = dataReferencia.plusMonths(2).withDayOfMonth(1).plusMonths(1).minusDays(1)

        var dataAtual = inicio
        while (dataAtual <= fim) {
            if (dataAtual.dayOfMonth == dia && dataAtual.dayOfWeek == diaSemanaAlvo) {
                val diffDias = abs(java.time.temporal.ChronoUnit.DAYS.between(dataReferencia, dataAtual))
                candidatos.add(DataResolvida(
                    data = dataAtual,
                    certa = true,
                    inferida = true,
                    mensagem = "inferido — confirme (a $diffDias dia(s) de hoje)"
                ))
            }
            dataAtual = dataAtual.plusDays(1)
        }

        // Ordena por proximidade da data de referência
        return candidatos.sortedBy { abs(java.time.temporal.ChronoUnit.DAYS.between(dataReferencia, it.data)) }
    }

    /**
     * Extrai lista de datas do cabeçalho da planilha ("Domingo 04", "Quarta 07"...).
     */
    fun extrairDatasDoCabecalho(cabecalho: List<String>): List<String> {
        return cabecalho.mapNotNull { celula ->
            val match = REGEX_DATA_TEXTO.find(celula.trim().lowercase(Locale.ROOT))
            match?.value?.let { it.replaceFirstChar { it.uppercase(Locale.ROOT) } }
        }.distinct()
    }

    /**
     * Converte lista de datas textuais para LocalDates usando mês/ano conhecido.
     * Retorna mapa: dataTexto -> DataResolvida
     */
    fun resolverListaDatas(
        datasTexto: List<String>,
        mes: Int?,
        ano: Int?
    ): Map<String, DataResolvida> {
        val resultado = mutableMapOf<String, DataResolvida>()
        if (mes != null && ano != null) {
            for (dt in datasTexto) {
                resolverComMesAno(dt, mes, ano)?.let { resultado[dt] = it }
            }
        } else {
            // Sem mês/ano: marca todas como precisando de inferência
            for (dt in datasTexto) {
                resultado[dt] = DataResolvida(
                    data = LocalDate.now(), // placeholder
                    certa = false,
                    inferida = true,
                    mensagem = "Mês/ano não identificado no arquivo — selecione o período"
                )
            }
        }
        return resultado
    }
}