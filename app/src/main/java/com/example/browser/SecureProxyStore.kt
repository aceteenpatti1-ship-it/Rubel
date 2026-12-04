package com.example.browser

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.data.model.ProxyCredentials
import java.nio.ByteBuffer
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class SecureProxyStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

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
        return generator.generateKey()
    }

    fun saveCredentials(username: String, password: String): Boolean =
        saveCredentials(GLOBAL_SCOPE, username, password)

    fun saveCredentials(browserId: String, username: String, password: String): Boolean {
        val key = keyForBrowser(browserId)
        return runCatching {
            if (username.isBlank() && password.isBlank()) {
                clearCredentials(browserId)
                return true
            }
            val payload = "$username\u0000$password".toByteArray(Charsets.UTF_8)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val iv = cipher.iv
            val encrypted = cipher.doFinal(payload)

            val combined = ByteBuffer.allocate(4 + iv.size + encrypted.size)
                .putInt(iv.size)
                .put(iv)
                .put(encrypted)
                .array()

            val encoded = Base64.encodeToString(combined, Base64.NO_WRAP)
            prefs.edit().putString(key, encoded).apply()
            true
        }.getOrDefault(false)
    }

    fun loadCredentials(): ProxyCredentials? = loadCredentials(GLOBAL_SCOPE)

    fun loadCredentials(browserId: String): ProxyCredentials? {
        val encoded = prefs.getString(keyForBrowser(browserId), null) ?: return null
        return runCatching {
            val raw = Base64.decode(encoded, Base64.NO_WRAP)
            val buffer = ByteBuffer.wrap(raw)
            val ivLen = buffer.int
            if (ivLen <= 0 || ivLen > 32) return null
            val iv = ByteArray(ivLen)
            buffer.get(iv)
            val encrypted = ByteArray(buffer.remaining())
            buffer.get(encrypted)

            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            val plain = String(cipher.doFinal(encrypted), Charsets.UTF_8)
            val splitIdx = plain.indexOf('\u0000')
            if (splitIdx < 0) null
            else ProxyCredentials(
                username = plain.substring(0, splitIdx),
                password = plain.substring(splitIdx + 1)
            )
        }.getOrNull()
    }

    fun clearCredentials() {
        clearCredentials(GLOBAL_SCOPE)
    }

    fun clearCredentials(browserId: String) {
        prefs.edit().remove(keyForBrowser(browserId)).apply()
    }

    private fun keyForBrowser(browserId: String): String =
        if (browserId.isBlank() || browserId == GLOBAL_SCOPE) KEY_GLOBAL_CREDS else "proxy_credentials_$browserId"

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "blast_browser_secure_proxy"
        private const val PREFS_NAME = "blast_browser_proxy_credentials"
        private const val KEY_GLOBAL_CREDS = "proxy_credentials_global"
        private const val GLOBAL_SCOPE = "global"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
