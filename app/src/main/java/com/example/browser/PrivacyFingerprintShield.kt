package com.example.browser

import androidx.webkit.UserAgentMetadata
import java.util.Date
import java.util.Locale
import java.util.Random
import java.util.TimeZone
import kotlin.math.abs

object PrivacyFingerprintShield {

    const val MASKED_DEFAULT_UA =
        "Mozilla/5.0 (Linux; Android 15; SM-S938B Build/AP3A.240905.015.A2) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.6998.135 Mobile Safari/537.36"

    data class ScreenPreset(
        val width: Int,
        val height: Int,
        val dpr: Double
    )

    data class GpuPreset(
        val vendor: String,
        val renderer: String,
        val shortName: String
    )

    data class ParsedUaSpec(
        val ua: String,
        val platform: String,
        val platformVersion: String,
        val model: String,
        val isMobile: Boolean,
        val chromeFullVersion: String,
        val chromeMajorVersion: String,
        val architecture: String,
        val bitness: Int,
        val jsPlatform: String,
        val jsVendor: String,
        val hardwareConcurrency: Int,
        val deviceMemory: Int,
        val romGb: Int = 256,
        val processorName: String = "",
        val batteryMah: Int = 5000,
        val maxTouchPoints: Int,
        val gpuVendor: String,
        val gpuRenderer: String,
        val gpuShortName: String,
        val screenWidth: Int,
        val screenHeight: Int,
        val screenWidthPx: Int = 1080,
        val screenHeightPx: Int = 2400,
        val devicePixelRatio: Double,
        val batteryLevel: Double,
        val batteryCharging: Boolean,
        val batteryTimeSec: Int,
        val netDownlinkMbps: Double,
        val netRttMs: Int,
        val audioMicId: String,
        val cameraId: String,
        val speakerId: String,
        val mediaGroupId: String,
        val canvasDelta: Int,
        val canvasDeltaR: Int = canvasDelta,
        val canvasDeltaG: Int = canvasDelta,
        val canvasDeltaB: Int = canvasDelta,
        val canvasPixelSeed: Int = canvasDelta * 7919,
        val audioNoiseSign: Int,
        val audioOffset: Double = 0.0000001 * canvasDelta * audioNoiseSign,
        val rectNoiseX: Double = 0.000013,
        val rectNoiseY: Double = -0.000019,
        val imei: String = "",
        val serialNumber: String = "",
        val androidDeviceId: String = "",
        val geoCityLabel: String = "Dhaka • Gulshan",
        val geoLatitude: Double = 23.7925,
        val geoLongitude: Double = 90.4078,
        val geoAccuracyMeters: Double = 18.4,
        val geoAltitudeMeters: Double = 14.2,
        val webrtcMdnsHost: String = "",
        val isFirefox: Boolean = false,
        val browserBrandName: String = "Google Chrome",
        val browserMajorVersion: String = chromeMajorVersion,
        val browserFullVersion: String = chromeFullVersion,
        val jsDeviceMemory: Int = quantizeDeviceMemory(deviceMemory),
        val cpuPerformanceTier: Int = 2,
        val fidelity: AndroidDeviceFidelity.DeviceFidelityProfile = AndroidDeviceFidelity.resolveFidelity(
            profile = null,
            ua = ua,
            platform = platform,
            gpuShortName = gpuShortName,
            processorName = processorName
        )
    )

    private fun quantizeDeviceMemory(ramGb: Int): Int = when {
        ramGb >= 8 -> 8
        ramGb >= 4 -> 4
        ramGb >= 2 -> 2
        else -> 1
    }

    private fun computeAndroidCpuPerfTier(ramGb: Int, majorVer: Int, gpuShortName: String): Int {
        val g = gpuShortName.lowercase()
        return when {
            g.contains("adreno 8") || g.contains("adreno 750") || g.contains("adreno 740") ||
                g.contains("xclipse 940") || g.contains("g925") || g.contains("g720") ||
                g.contains("g715") || ramGb >= 12 -> 4
            g.contains("adreno 7") || g.contains("adreno 660") || g.contains("adreno 650") ||
                g.contains("g710") || g.contains("g78") || (ramGb >= 6 && majorVer >= 13) -> 3
            ramGb <= 3 || majorVer <= 8 || g.contains("adreno 3") || g.contains("adreno 4") -> 1
            else -> 2
        }
    }

    fun computeEffectiveInnerHeight(spec: ParsedUaSpec, identitySeed: Long): Int {
        val isAppleSafari = spec.platform == "iOS" || (spec.platform == "macOS" && spec.jsVendor.contains("Apple"))
        if (!spec.isMobile) {
            val offset = (abs(identitySeed % 7L)).toInt()
            return (spec.screenHeight * 0.90).toInt() - offset
        }
        val ratio = when {
            isAppleSafari -> 0.842
            spec.browserBrandName == "Samsung Internet" -> 0.856
            spec.isFirefox -> 0.868
            spec.browserBrandName in setOf("Opera", "Opera GX", "Vivaldi", "Microsoft Edge") -> 0.862
            else -> 0.882
        }
        val jitter = (abs(identitySeed % 7L) - 3L).toInt()
        return (kotlin.math.round(spec.screenHeight * ratio).toInt() + jitter)
            .coerceIn((spec.screenHeight * 0.78).toInt(), (spec.screenHeight - 48).coerceAtLeast(100))
    }

    data class GeoPreset(
        val cityLabel: String,
        val lat: Double,
        val lon: Double
    )

    data class IpGeoOverride(
        val countryCode: String = "",
        val city: String = "",
        val latitude: Double? = null,
        val longitude: Double? = null
    ) {
        val isForeign: Boolean
            get() = countryCode.isNotBlank() &&
                !countryCode.equals("BD", ignoreCase = true)

        val isForeignWithCoords: Boolean
            get() = isForeign &&
                latitude != null &&
                longitude != null
    }

    private fun foreignCountryFallbackCoords(countryCode: String): Pair<Double, Double>? =
        when (countryCode.trim().uppercase(Locale.US)) {
            "US" -> 40.7128 to -74.0060
            "GB", "UK" -> 51.5074 to -0.1278
            "NL" -> 52.3676 to 4.9041
            "MX" -> 19.4326 to -99.1332
            "DE" -> 50.1109 to 8.6821
            "FR" -> 48.8566 to 2.3522
            "ES" -> 40.4168 to -3.7038
            "IT" -> 41.9028 to 12.4964
            "PT" -> 38.7223 to -9.1393
            "BR" -> -23.5505 to -46.6333
            "CA" -> 43.6532 to -79.3832
            "AU" -> -33.8688 to 151.2093
            "SG" -> 1.3521 to 103.8198
            "JP" -> 35.6762 to 139.6503
            "KR" -> 37.5665 to 126.9780
            "IN" -> 19.0760 to 72.8777
            "TH" -> 13.7563 to 100.5018
            "ID" -> -6.2088 to 106.8456
            "VN" -> 10.8231 to 106.6297
            "PH" -> 14.5995 to 120.9842
            "MY" -> 3.1390 to 101.6869
            "AE" -> 25.2048 to 55.2708
            "SA" -> 24.7136 to 46.6753
            "TR" -> 41.0082 to 28.9784
            "PL" -> 52.2297 to 21.0122
            "SE" -> 59.3293 to 18.0686
            "NO" -> 59.9139 to 10.7522
            "DK" -> 55.6761 to 12.5683
            "FI" -> 60.1699 to 24.9384
            "CH" -> 47.3769 to 8.5417
            "AT" -> 48.2082 to 16.3738
            "BE" -> 50.8503 to 4.3517
            "IE" -> 53.3498 to -6.2603
            "NZ" -> -36.8509 to 174.7645
            "RU" -> 55.7558 to 37.6173
            "UA" -> 50.4501 to 30.5234
            "AR" -> -34.6037 to -58.3816
            "CO" -> 4.7110 to -74.0721
            "CL" -> -33.4489 to -70.6693
            "PE" -> -12.0464 to -77.0428
            "ZA" -> -26.2041 to 28.0473
            "NG" -> 6.5244 to 3.3792
            "KE" -> -1.2921 to 36.8219
            "HK" -> 22.3193 to 114.1694
            "TW" -> 25.0330 to 121.5654
            else -> null
        }

    private val bangladeshGeoPresets = listOf(
        GeoPreset("Dhaka • Gulshan", 23.7925, 90.4078),
        GeoPreset("Dhaka • Dhanmondi", 23.7461, 90.3742),
        GeoPreset("Dhaka • Uttara", 23.8759, 90.3795),
        GeoPreset("Dhaka • Mirpur", 23.8223, 90.3654),
        GeoPreset("Dhaka • Banani", 23.7937, 90.4066),
        GeoPreset("Dhaka • Motijheel", 23.7330, 90.4172),
        GeoPreset("Dhaka • Mohammadpur", 23.7662, 90.3589),
        GeoPreset("Dhaka • Badda", 23.7805, 90.4267),
        GeoPreset("Chattogram • Agrabad", 22.3249, 91.8123),
        GeoPreset("Chattogram • Nasirabad", 22.3612, 91.8214),
        GeoPreset("Chattogram • Halishahar", 22.3372, 91.7845),
        GeoPreset("Sylhet • Zindabazar", 24.8949, 91.8687),
        GeoPreset("Sylhet • Amberkhana", 24.9045, 91.8698),
        GeoPreset("Rajshahi • Shaheb Bazar", 24.3636, 88.6241),
        GeoPreset("Khulna • Shib Bari", 22.8200, 89.5500),
        GeoPreset("Barishal • Sadar", 22.7010, 90.3535),
        GeoPreset("Rangpur • Jahaj Company", 25.7439, 89.2752),
        GeoPreset("Mymensingh • Town Hall", 24.7471, 90.4203),
        GeoPreset("Cumilla • Kandirpar", 23.4607, 91.1809),
        GeoPreset("Narayanganj • Chashara", 23.6238, 90.5000),
        GeoPreset("Gazipur • Joydebpur", 23.9999, 90.4203),
        GeoPreset("Cox's Bazar • Kolatoli", 21.4172, 91.9810),
        GeoPreset("Bogura • Satmatha", 24.8481, 89.3730),
        GeoPreset("Savar • Hemayetpur", 23.7963, 90.2712)
    )

    private val androidGpus = listOf(
        GpuPreset("Qualcomm", "Adreno (TM) 830", "Adreno 830"),
        GpuPreset("Qualcomm", "Adreno (TM) 750", "Adreno 750"),
        GpuPreset("Qualcomm", "Adreno (TM) 740", "Adreno 740"),
        GpuPreset("Qualcomm", "Adreno (TM) 735", "Adreno 735"),
        GpuPreset("Qualcomm", "Adreno (TM) 730", "Adreno 730"),
        GpuPreset("Qualcomm", "Adreno (TM) 710", "Adreno 710"),
        GpuPreset("Qualcomm", "Adreno (TM) 650", "Adreno 650"),
        GpuPreset("Qualcomm", "Adreno (TM) 642L", "Adreno 642L"),
        GpuPreset("Qualcomm", "Adreno (TM) 619", "Adreno 619"),
        GpuPreset("ARM", "Mali-G720-Immortalis MC12", "Mali-G720"),
        GpuPreset("ARM", "Mali-G715-Immortalis MC11", "Mali-G715"),
        GpuPreset("ARM", "Mali-G710 MC10", "Mali-G710"),
        GpuPreset("ARM", "Mali-G615 MC6", "Mali-G615"),
        GpuPreset("ARM", "Mali-G78 MP14", "Mali-G78"),
        GpuPreset("Samsung", "Samsung Xclipse 940", "Xclipse 940")
    )

    private val mobileScreens = listOf(
        ScreenPreset(360, 800, 3.0),
        ScreenPreset(384, 854, 2.8125),
        ScreenPreset(390, 844, 3.0),
        ScreenPreset(393, 873, 2.75),
        ScreenPreset(412, 915, 2.625),
        ScreenPreset(412, 892, 3.5),
        ScreenPreset(430, 932, 3.0),
        ScreenPreset(375, 812, 3.0),
        ScreenPreset(402, 874, 3.0)
    )

    private val windowsGpus = listOf(
        GpuPreset("Google Inc. (NVIDIA)", "ANGLE (NVIDIA, NVIDIA GeForce RTX 4060 Direct3D11 vs_5_0 ps_5_0, D3D11)", "RTX 4060"),
        GpuPreset("Google Inc. (Intel)", "ANGLE (Intel, Intel(R) Iris(R) Xe Graphics Direct3D11 vs_5_0 ps_5_0, D3D11)", "Iris Xe"),
        GpuPreset("Google Inc. (AMD)", "ANGLE (AMD, AMD Radeon RX 6700 XT Direct3D11 vs_5_0 ps_5_0, D3D11)", "RX 6700 XT")
    )

    private val macGpus = listOf(
        GpuPreset("Apple Inc.", "Apple M3", "Apple M3"),
        GpuPreset("Apple Inc.", "Apple M2", "Apple M2"),
        GpuPreset("Apple Inc.", "Apple M4", "Apple M4")
    )

    private fun seededHexId(rng: Random, length: Int = 64): String {
        val sb = StringBuilder(length)
        val hex = "0123456789abcdef"
        repeat(length) { sb.append(hex[rng.nextInt(16)]) }
        return sb.toString()
    }

    private fun seededAlphaNumSerial(rng: Random, prefix: String, totalLength: Int = 11): String {
        val chars = "0123456789ABCDEFGHJKLMNPQRSTUVWXYZ"
        val sb = StringBuilder(totalLength)
        sb.append(prefix)
        while (sb.length < totalLength) {
            sb.append(chars[rng.nextInt(chars.length)])
        }
        return sb.toString().take(totalLength)
    }

    private fun generateRealisticLuhnImei(
        rng: Random,
        brand: com.example.data.model.PhoneBrand?,
        isIos: Boolean
    ): String {
        val tac = when {
            isIos || brand == com.example.data.model.PhoneBrand.APPLE ->
                listOf("35391510", "35674111", "35881213", "35449215", "35298817")[rng.nextInt(5)]
            brand == com.example.data.model.PhoneBrand.SAMSUNG ->
                listOf("35792411", "35416812", "35893214", "35231915", "35610413")[rng.nextInt(5)]
            brand == com.example.data.model.PhoneBrand.GOOGLE_PIXEL ->
                listOf("35847631", "35601928", "35348112", "35912240")[rng.nextInt(4)]
            brand == com.example.data.model.PhoneBrand.XIAOMI ->
                listOf("86921405", "86487306", "86752104", "86319807")[rng.nextInt(4)]
            brand == com.example.data.model.PhoneBrand.ONEPLUS ->
                listOf("86419205", "86831006", "86592407")[rng.nextInt(3)]
            brand == com.example.data.model.PhoneBrand.OPPO ||
                brand == com.example.data.model.PhoneBrand.VIVO ||
                brand == com.example.data.model.PhoneBrand.REALME ->
                listOf("86712305", "86944506", "86288107")[rng.nextInt(3)]
            brand == com.example.data.model.PhoneBrand.MOTOROLA ->
                listOf("35584911", "35271412", "35963210")[rng.nextInt(3)]
            else ->
                listOf("35482911", "86512006", "35741913", "86394105")[rng.nextInt(4)]
        }
        val body = StringBuilder(14).append(tac)
        repeat(6) { body.append(rng.nextInt(10)) }
        var sum = 0
        for (i in 0 until 14) {
            var digit = body[i] - '0'
            if (i % 2 == 1) {
                digit *= 2
                if (digit > 9) digit -= 9
            }
            sum += digit
        }
        val checkDigit = (10 - (sum % 10)) % 10
        return body.append(checkDigit).toString()
    }

