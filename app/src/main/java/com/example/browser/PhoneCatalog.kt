package com.example.browser

import com.example.data.model.PhoneBrand
import com.example.data.model.PhoneOsFamily
import com.example.data.model.PhoneVersionProfile

object PhoneCatalog {

    private fun androidUa(androidVer: String, modelWithBuild: String, chromeVer: String): String =
        "Mozilla/5.0 (Linux; Android $androidVer; $modelWithBuild) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$chromeVer Mobile Safari/537.36"

    private fun iosUa(osUnderscore: String, webkitVer: String, mobileBuild: String, safariVer: String): String =
        "Mozilla/5.0 (iPhone; CPU iPhone OS $osUnderscore like Mac OS X) AppleWebKit/$webkitVer (KHTML, like Gecko) Version/$safariVer Mobile/$mobileBuild Safari/$webkitVer"

    private data class GpuInfo(val vendor: String, val renderer: String, val shortName: String)

    private val GPU_ADRENO_830 = GpuInfo("Qualcomm", "Adreno (TM) 830", "Adreno 830")
    private val GPU_ADRENO_750 = GpuInfo("Qualcomm", "Adreno (TM) 750", "Adreno 750")
    private val GPU_ADRENO_740 = GpuInfo("Qualcomm", "Adreno (TM) 740", "Adreno 740")
    private val GPU_ADRENO_735 = GpuInfo("Qualcomm", "Adreno (TM) 735", "Adreno 735")
    private val GPU_ADRENO_732 = GpuInfo("Qualcomm", "Adreno (TM) 732", "Adreno 732")
    private val GPU_ADRENO_730 = GpuInfo("Qualcomm", "Adreno (TM) 730", "Adreno 730")
    private val GPU_ADRENO_720 = GpuInfo("Qualcomm", "Adreno (TM) 720", "Adreno 720")
    private val GPU_ADRENO_710 = GpuInfo("Qualcomm", "Adreno (TM) 710", "Adreno 710")
    private val GPU_ADRENO_660 = GpuInfo("Qualcomm", "Adreno (TM) 660", "Adreno 660")
    private val GPU_ADRENO_650 = GpuInfo("Qualcomm", "Adreno (TM) 650", "Adreno 650")
    private val GPU_ADRENO_642L = GpuInfo("Qualcomm", "Adreno (TM) 642L", "Adreno 642L")
    private val GPU_ADRENO_640 = GpuInfo("Qualcomm", "Adreno (TM) 640", "Adreno 640")
    private val GPU_ADRENO_630 = GpuInfo("Qualcomm", "Adreno (TM) 630", "Adreno 630")
    private val GPU_ADRENO_620 = GpuInfo("Qualcomm", "Adreno (TM) 620", "Adreno 620")
    private val GPU_ADRENO_619 = GpuInfo("Qualcomm", "Adreno (TM) 619", "Adreno 619")
    private val GPU_ADRENO_618 = GpuInfo("Qualcomm", "Adreno (TM) 618", "Adreno 618")
    private val GPU_ADRENO_540 = GpuInfo("Qualcomm", "Adreno (TM) 540", "Adreno 540")
    private val GPU_ADRENO_530 = GpuInfo("Qualcomm", "Adreno (TM) 530", "Adreno 530")
    private val GPU_ADRENO_512 = GpuInfo("Qualcomm", "Adreno (TM) 512", "Adreno 512")
    private val GPU_ADRENO_506 = GpuInfo("Qualcomm", "Adreno (TM) 506", "Adreno 506")
    private val GPU_ADRENO_430 = GpuInfo("Qualcomm", "Adreno (TM) 430", "Adreno 430")
    private val GPU_ADRENO_420 = GpuInfo("Qualcomm", "Adreno (TM) 420", "Adreno 420")
    private val GPU_ADRENO_330 = GpuInfo("Qualcomm", "Adreno (TM) 330", "Adreno 330")
    private val GPU_ADRENO_305 = GpuInfo("Qualcomm", "Adreno (TM) 305", "Adreno 305")
    private val GPU_MALI_G925 = GpuInfo("ARM", "Mali-G925-Immortalis MC12", "Immortalis G925")
    private val GPU_MALI_G720 = GpuInfo("ARM", "Mali-G720-Immortalis MC12", "Mali-G720")
    private val GPU_MALI_G715 = GpuInfo("ARM", "Mali-G715-Immortalis MC11", "Mali-G715")
    private val GPU_MALI_G710 = GpuInfo("ARM", "Mali-G710 MC10", "Mali-G710")
    private val GPU_MALI_G615 = GpuInfo("ARM", "Mali-G615 MC6", "Mali-G615")
    private val GPU_MALI_G610 = GpuInfo("ARM", "Mali-G610 MC6", "Mali-G610")
    private val GPU_MALI_G78 = GpuInfo("ARM", "Mali-G78 MP14", "Mali-G78")
    private val GPU_MALI_G76 = GpuInfo("ARM", "Mali-G76 MP10", "Mali-G76")
    private val GPU_MALI_G72 = GpuInfo("ARM", "Mali-G72 MP18", "Mali-G72")
    private val GPU_MALI_G68 = GpuInfo("ARM", "Mali-G68 MC4", "Mali-G68")
    private val GPU_MALI_G57 = GpuInfo("ARM", "Mali-G57 MC2", "Mali-G57")
    private val GPU_MALI_T760 = GpuInfo("ARM", "Mali-T760 MP8", "Mali-T760")
    private val GPU_XCLIPSE_940 = GpuInfo("Samsung", "Samsung Xclipse 940", "Xclipse 940")
    private val GPU_POWERVR_IMG = GpuInfo("Imagination Technologies", "PowerVR DXT-48-1536", "PowerVR DXT")
    private val GPU_POWERVR_P544 = GpuInfo("Imagination Technologies", "PowerVR SGX 544MP", "PowerVR SGX544")
    private val GPU_POWERVR_G6430 = GpuInfo("Imagination Technologies", "PowerVR Rogue G6430", "PowerVR G6430")
    private val GPU_APPLE = GpuInfo("Apple Inc.", "Apple GPU", "Apple GPU")
    private val GPU_WIN_RTX = GpuInfo("Google Inc. (NVIDIA)", "ANGLE (NVIDIA, NVIDIA GeForce RTX 4060 Direct3D11 vs_5_0 ps_5_0, D3D11)", "RTX 4060")
    private val GPU_WIN_INTEL = GpuInfo("Google Inc. (Intel)", "ANGLE (Intel, Intel(R) Iris(R) Xe Graphics Direct3D11 vs_5_0 ps_5_0, D3D11)", "Iris Xe")
    private val GPU_MAC_M4 = GpuInfo("Apple Inc.", "Apple M4", "Apple M4")
    private val GPU_MAC_M3 = GpuInfo("Apple Inc.", "Apple M3", "Apple M3")

    private fun phone(
        id: String,
        brand: PhoneBrand,
        osFamily: PhoneOsFamily,
        osVersionLabel: String,
        deviceName: String,
        modelCode: String,
        buildId: String,
        browserVersion: String,
        userAgent: String,
        ramGb: Int,
        romGb: Int,
        wPx: Int,
        hPx: Int,
        cssW: Int,
        cssH: Int,
        dpr: Double,
        cores: Int,
        gpu: GpuInfo
    ): PhoneVersionProfile {
        val (chip, mah) = resolveRealChipAndBattery(id, brand, osFamily, deviceName, gpu)
        return PhoneVersionProfile(
            id = id,
            brand = brand,
            osFamily = osFamily,
            osVersionLabel = osVersionLabel,
            deviceName = deviceName,
            modelCode = modelCode,
            buildId = buildId,
            browserVersion = browserVersion,
            userAgent = userAgent,
            ramGb = ramGb,
            romGb = romGb,
            screenWidthPx = wPx,
            screenHeightPx = hPx,
            cssWidth = cssW,
            cssHeight = cssH,
            dpr = dpr,
            cpuCores = cores,
            gpuVendor = gpu.vendor,
            gpuRenderer = gpu.renderer,
            gpuShortName = gpu.shortName,
            processorName = chip,
            batteryMah = mah
        )
    }

    private fun resolveRealChipAndBattery(
        id: String,
        brand: PhoneBrand,
        osFamily: PhoneOsFamily,
        deviceName: String,
        gpu: GpuInfo
    ): Pair<String, Int> {
        val d = deviceName.lowercase()
        val g = gpu.shortName.lowercase()
        val chip = when {
            osFamily == PhoneOsFamily.WINDOWS -> if (g.contains("rtx")) "Intel Core i7-13700H" else "Intel Core i5-1340P"
            osFamily == PhoneOsFamily.MACOS -> if (g.contains("m4")) "Apple M4" else "Apple M3"
            d.contains("iphone 17 pro") -> "Apple A19 Pro"
            d.contains("iphone 17") -> "Apple A19"
            d.contains("iphone 16 pro") -> "Apple A18 Pro"
            d.contains("iphone 16") -> "Apple A18"
            d.contains("iphone 15 pro") -> "Apple A17 Pro"
            d.contains("iphone 15") -> "Apple A16 Bionic"
            d.contains("iphone 14 pro") -> "Apple A16 Bionic"
            d.contains("iphone 14") -> "Apple A15 Bionic"
            d.contains("iphone 13") || d.contains("iphone se (3rd") -> "Apple A15 Bionic"
            d.contains("iphone 12") -> "Apple A14 Bionic"
            d.contains("iphone 11") || d.contains("iphone se (2nd") -> "Apple A13 Bionic"
            d.contains("iphone xs") -> "Apple A12 Bionic"
            d.contains("iphone x") || d.contains("iphone 8") -> "Apple A11 Bionic"
            d.contains("iphone 7") -> "Apple A10 Fusion"
            d.contains("iphone 6") -> "Apple A8"
            d.contains("iphone 5s") -> "Apple A7"
            d.contains("pixel 10") -> "Google Tensor G5"
            d.contains("pixel 9") -> "Google Tensor G4"
            d.contains("pixel 8") -> "Google Tensor G3"
            d.contains("pixel 7") -> "Google Tensor G2"
            d.contains("pixel 6") -> "Google Tensor"
            d.contains("pixel 5") -> "Snapdragon 765G"
            d.contains("pixel 4") -> "Snapdragon 855"
            d.contains("pixel 3") -> "Snapdragon 845"
            d.contains("pixel 2") -> "Snapdragon 835"
            d == "google pixel" -> "Snapdragon 821"
            g.contains("adreno 830") -> "Snapdragon 8 Elite"
            g.contains("adreno 810") -> "Snapdragon 7s Gen 3"
            g.contains("adreno 750") -> "Snapdragon 8 Gen 3"
            g.contains("adreno 740") -> "Snapdragon 8 Gen 2"
            g.contains("adreno 735") -> "Snapdragon 8s Gen 3"
            g.contains("adreno 732") -> "Snapdragon 7+ Gen 3"
            g.contains("adreno 730") -> "Snapdragon 8 Gen 1"
            g.contains("adreno 720") -> "Snapdragon 7 Gen 3"
            g.contains("adreno 710") -> "Snapdragon 7s Gen 2"
            g.contains("adreno 660") -> "Snapdragon 888"
            g.contains("adreno 650") -> "Snapdragon 865"
            g.contains("adreno 644") -> "Snapdragon 7 Gen 1"
            g.contains("adreno 642") -> "Snapdragon 778G"
            g.contains("adreno 640") -> "Snapdragon 855"
            g.contains("adreno 630") -> "Snapdragon 845"
            g.contains("adreno 620") -> "Snapdragon 765G"
            g.contains("adreno 619") -> "Snapdragon 695"
            g.contains("adreno 618") -> "Snapdragon 732G"
            g.contains("adreno 610") -> "Snapdragon 680"
            g.contains("adreno 540") -> "Snapdragon 835"
            g.contains("adreno 530") -> "Snapdragon 820"
            g.contains("adreno 512") -> "Snapdragon 660"
            g.contains("adreno 509") -> "Snapdragon 636"
            g.contains("adreno 506") -> "Snapdragon 625"
            g.contains("adreno 430") -> "Snapdragon 810"
            g.contains("adreno 420") -> "Snapdragon 805"
            g.contains("adreno 330") -> "Snapdragon 801"
            g.contains("adreno 306") -> "Snapdragon 410"
            g.contains("adreno 305") -> "Snapdragon 400"
            g.contains("immortalis g925") -> "MediaTek Dimensity 9400"
            g.contains("mali-g720") -> "MediaTek Dimensity 9300+"
            g.contains("mali-g715") -> "MediaTek Dimensity 8300"
            g.contains("mali-g710") -> "MediaTek Dimensity 9000"
            g.contains("mali-g615") -> "MediaTek Dimensity 8200"
            g.contains("mali-g610") -> "MediaTek Dimensity 8100"
            g.contains("mali-g78") -> "Exynos 2100"
            g.contains("mali-g76") -> "Exynos 9820"
            g.contains("mali-g72") -> "Exynos 9810"
            g.contains("mali-g68") -> "Exynos 1380"
            g.contains("mali-g57") -> "MediaTek Helio G99"
            g.contains("mali-g71") -> "Exynos 8895"
            g.contains("mali-t880") -> "Exynos 8890"
            g.contains("mali-t760") -> "Exynos 7420"
            g.contains("xclipse 940") -> "Samsung Exynos 2400"
            g.contains("powervr g6430") -> "Intel Atom Z3580"
            g.contains("powervr sgx544") -> "Exynos 5410 Octa"
            else -> if (brand == PhoneBrand.SAMSUNG) "Samsung Exynos" else "Octa-Core SoC"
        }

        val mah = when {
            osFamily == PhoneOsFamily.WINDOWS || osFamily == PhoneOsFamily.MACOS -> 0
            d.contains("iphone 17 pro max") -> 4823
            d.contains("iphone 17 pro") -> 3720
            d.contains("iphone 17 air") -> 3270
            d.contains("iphone 17") -> 3692
            d.contains("iphone 16 pro max") -> 4685
            d.contains("iphone 16 pro") -> 3582
            d.contains("iphone 16 plus") -> 4674
            d.contains("iphone 16e") -> 4005
            d.contains("iphone 16") -> 3561
            d.contains("iphone 15 pro max") -> 4441
            d.contains("iphone 15 pro") -> 3274
            d.contains("iphone 15 plus") -> 4383
            d.contains("iphone 15") -> 3349
            d.contains("iphone 14 pro max") -> 4323
            d.contains("iphone 14 pro") -> 3200
            d.contains("iphone 14") -> 3279
            d.contains("iphone 13 pro max") -> 4352
            d.contains("iphone 13") -> 3240
            d.contains("iphone 12 pro max") -> 3687
            d.contains("iphone 12") -> 2815
            d.contains("iphone 11") -> 3110
            d.contains("iphone xs max") -> 3174
            d.contains("iphone se (3rd") -> 2018
            d.contains("iphone se (2nd") -> 1821
            d.contains("iphone 8 plus") -> 2691
            d.contains("iphone x") -> 2716
            d.contains("iphone 7") -> 1960
            d.contains("iphone 6") -> 1810
            d.contains("iphone 5s") -> 1560
            d.contains("z fold 7") -> 4400
            d.contains("z fold 6") -> 4400
            d.contains("z flip 6") -> 4000
            d.contains("s26 ultra") -> 5200
            d.contains("s25 ultra") -> 5000
            d.contains("s25 edge") -> 3900
            d.contains("s25+") -> 4900
            d.contains("s25") -> 4000
            d.contains("s24 ultra") -> 5000
            d.contains("s24+") -> 4900
            d.contains("s24 fe") -> 4700
            d.contains("s23 ultra") -> 5000
            d.contains("s23 fe") -> 4500
            d.contains("s22 ultra") -> 5000
            d.contains("s21 ultra") -> 5000
            d.contains("s21 fe") -> 4500
            d.contains("s20 ultra") -> 5000
            d.contains("note 20 ultra") -> 4500
            d.contains("s10") -> 3400
            d.contains("note 9") -> 4000
            d.contains("s9") -> 3000
            d.contains("s8") -> 3000
            d.contains("s7") -> 3000
            d.contains("s6") -> 2550
            d.contains("s5") -> 2800
            d.contains("s4") -> 2600
            d.contains("note 3") -> 3200
            d.contains("j5") -> 3100
            d.contains("pixel 10 pro xl") -> 5200
            d.contains("pixel 10 pro") -> 4870
            d.contains("pixel 10") -> 4970
            d.contains("pixel 9 pro xl") -> 5060
            d.contains("pixel 9 pro fold") -> 4650
            d.contains("pixel 9 pro") -> 4700
            d.contains("pixel 9a") -> 5100
            d.contains("pixel 9") -> 4700
            d.contains("pixel 8 pro") -> 5050
            d.contains("pixel 8a") -> 4492
            d.contains("pixel 8") -> 4575
            d.contains("pixel 7 pro") -> 5000
            d.contains("pixel 7a") -> 4385
            d.contains("pixel 6") -> 4614
            d.contains("pixel 5") -> 4080
            d.contains("pixel 4 xl") -> 3700
            d.contains("pixel 3 xl") -> 3430
            d.contains("pixel 2") -> 2700
            d == "google pixel" -> 2770
            d.contains("nexus 6p") -> 3450
            d.contains("nexus 6") -> 3220
            d.contains("nexus 5") -> 2300
            d.contains("oneplus 13r") -> 6000
            d.contains("oneplus 13") -> 6000
            d.contains("oneplus 12") -> 5400
            d.contains("oneplus 11") -> 5000
            d.contains("oneplus 10 pro") -> 5000
            d.contains("oneplus 9") -> 4500
            d.contains("oneplus open") -> 4805
            d.contains("nord 4") || d.contains("nord ce 4") -> 5500
            d.contains("xiaomi 15 ultra") -> 5410
            d.contains("xiaomi 15 pro") -> 6100
            d.contains("xiaomi 15") -> 5240
            d.contains("poco x7 pro") -> 6000
            d.contains("note 14 pro+") -> 6200
            d.contains("note 14 pro") -> 5500
            d.contains("find x8 pro") -> 5910
            d.contains("find x8") -> 5630
            d.contains("x200") -> 6000
            d.contains("iqoo 13") -> 6150
            d.contains("gt 7 pro") -> 6500
            d.contains("gt 7") -> 6500
            d.contains("rog phone 9") -> 5800
            d.contains("rog phone 8") -> 5500
            d.contains("magic7 pro") -> 5850
            d.contains("magic6 pro") -> 5600
            d.contains("pova 6 pro") -> 6000
            id.startsWith("a44_") || id.startsWith("a5_") -> 2800
            id.startsWith("a6_") || id.startsWith("a7_") -> 3000
            id.startsWith("a8_") || id.startsWith("a9_") -> 3500
            else -> 5000
        }
        return chip to mah
    }

