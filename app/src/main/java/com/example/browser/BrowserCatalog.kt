package com.example.browser

import com.example.data.model.PhoneBrand
import com.example.data.model.PhoneOsFamily
import com.example.data.model.PhoneVersionProfile
import com.example.data.model.UserAgentType

enum class BrowserPlatform(val label: String) {
    ALL("All"),
    ANDROID("Android"),
    IOS("iOS")
}

data class BrowserPreset(
    val id: String,
    val name: String,
    val shortCode: String,
    val platform: BrowserPlatform,
    val engineLabel: String,
    val badgeColorHex: Long,
    val description: String,
    val buildUserAgent: (PhoneVersionProfile) -> String
)

data class BuiltBrowserIdentity(
    val preset: BrowserPreset,
    val phoneProfile: PhoneVersionProfile,
    val userAgentString: String,
    val profileLabel: String,
    val userAgentType: UserAgentType
)

object BrowserCatalog {

    private val modernAndroidOsFamilies = setOf(
        PhoneOsFamily.ANDROID_16,
        PhoneOsFamily.ANDROID_15,
        PhoneOsFamily.ANDROID_14,
        PhoneOsFamily.ANDROID_13,
        PhoneOsFamily.ANDROID_12,
        PhoneOsFamily.ANDROID_11,
        PhoneOsFamily.ANDROID_10
    )

    private val modernIosOsFamilies = setOf(
        PhoneOsFamily.IOS_26,
        PhoneOsFamily.IOS_18,
        PhoneOsFamily.IOS_17,
        PhoneOsFamily.IOS_16
    )

    private data class AndroidUaParts(
        val androidVer: String,
        val modelWithBuild: String,
        val chromeVer: String
    )

    private fun extractAndroidParts(profile: PhoneVersionProfile): AndroidUaParts {
        val ua = profile.userAgent
        val androidVer = Regex("Android ([0-9.]+);").find(ua)?.groupValues?.getOrNull(1) ?: "15"
        val modelWithBuild = Regex("Android [0-9.]+;\\s*([^)]+)\\)").find(ua)?.groupValues?.getOrNull(1)?.trim()
            ?: "${profile.modelCode} Build/${profile.buildId}"
        val chromeVer = Regex("Chrome/([0-9.]+)").find(ua)?.groupValues?.getOrNull(1) ?: "134.0.6998.135"
        return AndroidUaParts(androidVer, modelWithBuild, chromeVer)
    }

    private fun androidMajor(osFamily: PhoneOsFamily): Int = when (osFamily) {
        PhoneOsFamily.ANDROID_16 -> 16
        PhoneOsFamily.ANDROID_15 -> 15
        PhoneOsFamily.ANDROID_14 -> 14
        PhoneOsFamily.ANDROID_13 -> 13
        PhoneOsFamily.ANDROID_12 -> 12
        PhoneOsFamily.ANDROID_11 -> 11
        PhoneOsFamily.ANDROID_10 -> 10
        PhoneOsFamily.ANDROID_9 -> 9
        PhoneOsFamily.ANDROID_8 -> 8
        PhoneOsFamily.ANDROID_7 -> 7
        PhoneOsFamily.ANDROID_6 -> 6
        PhoneOsFamily.ANDROID_5 -> 5
        PhoneOsFamily.ANDROID_4_4 -> 4
        else -> 15
    }

    private fun extractIosParts(profile: PhoneVersionProfile): Pair<String, String> {
        val ua = profile.userAgent
        val osUnderscore = Regex("CPU iPhone OS ([0-9_]+)").find(ua)?.groupValues?.getOrNull(1) ?: "18_4"
        val safariVer = Regex("Version/([0-9.]+)").find(ua)?.groupValues?.getOrNull(1) ?: "18.4"
        return osUnderscore to safariVer
    }

    private fun firefoxVersionForAndroid(osFamily: PhoneOsFamily): String = when (osFamily) {
        PhoneOsFamily.ANDROID_4_4 -> "68.11"
        PhoneOsFamily.ANDROID_5, PhoneOsFamily.ANDROID_6 -> "120.0"
        PhoneOsFamily.ANDROID_7, PhoneOsFamily.ANDROID_8 -> "128.0"
        else -> "136.0"
    }

