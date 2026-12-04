package com.example.browser

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Bundle

/**
 * Runs in the main application process so the isolated :telegram process can
 * synchronously query Auto state and exchange credentials/OTP/cookies safely.
 */
class TelegramBridgeProvider : ContentProvider() {

    override fun onCreate(): Boolean {
        context?.let { TelegramAutomationBus.ensureInitialized(it) }
        return true
    }

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        val ctx = context ?: return Bundle()
        TelegramAutomationBus.ensureInitialized(ctx)

        val state = when (method) {
            METHOD_GET_STATE -> TelegramAutomationBus.snapshot()
            METHOD_START_CHAIN -> TelegramAutomationBus.startChain(ctx)
            METHOD_SAVE_USERNAME -> TelegramAutomationBus.saveUsername(ctx, arg.orEmpty())
            METHOD_SAVE_EMAIL -> TelegramAutomationBus.saveEmail(
                ctx,
                email = arg.orEmpty(),
                blockedOtpsJson = extras?.getString(EXTRA_BLOCKED_OTPS).orEmpty()
            )
            METHOD_SAVE_OTP -> TelegramAutomationBus.saveOtp(
                ctx,
                otp = arg.orEmpty(),
                blockedOtpsJson = extras?.getString(EXTRA_BLOCKED_OTPS).orEmpty()
            )
            METHOD_UPDATE_BLOCKED_OTPS -> {
                TelegramAutomationBus.updateBlockedOtps(ctx, arg.orEmpty())
                TelegramAutomationBus.snapshot()
            }
            METHOD_COOKIES_CONFIRMED -> TelegramAutomationBus.onCookiesConfirmed(ctx)
            METHOD_RESET_FLOW -> TelegramAutomationBus.resetForNextAttempt(ctx, arg.orEmpty())
            METHOD_SET_TELEGRAM_OPEN -> {
                TelegramAutomationBus.setTelegramOpen(arg == "true")
                TelegramAutomationBus.snapshot()
            }
            else -> TelegramAutomationBus.snapshot()
        }

        return state.toBundle()
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor? = null

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0

    companion object {
        const val METHOD_GET_STATE = "get_state"
        const val METHOD_START_CHAIN = "start_chain"
        const val METHOD_SAVE_USERNAME = "save_username"
        const val METHOD_SAVE_EMAIL = "save_email"
        const val METHOD_SAVE_OTP = "save_otp"
        const val METHOD_UPDATE_BLOCKED_OTPS = "update_blocked_otps"
        const val METHOD_COOKIES_CONFIRMED = "cookies_confirmed"
        const val METHOD_RESET_FLOW = "reset_flow"
        const val METHOD_SET_TELEGRAM_OPEN = "set_telegram_open"

        const val EXTRA_BLOCKED_OTPS = "blocked_otps"

        fun authorityUri(context: Context): Uri =
            Uri.parse("content://${context.packageName}.telegrambridge")
    }
}

private fun AutomationBridgeState.toBundle(): Bundle = Bundle().apply {
    putBoolean("auto_enabled", autoEnabled)
    putString("phase", phase.name)
    putLong("cycle_id", cycleId)
    putString("ig_user", igUser)
    putString("ig_email", igEmail)
    putString("ig_otp", igOtp)
    putString("ig_blocked_otps", igBlockedOtpsJson)
    putString("ig_last_filled_otp", igLastFilledOtp)
    putString("captured_cookies", capturedCookies)
    putString("status_message", statusMessage)
}

private fun Bundle?.toBridgeState(): AutomationBridgeState {
    if (this == null) return AutomationBridgeState()
    val phaseName = getString("phase", AutomationPhase.IDLE.name)
    val parsedPhase = runCatching { AutomationPhase.valueOf(phaseName) }.getOrDefault(AutomationPhase.IDLE)
    return AutomationBridgeState(
        autoEnabled = getBoolean("auto_enabled", false),
        phase = parsedPhase,
        cycleId = getLong("cycle_id", 0L),
        igUser = getString("ig_user", "").orEmpty(),
        igEmail = getString("ig_email", "").orEmpty(),
        igOtp = getString("ig_otp", "").orEmpty(),
        igBlockedOtpsJson = getString("ig_blocked_otps", "[]").orEmpty(),
        igLastFilledOtp = getString("ig_last_filled_otp", "").orEmpty(),
        capturedCookies = getString("captured_cookies", "").orEmpty(),
        statusMessage = getString("status_message", "").orEmpty()
    )
}

/**
 * Client used inside the :telegram process to call TelegramBridgeProvider in the main process.
 */
object TelegramBridgeClient {

    private fun call(context: Context, method: String, arg: String? = null, extras: Bundle? = null): AutomationBridgeState {
        return runCatching {
            val result = context.contentResolver.call(
                TelegramBridgeProvider.authorityUri(context),
                method,
                arg,
                extras
            )
            result.toBridgeState()
        }.getOrDefault(AutomationBridgeState())
    }

    fun getState(context: Context): AutomationBridgeState =
        call(context, TelegramBridgeProvider.METHOD_GET_STATE)

    fun startChain(context: Context): AutomationBridgeState =
        call(context, TelegramBridgeProvider.METHOD_START_CHAIN)

    fun saveUsername(context: Context, username: String): AutomationBridgeState =
        call(context, TelegramBridgeProvider.METHOD_SAVE_USERNAME, arg = username)

    fun saveEmail(context: Context, email: String, blockedOtpsJson: String): AutomationBridgeState {
        val extras = Bundle().apply {
            putString(TelegramBridgeProvider.EXTRA_BLOCKED_OTPS, blockedOtpsJson)
        }
        return call(context, TelegramBridgeProvider.METHOD_SAVE_EMAIL, arg = email, extras = extras)
    }

    fun saveOtp(context: Context, otp: String, blockedOtpsJson: String): AutomationBridgeState {
        val extras = Bundle().apply {
            putString(TelegramBridgeProvider.EXTRA_BLOCKED_OTPS, blockedOtpsJson)
        }
        return call(context, TelegramBridgeProvider.METHOD_SAVE_OTP, arg = otp, extras = extras)
    }

    fun updateBlockedOtps(context: Context, blockedOtpsJson: String): AutomationBridgeState =
        call(context, TelegramBridgeProvider.METHOD_UPDATE_BLOCKED_OTPS, arg = blockedOtpsJson)

    fun confirmCookiesSent(context: Context): AutomationBridgeState =
        call(context, TelegramBridgeProvider.METHOD_COOKIES_CONFIRMED)

    fun resetFlow(context: Context, reason: String): AutomationBridgeState =
        call(context, TelegramBridgeProvider.METHOD_RESET_FLOW, arg = reason)

    fun setTelegramOpen(context: Context, open: Boolean) {
        call(context, TelegramBridgeProvider.METHOD_SET_TELEGRAM_OPEN, arg = if (open) "true" else "false")
    }
}
