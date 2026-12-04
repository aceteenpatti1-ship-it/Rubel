package com.example.browser

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

enum class AutomationPhase {
    IDLE,
    RUNNING_TASKL1,
    RUNNING_PAYGO,
    IG_SIGNUP,
    NEED_OTP,
    OTP_READY,
    SEND_COOKIES
}

data class AutomationBridgeState(
    val autoEnabled: Boolean = false,
    val phase: AutomationPhase = AutomationPhase.IDLE,
    val cycleId: Long = 0L,
    val igUser: String = "",
    val igEmail: String = "",
    val igOtp: String = "",
    val igBlockedOtpsJson: String = "[]",
    val igLastFilledOtp: String = "",
    val capturedCookies: String = "",
    val statusMessage: String = ""
) {
    fun toJsonString(): String {
        return JSONObject().apply {
            put("autoEnabled", autoEnabled)
            put("phase", phase.name)
            put("cycleId", cycleId)
            put("igUser", igUser)
            put("igEmail", igEmail)
            put("igOtp", igOtp)
            put("igBlockedOtps", runCatching { JSONArray(igBlockedOtpsJson) }.getOrDefault(JSONArray()))
            put("igLastFilledOtp", igLastFilledOtp)
            put("hasCapturedCookies", capturedCookies.isNotBlank())
            put("capturedCookies", capturedCookies)
            put("statusMessage", statusMessage)
        }.toString()
    }
}

/**
 * Main-process state hub shared with the isolated :telegram process via TelegramBridgeProvider.
 */
object TelegramAutomationBus {

    private const val PREFS_NAME = "blast_auto_bridge"
    private const val KEY_AUTO_ENABLED = "auto_enabled"
    private const val KEY_BLOCKED_OTPS = "blocked_otps"

    private val lock = Any()
    private val _state = MutableStateFlow(AutomationBridgeState())
    val state: StateFlow<AutomationBridgeState> = _state.asStateFlow()

    @Volatile
    private var prefsLoaded = false

    @Volatile
    private var telegramWindowVisible = false

    fun setTelegramOpen(open: Boolean) {
        telegramWindowVisible = open
    }

    fun isTelegramOpen(): Boolean = telegramWindowVisible

    fun ensureInitialized(context: Context) {
        if (prefsLoaded) return
        synchronized(lock) {
            if (prefsLoaded) return
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val savedAuto = prefs.getBoolean(KEY_AUTO_ENABLED, false)
            val savedBlocked = prefs.getString(KEY_BLOCKED_OTPS, "[]").orEmpty().ifBlank { "[]" }
            _state.value = _state.value.copy(
                autoEnabled = savedAuto,
                igBlockedOtpsJson = savedBlocked
            )
            prefsLoaded = true
        }
    }

    fun snapshot(): AutomationBridgeState = _state.value