    private fun iosChromeVersionForOs(osFamily: PhoneOsFamily): String = when (osFamily) {
        PhoneOsFamily.IOS_LEGACY -> "87.0.4280.163"
        PhoneOsFamily.IOS_14 -> "108.0.5359.112"
        PhoneOsFamily.IOS_15 -> "120.0.6099.119"
        else -> "135.0.7049.83"
    }

    val presets: List<BrowserPreset> = listOf(
        // ==================== ANDROID BROWSERS ====================
        BrowserPreset(
            id = "chrome_android",
            name = "Chrome",
            shortCode = "Ch",
            platform = BrowserPlatform.ANDROID,
            engineLabel = "Blink",
            badgeColorHex = 0xFF1A73E8,
            description = "Google Chrome mobile browser",
            buildUserAgent = { p ->
                val parts = extractAndroidParts(p)
                "Mozilla/5.0 (Linux; Android ${parts.androidVer}; ${parts.modelWithBuild}) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/${parts.chromeVer} Mobile Safari/537.36"
            }
        ),
        BrowserPreset(
            id = "via_android",
            name = "Via",
            shortCode = "Vi",
            platform = BrowserPlatform.ANDROID,
            engineLabel = "WebView",
            badgeColorHex = 0xFF009688,
            description = "Lightweight fast Android browser",
            buildUserAgent = { p ->
                val parts = extractAndroidParts(p)
                "Mozilla/5.0 (Linux; Android ${parts.androidVer}; ${parts.modelWithBuild}; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/${parts.chromeVer} Mobile Safari/537.36 Via/6.3.1"
            }
        ),
        BrowserPreset(
            id = "vivaldi_android",
            name = "Vivaldi",
            shortCode = "Vv",
            platform = BrowserPlatform.ANDROID,
            engineLabel = "Blink",
            badgeColorHex = 0xFFEF3939,
            description = "Feature-rich Chromium browser",
            buildUserAgent = { p ->
                val parts = extractAndroidParts(p)
                "Mozilla/5.0 (Linux; Android ${parts.androidVer}; ${parts.modelWithBuild}) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/${parts.chromeVer} Mobile Safari/537.36 Vivaldi/7.2.3628.90"
            }
        ),
        BrowserPreset(
            id = "firefox_android",
            name = "Firefox",
            shortCode = "Fx",
            platform = BrowserPlatform.ANDROID,
            engineLabel = "Gecko",
            badgeColorHex = 0xFFFF7139,
            description = "Mozilla Gecko engine for Android",
            buildUserAgent = { p ->
                val parts = extractAndroidParts(p)
                val fxVer = firefoxVersionForAndroid(p.osFamily)
                "Mozilla/5.0 (Android ${parts.androidVer}; Mobile; rv:$fxVer) Gecko/$fxVer Firefox/$fxVer"
            }
        ),
        BrowserPreset(
            id = "kiwi_android",
            name = "Kiwi",
            shortCode = "Kw",
            platform = BrowserPlatform.ANDROID,
            engineLabel = "Blink",
            badgeColorHex = 0xFF689F38,
            description = "Chromium browser with extension support",
            buildUserAgent = { p ->
                val parts = extractAndroidParts(p)
                val kwVer = if (androidMajor(p.osFamily) >= 13) "132.0.6961.0" else parts.chromeVer
                "Mozilla/5.0 (Linux; Android ${parts.androidVer}; ${parts.modelWithBuild}) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$kwVer Mobile Safari/537.36 Kiwi/$kwVer"
            }
        ),
        BrowserPreset(
            id = "brave_android",
            name = "Brave",
            shortCode = "Br",
            platform = BrowserPlatform.ANDROID,
            engineLabel = "Blink",
            badgeColorHex = 0xFFFB542B,
            description = "Privacy-first ad-blocking browser",
            buildUserAgent = { p ->
                val parts = extractAndroidParts(p)
                "Mozilla/5.0 (Linux; Android ${parts.androidVer}; ${parts.modelWithBuild}) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/${parts.chromeVer} Mobile Safari/537.36 Brave/1.76"
            }
        ),
        BrowserPreset(
            id = "edge_android",
            name = "Edge",
            shortCode = "Ed",
            platform = BrowserPlatform.ANDROID,
            engineLabel = "Blink",
            badgeColorHex = 0xFF0078D4,
            description = "Microsoft Edge mobile browser",
            buildUserAgent = { p ->
                val parts = extractAndroidParts(p)
                "Mozilla/5.0 (Linux; Android ${parts.androidVer}; ${parts.modelWithBuild}) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/${parts.chromeVer} Mobile Safari/537.36 EdgA/134.0.3124.85"
            }
        ),
        BrowserPreset(
            id = "opera_android",
            name = "Opera",
            shortCode = "Op",
            platform = BrowserPlatform.ANDROID,
            engineLabel = "Blink",
            badgeColorHex = 0xFFFF1B2D,
            description = "Opera mobile browser",
            buildUserAgent = { p ->
                val parts = extractAndroidParts(p)
                val oprVer = if (androidMajor(p.osFamily) <= 5) "55.2.2719.50740" else "87.2.4607.83500"
                "Mozilla/5.0 (Linux; Android ${parts.androidVer}; ${parts.modelWithBuild}) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/${parts.chromeVer} Mobile Safari/537.36 OPR/$oprVer"
            }
        ),
        BrowserPreset(
            id = "opera_gx_android",
            name = "Opera GX",
            shortCode = "GX",
            platform = BrowserPlatform.ANDROID,
            engineLabel = "Blink",
            badgeColorHex = 0xFFFA1E4E,
            description = "Opera GX gaming mobile browser",
            buildUserAgent = { p ->
                val parts = extractAndroidParts(p)
                "Mozilla/5.0 (Linux; Android ${parts.androidVer}; ${parts.modelWithBuild}) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/${parts.chromeVer} Mobile Safari/537.36 OPR/85.0.0.0 OPX/2.5"
            }
        ),
        BrowserPreset(
            id = "samsung_android",
            name = "Samsung Internet",
            shortCode = "Sa",
            platform = BrowserPlatform.ANDROID,
            engineLabel = "Blink",
            badgeColorHex = 0xFF6B4EFF,
            description = "Samsung Galaxy Internet browser",
            buildUserAgent = { p ->
                val parts = extractAndroidParts(p)
                val major = androidMajor(p.osFamily)
                val (sbVer, sbChromeVer) = when {
                    major <= 7 -> "16.0" to "96.0.4664.104"
                    major <= 13 -> "25.0" to "121.0.6167.180"
                    else -> "27.0" to "125.0.6422.165"
                }
                "Mozilla/5.0 (Linux; Android ${parts.androidVer}; ${parts.modelWithBuild}) AppleWebKit/537.36 (KHTML, like Gecko) SamsungBrowser/$sbVer Chrome/$sbChromeVer Mobile Safari/537.36"
            }
        ),
        BrowserPreset(
            id = "ddg_android",
            name = "DuckDuckGo",
            shortCode = "Dd",
            platform = BrowserPlatform.ANDROID,
            engineLabel = "WebView",
            badgeColorHex = 0xFFDE5833,
            description = "DuckDuckGo private browser",
            buildUserAgent = { p ->
                val parts = extractAndroidParts(p)
                "Mozilla/5.0 (Linux; Android ${parts.androidVer}; ${parts.modelWithBuild}) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/${parts.chromeVer} Mobile Safari/537.36 DuckDuckGo/5"
            }
        ),
        BrowserPreset(
            id = "soul_android",
            name = "Soul Browser",
            shortCode = "So",
            platform = BrowserPlatform.ANDROID,
            engineLabel = "Blink",
            badgeColorHex = 0xFF3F51B5,
            description = "Customizable Android browser",
            buildUserAgent = { p ->
                val parts = extractAndroidParts(p)
                "Mozilla/5.0 (Linux; Android ${parts.androidVer}; ${parts.modelWithBuild}) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/${parts.chromeVer} Mobile Safari/537.36 Soul/1.4.49"
            }
        ),
        BrowserPreset(
            id = "aloha_android",
            name = "Aloha",
            shortCode = "Al",
            platform = BrowserPlatform.ANDROID,
            engineLabel = "Blink",
            badgeColorHex = 0xFF2196F3,
            description = "Aloha privacy browser",
            buildUserAgent = { p ->
                val parts = extractAndroidParts(p)
                "Mozilla/5.0 (Linux; Android ${parts.androidVer}; ${parts.modelWithBuild}) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/${parts.chromeVer} Mobile Safari/537.36 AlohaBrowser/6.7.0"
            }
        ),
        BrowserPreset(
            id = "yandex_android",
            name = "Yandex",
            shortCode = "Ya",
            platform = BrowserPlatform.ANDROID,
            engineLabel = "Blink",
            badgeColorHex = 0xFFFC3F1D,
            description = "Yandex mobile browser",
            buildUserAgent = { p ->
                val parts = extractAndroidParts(p)
                "Mozilla/5.0 (Linux; Android ${parts.androidVer}; ${parts.modelWithBuild}) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/${parts.chromeVer} YaBrowser/25.2.1.89.00 Mobile Safari/537.36"
            }
        ),
        BrowserPreset(
            id = "uc_android",
            name = "UC Browser",
            shortCode = "UC",
            platform = BrowserPlatform.ANDROID,
            engineLabel = "Blink",
            badgeColorHex = 0xFFFF6F00,
            description = "UC mobile browser",
            buildUserAgent = { p ->
                val parts = extractAndroidParts(p)
                "Mozilla/5.0 (Linux; U; Android ${parts.androidVer}; en-US; ${parts.modelWithBuild}) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/${parts.chromeVer} UCBrowser/13.8.5.1332 Mobile Safari/537.36"
            }
        ),
        BrowserPreset(
            id = "firefox_focus_android",
            name = "Firefox Focus",
            shortCode = "FF",
            platform = BrowserPlatform.ANDROID,
            engineLabel = "Gecko",
            badgeColorHex = 0xFF8E24AA,
            description = "Mozilla Focus tracker-blocking browser",
            buildUserAgent = { p ->
                val parts = extractAndroidParts(p)
                val fxVer = firefoxVersionForAndroid(p.osFamily)
                "Mozilla/5.0 (Android ${parts.androidVer}; Mobile; rv:$fxVer) Gecko/$fxVer Firefox/$fxVer Focus/$fxVer"
            }
        ),
        BrowserPreset(
            id = "phoenix_android",
            name = "Phoenix",
            shortCode = "Px",
            platform = BrowserPlatform.ANDROID,
            engineLabel = "Blink",
            badgeColorHex = 0xFF00ACC1,
            description = "Phoenix fast Android browser",
            buildUserAgent = { p ->
                val parts = extractAndroidParts(p)
                "Mozilla/5.0 (Linux; Android ${parts.androidVer}; ${parts.modelWithBuild}) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/${parts.chromeVer} Mobile Safari/537.36 PHX/15.6"
            }
        ),
        BrowserPreset(
            id = "mi_android",
            name = "Mi Browser",
            shortCode = "Mi",
            platform = BrowserPlatform.ANDROID,
            engineLabel = "Blink",
            badgeColorHex = 0xFFFF6900,
            description = "Xiaomi Mint / Mi Browser",
            buildUserAgent = { p ->
                val parts = extractAndroidParts(p)
                "Mozilla/5.0 (Linux; Android ${parts.androidVer}; ${parts.modelWithBuild}) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/${parts.chromeVer} Mobile Safari/537.36 XiaoMi/MiuiBrowser/14.28.0-gn"
            }
        ),
        BrowserPreset(
            id = "puffin_android",
            name = "Puffin",
            shortCode = "Pf",
            platform = BrowserPlatform.ANDROID,
            engineLabel = "Blink",
            badgeColorHex = 0xFF26A69A,
            description = "Puffin cloud browser",
            buildUserAgent = { p ->
                val parts = extractAndroidParts(p)
                "Mozilla/5.0 (Linux; Android ${parts.androidVer}; ${parts.modelWithBuild}) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/${parts.chromeVer} Mobile Safari/537.36 Puffin/10.2.0.51713AP"
            }
        ),
        BrowserPreset(
            id = "whale_android",
            name = "Whale",
            shortCode = "Wh",
            platform = BrowserPlatform.ANDROID,
            engineLabel = "Blink",
            badgeColorHex = 0xFF03C75A,
            description = "Naver Whale mobile browser",
            buildUserAgent = { p ->
                val parts = extractAndroidParts(p)
                "Mozilla/5.0 (Linux; Android ${parts.androidVer}; ${parts.modelWithBuild}) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/${parts.chromeVer} Whale/3.7.0.2 Mobile Safari/537.36"
            }
        ),

        // ==================== iOS BROWSERS ====================
        BrowserPreset(
            id = "safari_ios",
            name = "Safari",
            shortCode = "Sf",
            platform = BrowserPlatform.IOS,
            engineLabel = "WebKit",
            badgeColorHex = 0xFF0A84FF,
            description = "Apple Safari on iPhone",
            buildUserAgent = { p ->
                val (osUnderscore, safariVer) = extractIosParts(p)
                "Mozilla/5.0 (iPhone; CPU iPhone OS $osUnderscore like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/$safariVer Mobile/15E148 Safari/605.1.15"
            }
        ),
        BrowserPreset(
            id = "orion_ios",
            name = "Orion",
            shortCode = "Or",
            platform = BrowserPlatform.IOS,
            engineLabel = "WebKit",
            badgeColorHex = 0xFF6C5CE7,
            description = "Kagi Orion zero-telemetry iOS browser",
            buildUserAgent = { p ->
                val (osUnderscore, safariVer) = extractIosParts(p)
                "Mozilla/5.0 (iPhone; CPU iPhone OS $osUnderscore like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/$safariVer Orion/1.3.18 Mobile/15E148 Safari/605.1.15"
            }
        ),
        BrowserPreset(
            id = "chrome_ios",
            name = "Chrome iOS",
            shortCode = "Ci",
            platform = BrowserPlatform.IOS,
            engineLabel = "WebKit",
            badgeColorHex = 0xFF4285F4,
            description = "Google Chrome for iPhone (CriOS)",
            buildUserAgent = { p ->
                val (osUnderscore, _) = extractIosParts(p)
                val criOsVer = iosChromeVersionForOs(p.osFamily)
                "Mozilla/5.0 (iPhone; CPU iPhone OS $osUnderscore like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) CriOS/$criOsVer Mobile/15E148 Safari/604.1"
            }
        ),
        BrowserPreset(
            id = "firefox_ios",
            name = "Firefox iOS",
            shortCode = "Fi",
            platform = BrowserPlatform.IOS,
            engineLabel = "WebKit",
            badgeColorHex = 0xFFFF6611,
            description = "Mozilla Firefox for iPhone (FxiOS)",
            buildUserAgent = { p ->
                val (osUnderscore, _) = extractIosParts(p)
                "Mozilla/5.0 (iPhone; CPU iPhone OS $osUnderscore like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) FxiOS/136.0 Mobile/15E148 Safari/605.1.15"
            }
        ),
        BrowserPreset(
            id = "vivaldi_ios",
            name = "Vivaldi iOS",
            shortCode = "Vi",
            platform = BrowserPlatform.IOS,
            engineLabel = "WebKit",
            badgeColorHex = 0xFFE53935,
            description = "Vivaldi browser for iPhone",
            buildUserAgent = { p ->
                val (osUnderscore, safariVer) = extractIosParts(p)
                "Mozilla/5.0 (iPhone; CPU iPhone OS $osUnderscore like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/$safariVer Vivaldi/7.2.3628.80 Mobile/15E148 Safari/605.1.15"
            }
        ),
        BrowserPreset(
            id = "brave_ios",
            name = "Brave iOS",
            shortCode = "Bi",
            platform = BrowserPlatform.IOS,
            engineLabel = "WebKit",
            badgeColorHex = 0xFFFF5500,
            description = "Brave privacy browser for iPhone",
            buildUserAgent = { p ->
                val (osUnderscore, safariVer) = extractIosParts(p)
                "Mozilla/5.0 (iPhone; CPU iPhone OS $osUnderscore like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/$safariVer Mobile/15E148 Safari/604.1 Brave/1.76"
            }
        ),
        BrowserPreset(
            id = "edge_ios",
            name = "Edge iOS",
            shortCode = "Ei",
            platform = BrowserPlatform.IOS,
            engineLabel = "WebKit",
            badgeColorHex = 0xFF0067B8,
            description = "Microsoft Edge for iPhone (EdgiOS)",
            buildUserAgent = { p ->
                val (osUnderscore, safariVer) = extractIosParts(p)
                "Mozilla/5.0 (iPhone; CPU iPhone OS $osUnderscore like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/$safariVer EdgiOS/134.3124.85 Mobile/15E148 Safari/605.1.15"
            }
        ),
        BrowserPreset(
            id = "opera_ios",
            name = "Opera iOS",
            shortCode = "Oi",
            platform = BrowserPlatform.IOS,
            engineLabel = "WebKit",
            badgeColorHex = 0xFFD81B60,
            description = "Opera browser for iPhone (OPT)",
            buildUserAgent = { p ->
                val (osUnderscore, _) = extractIosParts(p)
                "Mozilla/5.0 (iPhone; CPU iPhone OS $osUnderscore like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Mobile/15E148 OPT/5.3.0"
            }
        ),
        BrowserPreset(
            id = "ddg_ios",
            name = "DuckDuckGo iOS",
            shortCode = "Di",
            platform = BrowserPlatform.IOS,
            engineLabel = "WebKit",
            badgeColorHex = 0xFFE37151,
            description = "DuckDuckGo private browser for iPhone",
            buildUserAgent = { p ->
                val (osUnderscore, safariVer) = extractIosParts(p)
                "Mozilla/5.0 (iPhone; CPU iPhone OS $osUnderscore like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/$safariVer Mobile/15E148 DuckDuckGo/7 Safari/605.1.15"
            }
        ),
        BrowserPreset(
            id = "aloha_ios",
            name = "Aloha iOS",
            shortCode = "Ai",
            platform = BrowserPlatform.IOS,
            engineLabel = "WebKit",
            badgeColorHex = 0xFF1E88E5,
            description = "Aloha private browser for iPhone",
            buildUserAgent = { p ->
                val (osUnderscore, _) = extractIosParts(p)
                "Mozilla/5.0 (iPhone; CPU iPhone OS $osUnderscore like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Mobile/15E148 AlohaBrowser/5.14.0 Safari/605.1.15"
            }
        ),
        BrowserPreset(
            id = "arc_ios",
            name = "Arc Search",
            shortCode = "Ar",
            platform = BrowserPlatform.IOS,
            engineLabel = "WebKit",
            badgeColorHex = 0xFFF06292,
            description = "The Browser Company Arc Search for iOS",
            buildUserAgent = { p ->
                val (osUnderscore, safariVer) = extractIosParts(p)
                "Mozilla/5.0 (iPhone; CPU iPhone OS $osUnderscore like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/$safariVer Mobile/15E148 Safari/604.1 Arc/1.44.0"
            }
        ),
        BrowserPreset(
            id = "focus_ios",
            name = "Firefox Focus iOS",
            shortCode = "Fo",
            platform = BrowserPlatform.IOS,
            engineLabel = "WebKit",
            badgeColorHex = 0xFF9C27B0,
            description = "Mozilla Focus privacy browser for iPhone",
            buildUserAgent = { p ->
                val (osUnderscore, _) = extractIosParts(p)
                "Mozilla/5.0 (iPhone; CPU iPhone OS $osUnderscore like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) FxiOS/136.0 Focus/136.0 Mobile/15E148 Safari/605.1.15"
            }
        )
    )

