package com.example.browser

import com.example.data.model.PhoneBrand
import com.example.data.model.PhoneOsFamily
import com.example.data.model.PhoneVersionProfile
import com.example.data.model.UserAgentType

object UserAgentProvider {

    fun generateUserAgent(type: UserAgentType): Pair<String, String> {
        return when (type) {
            UserAgentType.DEFAULT -> "" to "Default (Device)"
            UserAgentType.LATEST_ANDROID -> {
                val pool = PhoneCatalog.profiles.filter {
                    it.osFamily in listOf(PhoneOsFamily.ANDROID_16, PhoneOsFamily.ANDROID_15, PhoneOsFamily.ANDROID_14)
                }
                val chosen = pool.random()
                chosen.userAgent to "${chosen.osVersionLabel} • ${chosen.deviceName}"
            }
            UserAgentType.ANDROID_MEDIUM -> {
                val pool = PhoneCatalog.profiles.filter {
                    it.osFamily in listOf(
                        PhoneOsFamily.ANDROID_13,
                        PhoneOsFamily.ANDROID_12,
                        PhoneOsFamily.ANDROID_11,
                        PhoneOsFamily.ANDROID_10,
                        PhoneOsFamily.ANDROID_9,
                        PhoneOsFamily.ANDROID_8
                    )
                }
                val chosen = pool.random()
                chosen.userAgent to "${chosen.osVersionLabel} • ${chosen.deviceName}"
            }
            UserAgentType.ANDROID_KITKAT -> {
                val pool = PhoneCatalog.profiles.filter {
                    it.osFamily in listOf(PhoneOsFamily.ANDROID_4_4, PhoneOsFamily.ANDROID_5, PhoneOsFamily.ANDROID_6)
                }
                val chosen = pool.random()
                chosen.userAgent to "${chosen.osVersionLabel} • ${chosen.deviceName}"
            }
            UserAgentType.IPHONE_LATEST -> {
                val pool = PhoneCatalog.profiles.filter {
                    it.osFamily in listOf(PhoneOsFamily.IOS_26, PhoneOsFamily.IOS_18, PhoneOsFamily.IOS_17)
                }
                val chosen = pool.random()
                chosen.userAgent to "${chosen.osVersionLabel} • ${chosen.deviceName}"
            }
            UserAgentType.IPHONE_OLD -> {
                val pool = PhoneCatalog.profiles.filter {
                    it.osFamily in listOf(PhoneOsFamily.IOS_16, PhoneOsFamily.IOS_15, PhoneOsFamily.IOS_14, PhoneOsFamily.IOS_LEGACY)
                }
                val chosen = pool.random()
                chosen.userAgent to "${chosen.osVersionLabel} • ${chosen.deviceName}"
            }
            UserAgentType.WINDOWS -> {
                val pool = PhoneCatalog.profiles.filter { it.osFamily == PhoneOsFamily.WINDOWS }
                val chosen = pool.random()
                chosen.userAgent to "${chosen.osVersionLabel} • ${chosen.browserVersion}"
            }
            UserAgentType.MAC -> {
                val pool = PhoneCatalog.profiles.filter { it.osFamily == PhoneOsFamily.MACOS }
                val chosen = pool.random()
                chosen.userAgent to "${chosen.osVersionLabel} • ${chosen.browserVersion}"
            }
            UserAgentType.CUSTOM_PHONE -> {
                val chosen = PhoneCatalog.profiles.random()
                chosen.userAgent to "${chosen.osVersionLabel} • ${chosen.deviceName}"
            }
        }
    }

    fun pickRandomByFilter(osFamily: PhoneOsFamily, brand: PhoneBrand): PhoneVersionProfile? {
        val candidates = PhoneCatalog.profiles.filter { profile ->
            (osFamily == PhoneOsFamily.ALL || profile.osFamily == osFamily) &&
                (brand == PhoneBrand.ALL || profile.brand == brand)
        }
        return candidates.randomOrNull()
    }

    fun pickRandomMobileProfile(excludeModelCode: String? = null): PhoneVersionProfile {
        val mobilePool = PhoneCatalog.profiles.filter { !it.osFamily.isDesktop }
        val filtered = if (!excludeModelCode.isNullOrBlank()) {
            mobilePool.filter { !it.modelCode.equals(excludeModelCode, ignoreCase = true) }
        } else {
            mobilePool
        }
        return (filtered.ifEmpty { mobilePool }).random()
    }

    fun userAgentTypeForProfile(profile: PhoneVersionProfile): UserAgentType {
        return when (profile.osFamily) {
            PhoneOsFamily.ANDROID_16, PhoneOsFamily.ANDROID_15, PhoneOsFamily.ANDROID_14 -> UserAgentType.LATEST_ANDROID
            PhoneOsFamily.ANDROID_13, PhoneOsFamily.ANDROID_12, PhoneOsFamily.ANDROID_11,
            PhoneOsFamily.ANDROID_10, PhoneOsFamily.ANDROID_9, PhoneOsFamily.ANDROID_8,
            PhoneOsFamily.ANDROID_7 -> UserAgentType.ANDROID_MEDIUM
            PhoneOsFamily.ANDROID_6, PhoneOsFamily.ANDROID_5, PhoneOsFamily.ANDROID_4_4 -> UserAgentType.ANDROID_KITKAT
            PhoneOsFamily.IOS_26, PhoneOsFamily.IOS_18, PhoneOsFamily.IOS_17 -> UserAgentType.IPHONE_LATEST
            PhoneOsFamily.IOS_16, PhoneOsFamily.IOS_15, PhoneOsFamily.IOS_14, PhoneOsFamily.IOS_LEGACY -> UserAgentType.IPHONE_OLD
            PhoneOsFamily.WINDOWS -> UserAgentType.WINDOWS
            PhoneOsFamily.MACOS -> UserAgentType.MAC
            PhoneOsFamily.ALL -> UserAgentType.CUSTOM_PHONE
        }
    }
}