    fun parseUaProfile(
        ua: String,
        identitySeed: Long = 101L,
        profileLabel: String = "",
        phoneProfileId: String = "",
        ipGeo: IpGeoOverride? = null
    ): ParsedUaSpec {
        val safeUa = ua.ifBlank { MASKED_DEFAULT_UA }
        val lower = safeUa.lowercase()
        val combinedSeed = identitySeed xor (safeUa.hashCode().toLong() shl 16) xor phoneProfileId.hashCode().toLong()
        val rng = Random(combinedSeed)
        val isUaExplicitlyDesktop = lower.contains("windows nt") ||
            (lower.contains("macintosh") && !lower.contains("iphone") && !lower.contains("ipad")) ||
            (lower.contains("x11;") && lower.contains("linux") && !lower.contains("android"))
        val rawMatchedProfile = PhoneCatalog.findMatchingProfile(safeUa, profileLabel, phoneProfileId)
        val matchedProfile = if (isUaExplicitlyDesktop && rawMatchedProfile?.osFamily?.isDesktop == false) {
            null
        } else {
            rawMatchedProfile
        }

        val chromeMatch = Regex("Chrome/([0-9]+\\.[0-9]+\\.[0-9]+\\.[0-9]+)").find(safeUa)
        val chromeFull = chromeMatch?.groupValues?.getOrNull(1) ?: "134.0.6998.135"
        val chromeMajor = chromeFull.substringBefore('.')

        val batteryLevel = ((22 + rng.nextInt(74)) / 100.0)
        val batteryCharging = rng.nextInt(10) < 3
        val baseMah = matchedProfile?.batteryMah ?: 5000
        val mahFactor = (baseMah / 4500.0).coerceIn(0.45, 1.8)
        val batteryTimeSec = if (batteryCharging) {
            (((1.0 - batteryLevel) * 4800.0 * mahFactor).toInt() + rng.nextInt(900)).coerceAtLeast(300)
        } else {
            ((batteryLevel * 32000.0 * mahFactor).toInt() + rng.nextInt(2400)).coerceAtLeast(1800)
        }
        val netDownlink = 3.8 + rng.nextInt(380) / 10.0
        val netRtt = 35 + rng.nextInt(22) * 5
        val micId = seededHexId(rng)
        val camId = seededHexId(rng)
        val spkId = seededHexId(rng)
        val grpId = seededHexId(rng)
        val canvasPixelSeed = abs(rng.nextInt()).coerceAtLeast(1)
        val canvasDeltaR = (canvasPixelSeed % 17) + 1
        val canvasDeltaG = ((canvasPixelSeed / 17) % 17) + 1
        val canvasDeltaB = ((canvasPixelSeed / 289) % 17) + 1
        val canvasDelta = canvasDeltaR
        val audioNoiseSign = if (rng.nextBoolean()) 1 else -1
        val audioOffset = (11 + abs(rng.nextInt() % 887)) * 0.0000000037 * audioNoiseSign
        val rectNoiseX = (if (rng.nextBoolean()) 1 else -1) * (11 + abs(rng.nextInt() % 89)) * 0.000001
        val rectNoiseY = (if (rng.nextBoolean()) 1 else -1) * (11 + abs(rng.nextInt() % 89)) * 0.000001
        val isIosTarget = lower.contains("iphone") || lower.contains("ipad") || matchedProfile?.osFamily?.isIos == true
        val imei = generateRealisticLuhnImei(rng, matchedProfile?.brand, isIosTarget)
        val serialPrefix = when {
            isIosTarget -> listOf("F2L", "C8Q", "G6T", "DNP")[rng.nextInt(4)]
            matchedProfile?.brand == com.example.data.model.PhoneBrand.SAMSUNG -> listOf("R58", "R5C", "RF8")[rng.nextInt(3)]
            matchedProfile?.brand == com.example.data.model.PhoneBrand.GOOGLE_PIXEL -> listOf("391", "421", "2A1")[rng.nextInt(3)]
            else -> listOf("89A", "74X", "91K", "52M")[rng.nextInt(4)]
        }
        val serialNumber = seededAlphaNumSerial(rng, serialPrefix, if (isIosTarget) 12 else 11)
        val androidDeviceId = if (isIosTarget) {
            "${seededHexId(rng, 8)}-${seededHexId(rng, 4)}-4${seededHexId(rng, 3)}-8${seededHexId(rng, 3)}-${seededHexId(rng, 12)}".uppercase()
        } else {
            seededHexId(rng, 16)
        }
        val baseGeo = bangladeshGeoPresets[rng.nextInt(bangladeshGeoPresets.size)]
        val fallbackCoords = if (ipGeo != null && ipGeo.isForeign && !ipGeo.isForeignWithCoords) {
            foreignCountryFallbackCoords(ipGeo.countryCode)
        } else {
            null
        }
        val hasForeignLocation = ipGeo != null && ipGeo.isForeign
        val latAnchor = when {
            ipGeo != null && ipGeo.isForeignWithCoords -> ipGeo.latitude!!
            fallbackCoords != null -> fallbackCoords.first
            else -> baseGeo.lat
        }
        val lonAnchor = when {
            ipGeo != null && ipGeo.isForeignWithCoords -> ipGeo.longitude!!
            fallbackCoords != null -> fallbackCoords.second
            else -> baseGeo.lon
        }
        val resolvedGeoLabel = if (hasForeignLocation) {
            val cc = ipGeo!!.countryCode.uppercase(Locale.US)
            if (ipGeo.city.isNotBlank()) "$cc • ${ipGeo.city}" else cc
        } else {
            baseGeo.cityLabel
        }
        val latJitter = (rng.nextDouble() - 0.5) * 0.036
        val lonJitter = (rng.nextDouble() - 0.5) * 0.036
        val geoLat = kotlin.math.round((latAnchor + latJitter) * 1_000_000.0) / 1_000_000.0
        val geoLon = kotlin.math.round((lonAnchor + lonJitter) * 1_000_000.0) / 1_000_000.0
        val geoAccuracy = kotlin.math.round((11.5 + rng.nextDouble() * 33.0) * 10.0) / 10.0
        val geoAltitude = kotlin.math.round((6.0 + rng.nextDouble() * 28.0) * 10.0) / 10.0
        val webrtcMdnsHost = "${seededHexId(rng, 8)}-${seededHexId(rng, 4)}-4${seededHexId(rng, 3)}-9${seededHexId(rng, 3)}-${seededHexId(rng, 12)}.local"
        val isGeckoFirefox = (lower.contains("firefox/") || lower.contains("fxios/")) &&
            lower.contains("gecko/") && !lower.contains("like gecko")
        val firefoxVer = Regex("(?:Firefox|FxiOS)/([0-9.]+)").find(safeUa)?.groupValues?.getOrNull(1)
        val (detectedBrand, detectedFullVer) = when {
            isGeckoFirefox -> "Firefox" to (firefoxVer ?: "136.0")
            lower.contains("edga/") || lower.contains("edg/") || lower.contains("edgios/") -> {
                val v = Regex("(?:EdgA|Edg|EdgiOS)/([0-9.]+)").find(safeUa)?.groupValues?.getOrNull(1) ?: chromeFull
                "Microsoft Edge" to v
            }
            lower.contains("opr/") || lower.contains("opt/") -> {
                val v = Regex("(?:OPR|OPT)/([0-9.]+)").find(safeUa)?.groupValues?.getOrNull(1) ?: chromeFull
                "Opera" to v
            }
            lower.contains("vivaldi/") -> {
                val v = Regex("Vivaldi/([0-9.]+)").find(safeUa)?.groupValues?.getOrNull(1) ?: chromeFull
                "Vivaldi" to v
            }
            lower.contains("brave/") -> {
                val v = Regex("Brave/([0-9.]+)").find(safeUa)?.groupValues?.getOrNull(1) ?: chromeFull
                "Brave" to v
            }
            lower.contains("samsungbrowser/") -> {
                val v = Regex("SamsungBrowser/([0-9.]+)").find(safeUa)?.groupValues?.getOrNull(1) ?: "27.0"
                "Samsung Internet" to v
            }
            lower.contains("kiwi/") -> "Kiwi" to chromeFull
            lower.contains("duckduckgo/") -> "DuckDuckGo" to chromeFull
            lower.contains("yabrowser/") -> "Yandex Browser" to chromeFull
            lower.contains("miuibrowser/") -> "Mi Browser" to chromeFull
            lower.contains("whale/") -> "Whale" to chromeFull
            lower.contains("alohabrowser/") -> "Aloha Browser" to chromeFull
            lower.contains("puffin/") -> "Puffin" to chromeFull
            lower.contains("soul/") -> "Soul Browser" to chromeFull
            lower.contains("ucbrowser/") -> "UC Browser" to chromeFull
            lower.contains("via/") -> "Via" to chromeFull
            else -> "Google Chrome" to chromeFull
        }
        val detectedMajorVer = detectedFullVer.substringBefore('.').ifBlank { chromeMajor }

        return when {
            lower.contains("iphone") || lower.contains("ipad") || matchedProfile?.osFamily?.isIos == true -> {
                val iosVer = Regex("CPU iPhone OS ([0-9_]+)").find(safeUa)
                    ?.groupValues?.getOrNull(1)?.replace('_', '.') ?: "18.4"
                val fallbackScreen = listOf(
                    ScreenPreset(390, 844, 3.0),
                    ScreenPreset(393, 852, 3.0),
                    ScreenPreset(402, 874, 3.0),
                    ScreenPreset(430, 932, 3.0),
                    ScreenPreset(375, 812, 3.0)
                )[rng.nextInt(5)]
                val iosRam = matchedProfile?.ramGb ?: when {
                    iosVer.startsWith("26") || iosVer.startsWith("18") || iosVer.startsWith("17") -> listOf(6, 8)[rng.nextInt(2)]
                    else -> 4
                }
                val iosRom = matchedProfile?.romGb ?: if (iosRam >= 8) 256 else 128
                val cssW = matchedProfile?.cssWidth ?: fallbackScreen.width
                val cssH = matchedProfile?.cssHeight ?: fallbackScreen.height
                val dprVal = matchedProfile?.dpr ?: fallbackScreen.dpr
                val wPx = matchedProfile?.screenWidthPx ?: kotlin.math.round(cssW * dprVal).toInt()
                val hPx = matchedProfile?.screenHeightPx ?: kotlin.math.round(cssH * dprVal).toInt()
                val cores = matchedProfile?.cpuCores ?: 6
                val gpuV = matchedProfile?.gpuVendor ?: "Apple Inc."
                val gpuR = matchedProfile?.gpuRenderer ?: "Apple GPU"
                val gpuS = matchedProfile?.gpuShortName ?: "Apple GPU"
                ParsedUaSpec(
                    ua = safeUa,
                    platform = "iOS",
                    platformVersion = iosVer,
                    model = "iPhone",
                    isMobile = true,
                    chromeFullVersion = "134.0.0.0",
                    chromeMajorVersion = "134",
                    architecture = "arm",
                    bitness = 64,
                    jsPlatform = "iPhone",
                    jsVendor = "Apple Computer, Inc.",
                    hardwareConcurrency = cores,
                    deviceMemory = iosRam,
                    romGb = iosRom,
                    processorName = matchedProfile?.processorName?.takeIf { it.isNotBlank() } ?: "Apple Silicon",
                    batteryMah = matchedProfile?.batteryMah ?: 4422,
                    maxTouchPoints = 5,
                    gpuVendor = gpuV,
                    gpuRenderer = gpuR,
                    gpuShortName = gpuS,
                    screenWidth = cssW,
                    screenHeight = cssH,
                    screenWidthPx = wPx,
                    screenHeightPx = hPx,
                    devicePixelRatio = dprVal,
                    batteryLevel = batteryLevel,
                    batteryCharging = batteryCharging,
                    batteryTimeSec = batteryTimeSec,
                    netDownlinkMbps = netDownlink,
                    netRttMs = netRtt,
                    audioMicId = micId,
                    cameraId = camId,
                    speakerId = spkId,
                    mediaGroupId = grpId,
                    canvasDelta = canvasDelta,
                    canvasDeltaR = canvasDeltaR,
                    canvasDeltaG = canvasDeltaG,
                    canvasDeltaB = canvasDeltaB,
                    canvasPixelSeed = canvasPixelSeed,
                    audioNoiseSign = audioNoiseSign,
                    audioOffset = audioOffset,
                    rectNoiseX = rectNoiseX,
                    rectNoiseY = rectNoiseY,
                    imei = imei,
                    serialNumber = serialNumber,
                    androidDeviceId = androidDeviceId,
                    geoCityLabel = resolvedGeoLabel,
                    geoLatitude = geoLat,
                    geoLongitude = geoLon,
                    geoAccuracyMeters = geoAccuracy,
                    geoAltitudeMeters = geoAltitude,
                    webrtcMdnsHost = webrtcMdnsHost,
                    isFirefox = isGeckoFirefox,
                    browserBrandName = detectedBrand,
                    browserMajorVersion = detectedMajorVer,
                    browserFullVersion = detectedFullVer,
                    jsDeviceMemory = quantizeDeviceMemory(iosRam),
                    cpuPerformanceTier = 0,
                    fidelity = AndroidDeviceFidelity.resolveFidelity(
                        profile = matchedProfile,
                        ua = safeUa,
                        platform = "iOS",
                        gpuShortName = gpuS,
                        processorName = matchedProfile?.processorName?.takeIf { it.isNotBlank() } ?: "Apple Silicon"
                    )
                )
            }
            lower.contains("windows nt") || matchedProfile?.osFamily == com.example.data.model.PhoneOsFamily.WINDOWS -> {
                val winVer = when {
                    lower.contains("windows nt 10.0") -> "15.0.0"
                    lower.contains("windows nt 6.1") -> "0.1.0"
                    else -> "10.0.0"
                }
                val gpu = windowsGpus[rng.nextInt(windowsGpus.size)]
                val deskRes = listOf(
                    ScreenPreset(1920, 1080, 1.0),
                    ScreenPreset(2560, 1440, 1.25),
                    ScreenPreset(1536, 864, 1.25)
                )[rng.nextInt(3)]
                val cssW = matchedProfile?.cssWidth ?: deskRes.width
                val cssH = matchedProfile?.cssHeight ?: deskRes.height
                val dprVal = matchedProfile?.dpr ?: deskRes.dpr
                val wPx = matchedProfile?.screenWidthPx ?: kotlin.math.round(cssW * dprVal).toInt()
                val hPx = matchedProfile?.screenHeightPx ?: kotlin.math.round(cssH * dprVal).toInt()
                ParsedUaSpec(
                    ua = safeUa,
                    platform = "Windows",
                    platformVersion = winVer,
                    model = "",
                    isMobile = false,
                    chromeFullVersion = chromeFull,
                    chromeMajorVersion = chromeMajor,
                    architecture = "x86",
                    bitness = 64,
                    jsPlatform = "Win32",
                    jsVendor = if (isGeckoFirefox) "" else "Google Inc.",
                    hardwareConcurrency = matchedProfile?.cpuCores ?: listOf(8, 12, 16)[rng.nextInt(3)],
                    deviceMemory = matchedProfile?.ramGb ?: 8,
                    romGb = matchedProfile?.romGb ?: 512,
                    processorName = matchedProfile?.processorName?.takeIf { it.isNotBlank() } ?: "Desktop x86_64",
                    batteryMah = matchedProfile?.batteryMah ?: 5000,
                    maxTouchPoints = 0,
                    gpuVendor = matchedProfile?.gpuVendor ?: gpu.vendor,
                    gpuRenderer = matchedProfile?.gpuRenderer ?: gpu.renderer,
                    gpuShortName = matchedProfile?.gpuShortName ?: gpu.shortName,
                    screenWidth = cssW,
                    screenHeight = cssH,
                    screenWidthPx = wPx,
                    screenHeightPx = hPx,
                    devicePixelRatio = dprVal,
                    batteryLevel = 1.0,
                    batteryCharging = true,
                    batteryTimeSec = 0,
                    netDownlinkMbps = netDownlink,
                    netRttMs = netRtt,
                    audioMicId = micId,
                    cameraId = camId,
                    speakerId = spkId,
                    mediaGroupId = grpId,
                    canvasDelta = canvasDelta,
                    canvasDeltaR = canvasDeltaR,
                    canvasDeltaG = canvasDeltaG,
                    canvasDeltaB = canvasDeltaB,
                    canvasPixelSeed = canvasPixelSeed,
                    audioNoiseSign = audioNoiseSign,
                    audioOffset = audioOffset,
                    rectNoiseX = rectNoiseX,
                    rectNoiseY = rectNoiseY,
                    imei = imei,
                    serialNumber = serialNumber,
                    androidDeviceId = androidDeviceId,
                    geoCityLabel = resolvedGeoLabel,
                    geoLatitude = geoLat,
                    geoLongitude = geoLon,
                    geoAccuracyMeters = geoAccuracy,
                    geoAltitudeMeters = geoAltitude,
                    webrtcMdnsHost = webrtcMdnsHost,
                    isFirefox = isGeckoFirefox,
                    browserBrandName = detectedBrand,
                    browserMajorVersion = detectedMajorVer,
                    browserFullVersion = detectedFullVer,
                    jsDeviceMemory = quantizeDeviceMemory(matchedProfile?.ramGb ?: 8),
                    cpuPerformanceTier = 4,
                    fidelity = AndroidDeviceFidelity.resolveFidelity(
                        profile = matchedProfile,
                        ua = safeUa,
                        platform = "Windows",
                        gpuShortName = matchedProfile?.gpuShortName ?: gpu.shortName,
                        processorName = matchedProfile?.processorName?.takeIf { it.isNotBlank() } ?: "Desktop x86_64"
                    )
                )
            }
            lower.contains("macintosh") || lower.contains("mac os x") || matchedProfile?.osFamily == com.example.data.model.PhoneOsFamily.MACOS -> {
                val isSafari = !lower.contains("chrome/") && !lower.contains("firefox/")
                val gpu = macGpus[rng.nextInt(macGpus.size)]
                val macRes = listOf(
                    ScreenPreset(1440, 900, 2.0),
                    ScreenPreset(1512, 982, 2.0),
                    ScreenPreset(1728, 1117, 2.0)
                )[rng.nextInt(3)]
                val cssW = matchedProfile?.cssWidth ?: macRes.width
                val cssH = matchedProfile?.cssHeight ?: macRes.height
                val dprVal = matchedProfile?.dpr ?: macRes.dpr
                val wPx = matchedProfile?.screenWidthPx ?: kotlin.math.round(cssW * dprVal).toInt()
                val hPx = matchedProfile?.screenHeightPx ?: kotlin.math.round(cssH * dprVal).toInt()
                ParsedUaSpec(
                    ua = safeUa,
                    platform = "macOS",
                    platformVersion = "15.3.0",
                    model = "",
                    isMobile = false,
                    chromeFullVersion = chromeFull,
                    chromeMajorVersion = chromeMajor,
                    architecture = "arm",
                    bitness = 64,
                    jsPlatform = "MacIntel",
                    jsVendor = when {
                        isGeckoFirefox -> ""
                        isSafari -> "Apple Computer, Inc."
                        else -> "Google Inc."
                    },
                    hardwareConcurrency = matchedProfile?.cpuCores ?: listOf(8, 10, 12)[rng.nextInt(3)],
                    deviceMemory = matchedProfile?.ramGb ?: 16,
                    romGb = matchedProfile?.romGb ?: 512,
                    processorName = matchedProfile?.processorName?.takeIf { it.isNotBlank() } ?: "Apple M3",
                    batteryMah = matchedProfile?.batteryMah ?: 6100,
                    maxTouchPoints = 0,
                    gpuVendor = matchedProfile?.gpuVendor ?: gpu.vendor,
                    gpuRenderer = matchedProfile?.gpuRenderer ?: gpu.renderer,
                    gpuShortName = matchedProfile?.gpuShortName ?: gpu.shortName,
                    screenWidth = cssW,
                    screenHeight = cssH,
                    screenWidthPx = wPx,
                    screenHeightPx = hPx,
                    devicePixelRatio = dprVal,
                    batteryLevel = batteryLevel,
                    batteryCharging = batteryCharging,
                    batteryTimeSec = batteryTimeSec,
                    netDownlinkMbps = netDownlink,
                    netRttMs = netRtt,
                    audioMicId = micId,
                    cameraId = camId,
                    speakerId = spkId,
                    mediaGroupId = grpId,
                    canvasDelta = canvasDelta,
                    canvasDeltaR = canvasDeltaR,
                    canvasDeltaG = canvasDeltaG,
                    canvasDeltaB = canvasDeltaB,
                    canvasPixelSeed = canvasPixelSeed,
                    audioNoiseSign = audioNoiseSign,
                    audioOffset = audioOffset,
                    rectNoiseX = rectNoiseX,
                    rectNoiseY = rectNoiseY,
                    imei = imei,
                    serialNumber = serialNumber,
                    androidDeviceId = androidDeviceId,
                    geoCityLabel = resolvedGeoLabel,
                    geoLatitude = geoLat,
                    geoLongitude = geoLon,
                    geoAccuracyMeters = geoAccuracy,
                    geoAltitudeMeters = geoAltitude,
                    webrtcMdnsHost = webrtcMdnsHost,
                    isFirefox = isGeckoFirefox,
                    browserBrandName = detectedBrand,
                    browserMajorVersion = detectedMajorVer,
                    browserFullVersion = detectedFullVer,
                    jsDeviceMemory = quantizeDeviceMemory(matchedProfile?.ramGb ?: 16),
                    cpuPerformanceTier = if (isSafari) 0 else 4,
                    fidelity = AndroidDeviceFidelity.resolveFidelity(
                        profile = matchedProfile,
                        ua = safeUa,
                        platform = "macOS",
                        gpuShortName = matchedProfile?.gpuShortName ?: gpu.shortName,
                        processorName = matchedProfile?.processorName?.takeIf { it.isNotBlank() } ?: "Apple M3"
                    )
                )
            }
            else -> {
                val androidVer = Regex("Android ([0-9.]+)").find(safeUa)
                    ?.groupValues?.getOrNull(1) ?: "15.0.0"
                val androidParts = androidVer.trim().split('.').filter { it.isNotBlank() }
                val normalizedAndroidPlatformVer = when (androidParts.size) {
                    0 -> "15.0.0"
                    1 -> "${androidParts[0]}.0.0"
                    2 -> "${androidParts[0]}.${androidParts[1]}.0"
                    else -> "${androidParts[0]}.${androidParts[1]}.${androidParts[2]}"
                }
                val rawSegment = Regex("Android [0-9.]+;\\s*([^;)]+?)(?:\\s+Build/|\\))").find(safeUa)
                    ?.groupValues?.getOrNull(1)?.trim().orEmpty()
                val localeSegmentRegex = Regex("^[a-z]{2}(?:-[A-Za-z]{2})?$")
                val afterLocaleSegment = if (localeSegmentRegex.matches(rawSegment)) {
                    Regex("Android [0-9.]+;\\s*[a-zA-Z]{2}(?:-[A-Za-z]{2})?;\\s*([^;)]+?)(?:\\s+Build/|\\))")
                        .find(safeUa)?.groupValues?.getOrNull(1)?.trim()
                } else {
                    null
                }
                val candidateModel = (afterLocaleSegment ?: rawSegment).ifBlank { matchedProfile?.modelCode ?: "SM-S938B" }
                val model = if (
                    candidateModel.equals("Mobile", ignoreCase = true) ||
                    candidateModel.equals("K", ignoreCase = true) ||
                    candidateModel.equals("wv", ignoreCase = true) ||
                    localeSegmentRegex.matches(candidateModel)
                ) {
                    matchedProfile?.modelCode.orEmpty()
                } else {
                    candidateModel
                }
                val gpu = when {
                    lower.contains("pixel") -> androidGpus.filter { it.vendor == "ARM" }.let { it[rng.nextInt(it.size)] }
                    lower.contains("sm-") -> androidGpus[rng.nextInt(androidGpus.size)]
                    else -> androidGpus.filter { it.vendor != "Samsung" }.let { it[rng.nextInt(it.size)] }
                }
                val screen = mobileScreens[rng.nextInt(mobileScreens.size)]
                val majorVer = androidVer.substringBefore('.').toIntOrNull() ?: 15
                val cores = matchedProfile?.cpuCores ?: if (majorVer <= 7) 4 else listOf(6, 8)[rng.nextInt(2)]
                val ram = matchedProfile?.ramGb ?: when {
                    majorVer <= 6 -> 2
                    majorVer <= 10 -> 4
                    else -> listOf(6, 8)[rng.nextInt(2)]
                }
                val rom = matchedProfile?.romGb ?: when {
                    ram >= 12 -> 256
                    ram >= 6 -> 128
                    ram >= 4 -> 64
                    else -> 32
                }
                val cssW = matchedProfile?.cssWidth ?: screen.width
                val cssH = matchedProfile?.cssHeight ?: screen.height
                val dprVal = matchedProfile?.dpr ?: screen.dpr
                val wPx = matchedProfile?.screenWidthPx ?: kotlin.math.round(cssW * dprVal).toInt()
                val hPx = matchedProfile?.screenHeightPx ?: kotlin.math.round(cssH * dprVal).toInt()
                val isLegacy32BitArm = majorVer <= 6 && ram <= 3
                val armBitness = if (isLegacy32BitArm) 32 else 64
                val androidJsPlatform = when {
                    isLegacy32BitArm -> "Linux armv7l"
                    isGeckoFirefox -> "Linux aarch64"
                    else -> "Linux armv8l"
                }
                ParsedUaSpec(
                    ua = safeUa,
                    platform = "Android",
                    platformVersion = normalizedAndroidPlatformVer,
                    model = model,
                    isMobile = true,
                    chromeFullVersion = chromeFull,
                    chromeMajorVersion = chromeMajor,
                    architecture = "arm",
                    bitness = armBitness,
                    jsPlatform = androidJsPlatform,
                    jsVendor = if (isGeckoFirefox) "" else "Google Inc.",
                    hardwareConcurrency = cores,
                    deviceMemory = ram,
                    romGb = rom,
                    processorName = matchedProfile?.processorName?.takeIf { it.isNotBlank() } ?: "Mobile ARM SoC",
                    batteryMah = matchedProfile?.batteryMah ?: 5000,
                    maxTouchPoints = 5,
                    gpuVendor = matchedProfile?.gpuVendor ?: gpu.vendor,
                    gpuRenderer = matchedProfile?.gpuRenderer ?: gpu.renderer,
                    gpuShortName = matchedProfile?.gpuShortName ?: gpu.shortName,
                    screenWidth = cssW,
                    screenHeight = cssH,
                    screenWidthPx = wPx,
                    screenHeightPx = hPx,
                    devicePixelRatio = dprVal,
                    batteryLevel = batteryLevel,
                    batteryCharging = batteryCharging,
                    batteryTimeSec = batteryTimeSec,
                    netDownlinkMbps = netDownlink,
                    netRttMs = netRtt,
                    audioMicId = micId,
                    cameraId = camId,
                    speakerId = spkId,
                    mediaGroupId = grpId,
                    canvasDelta = canvasDelta,
                    canvasDeltaR = canvasDeltaR,
                    canvasDeltaG = canvasDeltaG,
                    canvasDeltaB = canvasDeltaB,
                    canvasPixelSeed = canvasPixelSeed,
                    audioNoiseSign = audioNoiseSign,
                    audioOffset = audioOffset,
                    rectNoiseX = rectNoiseX,
                    rectNoiseY = rectNoiseY,
                    imei = imei,
                    serialNumber = serialNumber,
                    androidDeviceId = androidDeviceId,
                    geoCityLabel = resolvedGeoLabel,
                    geoLatitude = geoLat,
                    geoLongitude = geoLon,
                    geoAccuracyMeters = geoAccuracy,
                    geoAltitudeMeters = geoAltitude,
                    webrtcMdnsHost = webrtcMdnsHost,
                    isFirefox = isGeckoFirefox,
                    browserBrandName = detectedBrand,
                    browserMajorVersion = detectedMajorVer,
                    browserFullVersion = detectedFullVer,
                    jsDeviceMemory = quantizeDeviceMemory(ram),
                    cpuPerformanceTier = computeAndroidCpuPerfTier(
                        ramGb = ram,
                        majorVer = majorVer,
                        gpuShortName = matchedProfile?.gpuShortName ?: gpu.shortName
                    ),
                    fidelity = AndroidDeviceFidelity.resolveFidelity(
                        profile = matchedProfile,
                        ua = safeUa,
                        platform = "Android",
                        gpuShortName = matchedProfile?.gpuShortName ?: gpu.shortName,
                        processorName = matchedProfile?.processorName?.takeIf { it.isNotBlank() } ?: "Mobile ARM SoC"
                    )
                )
            }
        }
    }

