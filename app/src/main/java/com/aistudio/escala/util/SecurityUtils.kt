package com.aistudio.escala.util

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Utilitários de segurança para hash de credenciais e armazenamento protegido via EncryptedSharedPreferences.
 * Utiliza PBKDF2WithHmacSHA256 com 210.000 iterações e salt de 16 bytes.
 * Mantém compatibilidade retroativa total com hashes SHA-256 legados ("sha256:salt:digest") e senhas em texto puro.
 */
object SecurityUtils {
    private const val TAG = "SecurityUtils"
    const val PREFIX_PBKDF2 = "pbkdf2:"
    const val PREFIX_SHA256 = "sha256:"
    private const val SECURE_PREFS_NAME = "escala_secure_prefs"

    const val PBKDF2_ALGORITHM = "PBKDF2WithHmacSHA256"
    const val PBKDF2_ITERATIONS = 210000
    const val SALT_LENGTH_BYTES = 16
    const val KEY_LENGTH_BITS = 256

    private val ALLOWED_CODE_CHARS = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ".toCharArray()

    private fun encodeBase64(bytes: ByteArray): String {
        return Base64.getEncoder().encodeToString(bytes)
    }

    private fun decodeBase64(str: String): ByteArray {
        return Base64.getDecoder().decode(str)
    }

    /**
     * Gera uma chave de acesso segura de pelo menos 8 caracteres sem caracteres ambíguos (sem 0, O, 1, I).
     */
    fun generateSecureAccessCode(length: Int = 8): String {
        val len = if (length < 8) 8 else length
        val random = SecureRandom()
        val sb = StringBuilder(len)
        for (i in 0 until len) {
            val idx = random.nextInt(ALLOWED_CODE_CHARS.size)
            sb.append(ALLOWED_CODE_CHARS[idx])
        }
        return sb.toString()
    }

    /**
     * Gera o hash PBKDF2WithHmacSHA256 (210.000 iterações, salt de 16 bytes) para códigos de coordenador.
     * Retorna o formato: "pbkdf2:210000:<saltBase64>:<digestBase64>"
     */
    fun hashAccessCode(
        plainCode: String,
        customSalt: ByteArray? = null,
        iterations: Int = PBKDF2_ITERATIONS
    ): String {
        val trimmed = plainCode.trim().uppercase()
        val salt = customSalt ?: ByteArray(SALT_LENGTH_BYTES).apply { SecureRandom().nextBytes(this) }
        val saltBase64 = encodeBase64(salt)

        val spec = PBEKeySpec(trimmed.toCharArray(), salt, iterations, KEY_LENGTH_BITS)
        val skf = SecretKeyFactory.getInstance(PBKDF2_ALGORITHM)
        val digest = skf.generateSecret(spec).encoded
        val digestBase64 = encodeBase64(digest)

        return "$PREFIX_PBKDF2$iterations:$saltBase64:$digestBase64"
    }

    /**
     * Gera hash no formato legado SHA-256 de 1 iteração: "sha256:<saltBase64>:<digestBase64>".
     * Mantido para suporte e testes de compatibilidade retroativa.
     */
    fun hashLegacySha256(plainCode: String, customSalt: ByteArray? = null): String {
        val trimmed = plainCode.trim().uppercase()
        val salt = customSalt ?: ByteArray(SALT_LENGTH_BYTES).apply { SecureRandom().nextBytes(this) }
        val saltBase64 = encodeBase64(salt)

        val md = MessageDigest.getInstance("SHA-256")
        md.update(salt)
        val digest = md.digest(trimmed.toByteArray(Charsets.UTF_8))
        val digestBase64 = encodeBase64(digest)

        return "$PREFIX_SHA256$saltBase64:$digestBase64"
    }

    /**
     * Valida um código digitado contra o valor armazenado:
     * - Formato novo: "pbkdf2:<iterações>:<salt>:<digest>" ou "pbkdf2:<salt>:<digest>"
     * - Formato legado: "sha256:<salt>:<digest>"
     * - Texto puro legado
     *
     * Se [onRehash] for fornecido e o hash armazenado estiver no formato antigo (sha256 ou texto puro),
     * [onRehash] é disparado com o novo hash PBKDF2 gerado após a validação bem-sucedida.
     */
    fun verifyAccessCode(
        inputCode: String,
        storedHashOrPlain: String,
        onRehash: ((newHash: String) -> Unit)? = null
    ): Boolean {
        val trimmedInput = inputCode.trim().uppercase()
        val trimmedStored = storedHashOrPlain.trim()
        if (trimmedInput.isEmpty() || trimmedStored.isEmpty()) return false

        val isValid = when {
            trimmedStored.startsWith(PREFIX_PBKDF2) -> {
                verifyPbkdf2(trimmedInput, trimmedStored)
            }
            trimmedStored.startsWith(PREFIX_SHA256) -> {
                verifySha256(trimmedInput, trimmedStored)
            }
            else -> {
                // Compatibilidade com chaves legadas não migradas em texto puro
                trimmedInput.equals(trimmedStored, ignoreCase = true)
            }
        }

        if (isValid && onRehash != null && needsRehash(trimmedStored)) {
            val newHash = hashAccessCode(trimmedInput)
            onRehash(newHash)
        }

        return isValid
    }

