package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.browser.BrowserCatalog
import com.example.browser.FreeTunnelManager
import com.example.browser.LocalCertAuthority
import com.example.browser.LocalHeaderSanitizerProxy
import com.example.browser.PhoneCatalog
import com.example.browser.PrivacyFingerprintShield
import com.example.browser.RequestSanitizerProfile
import com.example.data.db.AppDatabase
import com.example.data.model.BrowserEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class IsolationAndNetworkTest {

    private lateinit var db: AppDatabase

    @Before
    fun setupDb() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDownDb() {
        db.close()
    }

    @Test
    fun `local cert authority generates SEC1 EC keys, migrates PKCS8 keys, and verifies its own certs`() {
        val (caCertPem, caKeyPem) = LocalCertAuthority.generateSelfSignedCa()
        assertTrue(caKeyPem.contains("-----BEGIN EC PRIVATE KEY-----"))
        assertTrue(caKeyPem.contains("-----END EC PRIVATE KEY-----"))
        assertFalse(caKeyPem.contains("-----BEGIN PRIVATE KEY-----"))

        val authority = LocalCertAuthority(caCertPem, caKeyPem)
        assertTrue(LocalCertAuthority.canParseEcPkcs8Key(caKeyPem))
        assertTrue(authority.isCertificateSignedByCa(authority.caCert))

        // Verify legacy PKCS#8 PRIVATE KEY can be parsed and migrated cleanly to SEC1 EC PRIVATE KEY
        val pkcs8Bytes = authority.caPrivateKey.encoded
        val b64Pkcs8 = android.util.Base64.encodeToString(pkcs8Bytes, android.util.Base64.NO_WRAP)
        val legacyPkcs8Pem = "-----BEGIN PRIVATE KEY-----\n$b64Pkcs8\n-----END PRIVATE KEY-----\n"
        assertTrue(LocalCertAuthority.canParseEcPkcs8Key(legacyPkcs8Pem))

        val migratedSec1Pem = LocalCertAuthority.convertPkcs8ToSec1EcPem(legacyPkcs8Pem, caCertPem)
        assertTrue(!migratedSec1Pem.isNullOrBlank())
        assertTrue(migratedSec1Pem!!.contains("-----BEGIN EC PRIVATE KEY-----"))
        val reparsedFromMigrated = LocalCertAuthority(caCertPem, migratedSec1Pem)
        assertEquals(authority.caPrivateKey, reparsedFromMigrated.caPrivateKey)

        // Extract second unrelated CA cert and confirm rejection
        val (otherCaPem, _) = LocalCertAuthority.generateSelfSignedCa()
        val otherCert = LocalCertAuthority.parseCertPem(otherCaPem)
        assertFalse(authority.isCertificateSignedByCa(otherCert))
        assertFalse(authority.isCertificateSignedByCa(null))
    }

    @Test
    fun `header sanitizer strips X-Requested-With and Chromium client hints on Safari and Firefox`() {
        val rawHeaders = listOf(
            "Host" to "browserleaks.com",
            "User-Agent" to "Mozilla/5.0 (Linux; Android 15; wv) AppleWebKit/537.36 Chrome/134.0.0.0 Mobile Safari/537.36",
            "X-Requested-With" to "com.aistudio.popup.q4w8zn",
            "sec-ch-ua" to "\"Chromium\";v=\"134\", \"Not:A-Brand\";v=\"24\"",
            "sec-ch-ua-mobile" to "?1",
            "sec-ch-ua-platform" to "\"Android\"",
            "Accept" to "text/html,application/xhtml+xml,image/jxl,application/signed-exchange;v=b3",
            "Accept-Encoding" to "gzip, deflate, br, zstd",
            "Upgrade-Insecure-Requests" to "1",
            "Sec-Fetch-User" to "?1",
            "Accept-Language" to "en-US,en;q=0.9",
            "Proxy-Connection" to "keep-alive"
        )

        val safariOrdered = LocalHeaderSanitizerProxy.sanitizeHttpHeaders(
            rawHeaders,
            RequestSanitizerProfile(
                browserId = "b_ios",
                shieldEnabled = true,
                userAgent = "Mozilla/5.0 (iPhone; CPU iPhone OS 18_4 like Mac OS X) AppleWebKit/605.1.15 Version/18.4 Mobile/15E148 Safari/604.1",
                acceptLanguage = "en-GB,en;q=0.9",
                isAppleSafari = true,
                isFirefox = false
            )
        )
        val safariSanitized = safariOrdered.toMap()

        assertFalse(safariSanitized.keys.any { it.equals("x-requested-with", ignoreCase = true) })
        assertFalse(safariSanitized.keys.any { it.startsWith("sec-ch-ua", ignoreCase = true) })
        assertFalse(safariSanitized.keys.any { it.equals("sec-fetch-user", ignoreCase = true) })
        assertFalse(safariSanitized.keys.any { it.equals("upgrade-insecure-requests", ignoreCase = true) })
        assertFalse(safariSanitized.keys.any { it.equals("proxy-connection", ignoreCase = true) })
        assertEquals("gzip, deflate, br", safariSanitized["Accept-Encoding"])
        assertEquals("text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8", safariSanitized["Accept"])
        assertEquals("en-GB,en;q=0.9", safariSanitized["Accept-Language"])
        assertTrue(safariSanitized["User-Agent"]!!.contains("iPhone"))
        val safariNames = safariOrdered.map { it.first.lowercase() }
        assertTrue(safariNames.indexOf("accept") < safariNames.indexOf("user-agent"))

        val chromeSanitized = LocalHeaderSanitizerProxy.sanitizeHttpHeaders(
            rawHeaders,
            RequestSanitizerProfile(
                browserId = "b_chrome",
                shieldEnabled = true,
                userAgent = "Mozilla/5.0 (Linux; Android 15; Pixel 10) AppleWebKit/537.36 Chrome/136.0.0.0 Mobile Safari/537.36",
                acceptLanguage = "en-US,en;q=0.9",
                isAppleSafari = false,
                isFirefox = false
            )
        ).toMap()

        assertFalse(chromeSanitized.keys.any { it.equals("x-requested-with", ignoreCase = true) })
        assertTrue(chromeSanitized.containsKey("sec-ch-ua"))
        assertTrue(chromeSanitized["User-Agent"]!!.contains("Pixel 10"))
    }

    @Test
    fun `browser dao keeps shield, auto, utls, free ip, and proxy states isolated per browser`() = runBlocking {
        val dao = db.browserDao()
        val b1 = BrowserEntity(id = "browser_1", name = "B1", orderIndex = 0, isActive = true)
        val b2 = BrowserEntity(id = "browser_2", name = "B2", orderIndex = 1, isActive = false)
        dao.insertBrowser(b1)
        dao.insertBrowser(b2)

        dao.updateBrowserShield("browser_1", false)
        dao.updateBrowserAuto("browser_1", true)
        dao.updateBrowserUtls("browser_1", true)
        dao.updateBrowserFreeIp("browser_1", true)
        dao.updateBrowserProxy("browser_1", host = "10.1.2.3", port = 8888, hasCredentials = true, enabled = true)

        val fetched1 = dao.getBrowser("browser_1")!!
        val fetched2 = dao.getBrowser("browser_2")!!

        assertFalse(fetched1.shieldEnabled)
        assertTrue(fetched1.autoEnabled)
        assertTrue(fetched1.utlsEnabled)
        assertTrue(fetched1.freeIpEnabled)
        assertTrue(fetched1.proxyEnabled)
        assertEquals("10.1.2.3", fetched1.proxyHost)
        assertEquals(8888, fetched1.proxyPort)

        assertTrue(fetched2.shieldEnabled)
        assertFalse(fetched2.autoEnabled)
        assertFalse(fetched2.utlsEnabled)
        assertFalse(fetched2.freeIpEnabled)
        assertFalse(fetched2.proxyEnabled)
        assertEquals("", fetched2.proxyHost)
        assertEquals(0, fetched2.proxyPort)
    }

    @Test
    fun `free tunnel manager isolates state per browser scope`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val mgr1 = FreeTunnelManager(context, scopeKey = "browser_a")
        val mgr2 = FreeTunnelManager(context, scopeKey = "browser_b")
        mgr1.saveCustomPoolText("198.51.100.1:8080:US")

        assertEquals("198.51.100.1:8080:US", mgr1.getCustomPoolText())
        assertEquals("", mgr2.getCustomPoolText())
    }

    @Test
    fun `document start script isolates screen size, webgl buffer noise, unicode font probes, and safari api surface`() {
        val iphone = PhoneCatalog.findById("ios184_16pm")!!
        val safariPreset = BrowserCatalog.findById("safari_ios")!!
        val built = BrowserCatalog.buildIdentityForPhoneAndPreset(iphone, safariPreset)

        val script = PrivacyFingerprintShield.buildDocumentStartScript(
            userAgentString = built.userAgentString,
            identitySeed = 777111L,
            profileLabel = built.profileLabel,
            phoneProfileId = iphone.id
        )

        // Exact spoofed screen dimensions without falling back to host WebView innerWidth
        assertFalse(script.contains("const iw = win.innerWidth || 0;"))
        assertTrue(script.contains("return ${iphone.cssWidth};"))
        assertTrue(script.contains("return ${iphone.cssHeight};"))

        // WebGL preserveDrawingBuffer + deterministic pixel noise
        assertTrue(script.contains("webglOrigPreserveMap"))
        assertTrue(script.contains("getContextAttributes"))
        assertTrue(script.contains("applyWebGlBufferNoise"))

        // Unicode glyph / generic font probe jitter
        assertTrue(script.contains("isUnicodeOrFontProbeLeaf"))

        // Chromium/Android globals stripped on Safari
        assertTrue(script.contains("webkitSpeechRecognition"))
        assertTrue(script.contains("BarcodeDetector"))
        assertTrue(script.contains("EyeDropper"))
        assertTrue(script.contains("showOpenFilePicker"))

        // innerWidth / innerHeight & visualViewport aligned with selected device screen width
        assertTrue(script.contains("getEffInnerW"))
        assertTrue(script.contains("getEffInnerH"))
        assertTrue(script.contains("def(vvProto, 'width', () => ${iphone.cssWidth})"))

        // Safari / Firefox delete-first property removal for 'in' operator protection
        assertTrue(script.contains("removeOrHideProp(navProto, 'deviceMemory')"))
        assertTrue(script.contains("removeOrHideProp(navProto, 'userAgentData')"))
        assertTrue(script.contains("removeOrHideProp(navProto, 'connection')"))
        assertTrue(script.contains("removeOrHideProp(navProto, 'getBattery')"))

        // OfflineAudioContext preserves requested sampleRate (not forced)
        assertTrue(script.contains("[win.AudioContext, win.webkitAudioContext].forEach"))
        assertFalse(script.contains("[win.AudioContext, win.webkitAudioContext, win.OfflineAudioContext]"))

        // WebGL full buffers get noise even when solid opaque, guarding only <= 64-byte probes
        assertTrue(script.contains("if (pixels.length <= 64 && !hasVariation && !hasAlphaZero) return;"))

        // iOS Apple GPU strips Android/desktop-only WebGL extensions
        assertTrue(script.contains("iosDisallowedGlExts"))
        assertTrue(script.contains("EXT_disjoint_timer_query"))
        assertTrue(script.contains("WEBGL_multi_draw"))
    }

    @Test
    fun `header sanitizer strips signed-exchange and client hints for Firefox profiles`() {
        val rawHeaders = listOf(
            "Host" to "example.com",
            "User-Agent" to "Mozilla/5.0 (Linux; Android 15; wv) AppleWebKit/537.36 Chrome/134.0.0.0 Mobile Safari/537.36",
            "X-Requested-With" to "com.aistudio.popup.q4w8zn",
            "sec-ch-ua" to "\"Chromium\";v=\"134\"",
            "Accept" to "text/html,application/xhtml+xml,image/avif,image/webp,image/apng,*/*;q=0.8,application/signed-exchange;v=b3;q=0.7",
            "Accept-Language" to "en-US,en;q=0.9"
        )
        val firefoxSanitized = LocalHeaderSanitizerProxy.sanitizeHttpHeaders(
            rawHeaders,
            RequestSanitizerProfile(
                browserId = "b_fx",
                shieldEnabled = true,
                userAgent = "Mozilla/5.0 (Android 15; Mobile; rv:136.0) Gecko/136.0 Firefox/136.0",
                acceptLanguage = "en-US,en;q=0.9",
                isAppleSafari = false,
                isFirefox = true
            )
        ).toMap()

        assertFalse(firefoxSanitized.keys.any { it.equals("x-requested-with", ignoreCase = true) })
        assertFalse(firefoxSanitized.keys.any { it.startsWith("sec-ch-ua", ignoreCase = true) })
        assertFalse(firefoxSanitized["Accept"]!!.contains("signed-exchange"))
        assertTrue(firefoxSanitized["User-Agent"]!!.contains("Firefox/136.0"))
    }

    @Test
    fun `three profiles diverge cleanly on viewport, cpuPerformance, webgl tiers, os font scales, and ua version`() {
        val redmi11 = PhoneCatalog.profiles.first { it.deviceName == "Redmi Note 11" }
        val s26u = PhoneCatalog.profiles.first { it.deviceName == "Samsung Galaxy S26 Ultra" }
        val iphone = PhoneCatalog.findById("ios184_16pm")!!

        val chromePreset = BrowserCatalog.findById("chrome_android")!!
        val samsungPreset = BrowserCatalog.findById("samsung_android")!!
        val safariPreset = BrowserCatalog.findById("safari_ios")!!

        val redmiBuilt = BrowserCatalog.buildIdentityForPhoneAndPreset(redmi11, chromePreset)
        val s26Built = BrowserCatalog.buildIdentityForPhoneAndPreset(s26u, samsungPreset)
        val s26ChromeBuilt = BrowserCatalog.buildIdentityForPhoneAndPreset(s26u, chromePreset)
        val iosBuilt = BrowserCatalog.buildIdentityForPhoneAndPreset(iphone, safariPreset)

        // Samsung Internet pairs realistic Chromium version instead of inheriting arbitrary phone Chrome strings
        assertTrue(s26Built.userAgentString.contains("SamsungBrowser/27.0 Chrome/125.0.6422.165"))
        // WebViewStore preserves custom curated UA versions without flattening to host WebView
        val store = com.example.browser.WebViewStore(ApplicationProvider.getApplicationContext())
        assertEquals(s26ChromeBuilt.userAgentString, store.effectiveUserAgentForBrowser(s26ChromeBuilt.userAgentString, true))
        assertEquals(redmiBuilt.userAgentString, store.effectiveUserAgentForBrowser(redmiBuilt.userAgentString, true))

        val redmiSpec = PrivacyFingerprintShield.parseUaProfile(redmiBuilt.userAgentString, 1001L, redmiBuilt.profileLabel, redmi11.id)
        val s26Spec = PrivacyFingerprintShield.parseUaProfile(s26ChromeBuilt.userAgentString, 2002L, s26ChromeBuilt.profileLabel, s26u.id)
        val iosSpec = PrivacyFingerprintShield.parseUaProfile(iosBuilt.userAgentString, 3003L, iosBuilt.profileLabel, iphone.id)

        // CPU tier & WebGL caps differ meaningfully between Adreno 610 (budget Android 12) and Adreno 830 (flagship Android 16)
        assertTrue(redmiSpec.cpuPerformanceTier < s26Spec.cpuPerformanceTier)
        assertEquals(8192, redmiSpec.fidelity.webGlProfile.maxTextureSize)
        assertEquals(16, redmiSpec.fidelity.webGlProfile.maxVaryingVectors)
        assertEquals(32, redmiSpec.fidelity.webGlProfile.maxCombinedTextureUnits)
        assertTrue("EXT_polygon_offset_clamp" in redmiSpec.fidelity.webGlProfile.blockedExtensions)

        assertEquals(16384, s26Spec.fidelity.webGlProfile.maxTextureSize)
        assertEquals(31, s26Spec.fidelity.webGlProfile.maxVaryingVectors)
        assertEquals(96, s26Spec.fidelity.webGlProfile.maxCombinedTextureUnits)
        assertFalse("EXT_polygon_offset_clamp" in s26Spec.fidelity.webGlProfile.blockedExtensions)

        // OS font scales and iOS Android-font blocking differ cleanly
        assertTrue(iosSpec.fidelity.fontProfile.osHeightScale < redmiSpec.fidelity.fontProfile.osHeightScale)
        assertTrue(redmiSpec.fidelity.fontProfile.osHeightScale < s26Spec.fidelity.fontProfile.osHeightScale)
        assertTrue("roboto" in iosSpec.fidelity.fontProfile.foreignProbeFonts)
        assertFalse("roboto" in redmiSpec.fidelity.fontProfile.foreignProbeFonts)

        // Effective viewport height respects browser chrome differences and never forces 642
        val redmiH = PrivacyFingerprintShield.computeEffectiveInnerHeight(redmiSpec, 1001L)
        val iosH = PrivacyFingerprintShield.computeEffectiveInnerHeight(iosSpec, 3003L)
        assertTrue(redmiH in 740..790)
        assertTrue(iosH < redmiSpec.screenHeight)

        // Document start scripts wire documentElement viewport overrides, cpuPerformance hiding, and adjustFontDomRect
        val iosScript = PrivacyFingerprintShield.buildDocumentStartScript(iosBuilt.userAgentString, 3003L, profileLabel = iosBuilt.profileLabel, phoneProfileId = iphone.id)
        val s26ChromeScript = PrivacyFingerprintShield.buildDocumentStartScript(s26ChromeBuilt.userAgentString, 2002L, profileLabel = s26ChromeBuilt.profileLabel, phoneProfileId = s26u.id)
        val redmiScript = PrivacyFingerprintShield.buildDocumentStartScript(redmiBuilt.userAgentString, 1001L, profileLabel = redmiBuilt.profileLabel, phoneProfileId = redmi11.id)

        assertTrue(iosScript.contains("removeOrHideProp(navProto, 'cpuPerformance')"))
        assertTrue(iosScript.contains("removeOrHideProp(navProto, 'webkitGetUserMedia')"))
        assertTrue(iosScript.contains("el === doc.documentElement"))
        assertTrue(iosScript.contains("adjustFontDomRect = function"))

        // Old Chrome 111 strips cpuPerformance while modern flagship Chrome 140 reports tier 4
        assertTrue(redmiScript.contains("if (true)"))
        assertTrue(s26ChromeScript.contains("def(navProto, 'cpuPerformance', () => ${s26Spec.cpuPerformanceTier})"))

        // Tier-accurate Web Audio hardware diversity across iPhone, Redmi Note 11, and S26 Ultra
        assertTrue(iosScript.contains("const targetSampleRate = 44100;"))
        assertTrue(iosScript.contains("const targetMaxChannels = 2;"))
        assertTrue(redmiScript.contains("const targetSampleRate = 48000;"))
        assertTrue(redmiScript.contains("const targetMaxChannels = 2;"))
        assertTrue(s26ChromeScript.contains("const targetSampleRate = 96000;"))
        assertTrue(s26ChromeScript.contains("const targetMaxChannels = 6;"))
        assertTrue(s26ChromeScript.contains("DynamicsCompressorNode"))

        // ICU DST-aware Date timezone & constructor wiring
        val amsScript = PrivacyFingerprintShield.buildDocumentStartScript(
            userAgentString = iosBuilt.userAgentString,
            identitySeed = 3003L,
            timezoneId = "Europe/Amsterdam",
            profileLabel = iosBuilt.profileLabel,
            phoneProfileId = iphone.id
        )
        assertTrue(amsScript.contains("getWallParts"))
        assertTrue(amsScript.contains("resolveInstantFromWall"))
        assertTrue(amsScript.contains("WrappedDate"))

        // Stronger iOS/Android font prefix blocking and per-generic-family scaling
        assertTrue("coming soon" in iosSpec.fidelity.fontProfile.foreignProbeFonts)
        assertTrue("dancing script" in iosSpec.fidelity.fontProfile.foreignProbeFonts)
        assertTrue("avenir" in iosSpec.fidelity.fontProfile.allowedOemFonts)
        assertTrue(iosScript.contains("genericFamilyOffset"))
        assertTrue(iosScript.contains("matchesForeignFontPrefix"))
    }

    @Test
    fun `nl and mx ip geo sync intl locale, accept-language, fallback gps, and exact sec-ch-ua parity`() {
        val nlGeoNoCoords = PrivacyFingerprintShield.IpGeoOverride(countryCode = "NL", city = "Amsterdam")
        val mxGeoNoCoords = PrivacyFingerprintShield.IpGeoOverride(countryCode = "MX", city = "Mexico City")

        assertTrue(nlGeoNoCoords.isForeign)
        assertFalse(nlGeoNoCoords.isForeignWithCoords)
        assertEquals("nl-NL", com.example.browser.AdvancedAntiDetectShield.resolveLocaleForIpGeo(nlGeoNoCoords))
        assertEquals("es-MX", com.example.browser.AdvancedAntiDetectShield.resolveLocaleForIpGeo(mxGeoNoCoords))
        assertEquals("nl-NL,nl;q=0.9", com.example.browser.AdvancedAntiDetectShield.buildAcceptLanguageHeader(nlGeoNoCoords))
        assertEquals("es-MX,es;q=0.9", com.example.browser.AdvancedAntiDetectShield.buildAcceptLanguageHeader(mxGeoNoCoords))

        val redmi11 = PhoneCatalog.profiles.first { it.deviceName == "Redmi Note 11" }
        val s26u = PhoneCatalog.profiles.first { it.deviceName == "Samsung Galaxy S26 Ultra" }
        val chromePreset = BrowserCatalog.findById("chrome_android")!!
        val ucPreset = BrowserCatalog.findById("uc_android")!!

        val redmiBuilt = BrowserCatalog.buildIdentityForPhoneAndPreset(redmi11, chromePreset)
        val s26Built = BrowserCatalog.buildIdentityForPhoneAndPreset(s26u, chromePreset)
        val s26UcBuilt = BrowserCatalog.buildIdentityForPhoneAndPreset(s26u, ucPreset)

        // Coord-less NL IP falls back to Netherlands coordinates instead of leaking Bangladesh GPS
        val nlSpec = PrivacyFingerprintShield.parseUaProfile(
            redmiBuilt.userAgentString,
            identitySeed = 4040L,
            profileLabel = redmiBuilt.profileLabel,
            phoneProfileId = redmi11.id,
            ipGeo = nlGeoNoCoords
        )
        assertTrue("Expected NL fallback lat, got ${nlSpec.geoLatitude}", nlSpec.geoLatitude in 52.0..52.8)
        assertTrue("Expected NL fallback lon, got ${nlSpec.geoLongitude}", nlSpec.geoLongitude in 4.4..5.4)
        assertEquals("NL • Amsterdam", nlSpec.geoCityLabel)

        val nlScript = PrivacyFingerprintShield.buildDocumentStartScript(
            userAgentString = redmiBuilt.userAgentString,
            identitySeed = 4040L,
            timezoneId = "Europe/Amsterdam",
            profileLabel = redmiBuilt.profileLabel,
            phoneProfileId = redmi11.id,
            ipGeo = nlGeoNoCoords
        )
        assertTrue(nlScript.contains("'nl-NL'"))
        assertTrue(nlScript.contains("['nl-NL', 'nl']"))
        assertTrue(nlScript.contains("localeCompare"))

        // Exact Sec-CH-UA* parity with User-Agent (including Android 12 Redmi Note 11 and Android 16 S26 Ultra + UC locale skip)
        val redmiSpec = PrivacyFingerprintShield.parseUaProfile(redmiBuilt.userAgentString, 101L, redmiBuilt.profileLabel, redmi11.id)
        val s26UcSpec = PrivacyFingerprintShield.parseUaProfile(s26UcBuilt.userAgentString, 202L, s26UcBuilt.profileLabel, s26u.id)
        assertEquals("12.0.0", redmiSpec.platformVersion)
        assertEquals("2201117TG", redmiSpec.model)
        assertEquals("SM-S948B", s26UcSpec.model)

        val redmiCh = PrivacyFingerprintShield.buildSanitizedClientHintHeaders(redmiSpec)
        assertEquals("\"12.0.0\"", redmiCh["Sec-CH-UA-Platform-Version"])
        assertEquals("\"2201117TG\"", redmiCh["Sec-CH-UA-Model"])
        assertEquals("\"Android\"", redmiCh["Sec-CH-UA-Platform"])
        assertEquals("?1", redmiCh["Sec-CH-UA-Mobile"])
        assertTrue(redmiCh["Sec-CH-UA"]!!.contains("\"Chromium\";v=\"111\""))
        assertTrue(redmiCh["Sec-CH-UA-Full-Version-List"]!!.contains("\"Google Chrome\";v=\"111.0.5563.116\""))

        // Proxy header sanitizer rewrites host Android WebView Client Hints to exact spoofed device CH values
        val sanitizedHttp = LocalHeaderSanitizerProxy.sanitizeHttpHeaders(
            listOf(
                "Host" to "browserleaks.com",
                "User-Agent" to "Mozilla/5.0 (Linux; Android 15; HostPhone Build/XYZ; wv) AppleWebKit/537.36 Chrome/131.0.0.0 Mobile Safari/537.36",
                "X-Requested-With" to "com.aistudio.blastbrowser.leak",
                "sec-ch-ua" to "\"Android WebView\";v=\"131\", \"Chromium\";v=\"131\"",
                "sec-ch-ua-platform-version" to "\"15.0.0\"",
                "sec-ch-ua-model" to "\"HOST_REAL_PHONE\"",
                "sec-ch-ua-full-version-list" to "\"Android WebView\";v=\"131.0.0.0\"",
                "Accept-Language" to "en-US,en;q=0.9"
            ),
            RequestSanitizerProfile(
                browserId = "b_redmi",
                shieldEnabled = true,
                userAgent = redmiBuilt.userAgentString,
                acceptLanguage = com.example.browser.AdvancedAntiDetectShield.buildAcceptLanguageHeader(mxGeoNoCoords),
                isAppleSafari = false,
                isFirefox = false,
                clientHintOverrides = redmiCh
            )
        ).toMap()

        assertFalse(sanitizedHttp.keys.any { it.equals("x-requested-with", ignoreCase = true) })
        assertEquals(redmiBuilt.userAgentString, sanitizedHttp["User-Agent"])
        assertEquals("es-MX,es;q=0.9", sanitizedHttp["Accept-Language"])
        assertEquals(redmiCh["Sec-CH-UA"], sanitizedHttp["sec-ch-ua"])
        assertEquals("\"12.0.0\"", sanitizedHttp["sec-ch-ua-platform-version"])
        assertEquals("\"2201117TG\"", sanitizedHttp["sec-ch-ua-model"])
        assertEquals(redmiCh["Sec-CH-UA-Full-Version-List"], sanitizedHttp["sec-ch-ua-full-version-list"])
        assertTrue(sanitizedHttp.keys.any { it.equals("sec-ch-ua-mobile", ignoreCase = true) })
        assertTrue(sanitizedHttp.keys.any { it.equals("sec-ch-ua-platform", ignoreCase = true) })

        // Distinct audio buffer hash offset per profile even on same sample rate
        val s26Spec = PrivacyFingerprintShield.parseUaProfile(s26Built.userAgentString, 303L, s26Built.profileLabel, s26u.id)
        assertTrue(redmiSpec.audioOffset != s26Spec.audioOffset)
        assertTrue(nlScript.contains("Math.floor(arr.length / 256)"))
    }

    @Test
    fun `meta anti-linking hardens widevine drm, small canvas noise, timers, gamepads, and cross-browser socket switches`() {
        val redmi11 = PhoneCatalog.profiles.first { it.deviceName == "Redmi Note 11" }
        val s26u = PhoneCatalog.profiles.first { it.deviceName == "Samsung Galaxy S26 Ultra" }
        val iphone = PhoneCatalog.findById("ios184_16pm")!!
        val chromePreset = BrowserCatalog.findById("chrome_android")!!
        val safariPreset = BrowserCatalog.findById("safari_ios")!!

        val iosScript = PrivacyFingerprintShield.buildDocumentStartScript(
            userAgentString = BrowserCatalog.buildIdentityForPhoneAndPreset(iphone, safariPreset).userAgentString,
            identitySeed = 505L,
            profileLabel = "iOS 18.4 • iPhone 16 Pro Max",
            phoneProfileId = iphone.id
        )
        val redmiScript = PrivacyFingerprintShield.buildDocumentStartScript(
            userAgentString = BrowserCatalog.buildIdentityForPhoneAndPreset(redmi11, chromePreset).userAgentString,
            identitySeed = 606L,
            profileLabel = "Android 12 • Redmi Note 11",
            phoneProfileId = redmi11.id
        )
        val s26Script = PrivacyFingerprintShield.buildDocumentStartScript(
            userAgentString = BrowserCatalog.buildIdentityForPhoneAndPreset(s26u, chromePreset).userAgentString,
            identitySeed = 707L,
            profileLabel = "Android 16 • Samsung Galaxy S26 Ultra",
            phoneProfileId = s26u.id
        )

        // Widevine DRM rejected on iOS Safari and hardware-tiered + non-persistent on Android
        assertTrue(iosScript.contains("const allowWidevine = false;"))
        assertTrue(redmiScript.contains("const allowWidevine = true;"))
        assertTrue(redmiScript.contains("const widevineHwCapable = false;"))
        assertTrue(s26Script.contains("const widevineHwCapable = true;"))
        assertTrue(s26Script.contains("persistentState: 'not-allowed'"))

        // Small canvas probe noise protection (< 64 bytes instead of <= 4096 bytes)
        assertTrue(s26Script.contains("if (!data || data.length < 64) return;"))
        assertFalse(s26Script.contains("if (!data || data.length <= 4096) return;"))

        // Monotonic clock & event timestamp coarsening + gamepad / permission isolation
        assertTrue(s26Script.contains("'timeOrigin'"))
        assertTrue(s26Script.contains("'timeStamp'"))
        assertTrue(s26Script.contains("'getGamepads'"))
        assertTrue(s26Script.contains("'clipboard-read'"))

        // Cross-browser uTLS & keep-alive socket switching guards
        assertTrue(com.example.browser.UtlsEngineManager.shouldRestartEngineForBrowserSwitch(8443, "b1", "b2"))
        assertFalse(com.example.browser.UtlsEngineManager.shouldRestartEngineForBrowserSwitch(8443, "b1", "b1"))
        assertFalse(com.example.browser.UtlsEngineManager.shouldRestartEngineForBrowserSwitch(0, "b1", "b2"))

        assertTrue(LocalHeaderSanitizerProxy.hasCrossBrowserMismatch("b1", "b2"))
        assertFalse(LocalHeaderSanitizerProxy.hasCrossBrowserMismatch("b1", "b1"))
        assertFalse(LocalHeaderSanitizerProxy.hasCrossBrowserMismatch("", "b2"))

        // Worker preamble matches Window timeOrigin coarsening and Safari Metal/extension blocking
        val iosSpec = PrivacyFingerprintShield.parseUaProfile(
            BrowserCatalog.buildIdentityForPhoneAndPreset(iphone, safariPreset).userAgentString,
            505L,
            "iOS 18.4 • iPhone 16 Pro Max",
            iphone.id
        )
        val workerPreamble = com.example.browser.AdvancedAntiDetectShield.buildWorkerPreambleScript(
            spec = iosSpec,
            identitySeed = 505L,
            timezoneId = "America/New_York",
            tzOffsetMin = 240,
            targetLocale = "en-US"
        )
        assertTrue(workerPreamble.contains("'timeOrigin'"))
        assertTrue(workerPreamble.contains("Metal - 88.1"))
        assertTrue(workerPreamble.contains("EXT_disjoint_timer_query"))

        // Upstream uTLS URL builder respects SOCKS5 and HTTPS schemes
        assertEquals(
            "socks5://u1:p1@198.51.100.2:1080",
            com.example.browser.UtlsEngineManager.buildUpstreamProxyUrl(
                "198.51.100.2",
                1080,
                "u1",
                "p1",
                com.example.browser.TunnelProtocol.SOCKS5
            )
        )
        assertEquals(
            "https://proxy.example.com:8443",
            com.example.browser.UtlsEngineManager.buildUpstreamProxyUrl(
                "proxy.example.com",
                8443,
                "",
                "",
                com.example.browser.TunnelProtocol.HTTPS
            )
        )
    }
}
