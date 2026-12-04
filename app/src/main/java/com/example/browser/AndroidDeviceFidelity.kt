package com.example.browser

import com.example.data.model.PhoneBrand
import com.example.data.model.PhoneOsFamily
import com.example.data.model.PhoneVersionProfile
import java.util.Locale

object AndroidDeviceFidelity {

    data class OemFontProfile(
        val primaryFontLabel: String,
        val allowedOemFonts: List<String>,
        val allowedBaseFonts: List<String>,
        val foreignProbeFonts: List<String>,
        val osWidthScale: Double = 1.0,
        val osHeightScale: Double = 1.0
    )

    data class WebGlHardwareProfile(
        val maxTextureSize: Int,
        val maxRenderBufferSize: Int,
        val maxCubeMapSize: Int,
        val maxTextureUnits: Int,
        val maxVertexTextureUnits: Int,
        val maxCombinedTextureUnits: Int,
        val maxVertexUniformVectors: Int,
        val maxFragmentUniformVectors: Int,
        val maxVaryingVectors: Int,
        val maxVertexAttribs: Int,
        val maxSamples: Int,
        val maxDrawBuffers: Int,
        val maxColorAttachments: Int,
        val max3dTextureSize: Int,
        val maxArrayTextureLayers: Int,
        val maxAnisotropy: Int,
        val maxPointSize: Float,
        val mediumFloatRange: Int,
        val mediumFloatPrecision: Int,
        val highIntRangeMin: Int = 31,
        val highIntRangeMax: Int = 30,
        val medIntRangeMin: Int = 15,
        val medIntRangeMax: Int = 15,
        val maxUniformBufferBindings: Int = 24,
        val maxUniformBlockSize: Int = 65536,
        val maxVertexUniformComponents: Int = 1024,
        val maxFragmentUniformComponents: Int = 1024,
        val allowDesktopS3tc: Boolean,
        val blockedExtensions: List<String> = emptyList()
    )

    data class CodecCapabilityProfile(
        val supportsHevc: Boolean,
        val supportsVp9: Boolean,
        val supportsAv1Hw: Boolean,
        val supportsAv1Sw: Boolean,
        val supportsDolbyVision: Boolean,
        val supportsHdr10: Boolean,
        val supportsWideGamutP3: Boolean,
        val maxDecodeWidth: Int,
        val maxDecodeHeight: Int,
        val shortSummary: String
    )

    data class DeviceFidelityProfile(
        val fontProfile: OemFontProfile,
        val webGlProfile: WebGlHardwareProfile,
        val codecProfile: CodecCapabilityProfile
    )

    private val allKnownOemAndOsFonts = listOf(
        // Samsung
        "samsungone", "samsungoneui", "samsung sans", "sec roboto", "samsungsharpsans",
        // Google Pixel
        "google sans", "google sans text", "google sans display", "product sans", "roboto flex",
        // Xiaomi / Redmi / POCO
        "misans", "milanpro", "milanprovf", "miui",
        // OnePlus
        "oneplus sans", "slate for oneplus", "oneplusslate", "oplussans3",
        // OPPO / Realme
        "oppo sans", "opposans", "coloros", "realme sans",
        // Vivo / iQOO
        "vivo sans", "vivotype", "originos",
        // Motorola
        "moto sans", "rookery",
        // Nothing
        "ntype", "ndot", "ntype82",
        // Sony
        "sst", "xperia",
        // ASUS
        "zenui", "rog font",
        // Honor / Huawei
        "honor sans", "harmonyos sans", "harmonyos sans sc",
        // Standard Android base & WebView dictionary fonts (foreign on iOS / Desktop)
        "roboto", "roboto condensed", "roboto slab", "roboto mono", "roboto light", "roboto thin",
        "noto sans", "noto serif", "noto color emoji", "noto naskh arabic", "noto sans cjk",
        "noto sans mono", "noto sans symbols", "noto sans symbols2", "cutive mono",
        "dancing script", "coming soon", "carrois gothic sc", "clockopia",
        // Legacy Android / Linux
        "droid sans", "droid serif", "droid sans mono", "droid sans fallback",
        "liberation sans", "liberation serif", "liberation mono", "dejavu sans", "dejavu serif", "dejavu sans mono",
        // Apple iOS / macOS
        "san francisco", "sf pro", "sf pro text", "sf pro display", "sf mono",
        "helvetica neue", "apple color emoji", "apple sd gothic neo", "apple symbols",
        "avenir", "avenir next", "avenir next condensed", "baskerville", "chalkboard se",
        "didot", "futura", "geeza pro", "gill sans", "hiragino sans", "hiragino mincho pron",
        "marker felt", "menlo", "monaco", "optima", "palatino", "papyrus",
        "pingfang sc", "pingfang tc", "pingfang hk", "snell roundhand", "thonburi", "zapfino",
        // Windows
        "segoe ui", "segoe ui emoji", "segoe ui symbol", "segoe print", "segoe script",
        "calibri", "consolas", "cambria", "candara", "constantia", "corbel", "lucida console"
    )

    private val iosAllowedExtraFonts = listOf(
        "avenir", "avenir next", "avenir next condensed", "baskerville", "chalkboard se",
        "didot", "futura", "geeza pro", "gill sans", "hiragino sans", "marker felt",
        "optima", "palatino", "papyrus", "pingfang sc", "pingfang tc", "pingfang hk",
        "snell roundhand", "thonburi", "zapfino", "apple sd gothic neo"
    )

    private val foreignAndroidPrefixes = listOf(
        "noto ", "roboto", "droid ", "lohit ", "motoya", "clockopia",
        "misans", "milanpro", "miui", "samsung", "sec roboto", "oneplus", "oplus",
        "oppo", "realme", "vivo", "harmonyos", "honor sans", "cutive",
        "coming soon", "dancing script", "carrois gothic", "liberation ", "dejavu ",
        "google sans", "product sans", "moto sans", "ntype", "ndot", "zenui", "sst"
    )

    private val foreignAppleAndDesktopPrefixes = listOf(
        "apple ", "sf ", "san francisco", "pingfang", "hiragino", "avenir",
        "baskerville", "chalkboard", "didot", "futura", "geeza", "gill sans",
        "marker felt", "menlo", "monaco", "optima", "snell roundhand", "zapfino",
        "segoe ", "calibri", "consolas", "cambria", "candara", "constantia", "corbel"
    )

    private fun androidMajorVersion(osFamily: PhoneOsFamily?, ua: String): Int {
        return when (osFamily) {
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
            else -> {
                val m = Regex("Android\\s+([0-9]+)", RegexOption.IGNORE_CASE).find(ua)
                m?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 15
            }
        }
    }

    fun resolveFidelity(
        profile: PhoneVersionProfile?,
        ua: String,
        platform: String,
        gpuShortName: String,
        processorName: String
    ): DeviceFidelityProfile {
        val brand = profile?.brand
        val osFamily = profile?.osFamily
        val majorAndroid = if (platform == "Android") androidMajorVersion(osFamily, ua) else 15

        val fontProfile = resolveFontProfile(platform, brand, majorAndroid)
        val webGlProfile = resolveWebGlProfile(platform, gpuShortName)
        val codecProfile = resolveCodecProfile(platform, brand, majorAndroid, processorName, profile?.screenWidthPx ?: 1080)

        return DeviceFidelityProfile(
            fontProfile = fontProfile,
            webGlProfile = webGlProfile,
            codecProfile = codecProfile
        )
    }