    private fun verifyPbkdf2(inputCode: String, storedHash: String): Boolean {
        val withoutPrefix = storedHash.removePrefix(PREFIX_PBKDF2)
        val parts = withoutPrefix.split(":")
        val (iterations, saltStr, digestStr) = when (parts.size) {
            3 -> Triple(parts[0].toIntOrNull() ?: PBKDF2_ITERATIONS, parts[1], parts[2])
            2 -> Triple(PBKDF2_ITERATIONS, parts[0], parts[1])
            else -> return false
        }

        val salt = try {
            decodeBase64(saltStr)
        } catch (_: Exception) {
            return false
        }
        val expectedDigest = try {
            decodeBase64(digestStr)
        } catch (_: Exception) {
            return false
        }

        return try {
            val spec = PBEKeySpec(inputCode.toCharArray(), salt, iterations, expectedDigest.size * 8)
            val skf = SecretKeyFactory.getInstance(PBKDF2_ALGORITHM)
            val actualDigest = skf.generateSecret(spec).encoded
            MessageDigest.isEqual(expectedDigest, actualDigest)
        } catch (e: Exception) {
            Log.e(TAG, "Erro ao calcular PBKDF2 para verificação", e)
            false
        }
    }

    private fun verifySha256(inputCode: String, storedHash: String): Boolean {
        val parts = storedHash.removePrefix(PREFIX_SHA256).split(":")
        if (parts.size != 2) return false
        val salt = try {
            decodeBase64(parts[0])
        } catch (_: Exception) {
            return false
        }
        val expectedDigest = try {
            decodeBase64(parts[1])
        } catch (_: Exception) {
            return false
        }

        return try {
            val md = MessageDigest.getInstance("SHA-256")
            md.update(salt)
            val actualDigest = md.digest(inputCode.toByteArray(Charsets.UTF_8))
            MessageDigest.isEqual(expectedDigest, actualDigest)
        } catch (e: Exception) {
            Log.e(TAG, "Erro ao calcular SHA-256 para verificação", e)
            false
        }
    }

    /**
     * Verifica se uma string já está em formato hash seguro (PBKDF2 ou SHA-256 legado).
     */
    fun isHash(value: String): Boolean {
        val trimmed = value.trim()
        return trimmed.startsWith(PREFIX_PBKDF2) || trimmed.startsWith(PREFIX_SHA256)
    }

    /**
     * Verifica se uma string está no formato mais recente e seguro (PBKDF2).
     */
    fun isLatestHash(value: String): Boolean {
        return value.trim().startsWith(PREFIX_PBKDF2)
    }

    /**
     * Indica se uma credencial armazenada precisa ser re-hasheada para PBKDF2.
     */
    fun needsRehash(storedHashOrPlain: String): Boolean {
        return !isLatestHash(storedHashOrPlain)
    }

    /**
     * Obtém instância de SharedPreferences criptografada (EncryptedSharedPreferences - Jetpack Security).
     * Utiliza chave AES256-GCM via AndroidKeyStore com chave de valor AES256-GCM.
     */
    fun getEncryptedPreferences(context: Context): SharedPreferences {
        return try {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                context,
                SECURE_PREFS_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (e: Exception) {
            Log.e(TAG, "Falha ao inicializar EncryptedSharedPreferences. Usando armazenamento privado com proteção local.", e)
            context.getSharedPreferences(SECURE_PREFS_NAME, Context.MODE_PRIVATE)
        }
    }

    const val KEY_DB_PASSPHRASE = "escala_db_encryption_passphrase"

    /**
     * Obtém ou gera uma chave de criptografia de 256 bits (32 bytes em hexadecimal) para o banco de dados SQLCipher.
     * A chave é armazenada de forma segura em EncryptedSharedPreferences (protegida pelo Android KeyStore).
     */
    @Synchronized
    fun getDatabasePassphrase(context: Context): String {
        val securePrefs = getEncryptedPreferences(context)
        var passphrase = securePrefs.getString(KEY_DB_PASSPHRASE, null)
        if (passphrase.isNullOrBlank()) {
            val keyBytes = ByteArray(32)
            SecureRandom().nextBytes(keyBytes)
            passphrase = keyBytes.joinToString("") { "%02x".format(it) }
            securePrefs.edit().putString(KEY_DB_PASSPHRASE, passphrase).apply()
        }
        return passphrase
    }
}
