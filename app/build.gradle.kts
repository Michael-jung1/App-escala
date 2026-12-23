plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.google.services)
    id("com.google.firebase.crashlytics")
}

// Carrega .env da raiz do projeto para System.getProperty() funcionar
import java.io.File
import java.time.LocalDate

val envFile = File(rootDir, ".env")
if (envFile.exists()) {
    envFile.readText().lines().forEach { line ->
        val trimmed = line.trim()
        if (trimmed.isNotEmpty() && !trimmed.startsWith("#") && trimmed.contains("=")) {
            val parts = trimmed.split("=", limit = 2)
            val key = parts[0].trim()
            val value = parts[1].trim()
            System.setProperty(key, value)
        }
    }
}

private fun requireEnv(name: String): String {
    val value = System.getProperty(name) ?: System.getenv(name)
        ?: error("Variável de ambiente obrigatória '$name' não definida. Configure no .env ou CI/CD.")
    return value
}

private fun runGitCommand(args: String): String? {
    try {
        val process = ProcessBuilder("git", *args.split(" ").toTypedArray()).directory(rootDir).redirectErrorStream(true).start()
        return process.inputStream.bufferedReader().readText().trim()
    } catch (e: Exception) {
        return null
    }
}

android {
    namespace = "com.aistudio.escala"
    compileSdk = 36

    signingConfigs {
        getByName("debug") {
            storeFile = file("${rootDir}/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        create("release") {
            val storePath = requireEnv("RELEASE_KEYSTORE_PATH")
            val storePass = requireEnv("RELEASE_KEYSTORE_PASSWORD")
            val keyAliasProp = requireEnv("RELEASE_KEY_ALIAS")
            val keyPass = requireEnv("RELEASE_KEY_PASSWORD")
            storeFile = file(storePath)
            storePassword = storePass
            keyAlias = keyAliasProp
            keyPassword = keyPass
        }
    }

    // versionCode/versionName dinâmicos: YYMMDD + commit count
    val computedVersionCode = project.findProperty("versionCodeOverride")?.toString()?.toInt()
        ?: (try {
            val date = LocalDate.now()
            val base = (date.year % 100) * 10000 + date.monthValue * 100 + date.dayOfMonth
            val commits = runGitCommand("rev-list --count HEAD")?.toIntOrNull() ?: 0
            base * 1000 + commits
        } catch (e: Exception) {
            1
        })
    val computedVersionName = project.findProperty("versionNameOverride")?.toString()
        ?: (try {
            val tag = runGitCommand("describe --tags --always --dirty") ?: "1.0.0"
            if (tag.startsWith("v")) tag else "v$tag"
        } catch (e: Exception) {
            "1.0.0"
        })

    defaultConfig {
        applicationId = "com.aistudio.escala.acolit"
        minSdk = 26
        targetSdk = 36
        versionCode = computedVersionCode
        versionName = computedVersionName
        // GEMINI_API_KEY removed - Firebase AI Logic (Vertex AI) is used instead, no API key in BuildConfig
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            signingConfig = signingConfigs.getByName("debug")
            isMinifyEnabled = false
            isShrinkResources = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    ndkVersion = "28.0.12433566"
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.security.crypto)
    implementation(libs.sqlcipher)
    implementation(libs.androidx.sqlite)
    implementation(libs.androidx.sqlite.framework)
    implementation(libs.play.services.mlkit.document.scanner)
    implementation(libs.play.services.mlkit.text.recognition)
    implementation(libs.poi)
    implementation(libs.poi.ooxml)
    implementation(platform("com.google.firebase:firebase-bom:34.0.0"))
    implementation("com.google.firebase:firebase-ai")
    implementation("com.google.firebase:firebase-firestore")
    implementation("com.google.firebase:firebase-auth")
    releaseImplementation("com.google.firebase:firebase-appcheck-playintegrity")
    debugImplementation("com.google.firebase:firebase-appcheck-debug")
    implementation(libs.firebase.analytics)
    implementation(libs.firebase.crashlytics)
    testImplementation(libs.junit)
    testImplementation("org.json:json:20231013")
    debugImplementation(libs.androidx.ui.tooling)

    // Instrumentation tests (androidTest)
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.rules)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.espresso.core)
    androidTestImplementation(libs.androidx.test.espresso.intents)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.compose.ui.test.manifest)
    androidTestImplementation("org.mockito.kotlin:mockito-kotlin:5.1.0")
    androidTestImplementation("androidx.lifecycle:lifecycle-runtime-testing:2.8.7")
}
