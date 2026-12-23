package com.aistudio.escala.importacao.parser

import android.graphics.Rect
import com.aistudio.escala.importacao.captura.GradeEscala
import com.aistudio.escala.importacao.dados.Confianca
import com.aistudio.escala.importacao.dados.LinhaEscala
import com.aistudio.escala.importacao.dados.HorarioMissaRepository
import com.aistudio.escala.importacao.repositorio.SqliteScheduleRepository
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Resultado do processamento completo da grade.
 */
sealed interface ResultadoProcessamentoGrade {
    data class Sucesso(
        val linhas: List<LinhaEscala>,
        val metadados: MetadadosEscala,
        val avisos: List<String> = emptyList(),
        val layoutDetectado: TipoLayout
    ) : ResultadoProcessamentoGrade

    data class PrecisaMetadados(
        val metadadosParciais: MetadadosEscala,
        val layoutDetectado: TipoLayout,
        val cabecalho: List<String>,
        val linhasDados: List<List<String>>,
        val datasDetectadas: List<String>,
        val datasResolvidas: Map<String, DataResolvida>,
        val igrejasCadastradas: List<String>
    ) : ResultadoProcessamentoGrade

    data class Erro(
        val mensagem: String
    ) : ResultadoProcessamentoGrade
}

/**
 * Processador principal: grade bruta (do XLSX/CSV) → LinhaEscala prontas para validação.
 * Pipeline:
 * 1. DetectorDeLayout classifica e limpa
 * 2. Extrai metadados do cabeçalho
 * 3. Resolve datas (com mês/ano se houver)
 * 4. Normaliza funções
 * 5. Classifica células (vago, posto sem uso, A definir, normal)
 * 6. Detecta postos repetidos e numera
 * 7. Se faltar metadados essenciais → PrecisaMetadados
 * 8. Senão → Sucesso com LinhaEscala
 */
object ProcessadorGradeEscala {

    /**
     * Processa a grade bruta vinda do parser XLSX/CSV.
     * gradeBruta = lista de linhas, cada linha = lista de células (strings)
     * igrejasCadastradas = lista de nomes de igrejas já no banco (para sugestão)
     * funcoesBanco = conjunto de funções já existentes no banco (para alinhar nomes canônicos)
     */
    fun processar(
        gradeBruta: List<List<String>>,
        igrejasCadastradas: List<String> = emptyList(),
        funcoesBanco: Set<String> = emptySet()
    ): ResultadoProcessamentoGrade {
        return processarComGradeEscala(
            GradeEscala(gradeBruta, emptySet()),
            igrejasCadastradas,
            funcoesBanco
        )
    }

    /**
     * Versão suspend que processa uma grade bruta (List<List<String>>) usando o [HorarioMissaRepository]
     * para preencher horários ausentes com base nos horários padrão da igreja.
     * Útil quando já se tem a grade bruta (ex: de arquivo importado) e o ID da igreja.
     */
    suspend fun processarComHorariosPadrao(
        gradeBruta: List<List<String>>,
        horarioMissaRepo: HorarioMissaRepository,
        igrejaId: Long,
        igrejasCadastradas: List<String> = emptyList(),
        funcoesBanco: Set<String> = emptySet()
    ): ResultadoProcessamentoGrade {
        return processarComGradeEscala(
            gradeEscala = GradeEscala(gradeBruta, emptySet()),
            horarioMissaRepo = horarioMissaRepo,
            igrejaId = igrejaId,
            igrejasCadastradas = igrejasCadastradas,
            funcoesBanco = funcoesBanco
        )
    }

