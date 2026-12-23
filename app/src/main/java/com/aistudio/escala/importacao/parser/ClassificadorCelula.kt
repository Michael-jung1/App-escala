package com.aistudio.escala.importacao.parser

import com.aistudio.escala.importacao.dados.LinhaEscala

/**
 * Valores especiais encontrados em células de escala e sua interpretação.
 */
enum class ValorEspecial {
    POSTO_SEM_USO,    // "------", "—", "-" → posto existe mas não será usado nessa data
    VAGO,             // célula vazia → posto vago, ninguém escalado
    A_DEFINIR,        // "A definir" → pendente de definição
    NORMAL            // qualquer outro texto → nome de pessoa
}

/**
 * Resultado da classificação de um valor de célula.
 */
data class CelulaClassificada(
    val valorOriginal: String,
    val tipo: ValorEspecial,
    val nomePessoa: String? = null,     // só preenchido se tipo == NORMAL
    val observacao: String = ""         // ex: "posto sem uso nessa data"
)

/**
 * Classificador puro de valores de célula.
 * Não descarta linhas; converte para representação que ValidadorEscala/banco já suportam.
 */
object ClassificadorCelula {

    private val POSTO_SEM_USO_PATTERNS = setOf("------", "—", "-", "–", "---", "===", "===")
    private val A_DEFINIR_PATTERNS = setOf("a definir", "a definir.", "a definir...", "tbd", "pendente", "por definir")

    /**
     * Classifica o conteúdo de uma célula da planilha.
     */
    fun classificar(valor: String): CelulaClassificada {
        val limpo = valor.trim()
        val lower = limpo.lowercase()

        // 1. Posto sem uso: traços, hífens longos
        if (POSTO_SEM_USO_PATTERNS.contains(lower) || lower.matches(Regex("^[-–—_=]{3,}$"))) {
            return CelulaClassificada(
                valorOriginal = valor,
                tipo = ValorEspecial.POSTO_SEM_USO,
                observacao = "Posto não utilizado nessa data"
            )
        }

        // 2. Vago: célula vazia
        if (limpo.isBlank()) {
            return CelulaClassificada(
                valorOriginal = valor,
                tipo = ValorEspecial.VAGO,
                observacao = "Vago (ninguém escalado)"
            )
        }

        // 3. A definir
        if (A_DEFINIR_PATTERNS.contains(lower)) {
            return CelulaClassificada(
                valorOriginal = valor,
                tipo = ValorEspecial.A_DEFINIR,
                observacao = "Pendente de definição"
            )
        }

        // 4. Nome normal
        return CelulaClassificada(
            valorOriginal = valor,
            tipo = ValorEspecial.NORMAL,
            nomePessoa = limpo
        )
    }

    /**
     * Converte classificação para LinhaEscala compatível com validador/banco.
     * Regras:
     * - POSTO_SEM_USO: não gera LinhaEscala (o posto existe mas não tem escalação nessa data)
     * - VAGO: gera LinhaEscala com nome = "" (vazio) → ValidadorEscala dará ERRO (nome obrigatório)
     *         CALLER deve decidir: pular, ou manter com nome="" para revisão humana
     * - A_DEFINIR: gera LinhaEscala com nome = "A definir" → ValidadorEscala aceita (nome não-vazio)
     *              mas CadastroRepository vai avisar que não está cadastrado
     * - NORMAL: gera LinhaEscala normal
     */
    fun paraLinhaEscala(
        classificada: CelulaClassificada,
        dataIso: String,
        horario: String?,
        igreja: String,
        funcao: String,
        confiancaPadrao: com.aistudio.escala.importacao.dados.Confianca = com.aistudio.escala.importacao.dados.Confianca.MEDIA
    ): LinhaEscala? {
        return when (classificada.tipo) {
            ValorEspecial.POSTO_SEM_USO -> null // Não cria linha; posto existe mas sem escalação
            ValorEspecial.VAGO -> LinhaEscala(
                data = dataIso,
                horario = horario,
                igreja = igreja,
                funcao = funcao,
                nome = "", // Vazio → ValidadorEscala marcará ERRO; UI deve permitir preencher
                confianca = confiancaPadrao,
                observacao = "Vago — preencher na revisão"
            )
            ValorEspecial.A_DEFINIR -> LinhaEscala(
                data = dataIso,
                horario = horario,
                igreja = igreja,
                funcao = funcao,
                nome = "A definir",
                confianca = com.aistudio.escala.importacao.dados.Confianca.BAIXA,
                observacao = "Pendente de definição"
            )
            ValorEspecial.NORMAL -> LinhaEscala(
                data = dataIso,
                horario = horario,
                igreja = igreja,
                funcao = funcao,
                nome = classificada.nomePessoa!!,
                confianca = confiancaPadrao,
                observacao = ""
            )
        }
    }
}