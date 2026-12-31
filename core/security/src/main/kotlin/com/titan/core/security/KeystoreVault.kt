package com.titan.core.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.titanSecretsDataStore by preferencesDataStore(name = "titan_encrypted_secrets")

/**
 * Hardware-backed Android Keystore AES-256-GCM vault for API keys and PC pairing tokens.
 * Never stores plaintext credentials in SQLite, logs, or Android backups.
 */
class KeystoreVault(private val context: Context) {
    private val keyAlias = "titan_master_aes_key_v1"
    private val androidKeyStore = "AndroidKeyStore"
    private val transformation = "AES/GCM/NoPadding"

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance(androidKeyStore).apply { load(null) }
        (ks.getEntry(keyAlias, null) as? KeyStore.SecretKeyEntry)?.secretKey?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, androidKeyStore)
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun encrypt(plaintext: String): String {
        val cipher = Cipher.getInstance(transformation)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(iv.size + ciphertext.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(ciphertext, 0, combined, iv.size, ciphertext.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decrypt(encoded: String): String {
        val combined = Base64.decode(encoded, Base64.NO_WRAP)
        require(combined.size > 12) { "Corrupted encrypted payload" }
        val iv = combined.copyOfRange(0, 12)
        val ciphertext = combined.copyOfRange(12, combined.size)
        val cipher = Cipher.getInstance(transformation)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
        return String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }

    suspend fun putSecret(name: String, value: String): Result<Unit> = runCatching {
        val clean = value.trim()
        require(clean.isNotEmpty()) { "API key cannot be empty." }
        val key = stringPreferencesKey("sec_$name")
        val encrypted = encrypt(clean)
        context.titanSecretsDataStore.edit { prefs ->
            prefs[key] = encrypted
        }
    }

    suspend fun getSecret(name: String): String? {
        val key = stringPreferencesKey("sec_$name")
        val encoded = context.titanSecretsDataStore.data.first()[key] ?: return null
        return runCatching { decrypt(encoded) }.getOrNull()
    }

    /** Returns a safe masked preview like `AIza••••9x2F` (never leaks the full key). */
    suspend fun getMaskedPreview(name: String): String? {
        val raw = getSecret(name)?.trim() ?: return null
        if (raw.isEmpty()) return null
        return when {
            raw.length <= 6 -> "••••${raw.takeLast(2)}"
            else -> "${raw.take(4)}••••${raw.takeLast(4)}"
        }
    }

    suspend fun hasSecret(name: String): Boolean = !getSecret(name).isNullOrBlank()

    suspend fun removeSecret(name: String) {
        val key = stringPreferencesKey("sec_$name")
        context.titanSecretsDataStore.edit { it.remove(key) }
    }

    suspend fun clearAllSecrets() {
        context.titanSecretsDataStore.edit { it.clear() }
    }
}