    private fun resolveFontProfile(
        platform: String,
        brand: PhoneBrand?,
        majorAndroid: Int
    ): OemFontProfile {
        if (platform == "iOS") {
            val oem = listOf(
                "san francisco", "sf pro", "sf pro text", "sf pro display", "apple color emoji"
            ) + iosAllowedExtraFonts
            val base = listOf("helvetica neue", "helvetica", "arial", "georgia", "times new roman", "courier new")
            val allowedSet = (oem + base).toSet()
            return OemFontProfile(
                primaryFontLabel = "SF Pro",
                allowedOemFonts = oem,
                allowedBaseFonts = base,
                foreignProbeFonts = allKnownOemAndOsFonts.filter { it !in allowedSet },
                osWidthScale = 0.964,
                osHeightScale = 0.936
            )
        }
        if (platform == "Windows") {
            val oem = listOf(
                "segoe ui", "segoe ui emoji", "segoe ui symbol", "segoe print", "segoe script",
                "calibri", "consolas", "cambria", "candara", "constantia", "corbel", "lucida console"
            )
            val base = listOf("arial", "times new roman", "courier new", "verdana", "tahoma", "georgia", "impact", "comic sans ms")
            val allowedSet = (oem + base).toSet()
            return OemFontProfile(
                primaryFontLabel = "Segoe UI",
                allowedOemFonts = oem,
                allowedBaseFonts = base,
                foreignProbeFonts = allKnownOemAndOsFonts.filter { it !in allowedSet },
                osWidthScale = 0.952,
                osHeightScale = 0.928
            )
        }
        if (platform == "macOS") {
            val oem = listOf(
                "san francisco", "sf pro", "sf pro text", "sf pro display", "sf mono", "apple color emoji"
            ) + iosAllowedExtraFonts
            val base = listOf("helvetica neue", "helvetica", "arial", "menlo", "monaco")
            val allowedSet = (oem + base).toSet()
            return OemFontProfile(
                primaryFontLabel = "SF Pro",
                allowedOemFonts = oem,
                allowedBaseFonts = base,
                foreignProbeFonts = allKnownOemAndOsFonts.filter { it !in allowedSet },
                osWidthScale = 0.968,
                osHeightScale = 0.942
            )
        }

        val androidBase = buildList {
            add("roboto")
            add("roboto condensed")
            add("roboto slab")
            add("roboto mono")
            add("noto sans")
            add("noto serif")
            add("cutive mono")
            add("dancing script")
            add("coming soon")
            add("carrois gothic sc")
            add("droid sans fallback")
            if (majorAndroid >= 5) {
                add("noto color emoji")
            }
            if (majorAndroid <= 7) {
                add("droid sans")
                add("droid serif")
                add("droid sans mono")
            }
            if (majorAndroid >= 12) {
                add("roboto flex")
            }
        }

        val (label, oemFonts) = when (brand) {
            PhoneBrand.SAMSUNG -> "SamsungOne" to if (majorAndroid >= 9) {
                listOf("samsungone", "samsungoneui", "samsung sans", "sec roboto", "samsungsharpsans")
            } else {
                listOf("samsung sans", "sec roboto")
            }
            PhoneBrand.GOOGLE_PIXEL -> "Google Sans" to if (majorAndroid >= 9) {
                listOf("google sans", "google sans text", "google sans display", "product sans")
            } else {
                listOf("product sans")
            }
            PhoneBrand.XIAOMI -> "MiSans" to if (majorAndroid >= 12) {
                listOf("misans", "milanpro", "milanprovf", "miui")
            } else {
                listOf("milanpro", "miui")
            }
            PhoneBrand.ONEPLUS -> "OnePlus Sans" to if (majorAndroid >= 11) {
                listOf("oneplus sans", "oplussans3", "slate for oneplus", "oneplusslate")
            } else {
                listOf("slate for oneplus", "oneplusslate")
            }
            PhoneBrand.OPPO -> "OPPO Sans" to listOf("oppo sans", "opposans", "coloros")
            PhoneBrand.REALME -> "Realme Sans" to listOf("realme sans", "oppo sans", "opposans")
            PhoneBrand.VIVO -> "vivo Sans" to listOf("vivo sans", "vivotype", "originos")
            PhoneBrand.MOTOROLA -> "Moto Sans" to listOf("moto sans", "rookery")
            PhoneBrand.NOTHING -> "NType" to listOf("ntype", "ndot", "ntype82")
            PhoneBrand.SONY -> "SST" to listOf("sst", "xperia")
            PhoneBrand.ASUS -> "ZenUI" to listOf("zenui", "rog font")
            PhoneBrand.HONOR -> "Honor Sans" to listOf("honor sans")
            PhoneBrand.HUAWEI -> "HarmonyOS Sans" to listOf("harmonyos sans", "harmonyos sans sc")
            else -> "Roboto" to emptyList()
        }

        val (widthScale, heightScale) = when {
            brand == PhoneBrand.SAMSUNG -> 1.016 to 1.024
            brand == PhoneBrand.XIAOMI && majorAndroid <= 12 -> 0.984 to 0.978
            brand == PhoneBrand.XIAOMI -> 0.992 to 0.996
            brand == PhoneBrand.GOOGLE_PIXEL -> 1.006 to 1.012
            brand == PhoneBrand.ONEPLUS || brand == PhoneBrand.OPPO || brand == PhoneBrand.REALME -> 0.995 to 1.008
            brand == PhoneBrand.VIVO -> 1.009 to 0.992
            majorAndroid <= 10 -> 0.976 to 0.972
            else -> 1.002 to 1.004
        }

        val allowedSet = (oemFonts + androidBase).toSet()
        return OemFontProfile(
            primaryFontLabel = label,
            allowedOemFonts = oemFonts,
            allowedBaseFonts = androidBase,
            foreignProbeFonts = allKnownOemAndOsFonts.filter { it !in allowedSet },
            osWidthScale = widthScale,
            osHeightScale = heightScale
        )
    }

