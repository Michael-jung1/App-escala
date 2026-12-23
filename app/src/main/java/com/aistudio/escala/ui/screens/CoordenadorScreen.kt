package com.aistudio.escala.ui.screens

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.BackHandler
import androidx.compose.ui.res.stringResource
import com.aistudio.escala.R
import com.aistudio.escala.util.CoordenadorLockoutManager
import com.aistudio.escala.util.SecurityUtils
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material3.Checkbox
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.runtime.key
import java.time.LocalDate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.escala.data.Coordenador
import com.aistudio.escala.data.DiaComPostos
import com.aistudio.escala.data.EscalaRepository
import com.aistudio.escala.data.Igreja
import com.aistudio.escala.data.PostoItem
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import com.aistudio.escala.importacao.dados.HorarioMissaRepository
import com.aistudio.escala.importacao.dados.SqliteHorarioMissaRepository
import com.aistudio.escala.importacao.conversor.EscalaDocumentManager
import com.aistudio.escala.importacao.dados.CadastroRepository
import com.aistudio.escala.importacao.dados.ScheduleRepository
import com.aistudio.escala.importacao.extracao.ExtratorEscala
import com.aistudio.escala.importacao.extracao.FirebaseAiLogicGeminiClient
import com.aistudio.escala.importacao.repositorio.SqliteCadastroRepository
import com.aistudio.escala.importacao.repositorio.SqliteScheduleRepository
import com.aistudio.escala.importacao.ui.ImportacaoRevisaoScreen
import com.aistudio.escala.importacao.ui.ImportacaoViewModel
import com.aistudio.escala.importacao.ui.ImportacaoViewModelFactory
import com.aistudio.escala.importacao.validacao.ValidadorEscala
import com.aistudio.escala.ui.components.pressScale
import com.aistudio.escala.ui.theme.getErrorColor
import com.aistudio.escala.ui.theme.getSuccessColor
import com.aistudio.escala.util.DateUtils
import com.aistudio.escala.util.PreferencesManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val IgrejaSaver = listSaver<Igreja, Any?>(
    save = { listOf(it.id, it.nome, it.tituloEscala, it.coordenadores) },
    restore = {
        Igreja(
            id = (it[0] as Number).toLong(),
            nome = it[1] as String,
            tituloEscala = it[2] as? String,
            coordenadores = it[3] as? String
        )
    }
)

private val NullableIgrejaSaver = Saver<Igreja?, Any>(
    save = { igreja -> igreja?.let { with(IgrejaSaver) { save(it) } } },
    restore = { obj -> (obj as? List<*>)?.let { with(IgrejaSaver) { restore(it) } } }
)

private val PostoItemSaver = listSaver<PostoItem, Any?>(
    save = { listOf(it.escalacaoId, it.funcao, it.pessoaNome) },
    restore = {
        PostoItem(
            escalacaoId = (it[0] as Number).toLong(),
            funcao = it[1] as String,
            pessoaNome = it[2] as String
        )
    }
)

private val NullablePostoItemSaver = Saver<PostoItem?, Any>(
    save = { posto -> posto?.let { with(PostoItemSaver) { save(it) } } },
    restore = { obj -> (obj as? List<*>)?.let { with(PostoItemSaver) { restore(it) } } }
)

private val CoordenadorSaver = listSaver<Coordenador, Any?>(
    save = {
        listOf(
            it.id,
            it.nome,
            it.chaveAcesso,
            it.isAdmin,
            it.igrejas.map { ig -> listOf(ig.id, ig.nome, ig.tituloEscala, ig.coordenadores) }
        )
    },
    restore = {
        @Suppress("UNCHECKED_CAST")
        val rawList = it[4] as? List<List<Any?>>
        val igs = rawList?.map { ig ->
            Igreja(
                id = (ig[0] as Number).toLong(),
                nome = ig[1] as String,
                tituloEscala = ig[2] as? String,
                coordenadores = ig[3] as? String
            )
        } ?: emptyList()
        Coordenador(
            id = (it[0] as Number).toLong(),
            nome = it[1] as String,
            chaveAcesso = it[2] as String,
            isAdmin = it[3] as Boolean,
            igrejas = igs
        )
    }
)

