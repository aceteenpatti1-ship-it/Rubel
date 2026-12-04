package com.example

import android.content.Intent
import android.os.Bundle
import android.webkit.CookieManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.example.ai.configureAppCheck
import com.example.ui.components.BlastBrowserScreen
import com.example.ui.theme.BlastBrowserTheme
import com.example.viewmodel.AiStudioViewModel
import com.example.viewmodel.BrowserViewModel
import com.example.viewmodel.PinnedLinksViewModel

class MainActivity : ComponentActivity() {

    private val browserViewModel: BrowserViewModel by viewModels()
    private val pinnedLinksViewModel: PinnedLinksViewModel by viewModels()
    private val aiStudioViewModel: AiStudioViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before any UI, ViewModels, or Firebase operations.
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        aiStudioViewModel.attachControllers(browserViewModel, pinnedLinksViewModel)
        handleViewIntent(intent)

        setContent {
            BlastBrowserTheme {
                BlastBrowserScreen(
                    browserViewModel = browserViewModel,
                    pinnedLinksViewModel = pinnedLinksViewModel,
                    aiStudioViewModel = aiStudioViewModel
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleViewIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        browserViewModel.refreshUtlsCaStatus()
    }

    override fun onPause() {
        super.onPause()
        runCatching { CookieManager.getInstance().flush() }
    }

    private fun handleViewIntent(intent: Intent?) {
        when (intent?.action) {
            Intent.ACTION_VIEW -> {
                val url = intent.dataString
                if (!url.isNullOrBlank()) {
                    browserViewModel.handleIncomingExternalUrl(url)
                }
            }
            ACTION_AUTOMATION_SIGNUP -> {
                val url = intent.getStringExtra(EXTRA_AUTOMATION_URL).orEmpty()
                    .ifBlank { TelegramActivity.INSTAGRAM_SIGNUP_URL }
                browserViewModel.openAutomationSignupUrl(url)
            }
            ACTION_AUTOMATION_OTP_READY -> {
                browserViewModel.notifyAutomationOtpReady()
            }
        }
    }

    companion object {
        const val ACTION_AUTOMATION_SIGNUP = "com.aistudio.popup.q4w8zn.ACTION_AUTOMATION_SIGNUP"
        const val ACTION_AUTOMATION_OTP_READY = "com.aistudio.popup.q4w8zn.ACTION_AUTOMATION_OTP_READY"
        const val ACTION_RETURN_FROM_TELEGRAM = "com.aistudio.popup.q4w8zn.ACTION_RETURN_FROM_TELEGRAM"
        const val EXTRA_AUTOMATION_URL = "extra_automation_url"
    }
}