    private fun resolveWebGlProfile(
        platform: String,
        gpuShortName: String
    ): WebGlHardwareProfile {
        if (platform == "Windows" || platform == "macOS") {
            return WebGlHardwareProfile(
                maxTextureSize = 16384,
                maxRenderBufferSize = 16384,
                maxCubeMapSize = 16384,
                maxTextureUnits = 16,
                maxVertexTextureUnits = 16,
                maxCombinedTextureUnits = 32,
                maxVertexUniformVectors = 4096,
                maxFragmentUniformVectors = 1024,
                maxVaryingVectors = 30,
                maxVertexAttribs = 16,
                maxSamples = 8,
                maxDrawBuffers = 8,
                maxColorAttachments = 8,
                max3dTextureSize = 2048,
                maxArrayTextureLayers = 2048,
                maxAnisotropy = 16,
                maxPointSize = 1024f,
                mediumFloatRange = 127,
                mediumFloatPrecision = 23,
                allowDesktopS3tc = true
            )
        }
        if (platform == "iOS") {
            return WebGlHardwareProfile(
                maxTextureSize = 4096,
                maxRenderBufferSize = 4096,
                maxCubeMapSize = 4096,
                maxTextureUnits = 16,
                maxVertexTextureUnits = 16,
                maxCombinedTextureUnits = 32,
                maxVertexUniformVectors = 512,
                maxFragmentUniformVectors = 256,
                maxVaryingVectors = 15,
                maxVertexAttribs = 16,
                maxSamples = 4,
                maxDrawBuffers = 4,
                maxColorAttachments = 4,
                max3dTextureSize = 2048,
                maxArrayTextureLayers = 2048,
                maxAnisotropy = 16,
                maxPointSize = 511f,
                mediumFloatRange = 15,
                mediumFloatPrecision = 10,
                allowDesktopS3tc = false
            )
        }

        val g = gpuShortName.lowercase()
        return when {
            g.contains("xclipse") -> WebGlHardwareProfile(
                maxTextureSize = 16384,
                maxRenderBufferSize = 16384,
                maxCubeMapSize = 16384,
                maxTextureUnits = 32,
                maxVertexTextureUnits = 32,
                maxCombinedTextureUnits = 96,
                maxVertexUniformVectors = 4096,
                maxFragmentUniformVectors = 4096,
                maxVaryingVectors = 32,
                maxVertexAttribs = 32,
                maxSamples = 8,
                maxDrawBuffers = 8,
                maxColorAttachments = 8,
                max3dTextureSize = 2048,
                maxArrayTextureLayers = 2048,
                maxAnisotropy = 16,
                maxPointSize = 2048f,
                mediumFloatRange = 127,
                mediumFloatPrecision = 23,
                allowDesktopS3tc = false
            )
            g.contains("adreno 8") -> WebGlHardwareProfile(
                maxTextureSize = 16384,
                maxRenderBufferSize = 16384,
                maxCubeMapSize = 16384,
                maxTextureUnits = 16,
                maxVertexTextureUnits = 16,
                maxCombinedTextureUnits = 96,
                maxVertexUniformVectors = 512,
                maxFragmentUniformVectors = 512,
                maxVaryingVectors = 31,
                maxVertexAttribs = 32,
                maxSamples = 8,
                maxDrawBuffers = 8,
                maxColorAttachments = 8,
                max3dTextureSize = 2048,
                maxArrayTextureLayers = 2048,
                maxAnisotropy = 16,
                maxPointSize = 1024f,
                mediumFloatRange = 15,
                mediumFloatPrecision = 10,
                maxUniformBufferBindings = 36,
                allowDesktopS3tc = false,
                blockedExtensions = listOf(
                    "WEBGL_compressed_texture_s3tc",
                    "WEBGL_compressed_texture_s3tc_srgb",
                    "EXT_texture_compression_bptc",
                    "EXT_texture_compression_rgtc"
                )
            )
            g.contains("adreno 7") -> {
                val isFlagship7 = g.contains("750") || g.contains("740") || g.contains("735")
                WebGlHardwareProfile(
                    maxTextureSize = 16384,
                    maxRenderBufferSize = 16384,
                    maxCubeMapSize = 16384,
                    maxTextureUnits = 16,
                    maxVertexTextureUnits = 16,
                    maxCombinedTextureUnits = if (isFlagship7) 96 else 64,
                    maxVertexUniformVectors = 256,
                    maxFragmentUniformVectors = 256,
                    maxVaryingVectors = 31,
                    maxVertexAttribs = if (isFlagship7) 32 else 16,
                    maxSamples = 4,
                    maxDrawBuffers = 8,
                    maxColorAttachments = 8,
                    max3dTextureSize = 2048,
                    maxArrayTextureLayers = 2048,
                    maxAnisotropy = 16,
                    maxPointSize = 1024f,
                    mediumFloatRange = 15,
                    mediumFloatPrecision = 10,
                    maxUniformBufferBindings = 24,
                    allowDesktopS3tc = false,
                    blockedExtensions = if (isFlagship7) {
                        listOf(
                            "WEBGL_compressed_texture_s3tc",
                            "WEBGL_compressed_texture_s3tc_srgb",
                            "EXT_texture_compression_bptc",
                            "EXT_texture_compression_rgtc"
                        )
                    } else {
                        listOf(
                            "WEBGL_compressed_texture_s3tc",
                            "WEBGL_compressed_texture_s3tc_srgb",
                            "EXT_texture_compression_bptc",
                            "EXT_texture_compression_rgtc",
                            "EXT_polygon_offset_clamp"
                        )
                    }
                )
            }
            g.contains("adreno 6") -> {
                val isUpper6 = g.contains("660") || g.contains("650") || g.contains("644") || g.contains("642") || g.contains("640")
                WebGlHardwareProfile(
                    maxTextureSize = if (isUpper6) 16384 else 8192,
                    maxRenderBufferSize = if (isUpper6) 16384 else 8192,
                    maxCubeMapSize = if (isUpper6) 16384 else 8192,
                    maxTextureUnits = 16,
                    maxVertexTextureUnits = 16,
                    maxCombinedTextureUnits = if (isUpper6) 64 else 32,
                    maxVertexUniformVectors = 256,
                    maxFragmentUniformVectors = if (isUpper6) 256 else 224,
                    maxVaryingVectors = if (isUpper6) 31 else 16,
                    maxVertexAttribs = if (isUpper6) 32 else 16,
                    maxSamples = 4,
                    maxDrawBuffers = if (isUpper6) 8 else 4,
                    maxColorAttachments = if (isUpper6) 8 else 4,
                    max3dTextureSize = if (isUpper6) 2048 else 1024,
                    maxArrayTextureLayers = if (isUpper6) 2048 else 1024,
                    maxAnisotropy = 16,
                    maxPointSize = if (isUpper6) 1024f else 511f,
                    mediumFloatRange = 15,
                    mediumFloatPrecision = 10,
                    maxUniformBufferBindings = if (isUpper6) 24 else 16,
                    allowDesktopS3tc = false,
                    blockedExtensions = if (isUpper6) {
                        listOf(
                            "WEBGL_compressed_texture_s3tc",
                            "WEBGL_compressed_texture_s3tc_srgb",
                            "EXT_texture_compression_bptc",
                            "EXT_texture_compression_rgtc",
                            "EXT_polygon_offset_clamp"
                        )
                    } else {
                        listOf(
                            "WEBGL_compressed_texture_s3tc",
                            "WEBGL_compressed_texture_s3tc_srgb",
                            "EXT_texture_compression_bptc",
                            "EXT_texture_compression_rgtc",
                            "EXT_polygon_offset_clamp",
                            "EXT_clip_control",
                            "WEBGL_multi_draw",
                            "OVR_multiview2"
                        )
                    }
                )
            }
            g.contains("adreno 5") -> WebGlHardwareProfile(
                maxTextureSize = if (g.contains("506") || g.contains("509")) 8192 else 16384,
                maxRenderBufferSize = 8192,
                maxCubeMapSize = 8192,
                maxTextureUnits = 16,
                maxVertexTextureUnits = 16,
                maxCombinedTextureUnits = 64,
                maxVertexUniformVectors = 256,
                maxFragmentUniformVectors = 256,
                maxVaryingVectors = 31,
                maxVertexAttribs = 16,
                maxSamples = 4,
                maxDrawBuffers = 4,
                maxColorAttachments = 4,
                max3dTextureSize = 1024,
                maxArrayTextureLayers = 1024,
                maxAnisotropy = 16,
                maxPointSize = 512f,
                mediumFloatRange = 15,
                mediumFloatPrecision = 10,
                maxUniformBufferBindings = 16,
                allowDesktopS3tc = false,
                blockedExtensions = listOf(
                    "WEBGL_compressed_texture_s3tc",
                    "WEBGL_compressed_texture_s3tc_srgb",
                    "EXT_texture_compression_bptc",
                    "EXT_texture_compression_rgtc",
                    "EXT_polygon_offset_clamp",
                    "EXT_clip_control",
                    "WEBGL_multi_draw",
                    "OVR_multiview2"
                )
            )
            g.contains("adreno 4") -> WebGlHardwareProfile(
                maxTextureSize = 8192,
                maxRenderBufferSize = 8192,
                maxCubeMapSize = 8192,
                maxTextureUnits = 16,
                maxVertexTextureUnits = 16,
                maxCombinedTextureUnits = 32,
                maxVertexUniformVectors = 256,
                maxFragmentUniformVectors = 256,
                maxVaryingVectors = 16,
                maxVertexAttribs = 16,
                maxSamples = 4,
                maxDrawBuffers = 4,
                maxColorAttachments = 4,
                max3dTextureSize = 1024,
                maxArrayTextureLayers = 1024,
                maxAnisotropy = 8,
                maxPointSize = 256f,
                mediumFloatRange = 15,
                mediumFloatPrecision = 10,
                maxUniformBufferBindings = 12,
                allowDesktopS3tc = false,
                blockedExtensions = listOf(
                    "WEBGL_compressed_texture_s3tc",
                    "WEBGL_compressed_texture_s3tc_srgb",
                    "EXT_texture_compression_bptc",
                    "EXT_texture_compression_rgtc",
                    "EXT_polygon_offset_clamp",
                    "EXT_clip_control",
                    "WEBGL_multi_draw",
                    "OVR_multiview2"
                )
            )
            g.contains("adreno 3") -> WebGlHardwareProfile(
                maxTextureSize = 4096,
                maxRenderBufferSize = 4096,
                maxCubeMapSize = 4096,
                maxTextureUnits = 16,
                maxVertexTextureUnits = 16,
                maxCombinedTextureUnits = 32,
                maxVertexUniformVectors = 256,
                maxFragmentUniformVectors = 224,
                maxVaryingVectors = 16,
                maxVertexAttribs = 16,
                maxSamples = 0,
                maxDrawBuffers = 4,
                maxColorAttachments = 4,
                max3dTextureSize = 512,
                maxArrayTextureLayers = 512,
                maxAnisotropy = 4,
                maxPointSize = 128f,
                mediumFloatRange = 15,
                mediumFloatPrecision = 10,
                maxUniformBufferBindings = 12,
                allowDesktopS3tc = false,
                blockedExtensions = listOf(
                    "WEBGL_compressed_texture_s3tc",
                    "WEBGL_compressed_texture_s3tc_srgb",
                    "EXT_texture_compression_bptc",
                    "EXT_texture_compression_rgtc",
                    "EXT_polygon_offset_clamp",
                    "EXT_clip_control",
                    "WEBGL_multi_draw",
                    "OVR_multiview2"
                )
            )
            g.contains("mali") || g.contains("immortalis") -> {
                val isLegacyMali = g.contains("t760") || g.contains("t880") || g.contains("g71") || g.contains("g57")
                val isMidMali = isLegacyMali || g.contains("g68") || g.contains("g610") || g.contains("g615") || g.contains("g78")
                WebGlHardwareProfile(
                    maxTextureSize = if (g.contains("t760") || g.contains("t880")) 8192 else 16384,
                    maxRenderBufferSize = if (g.contains("t760") || g.contains("t880")) 8192 else 16384,
                    maxCubeMapSize = if (g.contains("t760") || g.contains("t880")) 8192 else 16384,
                    maxTextureUnits = 16,
                    maxVertexTextureUnits = 16,
                    maxCombinedTextureUnits = if (isMidMali) 32 else 64,
                    maxVertexUniformVectors = 1024,
                    maxFragmentUniformVectors = 1024,
                    maxVaryingVectors = 15,
                    maxVertexAttribs = 16,
                    maxSamples = 4,
                    maxDrawBuffers = if (g.contains("t760") || g.contains("t880")) 4 else 8,
                    maxColorAttachments = if (g.contains("t760") || g.contains("t880")) 4 else 8,
                    max3dTextureSize = 2048,
                    maxArrayTextureLayers = 2048,
                    maxAnisotropy = 16,
                    maxPointSize = if (isLegacyMali) 255.875f else 1024f,
                    mediumFloatRange = 15,
                    mediumFloatPrecision = 10,
                    maxUniformBufferBindings = if (isMidMali) 16 else 24,
                    allowDesktopS3tc = false,
                    blockedExtensions = if (isMidMali) {
                        listOf(
                            "WEBGL_compressed_texture_s3tc",
                            "WEBGL_compressed_texture_s3tc_srgb",
                            "EXT_texture_compression_bptc",
                            "EXT_texture_compression_rgtc",
                            "EXT_polygon_offset_clamp",
                            "WEBGL_multi_draw"
                        )
                    } else {
                        listOf(
                            "WEBGL_compressed_texture_s3tc",
                            "WEBGL_compressed_texture_s3tc_srgb",
                            "EXT_texture_compression_bptc",
                            "EXT_texture_compression_rgtc"
                        )
                    }
                )
            }
            g.contains("powervr") -> {
                val isModernImg = g.contains("dxt")
                WebGlHardwareProfile(
                    maxTextureSize = if (isModernImg) 16384 else 4096,
                    maxRenderBufferSize = if (isModernImg) 16384 else 4096,
                    maxCubeMapSize = if (isModernImg) 16384 else 4096,
                    maxTextureUnits = 16,
                    maxVertexTextureUnits = 8,
                    maxCombinedTextureUnits = if (isModernImg) 32 else 24,
                    maxVertexUniformVectors = 256,
                    maxFragmentUniformVectors = 256,
                    maxVaryingVectors = if (isModernImg) 16 else 8,
                    maxVertexAttribs = 16,
                    maxSamples = if (isModernImg) 4 else 0,
                    maxDrawBuffers = if (isModernImg) 8 else 4,
                    maxColorAttachments = if (isModernImg) 8 else 4,
                    max3dTextureSize = if (isModernImg) 2048 else 512,
                    maxArrayTextureLayers = if (isModernImg) 2048 else 512,
                    maxAnisotropy = if (isModernImg) 16 else 4,
                    maxPointSize = if (isModernImg) 512f else 64f,
                    mediumFloatRange = 15,
                    mediumFloatPrecision = 10,
                    allowDesktopS3tc = false
                )
            }
            else -> WebGlHardwareProfile(
                maxTextureSize = 16384,
                maxRenderBufferSize = 16384,
                maxCubeMapSize = 16384,
                maxTextureUnits = 16,
                maxVertexTextureUnits = 16,
                maxCombinedTextureUnits = 64,
                maxVertexUniformVectors = 256,
                maxFragmentUniformVectors = 256,
                maxVaryingVectors = 31,
                maxVertexAttribs = 16,
                maxSamples = 4,
                maxDrawBuffers = 8,
                maxColorAttachments = 8,
                max3dTextureSize = 2048,
                maxArrayTextureLayers = 2048,
                maxAnisotropy = 16,
                maxPointSize = 1024f,
                mediumFloatRange = 15,
                mediumFloatPrecision = 10,
                allowDesktopS3tc = false
            )
        }
    }

