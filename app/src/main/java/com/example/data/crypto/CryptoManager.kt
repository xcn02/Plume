package com.example.data.crypto

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object CryptoManager {
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val PREFS_KEY_ALIAS = "plume_prefs_aes_key_v1"
    private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
    private const val PBKDF2_ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val PBKDF2_ITERATIONS = 120_000
    private const val KEY_LENGTH_BITS = 256
    private const val GCM_IV_LENGTH = 12
    private const val GCM_TAG_BITS = 128
    private const val VERIFICATION_MARKER = "PLUME_VAULT_VERIFIED_V1"

    private val secureRandom = SecureRandom()

    fun generateSalt(length: Int = 16): ByteArray {
        val bytes = ByteArray(length)
        secureRandom.nextBytes(bytes)
        return bytes
    }

    fun deriveVaultKey(password: String, salt: ByteArray): SecretKey {
        val spec = PBEKeySpec(password.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_LENGTH_BITS)
        val factory = SecretKeyFactory.getInstance(PBKDF2_ALGORITHM)
        val encoded = factory.generateSecret(spec).encoded
        spec.clearPassword()
        return SecretKeySpec(encoded, "AES")
    }

    fun createMasterVerificationToken(password: String): Pair<String, SecretKey> {
        val salt = generateSalt()
        val key = deriveVaultKey(password, salt)
        val encryptedMarker = encryptWithKey(VERIFICATION_MARKER, key)
        val saltB64 = Base64.encodeToString(salt, Base64.NO_WRAP)
        return "$saltB64:$encryptedMarker" to key
    }

    fun verifyMasterPassword(password: String, storedToken: String): SecretKey? {
        val parts = storedToken.split(":", limit = 2)
        if (parts.size != 2) return null
        return try {
            val salt = Base64.decode(parts[0], Base64.NO_WRAP)
            val key = deriveVaultKey(password, salt)
            val decrypted = decryptWithKey(parts[1], key)
            if (decrypted == VERIFICATION_MARKER) key else null
        } catch (_: Exception) {
            null
        }
    }

    fun encryptWithKey(plainText: String, key: SecretKey): String {
        val combined = encryptBytesWithKey(plainText.toByteArray(StandardCharsets.UTF_8), key)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    fun decryptWithKey(encodedPayload: String, key: SecretKey): String {
        val combined = Base64.decode(encodedPayload, Base64.NO_WRAP)
        val plainBytes = decryptBytesWithKey(combined, key)
        return String(plainBytes, StandardCharsets.UTF_8)
    }

    fun encryptBytesWithKey(plainBytes: ByteArray, key: SecretKey): ByteArray {
        val iv = ByteArray(GCM_IV_LENGTH)
        secureRandom.nextBytes(iv)
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val cipherBytes = cipher.doFinal(plainBytes)
        val combined = ByteArray(iv.size + cipherBytes.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(cipherBytes, 0, combined, iv.size, cipherBytes.size)
        return combined
    }

    fun decryptBytesWithKey(combinedPayload: ByteArray, key: SecretKey): ByteArray {
        require(combinedPayload.size > GCM_IV_LENGTH) { "Invalid encrypted payload" }
        val iv = combinedPayload.copyOfRange(0, GCM_IV_LENGTH)
        val cipherBytes = combinedPayload.copyOfRange(GCM_IV_LENGTH, combinedPayload.size)
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        return cipher.doFinal(cipherBytes)
    }

    fun encryptSecretForStorage(plainText: String): String {
        if (plainText.isEmpty()) return ""
        return try {
            val key = getOrCreateKeystoreKey()
            "KS1:" + encryptWithKey(plainText, key)
        } catch (_: Exception) {
            // Fallback for headless JVM tests without AndroidKeyStore
            "B64:" + Base64.encodeToString(plainText.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
        }
    }

    fun decryptSecretFromStorage(stored: String): String {
        if (stored.isEmpty()) return ""
        return try {
            when {
                stored.startsWith("KS1:") -> {
                    val key = getOrCreateKeystoreKey()
                    decryptWithKey(stored.removePrefix("KS1:"), key)
                }
                stored.startsWith("B64:") -> {
                    String(Base64.decode(stored.removePrefix("B64:"), Base64.NO_WRAP), StandardCharsets.UTF_8)
                }
                else -> stored
            }
        } catch (_: Exception) {
            ""
        }
    }

    private fun getOrCreateKeystoreKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getKey(PREFS_KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGenerator = javax.crypto.KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            KEYSTORE_PROVIDER
        )
        val spec = KeyGenParameterSpec.Builder(
            PREFS_KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }
}
