package com.example.browser

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.http.SslError
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import android.security.KeyChain
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import utlsproxy.Utlsproxy
import java.io.ByteArrayInputStream
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.security.KeyStore
import java.security.MessageDigest
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

sealed interface UtlsEngineState {
    data object Unavailable : UtlsEngineState
    data object NeedsCaInstall : UtlsEngineState
    data class Off(val caTrusted: Boolean) : UtlsEngineState
    data class Active(
        val localPort: Int,
        val profileKey: String,
        val upstreamLabel: String,
        val caTrusted: Boolean = true
    ) : UtlsEngineState
    data class Error(val message: String) : UtlsEngineState
}

sealed interface CaInstallAction {
    data class LaunchLegacyInstaller(val intent: Intent) : CaInstallAction
    data class SavedToDownloadsAndOpenSettings(
        val fileName: String,
        val settingsIntent: Intent
    ) : CaInstallAction
    data class Failure(val reason: String) : CaInstallAction
}

class UtlsEngineManager(private val appContext: Context) {

    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val mutex = Mutex()

    @Volatile
    private var nativeSupportedCache: Boolean? = null

    @Volatile
    private var activePort: Int = 0

    @Volatile
    private var activeBrowserId: String = ""

    @Volatile
    private var activeProfileKey: String = "chrome"

    @Volatile
    private var activeUpstreamUrl: String = ""

    @Volatile
    private var caAuthorityCache: LocalCertAuthority? = null

    @Volatile
    private var caMaterialCache: Pair<String, String>? = null

    private val _state = MutableStateFlow<UtlsEngineState>(UtlsEngineState.Off(caTrusted = false))
    val state: StateFlow<UtlsEngineState> = _state.asStateFlow()

    fun isNativeSupported(): Boolean {
        val cached = nativeSupportedCache
        if (cached != null) return cached
        val supported = try {
            Utlsproxy.touch()
            true
        } catch (_: Throwable) {
            false
        }
        nativeSupportedCache = supported
        return supported
    }

    private fun getOrCreateAesKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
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

    private fun encryptSecret(plain: String): String? = runCatching {
        val cipher = Cipher.getInstance(AES_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateAesKey())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val combined = ByteBuffer.allocate(4 + iv.size + encrypted.size)
            .putInt(iv.size)
            .put(iv)
            .put(encrypted)
            .array()
        Base64.encodeToString(combined, Base64.NO_WRAP)
    }.getOrNull()

    private fun decryptSecret(encoded: String?): String? {
        if (encoded.isNullOrBlank()) return null
        return runCatching {
            val raw = Base64.decode(encoded, Base64.NO_WRAP)
            val buffer = ByteBuffer.wrap(raw)
            val ivLen = buffer.int
            if (ivLen <= 0 || ivLen > 32) return null
            val iv = ByteArray(ivLen)
            buffer.get(iv)
            val encrypted = ByteArray(buffer.remaining())
            buffer.get(encrypted)
            val cipher = Cipher.getInstance(AES_TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateAesKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(encrypted), Charsets.UTF_8)
        }.getOrNull()
    }

    fun getOrCreateCertAuthority(): LocalCertAuthority {
        caAuthorityCache?.let { return it }
        synchronized(this) {
            caAuthorityCache?.let { return it }
            val (certPem, keyPem) = ensureCaMaterial()
            return LocalCertAuthority(certPem, keyPem).also { caAuthorityCache = it }
        }
    }

    fun isLeafCertificateSignedByLocalCa(error: SslError?): Boolean {
        if (error == null) return false
        val sslCert = error.certificate ?: return false
        val leafCert = extractX509Certificate(sslCert) ?: return false
        return getOrCreateCertAuthority().isCertificateSignedByCa(leafCert)
    }

