package com.example.browser

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.CookieManager

object UrlUtils {

    private val internalSafeSchemes = setOf("about", "data", "http", "https", "file", "javascript", "blob")
    private val externalIntentSchemes = setOf("tel", "mailto", "sms", "smsto", "mms", "mmsto", "geo", "market")

    fun normalizeInputToUrl(rawInput: String): String {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return ""

        if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.startsWith("about:", ignoreCase = true)
        ) {
            return trimmed
        }

        // Looks like a domain/host or localhost
        val hasSpaces = trimmed.contains(' ')
        val looksLikeDomain = !hasSpaces && (
            trimmed.contains('.') ||
                trimmed.startsWith("localhost", ignoreCase = true) ||
                trimmed.contains(':')
            )

        return if (looksLikeDomain) {
            "https://$trimmed"
        } else {
            val encoded = java.net.URLEncoder.encode(trimmed, "UTF-8").replace("+", "%20")
            "https://www.google.com/search?q=$encoded"
        }
    }

    fun isHttps(url: String): Boolean = url.startsWith("https://", ignoreCase = true)

    fun extractHost(url: String): String {
        if (url.isBlank()) return ""
        return runCatching { Uri.parse(url).host.orEmpty() }.getOrDefault("")
    }

    fun faviconUrl(domainOrUrl: String): String {
        val normalized = if (domainOrUrl.startsWith("http://") || domainOrUrl.startsWith("https://")) {
            domainOrUrl
        } else {
            "https://$domainOrUrl"
        }
        return "https://www.google.com/s2/favicons?sz=64&domain_url=${Uri.encode(normalized)}"
    }

    sealed interface UrlInterceptResult {
        data object AllowWebView : UrlInterceptResult
        data class LoadFallbackUrl(val url: String) : UrlInterceptResult
        data class HandledExternally(val message: String? = null) : UrlInterceptResult
        data class Blocked(val reason: String) : UrlInterceptResult
    }

    fun handleNavigationUrl(context: Context, url: String): UrlInterceptResult {
        if (url.isBlank()) return UrlInterceptResult.AllowWebView
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return UrlInterceptResult.Blocked("Invalid link")
        val scheme = uri.scheme?.lowercase().orEmpty()

        if (scheme in internalSafeSchemes) {
            return UrlInterceptResult.AllowWebView
        }

        if (scheme == "intent") {
            return runCatching {
                val intent = Intent.parseUri(url, Intent.URI_INTENT_SCHEME)
                val fallback = intent.getStringExtra("browser_fallback_url")
                if (!fallback.isNullOrBlank()) {
                    UrlInterceptResult.LoadFallbackUrl(fallback)
                } else {
                    val pm = context.packageManager
                    if (intent.resolveActivity(pm) != null) {
                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        context.startActivity(intent)
                        UrlInterceptResult.HandledExternally()
                    } else {
                        UrlInterceptResult.Blocked("No app can open this link")
                    }
                }
            }.getOrElse {
                UrlInterceptResult.Blocked("This link was blocked")
            }
        }

        if (scheme in externalIntentSchemes) {
            return runCatching {
                val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                    addCategory(Intent.CATEGORY_BROWSABLE)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                UrlInterceptResult.HandledExternally()
            }.getOrElse {
                UrlInterceptResult.Blocked("No app can open this link")
            }
        }

        return UrlInterceptResult.Blocked("This link was blocked")
    }

    fun extractCookieValue(cookieHeader: String, targetKey: String): String? {
        if (cookieHeader.isBlank() || targetKey.isBlank()) return null
        val pairs = cookieHeader.split(";")
        for (pair in pairs) {
            val idx = pair.indexOf('=')
            if (idx > 0) {
                val key = pair.substring(0, idx).trim()
                if (key == targetKey.trim()) {
                    return pair.substring(idx + 1).trim()
                }
            }
        }
        return null
    }

    fun readCookiesForUrl(url: String): String {
        if (url.isBlank()) return ""
        return runCatching {
            CookieManager.getInstance().getCookie(url).orEmpty()
        }.getOrDefault("")
    }
}
