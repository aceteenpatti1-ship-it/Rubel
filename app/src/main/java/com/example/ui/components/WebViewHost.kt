package com.example.ui.components

import android.net.Uri
import android.webkit.HttpAuthHandler
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.widget.FrameLayout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.viewinterop.AndroidView
import com.example.browser.WebViewCallbacks
import com.example.browser.WebViewStore

@Composable
fun WebViewHost(
    browserId: String,
    tabId: String,
    url: String,
    loadRequestId: Long,
    userAgentString: String,
    identitySeed: Long,
    profileLabel: String = "",
    phoneProfileId: String = "",
    privacyShieldEnabled: Boolean,
    autoSignupEnabled: Boolean,
    desktopModeEnabled: Boolean = false,
    store: WebViewStore,
    onPageStarted: (tabId: String, url: String) -> Unit,
    onPageFinished: (tabId: String, url: String, canGoBack: Boolean, canGoForward: Boolean) -> Unit,
    onUrlChanged: (tabId: String, url: String, canGoBack: Boolean, canGoForward: Boolean) -> Unit,
    onTitleChanged: (tabId: String, title: String) -> Unit,
    onProgress: (tabId: String, progress: Int) -> Unit,
    onOpenInNewTab: (browserId: String, url: String) -> Unit,
    onFileChooser: (callback: ValueCallback<Array<Uri>>, params: WebChromeClient.FileChooserParams) -> Boolean,
    onProxyHttpAuth: (handler: HttpAuthHandler) -> Boolean,
    onProxyOrNetworkError: (description: String) -> Unit,
    onInfoMessage: (message: String) -> Unit,
    onMultiProfileStatus: (supported: Boolean) -> Unit,
    onVerifyLocalCaCert: (error: android.net.http.SslError?) -> Boolean = { false },
    onRequestOtpFromTelegram: () -> Unit = {},
    onHumanOrErrorDetected: (reason: String) -> Unit = {},
    onSignupCompletedCandidate: (browserId: String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val currentOnPageStarted = rememberUpdatedState(onPageStarted)
    val currentOnPageFinished = rememberUpdatedState(onPageFinished)
    val currentOnUrlChanged = rememberUpdatedState(onUrlChanged)
    val currentOnTitleChanged = rememberUpdatedState(onTitleChanged)
    val currentOnProgress = rememberUpdatedState(onProgress)
    val currentOnOpenInNewTab = rememberUpdatedState(onOpenInNewTab)
    val currentOnFileChooser = rememberUpdatedState(onFileChooser)
    val currentOnProxyHttpAuth = rememberUpdatedState(onProxyHttpAuth)
    val currentOnProxyError = rememberUpdatedState(onProxyOrNetworkError)
    val currentOnInfo = rememberUpdatedState(onInfoMessage)
    val currentOnMultiProfile = rememberUpdatedState(onMultiProfileStatus)
    val currentOnVerifyLocalCa = rememberUpdatedState(onVerifyLocalCaCert)
    val currentOnRequestOtp = rememberUpdatedState(onRequestOtpFromTelegram)
    val currentOnHumanOrError = rememberUpdatedState(onHumanOrErrorDetected)
    val currentOnSignupCandidate = rememberUpdatedState(onSignupCompletedCandidate)

    val callbacks = remember {
        WebViewCallbacks(
            onPageStarted = { tId, u -> currentOnPageStarted.value(tId, u) },
            onPageFinished = { tId, u, b, f -> currentOnPageFinished.value(tId, u, b, f) },
            onUrlChanged = { tId, u, b, f -> currentOnUrlChanged.value(tId, u, b, f) },
            onTitleChanged = { tId, title -> currentOnTitleChanged.value(tId, title) },
            onProgress = { tId, p -> currentOnProgress.value(tId, p) },
            onOpenInNewTab = { bId, u -> currentOnOpenInNewTab.value(bId, u) },
            onFileChooser = { cb, params -> currentOnFileChooser.value(cb, params) },
            onProxyHttpAuth = { handler -> currentOnProxyHttpAuth.value(handler) },
            onProxyOrNetworkError = { desc -> currentOnProxyError.value(desc) },
            onInfoMessage = { msg -> currentOnInfo.value(msg) },
            onMultiProfileStatus = { supported -> currentOnMultiProfile.value(supported) },
            onVerifyLocalCaCert = { err -> currentOnVerifyLocalCa.value(err) },
            onRequestOtpFromTelegram = { currentOnRequestOtp.value() },
            onHumanOrErrorDetected = { reason -> currentOnHumanOrError.value(reason) },
            onSignupCompletedCandidate = { bId -> currentOnSignupCandidate.value(bId) }
        )
    }

    AndroidView(
        modifier = modifier
            .fillMaxSize()
            .testTag("webview_host"),
        factory = { context ->
            FrameLayout(context)
        },
        update = { container ->
            val holder = store.getOrCreateWebView(
                context = container.context,
                browserId = browserId,
                tabId = tabId,
                customUserAgent = userAgentString,
                identitySeed = identitySeed,
                profileLabel = profileLabel,
                phoneProfileId = phoneProfileId,
                privacyShieldEnabled = privacyShieldEnabled,
                autoSignupEnabled = autoSignupEnabled,
                desktopModeEnabled = desktopModeEnabled,
                callbacks = callbacks
            )
            val webView = holder.webView
            if (container.childCount != 1 || container.getChildAt(0) !== webView) {
                (webView.parent as? FrameLayout)?.removeView(webView)
                container.removeAllViews()
                container.addView(webView)
            }
            if (url.isNotBlank() && (holder.lastLoadedRequestId != loadRequestId || holder.lastLoadedUrl.isBlank())) {
                holder.lastLoadedRequestId = loadRequestId
                holder.lastLoadedUrl = url
                store.loadUrlWithIdentity(holder, url)
            }
        }
    )
}
