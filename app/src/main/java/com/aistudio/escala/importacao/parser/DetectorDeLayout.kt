package com.aistudio.escala.importacao.parser

import com.aistudio.escala.importacao.dados.LinhaEscala

/**
 * Classificador puro do tipo de grade de escala encontrada no documento.
 */
enum class TipoLayout {
    MATRIZ_MULTI_DATA,   // Formato A: Nº | Serviço | várias datas, com título e coordenadores
    MATRIZ_CURTA,        // Formato B: Serviço | "Sábado 24" | "Domingo 25", sem igreja/mês/horário
    LISTA_SIMPLES        // Formato C: Nº | Função | Nome, sem data/igreja, com "A definir"
}

/**
 * Resultado da detecção de layout com metadados extraídos.
 */
data class ResultadoDetecaoLayout(
    val tipo: TipoLayout,
    val cabecalhoDetectado: List<String> = emptyList(),   // Linha de cabeçalho limpa (sem rótulos de planilha)
    val linhasDados: List<List<String>> = emptyList(),    // Linhas de dados já filtradas
    val metadados: MetadadosEscala = MetadadosEscala()
)

/**
 * Metadados extraídos do cabeçalho/título da escala.
 * Campos nulos = não encontrado / não inferido.
 */
data class MetadadosEscala(
    val igreja: String? = null,
    val mes: Int? = null,
    val ano: Int? = null,
    val datas: List<String> = emptyList(),           // Datas brutas do cabeçalho (ex: "Domingo 04")
    val horarioPorData: Map<String, String> = emptyMap(), // data -> horario (se houver coluna horário)
    val coordenadores: String? = null,
    val tituloOriginal: String? = null
)

/**
 * Detector puro de layout de planilha de escala.
 * Não faz I/O, não usa rede, não usa IA.
 */
object DetectorDeLayout {

    private val REGEX_LETRAS_COLUNA = Regex("^[A-Z]$")
    private val REGEX_NUMERO_LINHA = Regex("^\\d+$")
    private val REGEX_DATA_CABECALHO = Regex("(?i)(domingo|segunda|ter[cç]a|quarta|quinta|sexta|s[aá]bado)\\s+\\d{1,2}")
    private val REGEX_TITULO_ESCALA = Regex("(?i)escala\\s+(da\\s+)?(comunidade|par[oó]quia|santu[aá]rio|capela)\\s+.+\\d{4}")
    private val REGEX_COORDENADORES = Regex("(?i)coordenador(es)?\\s*[:\\-]?\\s*.+")
    private val REGEX_MES_ANO = Regex("(?i)(janeiro|fevereiro|mar[cç]o|abril|maio|junho|julho|agosto|setembro|outubro|novembro|dezembro)\\s+(?:de\\s+)?(\\d{4})")
    private val REGEX_N_COLUNA = Regex("(?i)^n[º°]?$")

    /**
     * Classifica a grade bruta (lista de linhas, cada linha = lista de células) em um dos 3 layouts.
     * Remove rótulos de planilha (A,B,C... / 1,2,3...), colunas "Nº" e linhas decorativas.
     */
    fun detectar(gradeBruta: List<List<String>>): ResultadoDetecaoLayout {
        if (gradeBruta.isEmpty()) {
            return ResultadoDetecaoLayout(TipoLayout.LISTA_SIMPLES)
        }

        // 1. Remove primeira linha se for rótulos de colunas (A, B, C...)
        var grade = removerRotulosColunas(gradeBruta)

        // 2. Remove primeira coluna se for números de linha (1, 2, 3...)
        grade = removerNumerosLinha(grade)

        // 3. Remove linhas totalmente vazias ou decorativas (só traços, asteriscos, etc.)
        grade = filtrarLinhasDecorativas(grade)

        if (grade.isEmpty()) {
            return ResultadoDetecaoLayout(TipoLayout.LISTA_SIMPLES)
        }

        // 4. Extrai metadados do topo (título, coordenadores, mês/ano)
        val metadados = extrairMetadados(grade)

        // 5. Identifica linha de cabeçalho real (onde estão as datas ou "Serviço"/"Função")
        val (indiceCabecalho, cabecalho) = identificarCabecalho(grade)
        val linhasDados = if (indiceCabecalho >= 0) grade.drop(indiceCabecalho + 1) else grade

        // 6. Remove coluna "Nº" se presente
        val (cabecalhoLimpo, linhasLimpas) = removerColunaNumero(cabecalho, linhasDados)

        // 7. Classifica o layout
        val tipo = classificarLayout(cabecalhoLimpo, linhasLimpas, metadados)

        return ResultadoDetecaoLayout(
            tipo = tipo,
            cabecalhoDetectado = cabecalhoLimpo,
            linhasDados = linhasLimpas,
            metadados = metadados
        )
    }

    private fun removerRotulosColunas(grade: List<List<String>>): List<List<String>> {
        if (grade.isEmpty()) return grade
        val primeiraLinha = grade.first()
        val ehRotuloColuna = primeiraLinha.all { it.trim().matches(REGEX_LETRAS_COLUNA) }
        return if (ehRotuloColuna) grade.drop(1) else grade
    }

    private fun removerNumerosLinha(grade: List<List<String>>): List<List<String>> {
        if (grade.isEmpty()) return grade
        val primeiraColuna = grade.map { it.firstOrNull() ?: "" }
        val ehNumerosLinha = primeiraColuna.all { it.trim().matches(REGEX_NUMERO_LINHA) }
        if (!ehNumerosLinha) return grade
        return grade.map { it.drop(1) }
    }

