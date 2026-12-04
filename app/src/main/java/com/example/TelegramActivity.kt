package com.example

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import kotlin.math.roundToInt
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.browser.AutomationBridgeState
import com.example.browser.AutomationPhase
import com.example.browser.TelegramAutomationScript
import com.example.browser.TelegramBridgeClient
import com.example.browser.UrlUtils
import com.example.ui.theme.BlastBrowserTheme
import com.example.ui.theme.BlastEmeraldBright
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

class TelegramActivity : ComponentActivity() {

    private var telegramWebView: WebView? = null
    private val pendingTargetHash = mutableStateOf("")
    private val intentTriggerCounter = mutableIntStateOf(0)
    private val bridgeState = mutableStateOf(AutomationBridgeState())
    private val isPopupMode = mutableStateOf(false)
    private val logEntries = mutableStateListOf<String>()
    private var popupX = Int.MIN_VALUE
    private var popupY = Int.MIN_VALUE

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        ensureIsolatedDataDirectory()
        extractIntentTarget(intent)
        bridgeState.value = TelegramBridgeClient.getState(this)

        setContent {
            BlastBrowserTheme {
                TelegramVaultScreen()
            }
        }
        applyWindowMode(isPopupMode.value)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractIntentTarget(intent)
        applyWindowMode(isPopupMode.value)
        bridgeState.value = TelegramBridgeClient.getState(this)
        pushStateToWebView()
    }

    override fun onStart() {
        super.onStart()
        Thread { TelegramBridgeClient.setTelegramOpen(this@TelegramActivity, true) }.start()
    }

    override fun onResume() {
        super.onResume()
        bridgeState.value = TelegramBridgeClient.getState(this)
        pushStateToWebView()
    }

    override fun onPause() {
        super.onPause()
        runCatching { CookieManager.getInstance().flush() }
    }

    override fun onStop() {
        super.onStop()
        Thread { TelegramBridgeClient.setTelegramOpen(this@TelegramActivity, false) }.start()
    }

    override fun onDestroy() {
        Thread { TelegramBridgeClient.setTelegramOpen(this@TelegramActivity, false) }.start()
        telegramWebView?.apply {
            stopLoading()
            destroy()
        }
        telegramWebView = null
        super.onDestroy()
    }

    private fun ensureIsolatedDataDirectory() {
        if (suffixConfigured) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching {
                WebView.setDataDirectorySuffix("telegram_vault")
            }
        }
        suffixConfigured = true
    }

    private fun extractIntentTarget(intent: Intent?) {
        if (intent?.hasExtra(EXTRA_POPUP_MODE) == true) {
            isPopupMode.value = intent.getBooleanExtra(EXTRA_POPUP_MODE, false)
        }
        val hash = intent?.getStringExtra(EXTRA_TARGET_HASH).orEmpty().trim()
        if (hash.isNotBlank()) {
            pendingTargetHash.value = if (hash.startsWith("#")) hash else "#$hash"
            intentTriggerCounter.intValue += 1
        }
    }

    private fun setPopupMode(popup: Boolean) {
        if (isPopupMode.value == popup) return
        isPopupMode.value = popup
        applyWindowMode(popup)
    }

    private fun safeStatusBarInsetPx(): Int {
        val resId = resources.getIdentifier("status_bar_height", "dimen", "android")
        val fromRes = if (resId > 0) resources.getDimensionPixelSize(resId) else 0
        return fromRes.coerceAtLeast((24f * resources.displayMetrics.density).toInt())
    }

    private fun safeNavBarInsetPx(): Int {
        val resId = resources.getIdentifier("navigation_bar_height", "dimen", "android")
        val fromRes = if (resId > 0) resources.getDimensionPixelSize(resId) else 0
        return fromRes.coerceAtLeast((24f * resources.displayMetrics.density).toInt())
    }

    private fun computePopupSize(dm: android.util.DisplayMetrics, topSafe: Int, bottomSafe: Int): Pair<Int, Int> {
        val screenW = dm.widthPixels
        val screenH = dm.heightPixels
        val usableH = (screenH - topSafe - bottomSafe).coerceAtLeast(1)
        val popupW = (screenW * 0.41f).roundToInt()
            .coerceIn((148f * dm.density).roundToInt(), (188f * dm.density).roundToInt())
            .coerceAtMost((screenW * 0.48f).roundToInt())
        val popupH = (screenH * 0.245f).roundToInt()
            .coerceIn((164f * dm.density).roundToInt(), (228f * dm.density).roundToInt())
            .coerceAtMost((usableH * 0.32f).roundToInt())
        return popupW to popupH
    }

    private fun computePopupScale(popupWidthPx: Int): Float {
        val density = resources.displayMetrics.density.coerceAtLeast(1f)
        val popupDpW = popupWidthPx / density
        return (popupDpW / POPUP_TARGET_CSS_WIDTH).coerceIn(0.32f, 0.72f)
    }

    private fun applyPopupWebViewScale(popup: Boolean) {
        val wv = telegramWebView ?: return
        val dm = resources.displayMetrics
        val (defaultPopupW, _) = computePopupSize(dm, safeStatusBarInsetPx(), safeNavBarInsetPx())
        val winW = window?.attributes?.width?.takeIf { it > 0 } ?: defaultPopupW
        val scale = computePopupScale(winW)
        val scaleStr = String.format(java.util.Locale.US, "%.3f", scale)
        val initialPct = (scale * 100f).roundToInt().coerceIn(32, 75)

        wv.post {
            wv.settings.useWideViewPort = true
            wv.settings.loadWithOverviewMode = true
            wv.setInitialScale(if (popup) initialPct else 0)
            val js = if (popup) {
                """
                (function() {
                  try {
                    var head = document.head || document.getElementsByTagName('head')[0];
                    if (head) {
                      var metas = head.querySelectorAll('meta[name="viewport"]');
                      for (var i = 1; i < metas.length; i++) metas[i].remove();
                      var vp = metas[0];
                      if (!vp) {
                        vp = document.createElement('meta');
                        vp.setAttribute('name', 'viewport');
                        head.appendChild(vp);
                      }
                      vp.setAttribute('content', 'width=$POPUP_TARGET_CSS_WIDTH, initial-scale=$scaleStr, minimum-scale=$scaleStr, maximum-scale=$scaleStr, user-scalable=yes');
                      setTimeout(function() {
                        try {
                          vp.setAttribute('content', 'width=$POPUP_TARGET_CSS_WIDTH, initial-scale=$scaleStr, minimum-scale=0.25, maximum-scale=1.6, user-scalable=yes');
                        } catch (e) {}
                      }, 90);
                    }
                    var st = document.getElementById('__tg_popup_fit_style');
                    if (!st && head) {
                      st = document.createElement('style');
                      st.id = '__tg_popup_fit_style';
                      st.textContent = 'html, body { max-width: 100vw !important; overflow-x: hidden !important; }';
                      head.appendChild(st);
                    }
                  } catch (e) {}
                })();
                """.trimIndent()
            } else {
                """
                (function() {
                  try {
                    var st = document.getElementById('__tg_popup_fit_style');
                    if (st) st.remove();
                    var head = document.head || document.getElementsByTagName('head')[0];
                    if (head) {
                      var vp = head.querySelector('meta[name="viewport"]');
                      if (vp) {
                        vp.setAttribute('content', 'width=device-width, initial-scale=1.0, minimum-scale=1.0, maximum-scale=1.0, user-scalable=no');
                      }
                    }
                  } catch (e) {}
                })();
                """.trimIndent()
            }
            wv.evaluateJavascript(js, null)
        }
    }

    private fun applyWindowMode(popup: Boolean) {
        val win = window ?: return
        val dm = resources.displayMetrics
        val screenW = dm.widthPixels
        val screenH = dm.heightPixels
        val topSafe = safeStatusBarInsetPx()
        val bottomSafe = safeNavBarInsetPx()
        val params = win.attributes
        if (popup) {
            val (popupW, popupH) = computePopupSize(dm, topSafe, bottomSafe)
            val marginX = (8f * dm.density).toInt()
            val bottomMargin = bottomSafe + (56f * dm.density).toInt()
            val maxX = (screenW - popupW).coerceAtLeast(0)
            val maxY = (screenH - bottomSafe - popupH).coerceAtLeast(topSafe)
            if (popupX == Int.MIN_VALUE || popupY == Int.MIN_VALUE) {
                popupX = (screenW - popupW - marginX).coerceIn(0, maxX)
                popupY = (screenH - popupH - bottomMargin).coerceIn(topSafe, maxY)
            } else {
                popupX = popupX.coerceIn(0, maxX)
                popupY = popupY.coerceIn(topSafe, maxY)
            }
            params.width = popupW
            params.height = popupH
            params.gravity = Gravity.TOP or Gravity.START
            params.x = popupX
            params.y = popupY
            params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
            params.dimAmount = 0f
            win.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            win.attributes = params
            win.setLayout(popupW, popupH)
        } else {
            params.width = ViewGroup.LayoutParams.MATCH_PARENT
            params.height = ViewGroup.LayoutParams.MATCH_PARENT
            params.gravity = Gravity.CENTER
            params.x = 0
            params.y = 0
            params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL.inv()
            win.attributes = params
            win.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        applyPopupWebViewScale(popup)
        telegramWebView?.postDelayed({ applyPopupWebViewScale(isPopupMode.value) }, 140L)
    }

    private fun movePopupTo(targetX: Int, targetY: Int) {
        if (!isPopupMode.value) return
        val win = window ?: return
        val dm = resources.displayMetrics
        val topSafe = safeStatusBarInsetPx()
        val bottomSafe = safeNavBarInsetPx()
        val (defaultW, defaultH) = computePopupSize(dm, topSafe, bottomSafe)
        val params = win.attributes
        val w = params.width.takeIf { it > 0 } ?: defaultW
        val h = params.height.takeIf { it > 0 } ?: defaultH
        val maxW = (dm.widthPixels - w).coerceAtLeast(0)
        val maxH = (dm.heightPixels - bottomSafe - h).coerceAtLeast(topSafe)
        popupX = targetX.coerceIn(0, maxW)
        popupY = targetY.coerceIn(topSafe, maxH)
        params.x = popupX
        params.y = popupY
        win.attributes = params
    }

    private fun appendLog(msg: String, level: String = "INFO") {
        val line = "[$level] $msg"
        runOnUiThread {
            if (logEntries.size > 100) {
                logEntries.removeAt(0)
            }
            logEntries.add(line)
        }
    }

    private fun pushStateToWebView() {
        val wv = telegramWebView ?: return
        val json = bridgeState.value.toJsonString()
        val quoted = JSONObject.quote(json)
        wv.post {
            wv.evaluateJavascript(
                "if (typeof window.__tgSyncBridgeState === 'function') { window.__tgSyncBridgeState($quoted); }",
                null
            )
        }
    }

    private fun switchBackToMainBrowser(
        action: String = MainActivity.ACTION_RETURN_FROM_TELEGRAM,
        signupUrl: String? = null
    ) {
        runCatching { CookieManager.getInstance().flush() }
        val intent = Intent(this, MainActivity::class.java).apply {
            this.action = action
            if (!signupUrl.isNullOrBlank()) {
                putExtra(MainActivity.EXTRA_AUTOMATION_URL, signupUrl)
            }
            addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        startActivity(intent)
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createIsolatedTelegramWebView(
        context: Context,
        onPageProgress: (Int) -> Unit,
        onShowFileChooser: (ValueCallback<Array<Uri>>, WebChromeClient.FileChooserParams) -> Boolean
    ): WebView {
        val existing = telegramWebView
        if (existing != null) return existing

        val wv = WebView(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                useWideViewPort = true
                loadWithOverviewMode = true
                setSupportZoom(true)
                builtInZoomControls = true
                displayZoomControls = false
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                mediaPlaybackRequiresUserGesture = false
                allowFileAccess = true
                allowContentAccess = true
            }
        }

        val cm = CookieManager.getInstance()
        cm.setAcceptCookie(true)
        cm.setAcceptThirdPartyCookies(wv, true)

        wv.addJavascriptInterface(TelegramJsBridge(), "AndroidTgBridge")

        wv.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val url = request?.url?.toString().orEmpty()
                return when (val res = UrlUtils.handleNavigationUrl(context, url)) {
                    is UrlUtils.UrlInterceptResult.AllowWebView -> false
                    is UrlUtils.UrlInterceptResult.LoadFallbackUrl -> {
                        view?.loadUrl(res.url)
                        true
                    }
                    is UrlUtils.UrlInterceptResult.HandledExternally -> true
                    is UrlUtils.UrlInterceptResult.Blocked -> true
                }
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                onPageProgress(15)
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                onPageProgress(100)
                runCatching { CookieManager.getInstance().flush() }
                if (url != null && url.contains("web.telegram.org")) {
                    val latest = TelegramBridgeClient.getState(this@TelegramActivity)
                    bridgeState.value = latest
                    view?.evaluateJavascript(
                        TelegramAutomationScript.buildInstallScript(latest.toJsonString()),
                        null
                    )
                    applyPopupWebViewScale(isPopupMode.value)
                }
            }
        }

        wv.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                onPageProgress(newProgress)
            }

            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback: ValueCallback<Array<Uri>>?,
                fileChooserParams: FileChooserParams?
            ): Boolean {
                if (filePathCallback == null || fileChooserParams == null) return false
                return onShowFileChooser(filePathCallback, fileChooserParams)
            }
        }

        val initialHash = pendingTargetHash.value
        val startUrl = if (initialHash.isNotBlank()) {
            "$TELEGRAM_BASE_URL$initialHash"
        } else {
            TELEGRAM_BASE_URL
        }
        pendingTargetHash.value = ""
        wv.loadUrl(startUrl)
        telegramWebView = wv
        return wv
    }

    private inner class TelegramJsBridge {
        @JavascriptInterface
        fun getStateJson(): String {
            val latest = TelegramBridgeClient.getState(this@TelegramActivity)
            bridgeState.value = latest
            return latest.toJsonString()
        }

        @JavascriptInterface
        fun logEvent(msg: String, level: String) {
            appendLog(msg, level)
        }

        @JavascriptInterface
        fun onUsernameCaptured(username: String) {
            val next = TelegramBridgeClient.saveUsername(this@TelegramActivity, username)
            bridgeState.value = next
            appendLog("Username captured: $username", "SUCCESS")
        }

        @JavascriptInterface
        fun onEmailCaptured(email: String, blockedOtpsJson: String) {
            val next = TelegramBridgeClient.saveEmail(this@TelegramActivity, email, blockedOtpsJson)
            bridgeState.value = next
            appendLog("Email captured: $email -> Running Instagram in background", "SUCCESS")
            runOnUiThread {
                setPopupMode(true)
            }
        }

        @JavascriptInterface
        fun updateBlockedOtps(blockedOtpsJson: String) {
            val next = TelegramBridgeClient.updateBlockedOtps(this@TelegramActivity, blockedOtpsJson)
            bridgeState.value = next
        }

        @JavascriptInterface
        fun onOtpCaptured(otp: String, blockedOtpsJson: String) {
            val next = TelegramBridgeClient.saveOtp(this@TelegramActivity, otp, blockedOtpsJson)
            bridgeState.value = next
            appendLog("OTP captured: $otp -> Submitting in Instagram", "SUCCESS")
            runOnUiThread {
                setPopupMode(true)
            }
        }

        @JavascriptInterface
        fun onCookiesConfirmed() {
            val next = TelegramBridgeClient.confirmCookiesSent(this@TelegramActivity)
            bridgeState.value = next
            appendLog("Cookies confirmed! Restarting cycle...", "SUCCESS")
        }
    }

    @Composable
    private fun TelegramVaultScreen() {
        val state = bridgeState.value
        val snackbarHostState = remember { SnackbarHostState() }
        val scope = rememberCoroutineScope()
        var progress by remember { mutableIntStateOf(0) }
        var showLogs by remember { mutableStateOf(false) }
        var pendingFileCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }

        val fileChooserLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.GetMultipleContents()
        ) { uris ->
            pendingFileCallback?.onReceiveValue(if (uris.isEmpty()) null else uris.toTypedArray())
            pendingFileCallback = null
        }

        // Sync Auto status and phase regularly from main process (faster polling when Auto is ON)
        LaunchedEffect(Unit) {
            while (true) {
                val latest = withContext(Dispatchers.IO) {
                    TelegramBridgeClient.getState(this@TelegramActivity)
                }
                if (latest != bridgeState.value) {
                    bridgeState.value = latest
                    pushStateToWebView()
                }
                delay(if (latest.autoEnabled) 350L else 1200L)
            }
        }

        // Navigate to target bot chat when launched via MainActivity automation intent
        val triggerCount = intentTriggerCounter.intValue
        LaunchedEffect(triggerCount) {
            val hash = pendingTargetHash.value
            val wv = telegramWebView
            if (hash.isNotBlank() && wv != null) {
                pendingTargetHash.value = ""
                val latest = withContext(Dispatchers.IO) {
                    TelegramBridgeClient.getState(this@TelegramActivity)
                }
                bridgeState.value = latest
                val quotedState = JSONObject.quote(latest.toJsonString())
                wv.evaluateJavascript(
                    """
                    (function() {
                      if (typeof window.__tgSyncBridgeState === 'function') {
                        window.__tgSyncBridgeState($quotedState);
                      } else if (typeof window.__tgCheckAndDispatch === 'function') {
                        setTimeout(function() { window.__tgCheckAndDispatch(); }, 400);
                      }
                    })();
                    """.trimIndent(),
                    null
                )
            }
        }

        BackHandler {
            val wv = telegramWebView
            if (wv != null && wv.canGoBack()) {
                wv.goBack()
            } else if (!isPopupMode.value && bridgeState.value.autoEnabled) {
                setPopupMode(true)
            } else {
                finish()
            }
        }

        val popupActive = isPopupMode.value
        val pillLabel = when {
            !state.autoEnabled -> "Auto OFF"
            state.phase == AutomationPhase.RUNNING_TASKL1 -> "Taskl1..."
            state.phase == AutomationPhase.RUNNING_PAYGO -> "PayGo..."
            state.phase == AutomationPhase.IG_SIGNUP -> "IG Active"
            state.phase == AutomationPhase.NEED_OTP -> "Get OTP..."
            state.phase == AutomationPhase.OTP_READY -> "OTP Ready"
            state.phase == AutomationPhase.SEND_COOKIES -> "Sending..."
            else -> "Chain Start"
        }

        val shortPopupLabel = when {
            !state.autoEnabled -> "OFF"
            state.phase == AutomationPhase.RUNNING_TASKL1 -> "Task1"
            state.phase == AutomationPhase.RUNNING_PAYGO -> "PayGo"
            state.phase == AutomationPhase.IG_SIGNUP -> "IG"
            state.phase == AutomationPhase.NEED_OTP -> "OTP?"
            state.phase == AutomationPhase.OTP_READY -> "OTP"
            state.phase == AutomationPhase.SEND_COOKIES -> "Send"
            else -> "Ready"
        }

        fun triggerChainStart(fromPopup: Boolean) {
            val latest = TelegramBridgeClient.getState(this@TelegramActivity)
            bridgeState.value = latest
            if (!latest.autoEnabled) {
                if (fromPopup) {
                    Toast.makeText(
                        this@TelegramActivity,
                        "Turn ON 'Auto' in Main Browser first",
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    scope.launch {
                        snackbarHostState.currentSnackbarData?.dismiss()
                        snackbarHostState.showSnackbar("Turn ON 'Auto' in Main Browser first")
                    }
                }
            } else {
                val started = TelegramBridgeClient.startChain(this@TelegramActivity)
                bridgeState.value = started
                appendLog("Chain Start pressed", "SUCCESS")
                val quoted = JSONObject.quote(started.toJsonString())
                telegramWebView?.evaluateJavascript(
                    "if (typeof window.__tgSyncBridgeState === 'function') { window.__tgSyncBridgeState($quoted); } if (typeof window.__tgForceStartChain === 'function') { window.__tgForceStartChain(); }",
                    null
                )
            }
        }

        Surface(
            modifier = Modifier.fillMaxSize(),
            shape = if (popupActive) RoundedCornerShape(14.dp) else RoundedCornerShape(0.dp),
            color = MaterialTheme.colorScheme.background,
            tonalElevation = if (popupActive) 8.dp else 0.dp,
            shadowElevation = if (popupActive) 12.dp else 0.dp,
            border = if (popupActive) {
                BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f))
            } else {
                null
            }
        ) {
            Scaffold(
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                topBar = {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp
                    ) {
                        Column(
                            modifier = if (popupActive) {
                                Modifier.fillMaxWidth()
                            } else {
                                Modifier.fillMaxWidth().statusBarsPadding()
                            }
                        ) {
                            if (popupActive) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 3.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 30.dp),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 2.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.DragIndicator,
                                                contentDescription = "Drag Telegram popup",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Spacer(modifier = Modifier.width(2.dp))
                                            Box(
                                                modifier = Modifier
                                                    .size(6.dp)
                                                    .background(
                                                        if (state.autoEnabled) BlastEmeraldBright else MaterialTheme.colorScheme.outline,
                                                        CircleShape
                                                    )
                                            )
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text(
                                                text = shortPopupLabel,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        AndroidView(
                                            modifier = Modifier
                                                .matchParentSize()
                                                .testTag("tg_popup_drag_handle"),
                                            factory = { ctx ->
                                                View(ctx).apply {
                                                    isClickable = true
                                                    var downRawX = 0f
                                                    var downRawY = 0f
                                                    var startWinX = 0
                                                    var startWinY = 0
                                                    setOnTouchListener { v, ev ->
                                                        when (ev.actionMasked) {
                                                            MotionEvent.ACTION_DOWN -> {
                                                                v.parent?.requestDisallowInterceptTouchEvent(true)
                                                                downRawX = ev.rawX
                                                                downRawY = ev.rawY
                                                                val attrs = window?.attributes
                                                                startWinX = attrs?.x ?: popupX.coerceAtLeast(0)
                                                                startWinY = attrs?.y ?: popupY.coerceAtLeast(0)
                                                                true
                                                            }
                                                            MotionEvent.ACTION_MOVE -> {
                                                                val dx = (ev.rawX - downRawX).roundToInt()
                                                                val dy = (ev.rawY - downRawY).roundToInt()
                                                                movePopupTo(startWinX + dx, startWinY + dy)
                                                                true
                                                            }
                                                            MotionEvent.ACTION_UP -> {
                                                                v.parent?.requestDisallowInterceptTouchEvent(false)
                                                                v.performClick()
                                                                true
                                                            }
                                                            MotionEvent.ACTION_CANCEL -> {
                                                                v.parent?.requestDisallowInterceptTouchEvent(false)
                                                                true
                                                            }
                                                            else -> false
                                                        }
                                                    }
                                                }
                                            }
                                        )
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (state.autoEnabled) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant
                                        },
                                        border = BorderStroke(
                                            1.dp,
                                            if (state.autoEnabled) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                                            }
                                        ),
                                        modifier = Modifier
                                            .heightIn(min = 24.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { triggerChainStart(fromPopup = true) }
                                            .testTag("tg_popup_chain_start_button")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 3.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Bolt,
                                                contentDescription = "Chain Start",
                                                tint = if (state.autoEnabled) BlastEmeraldBright else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(11.dp)
                                            )
                                            Spacer(modifier = Modifier.width(2.dp))
                                            Text(
                                                text = "Start",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (state.autoEnabled) {
                                                    MaterialTheme.colorScheme.onPrimaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                maxLines = 1
                                            )
                                        }
                                    }

                                    IconButton(
                                        onClick = { setPopupMode(false) },
                                        modifier = Modifier
                                            .size(26.dp)
                                            .testTag("tg_expand_popup_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.OpenInFull,
                                            contentDescription = "Expand Telegram",
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { finish() },
                                        modifier = Modifier
                                            .size(26.dp)
                                            .testTag("tg_close_popup_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Close Telegram popup",
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(
                                        onClick = { switchBackToMainBrowser() },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("tg_back_to_browser_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                            contentDescription = "Back to Main Browser"
                                        )
                                    }

                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = Icons.Rounded.Lock,
                                                contentDescription = null,
                                                tint = BlastEmeraldBright,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(modifier = Modifier.width(5.dp))
                                            Text(
                                                text = "Telegram Vault",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text(
                                            text = "Isolated • Direct IP • Protected from Clear",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (state.autoEnabled) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant
                                        },
                                        border = BorderStroke(
                                            1.dp,
                                            if (state.autoEnabled) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                                            }
                                        ),
                                        modifier = Modifier
                                            .heightIn(min = 40.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable { triggerChainStart(fromPopup = false) }
                                            .testTag("tg_chain_start_button")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Bolt,
                                                contentDescription = pillLabel,
                                                tint = if (state.autoEnabled) BlastEmeraldBright else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = pillLabel,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (state.autoEnabled) {
                                                    MaterialTheme.colorScheme.onPrimaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                }
                                            )
                                        }
                                    }

                                    IconButton(
                                        onClick = { setPopupMode(true) },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("tg_mini_popup_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.PictureInPictureAlt,
                                            contentDescription = "Switch to Mini Popup"
                                        )
                                    }

                                    IconButton(
                                        onClick = { telegramWebView?.reload() },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("tg_reload_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Refresh,
                                            contentDescription = "Reload Telegram"
                                        )
                                    }

                                    IconButton(
                                        onClick = { showLogs = !showLogs },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("tg_logs_toggle_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Terminal,
                                            contentDescription = "Toggle automation logs",
                                            tint = if (showLogs) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }

                            if (progress in 1..99) {
                                LinearProgressIndicator(
                                    progress = { progress / 100f },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                        }
                    }
                }
            ) { innerPadding ->
                Column(
                    modifier = if (popupActive) {
                        Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    } else {
                        Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .navigationBarsPadding()
                            .imePadding()
                    }
                ) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        AndroidView(
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("telegram_webview"),
                            factory = { ctx ->
                                FrameLayout(ctx).also { container ->
                                    val wv = createIsolatedTelegramWebView(
                                        context = ctx,
                                        onPageProgress = { progress = it },
                                        onShowFileChooser = { callback, params ->
                                            pendingFileCallback?.onReceiveValue(null)
                                            pendingFileCallback = callback
                                            val accept = params.acceptTypes.firstOrNull { it.isNotBlank() } ?: "*/*"
                                            fileChooserLauncher.launch(accept)
                                            true
                                        }
                                    )
                                    (wv.parent as? FrameLayout)?.removeView(wv)
                                    container.addView(wv)
                                }
                            }
                        )
                    }

                    AnimatedVisibility(visible = showLogs && !popupActive) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            tonalElevation = 4.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(170.dp)
                        ) {
                            Column(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .background(
                                                    if (state.autoEnabled) BlastEmeraldBright else MaterialTheme.colorScheme.outline,
                                                    CircleShape
                                                )
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Automation Logs (${if (state.autoEnabled) "Auto ON" else "Auto OFF"})",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Text(
                                        text = "Clear",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .clickable { logEntries.clear() }
                                            .padding(4.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                LazyColumn(modifier = Modifier.fillMaxSize()) {
                                    items(logEntries) { entry ->
                                        Text(
                                            text = entry,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    companion object {
        const val TELEGRAM_BASE_URL = "https://web.telegram.org/k/"
        const val INSTAGRAM_SIGNUP_URL = "https://www.instagram.com/accounts/signup/phone"
        const val EXTRA_TARGET_HASH = "extra_target_hash"
        const val EXTRA_POPUP_MODE = "extra_popup_mode"
        private const val POPUP_TARGET_CSS_WIDTH = 440

        @Volatile
        private var suffixConfigured = false

        fun createIntent(context: Context, targetHash: String = "", popupMode: Boolean = false): Intent {
            return Intent(context, TelegramActivity::class.java).apply {
                if (targetHash.isNotBlank()) {
                    putExtra(EXTRA_TARGET_HASH, targetHash)
                }
                putExtra(EXTRA_POPUP_MODE, popupMode)
                addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
        }
    }
}
