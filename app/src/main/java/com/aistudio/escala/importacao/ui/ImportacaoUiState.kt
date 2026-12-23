package com.aistudio.escala.importacao.ui

import com.aistudio.escala.importacao.dados.ConflitoEscala
import com.aistudio.escala.importacao.dados.LinhaEscala
import com.aistudio.escala.importacao.dados.ResumoGravacao
import com.aistudio.escala.importacao.dados.TipoErro
import com.aistudio.escala.importacao.parser.MetadadosEscala
import com.aistudio.escala.importacao.parser.ResultadoProcessamentoGrade
import com.aistudio.escala.importacao.parser.ResolvedorDatas
import com.aistudio.escala.importacao.validacao.RelatorioValidacao

/**
 * Estados da interface do usuário do fluxo de importação.
 */
sealed interface ImportacaoUiState {
    /**
     * Estado inicial aguardando o usuário tocar em escanear/importar.
     */
    data object Ocioso : ImportacaoUiState

    /**
     * O scanner de documentos do ML Kit está em execução ou aguardando captura.
     */
    data object Escaneando : ImportacaoUiState

    /**
     * Imagem sendo redimensionada, enviada à IA e processada em CSV intermediário.
     */
    data class Processando(
        val etapa: String = "Analisando escala com inteligência artificial..."
    ) : ImportacaoUiState

    /**
     * Tela principal de revisão humana:
     * Exibe a lista de linhas editáveis, relatório de validação reativo (erros e avisos),
     * detecção de substituições e seletor de igreja.
     */
    data class Revisando(
        val linhas: List<LinhaEscala>,
        val relatorio: RelatorioValidacao,
        val csvPath: String,
        val podeImportar: Boolean,
        val conflitos: List<ConflitoEscala> = emptyList(),
        val igrejasCadastradas: List<String> = emptyList(),
        val avisosPostoComHorario: List<String> = emptyList(),
        val igrejaNomeParaId: Map<String, Long> = emptyMap()
    ) : ImportacaoUiState

    /**
     * Gravação final sendo executada determinística no SQLite via ScheduleRepository.
     */
    data object Importando : ImportacaoUiState

    /**
     * Fluxo concluído com sucesso e dados salvos no SQLite.
     * Exibe o resumo detalhado: inseridos, atualizados e substituídos.
     */
    data class Concluido(
        val resumo: ResumoGravacao
    ) : ImportacaoUiState

    /**
     * Erro amigável apresentado ao usuário com opção de reescanear ou tentar novamente.
     */
    data class Erro(
        val mensagemAmigavel: String,
        val tipo: TipoErro? = null
    ) : ImportacaoUiState

    /**
     * Aguardando usuário complementar metadados essenciais (igreja, mês/ano, horários)
     * antes de prosseguir para validação/revisão.
     */
    data class ComplementandoMetadados(
        val detecao: ResultadoProcessamentoGrade.PrecisaMetadados,
        val metadadosParciais: MetadadosEscala
    ) : ImportacaoUiState
}
