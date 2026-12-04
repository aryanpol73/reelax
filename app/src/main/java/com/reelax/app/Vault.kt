package com.reelax.app

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypted storage for all Reelax data.
 *
 * Data is sealed with AES-256-GCM. The key is generated inside the Android Keystore
 * (hardware-backed where the phone has it) and can never be read out of it, so the
 * file is useless if copied off the phone. GCM also detects any tampering.
 */
object Vault {
    private const val KEY_ALIAS = "reelax_vault_v1"
    private const val FILE = "vault.bin"
    private const val IV_LEN = 12

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return gen.generateKey()
    }

    fun read(ctx: Context): String? {
        val f = File(ctx.noBackupFilesDir, FILE)
        if (!f.exists()) return null
        return try {
            val bytes = f.readBytes()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, IV_LEN))
            String(cipher.doFinal(bytes, IV_LEN, bytes.size - IV_LEN), Charsets.UTF_8)
        } catch (e: Exception) {
            null // unreadable or tampered: start fresh rather than trust it
        }
    }

    fun write(ctx: Context, data: String) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val sealed = cipher.iv + cipher.doFinal(data.toByteArray(Charsets.UTF_8))
        val dir = ctx.noBackupFilesDir
        val tmp = File(dir, "$FILE.tmp")
        tmp.writeBytes(sealed)
        tmp.renameTo(File(dir, FILE)) // atomic swap: never a half-written vault
    }

    fun wipe(ctx: Context) {
        File(ctx.noBackupFilesDir, FILE).delete()
        runCatching {
            KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(KEY_ALIAS)
        }
    }
}
