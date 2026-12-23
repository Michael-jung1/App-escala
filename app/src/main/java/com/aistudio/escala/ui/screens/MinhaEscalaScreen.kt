package com.aistudio.escala.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.aistudio.escala.R
import com.aistudio.escala.data.EscalacaoPessoa
import com.aistudio.escala.data.EscalaRepository
import com.aistudio.escala.ui.components.ChurchBadge
import com.aistudio.escala.ui.components.ChurchDotIndicator
import com.aistudio.escala.ui.components.PastBadge
import com.aistudio.escala.ui.components.SearchBarWithAutocomplete
import com.aistudio.escala.ui.components.pressScale
import com.aistudio.escala.ui.theme.getChurchColor
import com.aistudio.escala.ui.theme.getErrorColor
import com.aistudio.escala.ui.theme.getSuccessColor
import com.aistudio.escala.util.DateUtils
import com.aistudio.escala.util.PreferencesManager
import com.aistudio.escala.util.SearchUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicInteger

/**
 * Estados possíveis da busca.
 * Substitui o nullable `results` por um modelo explícito e seguro.
 */
sealed interface SearchState {
    data class Idle(val lastQuery: String = "") : SearchState
    data class Loading(val query: String) : SearchState
    data class Results(val query: String, val escalacoes: List<EscalacaoPessoa>) : SearchState
    data class Error(val query: String, val message: String) : SearchState

    companion object {
        fun idle(): SearchState = Idle()
        fun loading(query: String): SearchState = Loading(query)
        fun results(query: String, escalacoes: List<EscalacaoPessoa>): SearchState = Results(query, escalacoes)
        fun error(query: String, message: String): SearchState = Error(query, message)
    }
}

enum class FiltroTempoMinhaEscala {
    FUTURAS,   // Foco inicial nas escalas presentes e futuras
    HISTORICO, // Ver escalas passadas
    TODAS      // Visão completa
}

