package com.aistudio.escala.importacao.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.aistudio.escala.data.ParsedEscala
import com.aistudio.escala.importacao.captura.ImageResizer
import com.aistudio.escala.importacao.conversor.EscalaDocumentManager
import com.aistudio.escala.importacao.conversor.ParsedToLinhaConverter
import com.aistudio.escala.importacao.dados.CadastroRepository
import com.aistudio.escala.importacao.dados.Confianca
import com.aistudio.escala.importacao.dados.HorarioMissaRepository
import com.aistudio.escala.importacao.dados.LinhaEscala
import com.aistudio.escala.importacao.dados.MockHorarioMissaRepository
import com.aistudio.escala.importacao.dados.MockScheduleRepository
import com.aistudio.escala.importacao.dados.ResultadoExtracao
import com.aistudio.escala.importacao.dados.ScheduleRepository
import com.aistudio.escala.importacao.dados.TipoErro
import com.aistudio.escala.importacao.extracao.ExtratorEscala
import com.aistudio.escala.importacao.extracao.FirebaseAiLogicGeminiClient
import com.aistudio.escala.importacao.parser.MetadadosEscala
import com.aistudio.escala.importacao.parser.ProcessadorGradeEscala
import com.aistudio.escala.importacao.parser.ResolvedorDatas
import com.aistudio.escala.importacao.parser.ResultadoProcessamentoGrade
import com.aistudio.escala.parser.XlsxScheduleParser
import com.aistudio.escala.importacao.repositorio.SqliteScheduleRepository
import com.aistudio.escala.importacao.validacao.ValidadorEscala
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.time.LocalDate

/**
 * ViewModel gerenciador do fluxo determinístico de importação da escala:
 * 1. Captura e compressão de imagem (ImageResizer)
 * 2. Extração via IA com Firebase AI Logic padrão (FirebaseAiLogicGeminiClient)
 * 3. Geração de CSV intermediário em UTF-8 com BOM
 * 4. Validação pura com relatório de erros e avisos
 * 5. Detecção de substituições e avisos de agregação de horário em posto
 * 6. Edição com estado local debounce/perda de foco na UI
 * 7. Exportação de CSV via FileProvider
 * 8. Gravação determinística no SQLite via ScheduleRepository
 * 9. Limpeza de arquivos residuais no cache (privacidade e segurança)
 */
