package com.example.data.model

enum class UserAgentType(
    val displayName: String,
    val shortName: String
) {
    DEFAULT("Default (Device)", "Default"),
    LATEST_ANDROID("Android (Latest)", "Android"),
    ANDROID_MEDIUM("Android (Medium)", "Android Mid"),
    ANDROID_KITKAT("Android (KitKat)", "KitKat"),
    IPHONE_LATEST("iPhone (Latest)", "iPhone"),
    IPHONE_OLD("iPhone (Old)", "iPhone Old"),
    WINDOWS("Windows", "Windows"),
    MAC("Mac (macOS)", "Mac"),
    CUSTOM_PHONE("Specific Phone Version", "Phone Model")
}

enum class PhoneOsFamily(val label: String, val isIos: Boolean = false, val isDesktop: Boolean = false) {
    ALL("All Versions"),
    ANDROID_16("Android 16"),
    ANDROID_15("Android 15"),
    ANDROID_14("Android 14"),
    ANDROID_13("Android 13"),
    ANDROID_12("Android 12"),
    ANDROID_11("Android 11"),
    ANDROID_10("Android 10"),
    ANDROID_9("Android 9 Pie"),
    ANDROID_8("Android 8 Oreo"),
    ANDROID_7("Android 7 Nougat"),
    ANDROID_6("Android 6 Marshmallow"),
    ANDROID_5("Android 5 Lollipop"),
    ANDROID_4_4("Android 4.4 KitKat"),
    IOS_26("iOS 26", isIos = true),
    IOS_18("iOS 18", isIos = true),
    IOS_17("iOS 17", isIos = true),
    IOS_16("iOS 16", isIos = true),
    IOS_15("iOS 15", isIos = true),
    IOS_14("iOS 14", isIos = true),
    IOS_LEGACY("iOS 10–13", isIos = true),
    WINDOWS("Windows", isDesktop = true),
    MACOS("macOS", isDesktop = true)
}

enum class PhoneBrand(val label: String) {
    ALL("All Brands"),
    SAMSUNG("Samsung"),
    GOOGLE_PIXEL("Google Pixel"),
    XIAOMI("Xiaomi / Redmi / POCO"),
    ONEPLUS("OnePlus"),
    OPPO("OPPO"),
    VIVO("Vivo / iQOO"),
    REALME("Realme"),
    MOTOROLA("Motorola"),
    NOTHING("Nothing"),
    SONY("Sony Xperia"),
    ASUS("ASUS ROG / Zenfone"),
    HONOR("Honor"),
    HUAWEI("Huawei"),
    NOKIA("Nokia"),
    INFINIX_TECNO("Infinix / Tecno / Itel"),
    APPLE("Apple iPhone"),
    DESKTOP("Windows / Mac")
}

data class PhoneVersionProfile(
    val id: String,
    val brand: PhoneBrand,
    val osFamily: PhoneOsFamily,
    val osVersionLabel: String,
    val deviceName: String,
    val modelCode: String,
    val buildId: String,
    val browserVersion: String,
    val userAgent: String,
    val ramGb: Int = 8,
    val romGb: Int = 256,
    val screenWidthPx: Int = 1080,
    val screenHeightPx: Int = 2400,
    val cssWidth: Int = 412,
    val cssHeight: Int = 915,
    val dpr: Double = 2.625,
    val cpuCores: Int = 8,
    val gpuVendor: String = "Qualcomm",
    val gpuRenderer: String = "Adreno (TM) 750",
    val gpuShortName: String = "Adreno 750",
    val processorName: String = "",
    val batteryMah: Int = 5000
)

enum class ColumnType(val displayName: String) {
    COOKIE_KEY_VALUE("Cookie Key Value"),
    ALL_COOKIES("All Cookies"),
    CUSTOM("Custom text")
}

data class SaveColumnConfig(
    val type: ColumnType,
    val label: String,
    val value: String = ""
)

data class HistoryEntry(
    val url: String,
    val title: String
)