@Composable
fun MinhaEscalaScreen(
    repository: EscalaRepository,
    preferencesManager: PreferencesManager,
    modifier: Modifier = Modifier,
    userFilter: String = "",
    onUserFilterChanged: (String) -> Unit = {},
    onNavigateToCalendar: () -> Unit = {},
    onDataUpdated: () -> Unit = {}
) {
    val coroutineScope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val today = remember { LocalDate.now() }
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val successColors = getSuccessColor(isDark)
    val errorColors = getErrorColor(isDark)

    val initialName = userFilter.ifBlank { preferencesManager.nomeUsuario ?: "" }
    var searchInput by remember { mutableStateOf(initialName) }

    // Estado unificado de busca — elimina race conditions e estados inválidos
    var searchState by remember { mutableStateOf<SearchState>(SearchState.idle()) }

    // Lista de todas as pessoas cadastradas (para autocomplete)
    var allPeople by remember { mutableStateOf<List<String>>(emptyList()) }
    var allPeopleLoaded by remember { mutableStateOf(false) }

    // Token de busca para descartar respostas obsoletas (race condition fix)
    val searchToken = remember { AtomicInteger(0) }

    // Job ativo da busca atual — permite cancelamento explícito
    var activeSearchJob by remember { mutableStateOf<Job?>(null) }

    val context = LocalContext.current

    // Estado do filtro de tempo (precisa estar antes dos LaunchedEffect que o usam)
    var filtroTempo by remember { mutableStateOf(FiltroTempoMinhaEscala.FUTURAS) }

    /**
     * Executa busca com tratamento de erro, cancelamento de busca anterior
     * e token para descartar respostas obsoletas.
     */
    fun performSearch(query: String) {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) {
            searchState = SearchState.idle()
            return
        }

        // Cancela busca anterior se houver
        activeSearchJob?.cancel()

        focusManager.clearFocus()
        val currentToken = searchToken.incrementAndGet()
        searchState = SearchState.loading(cleanQuery)

        activeSearchJob = coroutineScope.launch {
            try {
                // Resolve match exato ou fuzzy na lista de pessoas cadastradas
                val resolvedName = SearchUtils.encontrarMelhorPessoa(allPeople, cleanQuery) ?: cleanQuery

                // Verifica se a busca ainda é a mais recente (token não mudou)
                if (currentToken != searchToken.get()) {
                    return@launch // Busca obsoleta — descarta resultado
                }

                // Busca no repositório (já roda em IO via repository implementation)
                val escalacoes = repository.getEscalaPessoa(resolvedName, apenasFuturas = false)

                // Verifica token novamente após chamada de rede/BD
                if (currentToken != searchToken.get()) {
                    return@launch
                }

                if (escalacoes.isEmpty()) {
                    searchState = SearchState.error(
                        cleanQuery,
                        context.getString(R.string.minha_escala_name_not_found, cleanQuery)
                    )
                } else {
                    searchState = SearchState.results(resolvedName, escalacoes)
                    // Atualiza estado derivado e preferências
                    searchInput = resolvedName
                    preferencesManager.nomeUsuario = resolvedName
                    onUserFilterChanged(resolvedName)
                }
            } catch (e: Exception) {
                // Verifica token antes de reportar erro
                if (currentToken == searchToken.get()) {
                    searchState = SearchState.error(
                        cleanQuery,
                        context.getString(R.string.minha_escala_search_error, e.message ?: "Erro desconhecido")
                    )
                }
            } finally {
                // Garante que loading termina se a busca ainda for a atual
                if (currentToken == searchToken.get() && searchState is SearchState.Loading) {
                    searchState = SearchState.error(
                        cleanQuery,
                        context.getString(R.string.minha_escala_search_error, "Busca cancelada")
                    )
                }
                activeSearchJob = null
            }
        }
    }

    /**
     * Recarrega lista de pessoas cadastradas (pull-to-refresh ou inicialização).
     */
    fun loadAllPeople() {
        coroutineScope.launch {
            try {
                val people = repository.getPessoas()
                allPeople = people
                allPeopleLoaded = true
            } catch (e: Exception) {
                allPeople = emptyList()
                allPeopleLoaded = true
                // Log silencioso — autocomplete apenas não funciona, não quebra a tela
            }
        }
    }

    // Sincroniza se userFilter muda externamente (ex.: deep link, navegação)
    LaunchedEffect(userFilter) {
        if (userFilter != searchInput) {
            searchInput = userFilter
            // Dispara busca se veio nome válido
            if (userFilter.isNotBlank()) {
                performSearch(userFilter)
            } else {
                searchState = SearchState.idle()
            }
        }
    }

    // Carrega lista de pessoas cadastradas na inicialização
    LaunchedEffect(Unit) {
        loadAllPeople()
    }

    // Limpeza automática ao apagar todo o texto do campo
    LaunchedEffect(searchInput) {
        if (searchInput.trim().isEmpty() && searchState is SearchState.Results) {
            searchState = SearchState.idle()
            preferencesManager.nomeUsuario = ""
            onUserFilterChanged("")
        }
    }

    // Cleanup ao descartar a composição
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose {
            activeSearchJob?.cancel()
        }
    }

    // Deriva valores para UI a partir do estado unificado
    val currentSearchState = searchState
    val isLoading by remember(currentSearchState) { derivedStateOf { currentSearchState is SearchState.Loading } }
    val errorMessage by remember(currentSearchState) { derivedStateOf { (currentSearchState as? SearchState.Error)?.message } }
    val results by remember(currentSearchState) { derivedStateOf { (currentSearchState as? SearchState.Results)?.escalacoes } }
    val currentSearchedName by remember(currentSearchState) {
        derivedStateOf {
            when (currentSearchState) {
                is SearchState.Results -> currentSearchState.query
                is SearchState.Loading -> currentSearchState.query
                is SearchState.Error -> currentSearchState.query
                is SearchState.Idle -> currentSearchState.lastQuery
            }
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.minha_escala_subtitle),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.minha_escala_title_full),
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                // Botão de refresh para recarregar lista de pessoas
                if (allPeopleLoaded) {
                    IconButton(
                        onClick = { loadAllPeople() },
                        modifier = Modifier
                            .padding(end = 4.dp)
                            .testTag("btn_refresh_people")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = stringResource(R.string.minha_escala_refresh_people),
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Search bar with autocomplete
        item {
            SearchBarWithAutocomplete(
                value = searchInput,
                onValueChange = { searchInput = it },
                onSearch = { performSearch(it) },
                onClear = {
                    searchInput = ""
                    searchState = SearchState.idle()
                    preferencesManager.nomeUsuario = ""
                    onUserFilterChanged("")
                },
                allPeople = allPeople,
                placeholderText = stringResource(R.string.minha_escala_search_placeholder_example),
                showSearchButton = true,
                debounceMillis = 300L, // Aumentado de 0 para 300ms
                testTagInput = "name_search_input"
            )
        }

        // Loading state
        if (isLoading) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }
        }

        // Error message card
        errorMessage?.let { error ->
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(containerColor = errorColors.background)
                ) {
                    Text(
                        text = error,
                        modifier = Modifier.padding(16.dp),
                        color = errorColors.text,
                        fontSize = 14.sp,
                        lineHeight = 20.sp
                    )
                }
            }
        }

        // Results Presentation
        results?.let { list ->
            if (list.isNotEmpty()) {
                val todasEscalas = list
                // Separate past scales vs current/future scales
                val (escalasPassadas, escalasFuturas) = todasEscalas.partition {
                    DateUtils.isDataPassada(it.localDate, today)
                }

                val nextDuty = escalasFuturas.firstOrNull()
                val distinctChurches = todasEscalas.map { it.igreja }.distinct()

                // Hero Card: Focus on next upcoming assignment (or informative state if none)
                item {
                    if (nextDuty != null) {
                        val heroInteractionSource = remember { MutableInteractionSource() }
                        Card(
                            onClick = onNavigateToCalendar,
                            interactionSource = heroInteractionSource,
                            modifier = Modifier
                                .fillMaxWidth()
                                .pressScale(heroInteractionSource)
                                .testTag("hero_next_duty_card"),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                        ) {
                            Column(modifier = Modifier.padding(20.dp)) {
                                Text(
                                    text = stringResource(R.string.minha_escala_next_heading, currentSearchedName),
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = DateUtils.normalizarFuncao(nextDuty.funcao),
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(vertical = 4.dp)
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Place,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                                        )
                                        Text(
                                            text = nextDuty.igreja,
                                            fontSize = 14.sp,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.9f),
                                            fontWeight = FontWeight.Medium
                                        )
                                    }

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CalendarToday,
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp),
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                                        )
                                        Text(
                                            text = DateUtils.humanizarDataISO(nextDuty.dataReal).ifEmpty { nextDuty.data },
                                            fontSize = 14.sp,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.9f)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(14.dp))
                                Button(
                                    onClick = onNavigateToCalendar,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("btn_ver_escala_no_calendario")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CalendarToday,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(R.string.minha_escala_view_calendar, currentSearchedName),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    } else {
                        // All duties are past duties
                        val noFutureInteractionSource = remember { MutableInteractionSource() }
                        Card(
                            onClick = { filtroTempo = FiltroTempoMinhaEscala.HISTORICO },
                            interactionSource = noFutureInteractionSource,
                            modifier = Modifier
                                .fillMaxWidth()
                                .pressScale(noFutureInteractionSource)
                                .testTag("hero_no_future_duties_card"),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                        ) {
                            Column(modifier = Modifier.padding(20.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.History,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = stringResource(R.string.minha_escala_no_upcoming),
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Text(
                                    text = stringResource(R.string.minha_escala_all_completed, currentSearchedName, escalasPassadas.size),
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { filtroTempo = FiltroTempoMinhaEscala.HISTORICO },
                                        shape = RoundedCornerShape(8.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary
                                        ),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(stringResource(R.string.minha_escala_view_history, escalasPassadas.size), fontSize = 12.sp)
                                    }
                                    Button(
                                        onClick = onNavigateToCalendar,
                                        shape = RoundedCornerShape(8.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.surface,
                                            contentColor = MaterialTheme.colorScheme.primary
                                        ),
                                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(stringResource(R.string.minha_escala_calendar_button), fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }

                // Church Indicators (if multiple)
                if (distinctChurches.size > 1) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            distinctChurches.forEach { churchName ->
                                ChurchDotIndicator(churchName = churchName)
                            }
                        }
                    }
                }

                // Summary Stats Section: Editorial horizontal strip without boxes/cards
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Total
                        val totalInteractionSource = remember { MutableInteractionSource() }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .pressScale(totalInteractionSource)
                                .clickable(
                                    interactionSource = totalInteractionSource,
                                    indication = null
                                ) { filtroTempo = FiltroTempoMinhaEscala.TODAS }
                                .padding(vertical = 6.dp)
                                .testTag("stats_summary_total"),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "${todasEscalas.size}",
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Total",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        VerticalDivider(
                            modifier = Modifier.height(36.dp),
                            thickness = 1.dp,
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                        )

                        // Próximas
                        val proximasInteractionSource = remember { MutableInteractionSource() }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .pressScale(proximasInteractionSource)
                                .clickable(
                                    interactionSource = proximasInteractionSource,
                                    indication = null
                                ) { filtroTempo = FiltroTempoMinhaEscala.FUTURAS }
                                .padding(vertical = 6.dp)
                                .testTag("stats_summary_proximas"),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "${escalasFuturas.size}",
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.minha_escala_upcoming_tab),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        VerticalDivider(
                            modifier = Modifier.height(36.dp),
                            thickness = 1.dp,
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                        )

                        // Concluídas
                        val concluidasInteractionSource = remember { MutableInteractionSource() }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .pressScale(concluidasInteractionSource)
                                .clickable(
                                    interactionSource = concluidasInteractionSource,
                                    indication = null
                                ) { filtroTempo = FiltroTempoMinhaEscala.HISTORICO }
                                .padding(vertical = 6.dp)
                                .testTag("stats_summary_concluidas"),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "${escalasPassadas.size}",
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold,
                                color = successColors.text
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.minha_escala_completed_tab),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Rule 3: Clear UI Toggle/Filter for Present/Future vs History (Past) vs All
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Option 1: Present and Future (Initial focus)
                            FilterChip(
                                selected = filtroTempo == FiltroTempoMinhaEscala.FUTURAS,
                                onClick = { filtroTempo = FiltroTempoMinhaEscala.FUTURAS },
                                label = {
                                    Text(
                                        text = stringResource(R.string.minha_escala_upcoming_count, escalasFuturas.size),
                                        fontSize = 12.sp,
                                        fontWeight = if (filtroTempo == FiltroTempoMinhaEscala.FUTURAS) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                leadingIcon = if (filtroTempo == FiltroTempoMinhaEscala.FUTURAS) {
                                    {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                } else null,
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                modifier = Modifier.testTag("filter_chip_proximas")
                            )

                            // Option 2: History (Past scales)
                            FilterChip(
                                selected = filtroTempo == FiltroTempoMinhaEscala.HISTORICO,
                                onClick = { filtroTempo = FiltroTempoMinhaEscala.HISTORICO },
                                label = {
                                    Text(
                                        text = stringResource(R.string.minha_escala_history_count, escalasPassadas.size),
                                        fontSize = 12.sp,
                                        fontWeight = if (filtroTempo == FiltroTempoMinhaEscala.HISTORICO) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                leadingIcon = if (filtroTempo == FiltroTempoMinhaEscala.HISTORICO) {
                                    {
                                        Icon(
                                            imageVector = Icons.Default.History,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                } else null,
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    selectedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag("filter_chip_historico")
                            )

                            // Option 3: All
                            FilterChip(
                                selected = filtroTempo == FiltroTempoMinhaEscala.TODAS,
                                onClick = { filtroTempo = FiltroTempoMinhaEscala.TODAS },
                                label = {
                                    Text(
                                        text = stringResource(R.string.minha_escala_all_count, todasEscalas.size),
                                        fontSize = 12.sp
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    selectedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag("filter_chip_todas")
                            )
                        }
                    }
                }

                // Determine which duties to display based on the selected filter
                val listToShow = when (filtroTempo) {
                    FiltroTempoMinhaEscala.FUTURAS -> escalasFuturas
                    FiltroTempoMinhaEscala.HISTORICO -> escalasPassadas
                    FiltroTempoMinhaEscala.TODAS -> todasEscalas
                }

                if (listToShow.isEmpty()) {
                    item {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            shape = RoundedCornerShape(10.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = if (filtroTempo == FiltroTempoMinhaEscala.FUTURAS) {
                                        stringResource(R.string.minha_escala_no_upcoming_for_user, currentSearchedName)
                                    } else {
                                        stringResource(R.string.minha_escala_no_history)
                                    },
                                    fontSize = 14.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                )
                                if (filtroTempo == FiltroTempoMinhaEscala.FUTURAS && escalasPassadas.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Button(
                                        onClick = { filtroTempo = FiltroTempoMinhaEscala.HISTORICO },
                                        shape = RoundedCornerShape(8.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary
                                        )
                                    ) {
                                        Text(stringResource(R.string.minha_escala_view_history, escalasPassadas.size), fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // Duties list with Rule 2 applied
                    items(listToShow, key = { it.escalacaoId }) { item ->
                        val isPast = DateUtils.isDataPassada(item.localDate, today)
                        val isDutyToday = item.localDate == today
                        val churchColor = getChurchColor(item.igreja, isDark = isDark)
                        val dutyInteractionSource = remember(item.igreja, item.data, item.funcao) { MutableInteractionSource() }

                        // Rule 2: Past scales lose visual emphasis (opacity 0.60f, neutral gray stripe & badge)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(if (isPast) Modifier.alpha(0.60f) else Modifier)
                                .pressScale(dutyInteractionSource)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .border(
                                    1.dp,
                                    if (isPast) MaterialTheme.colorScheme.outline.copy(alpha = 0.4f) else MaterialTheme.colorScheme.outline,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable(
                                    interactionSource = dutyInteractionSource,
                                    indication = null
                                ) {
                                    onNavigateToCalendar()
                                }
                        ) {
                            Row(modifier = Modifier.fillMaxWidth()) {
                                // Colored side stripe: neutral gray if past, vibrant church color if upcoming/today
                                Box(
                                    modifier = Modifier
                                        .width(5.dp)
                                        .height(72.dp)
                                        .background(if (isPast) MaterialTheme.colorScheme.outline.copy(alpha = 0.5f) else churchColor.text)
                                )
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = DateUtils.normalizarFuncao(item.funcao),
                                                fontSize = 15.sp,
                                                fontWeight = if (isPast) FontWeight.Normal else FontWeight.SemiBold,
                                                color = if (isPast) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                                            )
                                            if (isDutyToday) {
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(4.dp))
                                                        .background(MaterialTheme.colorScheme.primary)
                                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                                ) {
                                                    Text(
                                                        text = stringResource(R.string.minha_escala_today),
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.onPrimary
                                                    )
                                                }
                                            } else if (isPast) {
                                                PastBadge()
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        ChurchBadge(churchName = item.igreja)
                                    }

                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = DateUtils.humanizarDataISO(item.dataReal).ifEmpty { item.data },
                                            fontSize = 13.sp,
                                            color = if (isPast) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontWeight = if (isPast) FontWeight.Normal else FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Empty state when nothing searched yet
        val currentSearchStateForEmpty = searchState
        if (currentSearchStateForEmpty is SearchState.Idle && !isLoading && errorMessage == null) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        modifier = Modifier.size(48.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.minha_escala_empty_state),
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 20.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 24.dp)
                    )
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(32.dp))
        }
    }

}