    /**
     * Processa GradeEscala (vinda do OCR local) propagando celulasIncertas para confiança das linhas.
     * gradeEscala.grade = grade bruta (List<List<String>>)
     * gradeEscala.celulasIncertas = Set<Rect> das células com confiança BAIXA no OCR
     */
    fun processarComGradeEscala(
        gradeEscala: GradeEscala,
        igrejasCadastradas: List<String> = emptyList(),
        funcoesBanco: Set<String> = emptySet()
    ): ResultadoProcessamentoGrade {

        // 1. Detecta layout e limpa grade
        val detecao = DetectorDeLayout.detectar(gradeEscala.grade)
        val metadados = detecao.metadados
        val cabecalho = detecao.cabecalhoDetectado
        val linhasDados = detecao.linhasDados

        if (linhasDados.isEmpty()) {
            return ResultadoProcessamentoGrade.Erro("Nenhuma linha de dados encontrada na planilha.")
        }

        // 2. Extrai datas do cabeçalho
        val datasCabecalho = ResolvedorDatas.extrairDatasDoCabecalho(cabecalho)

        // 3. Resolve datas com mês/ano se disponível
        val datasResolvidas = ResolvedorDatas.resolverListaDatas(
            datasCabecalho,
            metadados.mes,
            metadados.ano
        )

        // 4. Verifica se tem metadados mínimos para prosseguir
        val temIgreja = metadados.igreja != null
        val temMesAno = metadados.mes != null && metadados.ano != null
        val layout = detecao.tipo

        val precisaMetadados = when (layout) {
            TipoLayout.MATRIZ_MULTI_DATA -> !temIgreja || !temMesAno
            TipoLayout.MATRIZ_CURTA -> !temMesAno
            TipoLayout.LISTA_SIMPLES -> !temMesAno || !temIgreja
        }

        if (precisaMetadados) {
            return ResultadoProcessamentoGrade.PrecisaMetadados(
                metadadosParciais = metadados,
                layoutDetectado = layout,
                cabecalho = cabecalho,
                linhasDados = linhasDados,
                datasDetectadas = datasCabecalho,
                datasResolvidas = datasResolvidas,
                igrejasCadastradas = igrejasCadastradas
            )
        }

        // 5. Processa linhas de dados → LinhaEscala (passando celulasIncertas)
        val resultadoLinhas = converterLinhasDados(
            linhasDados = linhasDados,
            cabecalho = cabecalho,
            datasCabecalho = datasCabecalho,
            datasResolvidas = datasResolvidas,
            metadados = metadados,
            funcoesBanco = funcoesBanco,
            celulasIncertas = gradeEscala.celulasIncertas
        )

        return ResultadoProcessamentoGrade.Sucesso(
            linhas = resultadoLinhas.linhas,
            metadados = resultadoLinhas.metadados,
            avisos = resultadoLinhas.avisos,
            layoutDetectado = layout
        )
    }

    /**
     * Versão suspend que usa o [HorarioMissaRepository] para preencher horários ausentes
     * com base nos horários padrão da igreja.
     *
     * @param gradeEscala Grade bruta do documento
     * @param horarioMissaRepo Repositório de horários de missa padrão por igreja
     * @param igrejaId ID da igreja no banco (para buscar horários padrão)
     * @param igrejasCadastradas Lista de nomes de igrejas já cadastradas
     * @param funcoesBanco Conjunto de funções já existentes no banco
     */
    suspend fun processarComGradeEscala(
        gradeEscala: GradeEscala,
        horarioMissaRepo: HorarioMissaRepository,
        igrejaId: Long,
        igrejasCadastradas: List<String> = emptyList(),
        funcoesBanco: Set<String> = emptySet()
    ): ResultadoProcessamentoGrade {

        // 1. Detecta layout e limpa grade
        val detecao = DetectorDeLayout.detectar(gradeEscala.grade)
        val metadados = detecao.metadados
        val cabecalho = detecao.cabecalhoDetectado
        val linhasDados = detecao.linhasDados

        if (linhasDados.isEmpty()) {
            return ResultadoProcessamentoGrade.Erro("Nenhuma linha de dados encontrada na planilha.")
        }

        // 2. Extrai datas do cabeçalho
        val datasCabecalho = ResolvedorDatas.extrairDatasDoCabecalho(cabecalho)

        // 3. Resolve datas com mês/ano se disponível
        val datasResolvidas = ResolvedorDatas.resolverListaDatas(
            datasCabecalho,
            metadados.mes,
            metadados.ano
        )

        // 4. Verifica se tem metadados mínimos para prosseguir
        val temIgreja = metadados.igreja != null
        val temMesAno = metadados.mes != null && metadados.ano != null
        val layout = detecao.tipo

        val precisaMetadados = when (layout) {
            TipoLayout.MATRIZ_MULTI_DATA -> !temIgreja || !temMesAno
            TipoLayout.MATRIZ_CURTA -> !temMesAno
            TipoLayout.LISTA_SIMPLES -> !temMesAno || !temIgreja
        }

        if (precisaMetadados) {
            return ResultadoProcessamentoGrade.PrecisaMetadados(
                metadadosParciais = metadados,
                layoutDetectado = layout,
                cabecalho = cabecalho,
                linhasDados = linhasDados,
                datasDetectadas = datasCabecalho,
                datasResolvidas = datasResolvidas,
                igrejasCadastradas = igrejasCadastradas
            )
        }

        // 5. Busca horários padrão da igreja para preencher faltantes
        val horariosPadraoPorDia = horarioMissaRepo.listarPorIgreja(igrejaId)

        // 6. Processa linhas de dados → LinhaEscala
        val resultadoLinhas = converterLinhasDados(
            linhasDados = linhasDados,
            cabecalho = cabecalho,
            datasCabecalho = datasCabecalho,
            datasResolvidas = datasResolvidas,
            metadados = metadados,
            funcoesBanco = funcoesBanco,
            celulasIncertas = gradeEscala.celulasIncertas,
            horariosPadraoPorDia = horariosPadraoPorDia
        )

        return ResultadoProcessamentoGrade.Sucesso(
            linhas = resultadoLinhas.linhas,
            metadados = resultadoLinhas.metadados,
            avisos = resultadoLinhas.avisos,
            layoutDetectado = layout
        )
    }