    private fun resolveCodecProfile(
        platform: String,
        brand: PhoneBrand?,
        majorAndroid: Int,
        processorName: String,
        screenWidthPx: Int
    ): CodecCapabilityProfile {
        if (platform == "Windows" || platform == "macOS") {
            return CodecCapabilityProfile(
                supportsHevc = true,
                supportsVp9 = true,
                supportsAv1Hw = true,
                supportsAv1Sw = true,
                supportsDolbyVision = platform == "macOS",
                supportsHdr10 = true,
                supportsWideGamutP3 = platform == "macOS",
                maxDecodeWidth = 7680,
                maxDecodeHeight = 4320,
                shortSummary = "AV1+HEVC"
            )
        }
        if (platform == "iOS") {
            return CodecCapabilityProfile(
                supportsHevc = true,
                supportsVp9 = true,
                supportsAv1Hw = processorName.contains("A17") || processorName.contains("A18") || processorName.contains("A19"),
                supportsAv1Sw = true,
                supportsDolbyVision = true,
                supportsHdr10 = true,
                supportsWideGamutP3 = true,
                maxDecodeWidth = 3840,
                maxDecodeHeight = 2160,
                shortSummary = "HEVC+DV"
            )
        }

        val soc = processorName.lowercase()
        val isBudgetEntry = screenWidthPx <= 720 || majorAndroid <= 6 ||
            soc.contains("400") || soc.contains("410") || soc.contains("helio")
        val supportsHevc = majorAndroid >= 5
        val supportsVp9 = majorAndroid >= 5
        val supportsAv1Hw = majorAndroid >= 12 && (
            soc.contains("8 elite") ||
                soc.contains("8 gen 3") ||
                soc.contains("8 gen 2") ||
                soc.contains("8s gen 3") ||
                soc.contains("tensor g5") ||
                soc.contains("tensor g4") ||
                soc.contains("tensor g3") ||
                soc.contains("tensor g2") ||
                soc.contains("dimensity 9400") ||
                soc.contains("dimensity 9300") ||
                soc.contains("dimensity 9000") ||
                soc.contains("dimensity 8300") ||
                soc.contains("dimensity 8200") ||
                soc.contains("dimensity 8100") ||
                soc.contains("exynos 2400") ||
                soc.contains("exynos 2100") ||
                soc.contains("exynos 1380")
            )
        val supportsAv1Sw = majorAndroid >= 10
        val isFlagshipOrUpperMid = screenWidthPx >= 1080 && majorAndroid >= 10 && !isBudgetEntry
        val supportsDolbyVision = majorAndroid >= 11 && isFlagshipOrUpperMid && (
            brand == PhoneBrand.XIAOMI ||
                brand == PhoneBrand.OPPO ||
                brand == PhoneBrand.ONEPLUS ||
                brand == PhoneBrand.VIVO ||
                brand == PhoneBrand.HONOR ||
                brand == PhoneBrand.ASUS
            )
        val supportsHdr10 = majorAndroid >= 9 && isFlagshipOrUpperMid
        val supportsP3 = majorAndroid >= 9 && isFlagshipOrUpperMid

        val (maxW, maxH) = when {
            majorAndroid >= 11 && (
                soc.contains("8 elite") || soc.contains("8 gen") || soc.contains("888") ||
                    soc.contains("865") || soc.contains("dimensity 9") || soc.contains("exynos 2400") ||
                    soc.contains("exynos 2100")
                ) -> 7680 to 4320
            majorAndroid >= 7 && !isBudgetEntry -> 3840 to 2160
            else -> 1920 to 1080
        }

        val summary = buildList {
            if (supportsAv1Hw) add("AV1-HW") else if (supportsAv1Sw) add("AV1-SW")
            if (supportsHdr10) add("HDR10")
            if (supportsDolbyVision) add("DV")
            if (isEmpty()) add(if (supportsVp9) "VP9/AVC" else "AVC")
        }.joinToString("+")

        return CodecCapabilityProfile(
            supportsHevc = supportsHevc,
            supportsVp9 = supportsVp9,
            supportsAv1Hw = supportsAv1Hw,
            supportsAv1Sw = supportsAv1Sw,
            supportsDolbyVision = supportsDolbyVision,
            supportsHdr10 = supportsHdr10,
            supportsWideGamutP3 = supportsP3,
            maxDecodeWidth = maxW,
            maxDecodeHeight = maxH,
            shortSummary = summary
        )
    }

    private fun jsQuotedList(items: List<String>): String =
        items.joinToString(prefix = "[", postfix = "]", separator = ",") {
            "'" + it.replace("\\", "\\\\").replace("'", "\\'") + "'"
        }