    fun summaryForSeed(
        userAgentString: String,
        identitySeed: Long,
        profileLabel: String = "",
        phoneProfileId: String = "",
        ipGeo: IpGeoOverride? = null
    ): String {
        val spec = parseUaProfile(userAgentString, identitySeed, profileLabel, phoneProfileId, ipGeo)
        val cpuPart = if (spec.processorName.isNotBlank()) {
            "${spec.processorName} (${spec.hardwareConcurrency}c)"
        } else {
            "${spec.hardwareConcurrency}-Core CPU"
        }
        return "${spec.deviceMemory}GB RAM • ${spec.romGb}GB ROM • $cpuPart • ${spec.screenWidthPx}×${spec.screenHeightPx} (${spec.screenWidth}×${spec.screenHeight}) • ${spec.batteryMah}mAh • ${spec.gpuShortName} • ${spec.fidelity.fontProfile.primaryFontLabel} • ${spec.fidelity.codecProfile.shortSummary} • IMEI ${spec.imei} • GPS ${spec.geoCityLabel}"
    }

    fun buildUserAgentMetadata(
        userAgentString: String,
        identitySeed: Long = 101L,
        profileLabel: String = "",
        phoneProfileId: String = ""
    ): UserAgentMetadata {
        val spec = parseUaProfile(userAgentString, identitySeed, profileLabel, phoneProfileId)
        val isAppleSafari = spec.platform == "iOS" || (spec.platform == "macOS" && spec.jsVendor.contains("Apple"))
        val brands = when {
            isAppleSafari -> listOf(
                UserAgentMetadata.BrandVersion.Builder()
                    .setBrand("Safari")
                    .setMajorVersion("18")
                    .setFullVersion("18.0.0.0")
                    .build(),
                UserAgentMetadata.BrandVersion.Builder()
                    .setBrand("Not-A.Brand")
                    .setMajorVersion("99")
                    .setFullVersion("99.0.0.0")
                    .build()
            )
            spec.isFirefox -> listOf(
                UserAgentMetadata.BrandVersion.Builder()
                    .setBrand("Firefox")
                    .setMajorVersion(spec.browserMajorVersion)
                    .setFullVersion(spec.browserFullVersion)
                    .build()
            )
            else -> listOf(
                UserAgentMetadata.BrandVersion.Builder()
                    .setBrand("Chromium")
                    .setMajorVersion(spec.chromeMajorVersion)
                    .setFullVersion(spec.chromeFullVersion)
                    .build(),
                UserAgentMetadata.BrandVersion.Builder()
                    .setBrand(spec.browserBrandName)
                    .setMajorVersion(spec.browserMajorVersion)
                    .setFullVersion(spec.browserFullVersion)
                    .build(),
                UserAgentMetadata.BrandVersion.Builder()
                    .setBrand("Not-A.Brand")
                    .setMajorVersion("99")
                    .setFullVersion("99.0.0.0")
                    .build()
            )
        }
        return UserAgentMetadata.Builder()
            .setBrandVersionList(brands)
            .setFullVersion(if (isAppleSafari) "18.0.0.0" else spec.chromeFullVersion)
            .setPlatform(spec.platform)
            .setPlatformVersion(spec.platformVersion)
            .setArchitecture(spec.architecture)
            .setModel(spec.model)
            .setMobile(spec.isMobile)
            .setBitness(spec.bitness)
            .setWow64(false)
            .build()
    }

    private fun escapeStructuredString(value: String): String =
        value.replace("\\", "\\\\").replace("\"", "\\\"")

    fun buildSanitizedClientHintHeaders(spec: ParsedUaSpec): Map<String, String> {
        val isAppleSafari = spec.platform == "iOS" || (spec.platform == "macOS" && spec.jsVendor.contains("Apple"))
        val chromeMajorInt = spec.chromeMajorVersion.toIntOrNull() ?: 134
        if (spec.isFirefox || isAppleSafari || chromeMajorInt < 90) {
            return emptyMap()
        }
        val chBrands = "\"Chromium\";v=\"${escapeStructuredString(spec.chromeMajorVersion)}\", " +
            "\"${escapeStructuredString(spec.browserBrandName)}\";v=\"${escapeStructuredString(spec.browserMajorVersion)}\", " +
            "\"Not-A.Brand\";v=\"99\""
        val chFullBrands = "\"Chromium\";v=\"${escapeStructuredString(spec.chromeFullVersion)}\", " +
            "\"${escapeStructuredString(spec.browserBrandName)}\";v=\"${escapeStructuredString(spec.browserFullVersion)}\", " +
            "\"Not-A.Brand\";v=\"99.0.0.0\""
        return linkedMapOf(
            "Sec-CH-UA" to chBrands,
            "Sec-CH-UA-Mobile" to if (spec.isMobile) "?1" else "?0",
            "Sec-CH-UA-Platform" to "\"${escapeStructuredString(spec.platform)}\"",
            "Sec-CH-UA-Platform-Version" to "\"${escapeStructuredString(spec.platformVersion)}\"",
            "Sec-CH-UA-Model" to "\"${escapeStructuredString(spec.model)}\"",
            "Sec-CH-UA-Arch" to "\"${escapeStructuredString(spec.architecture)}\"",
            "Sec-CH-UA-Bitness" to "\"${spec.bitness}\"",
            "Sec-CH-UA-Full-Version" to "\"${escapeStructuredString(spec.chromeFullVersion)}\"",
            "Sec-CH-UA-Full-Version-List" to chFullBrands,
            "Sec-CH-UA-Form-Factors" to if (spec.isMobile) "\"Mobile\"" else "\"Desktop\"",
            "Sec-CH-UA-Wow64" to "?0"
        )
    }

    data class TimezoneMeta(
        val id: String,
        val jsOffsetMinutes: Int,
        val longName: String
    )

    private fun resolveTimezoneMeta(timezoneId: String): TimezoneMeta? {
        val cleaned = timezoneId.trim()
        if (cleaned.isEmpty()) return null
        val tz = TimeZone.getTimeZone(cleaned)
        if (!cleaned.equals("GMT", ignoreCase = true) &&
            !cleaned.equals("UTC", ignoreCase = true) &&
            !tz.id.equals(cleaned, ignoreCase = true)
        ) {
            return null
        }
        val now = Date()
        val offsetMs = tz.getOffset(now.time)
        val jsOffsetMin = -(offsetMs / 60_000)
        val longName = tz.getDisplayName(tz.inDaylightTime(now), TimeZone.LONG, Locale.US)
            .ifBlank { tz.id }
        return TimezoneMeta(
            id = tz.id,
            jsOffsetMinutes = jsOffsetMin,
            longName = longName
        )
    }

    private fun jsEscape(value: String): String = value
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")
        .replace("'", "\\'")
        .replace("\n", "")
        .replace("\r", "")

