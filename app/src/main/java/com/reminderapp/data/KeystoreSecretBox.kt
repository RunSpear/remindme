package com.reminderapp.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

object KeystoreSecretBox {

    data class DecryptResult(
        val value: String,
        val needsMigration: Boolean
    )

    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "beacon_api_key_aes_gcm_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val PREFIX_V1 = "enc:v1:"
    private const val GCM_IV_LENGTH = 12
    private const val GCM_TAG_BITS = 128
    private const val KEY_SIZE_BITS = 256

    private val lock = Any()

    fun isEncryptedPayload(stored: String): Boolean = stored.startsWith(PREFIX_V1)

    fun encrypt(plaintext: String): String {
        if (plaintext.isBlank()) return ""
        return synchronized(lock) {
            try {
                val secretKey = getOrCreateSecretKey()
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.ENCRYPT_MODE, secretKey)
                val iv = cipher.iv
                if (iv == null || iv.size != GCM_IV_LENGTH) {
                    return@synchronized plaintext
                }
                val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
                val combined = ByteArray(iv.size + ciphertext.size)
                System.arraycopy(iv, 0, combined, 0, iv.size)
                System.arraycopy(ciphertext, 0, combined, iv.size, ciphertext.size)
                PREFIX_V1 + Base64.encodeToString(combined, Base64.NO_WRAP)
            } catch (_: Throwable) {
                plaintext
            }
        }
    }

    fun decrypt(stored: String): DecryptResult {
        if (stored.isBlank()) return DecryptResult("", needsMigration = false)
        if (!isEncryptedPayload(stored)) {
            return DecryptResult(stored, needsMigration = true)
        }
        return synchronized(lock) {
            try {
                val payload = stored.removePrefix(PREFIX_V1)
                if (payload.isBlank()) {
                    return@synchronized DecryptResult("", needsMigration = false)
                }
                val combined = Base64.decode(payload, Base64.NO_WRAP)
                if (combined.size <= GCM_IV_LENGTH) {
                    return@synchronized DecryptResult("", needsMigration = false)
                }
                val iv = combined.copyOfRange(0, GCM_IV_LENGTH)
                val ciphertext = combined.copyOfRange(GCM_IV_LENGTH, combined.size)

                val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
                val secretKey = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
                    ?: return@synchronized DecryptResult("", needsMigration = false)

                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
                val plaintextBytes = cipher.doFinal(ciphertext)
                DecryptResult(String(plaintextBytes, Charsets.UTF_8), needsMigration = false)
            } catch (_: Throwable) {
                DecryptResult("", needsMigration = false)
            }
        }
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE
        )
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(KEY_SIZE_BITS)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }
}
