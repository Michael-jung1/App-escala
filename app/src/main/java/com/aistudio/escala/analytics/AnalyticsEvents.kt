package com.aistudio.escala.analytics

import android.content.Context
import android.os.Bundle
import com.google.firebase.analytics.FirebaseAnalytics

/**
 * Helper para rastreamento de eventos no Firebase Analytics.
 * Centraliza nomes de eventos e parâmetros para consistência.
 */
object AnalyticsEvents {

    // Nomes de eventos padrão (recomendados pelo Firebase)
    private const val EVENT_SCREEN_VIEW = "screen_view"
    private const val EVENT_SELECT_CONTENT = "select_content"
    private const val EVENT_SHARE = "share"
    private const val EVENT_LOGIN = "login"
    private const val EVENT_SIGN_UP = "sign_up"

    // Eventos customizados do app
    const val EVENT_IMPORT_START = "import_start"
    const val EVENT_IMPORT_SUCCESS = "import_success"
    const val EVENT_IMPORT_ERROR = "import_error"
    const val EVENT_IMPORT_REVIEW = "import_review"
    const val EVENT_OCR_START = "ocr_start"
    const val EVENT_OCR_COMPLETE = "ocr_complete"
    const val EVENT_SYNC_PUBLISH = "sync_publish"
    const val EVENT_SYNC_DOWNLOAD = "sync_download"
    const val EVENT_COORDENADOR_LOGIN = "coordenador_login"
    const val EVENT_COORDENADOR_ACCESS_CREATE = "coordenador_access_create"
    const val EVENT_ESCALA_VIEW = "escala_view"
    const val EVENT_ESCALA_FILTER = "escala_filter"
    const val EVENT_SEARCH = "search"

    // Parâmetros
    private const val PARAM_SCREEN_NAME = "screen_name"
    private const val PARAM_SCREEN_CLASS = "screen_class"
    private const val PARAM_ITEM_ID = "item_id"
    private const val PARAM_CONTENT_TYPE = "content_type"
    private const val PARAM_METHOD = "method"
    private const val PARAM_SUCCESS = "success"
    private const val PARAM_ERROR_TYPE = "error_type"
    private const val PARAM_FILE_TYPE = "file_type"
    const val PARAM_IGREJA = "igreja"
    const val PARAM_PERIODO = "periodo"
    const val PARAM_TOTAL_PROCESSADOS = "total_processados"
    const val PARAM_INSERIDOS = "inseridos"
    const val PARAM_ATUALIZADOS = "atualizados"
    const val PARAM_SUBSTITUIDOS = "substituidos"
    const val PARAM_CONFIANCA = "confianca"
    const val PARAM_CELULAS_INCERTAS = "celulas_incertas"

    private lateinit var analytics: FirebaseAnalytics
    private var initialized = false

    fun initialize(context: Context) {
        if (!initialized) {
            analytics = FirebaseAnalytics.getInstance(context)
            initialized = true
        }
    }

    private fun getAnalytics(): FirebaseAnalytics {
        if (!initialized) {
            throw IllegalStateException("AnalyticsEvents.initialize(context) deve ser chamado antes de usar")
        }
        return analytics
    }

    private fun logEvent(eventName: String, bundle: Bundle) {
        getAnalytics().logEvent(eventName, bundle)
    }

    /**
     * Rastreia visualização de tela
     */
    fun logScreenView(screenName: String, screenClass: String? = null) {
        val bundle = Bundle().apply {
            putString(PARAM_SCREEN_NAME, screenName)
            screenClass?.let { putString(PARAM_SCREEN_CLASS, it) }
        }
        logEvent(EVENT_SCREEN_VIEW, bundle)
    }

    /**
     * Rastreia início de importação
     */
    fun logImportStart(fileType: String) {
        val bundle = Bundle().apply {
            putString(PARAM_FILE_TYPE, fileType)
        }
        logEvent(EVENT_IMPORT_START, bundle)
    }