    fun buildDocumentStartScript(
        userAgentString: String,
        identitySeed: Long = 101L,
        timezoneId: String = "",
        profileLabel: String = "",
        phoneProfileId: String = "",
        ipGeo: IpGeoOverride? = null
    ): String {
        val spec = parseUaProfile(userAgentString, identitySeed, profileLabel, phoneProfileId, ipGeo)
        val tzMeta = resolveTimezoneMeta(timezoneId) ?: resolveTimezoneMeta("Asia/Dhaka")
        val uaEsc = jsEscape(spec.ua)
        val appVerEsc = jsEscape(spec.ua.removePrefix("Mozilla/"))
        val platEsc = jsEscape(spec.jsPlatform)
        val vendorEsc = jsEscape(spec.jsVendor)
        val chPlatformEsc = jsEscape(spec.platform)
        val chPlatVerEsc = jsEscape(spec.platformVersion)
        val chModelEsc = jsEscape(spec.model)
        val chArchEsc = jsEscape(spec.architecture)
        val chFullVerEsc = jsEscape(spec.chromeFullVersion)
        val chMajorEsc = jsEscape(spec.chromeMajorVersion)
        val brandNameEsc = jsEscape(spec.browserBrandName)
        val brandMajorEsc = jsEscape(spec.browserMajorVersion)
        val brandFullVerEsc = jsEscape(spec.browserFullVersion)
        val gpuVendorEsc = jsEscape(spec.gpuVendor)
        val gpuRendererEsc = jsEscape(spec.gpuRenderer)
        val isIos = spec.platform == "iOS"
        val isAppleSafari = isIos || (spec.platform == "macOS" && spec.jsVendor.contains("Apple"))
        val isFirefox = spec.isFirefox
        val webglVersionStr = if (isAppleSafari) "WebGL 1.0 (OpenGL ES 2.0 Metal - 88.1)" else "WebGL 1.0 (OpenGL ES 2.0 Chromium)"
        val webglGlslStr = if (isAppleSafari) "WebGL GLSL ES 1.00 (OpenGL ES GLSL ES 1.00 Metal - 88.1)" else "WebGL GLSL ES 1.00 (OpenGL ES GLSL ES 1.00 Chromium)"
        val webgl2VersionStr = if (isAppleSafari) "WebGL 2.0 (OpenGL ES 3.0 Metal - 88.1)" else "WebGL 2.0 (OpenGL ES 3.0 Chromium)"
        val webgl2GlslStr = if (isAppleSafari) "WebGL GLSL ES 3.00 (OpenGL ES GLSL ES 3.00 Metal - 88.1)" else "WebGL GLSL ES 3.00 (OpenGL ES GLSL ES 3.00 Chromium)"
        val batLevelStr = String.format(Locale.US, "%.2f", spec.batteryLevel)
        val batChargingTime = if (spec.batteryCharging) spec.batteryTimeSec.toString() else "Infinity"
        val batDischargingTime = if (spec.batteryCharging) "Infinity" else spec.batteryTimeSec.toString()
        val downlinkStr = String.format(Locale.US, "%.1f", spec.netDownlinkMbps)
        val geoLatStr = String.format(Locale.US, "%.6f", spec.geoLatitude)
        val geoLonStr = String.format(Locale.US, "%.6f", spec.geoLongitude)
        val geoAccStr = String.format(Locale.US, "%.1f", spec.geoAccuracyMeters)
        val geoAltStr = String.format(Locale.US, "%.1f", spec.geoAltitudeMeters)
        val webrtcHostEsc = jsEscape(spec.webrtcMdnsHost)
        val tzIdEsc = jsEscape(tzMeta?.id.orEmpty())
        val tzOffsetMin = tzMeta?.jsOffsetMinutes ?: -360
        val tzLongEsc = jsEscape(tzMeta?.longName.orEmpty())
        val targetLocale = AdvancedAntiDetectShield.resolveLocaleForIpGeo(ipGeo)
        val targetLocaleEsc = jsEscape(targetLocale)
        val targetLangsJs = AdvancedAntiDetectShield.resolveLanguagesJsArray(targetLocaleEsc, isAppleSafari)
        val effInnerH = computeEffectiveInnerHeight(spec, identitySeed)
        val chromeMajorInt = spec.chromeMajorVersion.toIntOrNull() ?: 134
        val osMajorInt = spec.platformVersion.substringBefore('.').toIntOrNull() ?: 14
        val supportsWidevineL1 = spec.cpuPerformanceTier >= 3 && spec.fidelity.codecProfile.supportsWideGamutP3 && osMajorInt >= 9
        val hideCpuPerformance = isAppleSafari || isFirefox || chromeMajorInt < 130
        val fidelityWindowScript = AndroidDeviceFidelity.buildWindowFidelityScript(
            fidelity = spec.fidelity,
            identitySeed = identitySeed,
            isMobile = spec.isMobile,
            isFirefox = isFirefox,
            isAppleSafari = isAppleSafari
        )
        val advancedWindowScript = AdvancedAntiDetectShield.buildWindowHardeningScript(
            spec = spec,
            identitySeed = identitySeed,
            timezoneId = tzMeta?.id ?: "Asia/Dhaka",
            tzOffsetMin = tzOffsetMin,
            targetLocale = targetLocale,
            isAppleSafari = isAppleSafari,
            isFirefox = isFirefox
        )
        val motionSensorScript = AdvancedAntiDetectShield.buildMotionSensorScript(
            identitySeed = identitySeed,
            isMobile = spec.isMobile,
            isAppleSafari = isAppleSafari
        )

        return """
            (function() {
              try {
                const shieldedWindows = new WeakSet();
                const nativeFnStrings = new WeakMap();
                const perturbedAudioArrays = new WeakSet();
                let geoPermState = 'prompt';
                const geoPermStatusRefs = [];
                const geoWatches = new Map();
                let geoWatchSeq = 1;

                const markNative = function(fn, fnName) {
                  if (typeof fn === 'function') {
                    nativeFnStrings.set(fn, 'function ' + (fnName || '') + '() { [native code] }');
                    if (fnName) {
                      try {
                        Object.defineProperty(fn, 'name', { value: fnName, configurable: true });
                      } catch (_) {}
                    }
                  }
                  return fn;
                };

                const makeGeoPosition = function(driftStep) {
                  const d = driftStep || 0;
                  const coords = {
                    latitude: Number(($geoLatStr + d * 0.000018).toFixed(6)),
                    longitude: Number(($geoLonStr - d * 0.000015).toFixed(6)),
                    altitude: $geoAltStr,
                    accuracy: $geoAccStr,
                    altitudeAccuracy: 6.5,
                    heading: null,
                    speed: null,
                    toJSON: markNative(function() {
                      return {
                        latitude: this.latitude,
                        longitude: this.longitude,
                        altitude: this.altitude,
                        accuracy: this.accuracy,
                        altitudeAccuracy: this.altitudeAccuracy,
                        heading: null,
                        speed: null
                      };
                    }, 'toJSON')
                  };
                  return {
                    coords: coords,
                    timestamp: Date.now(),
                    toJSON: markNative(function() {
                      return { coords: coords.toJSON(), timestamp: this.timestamp };
                    }, 'toJSON')
                  };
                };

                const notifyGeoGranted = function() {
                  if (geoPermState !== 'granted') {
                    geoPermState = 'granted';
                    geoPermStatusRefs.forEach(function(st) {
                      try {
                        const evt = { type: 'change', target: st };
                        if (typeof st.onchange === 'function') st.onchange(evt);
                        st._listeners.forEach(function(fn) { try { fn(evt); } catch (_) {} });
                      } catch (_) {}
                    });
                  }
                };

                const virtualGeolocation = {
                  getCurrentPosition: markNative(function(successCb, errorCb, options) {
                    notifyGeoGranted();
                    if (typeof successCb === 'function') {
                      setTimeout(function() {
                        try { successCb(makeGeoPosition(0)); } catch (_) {}
                      }, 16);
                    }
                  }, 'getCurrentPosition'),
                  watchPosition: markNative(function(successCb, errorCb, options) {
                    notifyGeoGranted();
                    const wid = geoWatchSeq++;
                    let tick = 0;
                    const pushFix = function() {
                      if (!geoWatches.has(wid)) return;
                      if (typeof successCb === 'function') {
                        try { successCb(makeGeoPosition((tick % 3) - 1)); } catch (_) {}
                      }
                      tick++;
                    };
                    const tId = setTimeout(function() {
                      pushFix();
                      if (geoWatches.has(wid)) {
                        geoWatches.set(wid, setInterval(pushFix, 15000));
                      }
                    }, 18);
                    geoWatches.set(wid, tId);
                    return wid;
                  }, 'watchPosition'),
                  clearWatch: markNative(function(wid) {
                    const handle = geoWatches.get(wid);
                    if (handle !== undefined) {
                      clearTimeout(handle);
                      clearInterval(handle);
                      geoWatches.delete(wid);
                    }
                  }, 'clearWatch')
                };

                const applyShieldToWindow = function(win) {
                  try {
                    if (!win || shieldedWindows.has(win)) return;
                    shieldedWindows.add(win);

                    // Mask Function.prototype.toString per window using shared nativeFnStrings WeakMap
                    const WinFnProto = win.Function && win.Function.prototype;
                    if (WinFnProto && WinFnProto.toString) {
                      const origFnToString = WinFnProto.toString;
                      const wrappedToString = function() {
                        if (typeof this === 'function' && nativeFnStrings.has(this)) {
                          return nativeFnStrings.get(this);
                        }
                        return origFnToString.apply(this, arguments);
                      };
                      markNative(wrappedToString, 'toString');
                      try {
                        Object.defineProperty(WinFnProto, 'toString', {
                          value: wrappedToString,
                          writable: true,
                          configurable: true
                        });
                      } catch (_) {}
                    }

                    const def = function(obj, prop, getter) {
                      try {
                        if (!obj) return;
                        const origDesc = Object.getOwnPropertyDescriptor(obj, prop);
                        const isEnum = origDesc ? !!origDesc.enumerable : (obj !== win);
                        const g = markNative(getter, 'get ' + prop);
                        Object.defineProperty(obj, prop, { get: g, enumerable: isEnum, configurable: true });
                      } catch (_) {}
                    };

                    const navProto = win.Navigator ? win.Navigator.prototype : (win.navigator ? Object.getPrototypeOf(win.navigator) : null);
                    if (navProto) {
                      def(navProto, 'userAgent', () => "$uaEsc");
                      def(navProto, 'appVersion', () => "$appVerEsc");
                      def(navProto, 'platform', () => "$platEsc");
                      def(navProto, 'vendor', () => "$vendorEsc");
                      def(navProto, 'hardwareConcurrency', () => ${spec.hardwareConcurrency});
                      def(navProto, 'maxTouchPoints', () => ${spec.maxTouchPoints});
                      def(navProto, 'languages', () => Object.freeze($targetLangsJs));
                      def(navProto, 'language', () => '$targetLocaleEsc');
                      def(navProto, 'webdriver', () => false);
                      def(navProto, 'doNotTrack', () => null);

                      const removeOrHideProp = function(obj, prop) {
                        if (!obj || !(prop in obj)) return;
                        let deleted = false;
                        try { deleted = delete obj[prop]; } catch (_) { deleted = false; }
                        if (!deleted || (prop in obj)) {
                          def(obj, prop, () => undefined);
                        }
                      };

                      if ($isAppleSafari || $isFirefox) {
                        removeOrHideProp(win, 'chrome');
                        removeOrHideProp(navProto, 'deviceMemory');
                        removeOrHideProp(win.navigator, 'deviceMemory');
                        removeOrHideProp(navProto, 'userAgentData');
                        removeOrHideProp(win.navigator, 'userAgentData');
                        removeOrHideProp(navProto, 'connection');
                        removeOrHideProp(win.navigator, 'connection');
                        removeOrHideProp(navProto, 'getBattery');
                        removeOrHideProp(win.navigator, 'getBattery');
                        removeOrHideProp(navProto, 'cpuPerformance');
                        removeOrHideProp(win.navigator, 'cpuPerformance');
                        removeOrHideProp(navProto, 'ml');
                        removeOrHideProp(win.navigator, 'ml');
                        removeOrHideProp(navProto, 'gpu');
                        removeOrHideProp(win.navigator, 'gpu');
                        removeOrHideProp(navProto, 'webkitGetUserMedia');
                        removeOrHideProp(win.navigator, 'webkitGetUserMedia');
                        if ($isFirefox) {
                          def(navProto, 'productSub', () => '20100101');
                          def(navProto, 'oscpu', () => '$platEsc');
                        }
                      } else {
                        def(navProto, 'deviceMemory', () => ${spec.jsDeviceMemory});
                        if ($hideCpuPerformance) {
                          removeOrHideProp(navProto, 'cpuPerformance');
                          removeOrHideProp(win.navigator, 'cpuPerformance');
                        } else if ('cpuPerformance' in navProto || 'cpuPerformance' in win.navigator) {
                          def(navProto, 'cpuPerformance', () => ${spec.cpuPerformanceTier});
                        }
                        def(navProto, 'connection', () => ({
                          type: '${if (spec.canvasPixelSeed % 3 == 0) "wifi" else "cellular"}',
                          effectiveType: '4g',
                          rtt: ${spec.netRttMs},
                          downlink: $downlinkStr,
                          downlinkMax: 100,
                          saveData: false,
                          onchange: null,
                          ontypechange: null,
                          addEventListener: markNative(function() {}, 'addEventListener'),
                          removeEventListener: markNative(function() {}, 'removeEventListener')
                        }));

                        const fakeBattery = markNative(function() {
                          const P = win.Promise || Promise;
                          return P.resolve({
                            charging: ${spec.batteryCharging},
                            chargingTime: $batChargingTime,
                            dischargingTime: $batDischargingTime,
                            level: $batLevelStr,
                            onchargingchange: null,
                            onchargingtimechange: null,
                            ondischargingtimechange: null,
                            onlevelchange: null,
                            addEventListener: markNative(function() {}, 'addEventListener'),
                            removeEventListener: markNative(function() {}, 'removeEventListener')
                          });
                        }, 'getBattery');
                        try {
                          const batDesc = Object.getOwnPropertyDescriptor(navProto, 'getBattery');
                          Object.defineProperty(navProto, 'getBattery', {
                            value: fakeBattery,
                            enumerable: batDesc ? !!batDesc.enumerable : true,
                            configurable: true
                          });
                        } catch (_) {
                          try { win.navigator.getBattery = fakeBattery; } catch (__) {}
                        }

                        if ($chromeMajorInt < 90) {
                          removeOrHideProp(navProto, 'userAgentData');
                          removeOrHideProp(win.navigator, 'userAgentData');
                        } else {
                          const spoofBrands = [
                            { brand: 'Chromium', version: '$chMajorEsc' },
                            { brand: '$brandNameEsc', version: '$brandMajorEsc' },
                            { brand: 'Not-A.Brand', version: '99' }
                          ];
                          const fullBrandsList = [
                            { brand: 'Chromium', version: '$chFullVerEsc' },
                            { brand: '$brandNameEsc', version: '$brandFullVerEsc' },
                            { brand: 'Not-A.Brand', version: '99.0.0.0' }
                          ];
                          const highEntropyMap = {
                            architecture: '$chArchEsc',
                            bitness: '${spec.bitness}',
                            formFactors: [${if (spec.isMobile) "'Mobile'" else "'Desktop'"}],
                            model: '$chModelEsc',
                            platformVersion: '$chPlatVerEsc',
                            uaFullVersion: '$chFullVerEsc',
                            fullVersionList: fullBrandsList,
                            wow64: false
                          };
                          const spoofUaData = {
                            brands: spoofBrands,
                            mobile: ${spec.isMobile},
                            platform: '$chPlatformEsc',
                            getHighEntropyValues: markNative(function(hints) {
                              const P = win.Promise || Promise;
                              const out = {
                                brands: spoofBrands,
                                mobile: ${spec.isMobile},
                                platform: '$chPlatformEsc'
                              };
                              if (Array.isArray(hints)) {
                                hints.forEach(function(h) {
                                  if (h && Object.prototype.hasOwnProperty.call(highEntropyMap, h)) {
                                    out[h] = highEntropyMap[h];
                                  }
                                });
                              }
                              return P.resolve(out);
                            }, 'getHighEntropyValues'),
                            toJSON: markNative(function() {
                              return { brands: spoofBrands, mobile: ${spec.isMobile}, platform: '$chPlatformEsc' };
                            }, 'toJSON')
                          };
                          def(navProto, 'userAgentData', () => spoofUaData);
                        }
                      }
                      def(navProto, 'geolocation', () => virtualGeolocation);
                    }

                    // Realistic selected-device screen, outer bounds, pixel density, and CSS media query consistency
                    const spoofingMobile = ${spec.isMobile};
                    const getEffScreenW = function() {
                      return ${spec.screenWidth};
                    };
                    const getEffScreenH = function() {
                      return ${spec.screenHeight};
                    };
                    const getEffOuterW = function() {
                      return ${spec.screenWidth};
                    };
                    const getEffOuterH = function() {
                      return ${spec.screenHeight};
                    };
                    const getEffInnerW = function() {
                      return ${spec.screenWidth};
                    };
                    const getEffInnerH = function() {
                      return $effInnerH;
                    };
                    if (typeof win.Screen !== 'undefined') {
                      const scrProto = win.Screen.prototype;
                      def(scrProto, 'width', getEffScreenW);
                      def(scrProto, 'height', getEffScreenH);
                      def(scrProto, 'availWidth', getEffScreenW);
                      def(scrProto, 'availHeight', getEffScreenH);
                      def(scrProto, 'availLeft', () => 0);
                      def(scrProto, 'availTop', () => 0);
                      def(scrProto, 'colorDepth', () => 24);
                      def(scrProto, 'pixelDepth', () => 24);
                      def(scrProto, 'orientation', () => ({
                        type: ${if (spec.isMobile) "'portrait-primary'" else "'landscape-primary'"},
                        angle: 0,
                        onchange: null,
                        lock: markNative(function() { return (win.Promise || Promise).resolve(); }, 'lock'),
                        unlock: markNative(function() {}, 'unlock'),
                        addEventListener: markNative(function() {}, 'addEventListener'),
                        removeEventListener: markNative(function() {}, 'removeEventListener')
                      }));
                    }
                    def(win, 'devicePixelRatio', () => ${spec.devicePixelRatio});
                    def(win, 'outerWidth', getEffOuterW);
                    def(win, 'outerHeight', getEffOuterH);
                    def(win, 'innerWidth', getEffInnerW);
                    def(win, 'innerHeight', getEffInnerH);
                    def(win, 'screenX', () => 0);
                    def(win, 'screenY', () => 0);
                    def(win, 'screenLeft', () => 0);
                    def(win, 'screenTop', () => 0);

                    if (typeof win.matchMedia === 'function') {
                      const origMatchMedia = win.matchMedia.bind(win);
                      const spoofingDpr = ${spec.devicePixelRatio};
                      const supportsP3Gamut = ${spec.fidelity.codecProfile.supportsWideGamutP3};
                      const supportsHdrDisplay = ${spec.fidelity.codecProfile.supportsHdr10};

                      const evalSingleFeature = function(clauseRaw) {
                        const qStr = clauseRaw.trim().toLowerCase();
                        const innerMatch = qStr.match(/^\(\s*([^:)]+?)(?:\s*:\s*([^)]+?))?\s*\)$/);
                        if (!innerMatch) return null;
                        const feat = innerMatch[1].trim();
                        const rawVal = (innerMatch[2] || '').trim();
                        const spoofingW = getEffScreenW();
                        const spoofingH = getEffScreenH();
                        const viewW = (win.innerWidth && win.innerWidth > 0) ? win.innerWidth : spoofingW;
                        const viewH = (win.innerHeight && win.innerHeight > 0) ? win.innerHeight : spoofingH;

                        if (feat === 'device-width') {
                          const px = parseFloat(rawVal);
                          return Number.isFinite(px) ? (spoofingW === px) : null;
                        }
                        if (feat === 'width') {
                          const px = parseFloat(rawVal);
                          return Number.isFinite(px) ? (viewW === px) : null;
                        }
                        if (feat === 'min-device-width') {
                          const px = parseFloat(rawVal);
                          return Number.isFinite(px) ? (spoofingW >= px) : null;
                        }
                        if (feat === 'min-width') {
                          const px = parseFloat(rawVal);
                          return Number.isFinite(px) ? (viewW >= px) : null;
                        }
                        if (feat === 'max-device-width') {
                          const px = parseFloat(rawVal);
                          return Number.isFinite(px) ? (spoofingW <= px) : null;
                        }
                        if (feat === 'max-width') {
                          const px = parseFloat(rawVal);
                          return Number.isFinite(px) ? (viewW <= px) : null;
                        }
                        if (feat === 'device-height') {
                          const px = parseFloat(rawVal);
                          return Number.isFinite(px) ? (spoofingH === px) : null;
                        }
                        if (feat === 'height') {
                          const px = parseFloat(rawVal);
                          return Number.isFinite(px) ? (viewH === px) : null;
                        }
                        if (feat === 'min-device-height') {
                          const px = parseFloat(rawVal);
                          return Number.isFinite(px) ? (spoofingH >= px) : null;
                        }
                        if (feat === 'min-height') {
                          const px = parseFloat(rawVal);
                          return Number.isFinite(px) ? (viewH >= px) : null;
                        }
                        if (feat === 'max-device-height') {
                          const px = parseFloat(rawVal);
                          return Number.isFinite(px) ? (spoofingH <= px) : null;
                        }
                        if (feat === 'max-height') {
                          const px = parseFloat(rawVal);
                          return Number.isFinite(px) ? (viewH <= px) : null;
                        }
                        if (feat === 'orientation') {
                          const isPortrait = spoofingH >= spoofingW;
                          if (rawVal === 'portrait') return isPortrait;
                          if (rawVal === 'landscape') return !isPortrait;
                        }
                        if (feat === '-webkit-min-device-pixel-ratio') {
                          const v = parseFloat(rawVal);
                          return Number.isFinite(v) ? (spoofingDpr >= v - 0.001) : null;
                        }
                        if (feat === '-webkit-max-device-pixel-ratio') {
                          const v = parseFloat(rawVal);
                          return Number.isFinite(v) ? (spoofingDpr <= v + 0.001) : null;
                        }
                        if (feat === '-webkit-device-pixel-ratio') {
                          const v = parseFloat(rawVal);
                          return Number.isFinite(v) ? (Math.abs(spoofingDpr - v) < 0.01) : null;
                        }
                        if (feat === 'resolution' || feat === 'min-resolution' || feat === 'max-resolution') {
                          const rm = rawVal.match(/^([0-9.]+)(dppx|dpi|x)$/);
                          if (rm) {
                            const targetVal = rm[2] === 'dpi' ? (parseFloat(rm[1]) / 96.0) : parseFloat(rm[1]);
                            if (feat === 'min-resolution') return spoofingDpr >= targetVal - 0.001;
                            if (feat === 'max-resolution') return spoofingDpr <= targetVal + 0.001;
                            return Math.abs(spoofingDpr - targetVal) < 0.01;
                          }
                        }
                        if (feat === 'pointer' || feat === 'any-pointer') {
                          if (rawVal === 'coarse') return spoofingMobile;
                          if (rawVal === 'fine') return !spoofingMobile;
                          if (rawVal === 'none') return false;
                        }
                        if (feat === 'hover' || feat === 'any-hover') {
                          if (rawVal === 'none') return spoofingMobile;
                          if (rawVal === 'hover') return !spoofingMobile;
                        }
                        if (feat === 'color-gamut') {
                          if (rawVal === 'p3') return supportsP3Gamut;
                          if (rawVal === 'srgb') return true;
                          if (rawVal === 'rec2020') return false;
                        }
                        if (feat === 'dynamic-range' || feat === 'video-dynamic-range') {
                          if (rawVal === 'high') return supportsHdrDisplay;
                          if (rawVal === 'standard') return !supportsHdrDisplay;
                        }
                        if (feat === 'color') {
                          return rawVal ? (parseInt(rawVal, 10) === 8) : true;
                        }
                        if (feat === 'min-color') {
                          const c = parseInt(rawVal, 10);
                          return Number.isFinite(c) ? (8 >= c) : null;
                        }
                        if (feat === 'monochrome') {
                          return rawVal ? (parseInt(rawVal, 10) === 0) : false;
                        }
                        if (feat === 'prefers-color-scheme') {
                          if (rawVal === 'light') return true;
                          if (rawVal === 'dark') return false;
                        }
                        if (feat === 'prefers-reduced-motion') {
                          if (rawVal === 'no-preference') return true;
                          if (rawVal === 'reduce') return false;
                        }
                        if (feat === 'forced-colors') {
                          if (rawVal === 'none') return true;
                          if (rawVal === 'active') return false;
                        }
                        if (feat === 'inverted-colors') {
                          if (rawVal === 'none') return true;
                          if (rawVal === 'inverted') return false;
                        }
                        return null;
                      };

                      const evalScreenMetric = function(qStr) {
                        const branches = String(qStr || '').split(',').map(b => b.trim()).filter(Boolean);
                        if (branches.length === 0) return null;
                        let anyBranchKnown = false;
                        let anyBranchTrue = false;
                        for (let b = 0; b < branches.length; b++) {
                          let br = branches[b];
                          const isNot = br.toLowerCase().startsWith('not ');
                          if (isNot) br = br.slice(4).trim();
                          const featureTokens = br.match(/\([^)]+\)/g);
                          if (!featureTokens || featureTokens.length === 0) continue;
                          let branchKnown = false;
                          let branchMatched = true;
                          for (let i = 0; i < featureTokens.length; i++) {
                            const res = evalSingleFeature(featureTokens[i]);
                            if (res !== null) {
                              branchKnown = true;
                              if (!res) branchMatched = false;
                            }
                          }
                          if (branchKnown) {
                            anyBranchKnown = true;
                            const effective = isNot ? !branchMatched : branchMatched;
                            if (effective) anyBranchTrue = true;
                          }
                        }
                        return anyBranchKnown ? anyBranchTrue : null;
                      };

                      win.matchMedia = markNative(function(query) {
                        const mql = origMatchMedia(query);
                        const overrideMatch = typeof query === 'string' ? evalScreenMetric(query.trim()) : null;
                        if (overrideMatch !== null && mql) {
                          try {
                            Object.defineProperty(mql, 'matches', { get: markNative(() => overrideMatch, 'get matches'), configurable: true });
                          } catch (_) {}
                        }
                        return mql;
                      }, 'matchMedia');
                    }

                    // Original ROM storage quota matching selected device capacity with per-browser unique usage
                    if (win.navigator && win.navigator.storage && typeof win.navigator.storage.estimate === 'function') {
                      const romBytes = ${spec.romGb} * 1073741824;
                      const quotaBytes = Math.round(romBytes * 0.72);
                      const usagePct = 0.018 + ((${spec.canvasPixelSeed} % 79) / 1000.0);
                      const usageBytes = Math.round(romBytes * usagePct);
                      const idbRatio = 0.25 + ((${spec.canvasDeltaR} % 30) / 100.0);
                      win.navigator.storage.estimate = markNative(function() {
                        return (win.Promise || Promise).resolve({
                          quota: quotaBytes,
                          usage: usageBytes,
                          usageDetails: {
                            indexedDB: Math.round(usageBytes * idbRatio),
                            caches: Math.round(usageBytes * (1.0 - idbRatio))
                          }
                        });
                      }, 'estimate');
                    }

                    // Timezone & locale spoofing matched to active IP with true ICU DST transitions
                    const targetTzId = "$tzIdEsc";
                    const targetTzOffsetFallback = $tzOffsetMin;
                    const targetTzLongFallback = "$tzLongEsc";
                    const isEmptyLocArg = function(loc) {
                      return loc === undefined || loc === null || (Array.isArray(loc) && loc.length === 0);
                    };
                    if (targetTzId) {
                      try {
                        const WinIntl = win.Intl;
                        const OrigDateTimeFormat = (WinIntl && WinIntl.DateTimeFormat) ? WinIntl.DateTimeFormat : null;
                        if (WinIntl && OrigDateTimeFormat) {
                          const WrappedDateTimeFormat = function(locales, options) {
                            const useLoc = isEmptyLocArg(locales) ? '$targetLocaleEsc' : locales;
                            const hasTz = options && typeof options === 'object' && options.timeZone;
                            const merged = hasTz ? options : Object.assign({}, options || {}, { timeZone: targetTzId });
                            try {
                              return new OrigDateTimeFormat(useLoc, merged);
                            } catch (_) {
                              return new OrigDateTimeFormat(locales, options);
                            }
                          };
                          WrappedDateTimeFormat.prototype = OrigDateTimeFormat.prototype;
                          if (typeof OrigDateTimeFormat.supportedLocalesOf === 'function') {
                            WrappedDateTimeFormat.supportedLocalesOf = markNative(
                              OrigDateTimeFormat.supportedLocalesOf.bind(OrigDateTimeFormat),
                              'supportedLocalesOf'
                            );
                          }
                          markNative(WrappedDateTimeFormat, 'DateTimeFormat');
                          try {
                            Object.defineProperty(WinIntl, 'DateTimeFormat', {
                              value: WrappedDateTimeFormat,
                              writable: true,
                              configurable: true
                            });
                          } catch (_) {}
                        }

                        const OrigDate = win.Date;
                        if (OrigDate && OrigDate.prototype) {
                          const origGetTimezoneOffset = OrigDate.prototype.getTimezoneOffset;
                          const origDateToString = OrigDate.prototype.toString;
                          const origDateToTimeString = OrigDate.prototype.toTimeString;
                          const origDateToDateString = OrigDate.prototype.toDateString;
                          const origToLocaleString = OrigDate.prototype.toLocaleString;
                          const origToLocaleDateString = OrigDate.prototype.toLocaleDateString;
                          const origToLocaleTimeString = OrigDate.prototype.toLocaleTimeString;
                          const origGetFullYear = OrigDate.prototype.getFullYear;
                          const origGetMonth = OrigDate.prototype.getMonth;
                          const origGetDate = OrigDate.prototype.getDate;
                          const origGetDay = OrigDate.prototype.getDay;
                          const origGetHours = OrigDate.prototype.getHours;
                          const origGetMinutes = OrigDate.prototype.getMinutes;
                          const origGetSeconds = OrigDate.prototype.getSeconds;
                          const origSetFullYear = OrigDate.prototype.setFullYear;
                          const origSetMonth = OrigDate.prototype.setMonth;
                          const origSetDate = OrigDate.prototype.setDate;
                          const origSetHours = OrigDate.prototype.setHours;
                          const origSetMinutes = OrigDate.prototype.setMinutes;
                          const origSetSeconds = OrigDate.prototype.setSeconds;

                          const pad2 = n => (n < 10 ? '0' : '') + n;
                          const days = ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'];
                          const dayIdxMap = { Sun: 0, Mon: 1, Tue: 2, Wed: 3, Thu: 4, Fri: 5, Sat: 6 };
                          const months = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];

                          let partsFmt = null;
                          let longNameFmt = null;
                          try {
                            if (OrigDateTimeFormat) {
                              partsFmt = new OrigDateTimeFormat('en-US', {
                                timeZone: targetTzId,
                                weekday: 'short',
                                year: 'numeric',
                                month: '2-digit',
                                day: '2-digit',
                                hour: '2-digit',
                                minute: '2-digit',
                                second: '2-digit',
                                hour12: false,
                                hourCycle: 'h23'
                              });
                              longNameFmt = new OrigDateTimeFormat('en-US', {
                                timeZone: targetTzId,
                                timeZoneName: 'long'
                              });
                            }
                          } catch (_) {}

                          let lastWallSecBucket = NaN;
                          let lastWallParts = null;
                          const getWallParts = function(ms) {
                            if (!Number.isFinite(ms)) return null;
                            const secBucket = Math.floor(ms / 1000);
                            if (secBucket === lastWallSecBucket && lastWallParts !== null) {
                              return lastWallParts;
                            }
                            let res = null;
                            if (partsFmt && typeof partsFmt.formatToParts === 'function') {
                              try {
                                const parts = partsFmt.formatToParts(ms);
                                let year = 1970, month = 0, day = 1, hour = 0, minute = 0, second = 0, weekday = 0;
                                for (let i = 0; i < parts.length; i++) {
                                  const pt = parts[i];
                                  if (pt.type === 'year') year = parseInt(pt.value, 10);
                                  else if (pt.type === 'month') month = parseInt(pt.value, 10) - 1;
                                  else if (pt.type === 'day') day = parseInt(pt.value, 10);
                                  else if (pt.type === 'hour') hour = parseInt(pt.value, 10) % 24;
                                  else if (pt.type === 'minute') minute = parseInt(pt.value, 10);
                                  else if (pt.type === 'second') second = parseInt(pt.value, 10);
                                  else if (pt.type === 'weekday' && Object.prototype.hasOwnProperty.call(dayIdxMap, pt.value)) {
                                    weekday = dayIdxMap[pt.value];
                                  }
                                }
                                const msPart = ((ms % 1000) + 1000) % 1000;
                                const utcWallMs = OrigDate.UTC(year, month, day, hour, minute, second, msPart);
                                const offsetMin = Math.round((ms - utcWallMs) / 60000);
                                res = { year, month, day, hour, minute, second, weekday, offsetMin };
                              } catch (_) {}
                            }
                            if (res === null) {
                              const shifted = new OrigDate(ms - targetTzOffsetFallback * 60000);
                              res = {
                                year: shifted.getUTCFullYear(),
                                month: shifted.getUTCMonth(),
                                day: shifted.getUTCDate(),
                                hour: shifted.getUTCHours(),
                                minute: shifted.getUTCMinutes(),
                                second: shifted.getUTCSeconds(),
                                weekday: shifted.getUTCDay(),
                                offsetMin: targetTzOffsetFallback
                              };
                            }
                            lastWallSecBucket = secBucket;
                            lastWallParts = res;
                            return res;
                          };

                          const getLongTzName = function(ms) {
                            if (longNameFmt && typeof longNameFmt.formatToParts === 'function') {
                              try {
                                const parts = longNameFmt.formatToParts(ms);
                                for (let i = 0; i < parts.length; i++) {
                                  if (parts[i].type === 'timeZoneName' && parts[i].value) return parts[i].value;
                                }
                              } catch (_) {}
                            }
                            return targetTzLongFallback;
                          };

                          const resolveInstantFromWall = function(y, m, d, hh, mm, ss, msPart) {
                            const guessUtc = OrigDate.UTC(y, m, d, hh, mm, ss, msPart);
                            const p1 = getWallParts(guessUtc);
                            const off1 = p1 ? p1.offsetMin : targetTzOffsetFallback;
                            const cand1 = guessUtc + off1 * 60000;
                            const p2 = getWallParts(cand1);
                            const off2 = p2 ? p2.offsetMin : off1;
                            return guessUtc + off2 * 60000;
                          };

                          OrigDate.prototype.getTimezoneOffset = markNative(function() {
                            const t = this.getTime();
                            if (!Number.isFinite(t)) return origGetTimezoneOffset.call(this);
                            const p = getWallParts(t);
                            return p ? p.offsetMin : targetTzOffsetFallback;
                          }, 'getTimezoneOffset');

                          OrigDate.prototype.getFullYear = markNative(function() {
                            const p = getWallParts(this.getTime());
                            return p ? p.year : origGetFullYear.call(this);
                          }, 'getFullYear');

                          OrigDate.prototype.getYear = markNative(function() {
                            const p = getWallParts(this.getTime());
                            return p ? (p.year - 1900) : origGetFullYear.call(this) - 1900;
                          }, 'getYear');

                          OrigDate.prototype.getMonth = markNative(function() {
                            const p = getWallParts(this.getTime());
                            return p ? p.month : origGetMonth.call(this);
                          }, 'getMonth');

                          OrigDate.prototype.getDate = markNative(function() {
                            const p = getWallParts(this.getTime());
                            return p ? p.day : origGetDate.call(this);
                          }, 'getDate');

                          OrigDate.prototype.getDay = markNative(function() {
                            const p = getWallParts(this.getTime());
                            return p ? p.weekday : origGetDay.call(this);
                          }, 'getDay');

                          OrigDate.prototype.getHours = markNative(function() {
                            const p = getWallParts(this.getTime());
                            return p ? p.hour : origGetHours.call(this);
                          }, 'getHours');

                          OrigDate.prototype.getMinutes = markNative(function() {
                            const p = getWallParts(this.getTime());
                            return p ? p.minute : origGetMinutes.call(this);
                          }, 'getMinutes');

                          OrigDate.prototype.getSeconds = markNative(function() {
                            const p = getWallParts(this.getTime());
                            return p ? p.second : origGetSeconds.call(this);
                          }, 'getSeconds');

                          OrigDate.prototype.setHours = markNative(function(h, m, s, msArg) {
                            const p = getWallParts(this.getTime());
                            if (!p) return origSetHours.apply(this, arguments);
                            const nextMs = resolveInstantFromWall(
                              p.year, p.month, p.day, Number(h),
                              arguments.length >= 2 ? Number(m) : p.minute,
                              arguments.length >= 3 ? Number(s) : p.second,
                              arguments.length >= 4 ? Number(msArg) : this.getUTCMilliseconds()
                            );
                            return this.setTime(nextMs);
                          }, 'setHours');

                          OrigDate.prototype.setMinutes = markNative(function(m, s, msArg) {
                            const p = getWallParts(this.getTime());
                            if (!p) return origSetMinutes.apply(this, arguments);
                            const nextMs = resolveInstantFromWall(
                              p.year, p.month, p.day, p.hour, Number(m),
                              arguments.length >= 2 ? Number(s) : p.second,
                              arguments.length >= 3 ? Number(msArg) : this.getUTCMilliseconds()
                            );
                            return this.setTime(nextMs);
                          }, 'setMinutes');

                          OrigDate.prototype.setSeconds = markNative(function(s, msArg) {
                            const p = getWallParts(this.getTime());
                            if (!p) return origSetSeconds.apply(this, arguments);
                            const nextMs = resolveInstantFromWall(
                              p.year, p.month, p.day, p.hour, p.minute, Number(s),
                              arguments.length >= 2 ? Number(msArg) : this.getUTCMilliseconds()
                            );
                            return this.setTime(nextMs);
                          }, 'setSeconds');

                          OrigDate.prototype.setDate = markNative(function(d) {
                            const p = getWallParts(this.getTime());
                            if (!p) return origSetDate.apply(this, arguments);
                            const nextMs = resolveInstantFromWall(p.year, p.month, Number(d), p.hour, p.minute, p.second, this.getUTCMilliseconds());
                            return this.setTime(nextMs);
                          }, 'setDate');

                          OrigDate.prototype.setMonth = markNative(function(m, d) {
                            const p = getWallParts(this.getTime());
                            if (!p) return origSetMonth.apply(this, arguments);
                            const nextMs = resolveInstantFromWall(
                              p.year, Number(m), arguments.length >= 2 ? Number(d) : p.day,
                              p.hour, p.minute, p.second, this.getUTCMilliseconds()
                            );
                            return this.setTime(nextMs);
                          }, 'setMonth');

                          OrigDate.prototype.setFullYear = markNative(function(y, m, d) {
                            const p = getWallParts(this.getTime());
                            if (!p) return origSetFullYear.apply(this, arguments);
                            const nextMs = resolveInstantFromWall(
                              Number(y),
                              arguments.length >= 2 ? Number(m) : p.month,
                              arguments.length >= 3 ? Number(d) : p.day,
                              p.hour, p.minute, p.second, this.getUTCMilliseconds()
                            );
                            return this.setTime(nextMs);
                          }, 'setFullYear');

                          OrigDate.prototype.toDateString = markNative(function() {
                            const t = this.getTime();
                            if (!Number.isFinite(t)) return origDateToDateString.call(this);
                            const p = getWallParts(t);
                            return days[p.weekday] + ' ' + months[p.month] + ' ' + pad2(p.day) + ' ' + p.year;
                          }, 'toDateString');

                          OrigDate.prototype.toTimeString = markNative(function() {
                            const t = this.getTime();
                            if (!Number.isFinite(t)) return origDateToTimeString.call(this);
                            const p = getWallParts(t);
                            const absMin = Math.abs(p.offsetMin);
                            const gmtSign = p.offsetMin <= 0 ? '+' : '-';
                            const gmtStr = 'GMT' + gmtSign + pad2(Math.floor(absMin / 60)) + pad2(absMin % 60);
                            const tzLong = getLongTzName(t);
                            const tzSuffix = gmtStr + (tzLong ? ' (' + tzLong + ')' : '');
                            return pad2(p.hour) + ':' + pad2(p.minute) + ':' + pad2(p.second) + ' ' + tzSuffix;
                          }, 'toTimeString');

                          OrigDate.prototype.toString = markNative(function() {
                            const t = this.getTime();
                            if (!Number.isFinite(t)) return origDateToString.call(this);
                            return this.toDateString() + ' ' + this.toTimeString();
                          }, 'toString');

                          OrigDate.prototype.toLocaleString = markNative(function(locales, options) {
                            const useLoc = isEmptyLocArg(locales) ? '$targetLocaleEsc' : locales;
                            const merged = (options && options.timeZone) ? options : Object.assign({}, options || {}, { timeZone: targetTzId });
                            try { return origToLocaleString.call(this, useLoc, merged); } catch (_) { return origToLocaleString.apply(this, arguments); }
                          }, 'toLocaleString');

                          OrigDate.prototype.toLocaleDateString = markNative(function(locales, options) {
                            const useLoc = isEmptyLocArg(locales) ? '$targetLocaleEsc' : locales;
                            const merged = (options && options.timeZone) ? options : Object.assign({}, options || {}, { timeZone: targetTzId });
                            try { return origToLocaleDateString.call(this, useLoc, merged); } catch (_) { return origToLocaleDateString.apply(this, arguments); }
                          }, 'toLocaleDateString');

                          OrigDate.prototype.toLocaleTimeString = markNative(function(locales, options) {
                            const useLoc = isEmptyLocArg(locales) ? '$targetLocaleEsc' : locales;
                            const merged = (options && options.timeZone) ? options : Object.assign({}, options || {}, { timeZone: targetTzId });
                            try { return origToLocaleTimeString.call(this, useLoc, merged); } catch (_) { return origToLocaleTimeString.apply(this, arguments); }
                          }, 'toLocaleTimeString');

                          const WrappedDate = function Date(a, b, c, d, e, f, g) {
                            if (!(this instanceof WrappedDate)) {
                              return new OrigDate().toString();
                            }
                            if (arguments.length >= 2) {
                              const yr = Number(a);
                              const fullY = (yr >= 0 && yr <= 99) ? (1900 + yr) : yr;
                              const mo = Number(b);
                              const dy = arguments.length >= 3 ? Number(c) : 1;
                              const hr = arguments.length >= 4 ? Number(d) : 0;
                              const mn = arguments.length >= 5 ? Number(e) : 0;
                              const sc = arguments.length >= 6 ? Number(f) : 0;
                              const ms = arguments.length >= 7 ? Number(g) : 0;
                              return new OrigDate(resolveInstantFromWall(fullY, mo, dy, hr, mn, sc, ms));
                            }
                            if (arguments.length === 0) return new OrigDate();
                            return new OrigDate(a);
                          };
                          WrappedDate.prototype = OrigDate.prototype;
                          WrappedDate.now = OrigDate.now;
                          WrappedDate.parse = OrigDate.parse;
                          WrappedDate.UTC = OrigDate.UTC;
                          markNative(WrappedDate, 'Date');
                          try {
                            Object.defineProperty(win, 'Date', {
                              value: WrappedDate,
                              writable: true,
                              configurable: true
                            });
                          } catch (_) {}
                        }
                      } catch (_) {}
                    }

                    // Realistic ungranted media device stubs with randomized deviceIds & block capture
                    if (win.navigator && win.navigator.mediaDevices) {
                      const md = win.navigator.mediaDevices;
                      const DomEx = win.DOMException || DOMException;
                      const P = win.Promise || Promise;
                      if (typeof md.enumerateDevices === 'function') {
                        md.enumerateDevices = markNative(function() {
                          return P.resolve([
                            { deviceId: '${spec.audioMicId}', kind: 'audioinput', label: '', groupId: '${spec.mediaGroupId}', toJSON: function() { return this; } },
                            { deviceId: '${spec.cameraId}', kind: 'videoinput', label: '', groupId: '${spec.mediaGroupId}', toJSON: function() { return this; } },
                            { deviceId: '${spec.speakerId}', kind: 'audiooutput', label: '', groupId: '${spec.mediaGroupId}', toJSON: function() { return this; } }
                          ]);
                        }, 'enumerateDevices');
                      }
                      if (typeof md.getUserMedia === 'function') {
                        md.getUserMedia = markNative(function() {
                          return P.reject(new DomEx('Permission denied', 'NotAllowedError'));
                        }, 'getUserMedia');
                      }
                      if (typeof md.getDisplayMedia === 'function') {
                        md.getDisplayMedia = markNative(function() {
                          return P.reject(new DomEx('Permission denied', 'NotAllowedError'));
                        }, 'getDisplayMedia');
                      }
                    }

                    if (win.navigator && win.navigator.permissions && typeof win.navigator.permissions.query === 'function') {
                      const origPermQuery = win.navigator.permissions.query.bind(win.navigator.permissions);
                      const P = win.Promise || Promise;
                      win.navigator.permissions.query = markNative(function(desc) {
                        const name = desc && desc.name ? String(desc.name).toLowerCase() : '';
                        if (name === 'geolocation') {
                          const st = {
                            name: 'geolocation',
                            onchange: null,
                            _listeners: [],
                            addEventListener: markNative(function(type, fn) {
                              if (type === 'change' && typeof fn === 'function') st._listeners.push(fn);
                            }, 'addEventListener'),
                            removeEventListener: markNative(function(type, fn) {
                              st._listeners = st._listeners.filter(function(x) { return x !== fn; });
                            }, 'removeEventListener')
                          };
                          Object.defineProperty(st, 'state', { get: markNative(() => geoPermState, 'get state'), configurable: true });
                          geoPermStatusRefs.push(st);
                          return P.resolve(st);
                        }
                        if (name === 'camera' || name === 'microphone' || name === 'notifications' ||
                            name === 'accelerometer' || name === 'gyroscope' || name === 'magnetometer' ||
                            name === 'ambient-light-sensor' || name === 'midi' ||
                            name === 'clipboard-read' || name === 'clipboard-write' ||
                            name === 'persistent-storage' || name === 'background-sync') {
                          return P.resolve({ state: 'prompt', onchange: null, addEventListener: function() {}, removeEventListener: function() {} });
                        }
                        return origPermQuery(desc);
                      }, 'query');
                    }

                    // Isolate Gamepads list so USB/Bluetooth controllers cannot correlate across browsers
                    if (navProto && ('getGamepads' in navProto || 'getGamepads' in win.navigator)) {
                      const spoofGetGamepads = markNative(function() {
                        return ${if (isAppleSafari) "[]" else "[null, null, null, null]"};
                      }, 'getGamepads');
                      try {
                        Object.defineProperty(navProto, 'getGamepads', { value: spoofGetGamepads, enumerable: true, configurable: true });
                      } catch (_) {
                        try { win.navigator.getGamepads = spoofGetGamepads; } catch (__) {}
                      }
                    }

                    // Mask Widevine / PlayReady EME CDM probes so hardware security level, codecs & persistent license capabilities cannot leak across profiles
                    if (navProto && ('requestMediaKeySystemAccess' in navProto || 'requestMediaKeySystemAccess' in win.navigator)) {
                      const P = win.Promise || Promise;
                      const DomEx = win.DOMException || DOMException;
                      const allowWidevine = ${!(isAppleSafari || (isFirefox && isIos))};
                      const widevineHwCapable = $supportsWidevineL1;
                      const cdmCaps = {
                        hevc: ${spec.fidelity.codecProfile.supportsHevc},
                        vp9: ${spec.fidelity.codecProfile.supportsVp9},
                        av1: ${spec.fidelity.codecProfile.supportsAv1Hw || spec.fidelity.codecProfile.supportsAv1Sw}
                      };
                      let emeSessionSeq = 0;

                      const isCodecSupportedByProfile = function(contentType) {
                        const ct = String(contentType || '').toLowerCase();
                        if (!ct) return true;
                        if (ct.indexOf('av01') !== -1 || ct.indexOf('av1') !== -1) return cdmCaps.av1;
                        if (ct.indexOf('hev1') !== -1 || ct.indexOf('hvc1') !== -1 || ct.indexOf('hevc') !== -1) return cdmCaps.hevc;
                        if (ct.indexOf('vp09') !== -1 || ct.indexOf('vp9') !== -1) return cdmCaps.vp9;
                        return true;
                      };

                      const filterEmeCapList = function(caps, isVideo) {
                        if (!Array.isArray(caps) || caps.length === 0) return [];
                        const out = [];
                        for (let i = 0; i < caps.length; i++) {
                          const c = caps[i] || {};
                          if (!isCodecSupportedByProfile(c.contentType)) continue;
                          const rob = String(c.robustness || '');
                          if (!widevineHwCapable && (rob === 'HW_SECURE_ALL' || rob === 'HW_SECURE_CRYPTO' || rob === 'HW_SECURE_DECODE')) {
                            continue;
                          }
                          out.push({
                            contentType: c.contentType || (isVideo ? 'video/mp4; codecs="avc1.42E01E"' : 'audio/mp4; codecs="mp4a.40.2"'),
                            robustness: widevineHwCapable ? (rob || 'SW_SECURE_CRYPTO') : (rob === 'SW_SECURE_DECODE' ? 'SW_SECURE_DECODE' : 'SW_SECURE_CRYPTO'),
                            encryptionScheme: c.encryptionScheme || 'cenc'
                          });
                        }
                        return out;
                      };

                      const wrappedReqEme = markNative(function(keySystem, supportedConfigurations) {
                        const ks = String(keySystem || '').trim();
                        const ksLower = ks.toLowerCase();
                        if (!ks || (!allowWidevine && (ksLower.indexOf('widevine') !== -1 || ksLower.indexOf('playready') !== -1))) {
                          return P.reject(new DomEx('Unsupported keySystem or supportedConfigurations.', 'NotSupportedError'));
                        }
                        if (ksLower.indexOf('widevine') === -1 && ksLower.indexOf('clearkey') === -1 &&
                            !(${isAppleSafari} && ksLower.indexOf('com.apple.fps') !== -1)) {
                          return P.reject(new DomEx('Unsupported keySystem or supportedConfigurations.', 'NotSupportedError'));
                        }
                        const configs = Array.isArray(supportedConfigurations) ? supportedConfigurations : [];
                        if (configs.length === 0) {
                          return P.reject(new DomEx('Supported configurations list is empty.', 'TypeError'));
                        }

                        let pickedConfig = null;
                        for (let i = 0; i < configs.length; i++) {
                          const cfg = configs[i] || {};
                          if (cfg.persistentState === 'required' || cfg.distinctiveIdentifier === 'required') continue;
                          const sTypes = Array.isArray(cfg.sessionTypes) && cfg.sessionTypes.length > 0 ? cfg.sessionTypes : ['temporary'];
                          const nonPersistTypes = sTypes.filter(function(st) { return st === 'temporary'; });
                          if (nonPersistTypes.length === 0) continue;

                          const hadVideo = Array.isArray(cfg.videoCapabilities) && cfg.videoCapabilities.length > 0;
                          const hadAudio = Array.isArray(cfg.audioCapabilities) && cfg.audioCapabilities.length > 0;
                          const filteredVideo = filterEmeCapList(cfg.videoCapabilities, true);
                          const filteredAudio = filterEmeCapList(cfg.audioCapabilities, false);
                          if ((hadVideo && filteredVideo.length === 0) || (hadAudio && filteredAudio.length === 0)) continue;
                          if (!hadVideo && !hadAudio) continue;

                          pickedConfig = {
                            label: cfg.label || '',
                            initDataTypes: Array.isArray(cfg.initDataTypes) && cfg.initDataTypes.length > 0 ? cfg.initDataTypes.slice() : ['cenc'],
                            audioCapabilities: filteredAudio,
                            videoCapabilities: filteredVideo,
                            distinctiveIdentifier: 'not-allowed',
                            persistentState: 'not-allowed',
                            sessionTypes: ['temporary']
                          };
                          break;
                        }

                        if (!pickedConfig) {
                          return P.reject(new DomEx('Unsupported keySystem or supportedConfigurations.', 'NotSupportedError'));
                        }

                        const virtualAccess = {
                          keySystem: ks,
                          getConfiguration: markNative(function() {
                            return Object.assign({}, pickedConfig, {
                              initDataTypes: pickedConfig.initDataTypes.slice(),
                              audioCapabilities: pickedConfig.audioCapabilities.map(function(x) { return Object.assign({}, x); }),
                              videoCapabilities: pickedConfig.videoCapabilities.map(function(x) { return Object.assign({}, x); }),
                              sessionTypes: pickedConfig.sessionTypes.slice()
                            });
                          }, 'getConfiguration'),
                          createMediaKeys: markNative(function() {
                            return P.resolve({
                              setServerCertificate: markNative(function() { return P.resolve(false); }, 'setServerCertificate'),
                              getStatusForPolicy: markNative(function() { return P.resolve('usable'); }, 'getStatusForPolicy'),
                              createSession: markNative(function() {
                                const sid = 'blast_' + ${spec.canvasPixelSeed} + '_' + (++emeSessionSeq);
                                return {
                                  sessionId: sid,
                                  expiration: NaN,
                                  closed: new P(function() {}),
                                  keyStatuses: new Map(),
                                  onkeystatuseschange: null,
                                  onmessage: null,
                                  generateRequest: markNative(function() { return P.resolve(); }, 'generateRequest'),
                                  load: markNative(function() { return P.resolve(false); }, 'load'),
                                  update: markNative(function() { return P.resolve(); }, 'update'),
                                  close: markNative(function() { return P.resolve(); }, 'close'),
                                  remove: markNative(function() { return P.resolve(); }, 'remove'),
                                  addEventListener: markNative(function() {}, 'addEventListener'),
                                  removeEventListener: markNative(function() {}, 'removeEventListener')
                                };
                              }, 'createSession')
                            });
                          }, 'createMediaKeys')
                        };
                        return P.resolve(virtualAccess);
                      }, 'requestMediaKeySystemAccess');
                      try {
                        Object.defineProperty(navProto, 'requestMediaKeySystemAccess', { value: wrappedReqEme, enumerable: true, configurable: true });
                      } catch (_) {
                        try { win.navigator.requestMediaKeySystemAccess = wrappedReqEme; } catch (__) {}
                      }
                    }

                    // Realistic spoofed WebGL GPU vendor, renderer, limits & seeded pixel variation
                    const glMaxTex = ${if (isAppleSafari) 4096 else 16384};
                    const glMaxRb = ${if (isAppleSafari) 4096 else 16384};
                    const pxSeed = ${spec.canvasPixelSeed};
                    const webglOrigPreserveMap = new WeakMap();

                    const patchCanvasGetContext = function(canvasProto) {
                      if (!canvasProto || typeof canvasProto.getContext !== 'function') return;
                      const origGetCtx = canvasProto.getContext;
                      canvasProto.getContext = markNative(function(ctxType, attrs) {
                        const typeLower = String(ctxType || '').toLowerCase();
                        if (typeLower === 'webgl' || typeLower === 'webgl2' || typeLower === 'experimental-webgl') {
                          const origPreserve = Boolean(attrs && attrs.preserveDrawingBuffer);
                          const patchedAttrs = Object.assign({}, attrs || {}, { preserveDrawingBuffer: true });
                          const glCtx = origGetCtx.call(this, ctxType, patchedAttrs);
                          if (glCtx && !webglOrigPreserveMap.has(glCtx)) {
                            webglOrigPreserveMap.set(glCtx, origPreserve);
                          }
                          return glCtx;
                        }
                        return origGetCtx.apply(this, arguments);
                      }, 'getContext');
                    };
                    if (typeof win.HTMLCanvasElement !== 'undefined') patchCanvasGetContext(win.HTMLCanvasElement.prototype);
                    if (typeof win.OffscreenCanvas !== 'undefined') patchCanvasGetContext(win.OffscreenCanvas.prototype);

                    const applyWebGlBufferNoise = function(pixels) {
                      if (!pixels || pixels.length < 16 || typeof pixels[0] !== 'number') return;
                      const step = Math.max(4, Math.floor(pixels.length / 256) * 4);
                      let firstR = -1, firstG = -1, firstB = -1;
                      let hasVariation = false;
                      let hasAlphaZero = false;
                      for (let i = 0; i + 3 < pixels.length; i += step) {
                        const a = pixels[i + 3];
                        if (a === 0) {
                          hasAlphaZero = true;
                        } else if (a > 0) {
                          if (firstR === -1) {
                            firstR = pixels[i]; firstG = pixels[i + 1]; firstB = pixels[i + 2];
                          } else if (pixels[i] !== firstR || pixels[i + 1] !== firstG || pixels[i + 2] !== firstB) {
                            hasVariation = true;
                            break;
                          }
                        }
                      }
                      if (pixels.length <= 64 && !hasVariation && !hasAlphaZero) return;
                      let changed = 0;
                      for (let i = 0; i + 3 < pixels.length; i += step) {
                        if (pixels[i + 3] > 0) {
                          const mix = (pxSeed + i) % 7;
                          pixels[i] = (pixels[i] ^ (((${spec.canvasDeltaR} + mix) & 3) || 1)) & 255;
                          pixels[i + 1] = (pixels[i + 1] ^ (((${spec.canvasDeltaG} + mix) & 3) || 1)) & 255;
                          pixels[i + 2] = (pixels[i + 2] ^ (((${spec.canvasDeltaB} + mix) & 3) || 1)) & 255;
                          changed++;
                        }
                      }
                      if (changed === 0) {
                        const scanLimit = Math.min(pixels.length - 3, 131072);
                        for (let i = 0; i < scanLimit && changed < 16; i += 4) {
                          if (pixels[i + 3] > 0) {
                            const mix = (pxSeed + i) % 7;
                            pixels[i] = (pixels[i] ^ (((${spec.canvasDeltaR} + mix) & 3) || 1)) & 255;
                            pixels[i + 1] = (pixels[i + 1] ^ (((${spec.canvasDeltaG} + mix) & 3) || 1)) & 255;
                            pixels[i + 2] = (pixels[i + 2] ^ (((${spec.canvasDeltaB} + mix) & 3) || 1)) & 255;
                            changed++;
                          }
                        }
                      }
                    };

                    const maskWebGl = function(proto, isWebGl2) {
                      if (!proto) return;
                      if (proto.getContextAttributes) {
                        const origGetCtxAttrs = proto.getContextAttributes;
                        proto.getContextAttributes = markNative(function() {
                          const res = origGetCtxAttrs.apply(this, arguments);
                          if (res && webglOrigPreserveMap.has(this)) {
                            return Object.assign({}, res, { preserveDrawingBuffer: webglOrigPreserveMap.get(this) });
                          }
                          return res;
                        }, 'getContextAttributes');
                      }
                      if (proto.getParameter) {
                        const origParam = proto.getParameter;
                        proto.getParameter = markNative(function(param) {
                          if (param === 0x9245) return "$gpuVendorEsc";
                          if (param === 0x9246) return "$gpuRendererEsc";
                          if (param === 0x1F00) return "$gpuVendorEsc";
                          if (param === 0x1F01) return "$gpuRendererEsc";
                          if (param === 0x1F02) return isWebGl2 ? "$webgl2VersionStr" : "$webglVersionStr";
                          if (param === 0x8B8C) return isWebGl2 ? "$webgl2GlslStr" : "$webglGlslStr";
                          if (param === 0x0D33) return glMaxTex;
                          if (param === 0x84E8) return glMaxRb;
                          if (param === 0x0D3A) return new Int32Array([glMaxTex, glMaxTex]);
                          if (param === 0x846E) return new Float32Array([1, 1]);
                          return origParam.apply(this, arguments);
                        }, 'getParameter');
                      }
                      if (proto.getExtension) {
                        const origGetExt = proto.getExtension;
                        proto.getExtension = markNative(function(name) {
                          const ext = origGetExt.apply(this, arguments);
                          if (name === 'WEBGL_debug_renderer_info' && !ext) {
                            return { UNMASKED_VENDOR_WEBGL: 0x9245, UNMASKED_RENDERER_WEBGL: 0x9246 };
                          }
                          return ext;
                        }, 'getExtension');
                      }
                      if (proto.getSupportedExtensions) {
                        const origSupExt = proto.getSupportedExtensions;
                        proto.getSupportedExtensions = markNative(function() {
                          const exts = origSupExt.apply(this, arguments);
                          if (Array.isArray(exts) && exts.indexOf('WEBGL_debug_renderer_info') === -1) {
                            exts.push('WEBGL_debug_renderer_info');
                          }
                          return exts;
                        }, 'getSupportedExtensions');
                      }
                      if (proto.readPixels) {
                        const origReadPixels = proto.readPixels;
                        proto.readPixels = markNative(function(x, y, width, height, format, type, pixels) {
                          const res = origReadPixels.apply(this, arguments);
                          try {
                            applyWebGlBufferNoise(pixels);
                          } catch (_) {}
                          return res;
                        }, 'readPixels');
                      }
                    };
                    if (typeof win.WebGLRenderingContext !== 'undefined') maskWebGl(win.WebGLRenderingContext.prototype, false);
                    if (typeof win.WebGL2RenderingContext !== 'undefined') maskWebGl(win.WebGL2RenderingContext.prototype, true);

                    // Alpha-safe deterministic Canvas 2D pixel + text metrics perturbation (preserves known-pixel solid probes)
                    const applyPixelNoise = function(data) {
                      if (!data || data.length < 64) return;
                      const step = Math.max(4, Math.floor(data.length / 256) * 4);
                      let firstR = -1, firstG = -1, firstB = -1;
                      let hasVariation = false;
                      for (let i = 0; i + 3 < data.length; i += step) {
                        if (data[i + 3] > 0) {
                          if (firstR === -1) {
                            firstR = data[i]; firstG = data[i + 1]; firstB = data[i + 2];
                          } else if (data[i] !== firstR || data[i + 1] !== firstG || data[i + 2] !== firstB) {
                            hasVariation = true;
                            break;
                          }
                        }
                      }
                      if (!hasVariation) return;
                      let changed = false;
                      for (let i = 0; i + 3 < data.length; i += step) {
                        if (data[i + 3] > 0) {
                          const mix = (pxSeed + i) % 5;
                          data[i] = (data[i] ^ ((${spec.canvasDeltaR} + mix) & 3)) & 255;
                          data[i + 1] = (data[i + 1] ^ ((${spec.canvasDeltaG} + mix) & 3)) & 255;
                          data[i + 2] = (data[i + 2] ^ ((${spec.canvasDeltaB} + mix) & 3)) & 255;
                          changed = true;
                        }
                      }
                      if (!changed) {
                        const scanLimit = Math.min(data.length - 3, 65536);
                        for (let i = 0; i < scanLimit; i += 4) {
                          if (data[i + 3] > 0) {
                            data[i] = (data[i] ^ (${spec.canvasDeltaR} & 3)) & 255;
                            data[i + 1] = (data[i + 1] ^ (${spec.canvasDeltaG} & 3)) & 255;
                            data[i + 2] = (data[i + 2] ^ (${spec.canvasDeltaB} & 3)) & 255;
                            break;
                          }
                        }
                      }
                    };
                    let origGetImg2d = null;
                    if (typeof win.CanvasRenderingContext2D !== 'undefined') {
                      const c2dProto = win.CanvasRenderingContext2D.prototype;
                      if (c2dProto.getImageData) {
                        origGetImg2d = c2dProto.getImageData;
                        c2dProto.getImageData = markNative(function(sx, sy, sw, sh) {
                          const img = origGetImg2d.apply(this, arguments);
                          if (img && img.data) applyPixelNoise(img.data);
                          return img;
                        }, 'getImageData');
                      }
                      if (c2dProto.measureText) {
                        const origMeasureText = c2dProto.measureText;
                        const textJitter = (${spec.canvasDeltaR} * 0.00013 + ${spec.canvasDeltaG} * 0.000017) * ${spec.audioNoiseSign};
                        c2dProto.measureText = markNative(function(text) {
                          const metrics = origMeasureText.apply(this, arguments);
                          try {
                            if (text !== undefined && text !== null && String(text).length > 0 && metrics && typeof metrics.width === 'number' && metrics.width > 0) {
                              const baseW = metrics.width;
                              Object.defineProperty(metrics, 'width', {
                                get: markNative(() => baseW + textJitter, 'get width'),
                                configurable: true
                              });
                            }
                          } catch (_) {}
                          return metrics;
                        }, 'measureText');
                      }
                    }
                    if (typeof win.OffscreenCanvasRenderingContext2D !== 'undefined' && win.OffscreenCanvasRenderingContext2D.prototype.getImageData) {
                      const origOffGetImg = win.OffscreenCanvasRenderingContext2D.prototype.getImageData;
                      win.OffscreenCanvasRenderingContext2D.prototype.getImageData = markNative(function(sx, sy, sw, sh) {
                        const img = origOffGetImg.apply(this, arguments);
                        if (img && img.data) applyPixelNoise(img.data);
                        return img;
                      }, 'getImageData');
                    }
                    const createNoisyCanvasClone = function(canvas) {
                      try {
                        if (!canvas || canvas.width <= 0 || canvas.height <= 0) return null;
                        if (canvas.width > 2048 || canvas.height > 2048) return null;
                        const doc = canvas.ownerDocument || win.document;
                        if (!doc) return null;
                        const w = canvas.width;
                        const h = canvas.height;
                        const ctx2d = canvas.getContext('2d');
                        if (ctx2d && origGetImg2d) {
                          const clone = doc.createElement('canvas');
                          clone.width = w;
                          clone.height = h;
                          const cloneCtx = clone.getContext('2d');
                          if (!cloneCtx) return null;
                          const img = origGetImg2d.call(ctx2d, 0, 0, w, h);
                          applyPixelNoise(img.data);
                          cloneCtx.putImageData(img, 0, 0);
                          return clone;
                        }
                        const gl = canvas.getContext('webgl2') || canvas.getContext('webgl') || canvas.getContext('experimental-webgl');
                        if (gl && typeof gl.readPixels === 'function') {
                          const rawBuf = new Uint8Array(w * h * 4);
                          gl.readPixels(0, 0, w, h, gl.RGBA, gl.UNSIGNED_BYTE, rawBuf);
                          let hasPixels = false;
                          for (let i = 3; i < rawBuf.length; i += 4) {
                            if (rawBuf[i] > 0) { hasPixels = true; break; }
                          }
                          if (!hasPixels) return null;
                          const clone = doc.createElement('canvas');
                          clone.width = w;
                          clone.height = h;
                          const cloneCtx = clone.getContext('2d');
                          if (!cloneCtx) return null;
                          const img = cloneCtx.createImageData(w, h);
                          const dst = img.data;
                          const rowBytes = w * 4;
                          for (let y = 0; y < h; y++) {
                            const srcRow = (h - 1 - y) * rowBytes;
                            const dstRow = y * rowBytes;
                            dst.set(rawBuf.subarray(srcRow, srcRow + rowBytes), dstRow);
                          }
                          applyWebGlBufferNoise(dst);
                          cloneCtx.putImageData(img, 0, 0);
                          return clone;
                        }
                        return null;
                      } catch (_) {
                        return null;
                      }
                    };
                    if (typeof win.HTMLCanvasElement !== 'undefined') {
                      const hcProto = win.HTMLCanvasElement.prototype;
                      const origToDataUrl = hcProto.toDataURL;
                      hcProto.toDataURL = markNative(function() {
                        const clone = createNoisyCanvasClone(this);
                        return origToDataUrl.apply(clone || this, arguments);
                      }, 'toDataURL');
                      if (hcProto.toBlob) {
                        const origToBlob = hcProto.toBlob;
                        hcProto.toBlob = markNative(function() {
                          const clone = createNoisyCanvasClone(this);
                          return origToBlob.apply(clone || this, arguments);
                        }, 'toBlob');
                      }
                    }

                    // Deterministic per-browser DOMRect / ClientRects micro-variation (preserves fixed integer CSS boxes)
                    const rxNoise = ${spec.rectNoiseX};
                    const ryNoise = ${spec.rectNoiseY};
                    const DomRectCtor = win.DOMRect || DOMRect;
                    const jitterDomRect = function(rect, preserveFixedInt) {
                      if (!rect || rect.width === 0 || rect.height === 0) return rect;
                      if (preserveFixedInt && Number.isInteger(rect.width) && Number.isInteger(rect.height)) {
                        return rect;
                      }
                      try {
                        const l = rect.left + rxNoise;
                        const t = rect.top + ryNoise;
                        const w = rect.width + rxNoise;
                        const h = rect.height + ryNoise;
                        return new DomRectCtor(l, t, w, h);
                      } catch (_) {
                        return rect;
                      }
                    };
                    let adjustFontDomRect = null;
                    if (typeof win.Element !== 'undefined' && win.Element.prototype.getBoundingClientRect) {
                      const origElRect = win.Element.prototype.getBoundingClientRect;
                      win.Element.prototype.getBoundingClientRect = markNative(function() {
                        const rect = origElRect.apply(this, arguments);
                        if (rect && win.document && this === win.document.documentElement) {
                          try {
                            return new DomRectCtor(rect.left, rect.top, getEffInnerW(), rect.height);
                          } catch (_) {}
                        }
                        if (typeof adjustFontDomRect === 'function') {
                          const adjusted = adjustFontDomRect(this, rect);
                          if (adjusted) return adjusted;
                        }
                        return jitterDomRect(rect, true);
                      }, 'getBoundingClientRect');
                    }
                    if (typeof win.Element !== 'undefined' && win.Element.prototype.getClientRects) {
                      const origElRects = win.Element.prototype.getClientRects;
                      win.Element.prototype.getClientRects = markNative(function() {
                        const list = origElRects.apply(this, arguments);
                        if (!list || !list.length) return list;
                        const out = [];
                        const canAdj = typeof adjustFontDomRect === 'function';
                        for (let i = 0; i < list.length; i++) {
                          const adjusted = canAdj ? adjustFontDomRect(this, list[i]) : null;
                          out.push(adjusted || jitterDomRect(list[i], true));
                        }
                        out.item = function(idx) { return out[idx] || null; };
                        return out;
                      }, 'getClientRects');
                    }
                    if (typeof win.Range !== 'undefined' && win.Range.prototype.getBoundingClientRect) {
                      const origRangeRect = win.Range.prototype.getBoundingClientRect;
                      win.Range.prototype.getBoundingClientRect = markNative(function() {
                        return jitterDomRect(origRangeRect.apply(this, arguments), false);
                      }, 'getBoundingClientRect');
                    }
                    if (typeof win.Range !== 'undefined' && win.Range.prototype.getClientRects) {
                      const origRangeRects = win.Range.prototype.getClientRects;
                      win.Range.prototype.getClientRects = markNative(function() {
                        const list = origRangeRects.apply(this, arguments);
                        if (!list || !list.length) return list;
                        const out = [];
                        for (let i = 0; i < list.length; i++) out.push(jitterDomRect(list[i], false));
                        out.item = function(idx) { return out[idx] || null; };
                        return out;
                      }, 'getClientRects');
                    }

                    // Mask speechSynthesis voices cleanly without leaking host regional TTS voices
                    if (typeof win.speechSynthesis !== 'undefined') {
                      try {
                        const fakeVoices = ${when {
                            isAppleSafari -> "[ { name: 'Samantha', lang: 'en-US', localService: true, default: true, voiceURI: 'com.apple.ttsbundle.Samantha-compact' }, { name: 'Daniel', lang: 'en-GB', localService: true, default: false, voiceURI: 'com.apple.ttsbundle.Daniel-compact' }, { name: 'Karen', lang: 'en-AU', localService: true, default: false, voiceURI: 'com.apple.ttsbundle.Karen-compact' } ]"
                            isFirefox -> "[ { name: 'English United States', lang: 'en-US', localService: true, default: true, voiceURI: 'urn:moz-tts:generic:en-US' }, { name: 'English United Kingdom', lang: 'en-GB', localService: true, default: false, voiceURI: 'urn:moz-tts:generic:en-GB' } ]"
                            else -> "[ { name: 'Google US English', lang: 'en-US', localService: false, default: true, voiceURI: 'Google US English' }, { name: 'Google UK English Female', lang: 'en-GB', localService: false, default: false, voiceURI: 'Google UK English Female' }, { name: 'Google UK English Male', lang: 'en-GB', localService: false, default: false, voiceURI: 'Google UK English Male' }, { name: 'Android Speech Recognition and Synthesis from Google en-us-x-sfg-local', lang: 'en-US', localService: true, default: false, voiceURI: 'Android Speech Recognition and Synthesis from Google en-us-x-sfg-local' } ]"
                        }};
                        const getVoicesFn = markNative(function() { return fakeVoices; }, 'getVoices');
                        const ssProto = Object.getPrototypeOf(win.speechSynthesis);
                        if (ssProto && 'getVoices' in ssProto) {
                          Object.defineProperty(ssProto, 'getVoices', { value: getVoicesFn, configurable: true });
                        } else {
                          win.speechSynthesis.getVoices = getVoicesFn;
                        }
                      } catch (_) {}
                    }

                    // Deterministic tier-accurate AudioContext hardware signature & compressor/analyser diversity
                    ${""/* Compute per-device sampleRate, maxChannels, and AudioTrack/CoreAudio latencies */}
                    const targetSampleRate = ${when {
                        spec.platform == "iOS" -> 44100
                        spec.platform == "macOS" || spec.platform == "Windows" -> 48000
                        spec.cpuPerformanceTier >= 4 -> 96000
                        spec.cpuPerformanceTier <= 1 -> 44100
                        else -> 48000
                    }};
                    const targetMaxChannels = ${when {
                        spec.platform == "iOS" -> 2
                        spec.platform == "macOS" || spec.platform == "Windows" -> 8
                        spec.cpuPerformanceTier >= 4 -> 6
                        spec.cpuPerformanceTier == 3 -> 4
                        else -> 2
                    }};
                    const fakeBaseLatency = ${when {
                        spec.platform == "iOS" -> "0.005"
                        spec.platform == "macOS" -> "0.004"
                        spec.platform == "Windows" -> "0.010"
                        spec.cpuPerformanceTier >= 4 -> "0.006"
                        spec.cpuPerformanceTier == 3 -> "0.012"
                        else -> "0.022"
                    }} + (${spec.canvasDeltaB} * 0.00043);
                    const fakeOutputLatency = ${when {
                        spec.platform == "iOS" -> "0.011"
                        spec.platform == "macOS" -> "0.009"
                        spec.platform == "Windows" -> "0.021"
                        spec.cpuPerformanceTier >= 4 -> "0.015"
                        spec.cpuPerformanceTier == 3 -> "0.027"
                        else -> "0.046"
                    }} + (${spec.canvasDeltaG} * 0.00067);
                    [win.AudioContext, win.webkitAudioContext].forEach(function(Ctor) {
                      if (!Ctor || !Ctor.prototype) return;
                      def(Ctor.prototype, 'sampleRate', () => targetSampleRate);
                      def(Ctor.prototype, 'baseLatency', () => Number(fakeBaseLatency.toFixed(6)));
                      def(Ctor.prototype, 'outputLatency', () => Number(fakeOutputLatency.toFixed(6)));
                    });
                    if (typeof win.AudioDestinationNode !== 'undefined' && win.AudioDestinationNode.prototype) {
                      def(win.AudioDestinationNode.prototype, 'maxChannelCount', () => targetMaxChannels);
                    }
                    if (typeof win.DynamicsCompressorNode !== 'undefined' && win.DynamicsCompressorNode.prototype) {
                      const compDesc = Object.getOwnPropertyDescriptor(win.DynamicsCompressorNode.prototype, 'reduction');
                      if (compDesc && typeof compDesc.get === 'function') {
                        const origRedGet = compDesc.get;
                        def(win.DynamicsCompressorNode.prototype, 'reduction', function() {
                          const base = origRedGet.call(this);
                          return (typeof base === 'number' && Number.isFinite(base)) ? (base + (${spec.audioOffset} * 25.0)) : base;
                        });
                      }
                    }
                    if (typeof win.AudioBuffer !== 'undefined') {
                      if (win.AudioBuffer.prototype.getChannelData) {
                        const origAudio = win.AudioBuffer.prototype.getChannelData;
                        win.AudioBuffer.prototype.getChannelData = markNative(function() {
                          const arr = origAudio.apply(this, arguments);
                          if (arr && arr.length > 0 && !perturbedAudioArrays.has(arr)) {
                            const stride = Math.max(1, Math.floor(arr.length / 256));
                            for (let i = 0; i < arr.length; i += stride) {
                              if (arr[i] !== 0) {
                                arr[i] = arr[i] + (${spec.audioOffset} * ((i % 13) + 1));
                              }
                            }
                            perturbedAudioArrays.add(arr);
                          }
                          return arr;
                        }, 'getChannelData');
                      }
                      if (win.AudioBuffer.prototype.copyFromChannel) {
                        const origCopyCh = win.AudioBuffer.prototype.copyFromChannel;
                        win.AudioBuffer.prototype.copyFromChannel = markNative(function(dest, chIdx, startInCh) {
                          origCopyCh.apply(this, arguments);
                          if (dest && dest.length > 0) {
                            const off = Number(startInCh || 0);
                            const stride = Math.max(1, Math.floor(dest.length / 256));
                            for (let i = 0; i < dest.length; i += stride) {
                              if (dest[i] !== 0) {
                                dest[i] = dest[i] + (${spec.audioOffset} * (((off + i) % 13) + 1));
                              }
                            }
                          }
                        }, 'copyFromChannel');
                      }
                    }
                    if (typeof win.AnalyserNode !== 'undefined') {
                      if (win.AnalyserNode.prototype.getFloatFrequencyData) {
                        const origFreq = win.AnalyserNode.prototype.getFloatFrequencyData;
                        win.AnalyserNode.prototype.getFloatFrequencyData = markNative(function(arr) {
                          origFreq.apply(this, arguments);
                          if (arr && arr.length > 0) {
                            for (let i = 0; i < arr.length; i += 8) {
                              if (Number.isFinite(arr[i])) arr[i] = arr[i] + (${spec.audioOffset} * 100);
                            }
                          }
                        }, 'getFloatFrequencyData');
                      }
                      if (win.AnalyserNode.prototype.getFloatTimeDomainData) {
                        const origTime = win.AnalyserNode.prototype.getFloatTimeDomainData;
                        win.AnalyserNode.prototype.getFloatTimeDomainData = markNative(function(arr) {
                          origTime.apply(this, arguments);
                          if (arr && arr.length > 0) {
                            for (let i = 0; i < arr.length; i += 8) {
                              if (Number.isFinite(arr[i])) arr[i] = arr[i] + (${spec.audioOffset} * 10);
                            }
                          }
                        }, 'getFloatTimeDomainData');
                      }
                      const byteStepDelta = (${spec.canvasDeltaR} % 2 === 0) ? ${spec.audioNoiseSign} : 0;
                      if (win.AnalyserNode.prototype.getByteFrequencyData && byteStepDelta !== 0) {
                        const origByteFreq = win.AnalyserNode.prototype.getByteFrequencyData;
                        win.AnalyserNode.prototype.getByteFrequencyData = markNative(function(arr) {
                          origByteFreq.apply(this, arguments);
                          if (arr && arr.length > 0) {
                            for (let i = 0; i < arr.length; i += 16) {
                              if (arr[i] > 1 && arr[i] < 254) arr[i] = arr[i] + byteStepDelta;
                            }
                          }
                        }, 'getByteFrequencyData');
                      }
                      if (win.AnalyserNode.prototype.getByteTimeDomainData && byteStepDelta !== 0) {
                        const origByteTime = win.AnalyserNode.prototype.getByteTimeDomainData;
                        win.AnalyserNode.prototype.getByteTimeDomainData = markNative(function(arr) {
                          origByteTime.apply(this, arguments);
                          if (arr && arr.length > 0) {
                            for (let i = 0; i < arr.length; i += 16) {
                              if (arr[i] > 1 && arr[i] < 254 && arr[i] !== 128) arr[i] = arr[i] + byteStepDelta;
                            }
                          }
                        }, 'getByteTimeDomainData');
                      }
                    }

                    // Isolate host physical motion/orientation/sensor hardware without exposing block errors
                    const sensorDefaults = {
                      Accelerometer: { x: 0, y: 0, z: 9.80665 },
                      GravitySensor: { x: 0, y: 0, z: 9.80665 },
                      LinearAccelerationSensor: { x: 0, y: 0, z: 0 },
                      Gyroscope: { x: 0, y: 0, z: 0 },
                      Magnetometer: { x: 0, y: 22.4, z: -41.2 },
                      AbsoluteOrientationSensor: { quaternion: [0, 0, 0, 1] },
                      RelativeOrientationSensor: { quaternion: [0, 0, 0, 1] }
                    };
                    Object.keys(sensorDefaults).forEach(function(sensorName) {
                      if (sensorName in win) {
                        try {
                          const vals = sensorDefaults[sensorName];
                          const VirtualSensor = markNative(function() {
                            Object.assign(this, vals, {
                              activated: false,
                              hasReading: false,
                              timestamp: null,
                              start: markNative(function() {}, 'start'),
                              stop: markNative(function() {}, 'stop'),
                              addEventListener: markNative(function() {}, 'addEventListener'),
                              removeEventListener: markNative(function() {}, 'removeEventListener')
                            });
                          }, sensorName);
                          Object.defineProperty(win, sensorName, {
                            value: VirtualSensor,
                            configurable: true
                          });
                        } catch (_) {}
                      }
                    });
                    // Synthetic handheld motion & orientation micro-jitter (replaces dead-still sensor silence)
$motionSensorScript

                    // Virtual mDNS WebRTC stub: blocks host/real IP leaks while behaving like a normal browser
                    const mdnsHost = "$webrtcHostEsc";
                    const sdpSessionId = "${spec.canvasPixelSeed}918273";
                    const rtcVirtualPort = 49152 + (${spec.canvasPixelSeed} % 12000);
                    const buildVirtualSdp = function(typeStr) {
                      return [
                        'v=0',
                        'o=- ' + sdpSessionId + ' 2 IN IP4 127.0.0.1',
                        's=-',
                        't=0 0',
                        'a=msid-semantic: WMS',
                        'm=application ' + rtcVirtualPort + ' UDP/DTLS/SCTP webrtc-datachannel',
                        'c=IN IP4 0.0.0.0',
                        'a=ice-ufrag:blast' + (${spec.canvasDeltaR} + 10),
                        'a=ice-pwd:virtualpwd' + sdpSessionId,
                        'a=ice-options:trickle',
                        'a=setup:' + (typeStr === 'answer' ? 'active' : 'actpass'),
                        'a=mid:0',
                        'a=sctp-port:5000',
                        'a=candidate:0 1 UDP 2122252543 ' + mdnsHost + ' ' + rtcVirtualPort + ' typ host',
                        ''
                      ].join('\r\n');
                    };
                    const installVirtualWebRtc = function(ctorName) {
                      const OrigRtc = win[ctorName];
                      if (!OrigRtc) return;
                      const P = win.Promise || Promise;
                      const WrappedRtc = markNative(function(cfg, constraints) {
                        const safeCfg = Object.assign({}, cfg || {}, { iceServers: [] });
                        const pc = new OrigRtc(safeCfg, constraints);
                        let virtualLocalDesc = null;
                        let virtualIceState = 'new';
                        let userOnIce = null;
                        let userOnIceState = null;
                        const iceListeners = [];
                        const gatherListeners = [];

                        const emitIceEvent = function(candObj) {
                          const evt = { type: 'icecandidate', candidate: candObj, target: pc, currentTarget: pc };
                          if (typeof userOnIce === 'function') {
                            try { userOnIce.call(pc, evt); } catch (_) {}
                          }
                          iceListeners.forEach(function(fn) {
                            try { fn.call(pc, evt); } catch (_) {}
                          });
                        };
                        const setVirtualGatherState = function(nextState) {
                          if (virtualIceState === nextState) return;
                          virtualIceState = nextState;
                          const evt = { type: 'icegatheringstatechange', target: pc, currentTarget: pc };
                          if (typeof userOnIceState === 'function') {
                            try { userOnIceState.call(pc, evt); } catch (_) {}
                          }
                          gatherListeners.forEach(function(fn) {
                            try { fn.call(pc, evt); } catch (_) {}
                          });
                        };

                        try {
                          Object.defineProperty(pc, 'onicecandidate', {
                            get: function() { return userOnIce; },
                            set: function(fn) { userOnIce = typeof fn === 'function' ? fn : null; },
                            configurable: true
                          });
                          Object.defineProperty(pc, 'onicegatheringstatechange', {
                            get: function() { return userOnIceState; },
                            set: function(fn) { userOnIceState = typeof fn === 'function' ? fn : null; },
                            configurable: true
                          });
                          Object.defineProperty(pc, 'iceGatheringState', {
                            get: markNative(function() { return virtualIceState; }, 'get iceGatheringState'),
                            configurable: true
                          });
                          Object.defineProperty(pc, 'localDescription', {
                            get: markNative(function() { return virtualLocalDesc; }, 'get localDescription'),
                            configurable: true
                          });
                          Object.defineProperty(pc, 'currentLocalDescription', {
                            get: markNative(function() { return virtualLocalDesc; }, 'get currentLocalDescription'),
                            configurable: true
                          });
                          Object.defineProperty(pc, 'pendingLocalDescription', {
                            get: markNative(function() { return null; }, 'get pendingLocalDescription'),
                            configurable: true
                          });
                        } catch (_) {}

                        const origAddEvt = pc.addEventListener.bind(pc);
                        const origRemEvt = pc.removeEventListener.bind(pc);
                        pc.addEventListener = markNative(function(type, fn, opts) {
                          if (type === 'icecandidate' && typeof fn === 'function') {
                            iceListeners.push(fn);
                            return;
                          }
                          if (type === 'icegatheringstatechange' && typeof fn === 'function') {
                            gatherListeners.push(fn);
                            return;
                          }
                          return origAddEvt(type, fn, opts);
                        }, 'addEventListener');
                        pc.removeEventListener = markNative(function(type, fn, opts) {
                          if (type === 'icecandidate') {
                            const idx = iceListeners.indexOf(fn);
                            if (idx >= 0) iceListeners.splice(idx, 1);
                            return;
                          }
                          if (type === 'icegatheringstatechange') {
                            const idx = gatherListeners.indexOf(fn);
                            if (idx >= 0) gatherListeners.splice(idx, 1);
                            return;
                          }
                          return origRemEvt(type, fn, opts);
                        }, 'removeEventListener');

                        pc.createOffer = markNative(function() {
                          return P.resolve({ type: 'offer', sdp: buildVirtualSdp('offer') });
                        }, 'createOffer');
                        pc.createAnswer = markNative(function() {
                          return P.resolve({ type: 'answer', sdp: buildVirtualSdp('answer') });
                        }, 'createAnswer');
                        pc.setLocalDescription = markNative(function(desc) {
                          const dType = (desc && desc.type) ? desc.type : 'offer';
                          const dSdp = (desc && desc.sdp) ? desc.sdp : buildVirtualSdp(dType);
                          virtualLocalDesc = { type: dType, sdp: dSdp };
                          setTimeout(function() {
                            setVirtualGatherState('gathering');
                            const candStr = 'candidate:0 1 UDP 2122252543 ' + mdnsHost + ' ' + rtcVirtualPort + ' typ host';
                            emitIceEvent({
                              candidate: candStr,
                              sdpMid: '0',
                              sdpMLineIndex: 0,
                              address: mdnsHost,
                              port: rtcVirtualPort,
                              protocol: 'udp',
                              type: 'host',
                              toJSON: function() { return { candidate: candStr, sdpMid: '0', sdpMLineIndex: 0 }; }
                            });
                            setTimeout(function() {
                              setVirtualGatherState('complete');
                              emitIceEvent(null);
                            }, 16);
                          }, 12);
                          return P.resolve();
                        }, 'setLocalDescription');
                        return pc;
                      }, ctorName);
                      WrappedRtc.prototype = OrigRtc.prototype;
                      win[ctorName] = WrappedRtc;
                    };
                    installVirtualWebRtc('RTCPeerConnection');
                    installVirtualWebRtc('webkitRTCPeerConnection');
                    installVirtualWebRtc('mozRTCPeerConnection');

                    // Per-device Android OEM fonts, GPU hardware WebGL limits/precision, and SoC media codecs
$fidelityWindowScript

                    // Advanced Web Worker/OffscreenCanvas isolation, Intl locale sync, Chromium masking & memory
$advancedWindowScript

                    // Close synchronous about:blank / srcdoc / dynamic iframe fingerprint cross-checks
                    const shieldIframeWin = function(cw) {
                      if (!cw) return;
                      try {
                        void cw.location.href;
                        applyShieldToWindow(cw);
                      } catch (_) {}
                    };
                    const shieldSubtreeIframes = function(node) {
                      if (!node || (node.nodeType !== 1 && node.nodeType !== 11)) return;
                      try {
                        if (node.tagName === 'IFRAME') {
                          shieldIframeWin(node.contentWindow);
                          return;
                        }
                        if (!node.firstElementChild) return;
                        const frames = typeof node.getElementsByTagName === 'function'
                          ? node.getElementsByTagName('iframe')
                          : (typeof node.querySelectorAll === 'function' ? node.querySelectorAll('iframe') : null);
                        if (!frames) return;
                        for (let i = 0; i < frames.length; i++) {
                          shieldIframeWin(frames[i].contentWindow);
                        }
                      } catch (_) {}
                    };
                    if (win.HTMLIFrameElement && win.HTMLIFrameElement.prototype) {
                      const iframeProto = win.HTMLIFrameElement.prototype;
                      const cwDesc = Object.getOwnPropertyDescriptor(iframeProto, 'contentWindow');
                      if (cwDesc && typeof cwDesc.get === 'function') {
                        const origCwGet = cwDesc.get;
                        Object.defineProperty(iframeProto, 'contentWindow', {
                          get: markNative(function() {
                            const cw = origCwGet.call(this);
                            shieldIframeWin(cw);
                            return cw;
                          }, 'get contentWindow'),
                          enumerable: cwDesc.enumerable,
                          configurable: true
                        });
                      }
                      const cdDesc = Object.getOwnPropertyDescriptor(iframeProto, 'contentDocument');
                      if (cdDesc && typeof cdDesc.get === 'function') {
                        const origCdGet = cdDesc.get;
                        Object.defineProperty(iframeProto, 'contentDocument', {
                          get: markNative(function() {
                            const cd = origCdGet.call(this);
                            try {
                              if (cd && cd.defaultView) shieldIframeWin(cd.defaultView);
                            } catch (_) {}
                            return cd;
                          }, 'get contentDocument'),
                          enumerable: cdDesc.enumerable,
                          configurable: true
                        });
                      }
                    }
                    if (win.Node && win.Node.prototype) {
                      const nodeProto = win.Node.prototype;
                      if (typeof nodeProto.appendChild === 'function') {
                        const origAppend = nodeProto.appendChild;
                        nodeProto.appendChild = markNative(function(child) {
                          const res = origAppend.apply(this, arguments);
                          shieldSubtreeIframes(child);
                          return res;
                        }, 'appendChild');
                      }
                      if (typeof nodeProto.insertBefore === 'function') {
                        const origInsert = nodeProto.insertBefore;
                        nodeProto.insertBefore = markNative(function(newNode, refNode) {
                          const res = origInsert.apply(this, arguments);
                          shieldSubtreeIframes(newNode);
                          return res;
                        }, 'insertBefore');
                      }
                    }
                  } catch (_) {}
                };

                applyShieldToWindow(window);
              } catch (_) {}
            })();
        """.trimIndent()
    }
}