private val NullableCoordenadorSaver = Saver<Coordenador?, Any>(
    save = { coord -> coord?.let { with(CoordenadorSaver) { save(it) } } },
    restore = { obj -> (obj as? List<*>)?.let { with(CoordenadorSaver) { restore(it) } } }
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CoordenadorScreen(
    repository: EscalaRepository,
    preferencesManager: PreferencesManager,
    modifier: Modifier = Modifier,
    onDataUpdated: () -> Unit = {}
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val successColors = getSuccessColor(isDark)
    val errorColors = getErrorColor(isDark)

    val prefs = remember(context) { context.getSharedPreferences("escala_prefs", Context.MODE_PRIVATE) }
    val defaultPrefs = remember(context) { context.getSharedPreferences("${context.packageName}_preferences", Context.MODE_PRIVATE) }

    remember(context) {
        CoordenadorLockoutManager.init(context)
    }

    // Regra 1: Variável de estado que inicia como falsa
    var isAuthorized by rememberSaveable { mutableStateOf(false) }
    var isAdmin by rememberSaveable { mutableStateOf(preferencesManager.isAdminCache) }

    // Estado da tabela de coordenador vazia (primeiro acesso)
    var isTabelaVazia by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var isCheckingTabelaVazia by remember { mutableStateOf(true) }

    fun checarTabelaVazia() {
        coroutineScope.launch {
            isCheckingTabelaVazia = true
            isTabelaVazia = repository.isTabelaCoordenadorVazia()
            isCheckingTabelaVazia = false
        }
    }

    // Estados da barreira de acesso / tela de bloqueio
    var lockPasswordInput by rememberSaveable { mutableStateOf("") }
    var lockErrorMessage by remember { mutableStateOf<String?>(null) }
    var lockErrorMessageArgs by remember { mutableStateOf<Array<Any>>(emptyArray()) }
    var isOnline by remember { mutableStateOf(false) }

    // Estado de navegação e ViewModel do novo fluxo de importação com Gemini
    var mostrandoTelaImportacao by rememberSaveable { mutableStateOf(false) }
    val importacaoViewModel: ImportacaoViewModel = viewModel(
        factory = ImportacaoViewModelFactory(
            extratorEscala = ExtratorEscala(FirebaseAiLogicGeminiClient()),
            validadorEscala = ValidadorEscala(),
            scheduleRepository = SqliteScheduleRepository(context),
            cadastroRepository = SqliteCadastroRepository(context),
            horarioMissaRepository = SqliteHorarioMissaRepository(context)
        )
    )

    // Launchers para seleção de arquivos (padrão Compose)
    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            coroutineScope.launch {
                val parsedEscala = EscalaDocumentManager.processarArquivo(context, uri)
                importacaoViewModel.processarArquivoImportado(context, parsedEscala)
                mostrandoTelaImportacao = true
            }
        }
    }

    val openMultipleDocumentsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            coroutineScope.launch {
                val parsedEscala = EscalaDocumentManager.processarArquivo(context, uris[0])
                importacaoViewModel.processarArquivoImportado(context, parsedEscala)
                mostrandoTelaImportacao = true
            }
        }
    }

    // Função para abrir seletor de arquivo por tipo MIME
    fun launchFilePicker(mimeType: String) {
        val mimeArray = arrayOf(mimeType)
        try {
            openDocumentLauncher.launch(mimeArray)
        } catch (e: Exception) {
            // Fallback para múltiplos documentos
            try {
                openMultipleDocumentsLauncher.launch(mimeArray)
            } catch (e2: Exception) {
                // Ignorar
            }
        }
    }

    // Rate limit e bloqueio contra força bruta persistido em memória
    var remainingSeconds by remember { mutableStateOf(CoordenadorLockoutManager.getRemainingSeconds()) }

    LaunchedEffect(remainingSeconds) {
        if (remainingSeconds > 0) {
            kotlinx.coroutines.delay(1000L)
            remainingSeconds = CoordenadorLockoutManager.getRemainingSeconds()
            if (remainingSeconds == 0 && lockErrorMessage?.contains("Bloqueado temporariamente") == true) {
                lockErrorMessage = null
            }
        }
    }

    // Estados do coordenador
    var coordinator by rememberSaveable(stateSaver = NullableCoordenadorSaver) { mutableStateOf<Coordenador?>(null) }
    var isLoggingIn by remember { mutableStateOf(false) }

    var selectedChurch by rememberSaveable(stateSaver = NullableIgrejaSaver) { mutableStateOf<Igreja?>(null) }
    var isChurchMenuExpanded by remember { mutableStateOf(false) }
    var showPastDays by rememberSaveable { mutableStateOf(false) }

    var scheduleDays by remember { mutableStateOf<List<DiaComPostos>>(emptyList()) }
    var isLoadingSchedule by remember { mutableStateOf(false) }

    var editingPosto by rememberSaveable(stateSaver = NullablePostoItemSaver) { mutableStateOf<PostoItem?>(null) }
    var editingDia by remember { mutableStateOf<DiaComPostos?>(null) }
    var editedName by rememberSaveable { mutableStateOf("") }
    var editDialogError by remember { mutableStateOf<String?>(null) }
    var editDialogErrorArgs by remember { mutableStateOf<Array<Any>>(emptyArray()) }
    var conflictWarningPostos by remember { mutableStateOf<List<String>?>(null) }
    var isCheckingConflict by remember { mutableStateOf(false) }
    var saveSuccessMessage by remember { mutableStateOf<String?>(null) }
    var saveSuccessMessageArgs by remember { mutableStateOf<Array<Any>>(emptyArray()) }

    // Estados do Gerenciamento de Acessos (Apenas Administrador)
    var listaAcessos by remember { mutableStateOf<List<Coordenador>>(emptyList()) }
    var showAddAccessDialog by remember { mutableStateOf(false) }
    var editingAccessCoord by remember { mutableStateOf<Coordenador?>(null) }
    var accessNomeInput by remember { mutableStateOf("") }
    var accessChaveInput by remember { mutableStateOf("") }
    var accessIsAdminInput by remember { mutableStateOf(false) }
    var accessDialogError by remember { mutableStateOf<String?>(null) }
    var accessDialogErrorArgs by remember { mutableStateOf<Array<Any>>(emptyArray()) }

    // Estados para Gerenciamento de Horários de Missa
    var showingHorarioMissa by remember { mutableStateOf(false) }
    var horariosMissa by remember { mutableStateOf<Map<Int, List<String>>>(emptyMap()) }
    var isLoadingHorarios by remember { mutableStateOf(false) }
    var showAddHorarioDialog by remember { mutableStateOf(false) }
    var editingHorarioDiaSemana by remember { mutableStateOf<Int?>(null) }
    var editingHorarioValor by remember { mutableStateOf<String?>(null) }
    var horarioInput by remember { mutableStateOf("") }
    var horarioDiaSelecionado by remember { mutableStateOf<Int>(1) }
    var horarioDialogError by remember { mutableStateOf<String?>(null) }

    fun carregarAcessos() {
        coroutineScope.launch {
            listaAcessos = repository.getCoordenadoresAcessos()
        }
    }

    // Carrega horários de missa da igreja selecionada
    fun loadHorariosMissa(igrejaId: Long) {
        isLoadingHorarios = true
        coroutineScope.launch {
            try {
                val repo = SqliteHorarioMissaRepository(context)
                val horarios = repo.listarPorIgreja(igrejaId)
                horariosMissa = horarios
            } catch (e: Exception) {
                horariosMissa = emptyMap()
            } finally {
                isLoadingHorarios = false
            }
        }
    }

    // Salva um novo horário ou edita existente
    fun saveHorarioMissa(igrejaId: Long, diaSemana: Int, horario: String, isEditing: Boolean) {
        val horarioLimpo = horario.trim()
        if (horarioLimpo.isBlank() || diaSemana !in 1..7) return

        // Valida formato HH:mm
        val timeRegex = Regex("^([01]?[0-9]|2[0-3]):[0-5][0-9]$")
        if (!horarioLimpo.matches(timeRegex)) {
            horarioDialogError = context.getString(R.string.horario_missa_time_error)
            return
        }

        coroutineScope.launch {
            val repo = SqliteHorarioMissaRepository(context)
            val success = repo.salvar(igrejaId, diaSemana, horarioLimpo)
            if (success) {
                // Atualiza lista local
                val atuais = horariosMissa[diaSemana]?.toMutableList() ?: mutableListOf()
                if (isEditing && editingHorarioValor != null) {
                    atuais.remove(editingHorarioValor)
                }
                if (horarioLimpo !in atuais) {
                    atuais.add(horarioLimpo)
                    atuais.sort()
                }
                horariosMissa = horariosMissa + (diaSemana to atuais)
                showAddHorarioDialog = false
                editingHorarioDiaSemana = null
                editingHorarioValor = null
                horarioInput = ""
                horarioDialogError = null
            } else {
                horarioDialogError = context.getString(R.string.horario_missa_duplicate)
            }
        }
    }

    // Remove um horário
    fun removeHorarioMissa(igrejaId: Long, diaSemana: Int, horario: String) {
        coroutineScope.launch {
            val repo = SqliteHorarioMissaRepository(context)
            val success = repo.remover(igrejaId, diaSemana, horario)
            if (success) {
                val atuais = horariosMissa[diaSemana]?.toMutableList() ?: mutableListOf()
                atuais.remove(horario)
                horariosMissa = horariosMissa + (diaSemana to atuais)
            }
        }
    }

    // Insere horários de exemplo
    fun insertDefaultHorarios(igrejaId: Long) {
        coroutineScope.launch {
            val repo = SqliteHorarioMissaRepository(context)
            val success = repo.inserirPadroesExemplo(igrejaId)
            if (success) {
                val horarios = repo.listarPorIgreja(igrejaId)
                horariosMissa = horarios
            }
        }
    }

    // Abre dialog para adicionar horário
    fun openAddHorarioDialog(diaSemana: Int? = null) {
        editingHorarioDiaSemana = null
        editingHorarioValor = null
        horarioInput = ""
        horarioDialogError = null
        if (diaSemana != null) {
            horarioDiaSelecionado = diaSemana
        }
        showAddHorarioDialog = true
    }

    // Abre dialog para editar horário
    fun openEditHorarioDialog(diaSemana: Int, horario: String) {
        editingHorarioDiaSemana = diaSemana
        editingHorarioValor = horario
        horarioInput = horario
        horarioDiaSelecionado = diaSemana
        horarioDialogError = null
        showAddHorarioDialog = true
    }

    // Função utilitária para verificar conexão com a internet
    fun checkInternetConnection(): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val network = cm?.activeNetwork ?: return false
            val capabilities = cm.getNetworkCapabilities(network) ?: return false
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Exception) {
            false
        }
    }

    // Ao carregar a tela, verifica rede e recupera sessão salva
    LaunchedEffect(Unit) {
        val hasNet = checkInternetConnection()
        isOnline = hasNet

        // Carrega sessão salva caso exista
        val savedKey = preferencesManager.coordenadorChave
        if (!savedKey.isNullOrBlank()) {
            val coord = repository.autenticarCoordenador(savedKey)
            if (coord != null) {
                coordinator = coord
                isAdmin = coord.isAdmin
                preferencesManager.isAdminCache = coord.isAdmin
                prefs.edit().putBoolean("isAdmin_cache", coord.isAdmin).apply()
                defaultPrefs.edit().putBoolean("isAdmin_cache", coord.isAdmin).apply()
                selectedChurch = coord.igrejas.firstOrNull()
                isAuthorized = true
                if (coord.isAdmin) carregarAcessos()
            }
        }

        if (!isAuthorized) {
            checarTabelaVazia()
        }
    }

    fun loadChurchSchedule(churchId: Long, past: Boolean) {
        isLoadingSchedule = true
        coroutineScope.launch {
            try {
                val days = repository.getPostosDaIgreja(churchId, apenasFuturas = !past)
                scheduleDays = days
            } finally {
                isLoadingSchedule = false
            }
        }
    }

    LaunchedEffect(selectedChurch?.id, showPastDays) {
        val church = selectedChurch
        if (church != null) {
            isLoadingSchedule = true
            try {
                val days = repository.getPostosDaIgreja(church.id, apenasFuturas = !showPastDays)
                scheduleDays = days
            } finally {
                isLoadingSchedule = false
            }
        } else {
            scheduleDays = emptyList()
            isLoadingSchedule = false
        }
    }

    LaunchedEffect(isAdmin, isAuthorized) {
        if (isAdmin && isAuthorized) {
            carregarAcessos()
        }
    }

    // Carrega horários de missa quando a igreja selecionada muda
    LaunchedEffect(selectedChurch?.id) {
        val church = selectedChurch
        if (church != null) {
            loadHorariosMissa(church.id)
        } else {
            horariosMissa = emptyMap()
        }
    }

    fun logout() {
        coordinator = null
        selectedChurch = null
        scheduleDays = emptyList()
        preferencesManager.limparSessaoCoordenador()
        // Volta a bloquear o acesso ao deslogar
        isAuthorized = false
        isAdmin = false
        preferencesManager.isAdminCache = false
        prefs.edit().putBoolean("isAdmin_cache", false).apply()
        defaultPrefs.edit().putBoolean("isAdmin_cache", false).apply()
        lockPasswordInput = ""
        lockErrorMessage = null
        checarTabelaVazia()
    }

    // Autenticação unificada de coordenadores: valida contra todos os coordenadores cadastrados
    fun executarLogin(codigoDigitado: String, context: Context) {
        if (CoordenadorLockoutManager.isLockedOut()) {
            val secs = CoordenadorLockoutManager.getRemainingSeconds()
            remainingSeconds = secs
            lockErrorMessage = context.getString(R.string.coordenador_wait_seconds, secs)
            lockErrorMessageArgs = emptyArray()
            return
        }

        val digitada = codigoDigitado.trim()
        if (digitada.isEmpty()) {
            lockErrorMessage = context.getString(R.string.coordenador_access_code_empty)
            lockErrorMessageArgs = emptyArray()
            return
        }

        isLoggingIn = true
        lockErrorMessage = null
        lockErrorMessageArgs = emptyArray()

        coroutineScope.launch {
            val coord = repository.autenticarCoordenador(digitada)
            if (coord != null) {
                CoordenadorLockoutManager.reset()
                remainingSeconds = 0
                coordinator = coord
                isAdmin = coord.isAdmin
                preferencesManager.isAdminCache = coord.isAdmin
                prefs.edit().putBoolean("isAdmin_cache", coord.isAdmin).apply()
                defaultPrefs.edit().putBoolean("isAdmin_cache", coord.isAdmin).apply()
                selectedChurch = coord.igrejas.firstOrNull()
                preferencesManager.coordenadorChave = if (coord.chaveAcesso.isNotBlank()) coord.chaveAcesso else SecurityUtils.hashAccessCode(digitada)
                isAuthorized = true
                lockPasswordInput = ""
                lockErrorMessage = null
                lockErrorMessageArgs = emptyArray()
                if (coord.isAdmin) carregarAcessos()
            } else {
                CoordenadorLockoutManager.recordFailedAttempt()
                if (CoordenadorLockoutManager.isLockedOut()) {
                    val secs = CoordenadorLockoutManager.getRemainingSeconds()
                    remainingSeconds = secs
                    lockErrorMessage = context.getString(R.string.coordenador_locked_temporarily, secs)
                    lockErrorMessageArgs = emptyArray()
                } else {
                    val restantes = CoordenadorLockoutManager.MAX_ATTEMPTS - CoordenadorLockoutManager.failedAttempts
                    lockErrorMessage = context.getString(R.string.coordenador_access_code_incorrect, restantes)
                    lockErrorMessageArgs = emptyArray()
                }
            }
            isLoggingIn = false
        }
    }

    fun saveEditedName(forceSave: Boolean = false) {
        val target = editingPosto ?: return
        val newName = editedName.trim()
        if (newName.isEmpty()) {
            editDialogError = "O nome não pode estar em branco."
            return
        }

        val coordId = coordinator?.id
        if (coordId == null || coordId <= 0L) {
            editDialogError = "Sessão inválida. Faça login novamente para editar a escala."
            return
        }

        val churchId = selectedChurch?.id ?: -1L
        val dataServico = editingDia?.localDate ?: LocalDate.now()

        coroutineScope.launch {
            if (!forceSave && churchId > 0L) {
                isCheckingConflict = true
                val conflitos = repository.verificarOutrasEscalacoesNaData(
                    nome = newName,
                    dataServico = dataServico,
                    igrejaId = churchId,
                    escalacaoIdAtual = target.escalacaoId
                )
                isCheckingConflict = false
                if (conflitos.isNotEmpty()) {
                    conflictWarningPostos = conflitos
                    return@launch
                }
            }

            val success = repository.atualizarEscalacao(target.escalacaoId, newName, coordId)
            if (success) {
                saveSuccessMessage = "Alteração salva com sucesso!"
                editingPosto = null
                editingDia = null
                editDialogError = null
                conflictWarningPostos = null
                // Refresh list
                selectedChurch?.let { loadChurchSchedule(it.id, showPastDays) }
                delay(3000)
                saveSuccessMessage = null
            } else {
                editDialogError = "Permissão negada ou erro ao atualizar. Você não possui vínculo com a comunidade desta escalação."
            }
        }
    }

    // Dialog for editing assignment
    if (editingPosto != null) {
        AlertDialog(
            onDismissRequest = {
                editingPosto = null
                editingDia = null
                editDialogError = null
                conflictWarningPostos = null
            },
            title = {
                Text(
                    text = "Editar escalação",
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Medium
                )
            },
            text = {
                Column {
                    Text(
                        text = "Função: ${DateUtils.normalizarFuncao(editingPosto?.funcao ?: "")}",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                    if ((editingPosto?.horario ?: "").isNotBlank()) {
                        Text(
                            text = "Horário: ${editingPosto?.horario}",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(bottom = 12.dp)
                        )
                    } else {
                        Spacer(modifier = Modifier.padding(bottom = 12.dp))
                    }
                    OutlinedTextField(
                        value = editedName,
                        onValueChange = {
                            editedName = it
                            if (editDialogError != null) editDialogError = null
                        },
                        label = { Text("Nome da pessoa") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_person_name_input"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline
                        )
                    )
                    if (editDialogError != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = editDialogError ?: "",
                            color = MaterialTheme.colorScheme.error,
                            fontSize = 12.sp,
                            lineHeight = 16.sp
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { saveEditedName() },
                    enabled = !isCheckingConflict,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.testTag("save_person_name_button")
                ) {
                    if (isCheckingConflict) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text("Salvar")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    editingPosto = null
                    editingDia = null
                    editDialogError = null
                    conflictWarningPostos = null
                }) {
                    Text("Cancelar")
                }
            }
        )
    }

    // Diálogo de aviso de escala duplicada no mesmo dia (Aviso não bloqueante)
    if (conflictWarningPostos != null) {
        val funcoesTexto = conflictWarningPostos!!.joinToString(", ")
        val nomePessoa = editedName.trim()
        AlertDialog(
            onDismissRequest = {
                // Cancela apenas o aviso; mantém o diálogo de edição aberto com o texto preservado
                conflictWarningPostos = null
            },
            title = {
                Text(
                    text = "Aviso de escala no mesmo dia",
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Serif
                )
            },
            text = {
                Text(
                    text = "$nomePessoa já está escalado(a) em $funcoesTexto neste mesmo dia. Deseja confirmar mesmo assim?",
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        conflictWarningPostos = null
                        saveEditedName(forceSave = true)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.testTag("confirm_conflict_save_button")
                ) {
                    Text("Confirmar mesmo assim")
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = {
                        // Cancela apenas o aviso; mantém o diálogo de edição aberto sem perder o que foi escrito
                        conflictWarningPostos = null
                    },
                    modifier = Modifier.testTag("cancel_conflict_save_button")
                ) {
                    Text("Cancelar")
                }
            }
        )
    }

    // Diálogo de Criar / Editar Acesso (Apenas Administrador)
    if (showAddAccessDialog || editingAccessCoord != null) {
        val isEditing = editingAccessCoord != null
        AlertDialog(
            onDismissRequest = {
                showAddAccessDialog = false
                editingAccessCoord = null
                accessDialogError = null
            },
            title = {
                Text(
                    text = if (isEditing) "Editar Acesso" else "Novo Acesso de Coordenador",
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = accessNomeInput,
                        onValueChange = {
                            accessNomeInput = it
                            accessDialogError = null
                        },
                        label = { Text("Nome do Coordenador") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = accessChaveInput,
                        onValueChange = {
                            accessChaveInput = it.uppercase()
                            accessDialogError = null
                        },
                        label = { Text("Senha / Chave de Acesso") },
                        placeholder = { Text(if (isEditing) "Deixe em branco para manter a atual" else "Ex: COORD123") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Nível Administrador",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Pode gerenciar senhas e acessos",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = accessIsAdminInput,
                            onCheckedChange = { accessIsAdminInput = it }
                        )
                    }

                    if (accessDialogError != null) {
                        Text(
                            text = accessDialogError ?: "",
                            color = MaterialTheme.colorScheme.error,
                            fontSize = 12.sp
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val nome = accessNomeInput.trim()
                        val chave = accessChaveInput.trim()
                        if (nome.isEmpty() || (!isEditing && chave.isEmpty())) {
                            accessDialogError = if (isEditing) "Preencha o nome do coordenador." else "Preencha o nome e a chave de acesso."
                            return@Button
                        }
                        if (!isAdmin) {
                            accessDialogError = "Apenas administradores podem gerenciar ou conceder privilégios de acesso."
                            return@Button
                        }
                        coroutineScope.launch {
                            val target = editingAccessCoord
                            if (target != null) {
                                val ok = repository.atualizarCoordenadorAcesso(target.id, nome, chave, accessIsAdminInput)
                                if (ok) {
                                    carregarAcessos()
                                    showAddAccessDialog = false
                                    editingAccessCoord = null
                                    accessDialogError = null
                                    saveSuccessMessage = "Acesso de \"$nome\" atualizado com sucesso!"
                                } else {
                                    accessDialogError = "Erro ao atualizar. Tente outra chave."
                                }
                            } else {
                                val ok = repository.salvarCoordenadorAcesso(nome, chave, accessIsAdminInput)
                                if (ok) {
                                    carregarAcessos()
                                    showAddAccessDialog = false
                                    editingAccessCoord = null
                                    accessDialogError = null
                                    saveSuccessMessage = "Coordenador \"$nome\" cadastrado com sucesso!"
                                } else {
                                    accessDialogError = "Chave de acesso já existente ou erro ao salvar."
                                }
                            }
                        }
                    }
                ) {
                    Text("Salvar")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showAddAccessDialog = false
                        editingAccessCoord = null
                        accessDialogError = null
                    }
                ) {
                    Text("Cancelar")
                }
            }
        )
    }

    // Diálogo para Adicionar / Editar Horário de Missa
    if (showAddHorarioDialog) {
        val church = selectedChurch
        val isEditing = editingHorarioDiaSemana != null && editingHorarioValor != null
        val igrejaId = church?.id ?: -1L
        val diaLabels = mapOf(
            1 to stringResource(R.string.dia_semana_segunda),
            2 to stringResource(R.string.dia_semana_terca),
            3 to stringResource(R.string.dia_semana_quarta),
            4 to stringResource(R.string.dia_semana_quinta),
            5 to stringResource(R.string.dia_semana_sexta),
            6 to stringResource(R.string.dia_semana_sabado),
            7 to stringResource(R.string.dia_semana_domingo)
        )
        var selectedDay by remember { mutableStateOf(horarioDiaSelecionado) }

        AlertDialog(
            onDismissRequest = {
                showAddHorarioDialog = false
                editingHorarioDiaSemana = null
                editingHorarioValor = null
                horarioInput = ""
                horarioDialogError = null
                horarioDiaSelecionado = 1
            },
            title = {
                Text(
                    text = if (isEditing) stringResource(R.string.horario_missa_edit) else stringResource(R.string.horario_missa_add),
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    // Dropdown para dia da semana (somente leitura - o dia é selecionado pelo botão "+" de cada linha)
                    Text(
                        text = "${stringResource(R.string.horario_missa_day_label)}: ${diaLabels[selectedDay] ?: ""}",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    // Campo de horário
                    OutlinedTextField(
                        value = horarioInput,
                        onValueChange = {
                            horarioInput = it.uppercase()
                            if (horarioDialogError != null) horarioDialogError = null
                        },
                        label = { Text(stringResource(R.string.horario_missa_time_label)) },
                        placeholder = { Text(stringResource(R.string.horario_missa_time_placeholder)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = {
                            if (igrejaId > 0 && horarioInput.isNotBlank()) {
                                saveHorarioMissa(igrejaId, selectedDay, horarioInput, isEditing)
                            }
                        }),
                        visualTransformation = object : VisualTransformation {
                            override fun filter(text: AnnotatedString): TransformedText {
                                val digitsOnly = text.text.filter { it.isDigit() }
                                val formatted = StringBuilder()
                                digitsOnly.forEachIndexed { index, char ->
                                    if (index == 2) formatted.append(':')
                                    formatted.append(char)
                                }
                                return TransformedText(
                                    AnnotatedString(formatted.toString()),
                                    object : OffsetMapping {
                                        override fun originalToTransformed(offset: Int): Int = offset + (if (offset > 2) 1 else 0)
                                        override fun transformedToOriginal(offset: Int): Int = offset - (if (offset > 2) 1 else 0)
                                    }
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("horario_missa_time_input"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline
                        )
                    )

                    if (horarioDialogError != null) {
                        Text(
                            text = horarioDialogError ?: "",
                            color = MaterialTheme.colorScheme.error,
                            fontSize = 12.sp
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (igrejaId > 0 && horarioInput.isNotBlank()) {
                            saveHorarioMissa(igrejaId, selectedDay, horarioInput, isEditing)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.testTag("save_horario_missa_button")
                ) {
                    Text("Salvar")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showAddHorarioDialog = false
                    editingHorarioDiaSemana = null
                    editingHorarioValor = null
                    horarioInput = ""
                    horarioDialogError = null
                    horarioDiaSelecionado = 1
                }) {
                    Text("Cancelar")
                }
            }
        )
    }

    // Ao estar autenticado na aba Coordenador, o botão Voltar desconecta a sessão e retorna à tela de bloqueio
    BackHandler(enabled = isAuthorized) {
        logout()
    }

    // Controle de interface: Se não estiver autorizado ou coordinator for nulo, exibe primeiro acesso ou tela de login
    if (!isAuthorized || coordinator == null) {
        if (isCheckingTabelaVazia && isTabelaVazia == null) {
            Box(
                modifier = modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(36.dp),
                    color = MaterialTheme.colorScheme.primary
                )
            }
        } else if (isTabelaVazia == true) {
            PrimeiroAcessoScreen(
                onPrimeiroAdminCriado = { novoAdmin, chaveGerada ->
                    coroutineScope.launch {
                        val ok = repository.cadastrarPrimeiroAdmin(novoAdmin, chaveGerada)
                        if (ok) {
                            val coord = repository.autenticarCoordenador(chaveGerada)
                            if (coord != null) {
                                CoordenadorLockoutManager.reset()
                                remainingSeconds = 0
                                coordinator = coord
                                isAdmin = coord.isAdmin
                                preferencesManager.isAdminCache = coord.isAdmin
                                prefs.edit().putBoolean("isAdmin_cache", coord.isAdmin).apply()
                                defaultPrefs.edit().putBoolean("isAdmin_cache", coord.isAdmin).apply()
                                selectedChurch = coord.igrejas.firstOrNull()
                                preferencesManager.coordenadorChave = coord.chaveAcesso
                                isAuthorized = true
                                isTabelaVazia = false
                                lockPasswordInput = ""
                                lockErrorMessage = null
                                carregarAcessos()
                            }
                        }
                    }
                },
                modifier = modifier
            )
        } else {
            val context = LocalContext.current
            CoordenadorLockScreen(
                passwordInput = lockPasswordInput,
                onPasswordChange = {
                    lockPasswordInput = it
                    if (lockErrorMessage != null) lockErrorMessage = null
                },
                onLoginClick = { executarLogin(lockPasswordInput, context) },
                errorMessage = lockErrorMessage,
                isOnline = isOnline,
                isDark = isDark,
                isLockedOut = remainingSeconds > 0,
                remainingSeconds = remainingSeconds,
                isLoading = isLoggingIn,
                modifier = modifier
            )
        }
    } else if (mostrandoTelaImportacao) {
        // Novo Fluxo de Importação com IA Gemini + Scanner + Revisão
        BackHandler(enabled = true) {
            mostrandoTelaImportacao = false
        }
        ImportacaoRevisaoScreen(
            viewModel = importacaoViewModel,
            onVoltar = {
                mostrandoTelaImportacao = false
                selectedChurch?.let { loadChurchSchedule(it.id, showPastDays) }
                onDataUpdated()
            },
            modifier = modifier
        )
    } else {
        // --- COORDINATOR DASHBOARD ---
        val coord = coordinator!!
        val firstName = coord.nome.split(" ").firstOrNull() ?: coord.nome

            LazyColumn(
                modifier = modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column {
                            Text(
                                text = "Painel do coordenador",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                letterSpacing = 0.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Olá, $firstName",
                                style = MaterialTheme.typography.headlineLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }

                        OutlinedButton(
                            onClick = { logout() },
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.testTag("coordinator_logout_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Sair",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Church Selector & History Toggle
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (coord.igrejas.size > 1) {
                            ExposedDropdownMenuBox(
                                expanded = isChurchMenuExpanded,
                                onExpandedChange = { isChurchMenuExpanded = !isChurchMenuExpanded },
                                modifier = Modifier.weight(1f)
                            ) {
                                OutlinedTextField(
                                    value = selectedChurch?.nome ?: "",
                                    onValueChange = {},
                                    readOnly = true,
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Place,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    },
                                    trailingIcon = {
                                        ExposedDropdownMenuDefaults.TrailingIcon(expanded = isChurchMenuExpanded)
                                    },
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                                        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                                        unfocusedContainerColor = MaterialTheme.colorScheme.surface
                                    ),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .menuAnchor()
                                )

                                ExposedDropdownMenu(
                                    expanded = isChurchMenuExpanded,
                                    onDismissRequest = { isChurchMenuExpanded = false }
                                ) {
                                    coord.igrejas.forEach { church ->
                                        DropdownMenuItem(
                                            text = { Text(church.nome) },
                                            onClick = {
                                                if (selectedChurch?.id != church.id) {
                                                    isLoadingSchedule = true
                                                    selectedChurch = church
                                                }
                                                isChurchMenuExpanded = false
                                            }
                                        )
                                    }
                                }
                            }
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Place,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = selectedChurch?.nome ?: "",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        // History Toggle Button
                        OutlinedButton(
                            onClick = {
                                isLoadingSchedule = true
                                showPastDays = !showPastDays
                            },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(
                                1.dp,
                                if (showPastDays) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                            ),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (showPastDays) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
                            ),
                            modifier = Modifier.testTag("toggle_history_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.History,
                                contentDescription = null,
                                tint = if (showPastDays) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (showPastDays) "Ocultar passados" else "Ver passados",
                                fontSize = 12.sp,
                                color = if (showPastDays) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Seção 'Gerenciamento de Acessos' - Exclusiva para Administradores (if (isAdmin))
                if (isAdmin) {
                    item {
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.AdminPanelSettings,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(24.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column {
                                            Text(
                                                text = "Gerenciamento de Acessos",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 15.sp,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "Apenas administradores podem ver e gerenciar senhas",
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }

                                    IconButton(
                                        onClick = {
                                            accessNomeInput = ""
                                            accessChaveInput = ""
                                            accessIsAdminInput = false
                                            editingAccessCoord = null
                                            accessDialogError = null
                                            showAddAccessDialog = true
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Add,
                                            contentDescription = "Novo Coordenador",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(12.dp))

                                if (listaAcessos.isEmpty()) {
                                    Text(
                                        text = "Nenhum acesso cadastrado além do padrão.",
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listaAcessos.forEach { itemCoord ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(MaterialTheme.colorScheme.surface)
                                                    .border(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
                                                .padding(horizontal = 12.dp, vertical = 8.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Icon(
                                                        imageVector = if (itemCoord.isAdmin) Icons.Default.Security else Icons.Default.Person,
                                                        contentDescription = null,
                                                        tint = if (itemCoord.isAdmin) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Column {
                                                        Text(
                                                            text = itemCoord.nome,
                                                            fontWeight = FontWeight.Medium,
                                                            fontSize = 14.sp
                                                        )
                                                        Text(
                                                            text = "${if (SecurityUtils.isHash(itemCoord.chaveAcesso.trim())) "Chave: [Hash PBKDF2]" else "Chave: ${itemCoord.chaveAcesso}"} ${if (itemCoord.isAdmin) "• Administrador" else "• Coordenador"}",
                                                            fontSize = 12.sp,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                }

                                                Row {
                                                    IconButton(
                                                        onClick = {
                                                            editingAccessCoord = itemCoord
                                                            accessNomeInput = itemCoord.nome
                                                            accessChaveInput = ""
                                                            accessIsAdminInput = itemCoord.isAdmin
                                                            accessDialogError = null
                                                        },
                                                        modifier = Modifier.size(32.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Default.Edit,
                                                            contentDescription = "Editar",
                                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }

                                                    // Impede excluir a si mesmo
                                                    if (itemCoord.id != coord.id) {
                                                        IconButton(
                                                            onClick = {
                                                                coroutineScope.launch {
                                                                    repository.excluirCoordenadorAcesso(itemCoord.id)
                                                                    carregarAcessos()
                                                                    saveSuccessMessage = "Acesso removido com sucesso!"
                                                                }
                                                            },
                                                            modifier = Modifier.size(32.dp)
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Default.Delete,
                                                                contentDescription = "Excluir",
                                                                tint = MaterialTheme.colorScheme.error,
                                                                modifier = Modifier.size(18.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Seção de Sincronização Cloud Firestore (Etapa 1)
                item {
                    var isSyncingCloud by remember { mutableStateOf(false) }
                    var syncStatusMsg by remember { mutableStateOf<String?>(null) }

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("card_sincronizacao_firestore"),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.primary),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CloudSync,
                                        contentDescription = "Sincronização Nuvem",
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Sincronização em Nuvem (Firestore)",
                                        fontFamily = FontFamily.Serif,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Publique o período atual para os demais usuários ou baixe atualizações",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        val igrejaAtual = selectedChurch
                                        if (igrejaAtual == null) {
                                            syncStatusMsg = "Selecione uma igreja primeiro."
                                            return@OutlinedButton
                                        }
                                        val referenciaPeriodo = scheduleDays.firstOrNull()?.let {
                                            // Obtém o período ou usa o mês atual formatado
                                            "Outubro de 2026"
                                        } ?: "Outubro de 2026"

                                        isSyncingCloud = true
                                        syncStatusMsg = null
                                        coroutineScope.launch {
                                            val res = repository.sincronizarPeriodosDaNuvem(igrejaAtual.id)
                                            isSyncingCloud = false
                                            syncStatusMsg = when (res) {
                                                is com.aistudio.escala.sync.SyncResult.Success -> res.mensagem
                                                is com.aistudio.escala.sync.SyncResult.Ignorado -> res.motivo
                                                is com.aistudio.escala.sync.SyncResult.Error -> res.mensagem
                                            }
                                            if (res is com.aistudio.escala.sync.SyncResult.Success) {
                                                selectedChurch?.let { loadChurchSchedule(it.id, showPastDays) }
                                                onDataUpdated()
                                            }
                                        }
                                    },
                                    enabled = !isSyncingCloud,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("btn_baixar_nuvem")
                                ) {
                                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Baixar Nuvem", fontSize = 12.sp)
                                }

                                Button(
                                    onClick = {
                                        val igrejaAtual = selectedChurch
                                        if (igrejaAtual == null) {
                                            syncStatusMsg = "Selecione uma igreja para publicar."
                                            return@Button
                                        }
                                        // Pega o período ativo do topo ou padrão
                                        val referenciaPeriodo = "Outubro de 2026"

                                        isSyncingCloud = true
                                        syncStatusMsg = null
                                        coroutineScope.launch {
                                            val res = repository.publicarPeriodoParaNuvem(igrejaAtual.id, referenciaPeriodo)
                                            isSyncingCloud = false
                                            syncStatusMsg = when (res) {
                                                is com.aistudio.escala.sync.SyncResult.Success -> res.mensagem
                                                is com.aistudio.escala.sync.SyncResult.Ignorado -> res.motivo
                                                is com.aistudio.escala.sync.SyncResult.Error -> res.mensagem
                                            }
                                        }
                                    },
                                    enabled = !isSyncingCloud,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("btn_publicar_nuvem")
                                ) {
                                    if (isSyncingCloud) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Publicar", fontSize = 12.sp)
                                    }
                                }
                            }

                            if (syncStatusMsg != null) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = syncStatusMsg ?: "",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                // Seção de Gerenciamento de Horários de Missa
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("card_horarios_missa"),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f)
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f))
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(MaterialTheme.colorScheme.secondary),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.AccessTime,
                                            contentDescription = stringResource(R.string.horario_missa_content_desc),
                                            tint = MaterialTheme.colorScheme.onSecondary,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }

                                    Spacer(modifier = Modifier.width(12.dp))

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.horario_missa_title),
                                            fontFamily = FontFamily.Serif,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = stringResource(R.string.horario_missa_subtitle),
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                // Botão inserir exemplos
                                OutlinedButton(
                                    onClick = {
                                        selectedChurch?.let { insertDefaultHorarios(it.id) }
                                    },
                                    enabled = selectedChurch != null && !isLoadingHorarios,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.testTag("btn_inserir_exemplos_horarios")
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(stringResource(R.string.horario_missa_insert_defaults), fontSize = 12.sp)
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            if (selectedChurch == null) {
                                Text(
                                    text = stringResource(R.string.horario_missa_no_church_selected),
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 16.dp)
                                )
                            } else if (isLoadingHorarios) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        text = stringResource(R.string.loading),
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            } else {
                                // Dias da semana em ordem: 1=Segunda ... 7=Domingo
                                val diasOrdenados = listOf(1, 2, 3, 4, 5, 6, 7)
                                val diaLabels = mapOf(
                                    1 to stringResource(R.string.dia_semana_segunda),
                                    2 to stringResource(R.string.dia_semana_terca),
                                    3 to stringResource(R.string.dia_semana_quarta),
                                    4 to stringResource(R.string.dia_semana_quinta),
                                    5 to stringResource(R.string.dia_semana_sexta),
                                    6 to stringResource(R.string.dia_semana_sabado),
                                    7 to stringResource(R.string.dia_semana_domingo)
                                )

                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    diasOrdenados.forEach { diaSemana ->
                                        val horariosDoDia = horariosMissa[diaSemana] ?: emptyList()
                                        val label = diaLabels[diaSemana] ?: ""

                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 4.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            // Label do dia
                                            Text(
                                                text = label,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier
                                                    .width(100.dp)
                                                    .padding(start = 4.dp)
                                            )

                                            // Horários ou botão adicionar
                                            if (horariosDoDia.isNotEmpty()) {
                                                Row(
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    horariosDoDia.forEach { horario ->
                                                        Box(
                                                            modifier = Modifier
                                                                .padding(horizontal = 2.dp)
                                                                .background(MaterialTheme.colorScheme.primaryContainer)
                                                                .clip(RoundedCornerShape(6.dp))
                                                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                                        ) {
                                                            Row(
                                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                                verticalAlignment = Alignment.CenterVertically
                                                            ) {
                                                                Text(
                                                                    text = horario,
                                                                    fontSize = 12.sp,
                                                                    fontWeight = FontWeight.Medium,
                                                                    fontFamily = FontFamily.Monospace,
                                                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                                                )
                                                                IconButton(
                                                                    onClick = {
                                                                        openEditHorarioDialog(diaSemana, horario)
                                                                    },
                                                                    modifier = Modifier.size(28.dp)
                                                                ) {
                                                                    Icon(
                                                                        imageVector = Icons.Default.Edit,
                                                                        contentDescription = "Editar $horario",
                                                                        tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                                                                        modifier = Modifier.size(14.dp)
                                                                    )
                                                                }
                                                                IconButton(
                                                                    onClick = {
                                                                        removeHorarioMissa(selectedChurch!!.id, diaSemana, horario)
                                                                    },
                                                                    modifier = Modifier.size(28.dp)
                                                                ) {
                                                                    Icon(
                                                                        imageVector = Icons.Default.Delete,
                                                                        contentDescription = "Excluir $horario",
                                                                        tint = MaterialTheme.colorScheme.error.copy(alpha = 0.7f),
                                                                        modifier = Modifier.size(14.dp)
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }
                                                    // Botão adicionar mais
                                                    IconButton(
                                                        onClick = { openAddHorarioDialog(diaSemana) },
                                                        modifier = Modifier
                                                            .size(32.dp)
                                                            .padding(start = 4.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Default.Add,
                                                            contentDescription = "Adicionar horário para $label",
                                                            tint = MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                }
                                            } else {
                                                // Sem horários - botão adicionar
                                                Row(
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Text(
                                                        text = stringResource(R.string.horario_missa_empty),
                                                        fontSize = 12.sp,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    IconButton(
                                                        onClick = { openAddHorarioDialog(diaSemana) },
                                                        modifier = Modifier.size(32.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Default.Add,
                                                            contentDescription = "Adicionar horário para $label",
                                                            tint = MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Seção de Importação de Escala (Excel, CSV, PDF, Foto) - Excel como principal
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("card_importacao_escala_opcoes"),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.UploadFile,
                                        contentDescription = "Importar Escala",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Importar Escala",
                                        fontFamily = FontFamily.Serif,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Selecione o formato do arquivo para importar",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            // Botões de formato - Excel como principal
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                CoordenadorImportFormatButton(
                                    label = stringResource(R.string.importar_format_excel),
                                    icon = Icons.Filled.TableChart,
                                    description = "Planilha .xlsx ou .xls",
                                    onClick = { launchFilePicker("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet") }
                                )
                                CoordenadorImportFormatButton(
                                    label = stringResource(R.string.importar_format_csv),
                                    icon = Icons.Filled.Description,
                                    description = "CSV ou texto .csv/.txt",
                                    onClick = { launchFilePicker("text/csv") }
                                )
                                CoordenadorImportFormatButton(
                                    label = stringResource(R.string.importar_format_pdf),
                                    icon = Icons.Filled.PictureAsPdf,
                                    description = "Documento PDF",
                                    onClick = { launchFilePicker("application/pdf") }
                                )
                                CoordenadorImportFormatButton(
                                    label = stringResource(R.string.importar_format_photos),
                                    icon = Icons.Filled.AddPhotoAlternate,
                                    description = "Foto/Imagem (OCR local)",
                                    onClick = { launchFilePicker("image/*") }
                                )
                            }
                        }
                    }
                }

                // Save Success Banner
                if (saveSuccessMessage != null) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(successColors.background)
                                .border(1.dp, successColors.border, RoundedCornerShape(8.dp))
                                .padding(12.dp)
                        ) {
                            Text(
                                text = saveSuccessMessage ?: "",
                                color = successColors.text,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                // Schedule Cards by Day
                if (isLoadingSchedule) {
                    item {
                        ScheduleLoadingFeedback(churchName = selectedChurch?.nome)
                    }
                } else if (scheduleDays.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (showPastDays) "Nenhuma escalação encontrada." else "Nenhum dia futuro. Tente \"Ver passados\".",
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 16.dp)
                            )
                        }
                    }
                } else {
                    items(scheduleDays, key = { it.id }) { dia ->
                        val partes = dia.dataServico.split(" ")
                        val diaSemana = partes.getOrNull(0) ?: dia.dataServico
                        val numero = partes.getOrNull(1) ?: ""
                        val isPast = dia.dataReal?.let { DateUtils.isDataPassada(it) } ?: false

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(if (isPast) Modifier.alpha(0.65f) else Modifier)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .border(
                                    1.dp,
                                    if (isPast) MaterialTheme.colorScheme.outline.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outline,
                                    RoundedCornerShape(12.dp)
                                )
                        ) {
                            Column {
                                // Header: Weekday + Day Number
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(
                                            if (isPast) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.primaryContainer
                                        )
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.Bottom
                                    ) {
                                        Text(
                                            text = diaSemana,
                                            fontFamily = FontFamily.Serif,
                                            fontSize = 17.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (isPast) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                        Text(
                                            text = numero,
                                            fontSize = 14.sp,
                                            color = if (isPast) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                        )
                                    }

                                    if (isPast) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(MaterialTheme.colorScheme.surface)
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = "Passado",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }

                                // Postos List with inline click to edit
                                dia.postos.forEachIndexed { index, posto ->
                                    key(posto.escalacaoId) {
                                        val postoInteractionSource = remember(posto.escalacaoId, posto.pessoaNome, posto.funcao, posto.horario) { MutableInteractionSource() }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .pressScale(postoInteractionSource)
                                            .clickable(
                                                interactionSource = postoInteractionSource,
                                                indication = null
                                            ) {
                                                editingDia = dia
                                                editingPosto = posto
                                                editedName = posto.pessoaNome
                                                editDialogError = null
                                                conflictWarningPostos = null
                                            }
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = DateUtils.normalizarFuncao(posto.funcao),
                                                fontSize = 14.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            if (posto.horario.isNotBlank()) {
                                                Text(
                                                    text = posto.horario,
                                                    fontSize = 11.sp,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    fontWeight = FontWeight.Medium
                                                )
                                            }
                                        }

                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = posto.pessoaNome,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Icon(
                                                imageVector = Icons.Default.Edit,
                                                contentDescription = "Editar ${posto.pessoaNome}",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }

                                    if (index < dia.postos.size - 1) {
                                        HorizontalDivider(
                                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                                            modifier = Modifier.padding(horizontal = 16.dp)
                                        )
                                    }
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    Spacer(modifier = Modifier.height(32.dp))
                }
            }
        }
    }

/**
 * Tela de Bloqueio para a aba Coordenador.
 * Exibe apenas um campo de texto para a senha e um botão 'Entrar',
 * com suporte à visualização de status de conexão e mensagens de validação.
 */
@Composable
private fun CoordenadorLockScreen(
    passwordInput: String,
    onPasswordChange: (String) -> Unit,
    onLoginClick: () -> Unit,
    errorMessage: String?,
    isOnline: Boolean,
    isDark: Boolean,
    isLockedOut: Boolean = false,
    remainingSeconds: Int = 0,
    isLoading: Boolean = false,
    modifier: Modifier = Modifier
) {
    var isPasswordVisible by rememberSaveable { mutableStateOf(false) }
    val errorColors = getErrorColor(isDark)

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 24.dp)
            .testTag("lock_screen_container"),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Ícone de Cadeado / Segurança
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = "Bloqueio de segurança",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(36.dp)
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            text = "Área do Coordenador",
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.5.sp,
            color = MaterialTheme.colorScheme.primary
        )

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = "Acesso Restrito",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "Digite seu código de acesso para entrar no painel de coordenação.",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            lineHeight = 18.sp,
            modifier = Modifier.padding(horizontal = 16.dp)
        )

        Spacer(modifier = Modifier.height(16.dp))

        // Indicador de Conexão / Cache
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .background(
                    if (isOnline) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                    else MaterialTheme.colorScheme.surfaceVariant
                )
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = if (isOnline) Icons.Default.Wifi else Icons.Default.WifiOff,
                contentDescription = null,
                tint = if (isOnline) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = if (isOnline) stringResource(R.string.coordenador_online_status) else stringResource(R.string.coordenador_offline_status),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = if (isOnline) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Campo de texto para digitar o código de acesso
        OutlinedTextField(
            value = passwordInput,
            onValueChange = onPasswordChange,
            enabled = !isLockedOut && !isLoading,
            placeholder = { Text(if (isLockedOut) stringResource(R.string.coordenador_locked_out) else stringResource(R.string.coordenador_access_code_label)) },
            label = { Text(stringResource(R.string.coordenador_access_code_label)) },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.Key,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            trailingIcon = {
                IconButton(onClick = { isPasswordVisible = !isPasswordVisible }, enabled = !isLockedOut && !isLoading) {
                    Icon(
                        imageVector = if (isPasswordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                        contentDescription = if (isPasswordVisible) stringResource(R.string.a11y_hide_password) else stringResource(R.string.a11y_show_password),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            visualTransformation = if (isPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Characters,
                keyboardType = KeyboardType.Ascii,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(onDone = { if (!isLockedOut && !isLoading) onLoginClick() }),
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("lock_password_input")
        )

        // Banner de erro caso a validação falhe
        if (errorMessage != null) {
            Spacer(modifier = Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(errorColors.background)
                    .border(1.dp, errorColors.border, RoundedCornerShape(8.dp))
                    .padding(12.dp)
            ) {
                Text(
                    text = errorMessage!!,
                    color = errorColors.text,
                    fontSize = 13.sp,
                    lineHeight = 18.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Botão 'Entrar'
        Button(
            onClick = onLoginClick,
            enabled = !isLockedOut && !isLoading && passwordInput.isNotBlank(),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("lock_login_button")
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = MaterialTheme.colorScheme.onPrimary,
                    strokeWidth = 2.dp
                )
            } else {
                Text(
                    text = if (isLockedOut) "Aguarde (${remainingSeconds}s)" else "Entrar",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            text = "Validação segura offline via cache local.",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            lineHeight = 16.sp
        )
    }
}

@Composable
private fun ScheduleLoadingFeedback(churchName: String? = null) {
    val transition = rememberInfiniteTransition(label = "skeleton_shimmer")
    val alpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.8f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 800, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "skeleton_alpha"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp)
            .testTag("schedule_loading_indicator"),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Indicador centralizado com status
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                strokeWidth = 2.5.dp,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = if (!churchName.isNullOrBlank()) "Carregando escala de $churchName..." else "Carregando escala litúrgica...",
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Medium
            )
        }

        // Cartões Skeleton simulando os dias e postos litúrgicos
        repeat(2) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                        RoundedCornerShape(12.dp)
                    )
            ) {
                Column {
                    // Header simulado do dia
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = alpha))
                    )
                    // Linhas simuladas dos postos
                    repeat(3) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(80.dp)
                                    .height(14.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha * 0.3f))
                            )
                            Box(
                                modifier = Modifier
                                    .width(120.dp)
                                    .height(14.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = alpha * 0.4f))
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PrimeiroAcessoScreen(
    onPrimeiroAdminCriado: (nome: String, chaveGerada: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    var adminNome by rememberSaveable { mutableStateOf("") }
    var chaveGerada by rememberSaveable { mutableStateOf(SecurityUtils.generateSecureAccessCode(8)) }
    var showChaveConfirmDialog by rememberSaveable { mutableStateOf(false) }
    var chaveCopiada by remember { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.AdminPanelSettings,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(36.dp)
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            text = "Primeiro Acesso",
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.Bold,
            fontSize = 24.sp,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "Nenhum coordenador cadastrado. Crie o primeiro administrador do sistema para gerenciar as escalas e acessos.",
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            lineHeight = 20.sp,
            modifier = Modifier.padding(horizontal = 8.dp)
        )

        Spacer(modifier = Modifier.height(24.dp))

        OutlinedTextField(
            value = adminNome,
            onValueChange = { adminNome = it },
            label = { Text("Nome do administrador") },
            placeholder = { Text("Ex: Pe. Carlos ou Maria Silva") },
            singleLine = true,
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("primeiro_acesso_nome_input")
        )

        Spacer(modifier = Modifier.height(20.dp))

        // Card com a chave de 8+ caracteres gerada sem 0/O/1/I
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
            ),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Chave de Acesso do Administrador (Gerada)",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(8.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                        .padding(vertical = 12.dp, horizontal = 16.dp)
                        .testTag("primeiro_acesso_chave_display"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = chaveGerada,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 22.sp,
                        letterSpacing = 4.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = {
                            chaveGerada = SecurityUtils.generateSecureAccessCode(8)
                            chaveCopiada = false
                        },
                        modifier = Modifier.testTag("primeiro_acesso_gerar_chave_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Gerar outra", fontSize = 13.sp)
                    }

                    OutlinedButton(
                        onClick = {
                            clipboardManager.setText(AnnotatedString(chaveGerada))
                            chaveCopiada = true
                            android.widget.Toast.makeText(context, "Chave copiada para a área de transferência!", android.widget.Toast.LENGTH_SHORT).show()
                        },
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.testTag("primeiro_acesso_copiar_chave_button")
                    ) {
                        Icon(
                            imageVector = if (chaveCopiada) Icons.Default.Check else Icons.Default.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (chaveCopiada) "Copiada!" else "Copiar", fontSize = 13.sp)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Alerta informativo: exibição única
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f))
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Atenção: Por motivos de segurança, esta chave é exibida uma única vez e não poderá ser recuperada se for perdida.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    lineHeight = 16.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        Button(
            onClick = { showChaveConfirmDialog = true },
            enabled = adminNome.isNotBlank() && !isSubmitting,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("primeiro_acesso_confirmar_button")
        ) {
            if (isSubmitting) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = MaterialTheme.colorScheme.onPrimary,
                    strokeWidth = 2.dp
                )
            } else {
                Text(
                    text = "Cadastrar Administrador",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }

    // Diálogo de confirmação com exibição única da chave
    if (showChaveConfirmDialog) {
        var anotouChave by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showChaveConfirmDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Default.Key,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = {
                Text(
                    text = "Guarde sua Chave de Acesso",
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Sua chave de acesso de administrador é:",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f))
                            .border(1.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(8.dp))
                            .padding(12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = chaveGerada,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp,
                            letterSpacing = 4.sp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Text(
                        text = "Ela NUNCA mais será exibida. Anote-a em local seguro antes de confirmar.",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.error
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { anotouChave = !anotouChave }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = anotouChave,
                            onCheckedChange = { anotouChave = it }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Já copiei ou anotei a chave com segurança",
                            fontSize = 13.sp
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showChaveConfirmDialog = false
                        isSubmitting = true
                        onPrimeiroAdminCriado(adminNome.trim(), chaveGerada)
                    },
                    enabled = anotouChave && !isSubmitting,
                    modifier = Modifier.testTag("primeiro_acesso_concluir_button")
                ) {
                    Text("Concluir e Acessar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showChaveConfirmDialog = false }) {
                    Text("Voltar")
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CoordenadorImportFormatButton(
    label: String,
    icon: ImageVector,
    description: String,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .fillMaxWidth()
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = description,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.size(14.dp)
        )
    }
}

