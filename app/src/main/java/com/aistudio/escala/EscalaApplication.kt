package com.aistudio.escala

import android.app.Application
import android.util.Log
import com.aistudio.escala.analytics.AnalyticsEvents
import com.google.firebase.FirebaseApp
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.crashlytics.FirebaseCrashlytics
import net.zetetic.database.sqlcipher.SQLiteDatabase

class EscalaApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        try {
            System.loadLibrary("sqlcipher")
            Log.d("EscalaApplication", "SQLCipher inicializado com sucesso.")
        } catch (e: Throwable) {
            Log.e("EscalaApplication", "Falha ao inicializar biblioteca SQLCipher", e)
        }

        inicializarFirebase()
    }

    private fun inicializarFirebase() {
        try {
            FirebaseApp.initializeApp(this)

            // Inicializa Crashlytics
            FirebaseCrashlytics.getInstance().setCrashlyticsCollectionEnabled(true)
            Log.d("EscalaApplication", "Firebase Crashlytics inicializado com sucesso")

            // Inicializa Analytics
            val analytics = FirebaseAnalytics.getInstance(this)
            analytics.setAnalyticsCollectionEnabled(true)
            Log.d("EscalaApplication", "Firebase Analytics inicializado com sucesso")

            // Inicializa helper de Analytics
            AnalyticsEvents.initialize(this)

            // Inicializa App Check
            val firebaseAppCheck = FirebaseAppCheck.getInstance()
            val providerFactory = getAppCheckProviderFactory()
            firebaseAppCheck.installAppCheckProviderFactory(providerFactory)
            Log.d("EscalaApplication", "Firebase App Check inicializado com sucesso via ${providerFactory.javaClass.simpleName}")
        } catch (e: Throwable) {
            Log.w("EscalaApplication", "Não foi possível inicializar o Firebase (Google Services pode estar ausente ou não configurado): ${e.message}")
        }
    }
}


