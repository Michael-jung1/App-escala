package com.aistudio.escala.importacao.parser

import com.aistudio.escala.importacao.dados.LinhaEscala
import com.aistudio.escala.util.SearchUtils

/**
 * Resultado da normalização de uma função.
 */
data class FuncaoNormalizada(
    val original: String,
    val canonica: String,           // Nome padronizado (chave do dicionário)
    val conhecida: Boolean,         // true = achou no dicionário; false = original mantido
    val sugerida: String? = null    // Se conhecida=false, pode sugerir similar
)

/**
 * Chave composta para agrupamento de postos.
 */
data class ChavePosto(
    val igreja: String,
    val periodo: String,
    val funcao: String,
    val horario: String
)

/**
 * Normalizador extensível de funções litúrgicas.
 * Dicionário de equivalências alinhado com postos existentes no banco.
 */
object NormalizadorFuncoes {

    // Dicionário canônico: chave = nome padronizado, valor = lista de variações aceitas
    private val DICIONARIO: Map<String, List<String>> = mapOf(
        "Acendimento de Vela" to listOf("acendimento velas", "acendimento de vela", "acender velas", "velas"),
        "Pós-Comunhão" to listOf("pós comunhão", "pos comunhao", "pós-comunhão", "pos-comunhao", "pos comunhao"),
        "Guardião" to listOf("guardiã", "guardiãs", "guardioes", "guardiães", "guarda"),
        "Coordenador" to listOf("coordenadora", "coordenador do dia", "coordenadora do dia", "coord do dia"),
        "Turíbolo" to listOf("turibulo", "turíbolo", "incenso", "thurifer", "turifer"),
        "Cerimoniário" to listOf("cerimoniaria", "cerimoniária", "cerimoniario", "mestre de cerimônias", "mestre de cerimonias"),
        "Sineta" to listOf("sino", "campainha"),
        "Tocha" to listOf("tochas", "candle bearer", "cirial"),
        "Naveta" to listOf("navetinha", "incenso naveta"),
        "Missal" to listOf("missal romano", "livro da missa"),
        "Cruz" to listOf("cruz processional", "cruz paroquial", "crucifero", "crucífero"),
        "Liturgia" to listOf("leitor", "leituras", "salmista", "animador"),
        "Ofertório" to listOf("ofertorio", "oferta", "ofertas", "apresentação das ofertas"),
        "Salmista" to listOf("salmo", "cantor"),
        "Leitor" to listOf("leitura", "1ª leitura", "2ª leitura", "primeira leitura", "segunda leitura"),
        "Animador" to listOf("animador de canto", "cantor", "música", "musica"),
        "Acólito" to listOf("acolito", "ajudante", "ministro do altar"),
        "Coroinha" to listOf("coroinha", "acólito mirim", "acolito mirim")
    )

    // Inverso: variação -> canônica (para lookup O(1))
    private val VARIACAO_PARA_CANONICA: Map<String, String> = DICIONARIO.flatMap { (canonica, variacoes) ->
        variacoes.map { SearchUtils.normalizarTexto(it) to canonica }
    }.toMap()

    /**
     * Normaliza uma função lida do arquivo.
     * Retorna canônica se achar no dicionário; senão mantém original e marca para revisão.
     */
    fun normalizar(funcaoOriginal: String): FuncaoNormalizada {
        val limpa = funcaoOriginal.trim()
        if (limpa.isBlank()) {
            return FuncaoNormalizada(original = funcaoOriginal, canonica = "", conhecida = false, sugerida = "Função vazia")
        }

        val normalizada = SearchUtils.normalizarTexto(limpa)
        val canonica = VARIACAO_PARA_CANONICA[normalizada]

        if (canonica != null) {
            return FuncaoNormalizada(
                original = funcaoOriginal,
                canonica = canonica,
                conhecida = true
            )
        }

        // Não achou: sugere a mais próxima por Levenshtein (distância <= 2)
        val sugerida = VARIACAO_PARA_CANONICA.keys
            .mapNotNull { chave ->
                val dist = calcularLevenshtein(normalizada, chave)
                if (dist <= 2) Pair(dist, VARIACAO_PARA_CANONICA[chave]!!) else null
            }
            .sortedBy { it.first }
            .firstOrNull()?.second

        return FuncaoNormalizada(
            original = funcaoOriginal,
            canonica = limpa, // Mantém original como canônica
            conhecida = false,
            sugerida = sugerida?.let { "Função não reconhecida — sugerido: $it" }
        )
    }

