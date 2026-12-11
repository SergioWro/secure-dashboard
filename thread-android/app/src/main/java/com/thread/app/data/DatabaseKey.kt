package com.thread.app.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Database encryption key handling (SRD 8.2, 10.1).
 *
 * A random 256-bit passphrase encrypts the SQLCipher database. The passphrase is stored
 * only in wrapped form, encrypted with an AES-GCM key that never leaves the Android
 * Keystore. The wrapped file lives in no-backup storage.
 *
 * The Keystore key does not require user authentication, so the app can open its data
 * in background work. The app lock (SRD 10.2) gates the UI; encryption protects the
 * files at rest and when copied off the device.
 */
class DatabaseKey(private val context: Context) {
    private val alias = "thread_db_wrap_key"
    private val file: File get() = File(context.noBackupFilesDir, "db.key")

    fun passphrase(): ByteArray {
        val wrapped = file.takeIf { it.exists() }?.readBytes()
        if (wrapped != null) return unwrap(wrapped)
        check(!context.getDatabasePath(ThreadDatabase.NAME).exists()) {
            "Database exists but its key is missing; refusing to create a new key over it."
        }
        val fresh = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val tmp = File(file.parentFile, "db.key.tmp")
        tmp.writeBytes(wrap(fresh))
        check(tmp.renameTo(file)) { "Could not store database key" }
        return fresh
    }

    private fun keystoreKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(alias, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return gen.generateKey()
    }

    private fun wrap(plain: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, keystoreKey())
        val iv = c.iv
        return byteArrayOf(iv.size.toByte()) + iv + c.doFinal(plain)
    }

    private fun unwrap(data: ByteArray): ByteArray {
        val ivLen = data[0].toInt()
        val iv = data.copyOfRange(1, 1 + ivLen)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, keystoreKey(), GCMParameterSpec(128, iv))
        return c.doFinal(data, 1 + ivLen, data.size - 1 - ivLen)
    }
}