class ImportacaoViewModel(
    private val extratorEscala: ExtratorEscala = ExtratorEscala(FirebaseAiLogicGeminiClient()),
    private val validadorEscala: ValidadorEscala = ValidadorEscala(),
    private val scheduleRepository: ScheduleRepository = MockScheduleRepository(),
    val horarioMissaRepository: HorarioMissaRepository = MockHorarioMissaRepository(),
    private val cadastroRepository: CadastroRepository? = null
) : ViewModel() {

    companion object {
        private const val TAG = "ImportacaoViewModel"
    }

    /**
     * Busca o ID da igreja pelo nome, usando o ScheduleRepository (se for SqliteScheduleRepository).
     */
    private suspend fun obterIgrejaIdPorNome(nomeIgreja: String): Long? {
        return try {
            (scheduleRepository as? com.aistudio.escala.importacao.repositorio.SqliteScheduleRepository)?.run {
                listarIgrejasCadastradas().find { it.second == nomeIgreja }?.first
            }
        } catch (e: Exception) {
            Log.w(TAG, "Erro ao buscar ID da igreja '$nomeIgreja': ${e.message}")
            null
        }
    }

    private val _uiState = MutableStateFlow<ImportacaoUiState>(ImportacaoUiState.Ocioso)
    val uiState: StateFlow<ImportacaoUiState> = _uiState.asStateFlow()

    private var arquivoImagemTemporario: File? = null
    private var arquivoCsvTemporario: File? = null

    /**
     * Inicia o fluxo de scanner de documento.
     */
    fun iniciarCaptura() {
        _uiState.value = ImportacaoUiState.Escaneando
    }

    /**
     * Processa a foto escaneada pelo ML Kit Document Scanner usando OCR local (ML Kit):
     * 1. Redimensiona preservando proporção (lado maior <= 2048 px) e comprime em JPEG 85.
     * 2. Executa OCR local on-device (ML Kit Text Recognition) → Grade de texto.
     * 3. Reconstrói grade (clustering linhas/colunas) → GradeEscala com celulasIncertas.
     * 4. Pipeline unificado: GradeEscala → ProcessadorGradeEscala → LinhaEscala.
     * 5. Gera .xlsx intermediário padronizado (XlsxGenerator) — auditoria e revisão humana.
     * 6. Valida e abre a tela de revisão humana.
     */
    fun processarImagemCapturada(context: Context, imageUri: Uri) {
        viewModelScope.launch {
            _uiState.value = ImportacaoUiState.Processando("Otimizando imagem para leitura...")

            // 1. Redimensionamento e compressão
            val resultadoProcessamento = try {
                ImageResizer.processarEComprimir(context, imageUri)
            } catch (e: Exception) {
                Log.e(TAG, "Falha ao processar e comprimir imagem", e)
                null
            }
            if (resultadoProcessamento == null) {
                _uiState.value = ImportacaoUiState.Erro(
                    "Não foi possível processar a imagem escaneada. Tente novamente.",
                    TipoErro.IMAGEM_ILEGIVEL
                )
                return@launch
            }

            arquivoImagemTemporario = resultadoProcessamento.tempFile

            _uiState.value = ImportacaoUiState.Processando("Executando OCR local...")

            // 2. Usa novo pipeline unificado via EscalaDocumentManager (OCR local)
            val igrejasCadastradas = try {
                (scheduleRepository as? SqliteScheduleRepository)?.listarIgrejasCadastradas()?.map { it.second }
                    ?: emptyList()
            } catch (e: Exception) { emptyList() }

            val funcoesBanco = try {
                (scheduleRepository as? SqliteScheduleRepository)?.listarFuncoesExistentes() ?: emptySet()
            } catch (e: Exception) { emptySet() }

            // Primeira passada: processa sem repositório de horários para obter metadados (incluindo nome da igreja)
            var resultado = EscalaDocumentManager.processarParaGrade(
                context = context,
                uri = imageUri,
                igrejasCadastradas = igrejasCadastradas,
                funcoesBanco = funcoesBanco
            )

            // Se sucesso e temos nome da igreja, busca ID e reprocessa com repositório de horários
            if (resultado is ResultadoProcessamentoGrade.Sucesso) {
                val nomeIgreja = resultado.metadados.igreja
                if (nomeIgreja != null) {
                    val igrejaId = obterIgrejaIdPorNome(nomeIgreja)
                    if (igrejaId != null) {
                        _uiState.value = ImportacaoUiState.Processando("Aplicando horários padrão da igreja...")
                        resultado = EscalaDocumentManager.processarParaGrade(
                            context = context,
                            uri = imageUri,
                            igrejasCadastradas = igrejasCadastradas,
                            funcoesBanco = funcoesBanco,
                            horarioMissaRepo = horarioMissaRepository,
                            igrejaId = igrejaId
                        )
                    }
                }
            }

            when (resultado) {
                is ResultadoProcessamentoGrade.Sucesso -> {
                    _uiState.value = ImportacaoUiState.Processando("Gerando CSV para revisão...")

                    // Gera .csv intermediário para auditoria/revisão (evita dependência AWT do POI)
                    val csvFile = try {
                        gerarCsvNoCache(context, resultado.linhas, "escala_importada")
                    } catch (e: Exception) {
                        Log.e(TAG, "Falha ao gerar CSV intermediário", e)
                        _uiState.value = ImportacaoUiState.Erro(
                            "Erro ao gerar arquivo para revisão. Tente novamente.",
                            TipoErro.DESCONHECIDO
                        )
                        return@launch
                    }

                    arquivoCsvTemporario = csvFile

                    _uiState.value = ImportacaoUiState.Processando("Validando dados...")
                    revalidarLinhasEAtualizarUi(context, resultado.linhas, csvFile.absolutePath)
                }
                is ResultadoProcessamentoGrade.PrecisaMetadados -> {
                    // Mostra tela para complementar metadados
                    _uiState.value = ImportacaoUiState.ComplementandoMetadados(
                        detecao = resultado,
                        metadadosParciais = resultado.metadadosParciais
                    )
                }
                is ResultadoProcessamentoGrade.Erro -> {
                    _uiState.value = ImportacaoUiState.Erro(
                        mensagemAmigavel = resultado.mensagem,
                        tipo = TipoErro.RESPOSTA_INVALIDA
                    )
                }
            }
        }
    }

    /**
     * Processa um arquivo já parseado (Excel, PDF, CSV, etc.) vindo do seletor de arquivos.
     * Novo pipeline: ParsedEscala → Grade bruta → ProcessadorGradeEscala →
     *   - Sucesso: LinhaEscala → Validação → Revisão
     *   - PrecisaMetadados: Tela ComplementoMetadados → Validação → Revisão
     */
    fun processarArquivoImportado(context: Context, parsedEscala: ParsedEscala) {
        viewModelScope.launch {
            _uiState.value = ImportacaoUiState.Processando("Analisando estrutura da planilha...")

            // Converte ParsedEscala para grade bruta
            val grade = parsedEscalaParaGrade(parsedEscala)

            // Busca igrejas e funções do banco para sugestões/alinhamento
            val igrejasCadastradas = try {
                (scheduleRepository as? SqliteScheduleRepository)?.listarIgrejasCadastradas()?.map { it.second }
                    ?: emptyList()
            } catch (e: Exception) { emptyList() }

            val funcoesBanco = try {
                (scheduleRepository as? SqliteScheduleRepository)?.listarFuncoesExistentes() ?: emptySet()
            } catch (e: Exception) { emptySet() }

            // Primeira passada: processa sem repositório de horários para obter metadados
            var resultado = ProcessadorGradeEscala.processar(grade, igrejasCadastradas, funcoesBanco)

            // Se sucesso e temos nome da igreja, busca ID e reprocessa com repositório de horários
            if (resultado is ResultadoProcessamentoGrade.Sucesso) {
                val nomeIgreja = resultado.metadados.igreja
                if (nomeIgreja != null) {
                    val igrejaId = obterIgrejaIdPorNome(nomeIgreja)
                    if (igrejaId != null) {
                        _uiState.value = ImportacaoUiState.Processando("Aplicando horários padrão da igreja...")
                        resultado = ProcessadorGradeEscala.processarComHorariosPadrao(
                            gradeBruta = grade,
                            horarioMissaRepo = horarioMissaRepository,
                            igrejaId = igrejaId,
                            igrejasCadastradas = igrejasCadastradas,
                            funcoesBanco = funcoesBanco
                        )
                    }
                }
            }

            when (resultado) {
                is ResultadoProcessamentoGrade.Sucesso -> {
                    _uiState.value = ImportacaoUiState.Processando("Gerando CSV para revisão...")

                    // Gera .csv intermediário para auditoria/revisão (evita dependência AWT do POI)
                    val csvFile = try {
                        gerarCsvNoCache(context, resultado.linhas, "escala_importada")
                    } catch (e: Exception) {
                        Log.e(TAG, "Falha ao gerar CSV intermediário", e)
                        _uiState.value = ImportacaoUiState.Erro(
                            "Erro ao gerar arquivo para revisão. Tente novamente.",
                            TipoErro.DESCONHECIDO
                        )
                        return@launch
                    }

                    arquivoCsvTemporario = csvFile

                    _uiState.value = ImportacaoUiState.Processando("Validando dados...")
                    revalidarLinhasEAtualizarUi(context, resultado.linhas, csvFile.absolutePath)
                }
                is ResultadoProcessamentoGrade.PrecisaMetadados -> {
                    // Mostra tela para complementar metadados
                    _uiState.value = ImportacaoUiState.ComplementandoMetadados(
                        detecao = resultado,
                        metadadosParciais = resultado.metadadosParciais
                    )
                }
                is ResultadoProcessamentoGrade.Erro -> {
                    _uiState.value = ImportacaoUiState.Erro(
                        mensagemAmigavel = resultado.mensagem,
                        tipo = TipoErro.RESPOSTA_INVALIDA
                    )
                }
            }
        }
    }

    /**
     * Converte ParsedEscala (do XlsxScheduleParser) para grade bruta (List<List<String>>)
     * compatível com ProcessadorGradeEscala.
     */
    private fun parsedEscalaParaGrade(parsed: ParsedEscala): List<List<String>> {
        val grade = mutableListOf<List<String>>()

        for (igreja in parsed.igrejas) {
            // Título e coordenadores como linhas de metadados
            if (igreja.titulo != null) {
                grade.add(listOf(igreja.titulo!!))
            }
            if (igreja.coordenadores != null) {
                grade.add(listOf("Coordenadores: ${igreja.coordenadores}"))
            }

            // Cabeçalho
            val cabecalho = mutableListOf<String>()
            cabecalho.add("Nº")
            cabecalho.add("Serviço")
            val temHorario = igreja.postos.any { it.horario.isNotBlank() }
            if (temHorario) cabecalho.add("Horário")
            cabecalho.addAll(igreja.datas)
            grade.add(cabecalho)

            // Linhas de dados
            for ((postoIdx, posto) in igreja.postos.withIndex()) {
                val linha = mutableListOf<String>()
                linha.add((postoIdx + 1).toString())
                linha.add(posto.funcao)
                if (temHorario) linha.add(posto.horario)
                for (data in igreja.datas) {
                    val escalacao = posto.escalacoes.find { it.data == data }
                    linha.add(escalacao?.pessoa ?: "")
                }
                grade.add(linha)
            }
        }

        return grade
    }

    /**
     * Chamado quando o usuário confirma os metadados na tela de complemento.
     */
    fun confirmarMetadados(context: Context, metadadosConfirmados: MetadadosEscala) {
        viewModelScope.launch {
            _uiState.value = ImportacaoUiState.Processando("Processando com metadados confirmados...")

            val estadoAtual = _uiState.value as? ImportacaoUiState.ComplementandoMetadados
                ?: return@launch

            // Primeira passada: processa sem repositório de horários
            var resultado = ProcessadorGradeEscala.processarComMetadadosConfirmados(
                detecao = estadoAtual.detecao,
                metadadosConfirmados = metadadosConfirmados
            )

            // Se sucesso e temos nome da igreja, busca ID e reprocessa com repositório de horários
            if (resultado is ResultadoProcessamentoGrade.Sucesso) {
                val nomeIgreja = resultado.metadados.igreja
                if (nomeIgreja != null) {
                    val igrejaId = obterIgrejaIdPorNome(nomeIgreja)
                    if (igrejaId != null) {
                        _uiState.value = ImportacaoUiState.Processando("Aplicando horários padrão da igreja...")
                        resultado = EscalaDocumentManager.processarComMetadadosConfirmados(
                            detecao = estadoAtual.detecao,
                            metadadosConfirmados = metadadosConfirmados,
                            horarioMissaRepo = horarioMissaRepository,
                            igrejaId = igrejaId
                        )
                    }
                }
            }

            when (resultado) {
                is ResultadoProcessamentoGrade.Sucesso -> {
                    _uiState.value = ImportacaoUiState.Processando("Gerando CSV para revisão...")

                    val csvFile = try {
                        gerarCsvNoCache(context, resultado.linhas, "escala_importada")
                    } catch (e: Exception) {
                        Log.e(TAG, "Falha ao gerar CSV intermediário", e)
                        _uiState.value = ImportacaoUiState.Erro(
                            "Erro ao gerar arquivo para revisão. Tente novamente.",
                            TipoErro.DESCONHECIDO
                        )
                        return@launch
                    }

                    arquivoCsvTemporario = csvFile
                    _uiState.value = ImportacaoUiState.Processando("Validando dados...")
                    revalidarLinhasEAtualizarUi(context, resultado.linhas, csvFile.absolutePath)
                }
                is ResultadoProcessamentoGrade.Erro -> {
                    _uiState.value = ImportacaoUiState.Erro(
                        mensagemAmigavel = resultado.mensagem,
                        tipo = TipoErro.RESPOSTA_INVALIDA
                    )
                }
                else -> {
                    // Não deve acontecer
                    _uiState.value = ImportacaoUiState.Erro(
                        "Erro inesperado ao processar metadados.",
                        TipoErro.DESCONHECIDO
                    )
                }
            }
        }
    }

    /**
     * Chamado pela tela de complemento de metadados para continuar o fluxo após confirmação.
     * Usa a detecção salva no estado (não o estado atual que pode ter mudado).
     */
    fun continuarComMetadadosConfirmados(context: Context, metadadosConfirmados: MetadadosEscala, detecao: ResultadoProcessamentoGrade.PrecisaMetadados) {
        viewModelScope.launch {
            _uiState.value = ImportacaoUiState.Processando("Processando com metadados confirmados...")

            // Primeira passada: processa sem repositório de horários
            var resultado = ProcessadorGradeEscala.processarComMetadadosConfirmados(
                detecao = detecao,
                metadadosConfirmados = metadadosConfirmados
            )

            // Se sucesso e temos nome da igreja, busca ID e reprocessa com repositório de horários
            if (resultado is ResultadoProcessamentoGrade.Sucesso) {
                val nomeIgreja = resultado.metadados.igreja
                if (nomeIgreja != null) {
                    val igrejaId = obterIgrejaIdPorNome(nomeIgreja)
                    if (igrejaId != null) {
                        _uiState.value = ImportacaoUiState.Processando("Aplicando horários padrão da igreja...")
                        resultado = EscalaDocumentManager.processarComMetadadosConfirmados(
                            detecao = detecao,
                            metadadosConfirmados = metadadosConfirmados,
                            horarioMissaRepo = horarioMissaRepository,
                            igrejaId = igrejaId
                        )
                    }
                }
            }

            when (resultado) {
                is ResultadoProcessamentoGrade.Sucesso -> {
                    _uiState.value = ImportacaoUiState.Processando("Gerando CSV para revisão...")

                    val csvFile = try {
                        gerarCsvNoCache(context, resultado.linhas, "escala_importada")
                    } catch (e: Exception) {
                        Log.e(TAG, "Falha ao gerar CSV intermediário", e)
                        _uiState.value = ImportacaoUiState.Erro(
                            "Erro ao gerar arquivo para revisão. Tente novamente.",
                            TipoErro.DESCONHECIDO
                        )
                        return@launch
                    }

                    arquivoCsvTemporario = csvFile
                    _uiState.value = ImportacaoUiState.Processando("Validando dados...")
                    revalidarLinhasEAtualizarUi(context, resultado.linhas, csvFile.absolutePath)
                }
                is ResultadoProcessamentoGrade.Erro -> {
                    _uiState.value = ImportacaoUiState.Erro(
                        mensagemAmigavel = resultado.mensagem,
                        tipo = TipoErro.RESPOSTA_INVALIDA
                    )
                }
                else -> {
                    _uiState.value = ImportacaoUiState.Erro(
                        "Erro inesperado ao processar metadados.",
                        TipoErro.DESCONHECIDO
                    )
                }
            }
        }
    }

    /**
     * Revalida a lista de linhas e atualiza o estado com relatório, conflitos e avisos de posto.
     *
     * REGENERA O .CSV INTERMEDIÁRIO no cache a partir das linhas atuais (edições na revisão)
     * para manter o arquivo de auditoria sincronizado com o que será gravado no SQLite.
     */
    private suspend fun revalidarLinhasEAtualizarUi(
        context: Context,
        linhas: List<LinhaEscala>,
        csvPath: String
    ) {
        val relatorio = validadorEscala.validar(linhas, cadastroRepository)

        // Regenera o .csv intermediário no cache com as linhas atuais (edições da revisão)
        withContext(Dispatchers.IO) {
            try {
                val novoCsv = gerarCsvNoCache(context, linhas, "escala_revisao")
                arquivoCsvTemporario = novoCsv
            } catch (e: Exception) {
                Log.w(TAG, "Falha não-crítica ao regenerar CSV em cache: ${e.message}")
            }
        }

        // Verifica conflitos com escalações já existentes na base de dados
        val conflitos = try {
            scheduleRepository.verificarConflitosExistentes(linhas)
        } catch (e: Exception) {
            Log.w(TAG, "Falha ao verificar conflitos prévios: ${e.message}")
            emptyList()
        }

        // Lista igrejas cadastradas se o repositório for SqliteScheduleRepository
        val igrejasCadastradas = try {
            (scheduleRepository as? SqliteScheduleRepository)?.listarIgrejasCadastradas()?.map { it.second }
                ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }

        // Mapa nome da igreja -> ID (para buscar horários padrão)
        val igrejaNomeParaId = try {
            (scheduleRepository as? SqliteScheduleRepository)?.listarIgrejasCadastradas()?.associate { it.second to it.first }
                ?: emptyMap()
        } catch (e: Exception) {
            emptyMap()
        }

        // Gera avisos quando postos embutem horário devido a horários distintos para a mesma função
        val avisosPostos = gerarAvisosPostoComHorario(linhas)

        _uiState.value = ImportacaoUiState.Revisando(
            linhas = linhas,
            relatorio = relatorio,
            csvPath = csvPath,
            podeImportar = relatorio.podeImportar,
            conflitos = conflitos,
            igrejasCadastradas = igrejasCadastradas,
            avisosPostoComHorario = avisosPostos,
            igrejaNomeParaId = igrejaNomeParaId
        )
    }

    private fun gerarAvisosPostoComHorario(linhas: List<LinhaEscala>): List<String> {
        val avisos = mutableListOf<String>()
        val agrupado = linhas.groupBy {
            val ref = SqliteScheduleRepository.formatarPeriodoReferencia(it.data)
            Triple(it.igreja.trim(), ref, it.funcao.trim())
        }

        for ((chave, grupo) in agrupado) {
            val (igreja, periodo, funcao) = chave
            val horarios = grupo.map { it.horario?.trim() ?: "" }.filter { it.isNotBlank() }.distinct()
            if (horarios.size > 1) {
                avisos.add("Na igreja '$igreja' ($periodo), a função '$funcao' possui ${horarios.size} horários distintos (${horarios.joinToString(", ")}). Postos específicos com horário serão criados (ex: '$funcao ${horarios.first()}').")
            }
        }
        return avisos
    }

    /**
     * Atualiza a lista completa de linhas com a edição consolidada (após foco ou debounce).
     */
    fun atualizarTodasLinhas(context: Context, novasLinhas: List<LinhaEscala>) {
        val estadoAtual = _uiState.value as? ImportacaoUiState.Revisando ?: return
        viewModelScope.launch {
            revalidarLinhasEAtualizarUi(context, novasLinhas, estadoAtual.csvPath)
        }
    }

    /**
     * Edita uma linha existente. Dispara revalidação e persistência de CSV.
     */
    fun editarLinha(context: Context, index: Int, novaLinha: LinhaEscala) {
        val estadoAtual = _uiState.value as? ImportacaoUiState.Revisando ?: return
        if (index !in estadoAtual.linhas.indices) return

        val novasLinhas = estadoAtual.linhas.toMutableList()
        novasLinhas[index] = novaLinha

        viewModelScope.launch {
            revalidarLinhasEAtualizarUi(context, novasLinhas, estadoAtual.csvPath)
        }
    }

    /**
     * Adiciona uma nova linha manual à tabela de revisão.
     */
    fun adicionarLinha(context: Context) {
        val estadoAtual = _uiState.value as? ImportacaoUiState.Revisando ?: return
        val dataPadrao = estadoAtual.linhas.lastOrNull()?.data?.ifBlank { LocalDate.now().toString() } ?: LocalDate.now().toString()
        val igrejaPadrao = estadoAtual.linhas.lastOrNull()?.igreja ?: ""

        val novaLinha = LinhaEscala(
            data = dataPadrao,
            horario = null, // Nullable: será preenchido na revisão ou pelo horário padrão da igreja
            igreja = igrejaPadrao,
            funcao = "",
            nome = "",
            confianca = Confianca.ALTA,
            observacao = "Adicionada manualmente"
        )

        val novasLinhas = estadoAtual.linhas + novaLinha
        viewModelScope.launch {
            revalidarLinhasEAtualizarUi(context, novasLinhas, estadoAtual.csvPath)
        }
    }

    /**
     * Remove uma linha da tabela de revisão.
     */
    fun removerLinha(context: Context, index: Int) {
        val estadoAtual = _uiState.value as? ImportacaoUiState.Revisando ?: return
        if (index !in estadoAtual.linhas.indices) return

        val novasLinhas = estadoAtual.linhas.toMutableList().apply { removeAt(index) }
        viewModelScope.launch {
            revalidarLinhasEAtualizarUi(context, novasLinhas, estadoAtual.csvPath)
        }
    }

    /**
     * Confirma a importação final das linhas validadas no banco de dados SQLite (Etapa B).
     */
    fun confirmarImportacaoFinal() {
        val estadoAtual = _uiState.value as? ImportacaoUiState.Revisando ?: return
        if (!estadoAtual.podeImportar) return

        viewModelScope.launch {
            _uiState.value = ImportacaoUiState.Importando

            val resultado = scheduleRepository.salvarEscala(estadoAtual.linhas)
            if (resultado.isSuccess) {
                val resumo = resultado.getOrNull() ?: com.aistudio.escala.importacao.dados.ResumoGravacao(
                    inseridos = estadoAtual.linhas.size
                )
                // Privacidade: apaga os arquivos de imagem e CSV temporários após o sucesso
                limparCacheTemporario()
                _uiState.value = ImportacaoUiState.Concluido(resumo = resumo)
            } else {
                val erroMsg = "Falha ao gravar registros no banco de dados local. Tente novamente."
                _uiState.value = ImportacaoUiState.Erro(erroMsg, TipoErro.DESCONHECIDO)
            }
        }
    }

    /**
     * Cria a Intent de compartilhamento do arquivo CSV gerado a partir das linhas atuais.
     */
    fun criarIntentExportarCsv(context: Context): Intent? {
        val estadoAtual = _uiState.value as? ImportacaoUiState.Revisando ?: return null
        val linhas = estadoAtual.linhas
        if (linhas.isEmpty()) return null

        // Gera CSV em arquivo temporário
        val csvFile = File(context.cacheDir, "escala_export_${System.currentTimeMillis()}.csv")
        try {
            csvFile.writeText(generateCsvContent(linhas))
        } catch (e: Exception) {
            Log.e(TAG, "Falha ao gerar CSV para exportação", e)
            return null
        }

        val authority = "${context.packageName}.fileprovider"
        val contentUri: Uri = FileProvider.getUriForFile(context, authority, csvFile)

        return Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, contentUri)
            putExtra(Intent.EXTRA_SUBJECT, "Escala Litúrgica - Exportação CSV")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun generateCsvContent(linhas: List<LinhaEscala>): String {
        val sb = StringBuilder()
        sb.append("data;horario;igreja;funcao;nome;confianca;observacao\n")
        for (linha in linhas) {
            val horario = linha.horario ?: ""
            sb.append("${linha.data};$horario;${linha.igreja};${linha.funcao};${linha.nome};${linha.confianca};${linha.observacao}\n")
        }
        return sb.toString()
    }

    /**
     * Cria a Intent de compartilhamento do arquivo .csv atual via FileProvider.
     */
    fun criarIntentExportarCsvArquivo(context: Context): Intent? {
        val csvFile = arquivoCsvTemporario ?: return null
        if (!csvFile.exists()) return null

        val authority = "${context.packageName}.fileprovider"
        val contentUri: Uri = FileProvider.getUriForFile(context, authority, csvFile)

        return Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, contentUri)
            putExtra(Intent.EXTRA_SUBJECT, "Escala Litúrgica - Exportação CSV")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    /**
     * Cancela o fluxo atual e limpa os arquivos temporários.
     */
    fun reiniciarFluxo() {
        limparCacheTemporario()
        _uiState.value = ImportacaoUiState.Ocioso
    }

    private fun limparCacheTemporario() {
        try {
            arquivoImagemTemporario?.delete()
            arquivoImagemTemporario = null
            arquivoCsvTemporario?.delete()
            arquivoCsvTemporario = null
        } catch (e: Exception) {
            Log.w(TAG, "Falha não-crítica ao limpar arquivos temporários: ${e.message}")
        }
    }

    override fun onCleared() {
        super.onCleared()
        limparCacheTemporario()
    }

    /**
     * Gera arquivo CSV no cache a partir das linhas atuais.
     * Usado para auditoria intermediária e revisão (substitui o XLSX que usava POI/AWT).
     */
    private fun gerarCsvNoCache(context: Context, linhas: List<LinhaEscala>, nomeBase: String): File {
        val csvContent = generateCsvContent(linhas)
        val csvFile = File(context.cacheDir, "${nomeBase}_${System.currentTimeMillis()}.csv")
        csvFile.writeText(csvContent)
        Log.d(TAG, "CSV gerado: ${csvFile.absolutePath} (${csvFile.length()} bytes)")
        return csvFile
    }

    private fun traduzirErro(tipo: TipoErro): String {
        return when (tipo) {
            TipoErro.SEM_INTERNET -> "Sem conexão com a internet. Verifique sua rede e tente novamente."
            TipoErro.TIMEOUT -> "A conexão com o serviço de inteligência artificial demorou demais para responder. Tente novamente em instantes."
            TipoErro.LIMITE_EXCEDIDO -> "Muitas tentativas em pouco tempo ou cota excedida. Aguarde alguns minutos antes de tentar novamente."
            TipoErro.RESPOSTA_INVALIDA -> "Não conseguimos estruturar a tabela a partir da foto. Tente tirar uma foto mais nítida, com boa iluminação."
            TipoErro.IMAGEM_ILEGIVEL -> "A imagem está ilegível ou muito escura para leitura automática. Experimente alinhar e focar bem a tabela antes de capturar."
            TipoErro.SERVICO_OCUPADO -> "O serviço de leitura está ocupado agora. Tente novamente em alguns minutos."
            TipoErro.PERMISSAO_NEGADA -> "Acesso não autorizado ao serviço de IA. Verifique as permissões de acesso do projeto."
            TipoErro.API_NAO_HABILITADA -> "A API do serviço de IA ainda não está ativada no projeto. Contate o administrador para ativá-la no console."
            TipoErro.APP_CHECK_FALHOU -> "O Firebase App Check não está configurado para este app em modo debug. No Firebase Console > App Check > Apps, adicione o token de debug do dispositivo (veja no logcat 'App Check debug token:') ou desative o App Check temporariamente."
            TipoErro.DESCONHECIDO -> "Não foi possível importar a escala agora. Verifique a foto e tente novamente."
        }
    }
}

