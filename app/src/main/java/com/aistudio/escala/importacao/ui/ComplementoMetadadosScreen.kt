package com.aistudio.escala.importacao.ui

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Church
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PendingActions
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.escala.R
import com.aistudio.escala.importacao.parser.DataResolvida
import com.aistudio.escala.importacao.parser.MetadadosEscala
import com.aistudio.escala.importacao.parser.ResolvedorDatas
import com.aistudio.escala.ui.theme.getErrorColor
import com.aistudio.escala.ui.theme.getSuccessColor
import com.aistudio.escala.ui.theme.getWarningColor
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/**
 * Tela exibida SOMENTE quando faltam metadados essenciais para a importação:
 * - Igreja (lista das igrejas cadastradas)
 * - Mês/Ano ou datas específicas (para LISTA_SIMPLES)
 * - Horário por data (opcional, sugere padrão da igreja)
 * Pré-preenche com o que foi inferido e rotula como inferido.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun ComplementoMetadadosScreen(
    modifier: Modifier = Modifier,
    metadadosIniciais: MetadadosEscala,
    igrejasCadastradas: List<String> = emptyList(),
    datasDetectadas: List<String> = emptyList(),
    datasResolvidas: Map<String, DataResolvida> = emptyMap(),
    onConfirmar: (MetadadosEscala) -> Unit,
    onCancelar: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val surfaceColor = MaterialTheme.colorScheme.surface
    val isDark = (0.299 * surfaceColor.red + 0.587 * surfaceColor.green + 0.114 * surfaceColor.blue) < 0.5f
    val errorColors = getErrorColor(isDark)
    val successColors = getSuccessColor(isDark)
    val warningColors = getWarningColor(isDark)

    // Estado editável
    var igrejaSelecionada by remember { mutableStateOf(metadadosIniciais.igreja ?: "") }
    var mesSelecionado by remember { mutableStateOf(metadadosIniciais.mes ?: LocalDate.now().monthValue) }
    var anoSelecionado by remember { mutableStateOf(metadadosIniciais.ano ?: LocalDate.now().year) }
    var horarioPorData by remember { mutableStateOf(metadadosIniciais.horarioPorData.toMutableMap()) }
    var coordenadores by remember { mutableStateOf(metadadosIniciais.coordenadores ?: "") }
    var mostrarSeletorDatas by remember { mutableStateOf(false) }
    var datasConfirmadas by remember { mutableStateOf<MutableMap<String, LocalDate>>(mutableMapOf()) }

    // Se já temos mês/ano do arquivo, não precisa seletor de mês/ano
    val temMesAnoDoArquivo = metadadosIniciais.mes != null && metadadosIniciais.ano != null

    // Validação: pronto para confirmar?
    val podeConfirmar = igrejaSelecionada.isNotBlank() &&
        (temMesAnoDoArquivo || (mesSelecionado > 0 && anoSelecionado > 0))

    // Cores para campos inferidos
    val corInferido = MaterialTheme.colorScheme.primary
    val corNormal = MaterialTheme.colorScheme.onSurface

    Column(
        modifier = modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = stringResource(R.string.metadata_complement_info),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.metadata_fill_subtitle),
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Card Igreja
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Church,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(stringResource(R.string.metadata_church_required), fontSize = 16.sp, fontWeight = FontWeight.Medium)
                    if (metadadosIniciais.igreja != null) {
                        BadgeInferido(stringResource(R.string.metadata_inferred_prefix, "Inferido do título"), corInferido)
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = igrejaSelecionada,
                    onValueChange = { igrejaSelecionada = it },
                    label = { Text(stringResource(R.string.metadata_church_label_full)) },
                    placeholder = { Text(stringResource(R.string.metadata_church_placeholder)) },
                    modifier = Modifier.fillMaxWidth(),
                    leadingIcon = @Composable {
                        if (igrejasCadastradas.any { it.lowercase(Locale.ROOT) == igrejaSelecionada.lowercase(Locale.ROOT) }) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = "Igreja existente",
                                tint = successColors.text,
                                modifier = Modifier.size(20.dp).padding(8.dp)
                            )
                        }
                    },
                    singleLine = true
                )

                if (igrejasCadastradas.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(stringResource(R.string.metadata_registered_churches), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val sortedIgrejas: List<String> = igrejasCadastradas.sorted()
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().height(120.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)
                    ) {
                        items(sortedIgrejas) { igreja: String ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp, horizontal = 8.dp)
                                    .background(
                                        if (igreja.lowercase(Locale.ROOT) == igrejaSelecionada.lowercase(Locale.ROOT))
                                            MaterialTheme.colorScheme.primaryContainer
                                        else
                                            Color.Transparent,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .clickable { igrejaSelecionada = igreja }
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Church,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp).padding(8.dp)
                                )
                                Text(igreja, fontSize = 14.sp)
                                if (igreja.lowercase(Locale.ROOT) == igrejaSelecionada.lowercase(Locale.ROOT)) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = "Selecionada",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Card Mês/Ano (só se não veio do arquivo)
        if (!temMesAnoDoArquivo) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CalendarMonth,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(stringResource(R.string.metadata_month_year_required), fontSize = 16.sp, fontWeight = FontWeight.Medium)
                    }
                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        // Mês
                        Column(modifier = Modifier.weight(1f)) {
                            OutlinedTextField(
                                value = mesSelecionado.toString(),
                                onValueChange = { mesSelecionado = it.toIntOrNull() ?: mesSelecionado },
                                label = { Text(stringResource(R.string.metadata_month_label)) },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                            )
                        }
                        // Ano
                        Column(modifier = Modifier.weight(1f)) {
                            OutlinedTextField(
                                value = anoSelecionado.toString(),
                                onValueChange = { anoSelecionado = it.toIntOrNull() ?: anoSelecionado },
                                label = { Text(stringResource(R.string.metadata_year_label)) },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                            )
                        }
                    }

                    // Seletor visual de mês/ano (opcional)
                    if (datasDetectadas.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(onClick = { mesSelecionado = LocalDate.now().monthValue; anoSelecionado = LocalDate.now().year }) {
                                Text(stringResource(R.string.metadata_current_month))
                            }
                            Button(onClick = { mesSelecionado = LocalDate.now().plusMonths(1).monthValue; anoSelecionado = LocalDate.now().plusMonths(1).year }) {
                                Text(stringResource(R.string.metadata_next_month))
                            }
                        }
                    }
                }
            }
        } else {
            // Mostra mês/ano inferido como confirmação
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CalendarMonth,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(stringResource(R.string.metadata_period_detected), fontSize = 16.sp, fontWeight = FontWeight.Medium)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        val mesNome = java.time.Month.of(mesSelecionado).getDisplayName(TextStyle.FULL, Locale.forLanguageTag("pt-BR"))
                        BadgeInferido("$mesNome de $anoSelecionado", successColors.text)
                        Text(stringResource(R.string.metadata_dates_title), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        // Card Datas (para LISTA_SIMPLES ou quando datas precisam confirmação)
        if (datasDetectadas.isNotEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CalendarMonth,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(stringResource(R.string.metadata_dates_title), fontSize = 16.sp, fontWeight = FontWeight.Medium)
                        if (datasResolvidas.values.any { it.inferida }) {
                            BadgeInferido(stringResource(R.string.metadata_dates_inferred_badge), warningColors.text)
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))

                    // Lista de datas com status
                    val datasList: List<String> = datasDetectadas
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)
                    ) {
                        itemsIndexed(datasList) { _, dataTexto: String ->
                            val resolvida = datasResolvidas[dataTexto]
                            val corStatus = when {
                                resolvida?.certa == false -> errorColors.text
                                resolvida?.inferida == true -> warningColors.text
                                else -> successColors.text
                            }
                            val iconeStatus = when {
                                resolvida?.certa == false -> Icons.Filled.ErrorOutline
                                resolvida?.inferida == true -> Icons.Filled.PendingActions
                                else -> Icons.Filled.CheckCircle
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp, horizontal = 8.dp)
                                    .background(
                                        if (resolvida?.certa == false) errorColors.background.copy(alpha = 0.3f)
                                        else if (resolvida?.inferida == true) warningColors.background.copy(alpha = 0.3f)
                                        else Color.Transparent,
                                        RoundedCornerShape(8.dp)
                                    )
                            ) {
                                Icon(
                                    imageVector = iconeStatus,
                                    contentDescription = null,
                                    tint = corStatus,
                                    modifier = Modifier.size(18.dp).padding(8.dp)
                                )
                                Column(modifier = Modifier.weight(1f).padding(vertical = 4.dp)) {
                                    Text(dataTexto, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                    if (resolvida != null) {
                                        if (resolvida.inferida) {
                                            Text("Data inferida: ${resolvida.data.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))} — ${resolvida.mensagem}",
                                                fontSize = 11.sp, color = warningColors.text)
                                        } else if (!resolvida.certa) {
                                            Text("⚠ ${resolvida.mensagem}", fontSize = 11.sp, color = errorColors.text)
                                        } else {
                                            Text("Confirmada: ${resolvida.data.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))}",
                                                fontSize = 11.sp, color = successColors.text)
                                        }
                                    }
                                }
                                // Para datas inferidas/incertas, permitir editar
                                if (resolvida?.inferida == true || resolvida?.certa == false) {
                                    IconButton(onClick = { mostrarSeletorDatas = true; /* TODO: abrir picker */ }) {
                                        Icon(
                                            imageVector = Icons.Filled.Add,
                                            contentDescription = "Editar data",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp).padding(8.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Card Horários por data (opcional)
        if (datasDetectadas.isNotEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CalendarMonth,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(stringResource(R.string.metadata_time_title), fontSize = 16.sp, fontWeight = FontWeight.Medium)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(stringResource(R.string.metadata_time_subtitle),
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().height(200.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)
                    ) {
                        val datasList2: List<String> = datasDetectadas
                        itemsIndexed(datasList2) { _, dataTexto: String ->
                            val horarioAtual = horarioPorData[dataTexto] ?: ""
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp, horizontal = 8.dp)
                            ) {
                                Text(dataTexto, fontSize = 14.sp, modifier = Modifier.weight(1f).width(120.dp))
                                OutlinedTextField(
                                    value = horarioAtual,
                                    onValueChange = { horarioPorData[dataTexto] = it },
                                    label = { Text(stringResource(R.string.metadata_time_label)) },
                                    modifier = Modifier.width(120.dp),
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Card Coordenadores (opcional)
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Person,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(stringResource(R.string.metadata_coordinators_title), fontSize = 16.sp, fontWeight = FontWeight.Medium)
                    if (metadadosIniciais.coordenadores != null) {
                        BadgeInferido(stringResource(R.string.metadata_inferred_prefix, "Inferido do arquivo"), corInferido)
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = coordenadores,
                    onValueChange = { coordenadores = it },
                    label = { Text(stringResource(R.string.metadata_coordinators_label)) },
                    placeholder = { Text(stringResource(R.string.metadata_coordinators_placeholder)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Botões de ação
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = onCancelar,
                modifier = Modifier.weight(1f).height(52.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(stringResource(R.string.metadata_cancel), fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            }
            Button(
                onClick = {
                    val metadadosFinais = MetadadosEscala(
                        igreja = igrejaSelecionada.ifBlank { null },
                        mes = if (temMesAnoDoArquivo) metadadosIniciais.mes else mesSelecionado,
                        ano = if (temMesAnoDoArquivo) metadadosIniciais.ano else anoSelecionado,
                        datas = datasDetectadas,
                        horarioPorData = horarioPorData.toMap(),
                        coordenadores = coordenadores.ifBlank { null },
                        tituloOriginal = metadadosIniciais.tituloOriginal
                    )
                    onConfirmar(metadadosFinais)
                },
                modifier = Modifier.weight(1f).height(52.dp),
                enabled = podeConfirmar,
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.SwapHoriz,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.metadata_confirm_continue), fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            }
        }
    }
}

@Composable
private fun BadgeInferido(texto: String, cor: Color) {
    Box(
        modifier = Modifier.padding(start = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "✦ $texto",
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = cor
        )
    }
}