    fun setAutoEnabled(context: Context, enabled: Boolean) {
        ensureInitialized(context)
        synchronized(lock) {
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_AUTO_ENABLED, enabled)
                .apply()

            _state.value = if (enabled) {
                _state.value.copy(
                    autoEnabled = true,
                    statusMessage = "Auto enabled"
                )
            } else {
                AutomationBridgeState(
                    autoEnabled = false,
                    phase = AutomationPhase.IDLE,
                    igBlockedOtpsJson = _state.value.igBlockedOtpsJson,
                    statusMessage = "Auto disabled"
                )
            }
        }
    }

    fun startChain(context: Context): AutomationBridgeState {
        ensureInitialized(context)
        synchronized(lock) {
            if (!_state.value.autoEnabled) return _state.value
            val next = AutomationBridgeState(
                autoEnabled = true,
                phase = AutomationPhase.RUNNING_TASKL1,
                cycleId = _state.value.cycleId + 1L,
                igBlockedOtpsJson = "[]",
                statusMessage = "Starting Taskl1 chain..."
            )
            persistBlockedOtps(context, "[]")
            _state.value = next
            return next
        }
    }

    fun saveUsername(context: Context, username: String): AutomationBridgeState {
        ensureInitialized(context)
        synchronized(lock) {
            if (!_state.value.autoEnabled) return _state.value
            val cleaned = username.trim()
            val next = _state.value.copy(
                phase = AutomationPhase.RUNNING_PAYGO,
                igUser = cleaned,
                statusMessage = "Captured username: $cleaned"
            )
            _state.value = next
            return next
        }
    }

    fun saveEmail(context: Context, email: String, blockedOtpsJson: String): AutomationBridgeState {
        ensureInitialized(context)
        synchronized(lock) {
            if (!_state.value.autoEnabled) return _state.value
            val safeBlocked = blockedOtpsJson.ifBlank { "[]" }
            persistBlockedOtps(context, safeBlocked)
            val next = _state.value.copy(
                phase = AutomationPhase.IG_SIGNUP,
                igEmail = email.trim(),
                igOtp = "",
                igLastFilledOtp = "",
                igBlockedOtpsJson = safeBlocked,
                statusMessage = "Captured email: ${email.trim()}"
            )
            _state.value = next
            return next
        }
    }

    fun requestOtp(context: Context): Boolean {
        ensureInitialized(context)
        synchronized(lock) {
            val cur = _state.value
            if (!cur.autoEnabled) return false
            if (cur.igEmail.isBlank()) return false
            if (cur.igOtp.length == 6 && cur.igOtp != cur.igLastFilledOtp) return false
            if (cur.phase == AutomationPhase.NEED_OTP) return false
            _state.value = cur.copy(
                phase = AutomationPhase.NEED_OTP,
                igOtp = "",
                statusMessage = "Fetching fresh OTP from PayGoBot..."
            )
            return true
        }
    }

    fun saveOtp(context: Context, otp: String, blockedOtpsJson: String): AutomationBridgeState {
        ensureInitialized(context)
        synchronized(lock) {
            if (!_state.value.autoEnabled) return _state.value
            val safeBlocked = blockedOtpsJson.ifBlank { _state.value.igBlockedOtpsJson }
            persistBlockedOtps(context, safeBlocked)
            val next = _state.value.copy(
                phase = AutomationPhase.OTP_READY,
                igOtp = otp.trim(),
                igBlockedOtpsJson = safeBlocked,
                statusMessage = "Fresh OTP captured: ${otp.trim()}"
            )
            _state.value = next
            return next
        }
    }

    fun updateBlockedOtps(context: Context, blockedOtpsJson: String) {
        ensureInitialized(context)
        synchronized(lock) {
            val safeBlocked = blockedOtpsJson.ifBlank { "[]" }
            persistBlockedOtps(context, safeBlocked)
            _state.value = _state.value.copy(igBlockedOtpsJson = safeBlocked)
        }
    }

    fun markOtpFilled(context: Context, otp: String) {
        ensureInitialized(context)
        synchronized(lock) {
            _state.value = _state.value.copy(
                igLastFilledOtp = otp.trim(),
                phase = AutomationPhase.IG_SIGNUP
            )
        }
    }

    fun saveCapturedCookies(context: Context, cookies: String): AutomationBridgeState {
        ensureInitialized(context)
        synchronized(lock) {
            if (!_state.value.autoEnabled) return _state.value
            val next = _state.value.copy(
                phase = AutomationPhase.SEND_COOKIES,
                capturedCookies = cookies,
                statusMessage = "Cookies captured! Sending to Taskl1..."
            )
            _state.value = next
            return next
        }
    }

    fun onCookiesConfirmed(context: Context): AutomationBridgeState {
        ensureInitialized(context)
        synchronized(lock) {
            val keepAuto = _state.value.autoEnabled
            val nextCycle = _state.value.cycleId + 1L
            persistBlockedOtps(context, "[]")
            val next = AutomationBridgeState(
                autoEnabled = keepAuto,
                phase = if (keepAuto) AutomationPhase.RUNNING_TASKL1 else AutomationPhase.IDLE,
                cycleId = nextCycle,
                igBlockedOtpsJson = "[]",
                statusMessage = if (keepAuto) "Account confirmed! Restarting loop..." else "Account confirmed"
            )
            _state.value = next
            return next
        }
    }

    fun resetForNextAttempt(context: Context, reason: String): AutomationBridgeState {
        ensureInitialized(context)
        synchronized(lock) {
            val keepAuto = _state.value.autoEnabled
            val nextCycle = _state.value.cycleId + 1L
            persistBlockedOtps(context, "[]")
            val next = AutomationBridgeState(
                autoEnabled = keepAuto,
                phase = if (keepAuto) AutomationPhase.RUNNING_TASKL1 else AutomationPhase.IDLE,
                cycleId = nextCycle,
                igBlockedOtpsJson = "[]",
                statusMessage = reason
            )
            _state.value = next
            return next
        }
    }

    private fun persistBlockedOtps(context: Context, blockedJson: String) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_BLOCKED_OTPS, blockedJson)
            .apply()
    }
}