    fun buildWindowFidelityScript(
        fidelity: DeviceFidelityProfile,
        identitySeed: Long,
        isMobile: Boolean,
        isFirefox: Boolean,
        isAppleSafari: Boolean
    ): String {
        val fp = fidelity.fontProfile
        val gl = fidelity.webGlProfile
        val cd = fidelity.codecProfile

        val allowedOemJs = jsQuotedList(fp.allowedOemFonts)
        val allowedBaseJs = jsQuotedList(fp.allowedBaseFonts)
        val foreignFontsJs = jsQuotedList(fp.foreignProbeFonts)
        val blockedExtsJs = jsQuotedList(gl.blockedExtensions)
        val pointSizeStr = String.format(Locale.US, "%.3f", gl.maxPointSize)
        val osWScaleStr = String.format(Locale.US, "%.4f", fp.osWidthScale)
        val osHScaleStr = String.format(Locale.US, "%.4f", fp.osHeightScale)

        val isNonAndroidFontEnv = isAppleSafari || fp.primaryFontLabel == "Segoe UI"
        val foreignPrefixesJs = jsQuotedList(
            if (isNonAndroidFontEnv) foreignAndroidPrefixes else foreignAppleAndDesktopPrefixes
        )
        val osSalt = (fp.primaryFontLabel.hashCode() and 0x7FFF) + 31

        return """
            // 1) OEM/OS Font, Generic-Family, Glyph & Viewport Dimension Isolation
            const allowedOemFonts = $allowedOemJs;
            const allowedBaseFonts = $allowedBaseJs;
            const foreignProbeFonts = $foreignFontsJs;
            const foreignFontPrefixes = $foreignPrefixesJs;
            const fontSeedMix = ${kotlin.math.abs(identitySeed % 997L) + 17L};
            const osFontSalt = $osSalt;
            const osFontWidthScale = $osWScaleStr;
            const osFontHeightScale = $osHScaleStr;

            const cleanFontToken = function(raw) {
              return String(raw || '').replace(/["']/g, '').trim().toLowerCase();
            };

            const isWebFontLoaded = function(famLower) {
              try {
                const df = win.document && win.document.fonts;
                if (!df || typeof df.forEach !== 'function') return false;
                let found = false;
                df.forEach(function(face) {
                  if (!found && face && face.family && cleanFontToken(face.family) === famLower) {
                    found = true;
                  }
                });
                return found;
              } catch (_) {
                return false;
              }
            };

            const matchesForeignFontPrefix = function(famLower) {
              if (!famLower) return false;
              for (let i = 0; i < foreignFontPrefixes.length; i++) {
                if (famLower.indexOf(foreignFontPrefixes[i]) === 0) return true;
              }
              return false;
            };

            const extractFontFamilies = function(fontCss) {
              const s = String(fontCss || '').trim();
              if (!s) return [];
              let listPart = s;
              const pxIdx = s.search(/\b\d+(?:\.\d+)?(?:px|pt|em|rem|%|vw|vh)\b/i);
              if (pxIdx !== -1) {
                const afterUnit = s.slice(pxIdx).replace(/^\S+(?:\s*\/\s*\S+)?\s*/, '');
                if (afterUnit) listPart = afterUnit;
              }
              return listPart.split(',').map(cleanFontToken).filter(Boolean);
            };

            const isGenericFont = function(f) {
              return f === 'sans-serif' || f === 'serif' || f === 'monospace' ||
                f === 'system-ui' || f === 'cursive' || f === 'fantasy' ||
                f === 'ui-sans-serif' || f === 'ui-serif' || f === 'ui-monospace' ||
                f === 'emoji' || f === 'default';
            };

            const normalizeFallbackKey = function(f) {
              return (!f || f === 'default') ? 'sans-serif' : f;
            };

            const fontHashFactor = function(fontName) {
              let h = fontSeedMix + osFontSalt;
              for (let i = 0; i < fontName.length; i++) {
                h = ((h * 31) + fontName.charCodeAt(i)) % 10000;
              }
              const step = (h % 13) + 2;
              return (h % 2 === 0) ? (1 + step * 0.009) : (1 - step * 0.0085);
            };

            const classifyFontCss = function(fontCss) {
              const fams = extractFontFamilies(fontCss);
              if (fams.length === 0) return { kind: 'PASSTHROUGH', font: '', fallback: 'sans-serif' };
              let fallback = 'sans-serif';
              for (let i = fams.length - 1; i >= 0; i--) {
                if (isGenericFont(fams[i])) {
                  fallback = normalizeFallbackKey(fams[i]);
                  break;
                }
              }
              for (let i = 0; i < fams.length; i++) {
                const f = fams[i];
                if (isGenericFont(f)) continue;
                if (isWebFontLoaded(f)) {
                  return { kind: 'PASSTHROUGH', font: '', fallback: fallback };
                }
                if (allowedOemFonts.indexOf(f) !== -1) {
                  return { kind: 'OEM_MATCH', font: f, fallback: fallback };
                }
                if (allowedBaseFonts.indexOf(f) !== -1) {
                  return { kind: 'PASSTHROUGH', font: f, fallback: fallback };
                }
                if (foreignProbeFonts.indexOf(f) !== -1 || matchesForeignFontPrefix(f)) {
                  return { kind: 'FOREIGN', font: f, fallback: fallback };
                }
                break;
              }
              return { kind: 'PASSTHROUGH', font: '', fallback: fallback };
            };

            if (win.document && win.document.fonts && typeof win.document.fonts.check === 'function') {
              try {
                const fontSetProto = Object.getPrototypeOf(win.document.fonts);
                const origCheck = (fontSetProto && fontSetProto.check) ? fontSetProto.check : win.document.fonts.check;
                const wrappedCheck = markNative(function(fontStr, text) {
                  const fams = extractFontFamilies(fontStr);
                  for (let i = 0; i < fams.length; i++) {
                    const f = fams[i];
                    if (isGenericFont(f)) continue;
                    if (isWebFontLoaded(f)) return origCheck.apply(this, arguments);
                    if (allowedOemFonts.indexOf(f) !== -1 || allowedBaseFonts.indexOf(f) !== -1) {
                      return true;
                    }
                    if (foreignProbeFonts.indexOf(f) !== -1 || matchesForeignFontPrefix(f)) {
                      return false;
                    }
                  }
                  return origCheck.apply(this, arguments);
                }, 'check');
                if (fontSetProto && 'check' in fontSetProto) {
                  Object.defineProperty(fontSetProto, 'check', { value: wrappedCheck, configurable: true });
                } else {
                  win.document.fonts.check = wrappedCheck;
                }
              } catch (_) {}
            }

            const genericFamilyOffset = function(normKey, isWidth) {
              let h = (fontSeedMix * 7) + osFontSalt + (isWidth ? 13 : 47);
              for (let i = 0; i < normKey.length; i++) {
                h = ((h * 37) + normKey.charCodeAt(i)) % 9973;
              }
              const span = isWidth ? 31 : 27;
              const step = (h % span) - Math.floor(span / 2);
              return step * 0.0024;
            };

            const computeGlyphMetricScale = function(famKey, txt, isWidth) {
              const osScale = isWidth ? osFontWidthScale : osFontHeightScale;
              const normKey = normalizeFallbackKey(famKey);
              const famBias = genericFamilyOffset(normKey, isWidth);
              let gh = (fontSeedMix * 11) + osFontSalt + (isWidth ? 19 : 73);
              const lim = Math.min(txt.length, 24);
              for (let i = 0; i < lim; i++) {
                gh = ((gh * 41) + txt.charCodeAt(i) * (isWidth ? 3 : 7)) % 9973;
              }
              for (let i = 0; i < normKey.length; i++) {
                gh = ((gh * 31) + normKey.charCodeAt(i)) % 9973;
              }
              let hasNonAscii = false;
              for (let i = 0; i < lim; i++) {
                if (txt.charCodeAt(i) > 127) { hasNonAscii = true; break; }
              }
              let glyphDelta = 0.0;
              if (hasNonAscii || txt.length <= 4) {
                const mod = isWidth ? 37 : 47;
                const rawStep = (gh % mod) - Math.floor(mod / 2);
                const nonZero = rawStep === 0 ? ((fontSeedMix % 2 === 0) ? 3 : -3) : rawStep;
                glyphDelta = nonZero * (isWidth ? 0.0019 : 0.0021);
              } else {
                const micro = (((gh % 19) - 9) || ((fontSeedMix % 2 === 0) ? 1 : -1)) * 0.0014;
                glyphDelta = micro;
              }
              return osScale * (1.0 + famBias + glyphDelta);
            };

            if (typeof win.CanvasRenderingContext2D !== 'undefined' && win.CanvasRenderingContext2D.prototype.measureText) {
              const wrapMeasureText = function(proto) {
                if (!proto || !proto.measureText) return;
                const prevMeasure = proto.measureText;
                let inCanvasFontMeasure = false;
                proto.measureText = markNative(function(text) {
                  if (inCanvasFontMeasure) return prevMeasure.apply(this, arguments);
                  const cls = classifyFontCss(this.font);
                  if (cls.kind === 'FOREIGN') {
                    inCanvasFontMeasure = true;
                    const savedFont = this.font;
                    try {
                      const sizePrefixMatch = String(savedFont || '').match(/^(.*?\b\d+(?:\.\d+)?(?:px|pt|em|rem|%)(?:\s*\/\s*\S+)?)\s+/i);
                      const prefix = sizePrefixMatch ? sizePrefixMatch[1] : '16px';
                      this.font = prefix + ' ' + cls.fallback;
                      const fbMetrics = prevMeasure.apply(this, arguments);
                      const txtStr = (text !== undefined && text !== null) ? String(text) : '';
                      if (fbMetrics && typeof fbMetrics.width === 'number' && fbMetrics.width > 0 && txtStr.length > 0) {
                        const factor = computeGlyphMetricScale(cls.fallback, txtStr, true);
                        try {
                          const adjW = fbMetrics.width * factor;
                          Object.defineProperty(fbMetrics, 'width', { get: markNative(() => adjW, 'get width'), configurable: true });
                        } catch (_) {}
                      }
                      return fbMetrics;
                    } catch (_) {
                      return prevMeasure.apply(this, arguments);
                    } finally {
                      try { this.font = savedFont; } catch (__) {}
                      inCanvasFontMeasure = false;
                    }
                  }
                  const metrics = prevMeasure.apply(this, arguments);
                  if (metrics && typeof metrics.width === 'number' && metrics.width > 0) {
                    const txtStr = (text !== undefined && text !== null) ? String(text) : '';
                    let factor = 1.0;
                    if (cls.kind === 'OEM_MATCH') {
                      factor = fontHashFactor(cls.font) * osFontWidthScale;
                    } else if (cls.kind === 'PASSTHROUGH' && txtStr.length > 0) {
                      factor = computeGlyphMetricScale(cls.font || cls.fallback, txtStr, true);
                    }
                    if (factor !== 1.0) {
                      try {
                        const adjusted = metrics.width * factor;
                        Object.defineProperty(metrics, 'width', {
                          get: markNative(() => adjusted, 'get width'),
                          configurable: true
                        });
                        if (typeof metrics.actualBoundingBoxRight === 'number') {
                          const adjR = metrics.actualBoundingBoxRight * factor;
                          Object.defineProperty(metrics, 'actualBoundingBoxRight', {
                            get: markNative(() => adjR, 'get actualBoundingBoxRight'),
                            configurable: true
                          });
                        }
                        if (typeof metrics.actualBoundingBoxLeft === 'number') {
                          const adjL = metrics.actualBoundingBoxLeft * factor;
                          Object.defineProperty(metrics, 'actualBoundingBoxLeft', {
                            get: markNative(() => adjL, 'get actualBoundingBoxLeft'),
                            configurable: true
                          });
                        }
                      } catch (_) {}
                    }
                  }
                  return metrics;
                }, 'measureText');
              };
              wrapMeasureText(win.CanvasRenderingContext2D.prototype);
              if (typeof win.OffscreenCanvasRenderingContext2D !== 'undefined') {
                wrapMeasureText(win.OffscreenCanvasRenderingContext2D.prototype);
              }
            }

            if (typeof win.HTMLElement !== 'undefined') {
              const htmlProto = win.HTMLElement.prototype;
              const elProto = typeof win.Element !== 'undefined' ? win.Element.prototype : null;
              let inDomFontProbe = false;
              const origClientWidthDesc = elProto ? Object.getOwnPropertyDescriptor(elProto, 'clientWidth') : null;
              const origClientWidthGet = origClientWidthDesc && typeof origClientWidthDesc.get === 'function'
                ? origClientWidthDesc.get : null;

              const readEffectiveFontFamily = function(el) {
                const inlineFf = el && el.style ? el.style.fontFamily : '';
                const inlineSize = el && el.style ? (el.style.fontSize || '') : '';
                if (inlineFf) return { ff: inlineFf, fromInline: true, inlineSize: inlineSize };
                if (el && el.isConnected && typeof win.getComputedStyle === 'function') {
                  try {
                    const cs = win.getComputedStyle(el);
                    if (cs && cs.fontFamily) return { ff: cs.fontFamily, fromInline: false, inlineSize: cs.fontSize || inlineSize };
                  } catch (_) {}
                }
                return { ff: '', fromInline: false, inlineSize: inlineSize };
              };

              const isUnicodeOrFontProbeLeaf = function(el, eff) {
                const tag = el.tagName ? String(el.tagName).toUpperCase() : '';
                if (tag !== 'SPAN' && !eff.fromInline) return false;
                const txt = el.textContent ? String(el.textContent).trim() : '';
                if (!txt || txt.length > 256) return false;
                if (eff.fromInline) return true;
                const fSize = parseFloat(eff.inlineSize || '0');
                if (Number.isFinite(fSize) && fSize >= 32) return true;
                if (txt.length <= 16) {
                  for (let i = 0; i < txt.length; i++) {
                    if (txt.charCodeAt(i) > 127) return true;
                  }
                  if (txt.indexOf('mmm') !== -1 || txt.indexOf('www') !== -1) return true;
                }
                return false;
              };

              const scaleFontProbeDimension = function(el, eff, cls, baseVal, isWidth, forcePassthroughKey) {
                if (!(baseVal > 0)) return baseVal;
                const activeKind = forcePassthroughKey ? 'PASSTHROUGH' : cls.kind;
                const activeFont = forcePassthroughKey ? '' : cls.font;
                const activeFallback = forcePassthroughKey || cls.fallback;
                const txt = String(el.textContent || '');
                if (activeKind === 'OEM_MATCH') {
                  const osScale = isWidth ? osFontWidthScale : osFontHeightScale;
                  const factor = fontHashFactor(activeFont + (isWidth ? ':w' : ':h')) * osScale;
                  let shifted = Math.round(baseVal * factor);
                  if (shifted === Math.round(baseVal)) {
                    shifted = Math.round(baseVal) + ((fontSeedMix % 2 === 0) ? 1 : -1);
                  }
                  return Math.max(1, shifted);
                }
                if (baseVal >= 8 && isUnicodeOrFontProbeLeaf(el, eff)) {
                  const factor = computeGlyphMetricScale(activeFont || activeFallback, txt, isWidth);
                  let shifted = Math.round(baseVal * factor);
                  if (shifted === Math.round(baseVal) && Math.abs(factor - 1.0) > 0.0005) {
                    shifted = Math.round(baseVal) + (factor >= 1.0 ? 1 : -1);
                  }
                  return Math.max(1, shifted);
                }
                return baseVal;
              };

              adjustFontDomRect = function(el, rect) {
                if (!el || !rect || rect.width <= 0 || rect.height <= 0 || inDomFontProbe) return null;
                if (!el.children || el.children.length > 0) return null;
                const inlineFfPre = el.style ? el.style.fontFamily : '';
                const tagPre = el.tagName ? String(el.tagName).toUpperCase() : '';
                if (tagPre !== 'SPAN' && !inlineFfPre) return null;
                const rawTxtPre = el.textContent;
                if (!rawTxtPre) return null;
                const trimTxtPre = String(rawTxtPre).trim();
                if (!trimTxtPre || trimTxtPre.length > 256) return null;
                const eff = readEffectiveFontFamily(el);
                if (!isUnicodeOrFontProbeLeaf(el, eff)) return null;
                inDomFontProbe = true;
                try {
                  const cls = eff.ff
                    ? classifyFontCss(eff.ff)
                    : { kind: 'PASSTHROUGH', font: '', fallback: 'sans-serif' };
                  let baseRect = rect;
                  let forcedKey = '';
                  if (cls.kind === 'FOREIGN' && el.style) {
                    const savedFf = el.style.fontFamily;
                    try {
                      el.style.fontFamily = cls.fallback;
                      baseRect = el.getBoundingClientRect();
                      forcedKey = cls.fallback;
                    } catch (_) {
                      baseRect = rect;
                      forcedKey = cls.fallback;
                    } finally {
                      try { el.style.fontFamily = savedFf; } catch (__) {}
                    }
                  }
                  const targetW = scaleFontProbeDimension(el, eff, cls, baseRect.width, true, forcedKey);
                  const targetH = scaleFontProbeDimension(el, eff, cls, baseRect.height, false, forcedKey);
                  if (targetW === rect.width && targetH === rect.height && cls.kind !== 'FOREIGN') {
                    return null;
                  }
                  return new DomRectCtor(baseRect.left, baseRect.top, targetW, targetH);
                } catch (_) {
                  return null;
                } finally {
                  inDomFontProbe = false;
                }
              };

              const measureWithFallback = function(el, getter, isWidth, propName) {
                if (!el || inDomFontProbe) {
                  return getter.call(el);
                }
                const doc = win.document;
                if (doc && el === doc.documentElement) {
                  const rawDocVal = getter.call(el);
                  if (propName === 'clientWidth' || propName === 'offsetWidth') return getEffInnerW();
                  if (propName === 'clientHeight') return getEffInnerH();
                  if (propName === 'scrollWidth') {
                    const rawCw = origClientWidthGet ? origClientWidthGet.call(el) : rawDocVal;
                    return (rawDocVal <= rawCw + 2) ? getEffInnerW() : rawDocVal;
                  }
                  return rawDocVal;
                }
                if (doc && el === doc.body && (propName === 'clientWidth' || propName === 'offsetWidth')) {
                  const rawBodyW = getter.call(el);
                  if (rawBodyW > 0 && origClientWidthGet) {
                    const rawHtmlW = origClientWidthGet.call(doc.documentElement);
                    if (rawHtmlW > 0 && Math.abs(rawHtmlW - rawBodyW) <= 32) {
                      return Math.max(1, getEffInnerW() - (rawHtmlW - rawBodyW));
                    }
                  }
                  return rawBodyW;
                }
                if (!el.style || !el.children || el.children.length > 0) {
                  return getter.call(el);
                }
                inDomFontProbe = true;
                try {
                  const eff = readEffectiveFontFamily(el);
                  if (!eff.ff && !isUnicodeOrFontProbeLeaf(el, eff)) {
                    return getter.call(el);
                  }
                  const cls = eff.ff
                    ? classifyFontCss(eff.ff)
                    : { kind: 'PASSTHROUGH', font: '', fallback: 'sans-serif' };
                  if (cls.kind === 'FOREIGN') {
                    const savedFf = el.style.fontFamily;
                    try {
                      el.style.fontFamily = cls.fallback;
                      const fbVal = getter.call(el);
                      return scaleFontProbeDimension(el, eff, cls, fbVal, isWidth, cls.fallback);
                    } catch (_) {
                      return getter.call(el);
                    } finally {
                      try { el.style.fontFamily = savedFf; } catch (__) {}
                    }
                  }
                  const baseVal = getter.call(el);
                  return scaleFontProbeDimension(el, eff, cls, baseVal, isWidth, '');
                } finally {
                  inDomFontProbe = false;
                }
              };

              const hookDimGetter = function(proto, prop, isWidth) {
                if (!proto) return;
                const desc = Object.getOwnPropertyDescriptor(proto, prop);
                if (desc && typeof desc.get === 'function') {
                  const origGet = desc.get;
                  Object.defineProperty(proto, prop, {
                    get: markNative(function() { return measureWithFallback(this, origGet, isWidth, prop); }, 'get ' + prop),
                    enumerable: desc.enumerable,
                    configurable: true
                  });
                }
              };
              hookDimGetter(htmlProto, 'offsetWidth', true);
              hookDimGetter(htmlProto, 'offsetHeight', false);
              if (elProto) {
                hookDimGetter(elProto, 'clientWidth', true);
                hookDimGetter(elProto, 'clientHeight', false);
                hookDimGetter(elProto, 'scrollWidth', true);
                hookDimGetter(elProto, 'scrollHeight', false);
              }
            }

            // 2) SoC & Android-OS Accurate Video / Audio Codecs + HDR MatchMedia
            const codecSupport = {
              hevc: ${cd.supportsHevc},
              vp9: ${cd.supportsVp9},
              av1Hw: ${cd.supportsAv1Hw},
              av1Sw: ${cd.supportsAv1Sw},
              dolbyVision: ${cd.supportsDolbyVision},
              hdr10: ${cd.supportsHdr10},
              p3: ${cd.supportsWideGamutP3},
              maxW: ${cd.maxDecodeWidth},
              maxH: ${cd.maxDecodeHeight}
            };

            const evaluateMimeSupport = function(mimeRaw) {
              const m = String(mimeRaw || '').trim().toLowerCase();
              if (!m) return '';
              if (m.indexOf('dvhe') !== -1 || m.indexOf('dvh1') !== -1 || m.indexOf('dolby-vision') !== -1) {
                return codecSupport.dolbyVision ? 'probably' : '';
              }
              if (m.indexOf('av01') !== -1 || m.indexOf('av1') !== -1) {
                return (codecSupport.av1Hw || codecSupport.av1Sw) ? 'probably' : '';
              }
              if (m.indexOf('hev1') !== -1 || m.indexOf('hvc1') !== -1 || m.indexOf('hevc') !== -1 || m.indexOf('h265') !== -1) {
                return codecSupport.hevc ? 'probably' : '';
              }
              if (m.indexOf('vp09') !== -1 || m.indexOf('vp9') !== -1) {
                return codecSupport.vp9 ? 'probably' : '';
              }
              if (m.indexOf('avc1') !== -1 || m.indexOf('avc3') !== -1 || m.indexOf('mp4') !== -1 || m.indexOf('webm') !== -1 || m.indexOf('vp8') !== -1) {
                return m.indexOf('codecs=') !== -1 ? 'probably' : 'maybe';
              }
              if (m.indexOf('opus') !== -1 || m.indexOf('mp4a') !== -1 || m.indexOf('aac') !== -1 || m.indexOf('flac') !== -1 || m.indexOf('mpeg') !== -1) {
                return 'probably';
              }
              return null;
            };

            if (typeof win.HTMLMediaElement !== 'undefined' && win.HTMLMediaElement.prototype.canPlayType) {
              const origCanPlay = win.HTMLMediaElement.prototype.canPlayType;
              win.HTMLMediaElement.prototype.canPlayType = markNative(function(mime) {
                const verdict = evaluateMimeSupport(mime);
                if (verdict !== null) return verdict;
                return origCanPlay.apply(this, arguments);
              }, 'canPlayType');
            }

            if (typeof win.MediaSource !== 'undefined' && typeof win.MediaSource.isTypeSupported === 'function') {
              const origIsSupported = win.MediaSource.isTypeSupported.bind(win.MediaSource);
              win.MediaSource.isTypeSupported = markNative(function(mime) {
                const verdict = evaluateMimeSupport(mime);
                if (verdict !== null) return verdict !== '';
                return origIsSupported(mime);
              }, 'isTypeSupported');
            }

            if (win.navigator && win.navigator.mediaCapabilities && typeof win.navigator.mediaCapabilities.decodingInfo === 'function') {
              const origDecInfo = win.navigator.mediaCapabilities.decodingInfo.bind(win.navigator.mediaCapabilities);
              const P = win.Promise || Promise;
              win.navigator.mediaCapabilities.decodingInfo = markNative(function(cfg) {
                try {
                  if (cfg && cfg.video && cfg.video.contentType) {
                    const ct = String(cfg.video.contentType).toLowerCase();
                    const w = Number(cfg.video.width || 1920);
                    const h = Number(cfg.video.height || 1080);
                    const hdrType = String(cfg.video.hdrMetadataType || '').toLowerCase();
                    const transfer = String(cfg.video.transferFunction || '').toLowerCase();
                    const withinRes = (w <= codecSupport.maxW && h <= codecSupport.maxH);
                    let supported = true;
                    let powerEfficient = withinRes;
                    let smooth = withinRes;

                    if (ct.indexOf('dvhe') !== -1 || ct.indexOf('dvh1') !== -1) {
                      supported = codecSupport.dolbyVision && withinRes;
                      powerEfficient = supported;
                    } else if (ct.indexOf('av01') !== -1) {
                      supported = (codecSupport.av1Hw || codecSupport.av1Sw) && withinRes;
                      powerEfficient = codecSupport.av1Hw && withinRes;
                      smooth = supported && (codecSupport.av1Hw || (w <= 1920 && h <= 1080));
                    } else if (ct.indexOf('hev1') !== -1 || ct.indexOf('hvc1') !== -1) {
                      supported = codecSupport.hevc && withinRes;
                      powerEfficient = supported;
                    } else if (ct.indexOf('vp09') !== -1 || ct.indexOf('vp9') !== -1) {
                      supported = codecSupport.vp9 && withinRes;
                      powerEfficient = supported;
                    }
                    if ((hdrType || transfer === 'pq' || transfer === 'hlg') && !codecSupport.hdr10) {
                      supported = false;
                      smooth = false;
                      powerEfficient = false;
                    }
                    return P.resolve({
                      supported: supported,
                      smooth: supported ? smooth : false,
                      powerEfficient: supported ? powerEfficient : false,
                      keySystemAccess: null
                    });
                  }
                } catch (_) {}
                return origDecInfo(cfg);
              }, 'decodingInfo');
              if (typeof win.navigator.mediaCapabilities.encodingInfo === 'function') {
                const origEncInfo = win.navigator.mediaCapabilities.encodingInfo.bind(win.navigator.mediaCapabilities);
                win.navigator.mediaCapabilities.encodingInfo = markNative(function(cfg) {
                  try {
                    if (cfg && cfg.video && cfg.video.contentType) {
                      const ct = String(cfg.video.contentType).toLowerCase();
                      const w = Number(cfg.video.width || 1920);
                      const h = Number(cfg.video.height || 1080);
                      const withinRes = (w <= Math.min(codecSupport.maxW, 3840) && h <= Math.min(codecSupport.maxH, 2160));
                      let supported = withinRes;
                      if (ct.indexOf('av01') !== -1) supported = codecSupport.av1Hw && withinRes;
                      else if (ct.indexOf('hev1') !== -1 || ct.indexOf('hvc1') !== -1) supported = codecSupport.hevc && withinRes;
                      else if (ct.indexOf('vp09') !== -1 || ct.indexOf('vp9') !== -1) supported = codecSupport.vp9 && withinRes;
                      return P.resolve({
                        supported: supported,
                        smooth: supported,
                        powerEfficient: supported
                      });
                    }
                  } catch (_) {}
                  return origEncInfo(cfg);
                }, 'encodingInfo');
              }
            }

            // Filter WebRTC RTCRtpSender / RTCRtpReceiver capabilities to match SoC video codecs
            const filterRtcCaps = function(rtcCtor) {
              if (!rtcCtor || typeof rtcCtor.getCapabilities !== 'function') return;
              const origGetCaps = rtcCtor.getCapabilities.bind(rtcCtor);
              rtcCtor.getCapabilities = markNative(function(kind) {
                const caps = origGetCaps(kind);
                if (!caps || !Array.isArray(caps.codecs) || kind !== 'video') return caps;
                try {
                  const filtered = caps.codecs.filter(function(c) {
                    const mime = String((c && c.mimeType) || '').toLowerCase();
                    if (mime.indexOf('av1') !== -1) return (codecSupport.av1Hw || codecSupport.av1Sw);
                    if (mime.indexOf('h265') !== -1 || mime.indexOf('hevc') !== -1) return codecSupport.hevc;
                    if (mime.indexOf('vp9') !== -1) return codecSupport.vp9;
                    return true;
                  });
                  return { codecs: filtered, headerExtensions: caps.headerExtensions || [] };
                } catch (_) {
                  return caps;
                }
              }, 'getCapabilities');
            };
            filterRtcCaps(win.RTCRtpSender);
            filterRtcCaps(win.RTCRtpReceiver);

            // 3) GPU-Family Accurate WebGL1 & WebGL2 Hardware Parameters + Shader Precision (Float & Int)
            const glCaps = {
              maxTex: ${gl.maxTextureSize},
              maxRb: ${gl.maxRenderBufferSize},
              maxCube: ${gl.maxCubeMapSize},
              maxTexUnits: ${gl.maxTextureUnits},
              maxVtxTexUnits: ${gl.maxVertexTextureUnits},
              maxCombTexUnits: ${gl.maxCombinedTextureUnits},
              maxVtxUnif: ${gl.maxVertexUniformVectors},
              maxFragUnif: ${gl.maxFragmentUniformVectors},
              maxVarying: ${gl.maxVaryingVectors},
              maxAttribs: ${gl.maxVertexAttribs},
              maxSamples: ${gl.maxSamples},
              maxDrawBuf: ${gl.maxDrawBuffers},
              maxColorAtt: ${gl.maxColorAttachments},
              max3d: ${gl.max3dTextureSize},
              maxLayers: ${gl.maxArrayTextureLayers},
              maxAniso: ${gl.maxAnisotropy},
              maxPtSize: $pointSizeStr,
              medRange: ${gl.mediumFloatRange},
              medPrec: ${gl.mediumFloatPrecision},
              highIntMin: ${gl.highIntRangeMin},
              highIntMax: ${gl.highIntRangeMax},
              medIntMin: ${gl.medIntRangeMin},
              medIntMax: ${gl.medIntRangeMax},
              maxUboBind: ${gl.maxUniformBufferBindings},
              maxUboSize: ${gl.maxUniformBlockSize},
              maxVtxUnifComp: ${gl.maxVertexUniformComponents},
              maxFragUnifComp: ${gl.maxFragmentUniformComponents},
              allowS3tc: ${gl.allowDesktopS3tc},
              blockedExts: $blockedExtsJs
            };

            const applyHardwareWebGl = function(proto) {
              if (!proto) return;
              if (proto.getParameter) {
                const prevGetParam = proto.getParameter;
                proto.getParameter = markNative(function(param) {
                  switch (param) {
                    case 0x0D33: return glCaps.maxTex;
                    case 0x84E8: return glCaps.maxRb;
                    case 0x851C: return glCaps.maxCube;
                    case 0x8872: return glCaps.maxTexUnits;
                    case 0x8B4C: return glCaps.maxVtxTexUnits;
                    case 0x8B4D: return glCaps.maxCombTexUnits;
                    case 0x8DFB: return glCaps.maxVtxUnif;
                    case 0x8DFD: return glCaps.maxFragUnif;
                    case 0x8DFC: return glCaps.maxVarying;
                    case 0x8869: return glCaps.maxAttribs;
                    case 0x0D3A: return new Int32Array([glCaps.maxTex, glCaps.maxTex]);
                    case 0x846D: return new Float32Array([1, glCaps.maxPtSize]);
                    case 0x84FF: return glCaps.maxAniso;
                    case 0x8824: return glCaps.maxDrawBuf;
                    case 0x8CDF: return glCaps.maxColorAtt;
                    case 0x8D57: return glCaps.maxSamples;
                    case 0x8073: return glCaps.max3d;
                    case 0x88FF: return glCaps.maxLayers;
                    case 0x8A2F: return glCaps.maxUboBind;
                    case 0x8A30: return glCaps.maxUboSize;
                    case 0x8B4A: return glCaps.maxVtxUnifComp;
                    case 0x8B49: return glCaps.maxFragUnifComp;
                    case 0x8B4B: return glCaps.maxVarying * 4;
                    case 0x8D6B: return 4294967295;
                    case 0x0D50: return 8;
                    case 0x0D52: case 0x0D53: case 0x0D54: case 0x0D55: return 8;
                    case 0x0D56: return 24;
                    case 0x0D57: return 8;
                  }
                  return prevGetParam.apply(this, arguments);
                }, 'getParameter');
              }
              if (proto.getShaderPrecisionFormat) {
                const origPrec = proto.getShaderPrecisionFormat;
                proto.getShaderPrecisionFormat = markNative(function(shaderType, precisionType) {
                  const res = origPrec.apply(this, arguments);
                  if (!res) return res;
                  if (precisionType === 0x8DF2) return { rangeMin: 127, rangeMax: 127, precision: 23 };
                  if (precisionType === 0x8DF1 || precisionType === 0x8DF0) {
                    return { rangeMin: glCaps.medRange, rangeMax: glCaps.medRange, precision: glCaps.medPrec };
                  }
                  if (precisionType === 0x8DF5) {
                    return { rangeMin: glCaps.highIntMin, rangeMax: glCaps.highIntMax, precision: 0 };
                  }
                  if (precisionType === 0x8DF4 || precisionType === 0x8DF3) {
                    return { rangeMin: glCaps.medIntMin, rangeMax: glCaps.medIntMax, precision: 0 };
                  }
                  return res;
                }, 'getShaderPrecisionFormat');
              }
              const iosDisallowedGlExts = [
                'EXT_disjoint_timer_query',
                'EXT_disjoint_timer_query_webgl2',
                'WEBGL_multi_draw',
                'OVR_multiview2',
                'WEBGL_compressed_texture_etc1',
                'WEBGL_compressed_texture_s3tc',
                'WEBGL_compressed_texture_s3tc_srgb',
                'EXT_texture_compression_bptc',
                'EXT_texture_compression_rgtc',
                'KHR_parallel_shader_compile'
              ];
              const isBlockedGlExt = function(name) {
                if (!name) return false;
                if ($isAppleSafari) {
                  return iosDisallowedGlExts.indexOf(name) !== -1;
                }
                if (glCaps.blockedExts && glCaps.blockedExts.indexOf(name) !== -1) {
                  return true;
                }
                if (!glCaps.allowS3tc) {
                  return name === 'WEBGL_compressed_texture_s3tc' || name === 'WEBGL_compressed_texture_s3tc_srgb';
                }
                return false;
              };
              if (($isAppleSafari || !glCaps.allowS3tc || (glCaps.blockedExts && glCaps.blockedExts.length > 0)) && proto.getSupportedExtensions) {
                const prevSup = proto.getSupportedExtensions;
                proto.getSupportedExtensions = markNative(function() {
                  const exts = prevSup.apply(this, arguments);
                  if (!Array.isArray(exts)) return exts;
                  return exts.filter(function(e) { return !isBlockedGlExt(e); });
                }, 'getSupportedExtensions');
              }
              if (($isAppleSafari || !glCaps.allowS3tc || (glCaps.blockedExts && glCaps.blockedExts.length > 0)) && proto.getExtension) {
                const prevExt = proto.getExtension;
                proto.getExtension = markNative(function(name) {
                  if (isBlockedGlExt(name)) return null;
                  return prevExt.apply(this, arguments);
                }, 'getExtension');
              }
            };
            if (typeof win.WebGLRenderingContext !== 'undefined') applyHardwareWebGl(win.WebGLRenderingContext.prototype);
            if (typeof win.WebGL2RenderingContext !== 'undefined') applyHardwareWebGl(win.WebGL2RenderingContext.prototype);

            // 4) Mobile Android Navigator & Screen Consistency
            if ($isMobile && win.Navigator && win.Navigator.prototype) {
              def(win.Navigator.prototype, 'pdfViewerEnabled', () => false);
            }
            if ($isMobile && typeof win.Screen !== 'undefined') {
              def(win.Screen.prototype, 'isExtended', () => false);
            }
        """.trimIndent()
    }
}
