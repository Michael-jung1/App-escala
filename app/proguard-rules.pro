# ProGuard/R8 rules for app-escala
# AGP 9.1.1, Kotlin 2.2.10, Java 21

# ------------------------------------------------------------
# SQLCipher (net.zetetic:sqlcipher-android:4.6.1)
# ------------------------------------------------------------
-keep class net.zetetic.database.sqlcipher.** { *; }
-keep interface net.zetetic.database.sqlcipher.** { *; }
-dontwarn net.zetetic.database.sqlcipher.**
-keep class com.zetetic.** { *; }
-dontwarn com.zetetic.**

# ------------------------------------------------------------
# Apache POI (org.apache.poi:poi-ooxml:5.3.0) — geração XLSX
# ------------------------------------------------------------
-keep class org.apache.poi.** { *; }
-keep interface org.apache.poi.** { *; }
-dontwarn org.apache.poi.**
-keep class org.openxmlformats.schemas.** { *; }
-keep class schemasMicrosoftComOfficeExcel.** { *; }
-keep class schemasMicrosoftComOfficeWord.** { *; }
-keep class schemasMicrosoftComOfficePowerpoint.** { *; }

# ------------------------------------------------------------
# Kotlinx Serialization (modelos @Serializable)
# ------------------------------------------------------------
-keep class kotlinx.serialization.** { *; }
-keep interface kotlinx.serialization.** { *; }
-keep @kotlinx.serialization.Serializable class * { *; }

# ------------------------------------------------------------
# OkHttp / Okio
# ------------------------------------------------------------
-keep class okhttp3.** { *; }
-keep interface okhttp3.** { *; }
-keep class okio.** { *; }
-keep interface okio.** { *; }
-dontwarn okhttp3.**
-dontwarn okio.**

# ------------------------------------------------------------
# Kotlin Coroutines
# ------------------------------------------------------------
-keep class kotlinx.coroutines.** { *; }
-keep interface kotlinx.coroutines.** { *; }
-keepclassmembers class * { @kotlinx.coroutines.* *; }

# ------------------------------------------------------------
# AndroidX Security Crypto (EncryptedSharedPreferences)
# ------------------------------------------------------------
-keep class androidx.security.crypto.** { *; }
-keep interface androidx.security.crypto.** { *; }
-dontwarn androidx.security.crypto.**

# ------------------------------------------------------------
# Modelos da aplicação (data classes serializáveis)
# ------------------------------------------------------------
-keep class com.aistudio.escala.data.** { *; }
-keep class com.aistudio.escala.importacao.dados.** { *; }
-keep class com.aistudio.escala.sync.** { *; }
-keep class com.aistudio.escala.parser.** { *; }

# ------------------------------------------------------------
# R8: otimizar mas manter atributos essenciais
# ------------------------------------------------------------
-keepattributes *Annotation*,EnclosingMethod,Signature,InnerClasses,SourceFile,LineNumberTable
-repackageclasses ''

# ------------------------------------------------------------
# Remover logs em release (d, v, i, w)
# ------------------------------------------------------------
-assumenosideeffects class android.util.Log {
    public static *** d(...);
    public static *** v(...);
    public static *** i(...);
    public static *** w(...);
}

# ------------------------------------------------------------
# Classes utilitárias acessadas via reflexão
# ------------------------------------------------------------
-keep class com.aistudio.escala.data.DatabaseHelper { *; }
-keep class com.aistudio.escala.util.SecurityUtils { *; }
-keep class com.aistudio.escala.util.CoordenadorLockoutManager { *; }
-keep class com.aistudio.escala.util.PreferencesManager { *; }
-keep class com.aistudio.escala.util.DateUtils { *; }
-keep class com.aistudio.escala.util.SearchUtils { *; }