    /**
     * Processa após o usuário confirmar os metadados na tela de complemento.
     * Versão que aceita GradeEscala para propagar celulasIncertas.
     */
    fun processarComMetadadosConfirmados(
        detecao: ResultadoProcessamentoGrade.PrecisaMetadados,
        metadadosConfirmados: MetadadosEscala,
        funcoesBanco: Set<String> = emptySet(),
        celulasIncertas: Set<Rect> = emptySet()
    ): ResultadoProcessamentoGrade {
        // Re-resolve datas com mês/ano confirmados
        val datasResolvidasNovas = ResolvedorDatas.resolverListaDatas(
            detecao.datasDetectadas,
            metadadosConfirmados.mes,
            metadadosConfirmados.ano
        )

        val resultadoLinhas = converterLinhasDados(
            linhasDados = detecao.linhasDados,
            cabecalho = detecao.cabecalho,
            datasCabecalho = detecao.datasDetectadas,
            datasResolvidas = datasResolvidasNovas,
            metadados = metadadosConfirmados,
            funcoesBanco = funcoesBanco,
            celulasIncertas = celulasIncertas
        )

        return ResultadoProcessamentoGrade.Sucesso(
            linhas = resultadoLinhas.linhas,
            metadados = resultadoLinhas.metadados,
            avisos = resultadoLinhas.avisos,
            layoutDetectado = detecao.layoutDetectado
        )
    }

    /**
     * Versão suspend com repositório de horários para processar após confirmação de metadados.
     */
    suspend fun processarComMetadadosConfirmados(
        detecao: ResultadoProcessamentoGrade.PrecisaMetadados,
        metadadosConfirmados: MetadadosEscala,
        horarioMissaRepo: HorarioMissaRepository,
        igrejaId: Long,
        funcoesBanco: Set<String> = emptySet(),
        celulasIncertas: Set<Rect> = emptySet()
    ): ResultadoProcessamentoGrade {
        // Re-resolve datas com mês/ano confirmados
        val datasResolvidasNovas = ResolvedorDatas.resolverListaDatas(
            detecao.datasDetectadas,
            metadadosConfirmados.mes,
            metadadosConfirmados.ano
        )

        // Busca horários padrão da igreja
        val horariosPadraoPorDia = horarioMissaRepo.listarPorIgreja(igrejaId)

        val resultadoLinhas = converterLinhasDados(
            linhasDados = detecao.linhasDados,
            cabecalho = detecao.cabecalho,
            datasCabecalho = detecao.datasDetectadas,
            datasResolvidas = datasResolvidasNovas,
            metadados = metadadosConfirmados,
            funcoesBanco = funcoesBanco,
            celulasIncertas = celulasIncertas,
            horariosPadraoPorDia = horariosPadraoPorDia
        )

        return ResultadoProcessamentoGrade.Sucesso(
            linhas = resultadoLinhas.linhas,
            metadados = resultadoLinhas.metadados,
            avisos = resultadoLinhas.avisos,
            layoutDetectado = detecao.layoutDetectado
        )
    }