    /**
     * Rastreia sucesso de importação
     */
    fun logImportSuccess(
        totalProcessados: Int,
        inseridos: Int,
        atualizados: Int,
        substituidos: Int
    ) {
        val bundle = Bundle().apply {
            putBoolean(PARAM_SUCCESS, true)
            putLong(PARAM_TOTAL_PROCESSADOS, totalProcessados.toLong())
            putLong(PARAM_INSERIDOS, inseridos.toLong())
            putLong(PARAM_ATUALIZADOS, atualizados.toLong())
            putLong(PARAM_SUBSTITUIDOS, substituidos.toLong())
        }
        logEvent(EVENT_IMPORT_SUCCESS, bundle)
    }

    /**
     * Rastreia erro na importação
     */
    fun logImportError(errorType: String, fileType: String) {
        val bundle = Bundle().apply {
            putBoolean(PARAM_SUCCESS, false)
            putString(PARAM_ERROR_TYPE, errorType)
            putString(PARAM_FILE_TYPE, fileType)
        }
        logEvent(EVENT_IMPORT_ERROR, bundle)
    }

    /**
     * Rastreia revisão de importação
     */
    fun logImportReview(celulasIncertas: Int) {
        val bundle = Bundle().apply {
            putLong(PARAM_CELULAS_INCERTAS, celulasIncertas.toLong())
        }
        logEvent(EVENT_IMPORT_REVIEW, bundle)
    }

    /**
     * Rastreia início de OCR
     */
    fun logOcrStart() {
        logEvent(EVENT_OCR_START, Bundle())
    }

    /**
     * Rastreia conclusão de OCR
     */
    fun logOcrComplete(celulasIncertas: Int, confiancaMedia: String) {
        val bundle = Bundle().apply {
            putLong(PARAM_CELULAS_INCERTAS, celulasIncertas.toLong())
            putString(PARAM_CONFIANCA, confiancaMedia)
        }
        logEvent(EVENT_OCR_COMPLETE, bundle)
    }

    /**
     * Rastreia publicação de escala (sync)
     */
    fun logSyncPublish(igreja: String, periodo: String) {
        val bundle = Bundle().apply {
            putString(PARAM_IGREJA, igreja)
            putString(PARAM_PERIODO, periodo)
        }
        logEvent(EVENT_SYNC_PUBLISH, bundle)
    }

    /**
     * Rastreia download de escala (sync)
     */
    fun logSyncDownload(igreja: String, periodo: String) {
        val bundle = Bundle().apply {
            putString(PARAM_IGREJA, igreja)
            putString(PARAM_PERIODO, periodo)
        }
        logEvent(EVENT_SYNC_DOWNLOAD, bundle)
    }

    /**
     * Rastreia login de coordenador
     */
    fun logCoordenadorLogin(success: Boolean, errorType: String? = null) {
        val bundle = Bundle().apply {
            putBoolean(PARAM_SUCCESS, success)
            errorType?.let { putString(PARAM_ERROR_TYPE, it) }
        }
        logEvent(EVENT_COORDENADOR_LOGIN, bundle)
    }

    /**
     * Rastreia criação de código de acesso
     */
    fun logCoordenadorAccessCreate(isAdmin: Boolean) {
        val bundle = Bundle().apply {
            putBoolean("is_admin", isAdmin)
        }
        logEvent(EVENT_COORDENADOR_ACCESS_CREATE, bundle)
    }

    /**
     * Rastreia visualização de escala
     */
    fun logEscalaView(igreja: String? = null, periodo: String? = null) {
        val bundle = Bundle()
        igreja?.let { bundle.putString(PARAM_IGREJA, it) }
        periodo?.let { bundle.putString(PARAM_PERIODO, it) }
        logEvent(EVENT_ESCALA_VIEW, bundle)
    }

    /**
     * Rastreia filtro de escala
     */
    fun logEscalaFilter(filterType: String) {
        val bundle = Bundle().apply {
            putString(PARAM_CONTENT_TYPE, filterType)
        }
        logEvent(EVENT_ESCALA_FILTER, bundle)
    }

    /**
     * Rastreia busca
     */
    fun logSearch(query: String) {
        val bundle = Bundle().apply {
            putString("query", query)
        }
        logEvent(EVENT_SEARCH, bundle)
    }

    /**
     * Define ID de usuário (para quando coordenador faz login)
     */
    fun setUserId(userId: String?) {
        getAnalytics().setUserId(userId)
    }

    /**
     * Define propriedade de usuário
     */
    fun setUserProperty(name: String, value: String?) {
        getAnalytics().setUserProperty(name, value)
    }
}