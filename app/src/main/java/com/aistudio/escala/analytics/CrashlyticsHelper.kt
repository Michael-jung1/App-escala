package com.aistudio.escala.analytics

import com.google.firebase.crashlytics.FirebaseCrashlytics
import kotlinx.coroutines.CoroutineExceptionHandler

/**
 * Helper para rastreamento de erros no Firebase Crashlytics.
 * Permite logar exceções não-fatais.
 */
object CrashlyticsHelper {

    /**
     * Registra uma exceção não-fatal (não crasha o app)
     */
    fun logException(throwable: Throwable) {
        FirebaseCrashlytics.getInstance().recordException(throwable)
    }

    /**
     * Adiciona log personalizado que aparecerá no relatório de crash
     */
    fun log(message: String) {
        FirebaseCrashlytics.getInstance().log(message)
    }

    /**
     * Handler de exceções de corrotinas para logar automaticamente no Crashlytics
     */
    val coroutineExceptionHandler: CoroutineExceptionHandler = CoroutineExceptionHandler { _, throwable ->
        logException(throwable)
    }

    /**
     * Verifica se houve crash na execução anterior
     */
    fun didCrashOnPreviousExecution(): Boolean {
        return FirebaseCrashlytics.getInstance().didCrashOnPreviousExecution()
    }

    /**
     * Envia relatório de crash não-fatal pendente (útil para debug)
     */
    fun sendUnsentReports() {
        FirebaseCrashlytics.getInstance().sendUnsentReports()
    }
}