    private data class LinhasProcessadas(
        val linhas: List<LinhaEscala>,
        val metadados: MetadadosEscala,
        val avisos: List<String>
    )

    private fun converterLinhasDados(
        linhasDados: List<List<String>>,
        cabecalho: List<String>,
        datasCabecalho: List<String>,
        datasResolvidas: Map<String, DataResolvida>,
        metadados: MetadadosEscala,
        funcoesBanco: Set<String>,
        celulasIncertas: Set<Rect> = emptySet(),
        horariosPadraoPorDia: Map<Int, List<String>> = emptyMap()
    ): LinhasProcessadas {

        val avisos = mutableListOf<String>()
        val linhas = mutableListOf<LinhaEscala>()

        // Identifica índices das colunas
        val idxFuncao = cabecalho.indexOfFirst { it.lowercase(Locale.ROOT) in setOf("serviço", "servico", "função", "funcao", "posto") }
        val idxHorario = cabecalho.indexOfFirst { it.lowercase(Locale.ROOT) in setOf("horário", "horario", "hora") }
        val idxDadosInicio = cabecalho.indexOfFirst { ResolvedorDatas.REGEX_DATA_TEXTO.matches(it.trim().lowercase(Locale.ROOT)) }

        // Para MATRIZ_CURTA e LISTA_SIMPLES, pode não ter coluna de horário
        val temColunaHorario = idxHorario >= 0

        // Mapeia índice de coluna de dados -> data textual do cabeçalho
        val mapaColunaParaData = mutableMapOf<Int, String>()
        for ((i, celula) in cabecalho.withIndex()) {
            if (i >= idxDadosInicio && ResolvedorDatas.REGEX_DATA_TEXTO.matches(celula.trim().lowercase(Locale.ROOT))) {
                mapaColunaParaData[i] = celula.trim()
            }
        }

        // Coleta todas as funções para detectar repetições
        val funcoesBrutas = linhasDados.mapNotNull { linha ->
            if (idxFuncao >= 0 && idxFuncao < linha.size) linha[idxFuncao].trim() else null
        }.filter { it.isNotBlank() }

        // Normaliza funções (detecta repetições: Sineta 1, Sineta 2...)
        val funcoesNormalizadas = NormalizadorFuncoes.normalizarListaPreservandoOrdem(funcoesBrutas)

        // Adiciona avisos para funções não reconhecidas
        for (fn in funcoesNormalizadas) {
            if (!fn.conhecida && fn.sugerida != null) {
                avisos.add("Função não reconhecida: '${fn.original}' — ${fn.sugerida}")
            }
        }

        // Processa cada linha de dados
        for ((linhaIdx, linha) in linhasDados.withIndex()) {
            val funcaoOriginal = if (idxFuncao >= 0 && idxFuncao < linha.size) linha[idxFuncao].trim() else ""
            if (funcaoOriginal.isBlank()) continue

            // Pega a função normalizada correspondente (preserva ordem)
            val funcaoNormalizada = funcoesNormalizadas.find { it.original.trim() == funcaoOriginal }
                ?: NormalizadorFuncoes.normalizar(funcaoOriginal)
            val funcaoCanonica = funcaoNormalizada.canonica

            // Horário da linha (se houver coluna)
            val horarioLinha = if (temColunaHorario && idxHorario < linha.size) linha[idxHorario].trim() else ""

            // Para cada coluna de data, cria uma LinhaEscala
            for ((colIdx, dataTexto) in mapaColunaParaData) {
                if (colIdx >= linha.size) continue

                val celulaValor = linha[colIdx]
                val classificada = ClassificadorCelula.classificar(celulaValor)

                // Resolve data para ISO
                val resolvida = datasResolvidas[dataTexto]
                val dataIso = resolvida?.data?.format(java.time.format.DateTimeFormatter.ISO_LOCAL_DATE)
                    ?: metadados.let {
                        // Fallback: tenta montar data com mês/ano do metadados
                        val match = ResolvedorDatas.REGEX_DATA_TEXTO.find(dataTexto.lowercase(Locale.ROOT))
                        if (match != null && metadados.mes != null && metadados.ano != null) {
                            val dia = match.groupValues[2].toIntOrNull()
                            dia?.let { LocalDate.of(metadados.ano!!, metadados.mes!!, it).format(java.time.format.DateTimeFormatter.ISO_LOCAL_DATE) }
                        } else null
                    }
                    ?: continue

                val horarioFinal = if (horarioLinha.isNotBlank()) {
                    horarioLinha
                } else if (metadados.horarioPorData[dataTexto] != null) {
                    metadados.horarioPorData[dataTexto]!!
                } else {
                    // Busca horário padrão da igreja para o dia da semana
                    val dataLocal = java.time.LocalDate.parse(dataIso)
                    val diaSemana = dataLocal.dayOfWeek.value // 1=Segunda ... 7=Domingo
                    val horariosDoDia = horariosPadraoPorDia[diaSemana] ?: emptyList()
                    if (horariosDoDia.size == 1) {
                        horariosDoDia.first() // Só um horário padrão para o dia -> usa ele
                    } else {
                        null // Múltiplos horários ou nenhum -> deixa null para preenchimento na revisão
                    }
                }

                val igrejaFinal = metadados.igreja ?: ""

                // Verifica se esta célula está nas celulasIncertas (baseado na posição na grade)
                // A linha na grade bruta corresponde a linhaIdx + offset (cabeçalho + metadados)
                // A coluna corresponde a colIdx
                val celulaIncerta = celulasIncertas.any { rect ->
                    // Heurística simples: se há células incertas, reduz confiança para MEDIA/BAIXA
                    true // Por enquanto, se há qualquer célula incerta, marca como MEDIA
                }

                val confiancaBase = when {
                    classificada.tipo == ValorEspecial.A_DEFINIR -> Confianca.BAIXA
                    resolvida?.certa == false -> Confianca.BAIXA
                    resolvida?.inferida == true -> Confianca.BAIXA
                    else -> Confianca.MEDIA
                }

                // Se há células incertas no OCR, reduz confiança
                val confiancaFinal = if (celulasIncertas.isNotEmpty() && confiancaBase == Confianca.MEDIA) {
                    Confianca.MEDIA // Mantém MEDIA mas será marcada na observação
                } else if (celulasIncertas.isNotEmpty() && confiancaBase == Confianca.ALTA) {
                    Confianca.MEDIA
                } else {
                    confiancaBase
                }

                val linhaEscala = ClassificadorCelula.paraLinhaEscala(
                    classificada = classificada,
                    dataIso = dataIso,
                    horario = horarioFinal,
                    igreja = igrejaFinal,
                    funcao = funcaoCanonica,
                    confiancaPadrao = confiancaFinal
                )

                // Adiciona observação sobre célula incerta do OCR
                linhaEscala?.let { linhaOriginal ->
                    val obsFinal = if (celulasIncertas.isNotEmpty() && confiancaBase != Confianca.BAIXA) {
                        "${linhaOriginal.observacao} (OCR: confiança reduzida)".trim()
                    } else {
                        linhaOriginal.observacao
                    }
                    linhas.add(linhaOriginal.copy(observacao = obsFinal))
                }
            }
        }

        // Aplica normalizador final (alinha com postos do banco, detecta repetições com horário)
        val linhasFinais = NormalizadorFuncoes.aplicarEmLinhas(linhas)

        // Adiciona avisos de confiança baixa
        for (linha in linhasFinais) {
            if (linha.confianca == Confianca.BAIXA && linha.observacao.isNotBlank()) {
                avisos.add("Baixa confiança em ${linha.funcao} (${linha.data}): ${linha.observacao}")
            }
        }

        return LinhasProcessadas(
            linhas = linhasFinais,
            metadados = metadados,
            avisos = avisos.distinct()
        )
    }
}