    private val presetMap: Map<String, BrowserPreset> = presets.associateBy { it.id }

    fun findById(id: String): BrowserPreset? = presetMap[id]

    fun defaultPreset(): BrowserPreset = presets.first()

    private val embeddedWebViewPresetIds = setOf(
        "via_android",
        "ddg_android",
        "uc_android",
        "mi_android",
        "puffin_android"
    )

    val standaloneAndroidChromiumPresets: List<BrowserPreset>
        get() = presets.filter {
            it.platform == BrowserPlatform.ANDROID &&
                !it.engineLabel.equals("Gecko", ignoreCase = true) &&
                it.id !in embeddedWebViewPresetIds
        }

    fun pickNextDifferentPreset(
        activeBrowserAppIds: Collection<String>,
        recentPresetIds: Collection<String>,
        excludeId: String? = null,
        preferAndroidChromium: Boolean = false
    ): BrowserPreset {
        val candidatePool = if (preferAndroidChromium) {
            standaloneAndroidChromiumPresets.ifEmpty { presets }
        } else {
            presets
        }
        val blocked = buildSet {
            addAll(activeBrowserAppIds.filter { it.isNotBlank() })
            addAll(recentPresetIds.filter { it.isNotBlank() })
            if (!excludeId.isNullOrBlank()) add(excludeId)
        }
        val unseen = candidatePool.filter { it.id !in blocked }
        if (unseen.isNotEmpty()) return unseen.random()

        val notCurrentlyOpen = candidatePool.filter { it.id !in activeBrowserAppIds && it.id != excludeId }
        if (notCurrentlyOpen.isNotEmpty()) return notCurrentlyOpen.random()

        val notSameAsLast = candidatePool.filter { it.id != excludeId && it.id != recentPresetIds.lastOrNull() }
        return (notSameAsLast.ifEmpty { candidatePool }).random()
    }