    /**
     * Normaliza lista de funções, detectando repetições e numerando (Sineta 1, Sineta 2...).
     * Mantém ordem original.
     */
    fun normalizarListaPreservandoOrdem(funcoes: List<String>): List<FuncaoNormalizada> {
        val contadores = mutableMapOf<String, Int>()
        val resultado = mutableListOf<FuncaoNormalizada>()

        for (f in funcoes) {
            val norm = normalizar(f)
            val base = if (norm.conhecida) norm.canonica else norm.original.trim()

            // Conta ocorrências da mesma função base
            val count = contadores.getOrPut(base) { 0 } + 1
            contadores[base] = count

            val canonicaFinal = if (count > 1) "$base $count" else base
            resultado.add(norm.copy(canonica = canonicaFinal))
        }

        return resultado
    }

    /**
     * Aplica normalização a uma lista de LinhaEscala, atualizando a função.
     * Também trata postos repetidos: mesma função+horário+igreja+período vira "Função 1", "Função 2".
     */
    fun aplicarEmLinhas(linhas: List<LinhaEscala>): List<LinhaEscala> {
        // Primeiro normaliza cada função individualmente
        val linhasNormalizadas = linhas.map { linha ->
            val norm = normalizar(linha.funcao)
            linha.copy(funcao = norm.canonica)
        }

        // Depois detecta postos repetidos (mesma igreja+período+função+horário) e numera
        // Isso espelha a lógica do SqliteScheduleRepository.mapearNomesFuncoes
        val agrupado = linhasNormalizadas.groupBy { l ->
            val ref = com.aistudio.escala.importacao.repositorio.SqliteScheduleRepository.formatarPeriodoReferencia(l.data)
            val horario = l.horario?.trim() ?: ""
            ChavePosto(l.igreja.trim().lowercase(), ref, l.funcao.trim().lowercase(), horario)
        }

        return linhasNormalizadas.map { linha ->
            val ref = com.aistudio.escala.importacao.repositorio.SqliteScheduleRepository.formatarPeriodoReferencia(linha.data)
            val horario = linha.horario?.trim() ?: ""
            val chave = ChavePosto(linha.igreja.trim().lowercase(), ref, linha.funcao.trim().lowercase(), horario)
            val grupo = agrupado[chave] ?: emptyList()

            // Se há múltiplos horários para mesma função, o SqliteScheduleRepository já embute horário no posto
            // Aqui só precisamos numerar se a função EXATA (sem horário) se repete no mesmo horário
            val mesmasFuncaoMesmoHorario = grupo.filter { it.funcao.trim().lowercase() == linha.funcao.trim().lowercase() && (it.horario?.trim() ?: "") == horario }
            if (mesmasFuncaoMesmoHorario.size > 1) {
                val index = mesmasFuncaoMesmoHorario.indexOf(linha) + 1
                return@map linha.copy(funcao = "${linha.funcao} $index")
            }
            linha
        }
    }

    private fun calcularLevenshtein(s1: String, s2: String): Int {
        val dp = Array(s1.length + 1) { IntArray(s2.length + 1) }
        for (i in 0..s1.length) dp[i][0] = i
        for (j in 0..s2.length) dp[0][j] = j
        for (i in 1..s1.length) {
            for (j in 1..s2.length) {
                val cost = if (s1[i - 1] == s2[j - 1]) 0 else 1
                dp[i][j] = minOf(dp[i - 1][j] + 1, dp[i][j - 1] + 1, dp[i - 1][j - 1] + cost)
            }
        }
        return dp[s1.length][s2.length]
    }

    /**
     * Permite estender o dicionário em tempo de execução (ex.: config do usuário).
     */
    fun adicionarEquivalencia(canonica: String, variacoes: List<String>) {
        // Em produção, isso gravaria em preferences/banco.
        // Por enquanto, apenas log.
        // TODO: persistir em DataStore/SharedPreferences
    }
}