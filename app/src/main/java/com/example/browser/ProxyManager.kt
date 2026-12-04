package com.example.browser

import android.os.Handler
import android.os.Looper
import androidx.webkit.ProxyConfig
import androidx.webkit.ProxyController
import androidx.webkit.WebViewFeature
import com.example.data.model.ProxySettings
import java.util.concurrent.Executor

object ProxyParser {

    fun parse(rawInput: String): ProxySettings? {
        var cleaned = rawInput.trim()
        if (cleaned.isEmpty()) return null

        val lower = cleaned.lowercase()
        val protocol = when {
            lower.startsWith("https://") -> {
                cleaned = cleaned.substring(8)
                TunnelProtocol.HTTPS
            }
            lower.startsWith("http://") -> {
                cleaned = cleaned.substring(7)
                TunnelProtocol.HTTP
            }
            lower.startsWith("socks5h://") -> {
                cleaned = cleaned.substring(10)
                TunnelProtocol.SOCKS5
            }
            lower.startsWith("socks5://") -> {
                cleaned = cleaned.substring(9)
                TunnelProtocol.SOCKS5
            }
            lower.startsWith("socks://") -> {
                cleaned = cleaned.substring(8)
                TunnelProtocol.SOCKS5
            }
            else -> TunnelProtocol.HTTP
        }
        cleaned = cleaned.trimEnd('/')

        val atIdx = cleaned.lastIndexOf('@')
        if (atIdx != -1) {
            val authPart = cleaned.substring(0, atIdx).trim()
            val hostPortPart = cleaned.substring(atIdx + 1).trim()
            val hp = hostPortPart.split(':')
            if (hp.size != 2) return null
            val host = hp[0].trim()
            val port = hp[1].trim().toIntOrNull() ?: return null
            if (!isValidProxyHost(host) || port !in 1..65535) return null
            val colonIdx = authPart.indexOf(':')
            val username = if (colonIdx >= 0) authPart.substring(0, colonIdx).trim() else authPart
            val password = if (colonIdx >= 0) authPart.substring(colonIdx + 1).trim() else ""
            return ProxySettings(
                host = host,
                port = port,
                username = username,
                password = password,
                protocol = protocol
            )
        }

        val parts = cleaned.split(':')
        if (parts.size != 2 && parts.size != 4) return null

        val host = parts[0].trim()
        val port = parts[1].trim().toIntOrNull() ?: return null
        if (!isValidProxyHost(host) || port !in 1..65535) return null

        return if (parts.size == 4) {
            ProxySettings(
                host = host,
                port = port,
                username = parts[2].trim(),
                password = parts[3].trim(),
                protocol = protocol
            )
        } else {
            ProxySettings(host = host, port = port, protocol = protocol)
        }
    }

    fun isValidProxyHost(host: String): Boolean {
        if (host.isBlank() || host.length > 253) return false
        if (host.any { it.isWhitespace() || it == '/' || it == '@' }) return false
        return true
    }
}

object ProxyManager {

    private val mainHandler = Handler(Looper.getMainLooper())

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    fun isSupported(): Boolean = WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)

    fun applyProxy(
        host: String,
        port: Int,
        executor: Executor,
        onApplied: () -> Unit,
        onError: (String) -> Unit
    ) {
        if (!isSupported()) {
            onError("Proxy override not supported")
            return
        }
        if (host.isBlank() || port !in 1..65535) {
            onError("Configure a proxy address first")
            return
        }
        runOnMain {
            runCatching {
                val proxyUrl = "$host:$port"
                val config = ProxyConfig.Builder()
                    .addProxyRule(proxyUrl)
                    .build()
                ProxyController.getInstance().setProxyOverride(config, executor) {
                    onApplied()
                }
            }.onFailure { err ->
                onError(err.message ?: "Couldn't apply the proxy")
            }
        }
    }

    fun clearProxy(
        executor: Executor,
        onCleared: () -> Unit
    ) {
        if (!isSupported()) {
            onCleared()
            return
        }
        runOnMain {
            runCatching {
                ProxyController.getInstance().clearProxyOverride(executor) {
                    onCleared()
                }
            }.onFailure {
                onCleared()
            }
        }
    }
}