    fun supportedPresetsForPhone(phone: PhoneVersionProfile): List<BrowserPreset> {
        if (phone.osFamily.isIos) {
            val iosAllowedIds = when (phone.osFamily) {
                PhoneOsFamily.IOS_LEGACY -> setOf(
                    "safari_ios", "chrome_ios", "firefox_ios", "opera_ios",
                    "ddg_ios", "aloha_ios", "focus_ios"
                )
                PhoneOsFamily.IOS_14 -> setOf(
                    "safari_ios", "chrome_ios", "firefox_ios", "edge_ios",
                    "brave_ios", "opera_ios", "ddg_ios", "aloha_ios", "focus_ios"
                )
                PhoneOsFamily.IOS_15 -> setOf(
                    "safari_ios", "chrome_ios", "firefox_ios", "edge_ios",
                    "brave_ios", "opera_ios", "ddg_ios", "vivaldi_ios",
                    "aloha_ios", "focus_ios"
                )
                else -> presets.filter { it.platform == BrowserPlatform.IOS }.map { it.id }.toSet()
            }
            return presets.filter { it.platform == BrowserPlatform.IOS && it.id in iosAllowedIds }
        }

        val major = androidMajor(phone.osFamily)
        val androidSupported = presets.filter { preset ->
            if (preset.platform != BrowserPlatform.ANDROID) return@filter false
            when (preset.id) {
                // Mi Browser is Xiaomi's stock browser (Xiaomi / Redmi / POCO)
                "mi_android" -> phone.brand == PhoneBrand.XIAOMI && major >= 5
                // Samsung Internet is native on Samsung (Android 5+) and on Play Store for Android 8+
                "samsung_android" -> phone.brand == PhoneBrand.SAMSUNG || major >= 8
                // KitKat (4.4) only ran legacy-compatible browsers
                "chrome_android", "firefox_android", "opera_android",
                "uc_android", "via_android", "puffin_android", "yandex_android" -> true
                "firefox_focus_android", "soul_android" -> major >= 5
                "vivaldi_android", "aloha_android", "phoenix_android" -> major >= 6
                "brave_android", "kiwi_android", "ddg_android" -> major >= 7
                "edge_android", "opera_gx_android", "whale_android" -> major >= 8
                else -> true
            }
        }

        // Put native/stock browsers for the selected phone at the top of the list
        val priorityOrder = when (phone.brand) {
            PhoneBrand.SAMSUNG -> listOf("samsung_android", "chrome_android")
            PhoneBrand.XIAOMI -> listOf("mi_android", "chrome_android")
            else -> listOf("chrome_android")
        }
        return androidSupported.sortedBy { preset ->
            val idx = priorityOrder.indexOf(preset.id)
            if (idx >= 0) idx else priorityOrder.size + presets.indexOf(preset)
        }
    }

