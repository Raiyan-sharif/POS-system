package com.supperpos.core.database

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Generates and retrieves a 256-bit SQLCipher database passphrase wrapped by an
 * Android Keystore AES-GCM key so the encryption key never sits in plain text.
 */
class DatabasePassphraseProvider(private val context: Context) {

    fun getOrCreatePassphrase(): ByteArray {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val encodedCipher = prefs.getString(KEY_WRAPPED_PASSPHRASE, null)
        val encodedIv = prefs.getString(KEY_WRAPPED_IV, null)

        if (encodedCipher != null && encodedIv != null) {
            val decrypted = runCatching {
                val cipherBytes = Base64.decode(encodedCipher, Base64.NO_WRAP)
                val ivBytes = Base64.decode(encodedIv, Base64.NO_WRAP)
                decryptWithKeystore(cipherBytes, ivBytes)
            }.getOrNull()

            if (decrypted != null) return decrypted
        }

        return createAndSavePassphrase(prefs)
    }

    private fun createAndSavePassphrase(prefs: android.content.SharedPreferences): ByteArray {
        val rawPassphrase = ByteArray(PASSPHRASE_BYTE_LENGTH).also { SecureRandom().nextBytes(it) }
        val (cipherBytes, ivBytes) = encryptWithKeystore(rawPassphrase)
        prefs.edit()
            .putString(KEY_WRAPPED_PASSPHRASE, Base64.encodeToString(cipherBytes, Base64.NO_WRAP))
            .putString(KEY_WRAPPED_IV, Base64.encodeToString(ivBytes, Base64.NO_WRAP))
            .commit()
        return rawPassphrase
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private fun encryptWithKeystore(plainBytes: ByteArray): Pair<ByteArray, ByteArray> {
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        return cipher.doFinal(plainBytes) to cipher.iv
    }

    private fun decryptWithKeystore(cipherBytes: ByteArray, ivBytes: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        val spec = GCMParameterSpec(GCM_TAG_BITS, ivBytes)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), spec)
        return cipher.doFinal(cipherBytes)
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "supperpos_db_key_v1"
        private const val PREFS_NAME = "supperpos_keystore_prefs"
        private const val KEY_WRAPPED_PASSPHRASE = "wrapped_db_passphrase"
        private const val KEY_WRAPPED_IV = "wrapped_db_iv"
        private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
        private const val PASSPHRASE_BYTE_LENGTH = 32
    }
}