/**
 * Factory padrão para instanciação do [ImportacaoViewModel] com injeção de dependências limpa.
 *
 * Como usar no Jetpack Compose:
 * ```kotlin
 * val context = LocalContext.current
 * val viewModel: ImportacaoViewModel = viewModel(
 *     factory = ImportacaoViewModelFactory(
 *         extratorEscala = ExtratorEscala(FirebaseAiLogicGeminiClient()),
 *         validadorEscala = ValidadorEscala(),
 *         scheduleRepository = SqliteScheduleRepository(context),
 *         horarioMissaRepository = SqliteHorarioMissaRepository(context),
 *         cadastroRepository = SqliteCadastroRepository(context)
 *     )
 * )
 * ```
 */
class ImportacaoViewModelFactory(
    private val extratorEscala: ExtratorEscala = ExtratorEscala(FirebaseAiLogicGeminiClient()),
    private val validadorEscala: ValidadorEscala = ValidadorEscala(),
    private val scheduleRepository: ScheduleRepository = MockScheduleRepository(),
    private val horarioMissaRepository: HorarioMissaRepository = MockHorarioMissaRepository(),
    private val cadastroRepository: CadastroRepository? = null
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(ImportacaoViewModel::class.java)) {
            return ImportacaoViewModel(
                extratorEscala = extratorEscala,
                validadorEscala = validadorEscala,
                scheduleRepository = scheduleRepository,
                horarioMissaRepository = horarioMissaRepository,
                cadastroRepository = cadastroRepository
            ) as T
        }
        throw IllegalArgumentException("Classe ViewModel desconhecida: ${modelClass.name}")
    }
}