    fun buildIdentityForPhoneAndPreset(
        phoneProfile: PhoneVersionProfile,
        preset: BrowserPreset
    ): BuiltBrowserIdentity {
        val ua = preset.buildUserAgent(phoneProfile)
        val label = "${preset.name} • ${phoneProfile.osVersionLabel} • ${phoneProfile.deviceName}"
        val uaType = UserAgentProvider.userAgentTypeForProfile(phoneProfile)
        return BuiltBrowserIdentity(
            preset = preset,
            phoneProfile = phoneProfile,
            userAgentString = ua,
            profileLabel = label,
            userAgentType = uaType
        )
    }

    fun syncModernChromiumVersion(ua: String, hostWebViewVersion: String?): String {
        val cleanedHost = hostWebViewVersion?.trim().orEmpty()
        if (cleanedHost.isBlank()) return ua
        val hostMatch = Regex("^([0-9]+\\.[0-9]+\\.[0-9]+\\.[0-9]+)").find(cleanedHost)?.groupValues?.getOrNull(1)
            ?: return ua
        val hostMajor = hostMatch.substringBefore('.').toIntOrNull() ?: return ua
        if (hostMajor < 120) return ua
        val lower = ua.lowercase()
        if (!lower.contains("android") || lower.contains("firefox/") || lower.contains("crios/")) return ua
        val uaChromeMatch = Regex("Chrome/([0-9]+)\\.[0-9]+\\.[0-9]+\\.[0-9]+").find(ua) ?: return ua
        val uaMajor = uaChromeMatch.groupValues[1].toIntOrNull() ?: return ua
        if (uaMajor < 120) return ua
        return ua.replace(Regex("Chrome/[0-9]+\\.[0-9]+\\.[0-9]+\\.[0-9]+"), "Chrome/$hostMatch")
    }