    val profiles: List<PhoneVersionProfile> by lazy {
        listOf(
            // ==================== ANDROID 16 ====================
            phone(
                "a16_s26u", PhoneBrand.SAMSUNG, PhoneOsFamily.ANDROID_16, "Android 16",
                "Samsung Galaxy S26 Ultra", "SM-S948B", "BP2A.260205.002", "Chrome 140",
                androidUa("16", "SM-S948B Build/BP2A.260205.002", "140.0.7280.42"),
                16, 512, 1440, 3120, 412, 892, 3.5, 8, GPU_ADRENO_830
            ),
            phone(
                "a16_pixel10pxl", PhoneBrand.GOOGLE_PIXEL, PhoneOsFamily.ANDROID_16, "Android 16",
                "Google Pixel 10 Pro XL", "Pixel 10 Pro XL", "BD3A.250805.004", "Chrome 139",
                androidUa("16", "Pixel 10 Pro XL Build/BD3A.250805.004", "139.0.7258.90"),
                16, 256, 1344, 2992, 448, 998, 3.0, 8, GPU_POWERVR_IMG
            ),
            phone(
                "a16_pixel10p", PhoneBrand.GOOGLE_PIXEL, PhoneOsFamily.ANDROID_16, "Android 16",
                "Google Pixel 10 Pro", "Pixel 10 Pro", "BD3A.250805.004", "Chrome 139",
                androidUa("16", "Pixel 10 Pro Build/BD3A.250805.004", "139.0.7258.90"),
                16, 256, 1280, 2856, 427, 952, 3.0, 8, GPU_POWERVR_IMG
            ),
            phone(
                "a16_pixel10", PhoneBrand.GOOGLE_PIXEL, PhoneOsFamily.ANDROID_16, "Android 16",
                "Google Pixel 10", "Pixel 10", "BD3A.250805.004", "Chrome 138",
                androidUa("16", "Pixel 10 Build/BD3A.250805.004", "138.0.7204.112"),
                12, 128, 1080, 2424, 412, 924, 2.625, 8, GPU_POWERVR_IMG
            ),
            phone(
                "a16_zfold7", PhoneBrand.SAMSUNG, PhoneOsFamily.ANDROID_16, "Android 16",
                "Samsung Galaxy Z Fold 7", "SM-F966B", "BP2A.250705.012", "Chrome 138",
                androidUa("16", "SM-F966B Build/BP2A.250705.012", "138.0.7204.112"),
                12, 512, 1968, 2184, 384, 854, 3.0, 8, GPU_ADRENO_830
            ),
            phone(
                "a16_pixel9pxl", PhoneBrand.GOOGLE_PIXEL, PhoneOsFamily.ANDROID_16, "Android 16",
                "Google Pixel 9 Pro XL", "Pixel 9 Pro XL", "BP22.250325.006", "Chrome 136",
                androidUa("16", "Pixel 9 Pro XL Build/BP22.250325.006", "136.0.7103.60"),
                16, 256, 1344, 2992, 448, 998, 3.0, 8, GPU_MALI_G715
            ),
            phone(
                "a16_pixel9", PhoneBrand.GOOGLE_PIXEL, PhoneOsFamily.ANDROID_16, "Android 16",
                "Google Pixel 9", "Pixel 9", "BP22.250325.006", "Chrome 135",
                androidUa("16", "Pixel 9 Build/BP22.250325.006", "135.0.7049.111"),
                12, 128, 1080, 2424, 412, 924, 2.625, 8, GPU_MALI_G715
            ),
            phone(
                "a16_s25u", PhoneBrand.SAMSUNG, PhoneOsFamily.ANDROID_16, "Android 16",
                "Samsung Galaxy S25 Ultra", "SM-S938B", "AP3A.250405.002", "Chrome 136",
                androidUa("16", "SM-S938B Build/AP3A.250405.002", "136.0.7103.60"),
                12, 256, 1440, 3120, 412, 892, 3.5, 8, GPU_ADRENO_830
            ),
            phone(
                "a16_xiaomi15u", PhoneBrand.XIAOMI, PhoneOsFamily.ANDROID_16, "Android 16",
                "Xiaomi 15 Ultra", "25010PN30G", "BP2A.250305.019", "Chrome 135",
                androidUa("16", "25010PN30G Build/BP2A.250305.019", "135.0.7049.100"),
                16, 512, 1440, 3200, 412, 915, 3.5, 8, GPU_ADRENO_830
            ),
            phone(
                "a16_op13", PhoneBrand.ONEPLUS, PhoneOsFamily.ANDROID_16, "Android 16",
                "OnePlus 13", "CPH2653", "BP2A.250305.019", "Chrome 135",
                androidUa("16", "CPH2653 Build/BP2A.250305.019", "135.0.7049.111"),
                16, 512, 1440, 3168, 412, 906, 3.5, 8, GPU_ADRENO_830
            ),

            // ==================== ANDROID 15 ====================
            phone(
                "a15_s25u", PhoneBrand.SAMSUNG, PhoneOsFamily.ANDROID_15, "Android 15",
                "Samsung Galaxy S25 Ultra", "SM-S938B", "AP3A.240905.015.A2", "Chrome 134",
                androidUa("15", "SM-S938B Build/AP3A.240905.015.A2", "134.0.6998.135"),
                12, 256, 1440, 3120, 412, 892, 3.5, 8, GPU_ADRENO_830
            ),
            phone(
                "a15_s25_edge", PhoneBrand.SAMSUNG, PhoneOsFamily.ANDROID_15, "Android 15",
                "Samsung Galaxy S25 Edge", "SM-S937B", "AP3A.240905.015.A2", "Chrome 135",
                androidUa("15", "SM-S937B Build/AP3A.240905.015.A2", "135.0.7049.100"),
                12, 256, 1440, 3120, 412, 892, 3.5, 8, GPU_ADRENO_830
            ),
            phone(
                "a15_s25p", PhoneBrand.SAMSUNG, PhoneOsFamily.ANDROID_15, "Android 15",
                "Samsung Galaxy S25+", "SM-S936B", "AP3A.240905.015.A2", "Chrome 134",
                androidUa("15", "SM-S936B Build/AP3A.240905.015.A2", "134.0.6998.108"),
                12, 256, 1440, 3120, 412, 892, 3.5, 8, GPU_ADRENO_830
            ),
            phone(
                "a15_s25", PhoneBrand.SAMSUNG, PhoneOsFamily.ANDROID_15, "Android 15",
                "Samsung Galaxy S25", "SM-S931B", "AP3A.240905.015.A2", "Chrome 133",
                androidUa("15", "SM-S931B Build/AP3A.240905.015.A2", "133.0.6943.137"),
                12, 128, 1080, 2340, 360, 780, 3.0, 8, GPU_ADRENO_830
            ),
            phone(
                "a15_s24u", PhoneBrand.SAMSUNG, PhoneOsFamily.ANDROID_15, "Android 15",
                "Samsung Galaxy S24 Ultra", "SM-S928B", "AP3A.240905.015", "Chrome 134",
                androidUa("15", "SM-S928B Build/AP3A.240905.015", "134.0.6998.135"),
                12, 256, 1440, 3120, 412, 892, 3.5, 8, GPU_ADRENO_750
            ),
            phone(
                "a15_zfold6", PhoneBrand.SAMSUNG, PhoneOsFamily.ANDROID_15, "Android 15",
                "Samsung Galaxy Z Fold 6", "SM-F956B", "AP3A.240905.015.A2", "Chrome 134",
                androidUa("15", "SM-F956B Build/AP3A.240905.015.A2", "134.0.6998.96"),
                12, 512, 1856, 2160, 344, 882, 2.8, 8, GPU_ADRENO_750
            ),
            phone(
                "a15_zflip6", PhoneBrand.SAMSUNG, PhoneOsFamily.ANDROID_15, "Android 15",
                "Samsung Galaxy Z Flip 6", "SM-F741B", "AP3A.240905.015.A2", "Chrome 134",
                androidUa("15", "SM-F741B Build/AP3A.240905.015.A2", "134.0.6998.96"),
                12, 256, 1080, 2640, 412, 1006, 2.625, 8, GPU_ADRENO_750
            ),
            phone(
                "a15_a56", PhoneBrand.SAMSUNG, PhoneOsFamily.ANDROID_15, "Android 15",
                "Samsung Galaxy A56 5G", "SM-A566B", "AP3A.240905.015.A2", "Chrome 134",
                androidUa("15", "SM-A566B Build/AP3A.240905.015.A2", "134.0.6998.108"),
                8, 256, 1080, 2340, 384, 832, 2.8125, 8, GPU_XCLIPSE_940
            ),
            phone(
                "a15_a36", PhoneBrand.SAMSUNG, PhoneOsFamily.ANDROID_15, "Android 15",
                "Samsung Galaxy A36 5G", "SM-A366B", "AP3A.240905.015.A2", "Chrome 134",
                androidUa("15", "SM-A366B Build/AP3A.240905.015.A2", "134.0.6998.96"),
                8, 128, 1080, 2340, 384, 832, 2.8125, 8, GPU_ADRENO_710
            ),
            phone(
                "a15_a55", PhoneBrand.SAMSUNG, PhoneOsFamily.ANDROID_15, "Android 15",
                "Samsung Galaxy A55 5G", "SM-A556B", "AP3A.240905.015.A2", "Chrome 133",
                androidUa("15", "SM-A556B Build/AP3A.240905.015.A2", "133.0.6943.121"),
                8, 128, 1080, 2340, 384, 832, 2.8125, 8, GPU_XCLIPSE_940
            ),
            phone(
                "a15_a16", PhoneBrand.SAMSUNG, PhoneOsFamily.ANDROID_15, "Android 15",
                "Samsung Galaxy A16 5G", "SM-A166P", "AP3A.240905.015.A2", "Chrome 133",
                androidUa("15", "SM-A166P Build/AP3A.240905.015.A2", "133.0.6943.100"),
                6, 128, 1080, 2340, 412, 892, 2.625, 8, GPU_MALI_G68
            ),
            phone(
                "a15_pixel9pxl", PhoneBrand.GOOGLE_PIXEL, PhoneOsFamily.ANDROID_15, "Android 15",
                "Google Pixel 9 Pro XL", "Pixel 9 Pro XL", "AP4A.250205.002", "Chrome 134",
                androidUa("15", "Pixel 9 Pro XL Build/AP4A.250205.002", "134.0.6998.135"),
                16, 256, 1344, 2992, 448, 998, 3.0, 8, GPU_MALI_G715
            ),
            phone(
                "a15_pixel9p", PhoneBrand.GOOGLE_PIXEL, PhoneOsFamily.ANDROID_15, "Android 15",
                "Google Pixel 9 Pro", "Pixel 9 Pro", "AP4A.250205.002", "Chrome 134",
                androidUa("15", "Pixel 9 Pro Build/AP4A.250205.002", "134.0.6998.108"),
                16, 256, 1280, 2856, 427, 952, 3.0, 8, GPU_MALI_G715
            ),
            phone(
                "a15_pixel9a", PhoneBrand.GOOGLE_PIXEL, PhoneOsFamily.ANDROID_15, "Android 15",
                "Google Pixel 9a", "Pixel 9a", "AP4A.250305.002", "Chrome 134",
                androidUa("15", "Pixel 9a Build/AP4A.250305.002", "134.0.6998.135"),
                8, 128, 1080, 2424, 412, 924, 2.625, 8, GPU_MALI_G715
            ),
            phone(
                "a15_pixel9pf", PhoneBrand.GOOGLE_PIXEL, PhoneOsFamily.ANDROID_15, "Android 15",
                "Google Pixel 9 Pro Fold", "Pixel 9 Pro Fold", "AP4A.250205.002", "Chrome 134",
                androidUa("15", "Pixel 9 Pro Fold Build/AP4A.250205.002", "134.0.6998.108"),
                16, 256, 1080, 2424, 412, 924, 2.625, 8, GPU_MALI_G715
            ),
            phone(
                "a15_pixel8p", PhoneBrand.GOOGLE_PIXEL, PhoneOsFamily.ANDROID_15, "Android 15",
                "Google Pixel 8 Pro", "Pixel 8 Pro", "AP4A.250105.002", "Chrome 133",
                androidUa("15", "Pixel 8 Pro Build/AP4A.250105.002", "133.0.6943.137"),
                12, 256, 1344, 2992, 448, 998, 3.0, 9, GPU_MALI_G715
            ),
            phone(
                "a15_xiaomi15p", PhoneBrand.XIAOMI, PhoneOsFamily.ANDROID_15, "Android 15",
                "Xiaomi 15 Pro", "24101PNB7C", "AP3A.240905.015.A2", "Chrome 134",
                androidUa("15", "24101PNB7C Build/AP3A.240905.015.A2", "134.0.6998.135"),
                16, 512, 1440, 3200, 412, 915, 3.5, 8, GPU_ADRENO_830
            ),
            phone(
                "a15_xiaomi15", PhoneBrand.XIAOMI, PhoneOsFamily.ANDROID_15, "Android 15",
                "Xiaomi 15", "24129PN74G", "AP3A.240905.015.A2", "Chrome 134",
                androidUa("15", "24129PN74G Build/AP3A.240905.015.A2", "134.0.6998.135"),
                12, 256, 1200, 2670, 400, 890, 3.0, 8, GPU_ADRENO_830
            ),
            phone(
                "a15_rn14pp", PhoneBrand.XIAOMI, PhoneOsFamily.ANDROID_15, "Android 15",
                "Redmi Note 14 Pro+", "24115RA8EG", "AP3A.240905.015.A2", "Chrome 133",
                androidUa("15", "24115RA8EG Build/AP3A.240905.015.A2", "133.0.6943.137"),
                12, 512, 1220, 2712, 407, 904, 3.0, 8, GPU_ADRENO_810_FALLBACK()
            ),
            phone(
                "a15_rn14p", PhoneBrand.XIAOMI, PhoneOsFamily.ANDROID_15, "Android 15",
                "Redmi Note 14 Pro 5G", "24090RA29G", "AP3A.240905.015.A2", "Chrome 133",
                androidUa("15", "24090RA29G Build/AP3A.240905.015.A2", "133.0.6943.121"),
                8, 256, 1220, 2712, 407, 904, 3.0, 8, GPU_MALI_G615
            ),
            phone(
                "a15_pocox7p", PhoneBrand.XIAOMI, PhoneOsFamily.ANDROID_15, "Android 15",
                "POCO X7 Pro", "2412DPC0AG", "AP3A.240905.015.A2", "Chrome 134",
                androidUa("15", "2412DPC0AG Build/AP3A.240905.015.A2", "134.0.6998.108"),
                12, 256, 1220, 2712, 407, 904, 3.0, 8, GPU_MALI_G720
            ),
            phone(
                "a15_op13", PhoneBrand.ONEPLUS, PhoneOsFamily.ANDROID_15, "Android 15",
                "OnePlus 13", "CPH2653", "AP3A.240617.008", "Chrome 134",
                androidUa("15", "CPH2653 Build/AP3A.240617.008", "134.0.6998.135"),
                16, 512, 1440, 3168, 412, 906, 3.5, 8, GPU_ADRENO_830
            ),
            phone(
                "a15_op13r", PhoneBrand.ONEPLUS, PhoneOsFamily.ANDROID_15, "Android 15",
                "OnePlus 13R", "CPH2645", "AP3A.240617.008", "Chrome 134",
                androidUa("15", "CPH2645 Build/AP3A.240617.008", "134.0.6998.108"),
                12, 256, 1264, 2780, 421, 927, 3.0, 8, GPU_ADRENO_750
            ),
            phone(
                "a15_op12", PhoneBrand.ONEPLUS, PhoneOsFamily.ANDROID_15, "Android 15",
                "OnePlus 12", "CPH2581", "AP3A.240617.008", "Chrome 133",
                androidUa("15", "CPH2581 Build/AP3A.240617.008", "133.0.6943.137"),
                16, 512, 1440, 3168, 412, 906, 3.5, 8, GPU_ADRENO_750
            ),
            phone(
                "a15_findx8p", PhoneBrand.OPPO, PhoneOsFamily.ANDROID_15, "Android 15",
                "OPPO Find X8 Pro", "CPH2659", "AP3A.240617.008", "Chrome 134",
                androidUa("15", "CPH2659 Build/AP3A.240617.008", "134.0.6998.108"),
                16, 512, 1264, 2780, 421, 927, 3.0, 8, GPU_MALI_G925
            ),
            phone(
                "a15_findx8", PhoneBrand.OPPO, PhoneOsFamily.ANDROID_15, "Android 15",
                "OPPO Find X8", "CPH2651", "AP3A.240617.008", "Chrome 134",
                androidUa("15", "CPH2651 Build/AP3A.240617.008", "134.0.6998.96"),
                12, 256, 1256, 2760, 419, 920, 3.0, 8, GPU_MALI_G925
            ),
            phone(
                "a15_reno13p", PhoneBrand.OPPO, PhoneOsFamily.ANDROID_15, "Android 15",
                "OPPO Reno 13 Pro", "CPH2697", "AP3A.240617.008", "Chrome 133",
                androidUa("15", "CPH2697 Build/AP3A.240617.008", "133.0.6943.137"),
                12, 512, 1272, 2800, 424, 933, 3.0, 8, GPU_MALI_G615
            ),
            phone(
                "a15_x200u", PhoneBrand.VIVO, PhoneOsFamily.ANDROID_15, "Android 15",
                "Vivo X200 Ultra", "V2454A", "AP3A.240905.015.A2", "Chrome 135",
                androidUa("15", "V2454A Build/AP3A.240905.015.A2", "135.0.7049.100"),
                16, 512, 1440, 3168, 412, 906, 3.5, 8, GPU_ADRENO_830
            ),
            phone(
                "a15_x200p", PhoneBrand.VIVO, PhoneOsFamily.ANDROID_15, "Android 15",
                "Vivo X200 Pro", "V2413", "AP3A.240905.015.A2", "Chrome 134",
                androidUa("15", "V2413 Build/AP3A.240905.015.A2", "134.0.6998.135"),
                16, 512, 1260, 2800, 420, 933, 3.0, 8, GPU_MALI_G925
            ),
            phone(
                "a15_vivov50", PhoneBrand.VIVO, PhoneOsFamily.ANDROID_15, "Android 15",
                "Vivo V50", "V2427", "AP3A.240905.015.A2", "Chrome 133",
                androidUa("15", "V2427 Build/AP3A.240905.015.A2", "133.0.6943.121"),
                8, 256, 1080, 2392, 393, 870, 2.75, 8, GPU_ADRENO_720
            ),
            phone(
                "a15_iqoo13", PhoneBrand.VIVO, PhoneOsFamily.ANDROID_15, "Android 15",
                "iQOO 13", "I2401", "AP3A.240905.015.A2", "Chrome 133",
                androidUa("15", "I2401 Build/AP3A.240905.015.A2", "133.0.6943.137"),
                16, 512, 1440, 3168, 412, 906, 3.5, 8, GPU_ADRENO_830
            ),
            phone(
                "a15_iqoo_neo10", PhoneBrand.VIVO, PhoneOsFamily.ANDROID_15, "Android 15",
                "iQOO Neo 10", "I2405", "AP3A.240905.015.A2", "Chrome 134",
                androidUa("15", "I2405 Build/AP3A.240905.015.A2", "134.0.6998.96"),
                12, 256, 1260, 2800, 420, 933, 3.0, 8, GPU_ADRENO_750
            ),
            phone(
                "a15_gt7p", PhoneBrand.REALME, PhoneOsFamily.ANDROID_15, "Android 15",
                "Realme GT 7 Pro", "RMX5011", "AP3A.240617.008", "Chrome 133",
                androidUa("15", "RMX5011 Build/AP3A.240617.008", "133.0.6943.121"),
                12, 256, 1264, 2780, 421, 927, 3.0, 8, GPU_ADRENO_830
            ),
            phone(
                "a15_gt7", PhoneBrand.REALME, PhoneOsFamily.ANDROID_15, "Android 15",
                "Realme GT 7", "RMX5061", "AP3A.240617.008", "Chrome 134",
                androidUa("15", "RMX5061 Build/AP3A.240617.008", "134.0.6998.108"),
                12, 256, 1264, 2780, 421, 927, 3.0, 8, GPU_MALI_G925
            ),
            phone(
                "a15_realme14pp", PhoneBrand.REALME, PhoneOsFamily.ANDROID_15, "Android 15",
                "Realme 14 Pro+", "RMX5051", "AP3A.240617.008", "Chrome 133",
                androidUa("15", "RMX5051 Build/AP3A.240617.008", "133.0.6943.121"),
                12, 256, 1272, 2800, 424, 933, 3.0, 8, GPU_ADRENO_710
            ),
            phone(
                "a15_nothing3ap", PhoneBrand.NOTHING, PhoneOsFamily.ANDROID_15, "Android 15",
                "Nothing Phone (3a) Pro", "A059P", "AP3A.240905.015.A2", "Chrome 134",
                androidUa("15", "A059P Build/AP3A.240905.015.A2", "134.0.6998.108"),
                12, 256, 1080, 2392, 412, 912, 2.625, 8, GPU_ADRENO_710
            ),
            phone(
                "a15_nothing2ap", PhoneBrand.NOTHING, PhoneOsFamily.ANDROID_15, "Android 15",
                "Nothing Phone (2a) Plus", "A142P", "AP3A.240905.015.A2", "Chrome 134",
                androidUa("15", "A142P Build/AP3A.240905.015.A2", "134.0.6998.96"),
                12, 256, 1084, 2412, 412, 917, 2.625, 8, GPU_MALI_G610
            ),
            phone(
                "a15_rog9", PhoneBrand.ASUS, PhoneOsFamily.ANDROID_15, "Android 15",
                "ASUS ROG Phone 9", "ASUS_AI2501", "AP3A.240905.015", "Chrome 134",
                androidUa("15", "ASUS_AI2501 Build/AP3A.240905.015", "134.0.6998.135"),
                16, 512, 1080, 2400, 412, 915, 2.625, 8, GPU_ADRENO_830
            ),
            phone(
                "a15_magic7p", PhoneBrand.HONOR, PhoneOsFamily.ANDROID_15, "Android 15",
                "Honor Magic7 Pro", "PTP-N49", "AP3A.240905.015", "Chrome 133",
                androidUa("15", "PTP-N49 Build/AP3A.240905.015", "133.0.6943.137"),
                12, 512, 1280, 2800, 427, 933, 3.0, 8, GPU_ADRENO_830
            ),
            phone(
                "a15_itel_s25u", PhoneBrand.INFINIX_TECNO, PhoneOsFamily.ANDROID_15, "Android 15",
                "Itel S25 Ultra", "S686LN", "AP3A.240905.015.A2", "Chrome 132",
                androidUa("15", "S686LN Build/AP3A.240905.015.A2", "132.0.6834.163"),
                8, 256, 1080, 2436, 412, 929, 2.625, 8, GPU_MALI_G57
            ),

            // ==================== ANDROID 14 ====================
            phone(
                "a14_s24u", PhoneBrand.SAMSUNG, PhoneOsFamily.ANDROID_14, "Android 14",
                "Samsung Galaxy S24 Ultra", "SM-S928B", "UP1A.231005.007", "Chrome 131",
                androidUa("14", "SM-S928B Build/UP1A.231005.007", "131.0.6778.200"),
                12, 256, 1440, 3120, 412, 892, 3.5, 8, GPU_ADRENO_750
            ),
            phone(
                "a14_s24u_us", PhoneBrand.SAMSUNG, PhoneOsFamily.ANDROID_14, "Android 14",
                "Samsung Galaxy S24 Ultra (US)", "SM-S928U", "UP1A.231005.007", "Chrome 130",
                androidUa("14", "SM-S928U Build/UP1A.231005.007", "130.0.6723.107"),
                12, 512, 1440, 3120, 412, 892, 3.5, 8, GPU_ADRENO_750
            ),
            phone(
                "a14_s24p", PhoneBrand.SAMSUNG, PhoneOsFamily.ANDROID_14, "Android 14",
                "Samsung Galaxy S24+", "SM-S926B", "UP1A.231005.007", "Chrome 129",
                androidUa("14", "SM-S926B Build/UP1A.231005.007", "129.0.6668.100"),
                12, 256, 1440, 3120, 412, 892, 3.5, 10, GPU_XCLIPSE_940
            ),
            phone(
                "a14_s24fe", PhoneBrand.SAMSUNG, PhoneOsFamily.ANDROID_14, "Android 14",
                "Samsung Galaxy S24 FE", "SM-S721B", "UP1A.231005.007", "Chrome 130",
                androidUa("14", "SM-S721B Build/UP1A.231005.007", "130.0.6723.102"),
                8, 128, 1080, 2340, 384, 832, 2.8125, 10, GPU_XCLIPSE_940
            ),
            phone(
                "a14_s23u", PhoneBrand.SAMSUNG, PhoneOsFamily.ANDROID_14, "Android 14",
                "Samsung Galaxy S23 Ultra", "SM-S918B", "UP1A.231005.007", "Chrome 128",
                androidUa("14", "SM-S918B Build/UP1A.231005.007", "128.0.6613.146"),
                12, 256, 1440, 3088, 412, 883, 3.5, 8, GPU_ADRENO_740
            ),
            phone(
                "a14_s23fe", PhoneBrand.SAMSUNG, PhoneOsFamily.ANDROID_14, "Android 14",
                "Samsung Galaxy S23 FE", "SM-S711B", "UP1A.231005.007", "Chrome 127",
                androidUa("14", "SM-S711B Build/UP1A.231005.007", "127.0.6533.103"),
                8, 128, 1080, 2340, 384, 832, 2.8125, 8, GPU_ADRENO_730
            ),
            phone(
                "a14_m55", PhoneBrand.SAMSUNG, PhoneOsFamily.ANDROID_14, "Android 14",
                "Samsung Galaxy M55 5G", "SM-M556B", "UP1A.231005.007", "Chrome 128",
                androidUa("14", "SM-M556B Build/UP1A.231005.007", "128.0.6613.127"),
                8, 256, 1080, 2400, 412, 915, 2.625, 8, GPU_ADRENO_644_FALLBACK()
            ),
            phone(
                "a14_a35", PhoneBrand.SAMSUNG, PhoneOsFamily.ANDROID_14, "Android 14",
                "Samsung Galaxy A35 5G", "SM-A356B", "UP1A.231005.007", "Chrome 127",
                androidUa("14", "SM-A356B Build/UP1A.231005.007", "127.0.6533.103"),
                8, 128, 1080, 2340, 384, 832, 2.8125, 8, GPU_MALI_G68
            ),
            phone(
                "a14_a15", PhoneBrand.SAMSUNG, PhoneOsFamily.ANDROID_14, "Android 14",
                "Samsung Galaxy A15", "SM-A155F", "UP1A.231005.007", "Chrome 126",
                androidUa("14", "SM-A155F Build/UP1A.231005.007", "126.0.6478.188"),
                6, 128, 1080, 2340, 412, 892, 2.625, 8, GPU_MALI_G57
            ),
            phone(
                "a14_pixel8", PhoneBrand.GOOGLE_PIXEL, PhoneOsFamily.ANDROID_14, "Android 14",
                "Google Pixel 8", "Pixel 8", "AP2A.240905.003", "Chrome 130",
                androidUa("14", "Pixel 8 Build/AP2A.240905.003", "130.0.6723.102"),
                8, 128, 1080, 2400, 412, 915, 2.625, 9, GPU_MALI_G715
            ),
            phone(
                "a14_pixel8a", PhoneBrand.GOOGLE_PIXEL, PhoneOsFamily.ANDROID_14, "Android 14",
                "Google Pixel 8a", "Pixel 8a", "AP2A.240905.003", "Chrome 129",
                androidUa("14", "Pixel 8a Build/AP2A.240905.003", "129.0.6668.100"),
                8, 128, 1080, 2400, 412, 915, 2.625, 9, GPU_MALI_G715
            ),
            phone(
                "a14_pixel7a", PhoneBrand.GOOGLE_PIXEL, PhoneOsFamily.ANDROID_14, "Android 14",
                "Google Pixel 7a", "Pixel 7a", "AP2A.240805.005", "Chrome 128",
                androidUa("14", "Pixel 7a Build/AP2A.240805.005", "128.0.6613.127"),
                8, 128, 1080, 2400, 412, 915, 2.625, 8, GPU_MALI_G710
            ),
            phone(
                "a14_xiaomi14u", PhoneBrand.XIAOMI, PhoneOsFamily.ANDROID_14, "Android 14",
                "Xiaomi 14 Ultra", "24030PN60G", "UKQ1.231003.002", "Chrome 130",
                androidUa("14", "24030PN60G Build/UKQ1.231003.002", "130.0.6723.107"),
                16, 512, 1440, 3200, 412, 915, 3.5, 8, GPU_ADRENO_750
            ),
            phone(
                "a14_xiaomi14", PhoneBrand.XIAOMI, PhoneOsFamily.ANDROID_14, "Android 14",
                "Xiaomi 14", "23127PN0CG", "UKQ1.230804.001", "Chrome 129",
                androidUa("14", "23127PN0CG Build/UKQ1.230804.001", "129.0.6668.100"),
                12, 256, 1200, 2670, 400, 890, 3.0, 8, GPU_ADRENO_750
            ),
            phone(
                "a14_xiaomi14tp", PhoneBrand.XIAOMI, PhoneOsFamily.ANDROID_14, "Android 14",
                "Xiaomi 14T Pro", "2407FPN8EG", "UP1A.231005.007", "Chrome 130",
                androidUa("14", "2407FPN8EG Build/UP1A.231005.007", "130.0.6723.86"),
                12, 512, 1220, 2712, 407, 904, 3.0, 8, GPU_MALI_G720
            ),
            phone(
                "a14_rn13pp", PhoneBrand.XIAOMI, PhoneOsFamily.ANDROID_14, "Android 14",
                "Redmi Note 13 Pro+", "23090RA98G", "UP1A.231005.007", "Chrome 128",
                androidUa("14", "23090RA98G Build/UP1A.231005.007", "128.0.6613.146"),
                12, 256, 1220, 2712, 407, 904, 3.0, 8, GPU_MALI_G610
            ),
            phone(
                "a14_rn13p", PhoneBrand.XIAOMI, PhoneOsFamily.ANDROID_14, "Android 14",
                "Redmi Note 13 Pro 5G", "2312DRA50G", "UKQ1.231003.002", "Chrome 128",
                androidUa("14", "2312DRA50G Build/UKQ1.231003.002", "128.0.6613.146"),
                8, 256, 1220, 2712, 407, 904, 3.0, 8, GPU_ADRENO_710
            ),
            phone(
                "a14_redmi13c", PhoneBrand.XIAOMI, PhoneOsFamily.ANDROID_14, "Android 14",
                "Redmi 13C", "23100RN82L", "UP1A.231005.007", "Chrome 126",
                androidUa("14", "23100RN82L Build/UP1A.231005.007", "126.0.6478.188"),
                6, 128, 720, 1600, 360, 800, 2.0, 8, GPU_MALI_G57
            ),
            phone(
                "a14_pocox6p", PhoneBrand.XIAOMI, PhoneOsFamily.ANDROID_14, "Android 14",
                "POCO X6 Pro", "2311DRK48G", "UKQ1.230804.001", "Chrome 129",
                androidUa("14", "2311DRK48G Build/UKQ1.230804.001", "129.0.6668.70"),
                12, 512, 1220, 2712, 407, 904, 3.0, 8, GPU_MALI_G615
            ),
            phone(
                "a14_pocof6", PhoneBrand.XIAOMI, PhoneOsFamily.ANDROID_14, "Android 14",
                "POCO F6", "24069PC21G", "UKQ1.240116.001", "Chrome 129",
                androidUa("14", "24069PC21G Build/UKQ1.240116.001", "129.0.6668.81"),
                12, 512, 1220, 2712, 407, 904, 3.0, 8, GPU_ADRENO_735
            ),
            phone(
                "a14_pocom6p", PhoneBrand.XIAOMI, PhoneOsFamily.ANDROID_14, "Android 14",
                "POCO M6 Pro", "2312FPCA6G", "UP1A.231005.007", "Chrome 127",
                androidUa("14", "2312FPCA6G Build/UP1A.231005.007", "127.0.6533.103"),
                8, 256, 1080, 2400, 393, 873, 2.75, 8, GPU_MALI_G57
            ),
            phone(
                "a14_op_open", PhoneBrand.ONEPLUS, PhoneOsFamily.ANDROID_14, "Android 14",
                "OnePlus Open", "CPH2551", "UKQ1.230924.001", "Chrome 129",
                androidUa("14", "CPH2551 Build/UKQ1.230924.001", "129.0.6668.81"),
                16, 512, 2268, 2440, 384, 854, 2.8, 8, GPU_ADRENO_740
            ),
            phone(
                "a14_nord4", PhoneBrand.ONEPLUS, PhoneOsFamily.ANDROID_14, "Android 14",
                "OnePlus Nord 4", "CPH2663", "UKQ1.230924.001", "Chrome 128",
                androidUa("14", "CPH2663 Build/UKQ1.230924.001", "128.0.6613.146"),
                12, 256, 1240, 2772, 413, 924, 3.0, 8, GPU_ADRENO_732
            ),
            phone(
                "a14_nord_ce4", PhoneBrand.ONEPLUS, PhoneOsFamily.ANDROID_14, "Android 14",
                "OnePlus Nord CE 4", "CPH2613", "UKQ1.230924.001", "Chrome 127",
                androidUa("14", "CPH2613 Build/UKQ1.230924.001", "127.0.6533.103"),
                8, 128, 1080, 2412, 412, 920, 2.625, 8, GPU_ADRENO_720
            ),
            phone(
                "a14_reno12", PhoneBrand.OPPO, PhoneOsFamily.ANDROID_14, "Android 14",
                "OPPO Reno 12 Pro", "CPH2629", "UP1A.231005.007", "Chrome 127",
                androidUa("14", "CPH2629 Build/UP1A.231005.007", "127.0.6533.103"),
                12, 256, 1080, 2412, 394, 880, 2.75, 8, GPU_MALI_G615
            ),
            phone(
                "a14_oppo_a3p", PhoneBrand.OPPO, PhoneOsFamily.ANDROID_14, "Android 14",
                "OPPO A3 Pro", "CPH2639", "UP1A.231005.007", "Chrome 127",
                androidUa("14", "CPH2639 Build/UP1A.231005.007", "127.0.6533.84"),
                8, 128, 720, 1604, 360, 802, 2.0, 8, GPU_MALI_G57
            ),
            phone(
                "a14_x100p", PhoneBrand.VIVO, PhoneOsFamily.ANDROID_14, "Android 14",
                "Vivo X100 Pro", "V2324A", "UP1A.231005.007", "Chrome 129",
                androidUa("14", "V2324A Build/UP1A.231005.007", "129.0.6668.81"),
                16, 512, 1260, 2800, 420, 933, 3.0, 8, GPU_MALI_G720
            ),
            phone(
                "a14_vivov40", PhoneBrand.VIVO, PhoneOsFamily.ANDROID_14, "Android 14",
                "Vivo V40 5G", "V2348", "UP1A.231005.007", "Chrome 128",
                androidUa("14", "V2348 Build/UP1A.231005.007", "128.0.6613.127"),
                8, 256, 1260, 2800, 420, 933, 3.0, 8, GPU_ADRENO_720
            ),
            phone(
                "a14_iqoo_z9", PhoneBrand.VIVO, PhoneOsFamily.ANDROID_14, "Android 14",
                "iQOO Z9 5G", "I2302", "UP1A.231005.007", "Chrome 127",
                androidUa("14", "I2302 Build/UP1A.231005.007", "127.0.6533.84"),
                8, 128, 1080, 2400, 393, 873, 2.75, 8, GPU_MALI_G615
            ),
            phone(
                "a14_gt6", PhoneBrand.REALME, PhoneOsFamily.ANDROID_14, "Android 14",
                "Realme GT 6", "RMX3851", "UKQ1.240116.001", "Chrome 128",
                androidUa("14", "RMX3851 Build/UKQ1.240116.001", "128.0.6613.99"),
                12, 256, 1264, 2780, 421, 927, 3.0, 8, GPU_ADRENO_735
            ),
            phone(
                "a14_realme13pp", PhoneBrand.REALME, PhoneOsFamily.ANDROID_14, "Android 14",
                "Realme 13 Pro+", "RMX3921", "UKQ1.240116.001", "Chrome 128",
                androidUa("14", "RMX3921 Build/UKQ1.240116.001", "128.0.6613.127"),
                8, 256, 1080, 2412, 394, 880, 2.75, 8, GPU_ADRENO_710
            ),
            phone(
                "a14_realme_c67", PhoneBrand.REALME, PhoneOsFamily.ANDROID_14, "Android 14",
                "Realme C67", "RMX3890", "UKQ1.230924.001", "Chrome 126",
                androidUa("14", "RMX3890 Build/UKQ1.230924.001", "126.0.6478.188"),
                6, 128, 1080, 2400, 412, 915, 2.625, 8, GPU_ADRENO_610_FALLBACK()
            ),
            phone(
                "a14_edge50u", PhoneBrand.MOTOROLA, PhoneOsFamily.ANDROID_14, "Android 14",
                "Motorola Edge 50 Ultra", "XT2401-1", "U1UX34.56-77-1", "Chrome 129",
                androidUa("14", "XT2401-1 Build/U1UX34.56-77-1", "129.0.6668.100"),
                16, 1024, 1220, 2712, 407, 904, 3.0, 8, GPU_ADRENO_735
            ),
            phone(
                "a14_edge50p", PhoneBrand.MOTOROLA, PhoneOsFamily.ANDROID_14, "Android 14",
                "Motorola Edge 50 Pro", "XT2403-2", "U1UM34.56-45", "Chrome 128",
                androidUa("14", "XT2403-2 Build/U1UM34.56-45", "128.0.6613.127"),
                12, 256, 1220, 2712, 407, 904, 3.0, 8, GPU_ADRENO_720
            ),
            phone(
                "a14_razr50u", PhoneBrand.MOTOROLA, PhoneOsFamily.ANDROID_14, "Android 14",
                "Motorola Razr 50 Ultra", "XT2451-1", "U3UX34.56-89", "Chrome 128",
                androidUa("14", "XT2451-1 Build/U3UX34.56-89", "128.0.6613.146"),
                12, 512, 1080, 2640, 412, 1006, 2.625, 8, GPU_ADRENO_735
            ),
            phone(
                "a14_motog85", PhoneBrand.MOTOROLA, PhoneOsFamily.ANDROID_14, "Android 14",
                "Motorola Moto G85 5G", "XT2427-2", "U1UO34.101-42", "Chrome 127",
                androidUa("14", "XT2427-2 Build/U1UO34.101-42", "127.0.6533.103"),
                8, 256, 1080, 2400, 412, 915, 2.625, 8, GPU_ADRENO_619
            ),
            phone(
                "a14_nothing2", PhoneBrand.NOTHING, PhoneOsFamily.ANDROID_14, "Android 14",
                "Nothing Phone (2)", "A065", "UP1A.231005.007", "Chrome 129",
                androidUa("14", "A065 Build/UP1A.231005.007", "129.0.6668.70"),
                12, 256, 1080, 2412, 412, 920, 2.625, 8, GPU_ADRENO_730
            ),
            phone(
                "a14_nothing2a", PhoneBrand.NOTHING, PhoneOsFamily.ANDROID_14, "Android 14",
                "Nothing Phone (2a)", "A142", "UP1A.231005.007", "Chrome 128",
                androidUa("14", "A142 Build/UP1A.231005.007", "128.0.6613.127"),
                8, 128, 1084, 2412, 412, 917, 2.625, 8, GPU_MALI_G610
            ),
            phone(
                "a14_cmf1", PhoneBrand.NOTHING, PhoneOsFamily.ANDROID_14, "Android 14",
                "CMF Phone 1", "A015", "UP1A.231005.007", "Chrome 128",
                androidUa("14", "A015 Build/UP1A.231005.007", "128.0.6613.99"),
                8, 128, 1080, 2400, 412, 915, 2.625, 8, GPU_MALI_G615
            ),
            phone(
                "a14_xperia1vi", PhoneBrand.SONY, PhoneOsFamily.ANDROID_14, "Android 14",
                "Sony Xperia 1 VI", "XQ-EC72", "69.0.A.2.36", "Chrome 128",
                androidUa("14", "XQ-EC72 Build/69.0.A.2.36", "128.0.6613.146"),
                12, 256, 1080, 2340, 412, 892, 2.625, 8, GPU_ADRENO_750
            ),
            phone(
                "a14_xperia10vi", PhoneBrand.SONY, PhoneOsFamily.ANDROID_14, "Android 14",
                "Sony Xperia 10 VI", "XQ-ES54", "68.0.A.0.701", "Chrome 126",
                androidUa("14", "XQ-ES54 Build/68.0.A.0.701", "126.0.6478.188"),
                8, 128, 1080, 2520, 412, 961, 2.625, 8, GPU_ADRENO_710
            ),
            phone(
                "a14_rog8p", PhoneBrand.ASUS, PhoneOsFamily.ANDROID_14, "Android 14",
                "ASUS ROG Phone 8 Pro", "ASUS_AI2401", "UKQ1.230924.001", "Chrome 128",
                androidUa("14", "ASUS_AI2401 Build/UKQ1.230924.001", "128.0.6613.146"),
                16, 512, 1080, 2400, 412, 915, 2.625, 8, GPU_ADRENO_750
            ),
            phone(
                "a14_zenfone11u", PhoneBrand.ASUS, PhoneOsFamily.ANDROID_14, "Android 14",
                "ASUS Zenfone 11 Ultra", "ASUS_AI2401_H", "UKQ1.230924.001", "Chrome 127",
                androidUa("14", "ASUS_AI2401_H Build/UKQ1.230924.001", "127.0.6533.103"),
                12, 256, 1080, 2400, 412, 915, 2.625, 8, GPU_ADRENO_750
            ),
            phone(
                "a14_magic6p", PhoneBrand.HONOR, PhoneOsFamily.ANDROID_14, "Android 14",
                "Honor Magic6 Pro", "BVL-N49", "UP1A.231005.007", "Chrome 128",
                androidUa("14", "BVL-N49 Build/UP1A.231005.007", "128.0.6613.127"),
                12, 512, 1280, 2800, 427, 933, 3.0, 8, GPU_ADRENO_750
            ),
            phone(
                "a14_honor200p", PhoneBrand.HONOR, PhoneOsFamily.ANDROID_14, "Android 14",
                "Honor 200 Pro", "ELP-NX9", "UP1A.231005.007", "Chrome 127",
                androidUa("14", "ELP-NX9 Build/UP1A.231005.007", "127.0.6533.103"),
                12, 512, 1224, 2700, 408, 900, 3.0, 8, GPU_ADRENO_735
            ),
            phone(
                "a14_pura70u", PhoneBrand.HUAWEI, PhoneOsFamily.ANDROID_14, "Android 14",
                "Huawei Pura 70 Ultra", "HBP-LX9", "HUAWEIHBP-LX9", "Chrome 126",
                androidUa("14", "HBP-LX9 Build/HUAWEIHBP-LX9", "126.0.6478.188"),
                16, 512, 1260, 2844, 420, 948, 3.0, 8, GPU_MALI_G78
            ),
            phone(
                "a14_infinix_z40", PhoneBrand.INFINIX_TECNO, PhoneOsFamily.ANDROID_14, "Android 14",
                "Infinix Zero 40 5G", "X6861", "UP1A.231005.007", "Chrome 127",
                androidUa("14", "X6861 Build/UP1A.231005.007", "127.0.6533.84"),
                12, 256, 1080, 2436, 412, 929, 2.625, 8, GPU_MALI_G610
            ),
            phone(
                "a14_infinix_gt20p", PhoneBrand.INFINIX_TECNO, PhoneOsFamily.ANDROID_14, "Android 14",
                "Infinix GT 20 Pro", "X6871", "UP1A.231005.007", "Chrome 127",
                androidUa("14", "X6871 Build/UP1A.231005.007", "127.0.6533.103"),
                12, 256, 1080, 2436, 412, 929, 2.625, 8, GPU_MALI_G610
            ),
            phone(
                "a14_infinix_hot50pp", PhoneBrand.INFINIX_TECNO, PhoneOsFamily.ANDROID_14, "Android 14",
                "Infinix Hot 50 Pro+", "X6880", "UP1A.231005.007", "Chrome 126",
                androidUa("14", "X6880 Build/UP1A.231005.007", "126.0.6478.188"),
                8, 256, 1080, 2436, 412, 929, 2.625, 8, GPU_MALI_G57
            ),
            phone(
                "a14_tecno_c30p", PhoneBrand.INFINIX_TECNO, PhoneOsFamily.ANDROID_14, "Android 14",
                "Tecno Camon 30 Pro", "CL8", "UP1A.231005.007", "Chrome 126",
                androidUa("14", "CL8 Build/UP1A.231005.007", "126.0.6478.188"),
                12, 512, 1080, 2436, 412, 929, 2.625, 8, GPU_MALI_G610
            ),
            phone(
                "a14_tecno_spark30p", PhoneBrand.INFINIX_TECNO, PhoneOsFamily.ANDROID_14, "Android 14",
                "Tecno Spark 30 Pro", "KL7", "UP1A.231005.007", "Chrome 126",
                androidUa("14", "KL7 Build/UP1A.231005.007", "126.0.6478.162"),
                8, 256, 1080, 2436, 412, 929, 2.625, 8, GPU_MALI_G57
            ),
            phone(
                "a14_tecno_pova6p", PhoneBrand.INFINIX_TECNO, PhoneOsFamily.ANDROID_14, "Android 14",
                "Tecno Pova 6 Pro", "LI9", "UP1A.231005.007", "Chrome 127",
                androidUa("14", "LI9 Build/UP1A.231005.007", "127.0.6533.84"),
                12, 256, 1080, 2436, 412, 929, 2.625, 8, GPU_MALI_G57
            ),
            phone(
                "a14_nokia_g42", PhoneBrand.NOKIA, PhoneOsFamily.ANDROID_14, "Android 14",
                "Nokia G42 5G", "TA-1581", "UP1A.231005.007", "Chrome 126",
                androidUa("14", "TA-1581 Build/UP1A.231005.007", "126.0.6478.188"),
                6, 128, 720, 1612, 360, 806, 2.0, 8, GPU_ADRENO_619
            ),

            // ==================== ANDROID 13 ====================
            phone(
                "a13_s23u", PhoneBrand.SAMSUNG, PhoneOsFamily.ANDROID_13, "Android 13",
                "Samsung Galaxy S23 Ultra", "SM-S918B", "TP1A.220624.014", "Chrome 122",
                androidUa("13", "SM-S918B Build/TP1A.220624.014", "122.0.6261.119"),
                12, 256, 1440, 3088, 412, 883, 3.5, 8, GPU_ADRENO_740
            ),
            phone(
                "a13_s22u", PhoneBrand.SAMSUNG, PhoneOsFamily.ANDROID_13, "Android 13",
                "Samsung Galaxy S22 Ultra", "SM-S908B", "TP1A.220624.014", "Chrome 120",
                androidUa("13", "SM-S908B Build/TP1A.220624.014", "120.0.6099.230"),
                12, 256, 1440, 3088, 412, 883, 3.5, 8, GPU_ADRENO_730
            ),
            phone(
                "a13_a54", PhoneBrand.SAMSUNG, PhoneOsFamily.ANDROID_13, "Android 13",
                "Samsung Galaxy A54 5G", "SM-A546B", "TP1A.220624.014", "Chrome 119",
                androidUa("13", "SM-A546B Build/TP1A.220624.014", "119.0.6045.193"),
                8, 128, 1080, 2340, 384, 832, 2.8125, 8, GPU_MALI_G68
            ),
            phone(
                "a13_pixel7p", PhoneBrand.GOOGLE_PIXEL, PhoneOsFamily.ANDROID_13, "Android 13",
                "Google Pixel 7 Pro", "Pixel 7 Pro", "TQ3A.230901.001", "Chrome 118",
                androidUa("13", "Pixel 7 Pro Build/TQ3A.230901.001", "118.0.5993.111"),
                12, 128, 1440, 3120, 412, 892, 3.5, 8, GPU_MALI_G710
            ),
            phone(
                "a13_pixel7", PhoneBrand.GOOGLE_PIXEL, PhoneOsFamily.ANDROID_13, "Android 13",
                "Google Pixel 7", "Pixel 7", "TQ3A.230901.001", "Chrome 118",
                androidUa("13", "Pixel 7 Build/TQ3A.230901.001", "118.0.5993.80"),
                8, 128, 1080, 2400, 412, 915, 2.625, 8, GPU_MALI_G710
            ),
            phone(
                "a13_xiaomi13p", PhoneBrand.XIAOMI, PhoneOsFamily.ANDROID_13, "Android 13",
                "Xiaomi 13 Pro", "2210132G", "TKQ1.220905.001", "Chrome 120",
                androidUa("13", "2210132G Build/TKQ1.220905.001", "120.0.6099.193"),
                12, 256, 1440, 3200, 412, 915, 3.5, 8, GPU_ADRENO_740
            ),
            phone(
                "a13_rn12p", PhoneBrand.XIAOMI, PhoneOsFamily.ANDROID_13, "Android 13",
                "Redmi Note 12 Pro 5G", "22101316G", "TP1A.220624.014", "Chrome 121",
                androidUa("13", "22101316G Build/TP1A.220624.014", "121.0.6167.178"),
                8, 128, 1080, 2400, 393, 873, 2.75, 8, GPU_MALI_G68
            ),
            phone(
                "a13_op11", PhoneBrand.ONEPLUS, PhoneOsFamily.ANDROID_13, "Android 13",
                "OnePlus 11 5G", "CPH2449", "TP1A.220905.001", "Chrome 120",
                androidUa("13", "CPH2449 Build/TP1A.220905.001", "120.0.6099.210"),
                16, 256, 1440, 3216, 412, 920, 3.5, 8, GPU_ADRENO_740
            ),
            phone(
                "a13_op11r", PhoneBrand.ONEPLUS, PhoneOsFamily.ANDROID_13, "Android 13",
                "OnePlus 11R 5G", "CPH2487", "TP1A.220905.001", "Chrome 119",
                androidUa("13", "CPH2487 Build/TP1A.220905.001", "119.0.6045.163"),
                8, 128, 1240, 2772, 413, 924, 3.0, 8, GPU_ADRENO_730
            ),
            phone(
                "a13_xperia1v", PhoneBrand.SONY, PhoneOsFamily.ANDROID_13, "Android 13",
                "Sony Xperia 1 V", "XQ-DQ72", "67.1.A.2.220", "Chrome 119",
                androidUa("13", "XQ-DQ72 Build/67.1.A.2.220", "119.0.6045.163"),
                12, 256, 1644, 3840, 411, 960, 4.0, 8, GPU_ADRENO_740
            ),
            phone(
                "a13_zenfone10", PhoneBrand.ASUS, PhoneOsFamily.ANDROID_13, "Android 13",
                "ASUS Zenfone 10", "ASUS_AI2302", "TKQ1.230127.002", "Chrome 118",
                androidUa("13", "ASUS_AI2302 Build/TKQ1.230127.002", "118.0.5993.111"),
                8, 256, 1080, 2400, 393, 873, 2.75, 8, GPU_ADRENO_740
            ),
            phone(
                "a13_nokia_xr21", PhoneBrand.NOKIA, PhoneOsFamily.ANDROID_13, "Android 13",
                "Nokia XR21", "TA-1486", "TP1A.220624.014", "Chrome 118",
                androidUa("13", "TA-1486 Build/TP1A.220624.014", "118.0.5993.80"),
                6, 128, 1080, 2400, 412, 915, 2.625, 8, GPU_ADRENO_619
            ),

            // ==================== ANDROID 12 ====================
            phone(
                "a12_s21u", PhoneBrand.SAMSUNG, PhoneOsFamily.ANDROID_12, "Android 12",
                "Samsung Galaxy S21 Ultra", "SM-G998B", "SP1A.210812.016", "Chrome 112",
                androidUa("12", "SM-G998B Build/SP1A.210812.016", "112.0.5615.136"),
                12, 256, 1440, 3200, 412, 915, 3.5, 8, GPU_MALI_G78
            ),
            phone(
                "a12_s21fe", PhoneBrand.SAMSUNG, PhoneOsFamily.ANDROID_12, "Android 12",
                "Samsung Galaxy S21 FE", "SM-G990B", "SP1A.210812.016", "Chrome 111",
                androidUa("12", "SM-G990B Build/SP1A.210812.016", "111.0.5563.116"),
                8, 128, 1080, 2340, 384, 832, 2.8125, 8, GPU_ADRENO_660
            ),
            phone(
                "a12_note20u", PhoneBrand.SAMSUNG, PhoneOsFamily.ANDROID_12, "Android 12",
                "Samsung Galaxy Note 20 Ultra", "SM-N986B", "SP1A.210812.016", "Chrome 110",
                androidUa("12", "SM-N986B Build/SP1A.210812.016", "110.0.5481.153"),
                12, 256, 1440, 3088, 412, 883, 3.5, 8, GPU_ADRENO_650
            ),
            phone(
                "a12_a52s", PhoneBrand.SAMSUNG, PhoneOsFamily.ANDROID_12, "Android 12",
                "Samsung Galaxy A52s 5G", "SM-A528B", "SP1A.210812.016", "Chrome 109",
                androidUa("12", "SM-A528B Build/SP1A.210812.016", "109.0.5414.117"),
                6, 128, 1080, 2400, 412, 915, 2.625, 8, GPU_ADRENO_642L
            ),
            phone(
                "a12_pixel6", PhoneBrand.GOOGLE_PIXEL, PhoneOsFamily.ANDROID_12, "Android 12",
                "Google Pixel 6", "Pixel 6", "SQ3A.220705.004", "Chrome 114",
                androidUa("12", "Pixel 6 Build/SQ3A.220705.004", "114.0.5735.196"),
                8, 128, 1080, 2400, 412, 915, 2.625, 8, GPU_MALI_G78
            ),
            phone(
                "a12_rn11", PhoneBrand.XIAOMI, PhoneOsFamily.ANDROID_12, "Android 12",
                "Redmi Note 11", "2201117TG", "SKQ1.211103.001", "Chrome 111",
                androidUa("12", "2201117TG Build/SKQ1.211103.001", "111.0.5563.116"),
                4, 128, 1080, 2400, 393, 873, 2.75, 8, GPU_ADRENO_610_FALLBACK()
            ),
            phone(
                "a12_op10p", PhoneBrand.ONEPLUS, PhoneOsFamily.ANDROID_12, "Android 12",
                "OnePlus 10 Pro", "NE2213", "SKQ1.211113.001", "Chrome 112",
                androidUa("12", "NE2213 Build/SKQ1.211113.001", "112.0.5615.136"),
                8, 128, 1440, 3216, 412, 920, 3.5, 8, GPU_ADRENO_730
            ),
            phone(
                "a12_huaweip50", PhoneBrand.HUAWEI, PhoneOsFamily.ANDROID_12, "Android 12",
                "Huawei P50 Pro", "JAD-LX9", "HUAWEIJAD-L29", "Chrome 108",
                androidUa("12", "JAD-LX9 Build/HUAWEIJAD-L29", "108.0.5359.128"),
                8, 256, 1228, 2700, 409, 900, 3.0, 8, GPU_ADRENO_660
            ),

            // ==================== ANDROID 11 ====================
            phone(
                "a11_s20u", PhoneBrand.SAMSUNG, PhoneOsFamily.ANDROID_11, "Android 11",
                "Samsung Galaxy S20 Ultra", "SM-G988B", "RP1A.200720.012", "Chrome 103",
                androidUa("11", "SM-G988B Build/RP1A.200720.012", "103.0.5060.129"),
                12, 128, 1440, 3200, 412, 915, 3.5, 8, GPU_ADRENO_650
            ),
            phone(
                "a11_a51", PhoneBrand.SAMSUNG, PhoneOsFamily.ANDROID_11, "Android 11",
                "Samsung Galaxy A51", "SM-A515F", "RP1A.200720.012", "Chrome 101",
                androidUa("11", "SM-A515F Build/RP1A.200720.012", "101.0.4951.61"),
                4, 128, 1080, 2400, 412, 915, 2.625, 8, GPU_MALI_G72
            ),
            phone(
                "a11_pixel5", PhoneBrand.GOOGLE_PIXEL, PhoneOsFamily.ANDROID_11, "Android 11",
                "Google Pixel 5", "Pixel 5", "RQ3A.211001.001", "Chrome 104",
                androidUa("11", "Pixel 5 Build/RQ3A.211001.001", "104.0.5112.97"),
                8, 128, 1080, 2340, 393, 851, 2.75, 8, GPU_ADRENO_620
            ),
            phone(
                "a11_rn10p", PhoneBrand.XIAOMI, PhoneOsFamily.ANDROID_11, "Android 11",
                "Redmi Note 10 Pro", "M2101K6G", "RKQ1.200826.002", "Chrome 102",
                androidUa("11", "M2101K6G Build/RKQ1.200826.002", "102.0.5005.125"),
                6, 128, 1080, 2400, 393, 873, 2.75, 8, GPU_ADRENO_618
            ),
            phone(
                "a11_op9", PhoneBrand.ONEPLUS, PhoneOsFamily.ANDROID_11, "Android 11",
                "OnePlus 9", "LE2113", "RKQ1.201105.002", "Chrome 103",
                androidUa("11", "LE2113 Build/RKQ1.201105.002", "103.0.5060.71"),
                8, 128, 1080, 2400, 412, 915, 2.625, 8, GPU_ADRENO_660
            ),
            phone(
                "a11_oppo_reno5", PhoneBrand.OPPO, PhoneOsFamily.ANDROID_11, "Android 11",
                "OPPO Reno 5", "CPH2159", "RKQ1.200903.002", "Chrome 100",
                androidUa("11", "CPH2159 Build/RKQ1.200903.002", "100.0.4896.127"),
                8, 128, 1080, 2400, 412, 915, 2.625, 8, GPU_ADRENO_618
            ),

            // ==================== ANDROID 10 ====================
            phone(
                "a10_s10", PhoneBrand.SAMSUNG, PhoneOsFamily.ANDROID_10, "Android 10",
                "Samsung Galaxy S10", "SM-G973F", "QP1A.190711.020", "Chrome 94",
                androidUa("10", "SM-G973F Build/QP1A.190711.020", "94.0.4606.85"),
                8, 128, 1440, 3040, 412, 869, 3.5, 8, GPU_MALI_G76
            ),
            phone(
                "a10_note9", PhoneBrand.SAMSUNG, PhoneOsFamily.ANDROID_10, "Android 10",
                "Samsung Galaxy Note 9", "SM-N960F", "QP1A.190711.020", "Chrome 91",
                androidUa("10", "SM-N960F Build/QP1A.190711.020", "91.0.4472.164"),
                6, 128, 1440, 2960, 412, 846, 3.5, 8, GPU_MALI_G72
            ),
            phone(
                "a10_pixel4xl", PhoneBrand.GOOGLE_PIXEL, PhoneOsFamily.ANDROID_10, "Android 10",
                "Google Pixel 4 XL", "Pixel 4 XL", "QD4A.200805.003", "Chrome 95",
                androidUa("10", "Pixel 4 XL Build/QD4A.200805.003", "95.0.4638.74"),
                6, 64, 1440, 3040, 412, 869, 3.5, 8, GPU_ADRENO_640
            ),
            phone(
                "a10_rn9p", PhoneBrand.XIAOMI, PhoneOsFamily.ANDROID_10, "Android 10",
                "Redmi Note 9 Pro", "Redmi Note 9 Pro", "QKQ1.191215.002", "Chrome 92",
                androidUa("10", "Redmi Note 9 Pro Build/QKQ1.191215.002", "92.0.4515.159"),
                6, 128, 1080, 2400, 393, 873, 2.75, 8, GPU_ADRENO_618
            ),
            phone(
                "a10_op7tp", PhoneBrand.ONEPLUS, PhoneOsFamily.ANDROID_10, "Android 10",
                "OnePlus 7T Pro", "HD1913", "QKQ1.190716.003", "Chrome 93",
                androidUa("10", "HD1913 Build/QKQ1.190716.003", "93.0.4577.82"),
                8, 256, 1440, 3120, 412, 892, 3.5, 8, GPU_ADRENO_640
            ),
            phone(
                "a10_p30p", PhoneBrand.HUAWEI, PhoneOsFamily.ANDROID_10, "Android 10",
                "Huawei P30 Pro", "VOG-L29", "HUAWEIVOG-L29", "Chrome 90",
                androidUa("10", "VOG-L29 Build/HUAWEIVOG-L29", "90.0.4430.210"),
                8, 256, 1080, 2340, 360, 780, 3.0, 8, GPU_MALI_G76
            ),

            // ==================== ANDROID 9 PIE ====================
            phone(
                "a9_s9", PhoneBrand.SAMSUNG, PhoneOsFamily.ANDROID_9, "Android 9 Pie",
                "Samsung Galaxy S9", "SM-G960F", "PPR1.180610.011", "Chrome 86",
                androidUa("9", "SM-G960F Build/PPR1.180610.011", "86.0.4240.198"),
                4, 64, 1440, 2960, 360, 740, 4.0, 8, GPU_MALI_G72
            ),
            phone(
                "a9_pixel3xl", PhoneBrand.GOOGLE_PIXEL, PhoneOsFamily.ANDROID_9, "Android 9 Pie",
                "Google Pixel 3 XL", "Pixel 3 XL", "PQ3A.190801.002", "Chrome 85",
                androidUa("9", "Pixel 3 XL Build/PQ3A.190801.002", "85.0.4183.127"),
                4, 64, 1440, 2960, 412, 846, 3.5, 8, GPU_ADRENO_630
            ),
            phone(
                "a9_rn7", PhoneBrand.XIAOMI, PhoneOsFamily.ANDROID_9, "Android 9 Pie",
                "Redmi Note 7", "Redmi Note 7", "PKQ1.180904.001", "Chrome 84",
                androidUa("9", "Redmi Note 7 Build/PKQ1.180904.001", "84.0.4147.125"),
                4, 64, 1080, 2340, 393, 851, 2.75, 8, GPU_ADRENO_512
            ),
            phone(
                "a9_xz3", PhoneBrand.SONY, PhoneOsFamily.ANDROID_9, "Android 9 Pie",
                "Sony Xperia XZ3", "H8416", "52.0.A.11.32", "Chrome 81",
                androidUa("9", "H8416 Build/52.0.A.11.32", "81.0.4044.138"),
                4, 64, 1440, 2880, 412, 824, 3.5, 8, GPU_ADRENO_630
            ),
            phone(
                "a9_nokia71", PhoneBrand.NOKIA, PhoneOsFamily.ANDROID_9, "Android 9 Pie",
                "Nokia 7.1", "Nokia 7.1", "PPR1.180610.011", "Chrome 83",
                androidUa("9", "Nokia 7.1 Build/PPR1.180610.011", "83.0.4103.106"),
                4, 64, 1080, 2280, 412, 869, 2.625, 8, GPU_ADRENO_509_FALLBACK()
            ),

            // ==================== ANDROID 8 OREO ====================
            phone(
                "a8_s8", PhoneBrand.SAMSUNG, PhoneOsFamily.ANDROID_8, "Android 8.0 Oreo",
                "Samsung Galaxy S8", "SM-G950F", "R16NW", "Chrome 78",
                androidUa("8.0.0", "SM-G950F Build/R16NW", "78.0.3904.108"),
                4, 64, 1440, 2960, 360, 740, 4.0, 8, GPU_MALI_G71_FALLBACK()
            ),
            phone(
                "a8_pixel2", PhoneBrand.GOOGLE_PIXEL, PhoneOsFamily.ANDROID_8, "Android 8.1 Oreo",
                "Google Pixel 2", "Pixel 2", "OPM2.171026.006", "Chrome 77",
                androidUa("8.1.0", "Pixel 2 Build/OPM2.171026.006", "77.0.3865.116"),
                4, 64, 1080, 1920, 412, 732, 2.625, 8, GPU_ADRENO_540
            ),
            phone(
                "a8_rn5p", PhoneBrand.XIAOMI, PhoneOsFamily.ANDROID_8, "Android 8.1 Oreo",
                "Redmi Note 5 Pro", "Redmi Note 5 Pro", "OPM1.171019.011", "Chrome 76",
                androidUa("8.1.0", "Redmi Note 5 Pro Build/OPM1.171019.011", "76.0.3809.132"),
                4, 64, 1080, 2160, 393, 786, 2.75, 8, GPU_ADRENO_509_FALLBACK()
            ),
            phone(
                "a8_op5t", PhoneBrand.ONEPLUS, PhoneOsFamily.ANDROID_8, "Android 8.1 Oreo",
                "OnePlus 5T", "ONEPLUS A5010", "OPM1.171019.011", "Chrome 75",
                androidUa("8.1.0", "ONEPLUS A5010 Build/OPM1.171019.011", "75.0.3770.143"),
                8, 128, 1080, 2160, 412, 824, 2.625, 8, GPU_ADRENO_540
            ),

            // ==================== ANDROID 7 NOUGAT ====================
            phone(
                "a7_s7", PhoneBrand.SAMSUNG, PhoneOsFamily.ANDROID_7, "Android 7.0 Nougat",
                "Samsung Galaxy S7", "SM-G930F", "NRD90M", "Chrome 68",
                androidUa("7.0", "SM-G930F Build/NRD90M", "68.0.3440.91"),
                4, 32, 1440, 2560, 360, 640, 4.0, 8, GPU_MALI_T880_FALLBACK()
            ),
            phone(
                "a7_pixel1", PhoneBrand.GOOGLE_PIXEL, PhoneOsFamily.ANDROID_7, "Android 7.1.2 Nougat",
                "Google Pixel", "Pixel", "N2G47O", "Chrome 67",
                androidUa("7.1.2", "Pixel Build/N2G47O", "67.0.3396.87"),
                4, 32, 1080, 1920, 412, 732, 2.625, 4, GPU_ADRENO_530
            ),
            phone(
                "a7_motog5p", PhoneBrand.MOTOROLA, PhoneOsFamily.ANDROID_7, "Android 7.0 Nougat",
                "Moto G5 Plus", "Moto G (5) Plus", "NPN25.137-93", "Chrome 66",
                androidUa("7.0", "Moto G (5) Plus Build/NPN25.137-93", "66.0.3359.158"),
                3, 32, 1080, 1920, 360, 640, 3.0, 8, GPU_ADRENO_506
            ),

            // ==================== ANDROID 6 MARSHMALLOW ====================
            phone(
                "a6_s6", PhoneBrand.SAMSUNG, PhoneOsFamily.ANDROID_6, "Android 6.0.1 Marshmallow",
                "Samsung Galaxy S6", "SM-G920F", "MMB29K", "Chrome 60",
                androidUa("6.0.1", "SM-G920F Build/MMB29K", "60.0.3112.116"),
                3, 32, 1440, 2560, 360, 640, 4.0, 8, GPU_MALI_T760
            ),
            phone(
                "a6_nexus6p", PhoneBrand.GOOGLE_PIXEL, PhoneOsFamily.ANDROID_6, "Android 6.0.1 Marshmallow",
                "Huawei Nexus 6P", "Nexus 6P", "MTC20F", "Chrome 58",
                androidUa("6.0.1", "Nexus 6P Build/MTC20F", "58.0.3029.83"),
                3, 32, 1440, 2560, 412, 732, 3.5, 8, GPU_ADRENO_430
            ),
            phone(
                "a6_j5_2016", PhoneBrand.SAMSUNG, PhoneOsFamily.ANDROID_6, "Android 6.0.1 Marshmallow",
                "Samsung Galaxy J5 (2016)", "SM-J510F", "MMB29M", "Chrome 59",
                androidUa("6.0.1", "SM-J510F Build/MMB29M", "59.0.3071.125"),
                2, 16, 720, 1280, 360, 640, 2.0, 4, GPU_ADRENO_306_FALLBACK()
            ),

            // ==================== ANDROID 5 LOLLIPOP ====================
            phone(
                "a5_s5", PhoneBrand.SAMSUNG, PhoneOsFamily.ANDROID_5, "Android 5.0 Lollipop",
                "Samsung Galaxy S5", "SM-G900F", "LRX21T", "Chrome 52",
                androidUa("5.0", "SM-G900F Build/LRX21T", "52.0.2743.98"),
                2, 16, 1080, 1920, 360, 640, 3.0, 4, GPU_ADRENO_330
            ),
            phone(
                "a5_nexus6", PhoneBrand.MOTOROLA, PhoneOsFamily.ANDROID_5, "Android 5.1.1 Lollipop",
                "Motorola Nexus 6", "Nexus 6", "LMY47Z", "Chrome 51",
                androidUa("5.1.1", "Nexus 6 Build/LMY47Z", "51.0.2704.81"),
                3, 32, 1440, 2560, 412, 732, 3.5, 4, GPU_ADRENO_420
            ),
            phone(
                "a5_zenfone2", PhoneBrand.ASUS, PhoneOsFamily.ANDROID_5, "Android 5.0 Lollipop",
                "ASUS ZenFone 2", "ASUS_Z00AD", "LRX21V", "Chrome 50",
                androidUa("5.0", "ASUS_Z00AD Build/LRX21V", "50.0.2661.89"),
                4, 32, 1080, 1920, 360, 640, 3.0, 4, GPU_POWERVR_G6430
            ),

            // ==================== ANDROID 4.4 KITKAT ====================
            phone(
                "a44_s4", PhoneBrand.SAMSUNG, PhoneOsFamily.ANDROID_4_4, "Android 4.4.2 KitKat",
                "Samsung Galaxy S4", "GT-I9500", "KOT49H", "Chrome 44",
                androidUa("4.4.2", "GT-I9500 Build/KOT49H", "44.0.2403.133"),
                2, 16, 1080, 1920, 360, 640, 3.0, 4, GPU_POWERVR_P544
            ),
            phone(
                "a44_note3", PhoneBrand.SAMSUNG, PhoneOsFamily.ANDROID_4_4, "Android 4.4.2 KitKat",
                "Samsung Galaxy Note 3", "SM-N9005", "KOT49H", "Chrome 43",
                androidUa("4.4.2", "SM-N9005 Build/KOT49H", "43.0.2357.93"),
                3, 32, 1080, 1920, 360, 640, 3.0, 4, GPU_ADRENO_330
            ),
            phone(
                "a44_nexus5", PhoneBrand.GOOGLE_PIXEL, PhoneOsFamily.ANDROID_4_4, "Android 4.4.4 KitKat",
                "LG Nexus 5", "Nexus 5", "KTU84P", "Chrome 45",
                androidUa("4.4.4", "Nexus 5 Build/KTU84P", "45.0.2454.94"),
                2, 16, 1080, 1920, 360, 640, 3.0, 4, GPU_ADRENO_330
            ),
            phone(
                "a44_xperiaz2", PhoneBrand.SONY, PhoneOsFamily.ANDROID_4_4, "Android 4.4.4 KitKat",
                "Sony Xperia Z2", "D6503", "23.0.1.A.0.167", "Chrome 42",
                androidUa("4.4.4", "D6503 Build/23.0.1.A.0.167", "42.0.2311.111"),
                3, 16, 1080, 1920, 360, 640, 3.0, 4, GPU_ADRENO_330
            ),
            phone(
                "a44_motog2", PhoneBrand.MOTOROLA, PhoneOsFamily.ANDROID_4_4, "Android 4.4.4 KitKat",
                "Moto G (2nd Gen)", "XT1068", "KXB21.85-23", "Chrome 41",
                androidUa("4.4.4", "XT1068 Build/KXB21.85-23", "41.0.2272.96"),
                1, 8, 720, 1280, 360, 640, 2.0, 4, GPU_ADRENO_305
            ),

            // ==================== IPHONE iOS 26 (LATEST 17 & 16 SERIES) ====================
            phone(
                "ios26_17pm", PhoneBrand.APPLE, PhoneOsFamily.IOS_26, "iOS 26.2",
                "iPhone 17 Pro Max", "iPhone18,2", "23C54", "Safari 26.2",
                iosUa("26_2", "605.1.15", "15E148", "26.2"),
                12, 256, 1320, 2868, 440, 956, 3.0, 6, GPU_APPLE
            ),
            phone(
                "ios26_17p", PhoneBrand.APPLE, PhoneOsFamily.IOS_26, "iOS 26.2",
                "iPhone 17 Pro", "iPhone18,1", "23C54", "Safari 26.2",
                iosUa("26_2", "605.1.15", "15E148", "26.2"),
                12, 256, 1206, 2622, 402, 874, 3.0, 6, GPU_APPLE
            ),
            phone(
                "ios26_17air", PhoneBrand.APPLE, PhoneOsFamily.IOS_26, "iOS 26.1",
                "iPhone 17 Air", "iPhone18,4", "23B85", "Safari 26.1",
                iosUa("26_1", "605.1.15", "15E148", "26.1"),
                12, 256, 1260, 2736, 420, 912, 3.0, 6, GPU_APPLE
            ),
            phone(
                "ios26_17", PhoneBrand.APPLE, PhoneOsFamily.IOS_26, "iOS 26.1",
                "iPhone 17", "iPhone18,3", "23B85", "Safari 26.1",
                iosUa("26_1", "605.1.15", "15E148", "26.1"),
                8, 256, 1206, 2622, 402, 874, 3.0, 6, GPU_APPLE
            ),
            phone(
                "ios26_16pm", PhoneBrand.APPLE, PhoneOsFamily.IOS_26, "iOS 26.0",
                "iPhone 16 Pro Max (iOS 26)", "iPhone17,2", "23A341", "Safari 26.0",
                iosUa("26_0", "605.1.15", "15E148", "26.0"),
                8, 256, 1320, 2868, 440, 956, 3.0, 6, GPU_APPLE
            ),

            // ==================== IPHONE iOS 18 ====================
            phone(
                "ios184_16pm", PhoneBrand.APPLE, PhoneOsFamily.IOS_18, "iOS 18.4",
                "iPhone 16 Pro Max", "iPhone17,2", "22E240", "Safari 18.4",
                iosUa("18_4", "605.1.15", "15E148", "18.4"),
                8, 256, 1320, 2868, 440, 956, 3.0, 6, GPU_APPLE
            ),
            phone(
                "ios183_16p", PhoneBrand.APPLE, PhoneOsFamily.IOS_18, "iOS 18.3.2",
                "iPhone 16 Pro", "iPhone17,1", "22D82", "Safari 18.3",
                iosUa("18_3_2", "605.1.15", "15E148", "18.3"),
                8, 128, 1206, 2622, 402, 874, 3.0, 6, GPU_APPLE
            ),
            phone(
                "ios182_16plus", PhoneBrand.APPLE, PhoneOsFamily.IOS_18, "iOS 18.2",
                "iPhone 16 Plus", "iPhone17,4", "22C152", "Safari 18.2",
                iosUa("18_2", "605.1.15", "15E148", "18.2"),
                8, 128, 1290, 2796, 430, 932, 3.0, 6, GPU_APPLE
            ),
            phone(
                "ios182_16", PhoneBrand.APPLE, PhoneOsFamily.IOS_18, "iOS 18.2",
                "iPhone 16", "iPhone17,3", "22C152", "Safari 18.2",
                iosUa("18_2", "605.1.15", "15E148", "18.2"),
                8, 128, 1179, 2556, 393, 852, 3.0, 6, GPU_APPLE
            ),
            phone(
                "ios183_16e", PhoneBrand.APPLE, PhoneOsFamily.IOS_18, "iOS 18.3",
                "iPhone 16e", "iPhone17,5", "22D63", "Safari 18.3",
                iosUa("18_3", "605.1.15", "15E148", "18.3"),
                8, 128, 1170, 2532, 390, 844, 3.0, 6, GPU_APPLE
            ),
            phone(
                "ios181_15p", PhoneBrand.APPLE, PhoneOsFamily.IOS_18, "iOS 18.1",
                "iPhone 15 Pro", "iPhone16,1", "22B83", "Safari 18.1",
                iosUa("18_1", "605.1.15", "15E148", "18.1"),
                8, 128, 1179, 2556, 393, 852, 3.0, 6, GPU_APPLE
            ),

            // ==================== IPHONE iOS 17 ====================
            phone(
                "ios176_15pm", PhoneBrand.APPLE, PhoneOsFamily.IOS_17, "iOS 17.6.1",
                "iPhone 15 Pro Max", "iPhone16,2", "21G101", "Safari 17.6",
                iosUa("17_6_1", "605.1.15", "15E148", "17.6"),
                8, 256, 1290, 2796, 430, 932, 3.0, 6, GPU_APPLE
            ),
            phone(
                "ios175_15plus", PhoneBrand.APPLE, PhoneOsFamily.IOS_17, "iOS 17.5.1",
                "iPhone 15 Plus", "iPhone15,5", "21F90", "Safari 17.5",
                iosUa("17_5_1", "605.1.15", "15E148", "17.5"),
                6, 128, 1290, 2796, 430, 932, 3.0, 6, GPU_APPLE
            ),
            phone(
                "ios174_15", PhoneBrand.APPLE, PhoneOsFamily.IOS_17, "iOS 17.4",
                "iPhone 15", "iPhone15,4", "21E219", "Safari 17.4",
                iosUa("17_4", "605.1.15", "15E148", "17.4"),
                6, 128, 1179, 2556, 393, 852, 3.0, 6, GPU_APPLE
            ),
            phone(
                "ios170_se3", PhoneBrand.APPLE, PhoneOsFamily.IOS_17, "iOS 17.0",
                "iPhone SE (3rd Gen)", "iPhone14,6", "21A329", "Safari 17.0",
                iosUa("17_0", "605.1.15", "15E148", "17.0"),
                4, 64, 750, 1334, 375, 667, 2.0, 6, GPU_APPLE
            ),

            // ==================== IPHONE iOS 16 ====================
            phone(
                "ios167_14pm", PhoneBrand.APPLE, PhoneOsFamily.IOS_16, "iOS 16.7",
                "iPhone 14 Pro Max", "iPhone15,3", "20H19", "Safari 16.6",
                iosUa("16_7", "605.1.15", "15E148", "16.6"),
                6, 256, 1290, 2796, 430, 932, 3.0, 6, GPU_APPLE
            ),
            phone(
                "ios166_14p", PhoneBrand.APPLE, PhoneOsFamily.IOS_16, "iOS 16.6",
                "iPhone 14 Pro", "iPhone15,2", "20G75", "Safari 16.6",
                iosUa("16_6", "605.1.15", "15E148", "16.6"),
                6, 128, 1179, 2556, 393, 852, 3.0, 6, GPU_APPLE
            ),
            phone(
                "ios165_14", PhoneBrand.APPLE, PhoneOsFamily.IOS_16, "iOS 16.5",
                "iPhone 14", "iPhone14,7", "20F66", "Safari 16.5",
                iosUa("16_5", "605.1.15", "15E148", "16.5"),
                6, 128, 1170, 2532, 390, 844, 3.0, 6, GPU_APPLE
            ),
            phone(
                "ios164_12pm", PhoneBrand.APPLE, PhoneOsFamily.IOS_16, "iOS 16.4",
                "iPhone 12 Pro Max", "iPhone13,4", "20E247", "Safari 16.4",
                iosUa("16_4", "605.1.15", "15E148", "16.4"),
                6, 128, 1284, 2778, 428, 926, 3.0, 6, GPU_APPLE
            ),

            // ==================== IPHONE iOS 15 ====================
            phone(
                "ios158_13pm", PhoneBrand.APPLE, PhoneOsFamily.IOS_15, "iOS 15.6",
                "iPhone 13 Pro Max", "iPhone14,3", "19G71", "Safari 15.6",
                iosUa("15_6", "605.1.15", "15E148", "15.6"),
                6, 256, 1284, 2778, 428, 926, 3.0, 6, GPU_APPLE
            ),
            phone(
                "ios158_13", PhoneBrand.APPLE, PhoneOsFamily.IOS_15, "iOS 15.5",
                "iPhone 13", "iPhone14,5", "19F77", "Safari 15.5",
                iosUa("15_5", "605.1.15", "15E148", "15.5"),
                4, 128, 1170, 2532, 390, 844, 3.0, 6, GPU_APPLE
            ),
            phone(
                "ios158_12", PhoneBrand.APPLE, PhoneOsFamily.IOS_15, "iOS 15.8",
                "iPhone 12", "iPhone13,2", "19H384", "Safari 15.6",
                iosUa("15_8", "605.1.15", "15E148", "15.6"),
                4, 64, 1170, 2532, 390, 844, 3.0, 6, GPU_APPLE
            ),
            phone(
                "ios155_se2", PhoneBrand.APPLE, PhoneOsFamily.IOS_15, "iOS 15.5",
                "iPhone SE (2nd Gen)", "iPhone12,8", "19F77", "Safari 15.5",
                iosUa("15_5", "605.1.15", "15E148", "15.5"),
                3, 64, 750, 1334, 375, 667, 2.0, 6, GPU_APPLE
            ),

            // ==================== IPHONE iOS 14 ====================
            phone(
                "ios148_11", PhoneBrand.APPLE, PhoneOsFamily.IOS_14, "iOS 14.8",
                "iPhone 11", "iPhone12,1", "18H17", "Safari 14.1.2",
                iosUa("14_8", "605.1.15", "15E148", "14.1.2"),
                4, 64, 828, 1792, 414, 896, 2.0, 6, GPU_APPLE
            ),
            phone(
                "ios146_xsm", PhoneBrand.APPLE, PhoneOsFamily.IOS_14, "iOS 14.6",
                "iPhone XS Max", "iPhone11,6", "18F72", "Safari 14.1.1",
                iosUa("14_6", "605.1.15", "15E148", "14.1.1"),
                4, 64, 1242, 2688, 414, 896, 3.0, 6, GPU_APPLE
            ),
            phone(
                "ios144_8p", PhoneBrand.APPLE, PhoneOsFamily.IOS_14, "iOS 14.4",
                "iPhone 8 Plus", "iPhone10,5", "18D52", "Safari 14.0.3",
                iosUa("14_4", "605.1.15", "15E148", "14.0.3"),
                3, 64, 1080, 1920, 414, 736, 3.0, 6, GPU_APPLE
            ),

            // ==================== IPHONE LEGACY iOS 10–13 ====================
            phone(
                "ios137_x", PhoneBrand.APPLE, PhoneOsFamily.IOS_LEGACY, "iOS 13.7",
                "iPhone X", "iPhone10,6", "17H35", "Safari 13.1.2",
                iosUa("13_7", "605.1.15", "15E148", "13.1.2"),
                3, 64, 1125, 2436, 375, 812, 3.0, 6, GPU_APPLE
            ),
            phone(
                "ios125_6", PhoneBrand.APPLE, PhoneOsFamily.IOS_LEGACY, "iOS 12.5.7",
                "iPhone 6", "iPhone7,2", "16H81", "Safari 12.1.2",
                iosUa("12_5_7", "605.1.15", "15E148", "12.1.2"),
                1, 16, 750, 1334, 375, 667, 2.0, 2, GPU_APPLE
            ),
            phone(
                "ios114_7", PhoneBrand.APPLE, PhoneOsFamily.IOS_LEGACY, "iOS 11.4.1",
                "iPhone 7", "iPhone9,1", "15G77", "Safari 11.0",
                iosUa("11_4_1", "605.1.15", "15E148", "11.0"),
                2, 32, 750, 1334, 375, 667, 2.0, 4, GPU_APPLE
            ),
            phone(
                "ios103_5s", PhoneBrand.APPLE, PhoneOsFamily.IOS_LEGACY, "iOS 10.3.3",
                "iPhone 5s", "iPhone6,1", "14G60", "Safari 10.0",
                iosUa("10_3_3", "603.3.8", "14G60", "10.0"),
                1, 16, 640, 1136, 320, 568, 2.0, 2, GPU_APPLE
            ),

            // ==================== DESKTOP WINDOWS & MACOS ====================
            phone(
                "win11_chrome134", PhoneBrand.DESKTOP, PhoneOsFamily.WINDOWS, "Windows 11",
                "Windows 11 PC (Chrome)", "x64", "NT 10.0", "Chrome 134",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36",
                16, 512, 1920, 1080, 1920, 1080, 1.0, 12, GPU_WIN_RTX
            ),
            phone(
                "win11_edge134", PhoneBrand.DESKTOP, PhoneOsFamily.WINDOWS, "Windows 11",
                "Windows 11 PC (Edge)", "x64", "NT 10.0", "Edge 134",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36 Edg/134.0.0.0",
                16, 512, 2560, 1440, 2048, 1152, 1.25, 8, GPU_WIN_INTEL
            ),
            phone(
                "win10_firefox136", PhoneBrand.DESKTOP, PhoneOsFamily.WINDOWS, "Windows 10",
                "Windows 10 PC (Firefox)", "x64", "NT 10.0", "Firefox 136",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:136.0) Gecko/20100101 Firefox/136.0",
                8, 256, 1920, 1080, 1536, 864, 1.25, 8, GPU_WIN_RTX
            ),
            phone(
                "win7_chrome109", PhoneBrand.DESKTOP, PhoneOsFamily.WINDOWS, "Windows 7",
                "Windows 7 Legacy PC", "x64", "NT 6.1", "Chrome 109",
                "Mozilla/5.0 (Windows NT 6.1; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/109.0.0.0 Safari/537.36",
                8, 256, 1366, 768, 1366, 768, 1.0, 4, GPU_WIN_INTEL
            ),
            phone(
                "mac15_safari", PhoneBrand.DESKTOP, PhoneOsFamily.MACOS, "macOS Sequoia 15",
                "MacBook Pro (Safari)", "Mac15,6", "15.3", "Safari 18.3",
                "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.3 Safari/605.1.15",
                16, 512, 3024, 1964, 1512, 982, 2.0, 12, GPU_MAC_M4
            ),
            phone(
                "mac14_chrome134", PhoneBrand.DESKTOP, PhoneOsFamily.MACOS, "macOS Sonoma 14",
                "Mac Desktop (Chrome)", "Mac14,2", "14.6", "Chrome 134",
                "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36",
                16, 512, 2880, 1800, 1440, 900, 2.0, 8, GPU_MAC_M3
            ),
            phone(
                "mac_firefox136", PhoneBrand.DESKTOP, PhoneOsFamily.MACOS, "macOS Sequoia",
                "Mac Desktop (Firefox)", "x86_64", "15.0", "Firefox 136",
                "Mozilla/5.0 (Macintosh; Intel Mac OS X 10.15; rv:136.0) Gecko/20100101 Firefox/136.0",
                16, 512, 2880, 1800, 1440, 900, 2.0, 10, GPU_MAC_M3
            )
        )
    }

    private fun GPU_ADRENO_810_FALLBACK() = GpuInfo("Qualcomm", "Adreno (TM) 810", "Adreno 810")
    private fun GPU_ADRENO_644_FALLBACK() = GpuInfo("Qualcomm", "Adreno (TM) 644", "Adreno 644")
    private fun GPU_ADRENO_610_FALLBACK() = GpuInfo("Qualcomm", "Adreno (TM) 610", "Adreno 610")
    private fun GPU_ADRENO_509_FALLBACK() = GpuInfo("Qualcomm", "Adreno (TM) 509", "Adreno 509")
    private fun GPU_ADRENO_306_FALLBACK() = GpuInfo("Qualcomm", "Adreno (TM) 306", "Adreno 306")
    private fun GPU_MALI_G71_FALLBACK() = GpuInfo("ARM", "Mali-G71 MP20", "Mali-G71")
    private fun GPU_MALI_T880_FALLBACK() = GpuInfo("ARM", "Mali-T880 MP12", "Mali-T880")

    private val profileById: Map<String, PhoneVersionProfile> by lazy {
        profiles.associateBy { it.id }
    }

    fun findById(id: String): PhoneVersionProfile? =
        if (id.isBlank()) null else profileById[id]

    private val profilesByLongestDeviceName: List<PhoneVersionProfile> by lazy {
        profiles.sortedByDescending { it.deviceName.length }
    }

    private val profilesByLongestModelCode: List<PhoneVersionProfile> by lazy {
        profiles.filter { it.modelCode.length >= 3 && !it.modelCode.equals("x64", true) }
            .sortedByDescending { it.modelCode.length }
    }

    fun findMatchingProfile(
        ua: String,
        profileLabel: String = "",
        phoneProfileId: String = ""
    ): PhoneVersionProfile? {
        if (phoneProfileId.isNotBlank()) {
            findById(phoneProfileId)?.let { return it }
        }
        if (profileLabel.isNotBlank()) {
            val labelLower = profileLabel.lowercase()
            // Match BOTH OS version label and device name first so e.g. Android 15 S25 Ultra never matches Android 16 S25 Ultra
            profilesByLongestDeviceName.firstOrNull {
                labelLower.contains(it.deviceName.lowercase()) &&
                    labelLower.contains(it.osVersionLabel.lowercase())
            }?.let { return it }

            profilesByLongestDeviceName.firstOrNull {
                labelLower.contains(it.deviceName.lowercase())
            }?.let { return it }
        }
        if (ua.isNotBlank()) {
            profiles.firstOrNull { it.userAgent == ua }?.let { return it }

            val uaLower = ua.lowercase()
            val androidVerMatch = Regex("android ([0-9.]+)").find(uaLower)?.groupValues?.getOrNull(1)
            if (androidVerMatch != null) {
                val major = androidVerMatch.substringBefore('.')
                profilesByLongestModelCode.firstOrNull {
                    uaLower.contains(it.modelCode.lowercase()) &&
                        it.osVersionLabel.lowercase().contains("android $major")
                }?.let { return it }
            }

            if (uaLower.contains("iphone") || uaLower.contains("ipad")) {
                val iosVerUnderscore = Regex("CPU iPhone OS ([0-9_]+)").find(ua)?.groupValues?.getOrNull(1)
                if (!iosVerUnderscore.isNullOrBlank()) {
                    profiles.firstOrNull {
                        it.osFamily.isIos && it.userAgent.contains("iPhone OS $iosVerUnderscore")
                    }?.let { return it }
                }
            }

            profilesByLongestModelCode.firstOrNull {
                uaLower.contains(it.modelCode.lowercase())
            }?.let { return it }
        }
        return null
    }
}
