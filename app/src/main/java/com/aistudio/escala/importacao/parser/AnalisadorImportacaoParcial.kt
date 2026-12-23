package com.aistudio.escala.importacao.parser

import com.aistudio.escala.importacao.dados.LinhaEscala
import com.aistudio.escala.importacao.repositorio.SqliteScheduleRepository

/**
 * Resumo do que uma importação parcial vai alterar no banco.
 */
data class ResumoImportacaoParcial(
    val igreja: String,
    val periodo: String,
    val datasNoArquivo: List<String>,           // Datas ISO que vêm no arquivo
    val novos: Int,                              // Quantas escalações serão INSERIDAS
    val alterados: Int,                          // Quantas existirão mas com nome diferente (SUBSTITUÍDOS)
    val semMudanca: Int,                         // Quantas já existem com mesmo nome (ATUALIZADOS)
    val postosAfetados: List<String>,            // Nomes dos postos que terão alguma mudança
    val avisos: List<String> = emptyList()       // Ex: "Modo substituir zera pessoa_user_id das linhas alteradas"
)

/**
 * Chave composta para indexar escalações existentes.
 */
data class ChaveEscalacao(
    val igreja: String,
    val periodo: String,
    val posto: String,
    val dataServico: String
)

/**
 * Representação leve de uma escalação existente no banco (para diff offline).
 */
data class EscalacaoExistente(
    val igreja: String,
    val periodo: String,
    val posto: String,
    val dataServico: String,
    val pessoaNome: String
) {
    val chave: ChaveEscalacao get() = ChaveEscalacao(igreja, periodo, posto, dataServico)
}

/**
 * Analisador puro de importação parcial (offline, sem I/O real).
 * Recebe as linhas do arquivo + snapshot do banco (via repositório) e calcula o que vai mudar.
 * NÃO grava nada; só calcula o diff para mostrar ao usuário ANTES de confirmar.
 */
object AnalisadorImportacaoParcial {

    /**
     * Calcula o resumo do que a importação vai fazer.
     * Requer acesso ao banco para ler escalações existentes → use versão suspend no ViewModel.
     * Esta versão pura recebe as escalações existentes já buscadas.
     */
    fun calcularResumo(
        linhasArquivo: List<LinhaEscala>,
        escalacoesExistentes: List<EscalacaoExistente>,
        mapaFuncoesHorarios: Map<LinhaEscala, String> // resultado de SqliteScheduleRepository.mapearNomesFuncoes
    ): List<ResumoImportacaoParcial> {

        // Agrupa linhas do arquivo por igreja+período
        val gruposArquivo = linhasArquivo.groupBy { l ->
            val ref = SqliteScheduleRepository.formatarPeriodoReferencia(l.data)
            Pair(l.igreja.trim(), ref)
        }

        // Índice de escalações existentes por (igreja, periodo, posto, data)
        val idxExistentes = escalacoesExistentes.associateBy { e -> e.chave }

        return gruposArquivo.map { (chave, linhasGrupo) ->
            val (igreja, periodo) = chave

            // Datas únicas no arquivo (formato nativo "Domingo 04")
            val datasNoArquivo = linhasGrupo
                .map { SqliteScheduleRepository.formatarDataServicoNativo(it.data) }
                .distinct()
                .sorted()

            var novos = 0
            var alterados = 0
            val semMudanca = 0
            val postosAfetados = mutableSetOf<String>()
            val avisos = mutableListOf<String>()

            for (linha in linhasGrupo) {
                val postoResolvido = mapaFuncoesHorarios[linha] ?: linha.funcao.trim()
                val dataNativa = SqliteScheduleRepository.formatarDataServicoNativo(linha.data)
                val chaveExistente = ChaveEscalacao(igreja.lowercase(), periodo, postoResolvido.lowercase(), dataNativa)

                val existente = idxExistentes[chaveExistente]
                if (existente == null) {
                    novos++
                    postosAfetados.add(postoResolvido)
                } else {
                    val mesmoNome = existente.pessoaNome.trim().equals(linha.nome.trim(), ignoreCase = true)
                    if (mesmoNome) {
                        // conta como semMudanca (ATUALIZADO mas mesmo nome)
                    } else {
                        alterados++
                        postosAfetados.add(postoResolvido)
                    }
                }
            }

            // Aviso sobre modo substituir
            if (alterados > 0) {
                avisos.add("As $alterados substituição(ões) zerarão o vinculo pessoa_user_id (campo fica NULL)")
            }

            ResumoImportacaoParcial(
                igreja = igreja,
                periodo = periodo,
                datasNoArquivo = datasNoArquivo,
                novos = novos,
                alterados = alterados,
                semMudanca = semMudanca,
                postosAfetados = postosAfetados.toList().sorted(),
                avisos = avisos
            )
        }
    }

    /**
     * Gera texto amigável para exibir na UI antes da confirmação.
     */
    fun gerarTextoResumo(resumos: List<ResumoImportacaoParcial>): String {
        if (resumos.isEmpty()) return "Nenhuma alteração detectada."

        return resumos.joinToString("\n\n") { r ->
            val partes = mutableListOf<String>()
            if (r.novos > 0) partes.add("${r.novos} nova(s)")
            if (r.alterados > 0) partes.add("${r.alterados} substituída(s)")
            if (r.semMudanca > 0) partes.add("${r.semMudanca} sem mudança")

            val datasStr = r.datasNoArquivo.joinToString(", ")
            val postosStr = r.postosAfetados.joinToString(", ")

            "Isto altera as datas [$datasStr] em <b>${r.igreja}</b> (${r.periodo}):\n" +
            "- Postos afetados: $postosStr\n" +
            "- ${partes.joinToString(", ")}\n" +
            r.avisos.joinToString("\n- ")
        }
    }
}