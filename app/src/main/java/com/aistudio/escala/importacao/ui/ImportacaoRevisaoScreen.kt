package com.aistudio.escala.importacao.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.escala.R
import com.aistudio.escala.importacao.captura.DocumentScannerHelper
import com.aistudio.escala.importacao.dados.ConflitoEscala
import com.aistudio.escala.importacao.dados.HorarioMissaRepository
import com.aistudio.escala.importacao.dados.LinhaEscala
import com.aistudio.escala.importacao.dados.ResumoGravacao
import com.aistudio.escala.importacao.parser.MetadadosEscala
import com.aistudio.escala.importacao.parser.ResultadoProcessamentoGrade
import com.aistudio.escala.importacao.validacao.LinhaValidada
import com.aistudio.escala.importacao.validacao.Severidade
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import java.time.LocalDate
import java.time.DayOfWeek
import java.time.format.DateTimeFormatter

/**
 * Tela de importação e revisão humana determinística de escalas litúrgicas (Etapa A -> CSV -> Revisão -> Etapa B).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportacaoRevisaoScreen(
    viewModel: ImportacaoViewModel,
    onVoltar: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val uiState by viewModel.uiState.collectAsState()

    // Função para processar imagens da galeria (deve vir antes dos launchers)
    fun processarImagensDaGaleria(uris: List<Uri>) {
        coroutineScope.launch {
            for (uri in uris) {
                try {
                    viewModel.processarImagemCapturada(context, uri)
                    // Processa apenas a primeira imagem para evitar múltiplas chamadas simultâneas
                    break
                } catch (e: Exception) {
                    Log.e("ImportacaoRevisaoScreen", "Erro ao processar imagem da galeria", e)
                    Toast.makeText(
                        context,
                        "Erro ao processar imagem: ${e.message}",
                        Toast.LENGTH_LONG
                    ).show()
                    viewModel.reiniciarFluxo()
                }
            }
        }
    }

    // Activity Result Launcher para o scanner de documentos ML Kit
    val scannerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uri = DocumentScannerHelper.extrairUriResultado(result.data)
            if (uri != null) {
                viewModel.processarImagemCapturada(context, uri)
            } else {
                Toast.makeText(
                    context,
                    "Nenhuma página foi capturada pelo scanner.",
                    Toast.LENGTH_SHORT
                ).show()
                viewModel.reiniciarFluxo()
            }
        } else {
            // Usuário cancelou o scanner
            viewModel.reiniciarFluxo()
        }
    }

    // Launchers para seleção de imagens da galeria
    val openMultipleDocumentsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            processarImagensDaGaleria(uris)
        }
    }

    val getMultipleContentsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            processarImagensDaGaleria(uris)
        }
    }

    fun lançarSeletorGaleria() {
        try {
            openMultipleDocumentsLauncher.launch(arrayOf("image/*"))
        } catch (_: Exception) {
            try {
                getMultipleContentsLauncher.launch("image/*")
            } catch (e: Exception) {
                Log.e("ImportacaoRevisaoScreen", "Falha ao abrir seletor de galeria", e)
                Toast.makeText(
                    context,
                    "Não foi possível abrir a galeria: ${e.message}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    fun dispararScanner() {
        val activity = context as? Activity
        if (activity == null) {
            Toast.makeText(context, "Contexto inválido para iniciar captura.", Toast.LENGTH_SHORT).show()
            return
        }

        viewModel.iniciarCaptura()
        coroutineScope.launch {
            try {
                val request = DocumentScannerHelper.obterIntentSenderRequest(activity)
                scannerLauncher.launch(request)
            } catch (erro: Exception) {
                Toast.makeText(
                    context,
                    "Não foi possível abrir o scanner: ${erro.message}",
                    Toast.LENGTH_LONG
                ).show()
                viewModel.reiniciarFluxo()
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.importar_title_liturgica),
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            viewModel.reiniciarFluxo()
                            onVoltar()
                        },
                        modifier = Modifier.testTag("btn_fechar_importacao")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.importar_close_desc)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        modifier = modifier.fillMaxSize()
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            when (val state = uiState) {
                is ImportacaoUiState.Ocioso -> {
                    TelaOciosa(
                        onEscanearClick = { dispararScanner() },
                        onGaleriaClick = { lançarSeletorGaleria() }
                    )
                }

                is ImportacaoUiState.Escaneando -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator()
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(stringResource(R.string.importar_waiting_scanner))
                        }
                    }
                }

                is ImportacaoUiState.Processando -> {
                    TelaProcessando(etapa = state.etapa)
                }

                is ImportacaoUiState.Revisando -> {
                    TelaRevisaoTabela(
                        state = state,
                        horarioMissaRepository = viewModel.horarioMissaRepository,
                        onEditarLinha = { idx, linha -> viewModel.editarLinha(context, idx, linha) },
                        onAdicionarLinha = { viewModel.adicionarLinha(context) },
                        onRemoverLinha = { idx -> viewModel.removerLinha(context, idx) },
                        onReescanear = { dispararScanner() },
                        onExportarCsv = {
                            val intent = viewModel.criarIntentExportarCsv(context)
                            if (intent != null) {
                                context.startActivity(Intent.createChooser(intent, context.getString(R.string.importar_share_csv)))
                            } else {
                                Toast.makeText(context, context.getString(R.string.importar_csv_unavailable), Toast.LENGTH_SHORT).show()
                            }
                        },
                        onConfirmarImportacao = { viewModel.confirmarImportacaoFinal() }
                    )
                }

                is ImportacaoUiState.Importando -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator()
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = stringResource(R.string.importar_saving_db),
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                is ImportacaoUiState.Concluido -> {
                    TelaConcluido(
                        resumo = state.resumo,
                        onConcluir = {
                            viewModel.reiniciarFluxo()
                            onVoltar()
                        }
                    )
                }

                is ImportacaoUiState.ComplementandoMetadados -> {
                    ComplementoMetadadosScreen(
                        metadadosIniciais = state.metadadosParciais,
                        igrejasCadastradas = state.detecao.igrejasCadastradas,
                        datasDetectadas = state.detecao.datasDetectadas,
                        datasResolvidas = state.detecao.datasResolvidas,
                        onConfirmar = { metadadosConfirmados ->
                            viewModel.continuarComMetadadosConfirmados(context, metadadosConfirmados, state.detecao)
                        },
                        onCancelar = { viewModel.reiniciarFluxo() }
                    )
                }

                is ImportacaoUiState.Erro -> {
                    TelaErro(
                        mensagem = state.mensagemAmigavel,
                        onTentarNovamente = { dispararScanner() },
                        onVoltar = {
                            viewModel.reiniciarFluxo()
                            onVoltar()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun TelaOciosa(
    onEscanearClick: () -> Unit,
    onGaleriaClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(80.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.DocumentScanner,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(44.dp)
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = stringResource(R.string.importar_scan_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = stringResource(R.string.importar_scan_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )

        Spacer(modifier = Modifier.height(32.dp))

        Button(
            onClick = onEscanearClick,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("btn_iniciar_scanner"),
            shape = RoundedCornerShape(12.dp)
        ) {
            Icon(imageVector = Icons.Filled.DocumentScanner, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.importar_start_scanner), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedButton(
            onClick = onGaleriaClick,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("btn_escolher_galeria"),
            shape = RoundedCornerShape(12.dp)
        ) {
            Icon(imageVector = Icons.Filled.AddPhotoAlternate, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.importar_gallery), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun TelaProcessando(etapa: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(56.dp),
            strokeWidth = 4.dp
        )

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = stringResource(R.string.importar_processing_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = etapa,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
    }
}

@Composable
private fun TelaRevisaoTabela(
    state: ImportacaoUiState.Revisando,
    horarioMissaRepository: HorarioMissaRepository,
    onEditarLinha: (Int, LinhaEscala) -> Unit,
    onAdicionarLinha: () -> Unit,
    onRemoverLinha: (Int) -> Unit,
    onReescanear: () -> Unit,
    onExportarCsv: () -> Unit,
    onConfirmarImportacao: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize()
    ) {
        // Banner de status e validação
        BannerValidacao(
            totalLinhas = state.linhas.size,
            totalErros = state.relatorio.totalErros,
            totalAvisos = state.relatorio.totalAvisos,
            podeImportar = state.podeImportar
        )

        // Aviso obrigatório de modo de teste temporário
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.tertiaryContainer
            ),
            shape = RoundedCornerShape(8.dp)
        ) {
            Row(
                modifier = Modifier.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.importar_test_mode),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
            }
        }

        // Banner informativo se houver horários agregados no posto
        if (state.avisosPostoComHorario.isNotEmpty()) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFE3F2FD)),
                shape = RoundedCornerShape(8.dp)
            ) {
                Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Info,
                        contentDescription = null,
                        tint = Color(0xFF1976D2),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        state.avisosPostoComHorario.forEach { aviso ->
                            Text(
                                text = aviso,
                                fontSize = 12.sp,
                                color = Color(0xFF0D47A1),
                                lineHeight = 16.sp
                            )
                        }
                    }
                }
            }
        }

        // Lista de linhas editáveis
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Spacer(modifier = Modifier.height(4.dp))
            }

            itemsIndexed(state.relatorio.linhasValidadas) { index, linhaValidada ->
                val conflitoParaEstaLinha = state.conflitos.firstOrNull { it.indexLinha == index }
                ItemLinhaEscalaCard(
                    index = index,
                    linhaValidada = linhaValidada,
                    conflito = conflitoParaEstaLinha,
                    igrejasCadastradas = state.igrejasCadastradas,
                    horarioMissaRepository = horarioMissaRepository,
                    igrejaNomeParaId = state.igrejaNomeParaId,
                    onSalvarEdicao = { novaLinha -> onEditarLinha(index, novaLinha) },
                    onRemover = { onRemoverLinha(index) }
                )
            }

            item {
                OutlinedButton(
                    onClick = onAdicionarLinha,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                        .testTag("btn_adicionar_linha"),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(imageVector = Icons.Filled.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.importar_add_row))
                }
            }

            item {
                Spacer(modifier = Modifier.height(8.dp))
            }
        }

        // Barra inferior com ações
        BarraAcoesInferior(
            podeImportar = state.podeImportar,
            onReescanear = onReescanear,
            onExportarCsv = onExportarCsv,
            onConfirmarImportacao = onConfirmarImportacao
        )
    }
}

@Composable
private fun BannerValidacao(
    totalLinhas: Int,
    totalErros: Int,
    totalAvisos: Int,
    podeImportar: Boolean
) {
    val corFundo = if (totalErros > 0) {
        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
    } else if (totalAvisos > 0) {
        Color(0xFFFFF3CD)
    } else {
        Color(0xFFE8F5E9)
    }

    val corBorda = if (totalErros > 0) {
        MaterialTheme.colorScheme.error
    } else if (totalAvisos > 0) {
        Color(0xFFFFC107)
    } else {
        Color(0xFF4CAF50)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(corFundo)
            .border(1.dp, corBorda, RoundedCornerShape(12.dp))
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (totalErros > 0) Icons.Filled.Error else if (totalAvisos > 0) Icons.Filled.Warning else Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = if (totalErros > 0) MaterialTheme.colorScheme.error else if (totalAvisos > 0) Color(0xFFB78103) else Color(0xFF2E7D32),
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.importar_total_records, totalLinhas),
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (totalErros > 0) {
                    BadgeStatus(
                        texto = stringResource(R.string.importar_errors_count, totalErros, if (totalErros == 1) "erro" else "erros"),
                        corFundo = MaterialTheme.colorScheme.error,
                        corTexto = MaterialTheme.colorScheme.onError
                    )
                }
                if (totalAvisos > 0) {
                    BadgeStatus(
                        texto = stringResource(R.string.importar_warnings_count, totalAvisos, if (totalAvisos == 1) "aviso" else "avisos"),
                        corFundo = Color(0xFFFFC107),
                        corTexto = Color(0xFF3E2723)
                    )
                }
                if (totalErros == 0 && totalAvisos == 0) {
                    BadgeStatus(
                        texto = stringResource(R.string.importar_valid_100),
                        corFundo = Color(0xFF4CAF50),
                        corTexto = Color.White
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        val explicacao = when {
            totalErros > 0 -> stringResource(R.string.importar_fix_errors)
            totalAvisos > 0 -> stringResource(R.string.importar_review_warnings)
            else -> stringResource(R.string.importar_all_valid)
        }

        Text(
            text = explicacao,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun BadgeStatus(texto: String, corFundo: Color, corTexto: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(corFundo)
            .padding(horizontal = 8.dp, vertical = 2.dp)
    ) {
        Text(
            text = texto,
            color = corTexto,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun ItemLinhaEscalaCard(
    index: Int,
    linhaValidada: LinhaValidada,
    conflito: ConflitoEscala?,
    igrejasCadastradas: List<String>,
    horarioMissaRepository: HorarioMissaRepository,
    igrejaNomeParaId: Map<String, Long>,
    onSalvarEdicao: (LinhaEscala) -> Unit,
    onRemover: () -> Unit
) {
    val linhaOriginal = linhaValidada.linha
    val temErros = linhaValidada.temErros
    val temAvisos = linhaValidada.temAvisos

    // Estado local por campo para evitar recomposição e pulo de cursor a cada digitação
    var dataText by remember(linhaOriginal) { mutableStateOf(linhaOriginal.data) }
    var horarioText by remember(linhaOriginal) { mutableStateOf(linhaOriginal.horario) }
    var igrejaText by remember(linhaOriginal) { mutableStateOf(linhaOriginal.igreja) }
    var funcaoText by remember(linhaOriginal) { mutableStateOf(linhaOriginal.funcao) }
    var nomeText by remember(linhaOriginal) { mutableStateOf(linhaOriginal.nome) }

    // Estado para horários padrão da igreja e controle do dropdown
    var horariosPadrao by remember { mutableStateOf<List<String>>(emptyList()) }
    var menuHorarioAberto by remember { mutableStateOf(false) }
    var horarioCustomizado by remember { mutableStateOf("") }
    var mostrarCampoCustomizado by remember { mutableStateOf(false) }

    // Controle do menu seletor de igrejas
    var menuIgrejaAberto by remember { mutableStateOf(false) }

    // Busca horários padrão da igreja quando igreja ou data mudam
    LaunchedEffect(igrejaText, dataText) {
        val igrejaId = igrejaNomeParaId[igrejaText.trim()]
        val diaSemana = try {
            val data = LocalDate.parse(dataText.trim(), DateTimeFormatter.ISO_LOCAL_DATE)
            data.dayOfWeek.value // 1=Segunda ... 7=Domingo
        } catch (e: Exception) {
            null
        }

        if (igrejaId != null && diaSemana != null) {
            try {
                val horarios = withContext(Dispatchers.IO) {
                    horarioMissaRepository.listarPorDia(igrejaId, diaSemana)
                }
                horariosPadrao = horarios
            } catch (e: Exception) {
                horariosPadrao = emptyList()
            }
        } else {
            horariosPadrao = emptyList()
        }
    }

    fun salvarSeModificado() {
        if (dataText != linhaOriginal.data ||
            horarioText != linhaOriginal.horario ||
            igrejaText != linhaOriginal.igreja ||
            funcaoText != linhaOriginal.funcao ||
            nomeText != linhaOriginal.nome
        ) {
            onSalvarEdicao(
                linhaOriginal.copy(
                    data = dataText,
                    horario = horarioText,
                    igreja = igrejaText,
                    funcao = funcaoText,
                    nome = nomeText
                )
            )
        }
    }

    // Debounce de 500ms para revalidar e salvar no CSV automaticamente após pausa na digitação
    LaunchedEffect(dataText, horarioText, igrejaText, funcaoText, nomeText) {
        if (dataText != linhaOriginal.data ||
            horarioText != linhaOriginal.horario ||
            igrejaText != linhaOriginal.igreja ||
            funcaoText != linhaOriginal.funcao ||
            nomeText != linhaOriginal.nome
        ) {
            delay(500)
            salvarSeModificado()
        }
    }

    val corBorda = when {
        temErros -> MaterialTheme.colorScheme.error
        conflito != null -> Color(0xFFFF9800)
        temAvisos -> Color(0xFFFFC107)
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    val corFundo = when {
        temErros -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f)
        conflito != null -> Color(0xFFFFF8E1)
        temAvisos -> Color(0xFFFFFDE7)
        else -> MaterialTheme.colorScheme.surface
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("card_linha_$index"),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = corFundo),
        border = androidx.compose.foundation.BorderStroke(if (temErros || temAvisos || conflito != null) 1.5.dp else 1.dp, corBorda)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            // Cabeçalho da linha
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "#${index + 1}",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    if (temErros) {
                        Text(
                            text = stringResource(R.string.importar_attention_errors),
                            color = MaterialTheme.colorScheme.error,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    } else if (temAvisos) {
                        Text(
                            text = stringResource(R.string.importar_review_warning),
                            color = Color(0xFFB78103),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                IconButton(
                    onClick = onRemover,
                    modifier = Modifier
                        .size(36.dp)
                        .testTag("btn_remover_linha_$index")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = stringResource(R.string.importar_remove_row),
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Alerta visual de substituição ("substitui X por Y")
            if (conflito != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFFFFE0B2))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.SwapHoriz,
                        contentDescription = null,
                        tint = Color(0xFFE65100),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.importar_substitutes, conflito.pessoaExistente, conflito.nomeNovo),
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = Color(0xFFBF360C)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Células editáveis: Data e Horário
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = dataText,
                    onValueChange = { dataText = it },
                    label = { Text(stringResource(R.string.importar_data_label)) },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1.3f)
                        .onFocusChanged { if (!it.isFocused) salvarSeModificado() }
                        .testTag("input_data_$index")
                )

                // Dropdown de Horário com horários padrão da igreja
                Box(modifier = Modifier.weight(0.9f)) {
                    if (mostrarCampoCustomizado) {
                        OutlinedTextField(
                            value = horarioCustomizado,
                            onValueChange = { horarioCustomizado = it },
                            label = { Text("Horário") },
                            placeholder = { Text(stringResource(R.string.importar_horario_placeholder)) },
                            singleLine = true,
                            trailingIcon = {
                                IconButton(onClick = {
                                    mostrarCampoCustomizado = false
                                    horarioText = horarioCustomizado
                                    menuHorarioAberto = false
                                    salvarSeModificado()
                                }) {
                                    Icon(Icons.Filled.Check, contentDescription = "Confirmar horário")
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { if (!it.isFocused) { horarioText = horarioCustomizado; salvarSeModificado() } }
                                .testTag("input_horario_$index")
                        )
                    } else {
                        OutlinedTextField(
                            value = horarioText ?: "",
                            onValueChange = { /* Não permite edição direta, usa dropdown */ },
                            label = { Text("Horário") },
                            placeholder = { Text(stringResource(R.string.importar_horario_placeholder)) },
                            singleLine = true,
                            readOnly = true,
                            trailingIcon = {
                                IconButton(onClick = { menuHorarioAberto = true }) {
                                    Icon(Icons.Filled.ArrowDropDown, contentDescription = "Selecionar horário")
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { if (!it.isFocused) salvarSeModificado() }
                                .testTag("input_horario_$index")
                        )
                    }

                    DropdownMenu(
                        expanded = menuHorarioAberto,
                        onDismissRequest = { menuHorarioAberto = false }
                    ) {
                        // Opção: Vazio (sem horário)
                        DropdownMenuItem(
                            text = {
                                Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                                    Icon(
                                        imageVector = Icons.Filled.RemoveCircleOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "(Sem horário / A definir)",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            },
                            onClick = {
                                horarioText = null
                                menuHorarioAberto = false
                                mostrarCampoCustomizado = false
                                salvarSeModificado()
                            }
                        )

                        // Divisor se houver horários padrão
                        if (horariosPadrao.isNotEmpty()) {
                            androidx.compose.material3.Divider(modifier = Modifier.padding(vertical = 4.dp))
                            Text(
                                text = "Horários padrão da igreja",
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        // Horários padrão da igreja
                        horariosPadrao.forEach { horario ->
                            DropdownMenuItem(
                                text = { Text(horario) },
                                onClick = {
                                    horarioText = horario
                                    menuHorarioAberto = false
                                    mostrarCampoCustomizado = false
                                    salvarSeModificado()
                                }
                            )
                        }

                        // Opção: Outro horário
                        if (horariosPadrao.isNotEmpty()) {
                            androidx.compose.material3.Divider(modifier = Modifier.padding(vertical = 4.dp))
                        }
                        DropdownMenuItem(
                            text = {
                                Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                                    Icon(
                                        imageVector = Icons.Filled.AddCircleOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Outro horário...",
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            },
                            onClick = {
                                horarioCustomizado = horarioText ?: ""
                                mostrarCampoCustomizado = true
                                menuHorarioAberto = false
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Células editáveis: Igreja (com Seletor) e Função
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(modifier = Modifier.weight(1.2f)) {
                    OutlinedTextField(
                        value = igrejaText,
                        onValueChange = { igrejaText = it },
                        label = { Text(stringResource(R.string.importar_igreja_label)) },
                        singleLine = true,
                        trailingIcon = {
                            IconButton(onClick = { menuIgrejaAberto = true }) {
                                Icon(Icons.Filled.ArrowDropDown, contentDescription = stringResource(R.string.importar_select_igreja_desc))
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { if (!it.isFocused) salvarSeModificado() }
                            .testTag("input_igreja_$index")
                    )

                    DropdownMenu(
                        expanded = menuIgrejaAberto,
                        onDismissRequest = { menuIgrejaAberto = false }
                    ) {
                        if (igrejasCadastradas.isNotEmpty()) {
                            Text(
                                text = stringResource(R.string.importar_registered_churches),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            igrejasCadastradas.forEach { nomeIgrejaCadastrada ->
                                DropdownMenuItem(
                                    text = { Text(nomeIgrejaCadastrada) },
                                    onClick = {
                                        igrejaText = nomeIgrejaCadastrada
                                        menuIgrejaAberto = false
                                        salvarSeModificado()
                                    }
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = funcaoText,
                    onValueChange = { funcaoText = it },
                    label = { Text(stringResource(R.string.importar_funcao_label)) },
                    placeholder = { Text(stringResource(R.string.importar_funcao_placeholder)) },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .onFocusChanged { if (!it.isFocused) salvarSeModificado() }
                        .testTag("input_funcao_$index")
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Célula editável: Nome
            OutlinedTextField(
                value = nomeText,
                onValueChange = { nomeText = it },
                label = { Text(stringResource(R.string.importar_nome_label)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { if (!it.isFocused) salvarSeModificado() }
                    .testTag("input_nome_$index")
            )

            // Exibição de problemas da linha (Erros e Avisos com motivo legível)
            AnimatedVisibility(visible = linhaValidada.problemas.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                ) {
                    linhaValidada.erros.forEach { problema ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(vertical = 2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Error,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = problema.mensagem,
                                color = MaterialTheme.colorScheme.error,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    linhaValidada.avisos.forEach { aviso ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(vertical = 2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Warning,
                                contentDescription = null,
                                tint = Color(0xFFB78103),
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = aviso.mensagem,
                                color = Color(0xFF7A5600),
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BarraAcoesInferior(
    podeImportar: Boolean,
    onReescanear: () -> Unit,
    onExportarCsv: () -> Unit,
    onConfirmarImportacao: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onReescanear,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("btn_reescanear"),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(imageVector = Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.importar_rescan), maxLines = 1)
                }

                FilledTonalButton(
                    onClick = onExportarCsv,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("btn_exportar_csv"),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(imageVector = Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.import_review_export_csv), maxLines = 1)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Button(
                onClick = onConfirmarImportacao,
                enabled = podeImportar,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("btn_confirmar_importacao"),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    disabledContainerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                )
            ) {
                Icon(imageVector = Icons.Filled.CheckCircle, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (podeImportar) stringResource(R.string.importar_confirm_import) else stringResource(R.string.importar_fix_errors_to_import),
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            }
        }
    }
}

@Composable
private fun TelaConcluido(
    resumo: ResumoGravacao,
    onConcluir: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(Color(0xFFE8F5E9)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = Color(0xFF2E7D32),
                modifier = Modifier.size(44.dp)
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            text = stringResource(R.string.importar_success_title_full),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(12.dp))

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
            shape = RoundedCornerShape(12.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = stringResource(R.string.importar_summary_title),
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(stringResource(R.string.importar_new_inserted), fontSize = 13.sp)
                    Text("${resumo.inseridos}", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(stringResource(R.string.importar_kept_updated), fontSize = 13.sp)
                    Text("${resumo.atualizados}", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(stringResource(R.string.importar_replacements), fontSize = 13.sp)
                    Text("${resumo.substituidos}", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = if (resumo.substituidos > 0) Color(0xFFE65100) else MaterialTheme.colorScheme.onSurface)
                }
            }
        }

        Spacer(modifier = Modifier.height(32.dp))

        Button(
            onClick = onConcluir,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("btn_concluir_importacao"),
            shape = RoundedCornerShape(10.dp)
        ) {
            Text(stringResource(R.string.importar_finish_back), fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun TelaErro(
    mensagem: String,
    onTentarNovamente: () -> Unit,
    onVoltar: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.errorContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Error,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(44.dp)
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            text = stringResource(R.string.importar_extraction_failed),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = mensagem,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )

        Spacer(modifier = Modifier.height(28.dp))

        Button(
            onClick = onTentarNovamente,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("btn_erro_tentar_novamente"),
            shape = RoundedCornerShape(10.dp)
        ) {
            Icon(imageVector = Icons.Filled.Refresh, contentDescription = null)
            Spacer(modifier = Modifier.width(6.dp))
            Text(stringResource(R.string.importar_try_again), fontWeight = FontWeight.Bold)
        }

        Spacer(modifier = Modifier.height(10.dp))

        TextButton(
            onClick = onVoltar,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(stringResource(R.string.importar_back_to_start))
        }
    }
}
