package com.supperpos.core.sync

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton

interface BackupCipher {
    fun encrypt(plainBytes: ByteArray): ByteArray
    fun decrypt(cipherBytes: ByteArray): ByteArray
}

@Singleton
class AndroidKeystoreBackupCipher @Inject constructor() : BackupCipher {

    override fun encrypt(plainBytes: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plainBytes)
        return byteArrayOf(iv.size.toByte()) + iv + encrypted
    }

    override fun decrypt(cipherBytes: ByteArray): ByteArray {
        require(cipherBytes.size > 2) { "Invalid encrypted backup payload" }
        val ivLen = cipherBytes[0].toInt() and 0xFF
        require(cipherBytes.size > ivLen + 1) { "Corrupt backup header" }
        val iv = cipherBytes.copyOfRange(1, 1 + ivLen)
        val encrypted = cipherBytes.copyOfRange(1 + ivLen, cipherBytes.size)
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
        return cipher.doFinal(encrypted)
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        return existing ?: run {
            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            val spec = KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
            generator.init(spec)
            generator.generateKey()
        }
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "supperpos_backup_aes_key"
        private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
    }
}

class InMemoryTestBackupCipher(keyBytes: ByteArray = ByteArray(32) { idx -> (idx + 11).toByte() }) : BackupCipher {

    private val key = SecretKeySpec(keyBytes, "AES")
    private val random = SecureRandom()

    override fun encrypt(plainBytes: ByteArray): ByteArray {
        val iv = ByteArray(12).also(random::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        val encrypted = cipher.doFinal(plainBytes)
        return byteArrayOf(iv.size.toByte()) + iv + encrypted
    }

    override fun decrypt(cipherBytes: ByteArray): ByteArray {
        val ivLen = cipherBytes[0].toInt() and 0xFF
        val iv = cipherBytes.copyOfRange(1, 1 + ivLen)
        val encrypted = cipherBytes.copyOfRange(1 + ivLen, cipherBytes.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        return cipher.doFinal(encrypted)
    }
}
