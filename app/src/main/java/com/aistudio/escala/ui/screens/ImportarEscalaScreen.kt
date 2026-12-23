package com.aistudio.escala.ui.screens

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.stringResource
import com.aistudio.escala.R
import com.aistudio.escala.data.ParsedEscala
import com.aistudio.escala.importacao.dados.TipoErro
import com.aistudio.escala.importacao.conversor.EscalaDocumentManager
import com.aistudio.escala.importacao.repositorio.SqliteScheduleRepository
import com.aistudio.escala.importacao.ui.ComplementoMetadadosScreen
import com.aistudio.escala.importacao.ui.ImportacaoRevisaoScreen
import com.aistudio.escala.importacao.ui.ImportacaoUiState
import com.aistudio.escala.importacao.ui.ImportacaoViewModel
import com.aistudio.escala.importacao.ui.ImportacaoViewModelFactory
import com.aistudio.escala.importacao.validacao.ValidadorEscala
import com.aistudio.escala.importacao.extracao.ExtratorEscala
import com.aistudio.escala.importacao.extracao.FirebaseAiLogicGeminiClient
import com.aistudio.escala.importacao.dados.CadastroRepository
import com.aistudio.escala.importacao.dados.HorarioMissaRepository
import com.aistudio.escala.importacao.dados.SqliteHorarioMissaRepository
import com.aistudio.escala.importacao.repositorio.SqliteCadastroRepository
import com.aistudio.escala.ui.theme.getErrorColor
import com.aistudio.escala.ui.theme.getSuccessColor
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ImportarEscalaScreen(
    onImportSuccess: (periodo: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f

    // ViewModel unificado para importação (mesmo usado no Coordenador)
    val importacaoViewModel: ImportacaoViewModel = remember {
        ImportacaoViewModelFactory(
            extratorEscala = ExtratorEscala(FirebaseAiLogicGeminiClient()),
            validadorEscala = ValidadorEscala(),
            scheduleRepository = SqliteScheduleRepository(context),
            cadastroRepository = SqliteCadastroRepository(context),
            horarioMissaRepository = SqliteHorarioMissaRepository(context)
        ).create(ImportacaoViewModel::class.java)
    }

    // Estado para navegar para a tela de revisão
    var mostrandoRevisao by rememberSaveable { mutableStateOf(false) }

    // Observa o estado do ViewModel
    val uiState by importacaoViewModel.uiState.collectAsStateWithLifecycle()

    // Função para processar arquivos selecionados (deve vir antes dos launchers)
    fun processarArquivosSelecionados(uris: List<Uri>) {
        coroutineScope.launch {
            for (uri in uris) {
                val fileName = EscalaDocumentManager.obterNomeArquivo(context, uri)
                try {
                    val parsedEscala = EscalaDocumentManager.processarArquivo(context, uri)
                    // Delega para o ViewModel unificado (validação, revisão, importação)
                    importacaoViewModel.processarArquivoImportado(context, parsedEscala)
                    // Navega para tela de revisão quando o ViewModel emitir estado Revisando
                    break
                } catch (e: Exception) {
                    Log.e("ImportarEscalaScreen", "Erro ao processar arquivo: $fileName", e)
                    importacaoViewModel.reiniciarFluxo()
                }
            }
        }
    }

    // Launchers para seleção de arquivos
    val openMultipleDocumentsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            processarArquivosSelecionados(uris)
        }
    }

    val getMultipleContentsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            processarArquivosSelecionados(uris)
        }
    }

    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            processarArquivosSelecionados(listOf(uri))
        }
    }

    val getContentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            processarArquivosSelecionados(listOf(uri))
        }
    }

    fun launchFilePicker(specificMime: String? = null) {
        val mimeTypes = when (specificMime) {
            "excel" -> arrayOf(
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                "application/vnd.ms-excel",
                "application/octet-stream"
            )
            "pdf" -> arrayOf(
                "application/pdf"
            )
            "text" -> arrayOf(
                "text/csv",
                "text/plain",
                "text/comma-separated-values"
            )
            "foto", "imagem" -> arrayOf(
                "image/jpeg",
                "image/png",
                "image/webp"
            )
            else -> arrayOf(
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                "application/vnd.ms-excel",
                "application/pdf",
                "text/plain",
                "text/csv",
                "image/jpeg",
                "image/png",
                "image/*",
                "application/octet-stream",
                "*/*"
            )
        }

        if (specificMime == "foto" || specificMime == "imagem") {
            try {
                openMultipleDocumentsLauncher.launch(mimeTypes)
            } catch (_: Exception) {
                try {
                    getMultipleContentsLauncher.launch("image/*")
                } catch (e: Exception) {
                    Log.e("ImportarEscalaScreen", "Falha ao abrir seletor múltiplo de fotos", e)
                }
            }
        } else {
            try {
                openDocumentLauncher.launch(mimeTypes)
            } catch (_: Exception) {
                try {
                    getContentLauncher.launch(
                        when (specificMime) {
                            "excel" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                            "pdf" -> "application/pdf"
                            "text" -> "text/*"
                            else -> "*/*"
                        }
                    )
                } catch (e: Exception) {
                    Log.e("ImportarEscalaScreen", "Falha ao abrir seletor de documentos", e)
                }
            }
        }
    }

    // Navegação baseada no estado do ViewModel
    val telaAtual = when (uiState) {
        is ImportacaoUiState.Revisando -> "revisao"
        is ImportacaoUiState.ComplementandoMetadados -> "complemento"
        else -> "selecao"
    }

    AnimatedContent(
        targetState = telaAtual
    ) { targetState ->
        when (targetState) {
            "revisao" -> {
                ImportacaoRevisaoScreen(
                    viewModel = importacaoViewModel,
                    onVoltar = {
                        importacaoViewModel.reiniciarFluxo()
                        onImportSuccess("Importado")
                    },
                    modifier = modifier.fillMaxSize()
                )
            }
            "complemento" -> {
                val estado = uiState as ImportacaoUiState.ComplementandoMetadados
                ComplementoMetadadosScreen(
                    modifier = modifier.fillMaxSize(),
                    metadadosIniciais = estado.metadadosParciais,
                    igrejasCadastradas = estado.detecao.igrejasCadastradas,
                    datasDetectadas = estado.detecao.datasDetectadas,
                    datasResolvidas = estado.detecao.datasResolvidas,
                    onConfirmar = { metadados ->
                        importacaoViewModel.confirmarMetadados(context, metadados)
                    },
                    onCancelar = {
                        importacaoViewModel.reiniciarFluxo()
                    }
                )
            }
            else -> {
                TelaSelecaoArquivo(
                    modifier = modifier,
                    uiState = uiState,
                    onLaunchFilePicker = ::launchFilePicker,
                    importacaoViewModel = importacaoViewModel,
                    isDark = isDark
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TelaSelecaoArquivo(
    modifier: Modifier,
    uiState: ImportacaoUiState,
    onLaunchFilePicker: (String?) -> Unit,
    importacaoViewModel: ImportacaoViewModel,
    isDark: Boolean
) {
    val successColors = getSuccessColor(isDark)
    val errorColors = getErrorColor(isDark)

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.importar_scale_update),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = stringResource(R.string.importar_import_monthly),
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = 2.dp)
            )
            Text(
                text = stringResource(R.string.importar_subtitle),
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp)
            )
        }

        // Upload Zone Card
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("importar_escala_screen_card"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.UploadFile,
                            contentDescription = "Upload",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(32.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = stringResource(R.string.importar_select_file),
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Text(
                        text = stringResource(R.string.importar_supported_formats),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp, bottom = 16.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )

                    // Format Shortcuts
                    Text(
                        text = stringResource(R.string.importar_filter_format),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.Start)
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        ImportFormatBadge(
                            label = stringResource(R.string.importar_format_excel),
                            icon = Icons.Filled.TableChart,
                            enabled = uiState is ImportacaoUiState.Ocioso,
                            onClick = { onLaunchFilePicker("excel") }
                        )
                        ImportFormatBadge(
                            label = stringResource(R.string.importar_format_csv),
                            icon = Icons.Filled.Description,
                            enabled = uiState is ImportacaoUiState.Ocioso,
                            onClick = { onLaunchFilePicker("text") }
                        )
                        ImportFormatBadge(
                            label = stringResource(R.string.importar_format_pdf),
                            icon = Icons.Filled.PictureAsPdf,
                            enabled = uiState is ImportacaoUiState.Ocioso,
                            onClick = { onLaunchFilePicker("pdf") }
                        )
                        ImportFormatBadge(
                            label = stringResource(R.string.importar_format_photos),
                            icon = Icons.Filled.AddPhotoAlternate,
                            enabled = uiState is ImportacaoUiState.Ocioso,
                            onClick = { onLaunchFilePicker("foto") }
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    // Primary Action Button
                    Button(
                        onClick = { onLaunchFilePicker(null) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("btn_selecionar_arquivo_escala"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        shape = RoundedCornerShape(12.dp),
                        enabled = uiState is ImportacaoUiState.Ocioso
                    ) {
                        if (uiState is ImportacaoUiState.Processando) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.5.dp
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(text = uiState.etapa, fontSize = 14.sp)
                        } else {
                            Icon(
                                imageVector = Icons.Filled.UploadFile,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.importar_browse_device),
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp
                            )
                        }
                    }
                }
            }
        }

        // Mostra estados do ViewModel (Processando, Erro)
        when (uiState) {
            is ImportacaoUiState.Processando -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f))
                            .border(1.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp))
                            .padding(16.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                color = MaterialTheme.colorScheme.primary,
                                strokeWidth = 3.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = uiState.etapa,
                                color = MaterialTheme.colorScheme.primary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }

            is ImportacaoUiState.Erro -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(errorColors.background)
                            .border(1.dp, errorColors.border, RoundedCornerShape(12.dp))
                            .padding(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ErrorOutline,
                                contentDescription = null,
                                tint = errorColors.text,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.importar_error_title),
                                    color = errorColors.text,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = uiState.mensagemAmigavel,
                                    color = errorColors.text,
                                    fontSize = 13.sp,
                                    modifier = Modifier.padding(top = 2.dp)
                                )
                                Text(
                                    text = stringResource(R.string.importar_tip_valid_file),
                                    color = errorColors.text.copy(alpha = 0.85f),
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(top = 6.dp)
                                )
                            }
                            IconButton(
                                onClick = { importacaoViewModel.reiniciarFluxo() },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Fechar aviso",
                                    tint = errorColors.text,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            is ImportacaoUiState.Concluido -> {
                item {
                    val res = uiState.resumo
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(successColors.background)
                            .border(1.dp, successColors.border, RoundedCornerShape(12.dp))
                            .padding(16.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = successColors.text,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = stringResource(R.string.importar_success_title),
                                    color = successColors.text,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = stringResource(R.string.importar_result_summary, res.totalProcessados, res.inseridos, res.atualizados, res.substituidos),
                                    color = successColors.text.copy(alpha = 0.9f),
                                    fontSize = 13.sp,
                                    modifier = Modifier.padding(top = 2.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Estados que não precisam de UI adicional aqui (Ocioso, Escaneando, Revisando, Importando)
            is ImportacaoUiState.Ocioso -> {}
            is ImportacaoUiState.Escaneando -> {}
            is ImportacaoUiState.Revisando -> {}
            is ImportacaoUiState.Importando -> {}
            is ImportacaoUiState.ComplementandoMetadados -> {}
        }

        // Informative guidance box
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = stringResource(R.string.importar_how_it_works),
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.importar_help_step1) + "\n" +
                                stringResource(R.string.importar_help_step2) + "\n" +
                                stringResource(R.string.importar_help_step3),
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun ImportFormatBadge(
    label: String,
    icon: ImageVector,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(15.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}