    fun buildIdentityForPreset(
        preset: BrowserPreset,
        excludeModelCode: String? = null
    ): BuiltBrowserIdentity {
        val pool = when (preset.platform) {
            BrowserPlatform.IOS -> PhoneCatalog.profiles.filter { it.osFamily in modernIosOsFamilies }
                .ifEmpty { PhoneCatalog.profiles.filter { it.osFamily.isIos } }
            BrowserPlatform.ANDROID, BrowserPlatform.ALL -> PhoneCatalog.profiles.filter { it.osFamily in modernAndroidOsFamilies }
                .ifEmpty { PhoneCatalog.profiles.filter { !it.osFamily.isIos && !it.osFamily.isDesktop } }
        }
        val filtered = if (!excludeModelCode.isNullOrBlank()) {
            pool.filter { !it.modelCode.equals(excludeModelCode, ignoreCase = true) }
        } else {
            pool
        }
        val phoneProfile = (filtered.ifEmpty { pool }).random()
        return buildIdentityForPhoneAndPreset(phoneProfile, preset)
    }

    fun inferPresetFromSession(
        browserAppId: String,
        customUserAgent: String,
        selectedProfileLabel: String = ""
    ): BrowserPreset? {
        if (browserAppId.isNotBlank()) {
            findById(browserAppId)?.let { return it }
        }
        val ua = customUserAgent.lowercase()
        val label = selectedProfileLabel.lowercase()
        if (ua.isBlank() && label.isBlank()) return null

        val isIos = ua.contains("iphone") || ua.contains("ipad") || label.contains("ios")
        return when {
            isIos && (ua.contains("orion/") || label.startsWith("orion")) -> findById("orion_ios")
            isIos && ua.contains("crios/") -> findById("chrome_ios")
            isIos && ua.contains("fxios/") && ua.contains("focus/") -> findById("focus_ios")
            isIos && ua.contains("fxios/") -> findById("firefox_ios")
            isIos && ua.contains("vivaldi/") -> findById("vivaldi_ios")
            isIos && ua.contains("edgios/") -> findById("edge_ios")
            isIos && ua.contains("opt/") -> findById("opera_ios")
            isIos && ua.contains("duckduckgo/") -> findById("ddg_ios")
            isIos && ua.contains("alohabrowser/") -> findById("aloha_ios")
            isIos && ua.contains("arc/") -> findById("arc_ios")
            isIos && ua.contains("brave/") -> findById("brave_ios")
            isIos -> findById("safari_ios")
            ua.contains("via/") -> findById("via_android")
            ua.contains("vivaldi/") -> findById("vivaldi_android")
            ua.contains("firefox/") && ua.contains("focus/") -> findById("firefox_focus_android")
            ua.contains("firefox/") -> findById("firefox_android")
            ua.contains("kiwi/") -> findById("kiwi_android")
            ua.contains("brave/") -> findById("brave_android")
            ua.contains("edga/") -> findById("edge_android")
            ua.contains("opx/") -> findById("opera_gx_android")
            ua.contains("opr/") -> findById("opera_android")
            ua.contains("samsungbrowser/") -> findById("samsung_android")
            ua.contains("duckduckgo/") -> findById("ddg_android")
            ua.contains("soul/") -> findById("soul_android")
            ua.contains("alohabrowser/") -> findById("aloha_android")
            ua.contains("yabrowser/") -> findById("yandex_android")
            ua.contains("ucbrowser/") -> findById("uc_android")
            ua.contains("phx/") -> findById("phoenix_android")
            ua.contains("miuibrowser/") -> findById("mi_android")
            ua.contains("puffin/") -> findById("puffin_android")
            ua.contains("whale/") -> findById("whale_android")
            ua.contains("chrome/") -> findById("chrome_android")
            else -> null
        }
    }
}