    private fun extractX509Certificate(sslCert: android.net.http.SslCertificate): X509Certificate? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val direct = sslCert.x509Certificate
            if (direct != null) return direct
        }
        return runCatching {
            val bundle = android.net.http.SslCertificate.saveState(sslCert)
            val bytes = bundle?.getByteArray("x509-certificate") ?: return@runCatching null
            val cf = CertificateFactory.getInstance("X.509")
            cf.generateCertificate(ByteArrayInputStream(bytes)) as? X509Certificate
        }.getOrNull()
    }

    private fun ensureCaMaterial(): Pair<String, String> {
        caMaterialCache?.let { return it }
        synchronized(this) {
            caMaterialCache?.let { return it }
            val existingCert = prefs.getString(KEY_CA_CERT_V2_PEM, null)
            val existingKey = decryptSecret(prefs.getString(KEY_CA_KEY_V2_ENC, null))
            if (!existingCert.isNullOrBlank() && !existingKey.isNullOrBlank() &&
                existingCert.contains("BEGIN CERTIFICATE")
            ) {
                if (existingKey.contains("BEGIN EC PRIVATE KEY") &&
                    LocalCertAuthority.canParseEcPkcs8Key(existingKey)
                ) {
                    val pair = existingCert to existingKey
                    caMaterialCache = pair
                    return pair
                }
                if (existingKey.contains("BEGIN PRIVATE KEY")) {
                    val migratedSec1Key = LocalCertAuthority.convertPkcs8ToSec1EcPem(existingKey, existingCert)
                    if (!migratedSec1Key.isNullOrBlank() && LocalCertAuthority.canParseEcPkcs8Key(migratedSec1Key)) {
                        val encKey = encryptSecret(migratedSec1Key)
                        if (encKey != null) {
                            prefs.edit().putString(KEY_CA_KEY_V2_ENC, encKey).apply()
                        }
                        val pair = existingCert to migratedSec1Key
                        caMaterialCache = pair
                        return pair
                    }
                }
            }
            val (certPem, keyPem) = LocalCertAuthority.generateSelfSignedCa()
            val encKey = encryptSecret(keyPem)
            if (encKey != null) {
                prefs.edit()
                    .putString(KEY_CA_CERT_V2_PEM, certPem)
                    .putString(KEY_CA_KEY_V2_ENC, encKey)
                    .apply()
            }
            val pair = certPem to keyPem
            caMaterialCache = pair
            return pair
        }
    }

    private fun parseCertDerBytes(certPem: String): ByteArray? = runCatching {
        LocalCertAuthority.parseCertPem(certPem).encoded
    }.getOrNull()

    fun isCaTrustedBySystem(): Boolean {
        val ca = ensureCaMaterial()
        val expectedDer = parseCertDerBytes(ca.first) ?: return false
        return runCatching {
            val ks = KeyStore.getInstance("AndroidCAStore").apply { load(null, null) }
            val aliases = ks.aliases()
            while (aliases.hasMoreElements()) {
                val alias = aliases.nextElement()
                val cert = ks.getCertificate(alias) as? X509Certificate ?: continue
                if (MessageDigest.isEqual(cert.encoded, expectedDer)) {
                    return@runCatching true
                }
            }
            false
        }.getOrDefault(false)
    }

    suspend fun refreshStatus(): UtlsEngineState = withContext(Dispatchers.IO) {
        if (!isNativeSupported()) {
            _state.value = UtlsEngineState.Unavailable
            return@withContext _state.value
        }
        val trusted = isCaTrustedBySystem()
        if (activePort > 0) {
            val cur = _state.value
            val updated = if (cur is UtlsEngineState.Active) {
                cur.copy(caTrusted = trusted)
            } else {
                UtlsEngineState.Active(activePort, activeProfileKey, activeUpstreamUrl.ifBlank { "Direct" }, trusted)
            }
            _state.value = updated
            return@withContext updated
        }
        _state.value = UtlsEngineState.Off(caTrusted = trusted)
        _state.value
    }

    suspend fun prepareCaInstallAction(): CaInstallAction = withContext(Dispatchers.IO) {
        val ca = ensureCaMaterial()
        val derBytes = parseCertDerBytes(ca.first)
            ?: return@withContext CaInstallAction.Failure("Invalid local TLS CA format")

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            @Suppress("DEPRECATION")
            val intent = KeyChain.createInstallIntent().apply {
                putExtra(KeyChain.EXTRA_NAME, "Blast Local TLS CA")
                putExtra(KeyChain.EXTRA_CERTIFICATE, derBytes)
            }
            return@withContext CaInstallAction.LaunchLegacyInstaller(intent)
        }

        val fileName = "Blast_Local_uTLS_CA.crt"
        val resolver = appContext.contentResolver
        runCatching {
            resolver.delete(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                "${MediaStore.MediaColumns.DISPLAY_NAME} = ?",
                arrayOf(fileName)
            )
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, "application/x-x509-ca-cert")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        var targetName = fileName
        var targetValues = values
        var uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, targetValues)
        if (uri == null) {
            targetName = "Blast_Local_uTLS_CA_${System.currentTimeMillis() % 10000}.crt"
            targetValues = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, targetName)
                put(MediaStore.MediaColumns.MIME_TYPE, "application/x-x509-ca-cert")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, targetValues)
        }
        if (uri == null) {
            return@withContext CaInstallAction.Failure("Couldn't save CA file to Downloads")
        }

        writeCaBytesAndOpenSettings(resolver, uri, targetValues, targetName, ca.first.toByteArray(Charsets.UTF_8))
    }

    private fun writeCaBytesAndOpenSettings(
        resolver: android.content.ContentResolver,
        uri: android.net.Uri,
        values: ContentValues,
        fileName: String,
        pemBytes: ByteArray
    ): CaInstallAction {
        return runCatching {
            resolver.openOutputStream(uri)?.use { out ->
                out.write(pemBytes)
                out.flush()
            } ?: return@runCatching CaInstallAction.Failure("Couldn't write CA file to Downloads")

            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, values, null, null)

            val settingsIntent = Intent(Settings.ACTION_SECURITY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            CaInstallAction.SavedToDownloadsAndOpenSettings(fileName, settingsIntent)
        }.getOrElse { err ->
            CaInstallAction.Failure(err.message ?: "Couldn't save CA certificate")
        }
    }

    suspend fun startOrUpdate(
        profileKey: String,
        upstreamUrl: String,
        upstreamLabel: String,
        browserId: String = "",
        forceRestart: Boolean = false
    ): Result<Int> = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (!isNativeSupported()) {
                _state.value = UtlsEngineState.Unavailable
                return@withLock Result.failure(IllegalStateException("uTLS binary requires arm64-v8a device"))
            }
            val ca = ensureCaMaterial()
            val caTrusted = isCaTrustedBySystem()

            if (forceRestart && activePort > 0 ||
                shouldRestartEngineForBrowserSwitch(activePort, activeBrowserId, browserId)
            ) {
                runCatching { Utlsproxy.stop() }
                activePort = 0
                activeUpstreamUrl = ""
                activeBrowserId = ""
            }

            if (activePort > 0) {
                if (activeProfileKey != profileKey) {
                    val profRes = runCatching { Utlsproxy.setProfile(profileKey) }
                    if (profRes.isFailure) {
                        val err = profRes.exceptionOrNull() ?: IllegalStateException("uTLS setProfile failed")
                        _state.value = UtlsEngineState.Error(err.message ?: "uTLS profile update failed")
                        return@withLock Result.failure(err)
                    }
                    activeProfileKey = profileKey
                }
                if (activeUpstreamUrl != upstreamUrl) {
                    val upRes = runCatching { Utlsproxy.setUpstream(upstreamUrl) }
                    if (upRes.isFailure) {
                        val err = upRes.exceptionOrNull() ?: IllegalStateException("uTLS setUpstream failed")
                        _state.value = UtlsEngineState.Error(err.message ?: "uTLS upstream update failed")
                        return@withLock Result.failure(err)
                    }
                    activeUpstreamUrl = upstreamUrl
                }
                if (browserId.isNotBlank()) {
                    activeBrowserId = browserId
                }
                _state.value = UtlsEngineState.Active(activePort, profileKey, upstreamLabel, caTrusted)
                return@withLock Result.success(activePort)
            }

            val started = runCatching {
                Utlsproxy.start(profileKey, upstreamUrl, ca.first, ca.second).toInt()
            }
            started.fold(
                onSuccess = { port ->
                    if (port !in 1..65535) {
                        val msg = "Invalid uTLS port $port"
                        _state.value = UtlsEngineState.Error(msg)
                        Result.failure(IllegalStateException(msg))
                    } else {
                        activePort = port
                        activeProfileKey = profileKey
                        activeUpstreamUrl = upstreamUrl
                        activeBrowserId = browserId
                        _state.value = UtlsEngineState.Active(port, profileKey, upstreamLabel, caTrusted)
                        Result.success(port)
                    }
                },
                onFailure = { err ->
                    val msg = err.message ?: "uTLS start failed"
                    _state.value = UtlsEngineState.Error(msg)
                    Result.failure(err)
                }
            )
        }
    }

    fun updateProfileIfRunning(profileKey: String, browserId: String = "") {
        if (activePort <= 0 || !isNativeSupported()) return
        if (shouldRestartEngineForBrowserSwitch(activePort, activeBrowserId, browserId)) return
        if (activeProfileKey == profileKey) return
        runCatching {
            Utlsproxy.setProfile(profileKey)
            activeProfileKey = profileKey
            val cur = _state.value
            if (cur is UtlsEngineState.Active) {
                _state.value = cur.copy(profileKey = profileKey)
            }
        }
    }

    suspend fun stop() = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (activePort > 0 && isNativeSupported()) {
                runCatching { Utlsproxy.stop() }
            }
            activePort = 0
            activeUpstreamUrl = ""
            activeBrowserId = ""
            if (!isNativeSupported()) {
                _state.value = UtlsEngineState.Unavailable
            } else {
                _state.value = UtlsEngineState.Off(caTrusted = isCaTrustedBySystem())
            }
        }
    }

    fun stopSyncOnDestroy() {
        if (activePort > 0 && isNativeSupported()) {
            runCatching { Utlsproxy.stop() }
        }
        activePort = 0
        activeBrowserId = ""
    }

    companion object {
        private const val PREFS_NAME = "blast_utls_engine_prefs"
        private const val KEY_CA_CERT_V2_PEM = "utls_ca_cert_v2_pem"
        private const val KEY_CA_KEY_V2_ENC = "utls_ca_key_v2_enc"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "blast_browser_utls_ca_key"
        private const val AES_TRANSFORMATION = "AES/GCM/NoPadding"

        fun shouldRestartEngineForBrowserSwitch(
            currentPort: Int,
            currentBrowserId: String,
            nextBrowserId: String
        ): Boolean = currentPort > 0 &&
            currentBrowserId.isNotBlank() &&
            nextBrowserId.isNotBlank() &&
            currentBrowserId != nextBrowserId

        fun mapProfileKey(
            userAgentString: String,
            profileLabel: String = "",
            phoneProfileId: String = ""
        ): String {
            val spec = PrivacyFingerprintShield.parseUaProfile(
                ua = userAgentString,
                identitySeed = 101L,
                profileLabel = profileLabel,
                phoneProfileId = phoneProfileId
            )
            return when {
                spec.platform == "iOS" || spec.platform == "macOS" -> "safari"
                spec.isFirefox -> "firefox"
                spec.browserBrandName.contains("Edge", ignoreCase = true) -> "edge"
                else -> "chrome"
            }
        }

        fun profileDisplayLabel(profileKey: String): String = when (profileKey) {
            "safari" -> "iOS Safari (uTLS)"
            "firefox" -> "Firefox NSS (uTLS)"
            "edge" -> "Edge BoringSSL (uTLS)"
            "random" -> "Randomized ALPN (uTLS)"
            else -> "Chrome BoringSSL (uTLS)"
        }

        fun buildUpstreamProxyUrl(
            host: String,
            port: Int,
            username: String = "",
            password: String = "",
            protocol: TunnelProtocol = TunnelProtocol.HTTP
        ): String {
            val h = host.trim()
            if (h.isBlank() || port !in 1..65535) return ""
            val scheme = when (protocol) {
                TunnelProtocol.SOCKS5 -> "socks5"
                TunnelProtocol.HTTPS -> "https"
                TunnelProtocol.HTTP -> "http"
            }
            return if (username.isNotBlank() || password.isNotBlank()) {
                val uEnc = URLEncoder.encode(username, "UTF-8").replace("+", "%20")
                val pEnc = URLEncoder.encode(password, "UTF-8").replace("+", "%20")
                "$scheme://$uEnc:$pEnc@$h:$port"
            } else {
                "$scheme://$h:$port"
            }
        }
    }
}
