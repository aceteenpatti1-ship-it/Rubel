package com.example

import com.example.browser.BrowserCatalog
import com.example.browser.BrowserPlatform
import com.example.browser.FreeTunnelManager
import com.example.browser.PhoneCatalog
import com.example.browser.PrivacyFingerprintShield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserCatalogTest {

    @Test
    fun `catalog contains requested android and ios browsers`() {
        val names = BrowserCatalog.presets.map { it.name.lowercase() }
        assertTrue(names.contains("chrome"))
        assertTrue(names.contains("via"))
        assertTrue(names.contains("vivaldi"))
        assertTrue(names.contains("orion"))
        assertTrue(names.contains("firefox"))
        assertTrue(names.contains("kiwi"))
        assertTrue(names.contains("safari"))

        val iosBrowsers = BrowserCatalog.presets.filter { it.platform == BrowserPlatform.IOS }
        val androidBrowsers = BrowserCatalog.presets.filter { it.platform == BrowserPlatform.ANDROID }
        assertTrue(iosBrowsers.size >= 10)
        assertTrue(androidBrowsers.size >= 15)
    }

    @Test
    fun `pickNextDifferentPreset does not repeat until pool exhausted`() {
        val picked = mutableListOf<String>()
        val open = mutableListOf<String>()

        repeat(BrowserCatalog.presets.size) {
            val next = BrowserCatalog.pickNextDifferentPreset(
                activeBrowserAppIds = open,
                recentPresetIds = picked
            )
            assertFalse("Repeated browser ${next.id}", next.id in picked)
            picked.add(next.id)
            open.add(next.id)
        }
        assertEquals(BrowserCatalog.presets.size, picked.toSet().size)

        // Even when all are open, next pick should not equal the most recent one
        val afterFull = BrowserCatalog.pickNextDifferentPreset(
            activeBrowserAppIds = open,
            recentPresetIds = picked,
            excludeId = picked.last()
        )
        assertNotEquals(picked.last(), afterFull.id)
    }

    @Test
    fun `fingerprint shield parses firefox vivaldi and ios orion accurately`() {
        val firefoxPreset = BrowserCatalog.findById("firefox_android")!!
        val firefoxIdentity = BrowserCatalog.buildIdentityForPreset(firefoxPreset)
        val firefoxSpec = PrivacyFingerprintShield.parseUaProfile(
            firefoxIdentity.userAgentString,
            profileLabel = firefoxIdentity.profileLabel
        )
        assertTrue(firefoxSpec.isFirefox)
        assertEquals("", firefoxSpec.jsVendor)
        assertEquals("Firefox", firefoxSpec.browserBrandName)

        val vivaldiPreset = BrowserCatalog.findById("vivaldi_android")!!
        val vivaldiIdentity = BrowserCatalog.buildIdentityForPreset(vivaldiPreset)
        val vivaldiSpec = PrivacyFingerprintShield.parseUaProfile(
            vivaldiIdentity.userAgentString,
            profileLabel = vivaldiIdentity.profileLabel
        )
        assertFalse(vivaldiSpec.isFirefox)
        assertEquals("Vivaldi", vivaldiSpec.browserBrandName)

        val orionPreset = BrowserCatalog.findById("orion_ios")!!
        val orionIdentity = BrowserCatalog.buildIdentityForPreset(orionPreset)
        val orionSpec = PrivacyFingerprintShield.parseUaProfile(
            orionIdentity.userAgentString,
            profileLabel = orionIdentity.profileLabel
        )
        assertEquals("iOS", orionSpec.platform)
        assertEquals("iPhone", orionSpec.jsPlatform)
        assertTrue(orionIdentity.userAgentString.contains("Orion/"))
    }

    @Test
    fun `phone catalog includes latest iphones and missing flagship android devices`() {
        val deviceNames = PhoneCatalog.profiles.map { it.deviceName }.toSet()
        assertTrue("iPhone 17 Pro Max" in deviceNames)
        assertTrue("iPhone 17 Pro" in deviceNames)
        assertTrue("iPhone 17 Air" in deviceNames)
        assertTrue("iPhone 17" in deviceNames)
        assertTrue("iPhone 16e" in deviceNames)
        assertTrue("iPhone 16 Plus" in deviceNames)
        assertTrue("Samsung Galaxy S26 Ultra" in deviceNames)
        assertTrue("Google Pixel 10 Pro XL" in deviceNames)
        assertTrue("Xiaomi 15 Pro" in deviceNames)
        assertTrue("OnePlus 13R" in deviceNames)
        assertTrue(PhoneCatalog.profiles.size >= 100)
    }

    @Test
    fun `selected device exposes exact original ram rom and screen size`() {
        val iphone17Pm = PhoneCatalog.profiles.firstOrNull { it.deviceName == "iPhone 17 Pro Max" }
        assertNotNull(iphone17Pm)
        iphone17Pm!!
        val iosLabel = "${iphone17Pm.osVersionLabel} • ${iphone17Pm.deviceName}"
        val iosSpec = PrivacyFingerprintShield.parseUaProfile(iphone17Pm.userAgent, 555L, iosLabel)
        assertEquals(12, iosSpec.deviceMemory)
        assertEquals(256, iosSpec.romGb)
        assertEquals(1320, iosSpec.screenWidthPx)
        assertEquals(2868, iosSpec.screenHeightPx)
        assertEquals(440, iosSpec.screenWidth)
        assertEquals(956, iosSpec.screenHeight)
        assertEquals("Apple GPU", iosSpec.gpuShortName)
        val iosSummary = PrivacyFingerprintShield.summaryForSeed(iphone17Pm.userAgent, 555L, iosLabel)
        assertTrue(iosSummary.contains("12GB RAM"))
        assertTrue(iosSummary.contains("256GB ROM"))
        assertTrue(iosSummary.contains("1320×2868 (440×956)"))

        val s26u = PhoneCatalog.profiles.firstOrNull { it.deviceName == "Samsung Galaxy S26 Ultra" }
        assertNotNull(s26u)
        s26u!!
        val androidLabel = "${s26u.osVersionLabel} • ${s26u.deviceName}"
        val s26Spec = PrivacyFingerprintShield.parseUaProfile(s26u.userAgent, 777L, androidLabel)
        assertEquals(16, s26Spec.deviceMemory)
        assertEquals(512, s26Spec.romGb)
        assertEquals(1440, s26Spec.screenWidthPx)
        assertEquals(3120, s26Spec.screenHeightPx)
        assertEquals(412, s26Spec.screenWidth)
        assertEquals(892, s26Spec.screenHeight)
        assertEquals("Adreno 830", s26Spec.gpuShortName)
        val androidScript = PrivacyFingerprintShield.buildDocumentStartScript(
            s26u.userAgent,
            777L,
            profileLabel = androidLabel,
            phoneProfileId = s26u.id
        )
        assertTrue(androidScript.contains("512 * 1073741824"))
        assertEquals(8, s26Spec.jsDeviceMemory)
        assertTrue(androidScript.contains("() => 8"))
    }

    @Test
    fun `supportedPresetsForPhone enforces real OS and brand compatibility`() {
        val iphone = PhoneCatalog.findById("ios184_16pm")!!
        val iosSupported = BrowserCatalog.supportedPresetsForPhone(iphone)
        assertTrue(iosSupported.all { it.platform == BrowserPlatform.IOS })
        assertTrue(iosSupported.any { it.id == "safari_ios" })
        assertFalse(iosSupported.any { it.id == "chrome_android" })

        val xiaomi = PhoneCatalog.findById("a15_xiaomi15p")!!
        val xiaomiSupported = BrowserCatalog.supportedPresetsForPhone(xiaomi)
        assertTrue(xiaomiSupported.all { it.platform == BrowserPlatform.ANDROID })
        assertTrue(xiaomiSupported.any { it.id == "mi_android" })

        val pixel = PhoneCatalog.findById("a15_pixel9pxl")!!
        val pixelSupported = BrowserCatalog.supportedPresetsForPhone(pixel)
        assertFalse(pixelSupported.any { it.id == "mi_android" })

        val kitkat = PhoneCatalog.findById("a44_s4")!!
        val kitkatSupported = BrowserCatalog.supportedPresetsForPhone(kitkat)
        assertTrue(kitkatSupported.any { it.id == "chrome_android" })
        assertFalse(kitkatSupported.any { it.id == "edge_android" })
        assertFalse(kitkatSupported.any { it.id == "brave_android" })
    }

    @Test
    fun `phoneProfileId isolates exact device specs without cross-profile mixing`() {
        val xiaomi15Pro = PhoneCatalog.findById("a15_xiaomi15p")!!
        val iphone17Air = PhoneCatalog.findById("ios26_17air")!!
        val chromePreset = BrowserCatalog.findById("chrome_android")!!
        val safariPreset = BrowserCatalog.findById("safari_ios")!!

        val xiaomiBuilt = BrowserCatalog.buildIdentityForPhoneAndPreset(xiaomi15Pro, chromePreset)
        val iphoneBuilt = BrowserCatalog.buildIdentityForPhoneAndPreset(iphone17Air, safariPreset)

        val xiaomiSpec = PrivacyFingerprintShield.parseUaProfile(
            xiaomiBuilt.userAgentString,
            1001L,
            xiaomiBuilt.profileLabel,
            xiaomi15Pro.id
        )
        val iphoneSpec = PrivacyFingerprintShield.parseUaProfile(
            iphoneBuilt.userAgentString,
            2002L,
            iphoneBuilt.profileLabel,
            iphone17Air.id
        )

        assertEquals(xiaomi15Pro.ramGb, xiaomiSpec.deviceMemory)
        assertEquals(xiaomi15Pro.romGb, xiaomiSpec.romGb)
        assertEquals(xiaomi15Pro.processorName, xiaomiSpec.processorName)
        assertEquals(xiaomi15Pro.batteryMah, xiaomiSpec.batteryMah)
        assertEquals(xiaomi15Pro.screenWidthPx, xiaomiSpec.screenWidthPx)
        assertEquals(xiaomi15Pro.screenHeightPx, xiaomiSpec.screenHeightPx)

        assertEquals(iphone17Air.ramGb, iphoneSpec.deviceMemory)
        assertEquals(iphone17Air.romGb, iphoneSpec.romGb)
        assertEquals(iphone17Air.processorName, iphoneSpec.processorName)
        assertEquals(iphone17Air.batteryMah, iphoneSpec.batteryMah)
        assertNotEquals(xiaomiSpec.gpuRenderer, iphoneSpec.gpuRenderer)
        assertNotEquals(xiaomiSpec.screenWidth, iphoneSpec.screenWidth)
    }

    private fun isValidLuhn(number: String): Boolean {
        if (number.length != 15 || !number.all { it.isDigit() }) return false
        var sum = 0
        for (i in 0 until 15) {
            var digit = number[i] - '0'
            if (i % 2 == 1) {
                digit *= 2
                if (digit > 9) digit -= 9
            }
            sum += digit
        }
        return sum % 10 == 0
    }

    @Test
    fun `two browsers on same phone profile have 100 percent distinct identities and valid luhn imei`() {
        val phone = PhoneCatalog.profiles.first { it.ramGb == 6 }
        val chromePreset = BrowserCatalog.findById("chrome_android")!!
        val built = BrowserCatalog.buildIdentityForPhoneAndPreset(phone, chromePreset)

        val specA = PrivacyFingerprintShield.parseUaProfile(
            built.userAgentString,
            identitySeed = 100001L,
            profileLabel = built.profileLabel,
            phoneProfileId = phone.id
        )
        val specB = PrivacyFingerprintShield.parseUaProfile(
            built.userAgentString,
            identitySeed = 999983L,
            profileLabel = built.profileLabel,
            phoneProfileId = phone.id
        )

        // Both preserve the exact real phone specs (e.g., 6GB RAM, ROM, CPU, screen, battery)
        assertEquals(6, specA.deviceMemory)
        assertEquals(6, specB.deviceMemory)
        assertEquals(phone.romGb, specA.romGb)
        assertEquals(phone.romGb, specB.romGb)
        assertEquals(phone.processorName, specA.processorName)
        assertEquals(phone.batteryMah, specA.batteryMah)

        // Realistic, Luhn-valid, and 100% distinct per browser
        assertTrue("IMEI A invalid Luhn: ${specA.imei}", isValidLuhn(specA.imei))
        assertTrue("IMEI B invalid Luhn: ${specB.imei}", isValidLuhn(specB.imei))
        assertNotEquals(specA.imei, specB.imei)
        assertNotEquals(specA.serialNumber, specB.serialNumber)
        assertNotEquals(specA.androidDeviceId, specB.androidDeviceId)
        assertNotEquals(specA.audioMicId, specB.audioMicId)
        assertNotEquals(specA.cameraId, specB.cameraId)
        assertNotEquals(specA.speakerId, specB.speakerId)
        assertNotEquals(specA.canvasPixelSeed, specB.canvasPixelSeed)
        assertNotEquals(specA.audioOffset, specB.audioOffset, 0.0)
        assertTrue(specA.rectNoiseX != specB.rectNoiseX || specA.rectNoiseY != specB.rectNoiseY)

        // Unique Bangladesh GPS coordinates per browser
        assertTrue("Lat A out of BD bounds: ${specA.geoLatitude}", specA.geoLatitude in 20.5..26.7)
        assertTrue("Lon A out of BD bounds: ${specA.geoLongitude}", specA.geoLongitude in 87.9..92.8)
        assertTrue("Lat B out of BD bounds: ${specB.geoLatitude}", specB.geoLatitude in 20.5..26.7)
        assertTrue("Lon B out of BD bounds: ${specB.geoLongitude}", specB.geoLongitude in 87.9..92.8)
        assertTrue(specA.geoLatitude != specB.geoLatitude || specA.geoLongitude != specB.geoLongitude)

        // Unique virtual mDNS WebRTC host per browser
        assertTrue(specA.webrtcMdnsHost.endsWith(".local"))
        assertTrue(specB.webrtcMdnsHost.endsWith(".local"))
        assertNotEquals(specA.webrtcMdnsHost, specB.webrtcMdnsHost)
    }

    @Test
    fun `document start script looks like a normal physical phone without blocker strings`() {
        val phone = PhoneCatalog.findById("a15_xiaomi15p")!!
        val chromePreset = BrowserCatalog.findById("chrome_android")!!
        val built = BrowserCatalog.buildIdentityForPhoneAndPreset(phone, chromePreset)
        val script = PrivacyFingerprintShield.buildDocumentStartScript(
            built.userAgentString,
            identitySeed = 424242L,
            profileLabel = built.profileLabel,
            phoneProfileId = phone.id
        )

        assertTrue(script.contains("'doNotTrack', () => null"))
        assertTrue(script.contains("geoPermState = 'prompt'"))
        assertTrue(script.contains("getCurrentPosition"))
        assertTrue(script.contains("watchPosition"))
        assertTrue(script.contains("Asia/Dhaka"))
        assertTrue(script.contains("buildVirtualSdp"))
        assertTrue(script.contains("perturbedAudioArrays"))
        assertFalse(script.contains("__blastPerturbed"))
        assertFalse(script.contains("Disabled by privacy shield"))
        assertFalse(script.contains("OperationError"))
        assertTrue(script.contains("devicemotion"))
        assertTrue(script.contains("deviceorientation"))
        assertTrue(script.contains("getBoundingClientRect"))
    }

    @Test
    fun `foreign ip geo override matches proxy country while bd or null keeps bangladesh gps`() {
        val phone = PhoneCatalog.findById("a15_xiaomi15p")!!
        val chromePreset = BrowserCatalog.findById("chrome_android")!!
        val built = BrowserCatalog.buildIdentityForPhoneAndPreset(phone, chromePreset)

        val foreignIp = PrivacyFingerprintShield.IpGeoOverride(
            countryCode = "DE",
            city = "Berlin",
            latitude = 52.52,
            longitude = 13.405
        )
        val foreignSpec = PrivacyFingerprintShield.parseUaProfile(
            built.userAgentString,
            identitySeed = 515151L,
            profileLabel = built.profileLabel,
            phoneProfileId = phone.id,
            ipGeo = foreignIp
        )
        assertTrue(foreignSpec.geoLatitude in 52.49..52.55)
        assertTrue(foreignSpec.geoLongitude in 13.38..13.43)
        assertEquals("DE • Berlin", foreignSpec.geoCityLabel)

        val bdIp = PrivacyFingerprintShield.IpGeoOverride(
            countryCode = "BD",
            city = "Dhaka",
            latitude = 23.81,
            longitude = 90.41
        )
        val bdSpec = PrivacyFingerprintShield.parseUaProfile(
            built.userAgentString,
            identitySeed = 515151L,
            profileLabel = built.profileLabel,
            phoneProfileId = phone.id,
            ipGeo = bdIp
        )
        assertTrue(bdSpec.geoLatitude in 20.5..26.7)
        assertTrue(bdSpec.geoLongitude in 87.9..92.8)
    }

    @Test
    fun `preferAndroidChromium auto-picks only standalone Chromium Android presets without wv`() {
        val standaloneCount = BrowserCatalog.standaloneAndroidChromiumPresets.size
        assertTrue(standaloneCount >= 10)
        val excludedWv = setOf("via_android", "ddg_android", "uc_android", "mi_android", "puffin_android")

        val picked = mutableListOf<String>()
        repeat(standaloneCount + 5) {
            val next = BrowserCatalog.pickNextDifferentPreset(
                activeBrowserAppIds = emptyList(),
                recentPresetIds = picked,
                preferAndroidChromium = true
            )
            assertEquals(BrowserPlatform.ANDROID, next.platform)
            assertNotEquals("Gecko", next.engineLabel)
            assertFalse("Unexpected wv preset ${next.id}", next.id in excludedWv)
            picked.add(next.id)
        }
    }

    @Test
    fun `document start script hardens iframes, enumerable descriptors, canvas clone, screen clamp, and Not-A-Brand version`() {
        val phone = PhoneCatalog.findById("a15_xiaomi15p")!!
        val chromePreset = BrowserCatalog.findById("chrome_android")!!
        val built = BrowserCatalog.buildIdentityForPhoneAndPreset(phone, chromePreset)
        val script = PrivacyFingerprintShield.buildDocumentStartScript(
            built.userAgentString,
            identitySeed = 616161L,
            profileLabel = built.profileLabel,
            phoneProfileId = phone.id
        )

        assertTrue(script.contains("applyShieldToWindow"))
        assertTrue(script.contains("HTMLIFrameElement"))
        assertTrue(script.contains("contentWindow"))
        assertTrue(script.contains("appendChild"))
        assertTrue(script.contains("enumerable: isEnum"))
        assertTrue(script.contains("createNoisyCanvasClone"))
        assertTrue(script.contains("getEffScreenW"))
        assertTrue(script.contains("getEffScreenH"))
        assertTrue(script.contains("{ brand: 'Not-A.Brand', version: '99.0.0.0' }"))
    }

    @Test
    fun `android device fidelity matches brand oem fonts, gpu family caps, soc codecs, and google tts`() {
        val s26u = PhoneCatalog.profiles.first { it.deviceName == "Samsung Galaxy S26 Ultra" }
        val xiaomi15p = PhoneCatalog.findById("a15_xiaomi15p")!!
        val pixel9pxl = PhoneCatalog.findById("a15_pixel9pxl")!!
        val kitkatS4 = PhoneCatalog.findById("a44_s4")!!
        val chromePreset = BrowserCatalog.findById("chrome_android")!!

        val s26Spec = PrivacyFingerprintShield.parseUaProfile(
            s26u.userAgent, 111L, "${s26u.osVersionLabel} • ${s26u.deviceName}", s26u.id
        )
        val xiaomiSpec = PrivacyFingerprintShield.parseUaProfile(
            xiaomi15p.userAgent, 222L, "${xiaomi15p.osVersionLabel} • ${xiaomi15p.deviceName}", xiaomi15p.id
        )
        val pixelSpec = PrivacyFingerprintShield.parseUaProfile(
            pixel9pxl.userAgent, 333L, "${pixel9pxl.osVersionLabel} • ${pixel9pxl.deviceName}", pixel9pxl.id
        )
        val s4Spec = PrivacyFingerprintShield.parseUaProfile(
            kitkatS4.userAgent, 444L, "${kitkatS4.osVersionLabel} • ${kitkatS4.deviceName}", kitkatS4.id
        )

        // OEM font isolation per brand
        assertEquals("SamsungOne", s26Spec.fidelity.fontProfile.primaryFontLabel)
        assertTrue("samsungone" in s26Spec.fidelity.fontProfile.allowedOemFonts)
        assertTrue("misans" in s26Spec.fidelity.fontProfile.foreignProbeFonts)
        assertTrue("google sans" in s26Spec.fidelity.fontProfile.foreignProbeFonts)

        assertEquals("MiSans", xiaomiSpec.fidelity.fontProfile.primaryFontLabel)
        assertTrue("misans" in xiaomiSpec.fidelity.fontProfile.allowedOemFonts)
        assertTrue("samsungone" in xiaomiSpec.fidelity.fontProfile.foreignProbeFonts)

        assertEquals("Google Sans", pixelSpec.fidelity.fontProfile.primaryFontLabel)
        assertTrue("google sans" in pixelSpec.fidelity.fontProfile.allowedOemFonts)
        assertTrue("samsungone" in pixelSpec.fidelity.fontProfile.foreignProbeFonts)

        // GPU hardware family WebGL differences (Adreno 830 vs Mali-G715 vs Adreno 320)
        assertEquals(31, s26Spec.fidelity.webGlProfile.maxVaryingVectors)
        assertEquals(16384, s26Spec.fidelity.webGlProfile.maxTextureSize)
        assertEquals(15, pixelSpec.fidelity.webGlProfile.maxVaryingVectors)
        assertEquals(4096, s4Spec.fidelity.webGlProfile.maxTextureSize)
        assertFalse(s26Spec.fidelity.webGlProfile.allowDesktopS3tc)

        // SoC & Android-version codec differences
        assertTrue(s26Spec.fidelity.codecProfile.supportsAv1Hw)
        assertFalse(s26Spec.fidelity.codecProfile.supportsDolbyVision)
        assertTrue(xiaomiSpec.fidelity.codecProfile.supportsAv1Hw)
        assertTrue(xiaomiSpec.fidelity.codecProfile.supportsDolbyVision)
        assertFalse(s4Spec.fidelity.codecProfile.supportsAv1Hw)
        assertFalse(s4Spec.fidelity.codecProfile.supportsHevc)

        // Script includes OEM font hooks, WebGL caps, codecs, formFactors, and Chrome Google TTS voices
        val s26Built = BrowserCatalog.buildIdentityForPhoneAndPreset(s26u, chromePreset)
        val script = PrivacyFingerprintShield.buildDocumentStartScript(
            s26Built.userAgentString,
            identitySeed = 111L,
            profileLabel = s26Built.profileLabel,
            phoneProfileId = s26u.id
        )
        assertTrue(script.contains("allowedOemFonts"))
        assertTrue(script.contains("samsungone"))
        assertTrue(script.contains("getShaderPrecisionFormat"))
        assertTrue(script.contains("mediaCapabilities"))
        assertTrue(script.contains("Google US English"))
        assertFalse(script.contains("urn:moz-tts"))
        assertTrue(script.contains("formFactors: ['Mobile']"))
        assertTrue(script.contains("pdfViewerEnabled"))
        assertTrue(script.contains("isExtended"))
    }

    @Test
    fun `advanced shield isolates web workers, syncs full intl locale with ip geo, and emits synthetic motion`() {
        val s26u = PhoneCatalog.profiles.first { it.deviceName == "Samsung Galaxy S26 Ultra" }
        val chromePreset = BrowserCatalog.findById("chrome_android")!!
        val viaPreset = BrowserCatalog.findById("via_android")!!
        val builtChrome = BrowserCatalog.buildIdentityForPhoneAndPreset(s26u, chromePreset)
        val builtVia = BrowserCatalog.buildIdentityForPhoneAndPreset(s26u, viaPreset)

        val gbIp = PrivacyFingerprintShield.IpGeoOverride(
            countryCode = "GB",
            city = "London",
            latitude = 51.5074,
            longitude = -0.1278
        )
        val chromeScript = PrivacyFingerprintShield.buildDocumentStartScript(
            builtChrome.userAgentString,
            identitySeed = 888999L,
            timezoneId = "Europe/London",
            profileLabel = builtChrome.profileLabel,
            phoneProfileId = s26u.id,
            ipGeo = gbIp
        )

        // Worker & OffscreenCanvas shielding
        assertTrue(chromeScript.contains("workerShieldPreamble"))
        assertTrue(chromeScript.contains("convertToBlob"))
        assertTrue(chromeScript.contains("__blastWorkerShielded"))
        // Full Intl + IP country locale sync
        assertTrue(chromeScript.contains("'en-GB'"))
        assertTrue(chromeScript.contains("RelativeTimeFormat"))
        assertTrue(chromeScript.contains("NumberFormat"))
        // Handheld motion jitter + performance.memory + standalone Chromium window.chrome
        assertTrue(chromeScript.contains("emitSyntheticMotionAndOrientation"))
        assertTrue(chromeScript.contains("accelerationIncludingGravity"))
        assertTrue(chromeScript.contains("jsHeapSizeLimit"))
        assertTrue(chromeScript.contains("loadTimes"))
        assertTrue(chromeScript.contains("4294705152"))

        // wv preset should NOT synthesize window.chrome
        val viaScript = PrivacyFingerprintShield.buildDocumentStartScript(
            builtVia.userAgentString,
            identitySeed = 888999L,
            profileLabel = builtVia.profileLabel,
            phoneProfileId = s26u.id
        )
        assertTrue(viaScript.contains("if (false)"))
    }

    @Test
    fun `tunnel subnet diversity, datacenter filter, live battery drain, and quantized rtt work properly`() {
        assertEquals("192.168.10", FreeTunnelManager.subnet24("192.168.10.45"))
        assertEquals("", FreeTunnelManager.subnet24("not-an-ip"))
        assertTrue(FreeTunnelManager.isDatacenterIspOrOrg("Hetzner Online GmbH"))
        assertTrue(FreeTunnelManager.isDatacenterIspOrOrg("AS14061 DigitalOcean, LLC"))
        assertFalse(FreeTunnelManager.isDatacenterIspOrOrg("Grameenphone Ltd."))
        assertFalse(FreeTunnelManager.isDatacenterIspOrOrg("Comcast Cable Communications"))

        val s26u = PhoneCatalog.profiles.first { it.deviceName == "Samsung Galaxy S26 Ultra" }
        val chromePreset = BrowserCatalog.findById("chrome_android")!!
        val built = BrowserCatalog.buildIdentityForPhoneAndPreset(s26u, chromePreset)
        val script = PrivacyFingerprintShield.buildDocumentStartScript(
            built.userAgentString,
            identitySeed = 123456L,
            profileLabel = built.profileLabel,
            phoneProfileId = s26u.id
        )
        assertTrue(script.contains("getLiveBatteryLevel"))
        assertTrue(script.contains("liveConn"))
        assertTrue(script.contains("visualViewport"))
    }

    @Test
    fun `deep anti-detect covers webgpu, audio copyFromChannel, time domain, client rects, text metrics, encodingInfo, and resolution matchMedia`() {
        val s26u = PhoneCatalog.profiles.first { it.deviceName == "Samsung Galaxy S26 Ultra" }
        val chromePreset = BrowserCatalog.findById("chrome_android")!!
        val built = BrowserCatalog.buildIdentityForPhoneAndPreset(s26u, chromePreset)
        val script = PrivacyFingerprintShield.buildDocumentStartScript(
            built.userAgentString,
            identitySeed = 555777L,
            profileLabel = built.profileLabel,
            phoneProfileId = s26u.id
        )

        // Audio & MediaCapabilities encoding
        assertTrue(script.contains("copyFromChannel"))
        assertTrue(script.contains("getFloatTimeDomainData"))
        assertTrue(script.contains("encodingInfo"))

        // DOM rects, TextMetrics bounding box, and CSS resolution matchMedia
        assertTrue(script.contains("getClientRects"))
        assertTrue(script.contains("actualBoundingBoxRight"))
        assertTrue(script.contains("dppx"))

        // WebGPU adapter hardware masking & installed related apps isolation
        assertTrue(script.contains("requestAdapter"))
        assertTrue(script.contains("getInstalledRelatedApps"))
    }

    @Test
    fun `full anti-detect layer locks down webgl clone, compound matchMedia, webrtc codecs, shared worker, intl number, audio byte analysers, legacy armv7l, and accept-language`() {
        val s26u = PhoneCatalog.profiles.first { it.deviceName == "Samsung Galaxy S26 Ultra" }
        val chromePreset = BrowserCatalog.findById("chrome_android")!!
        val built = BrowserCatalog.buildIdentityForPhoneAndPreset(s26u, chromePreset)
        val gbIp = PrivacyFingerprintShield.IpGeoOverride(
            countryCode = "GB",
            city = "London",
            latitude = 51.5074,
            longitude = -0.1278
        )
        val script = PrivacyFingerprintShield.buildDocumentStartScript(
            built.userAgentString,
            identitySeed = 918273L,
            timezoneId = "Europe/London",
            profileLabel = built.profileLabel,
            phoneProfileId = s26u.id,
            ipGeo = gbIp
        )

        // WebGL toDataURL/toBlob pixel readback fallback
        assertTrue(script.contains("gl.readPixels"))
        // Unified compound CSS matchMedia engine
        assertTrue(script.contains("evalSingleFeature"))
        assertTrue(script.contains("color-gamut"))
        // WebRTC codec capability filtering
        assertTrue(script.contains("RTCRtpSender"))
        assertTrue(script.contains("RTCRtpReceiver"))
        // SharedWorker blob/data shielding & performance.now coarsening
        assertTrue(script.contains("SharedWorker"))
        assertTrue(script.contains("origPerfNow"))
        // Intl DisplayNames/Segmenter/DurationFormat + Number.prototype.toLocaleString + empty-array guard
        assertTrue(script.contains("DisplayNames"))
        assertTrue(script.contains("DurationFormat"))
        assertTrue(script.contains("Number.prototype.toLocaleString"))
        // AudioDestinationNode maxChannelCount + byte analysers
        assertTrue(script.contains("maxChannelCount"))
        assertTrue(script.contains("getByteFrequencyData"))
        assertTrue(script.contains("getByteTimeDomainData"))
        // WebGL2 uniform/buffer & INT shader precision + computedStyle font probe + WebGL2 version + viewport matchMedia + frozen chrome nav time
        assertTrue(script.contains("highIntMin"))
        assertTrue(script.contains("0x8A2F"))
        assertTrue(script.contains("getComputedStyle"))
        assertTrue(script.contains("WebGL 2.0 (OpenGL ES 3.0 Chromium)"))
        assertTrue(script.contains("viewW === px"))
        assertTrue(script.contains("chromeNavStartMs"))
        // .name native masking, mobile outerWidth sync, anti-tamper traps, leak-free voices, native sensor events
        assertTrue(script.contains("Object.defineProperty(fn, 'name'"))
        assertTrue(script.contains("getEffOuterW"))
        assertTrue(script.contains("!hasVariation"))
        assertTrue(script.contains("String(text).length > 0"))
        assertTrue(script.contains("Number.isInteger(rect.width)"))
        assertTrue(!script.contains("bn-bd-x-bnx-local"))
        assertTrue(script.contains("if (arr[i] !== 0)"))
        assertTrue(script.contains("new win.DeviceOrientationEvent"))
        assertTrue(script.contains("new win.DeviceMotionEvent"))
        // Accept-Language HTTP header synchronization
        assertEquals("en-GB,en;q=0.9", com.example.browser.AdvancedAntiDetectShield.buildAcceptLanguageHeader(gbIp))
        assertEquals("en-US,en;q=0.9", com.example.browser.AdvancedAntiDetectShield.buildAcceptLanguageHeader(null))

        // Live host WebView Chromium version synchronization
        val syncedAndroid = BrowserCatalog.syncModernChromiumVersion(built.userAgentString, "136.0.7103.48")
        assertTrue(syncedAndroid.contains("Chrome/136.0.7103.48"))
        val firefoxPreset = BrowserCatalog.findById("firefox_android")!!
        val fxBuilt = BrowserCatalog.buildIdentityForPhoneAndPreset(s26u, firefoxPreset)
        assertEquals(fxBuilt.userAgentString, BrowserCatalog.syncModernChromiumVersion(fxBuilt.userAgentString, "136.0.7103.48"))

        // Legacy 32-bit ARM Android <= 6 (Galaxy S4 KitKat)
        val s4 = PhoneCatalog.findById("a44_s4")!!
        val s4Built = BrowserCatalog.buildIdentityForPhoneAndPreset(s4, chromePreset)
        val s4Spec = PrivacyFingerprintShield.parseUaProfile(
            s4Built.userAgentString,
            identitySeed = 334455L,
            profileLabel = s4Built.profileLabel,
            phoneProfileId = s4.id
        )
        assertEquals("Linux armv7l", s4Spec.jsPlatform)
        assertEquals(32, s4Spec.bitness)
    }

    @Test
    fun `utls engine maps device profiles accurately and encodes upstream credentials`() {
        val s26u = PhoneCatalog.profiles.first { it.deviceName == "Samsung Galaxy S26 Ultra" }
        val iphone = PhoneCatalog.findById("ios184_16pm")!!
        val chromePreset = BrowserCatalog.findById("chrome_android")!!
        val firefoxPreset = BrowserCatalog.findById("firefox_android")!!
        val edgePreset = BrowserCatalog.findById("edge_android")!!
        val safariPreset = BrowserCatalog.findById("safari_ios")!!

        val chromeBuilt = BrowserCatalog.buildIdentityForPhoneAndPreset(s26u, chromePreset)
        val firefoxBuilt = BrowserCatalog.buildIdentityForPhoneAndPreset(s26u, firefoxPreset)
        val edgeBuilt = BrowserCatalog.buildIdentityForPhoneAndPreset(s26u, edgePreset)
        val safariBuilt = BrowserCatalog.buildIdentityForPhoneAndPreset(iphone, safariPreset)

        assertEquals("chrome", com.example.browser.UtlsEngineManager.mapProfileKey(chromeBuilt.userAgentString, chromeBuilt.profileLabel, s26u.id))
        assertEquals("firefox", com.example.browser.UtlsEngineManager.mapProfileKey(firefoxBuilt.userAgentString, firefoxBuilt.profileLabel, s26u.id))
        assertEquals("edge", com.example.browser.UtlsEngineManager.mapProfileKey(edgeBuilt.userAgentString, edgeBuilt.profileLabel, s26u.id))
        assertEquals("safari", com.example.browser.UtlsEngineManager.mapProfileKey(safariBuilt.userAgentString, safariBuilt.profileLabel, iphone.id))

        assertEquals(
            "http://127.0.0.1:8080",
            com.example.browser.UtlsEngineManager.buildUpstreamProxyUrl("127.0.0.1", 8080)
        )
        assertEquals(
            "http://user%401:p%3Ass%2Fword@10.0.0.5:3128",
            com.example.browser.UtlsEngineManager.buildUpstreamProxyUrl("10.0.0.5", 3128, "user@1", "p:ss/word")
        )
        assertEquals("", com.example.browser.UtlsEngineManager.buildUpstreamProxyUrl("", 8080))
    }
}