data class TabSession(
    val id: String,
    val url: String = "",
    val title: String = "Home",
    val progress: Int = 0,
    val isLoading: Boolean = false,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val history: List<HistoryEntry> = emptyList(),
    val historyIndex: Int = -1,
    val loadRequestId: Long = 0L
)

data class BrowserSession(
    val id: String,
    val name: String,
    val tabs: List<TabSession> = emptyList(),
    val activeTabIndex: Int = 0,
    val userAgent: UserAgentType = UserAgentType.DEFAULT,
    val customUserAgent: String = "",
    val selectedProfileLabel: String = "",
    val identitySeed: Long = 101L,
    val browserAppId: String = "",
    val phoneProfileId: String = "",
    val shieldEnabled: Boolean = true,
    val autoEnabled: Boolean = false,
    val desktopModeEnabled: Boolean = false,
    val utlsEnabled: Boolean = false,
    val freeIpEnabled: Boolean = false,
    val proxyEnabled: Boolean = false,
    val proxyHasCredentials: Boolean = false,
    val proxyProtocol: String = "HTTP",
    val proxyHost: String = "",
    val proxyPort: Int = 0
) {
    val activeTab: TabSession?
        get() = tabs.getOrNull(activeTabIndex) ?: tabs.firstOrNull()

    val isProxyConfigured: Boolean
        get() = proxyHost.isNotBlank() && proxyPort in 1..65535
}

data class ProxyCredentials(
    val username: String,
    val password: String
)

data class ProxySettings(
    val host: String,
    val port: Int,
    val username: String = "",
    val password: String = "",
    val protocol: com.example.browser.TunnelProtocol = com.example.browser.TunnelProtocol.HTTP
) {
    val hasCredentials: Boolean
        get() = username.isNotBlank() || password.isNotBlank()

    fun toDisplayString(includeCredentials: Boolean = false): String {
        val schemePrefix = if (protocol != com.example.browser.TunnelProtocol.HTTP) {
            "${protocol.name.lowercase()}://"
        } else {
            ""
        }
        val base = "$schemePrefix$host:$port"
        return if (includeCredentials && hasCredentials) "$base:$username:$password" else base
    }
}

sealed interface ProxyState {
    data object Disabled : ProxyState
    data class Applying(val browserId: String) : ProxyState
    data class Active(val browserId: String) : ProxyState
    data class Failed(val browserId: String, val reason: String) : ProxyState
    data object Unsupported : ProxyState
}

data class AppSettings(
    val cookieKey: String = "c_user",
    val proxyEnabled: Boolean = false,
    val proxyHasCredentials: Boolean = false,
    val proxyHost: String = "",
    val proxyPort: Int = 0,
    val saveColumns: List<SaveColumnConfig> = defaultSaveColumns(),
    val saveFileFormat: String = "txt",
    val saveFileUri: String = "",
    val saveRemoveDuplicates: Boolean = true,
    val saveSeparator: String = "|",
    val privacyShieldEnabled: Boolean = true,
    val autoSignupEnabled: Boolean = false
) {
    val isProxyConfigured: Boolean
        get() = proxyHost.isNotBlank() && proxyPort in 1..65535

    val isSaveConfigured: Boolean
        get() = saveFileUri.isNotBlank() && saveColumns.isNotEmpty()
}

fun defaultSaveColumns(): List<SaveColumnConfig> = listOf(
    SaveColumnConfig(ColumnType.COOKIE_KEY_VALUE, "Cookie Key Value"),
    SaveColumnConfig(ColumnType.ALL_COOKIES, "All Cookies")
)

sealed interface BrowserActionEvent {
    data class Message(val text: String, val isError: Boolean = false) : BrowserActionEvent
    data object OpenSaveSettings : BrowserActionEvent
    data object OpenProxySettings : BrowserActionEvent
    data object OpenCookieKeyDialog : BrowserActionEvent
    data object OpenUtlsDialog : BrowserActionEvent
    data object MultiProfileUnavailable : BrowserActionEvent
    data class OpenTelegramVault(val targetHash: String = "", val popupMode: Boolean = false) : BrowserActionEvent
}