    private fun filtrarLinhasDecorativas(grade: List<List<String>>): List<List<String>> {
        return grade.filter { linha ->
            val texto = linha.joinToString(" ").trim().lowercase()
            // Remove linhas que são só separadores (---, ===, ***, etc.)
            !texto.matches(Regex("^[\\-\\=\\*\\_\\s]+$")) &&
            // Remove linhas "Coordenador do dia" que são rodapé
            !texto.contains("coordenador do dia") &&
            // Mantém se tiver pelo menos um conteúdo não-vazio significativo
            linha.any { it.trim().isNotBlank() }
        }
    }

    private fun extrairMetadados(grade: List<List<String>>): MetadadosEscala {
        var igreja: String? = null
        var mes: Int? = null
        var ano: Int? = null
        var coordenadores: String? = null
        var tituloOriginal: String? = null
        val datasCabecalho = mutableListOf<String>()

        // Varre as primeiras 8 linhas procurando metadados
        for (linha in grade.take(8)) {
            val textoLinha = linha.joinToString(" ").trim()

            // Título da escala -> extrai igreja + mês/ano
            if (igreja == null && textoLinha.matches(REGEX_TITULO_ESCALA)) {
                tituloOriginal = textoLinha
                // Ex: "Escala da Comunidade São José - Outubro de 2026"
                val partes = textoLinha.split(" - ")
                if (partes.size >= 2) {
                    // Igreja: "Escala da Comunidade São José" -> "São José"
                    val parteIgreja = partes[0]
                        .replace(Regex("(?i)escala\\s+(da\\s+)?(comunidade|par[oó]quia|santu[aá]rio|capela)\\s+"), "")
                        .trim()
                    if (parteIgreja.isNotBlank()) igreja = parteIgreja

                    // Mês/ano: "Outubro de 2026"
                    val matchMesAno = REGEX_MES_ANO.find(partes[1])
                    if (matchMesAno != null) {
                        val (mesStr, anoStr) = extrairMesAno(matchMesAno.value)
                        mes = mesStr
                        ano = anoStr.toIntOrNull()
                    }
                }
            }

            // Linha de coordenadores
            if (coordenadores == null && textoLinha.matches(REGEX_COORDENADORES)) {
                coordenadores = textoLinha.replace(Regex("(?i)coordenador(es)?\\s*[:\\-]?\\s*"), "").trim()
            }
        }

        return MetadadosEscala(
            igreja = igreja,
            mes = mes,
            ano = ano,
            coordenadores = coordenadores,
            tituloOriginal = tituloOriginal
        )
    }

    private fun extrairMesAno(texto: String): Pair<Int?, String> {
        val meses = mapOf(
            "janeiro" to 1, "fevereiro" to 2, "março" to 3, "marco" to 3,
            "abril" to 4, "maio" to 5, "junho" to 6, "julho" to 7,
            "agosto" to 8, "setembro" to 9, "outubro" to 10,
            "novembro" to 11, "dezembro" to 12
        )
        val lower = texto.lowercase()
        for ((mesStr, mesNum) in meses) {
            if (lower.contains(mesStr)) {
                val anoMatch = Regex("\\d{4}").find(texto)
                return Pair(mesNum, anoMatch?.value ?: "")
            }
        }
        return Pair(null, "")
    }

    private fun identificarCabecalho(grade: List<List<String>>): Pair<Int, List<String>> {
        for ((i, linha) in grade.withIndex()) {
            val texto = linha.joinToString(" ").lowercase()
            // Cabeçalho tem "serviço", "função", "posto" ou ≥2 colunas com nomes de dia
            val temPalavraChave = linha.any { it.lowercase() in setOf("serviço", "servico", "função", "funcao", "posto", "nº", "n") }
            val temDatas = linha.count { REGEX_DATA_CABECALHO.matches(it.trim().lowercase()) } >= 2
            if (temPalavraChave || temDatas) {
                return Pair(i, linha)
            }
        }
        return Pair(-1, emptyList())
    }

    private fun removerColunaNumero(cabecalho: List<String>, linhas: List<List<String>>): Pair<List<String>, List<List<String>>> {
        val idxN = cabecalho.indexOfFirst { REGEX_N_COLUNA.matches(it.trim().lowercase()) }
        if (idxN < 0) return Pair(cabecalho, linhas)
        val cabecalhoNovo = cabecalho.filterIndexed { i, _ -> i != idxN }
        val linhasNovas = linhas.map { it.filterIndexed { i, _ -> i != idxN } }
        return Pair(cabecalhoNovo, linhasNovas)
    }

    private fun classificarLayout(
        cabecalho: List<String>,
        linhas: List<List<String>>,
        metadados: MetadadosEscala
    ): TipoLayout {
        val cabecalhoLower = cabecalho.map { it.lowercase() }

        // MATRIZ_MULTI_DATA: tem coluna "Serviço"/"Função" + ≥2 datas no cabeçalho + título/igreja/mês
        val temColunaFuncao = cabecalhoLower.any { it in setOf("serviço", "servico", "função", "funcao", "posto") }
        val qtdDatasCabecalho = cabecalho.count { REGEX_DATA_CABECALHO.matches(it.trim().lowercase()) }
        val temIgrejaOuMes = metadados.igreja != null || metadados.mes != null

        if (temColunaFuncao && qtdDatasCabecalho >= 2 && temIgrejaOuMes) {
            return TipoLayout.MATRIZ_MULTI_DATA
        }

        // MATRIZ_CURTA: tem "Serviço"/"Função" + 2-3 datas, mas SEM igreja/mês/horário
        if (temColunaFuncao && qtdDatasCabecalho >= 1 && qtdDatasCabecalho <= 3 && !temIgrejaOuMes) {
            return TipoLayout.MATRIZ_CURTA
        }

        // LISTA_SIMPLES: só "Nº | Função | Nome" ou similar, sem datas no cabeçalho
        return TipoLayout.LISTA_SIMPLES
    }
}