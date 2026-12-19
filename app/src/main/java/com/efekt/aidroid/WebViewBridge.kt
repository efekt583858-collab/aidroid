package com.efekt.aidroid

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.util.EnumMap
import java.util.Locale

data class WebViewTabState(
    val provider: AiProvider,
    val currentUrl: String = provider.homeUrl,
    val pageTitle: String = provider.displayName,
    val isLoading: Boolean = false,
    val progress: Int = 0,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isAuthPage: Boolean = false,
    val isDesktopMode: Boolean = false,
    val textZoomPercent: Int = 100,
    val hasPendingFileChooser: Boolean = false,
    val lastError: String? = null,
    val lastInjectedAt: Long = 0L
)

data class JsInjectionResult(
    val ok: Boolean,
    val method: String = "",
    val selector: String = "",
    val message: String = "",
    val sendScheduled: Boolean = false
)

data class ExtractedMessage(
    val ok: Boolean,
    val text: String = "",
    val codeBlocks: List<String> = emptyList(),
    val selector: String = "",
    val message: String = ""
)

data class FileDownloadRequest(
    val provider: AiProvider,
    val url: String,
    val userAgent: String,
    val contentDisposition: String,
    val mimeType: String,
    val contentLength: Long
)

interface WebViewBridgeCallbacks {
    fun onStateChanged(state: WebViewTabState) {}

    /**
     * true döndürülürse dosya seçme işlemi dışarıda (FileBridge / Activity Result)
     * yönetilir ve tamamlandığında deliverFileChooserResult() çağrılmalıdır.
     */
    fun onFileChooserRequested(
        provider: AiProvider,
        params: WebChromeClient.FileChooserParams?,
        callback: ValueCallback<Array<Uri>>
    ): Boolean = false

    fun onExternalUrlRequested(provider: AiProvider, url: String) {}

    fun onDownloadRequested(request: FileDownloadRequest) {}

    /**
     * true döndürülürse mikrofon/kamera gibi izin isteğini çağıran katman yönetir.
     * false döndürülürse istek güvenli biçimde reddedilir.
     */
    fun onPermissionRequested(provider: AiProvider, request: PermissionRequest): Boolean = false

    /**
     * OAuth/popup WebView için true döndürülürse popup görünümünü arayüz katmanı gösterir.
     * false döndürülürse mevcut Activity üzerinde dahili bir Dialog açılır.
     */
    fun onPopupRequested(provider: AiProvider, popupWebView: WebView): Boolean = false

    fun onPopupClosed(provider: AiProvider, popupWebView: WebView) {}

    fun onJsEvent(provider: AiProvider, event: String, payload: String) {}

    fun onAuthStateChanged(provider: AiProvider, isAuthPage: Boolean, url: String) {}

    fun onConsoleMessage(
        provider: AiProvider,
        level: String,
        message: String,
        sourceId: String,
        lineNumber: Int
    ) {}
}

class WebViewBridge(
    private val callbacks: WebViewBridgeCallbacks = object : WebViewBridgeCallbacks {}
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val webViews = EnumMap<AiProvider, WebView>(AiProvider::class.java)
    private val states = EnumMap<AiProvider, WebViewTabState>(AiProvider::class.java)
    private val pendingFileCallbacks =
        EnumMap<AiProvider, ValueCallback<Array<Uri>>>(AiProvider::class.java)
    private val desktopModes = EnumMap<AiProvider, Boolean>(AiProvider::class.java)
    private val textZooms = EnumMap<AiProvider, Int>(AiProvider::class.java)
    private val defaultUserAgents = EnumMap<AiProvider, String>(AiProvider::class.java)
    private val activePopups =
        EnumMap<AiProvider, MutableList<PopupHandle>>(AiProvider::class.java)

    @Volatile
    private var isDisposed = false

    init {
        AiProvider.values().forEach { provider ->
            states[provider] = WebViewTabState(provider = provider)
            desktopModes[provider] = false
            textZooms[provider] = 100
        }
    }

    /**
     * Sağlayıcı için kalıcı WebView örneğini döndürür; yoksa oluşturup yapılandırır.
     * Compose AndroidView yeniden bağlanmalarında çökmemesi için varsa eski ebeveynden ayırır.
     */
    fun getOrCreateWebView(context: Context, provider: AiProvider): WebView {
        check(Looper.myLooper() == Looper.getMainLooper()) {
            "getOrCreateWebView yalnızca ana iş parçacığında çağrılmalıdır."
        }
        val existing = webViews[provider]
        if (existing != null && !isDisposed) {
            (existing.parent as? ViewGroup)?.removeView(existing)
            return existing
        }
        if (isDisposed) {
            isDisposed = false
        }
        val created = createConfiguredWebView(context, provider)
        webViews[provider] = created
        created.loadUrl(provider.homeUrl)
        return created
    }

    fun getWebView(provider: AiProvider): WebView? = webViews[provider]

    fun getState(provider: AiProvider): WebViewTabState {
        return states[provider] ?: WebViewTabState(provider = provider)
    }

    fun getAllStates(): Map<AiProvider, WebViewTabState> {
        return AiProvider.values().associateWith { getState(it) }
    }

    fun hasPendingFileChooser(provider: AiProvider): Boolean {
        return pendingFileCallbacks[provider] != null
    }

    fun navigate(provider: AiProvider, rawUrl: String) {
        runOnMain {
            val webView = webViews[provider] ?: return@runOnMain
            val trimmed = rawUrl.trim()
            if (trimmed.isBlank()) return@runOnMain
            val lower = trimmed.lowercase(Locale.ROOT)
            if (lower.startsWith("javascript:") || lower.startsWith("file:")) {
                return@runOnMain
            }
            val normalized = when {
                lower.startsWith("http://") ||
                    lower.startsWith("https://") ||
                    lower.startsWith("about:blank") -> trimmed
                else -> "https://$trimmed"
            }
            if (isAllowedNavigation(provider, normalized)) {
                webView.loadUrl(normalized)
            } else {
                callbacks.onExternalUrlRequested(provider, normalized)
            }
        }
    }

    fun goHome(provider: AiProvider) {
        runOnMain {
            webViews[provider]?.loadUrl(provider.homeUrl)
        }
    }

    fun reload(provider: AiProvider) {
        runOnMain {
            webViews[provider]?.reload()
        }
    }

    fun stopLoading(provider: AiProvider) {
        runOnMain {
            webViews[provider]?.stopLoading()
            updateState(provider) { it.copy(isLoading = false) }
        }
    }

    fun goBack(provider: AiProvider): Boolean {
        val webView = webViews[provider] ?: return false
        return if (webView.canGoBack()) {
            webView.goBack()
            syncNavigationState(provider, webView)
            true
        } else {
            false
        }
    }

    fun goForward(provider: AiProvider): Boolean {
        val webView = webViews[provider] ?: return false
        return if (webView.canGoForward()) {
            webView.goForward()
            syncNavigationState(provider, webView)
            true
        } else {
            false
        }
    }

    fun scrollToTop(provider: AiProvider) {
        runOnMain {
            webViews[provider]?.scrollTo(0, 0)
        }
    }

    fun scrollToBottom(provider: AiProvider) {
        evaluateJs(
            provider = provider,
            script = "window.scrollTo({ top: document.body.scrollHeight, behavior: 'smooth' });",
            allowOnAuth = false
        )
    }

    fun setDesktopMode(provider: AiProvider, enabled: Boolean, reload: Boolean = true) {
        runOnMain {
            desktopModes[provider] = enabled
            val webView = webViews[provider]
            if (webView != null) {
                applyUserAgentAndViewport(webView, provider, enabled)
                if (reload) webView.reload()
            }
            updateState(provider) { it.copy(isDesktopMode = enabled) }
        }
    }

    fun toggleDesktopMode(provider: AiProvider, reload: Boolean = true): Boolean {
        val next = !(desktopModes[provider] ?: false)
        setDesktopMode(provider, next, reload)
        return next
    }

    fun setTextZoom(provider: AiProvider, percent: Int) {
        val safePercent = percent.coerceIn(50, 200)
        runOnMain {
            textZooms[provider] = safePercent
            webViews[provider]?.settings?.textZoom = safePercent
            updateState(provider) { it.copy(textZoomPercent = safePercent) }
        }
    }

    // -------------------------------------------------------------------------
    // Dosya seçici köprüsü (FileBridge / Activity Result)
    // -------------------------------------------------------------------------

    fun deliverFileChooserResult(provider: AiProvider, uris: Array<Uri>?) {
        runOnMain {
            val callback = pendingFileCallbacks.remove(provider)
            if (callback != null) {
                runCatching { callback.onReceiveValue(uris) }
            }
            updateState(provider) { it.copy(hasPendingFileChooser = false) }
        }
    }

    fun deliverFileChooserUri(provider: AiProvider, uri: Uri?) {
        deliverFileChooserResult(provider, uri?.let { arrayOf(it) })
    }

    fun cancelFileChooser(provider: AiProvider) {
        deliverFileChooserResult(provider, null)
    }

    fun cancelAllFileChoosers() {
        AiProvider.values().forEach { cancelFileChooser(it) }
    }

    // -------------------------------------------------------------------------
    // JavaScript enjeksiyonu ve yanıt okuma
    // -------------------------------------------------------------------------

    fun injectPrompt(
        provider: AiProvider,
        text: String,
        autoSend: Boolean = false,
        append: Boolean = false,
        onResult: ((JsInjectionResult) -> Unit)? = null
    ) {
        if (text.isEmpty()) {
            onResult?.invoke(JsInjectionResult(ok = false, message = "Enjekte edilecek metin boş."))
            return
        }
        val script = buildInjectPromptScript(provider, text, autoSend, append)
        evaluateJs(provider, script, allowOnAuth = false) { raw ->
            val result = parseJsInjectionResult(raw)
            if (result.ok) {
                updateState(provider) { it.copy(lastInjectedAt = System.currentTimeMillis()) }
            }
            onResult?.invoke(result)
        }
    }

    fun clickSendButton(
        provider: AiProvider,
        onResult: ((JsInjectionResult) -> Unit)? = null
    ) {
        evaluateJs(provider, buildClickSendScript(provider), allowOnAuth = false) { raw ->
            onResult?.invoke(parseJsInjectionResult(raw))
        }
    }

    fun focusPromptInput(
        provider: AiProvider,
        onResult: ((JsInjectionResult) -> Unit)? = null
    ) {
        evaluateJs(provider, buildFocusPromptScript(provider), allowOnAuth = false) { raw ->
            onResult?.invoke(parseJsInjectionResult(raw))
        }
    }

    fun readPromptDraft(provider: AiProvider, onResult: (String) -> Unit) {
        evaluateJs(provider, buildReadPromptDraftScript(provider), allowOnAuth = false) { raw ->
            onResult(unwrapJsString(raw).orEmpty())
        }
    }

    fun triggerFileUploadInput(
        provider: AiProvider,
        onResult: ((JsInjectionResult) -> Unit)? = null
    ) {
        evaluateJs(provider, buildTriggerFileInputScript(provider), allowOnAuth = false) { raw ->
            onResult?.invoke(parseJsInjectionResult(raw))
        }
    }

    fun extractLastAssistantResponse(
        provider: AiProvider,
        onResult: (ExtractedMessage) -> Unit
    ) {
        evaluateJs(provider, buildExtractLastResponseScript(provider), allowOnAuth = false) { raw ->
            onResult(parseExtractedMessage(raw))
        }
    }

    fun extractCodeBlocks(
        provider: AiProvider,
        onResult: (List<String>) -> Unit
    ) {
        evaluateJs(provider, buildExtractCodeBlocksScript(provider), allowOnAuth = false) { raw ->
            val unwrapped = unwrapJsString(raw)
            if (unwrapped.isNullOrBlank()) {
                onResult(emptyList())
                return@evaluateJs
            }
            val blocks = runCatching {
                val arr = JSONArray(unwrapped)
                List(arr.length()) { index -> arr.optString(index, "") }
                    .filter { it.isNotBlank() }
            }.getOrDefault(emptyList())
            onResult(blocks)
        }
    }

    fun extractSelectedText(provider: AiProvider, onResult: (String) -> Unit) {
        evaluateJs(provider, buildExtractSelectionScript(), allowOnAuth = false) { raw ->
            onResult(unwrapJsString(raw).orEmpty())
        }
    }

    fun evaluateJs(
        provider: AiProvider,
        script: String,
        allowOnAuth: Boolean = false,
        onResult: ((String?) -> Unit)? = null
    ) {
        runOnMain {
            if (isDisposed) {
                onResult?.invoke(null)
                return@runOnMain
            }
            val webView = webViews[provider]
            if (webView == null) {
                onResult?.invoke(null)
                return@runOnMain
            }
            val currentUrl = webView.url ?: getState(provider).currentUrl
            if (!allowOnAuth && isAuthPageUrl(provider, currentUrl)) {
                val blockedJson = JSONObject()
                    .put("ok", false)
                    .put("message", "Oturum açma sayfasında JS enjeksiyonu güvenlik nedeniyle duraklatıldı.")
                    .toString()
                onResult?.invoke(blockedJson)
                return@runOnMain
            }
            webView.evaluateJavascript(script) { value ->
                onResult?.invoke(value)
            }
        }
    }

    // -------------------------------------------------------------------------
    // Yaşam döngüsü ve oturum yönetimi
    // -------------------------------------------------------------------------

    fun onTabSelected(provider: AiProvider) {
        runOnMain {
            val webView = webViews[provider] ?: return@runOnMain
            webView.onResume()
            webView.resumeTimers()
            syncNavigationState(provider, webView)
            flushCookies()
        }
    }

    fun onHostResume() {
        runOnMain {
            webViews.values.forEach { webView ->
                webView.onResume()
                webView.resumeTimers()
            }
        }
    }

    fun onHostPause() {
        runOnMain {
            flushCookies()
            webViews.values.forEach { webView ->
                webView.onPause()
                webView.pauseTimers()
            }
        }
    }

    fun flushCookies() {
        runCatching { CookieManager.getInstance().flush() }
    }

    fun clearCache(includeDiskFiles: Boolean = true) {
        runOnMain {
            webViews.values.firstOrNull()?.clearCache(includeDiskFiles)
        }
    }

    fun resetProvider(provider: AiProvider) {
        runOnMain {
            cancelFileChooser(provider)
            closeAllPopups(provider)
            val webView = webViews[provider] ?: return@runOnMain
            webView.stopLoading()
            webView.clearHistory()
            webView.clearFormData()
            webView.loadUrl(provider.homeUrl)
            updateState(provider) {
                it.copy(
                    currentUrl = provider.homeUrl,
                    lastError = null,
                    isLoading = true,
                    progress = 0
                )
            }
        }
    }

    fun clearAllSessions(reloadHomes: Boolean = true) {
        runOnMain {
            cancelAllFileChoosers()
            AiProvider.values().forEach { closeAllPopups(it) }
            runCatching {
                CookieManager.getInstance().removeAllCookies {
                    runCatching { CookieManager.getInstance().flush() }
                }
            }
            runCatching { WebStorage.getInstance().deleteAllData() }
            webViews.values.firstOrNull()?.clearCache(true)
            webViews.forEach { (provider, webView) ->
                webView.clearHistory()
                webView.clearFormData()
                if (reloadHomes) {
                    webView.loadUrl(provider.homeUrl)
                }
            }
        }
    }

    fun destroyProvider(provider: AiProvider) {
        runOnMain {
            cancelFileChooser(provider)
            closeAllPopups(provider)
            val webView = webViews.remove(provider) ?: return@runOnMain
            defaultUserAgents.remove(provider)
            teardownWebView(webView)
            updateState(provider) {
                WebViewTabState(
                    provider = provider,
                    isDesktopMode = desktopModes[provider] ?: false,
                    textZoomPercent = textZooms[provider] ?: 100
                )
            }
        }
    }

    fun destroyAll() {
        runOnMain {
            isDisposed = true
            flushCookies()
            cancelAllFileChoosers()
            AiProvider.values().forEach { provider ->
                closeAllPopups(provider)
                webViews.remove(provider)?.let { teardownWebView(it) }
            }
            defaultUserAgents.clear()
        }
    }

    // -------------------------------------------------------------------------
    // WebView kurulumu
    // -------------------------------------------------------------------------

    @SuppressLint("SetJavaScriptEnabled", "AddJavascriptInterface")
    private fun createConfiguredWebView(context: Context, provider: AiProvider): WebView {
        val webView = WebView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(WEBVIEW_BG_COLOR)
            setLayerType(View.LAYER_TYPE_HARDWARE, null)
            isFocusable = true
            isFocusableInTouchMode = true
            isLongClickable = true
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
            scrollBarStyle = View.SCROLLBARS_INSIDE_OVERLAY
        }

        val settings = webView.settings
        configureCommonSettings(settings)
        defaultUserAgents[provider] = settings.userAgentString.orEmpty()
        applyUserAgentAndViewport(webView, provider, desktopModes[provider] ?: false)
        settings.textZoom = textZooms[provider] ?: 100

        configureCookies(webView)

        webView.addJavascriptInterface(NativeJsBridge(provider, webView), JS_BRIDGE_NAME)
        webView.setDownloadListener { url, userAgent, contentDisposition, mimeType, contentLength ->
            if (!url.isNullOrBlank()) {
                callbacks.onDownloadRequested(
                    FileDownloadRequest(
                        provider = provider,
                        url = url,
                        userAgent = userAgent.orEmpty(),
                        contentDisposition = contentDisposition.orEmpty(),
                        mimeType = mimeType.orEmpty(),
                        contentLength = contentLength
                    )
                )
            }
        }

        webView.webViewClient = createMainWebViewClient(provider)
        webView.webChromeClient = createMainWebChromeClient(provider)
        return webView
    }

    @SuppressLint("SetJavaScriptEnabled")
    @Suppress("DEPRECATION")
    private fun configureCommonSettings(settings: WebSettings) {
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.databaseEnabled = true
        settings.javaScriptCanOpenWindowsAutomatically = true
        settings.setSupportMultipleWindows(true)
        settings.allowContentAccess = true
        settings.allowFileAccess = false
        settings.allowFileAccessFromFileURLs = false
        settings.allowUniversalAccessFromFileURLs = false
        settings.loadsImagesAutomatically = true
        settings.mediaPlaybackRequiresUserGesture = false
        settings.cacheMode = WebSettings.LOAD_DEFAULT
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        settings.setSupportZoom(true)
        settings.builtInZoomControls = true
        settings.displayZoomControls = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            settings.safeBrowsingEnabled = true
        }
    }

    private fun applyUserAgentAndViewport(
        webView: WebView,
        provider: AiProvider,
        desktopMode: Boolean
    ) {
        val rawUa = defaultUserAgents[provider].orEmpty().ifBlank {
            webView.settings.userAgentString.orEmpty()
        }
        val mobileUa = AiProviderConfig.sanitizeUserAgent(rawUa)
        webView.settings.userAgentString = if (desktopMode) {
            buildDesktopUserAgent(mobileUa)
        } else {
            mobileUa
        }
        webView.settings.useWideViewPort = desktopMode
        webView.settings.loadWithOverviewMode = desktopMode
    }

    private fun configureCookies(webView: WebView) {
        runCatching {
            val cookieManager = CookieManager.getInstance()
            cookieManager.setAcceptCookie(true)
            cookieManager.setAcceptThirdPartyCookies(webView, true)
        }
    }

    private fun createMainWebViewClient(provider: AiProvider): WebViewClient {
        return object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                val uri = request?.url ?: return false
                return handleNavigation(provider, view, uri)
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
                val activeUrl = url ?: return
                val previousAuth = getState(provider).isAuthPage
                val nowAuth = isAuthPageUrl(provider, activeUrl)
                updateState(provider) {
                    it.copy(
                        currentUrl = activeUrl,
                        isLoading = true,
                        progress = 10,
                        isAuthPage = nowAuth,
                        lastError = null,
                        canGoBack = view?.canGoBack() ?: it.canGoBack,
                        canGoForward = view?.canGoForward() ?: it.canGoForward
                    )
                }
                if (previousAuth != nowAuth) {
                    callbacks.onAuthStateChanged(provider, nowAuth, activeUrl)
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                val activeUrl = url ?: view?.url ?: getState(provider).currentUrl
                val previousAuth = getState(provider).isAuthPage
                val nowAuth = isAuthPageUrl(provider, activeUrl)
                updateState(provider) {
                    it.copy(
                        currentUrl = activeUrl,
                        pageTitle = view?.title?.takeIf { title -> title.isNotBlank() } ?: it.pageTitle,
                        isLoading = false,
                        progress = 100,
                        isAuthPage = nowAuth,
                        canGoBack = view?.canGoBack() ?: it.canGoBack,
                        canGoForward = view?.canGoForward() ?: it.canGoForward
                    )
                }
                if (previousAuth != nowAuth) {
                    callbacks.onAuthStateChanged(provider, nowAuth, activeUrl)
                }
                flushCookies()
            }

            override fun doUpdateVisitedHistory(
                view: WebView?,
                url: String?,
                isReload: Boolean
            ) {
                super.doUpdateVisitedHistory(view, url, isReload)
                val activeUrl = url ?: view?.url ?: return
                val previousAuth = getState(provider).isAuthPage
                val nowAuth = isAuthPageUrl(provider, activeUrl)
                updateState(provider) {
                    it.copy(
                        currentUrl = activeUrl,
                        isAuthPage = nowAuth,
                        canGoBack = view?.canGoBack() ?: it.canGoBack,
                        canGoForward = view?.canGoForward() ?: it.canGoForward
                    )
                }
                if (previousAuth != nowAuth) {
                    callbacks.onAuthStateChanged(provider, nowAuth, activeUrl)
                }
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?
            ) {
                super.onReceivedError(view, request, error)
                if (request?.isForMainFrame != true) return
                val message = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && error != null) {
                    "Sayfa yüklenemedi (${error.errorCode}): ${error.description}"
                } else {
                    "Sayfa yüklenirken bağlantı hatası oluştu."
                }
                updateState(provider) {
                    it.copy(
                        isLoading = false,
                        lastError = message,
                        canGoBack = view?.canGoBack() ?: it.canGoBack,
                        canGoForward = view?.canGoForward() ?: it.canGoForward
                    )
                }
            }

            override fun onReceivedSslError(
                view: WebView?,
                handler: SslErrorHandler?,
                error: SslError?
            ) {
                handler?.cancel()
                updateState(provider) {
                    it.copy(
                        isLoading = false,
                        lastError = "Güvenlik sertifikası (SSL) doğrulanamadı."
                    )
                }
            }

            override fun onRenderProcessGone(
                view: WebView?,
                detail: RenderProcessGoneDetail?
            ): Boolean {
                val crashed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    detail?.didCrash() == true
                } else {
                    false
                }
                val message = if (crashed) {
                    "WebView işlemi çöktü, sekme yenilenmeye hazır."
                } else {
                    "Bellek yetersizliği nedeniyle WebView işlemi sonlandırıldı."
                }
                destroyProvider(provider)
                updateState(provider) { it.copy(isLoading = false, lastError = message) }
                return true
            }
        }
    }

    private fun createMainWebChromeClient(provider: AiProvider): WebChromeClient {
        return object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                super.onProgressChanged(view, newProgress)
                updateState(provider) {
                    it.copy(
                        progress = newProgress.coerceIn(0, 100),
                        isLoading = newProgress in 1..99,
                        canGoBack = view?.canGoBack() ?: it.canGoBack,
                        canGoForward = view?.canGoForward() ?: it.canGoForward
                    )
                }
            }

            override fun onReceivedTitle(view: WebView?, title: String?) {
                super.onReceivedTitle(view, title)
                val clean = title?.trim().orEmpty()
                if (clean.isNotBlank()) {
                    updateState(provider) { it.copy(pageTitle = clean) }
                }
            }

            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback: ValueCallback<Array<Uri>>?,
                fileChooserParams: FileChooserParams?
            ): Boolean {
                val callback = filePathCallback ?: return false
                // Önceki askıda kalmış callback iptal edilmezse <input type="file"> kilitlenir.
                pendingFileCallbacks.remove(provider)?.let { stale ->
                    runCatching { stale.onReceiveValue(null) }
                }
                pendingFileCallbacks[provider] = callback
                updateState(provider) { it.copy(hasPendingFileChooser = true) }

                val handled = callbacks.onFileChooserRequested(provider, fileChooserParams, callback)
                if (!handled) {
                    pendingFileCallbacks.remove(provider)
                    runCatching { callback.onReceiveValue(null) }
                    updateState(provider) { it.copy(hasPendingFileChooser = false) }
                }
                return handled
            }

            override fun onPermissionRequest(request: PermissionRequest?) {
                if (request == null) return
                val handled = callbacks.onPermissionRequested(provider, request)
                if (!handled) {
                    runCatching { request.deny() }
                }
            }

            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message?
            ): Boolean {
                val parent = view ?: return false
                val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                return handlePopupWindow(provider, parent, transport, resultMsg)
            }

            override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                if (consoleMessage != null) {
                    callbacks.onConsoleMessage(
                        provider = provider,
                        level = consoleMessage.messageLevel()?.name.orEmpty(),
                        message = consoleMessage.message().orEmpty(),
                        sourceId = consoleMessage.sourceId().orEmpty(),
                        lineNumber = consoleMessage.lineNumber()
                    )
                }
                return super.onConsoleMessage(consoleMessage)
            }
        }
    }

    // -------------------------------------------------------------------------
    // OAuth / Popup pencere yönetimi
    // -------------------------------------------------------------------------

    @SuppressLint("SetJavaScriptEnabled")
    private fun handlePopupWindow(
        provider: AiProvider,
        parent: WebView,
        transport: WebView.WebViewTransport,
        resultMsg: Message
    ): Boolean {
        val popupWebView = WebView(parent.context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(WEBVIEW_BG_COLOR)
        }
        configureCommonSettings(popupWebView.settings)
        popupWebView.settings.userAgentString = parent.settings.userAgentString
        configureCookies(popupWebView)

        val handle = PopupHandle(popupWebView)
        var cleaned = false
        val closePopup: () -> Unit = {
            if (!cleaned) {
                cleaned = true
                handle.dialog?.let { dialog ->
                    runCatching {
                        if (dialog.isShowing) dialog.dismiss()
                    }
                }
                activePopups[provider]?.remove(handle)
                if (handle.hostedExternally) {
                    callbacks.onPopupClosed(provider, popupWebView)
                }
                flushCookies()
                teardownWebView(popupWebView)
            }
        }
        handle.closeAction = closePopup

        popupWebView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                val uri = request?.url ?: return false
                val target = uri.toString()
                if (handle.fallbackToParent) {
                    if (isAllowedNavigation(provider, target)) {
                        parent.loadUrl(target)
                    } else {
                        callbacks.onExternalUrlRequested(provider, target)
                    }
                    closePopup()
                    return true
                }
                return handleNavigation(provider, view, uri)
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
                val target = url ?: return
                if (handle.fallbackToParent && target != "about:blank") {
                    if (isAllowedNavigation(provider, target)) {
                        parent.loadUrl(target)
                    } else {
                        callbacks.onExternalUrlRequested(provider, target)
                    }
                    closePopup()
                }
            }

            override fun onReceivedSslError(
                view: WebView?,
                handler: SslErrorHandler?,
                error: SslError?
            ) {
                handler?.cancel()
                closePopup()
            }
        }

        popupWebView.webChromeClient = object : WebChromeClient() {
            override fun onCloseWindow(window: WebView?) {
                closePopup()
            }

            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback: ValueCallback<Array<Uri>>?,
                fileChooserParams: FileChooserParams?
            ): Boolean {
                val callback = filePathCallback ?: return false
                pendingFileCallbacks.remove(provider)?.let { stale ->
                    runCatching { stale.onReceiveValue(null) }
                }
                pendingFileCallbacks[provider] = callback
                val handled = callbacks.onFileChooserRequested(provider, fileChooserParams, callback)
                if (!handled) {
                    pendingFileCallbacks.remove(provider)
                    runCatching { callback.onReceiveValue(null) }
                }
                return handled
            }
        }

        val list = activePopups.getOrPut(provider) { mutableListOf() }
        list.add(handle)

        val hostedByUi = callbacks.onPopupRequested(provider, popupWebView)
        if (hostedByUi) {
            handle.hostedExternally = true
        } else {
            val activity = findActivity(parent.context)
            if (activity != null && !activity.isFinishing && !activity.isDestroyed) {
                val dialog = createPopupDialog(activity, provider, popupWebView, closePopup)
                handle.dialog = dialog
                runCatching { dialog.show() }.onFailure {
                    handle.fallbackToParent = true
                }
            } else {
                handle.fallbackToParent = true
            }
        }

        transport.webView = popupWebView
        resultMsg.sendToTarget()
        return true
    }

    private fun createPopupDialog(
        activity: Activity,
        provider: AiProvider,
        popupWebView: WebView,
        onClose: () -> Unit
    ): Dialog {
        return Dialog(activity).apply {
            requestWindowFeature(Window.FEATURE_NO_TITLE)
            window?.setBackgroundDrawable(ColorDrawable(WEBVIEW_BG_COLOR))

            val root = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(WEBVIEW_BG_COLOR)
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            }

            val topBar = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundColor(POPUP_BAR_COLOR)
                setPadding(dp(activity, 14), dp(activity, 8), dp(activity, 8), dp(activity, 8))
            }

            val title = TextView(activity).apply {
                text = "${provider.displayName} — Oturum / Pencere"
                setTextColor(POPUP_TEXT_COLOR)
                textSize = 14f
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }

            val closeButton = Button(activity).apply {
                text = "Kapat"
                isAllCaps = false
                setTextColor(POPUP_TEXT_COLOR)
                setBackgroundColor(POPUP_BUTTON_COLOR)
                setOnClickListener { onClose() }
            }

            topBar.addView(title)
            topBar.addView(closeButton)
            root.addView(
                topBar,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            )
            root.addView(
                popupWebView,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    0,
                    1f
                )
            )

            setContentView(root)
            setOnDismissListener { onClose() }
            window?.setLayout(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
    }

    private fun closeAllPopups(provider: AiProvider) {
        val list = activePopups.remove(provider) ?: return
        list.toList().forEach { it.closeAction?.invoke() }
    }

    // -------------------------------------------------------------------------
    // Yönlendirme ve alan adı kontrolleri
    // -------------------------------------------------------------------------

    private fun handleNavigation(provider: AiProvider, view: WebView?, uri: Uri): Boolean {
        val url = uri.toString()
        val scheme = uri.scheme?.lowercase(Locale.ROOT).orEmpty()

        when (scheme) {
            "about", "blob", "data" -> return false
            "javascript", "file" -> return true
            "intent" -> {
                val fallback = runCatching {
                    Intent.parseUri(url, Intent.URI_INTENT_SCHEME)
                        .getStringExtra("browser_fallback_url")
                }.getOrNull()
                if (!fallback.isNullOrBlank() && isAllowedNavigation(provider, fallback)) {
                    view?.loadUrl(fallback)
                } else {
                    callbacks.onExternalUrlRequested(provider, url)
                }
                return true
            }
            "http", "https" -> {
                return if (isAllowedNavigation(provider, url)) {
                    false
                } else {
                    callbacks.onExternalUrlRequested(provider, url)
                    true
                }
            }
            else -> {
                callbacks.onExternalUrlRequested(provider, url)
                return true
            }
        }
    }

    private fun isAllowedNavigation(provider: AiProvider, url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        if (provider.isAllowedHost(url)) return true
        val host = extractHost(url) ?: return false
        return GOOGLE_AUTH_HOST_REGEX.matches(host)
    }

    private fun isAuthPageUrl(provider: AiProvider, url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        if (provider.isAuthUrl(url)) return true
        val host = extractHost(url) ?: return false
        return GOOGLE_AUTH_HOST_REGEX.matches(host)
    }

    private fun extractHost(url: String): String? {
        return runCatching {
            URI(url.trim()).host?.lowercase(Locale.ROOT)?.removePrefix("www.")
        }.getOrNull()
    }

    // -------------------------------------------------------------------------
    // JS betik üreticileri (AiProviders.kt seçicilerini kullanır)
    // -------------------------------------------------------------------------

    private fun buildInjectPromptScript(
        provider: AiProvider,
        text: String,
        autoSend: Boolean,
        append: Boolean
    ): String {
        val promptSelectors = provider.promptSelectorsJsArray()
        val sendSelectors = provider.sendButtonSelectorsJsArray()
        val quotedText = quoteForJs(text)
        return """
            (function() {
                var promptSelectors = $promptSelectors;
                var sendSelectors = $sendSelectors;
                var incoming = $quotedText;
                var autoSend = $autoSend;
                var append = $append;

                function isVisible(el) {
                    if (!el) return false;
                    var rects = el.getClientRects ? el.getClientRects() : [];
                    if (rects.length === 0) return false;
                    var style = window.getComputedStyle(el);
                    if (style && (style.visibility === 'hidden' || style.display === 'none')) return false;
                    return !el.disabled && el.getAttribute('aria-disabled') !== 'true';
                }

                function findVisible(selectors) {
                    for (var i = 0; i < selectors.length; i++) {
                        var sel = selectors[i];
                        try {
                            var nodes = document.querySelectorAll(sel);
                            for (var j = 0; j < nodes.length; j++) {
                                if (isVisible(nodes[j])) {
                                    return { el: nodes[j], sel: sel };
                                }
                            }
                        } catch (e) {}
                    }
                    return null;
                }

                function scheduleSend() {
                    var tries = 0;
                    var maxTries = 8;
                    function attempt() {
                        tries++;
                        var target = findVisible(sendSelectors);
                        if (target && target.el) {
                            target.el.click();
                            if (window.$JS_BRIDGE_NAME && window.$JS_BRIDGE_NAME.postEvent) {
                                window.$JS_BRIDGE_NAME.postEvent('auto_send', JSON.stringify({ ok: true, selector: target.sel }));
                            }
                            return;
                        }
                        if (tries < maxTries) {
                            setTimeout(attempt, 140);
                        } else if (window.$JS_BRIDGE_NAME && window.$JS_BRIDGE_NAME.postEvent) {
                            window.$JS_BRIDGE_NAME.postEvent('auto_send', JSON.stringify({ ok: false, message: 'Gönder butonu aktif olmadı.' }));
                        }
                    }
                    setTimeout(attempt, 180);
                }

                var found = findVisible(promptSelectors);
                if (!found) {
                    return JSON.stringify({ ok: false, message: 'Giriş kutusu bulunamadı.' });
                }

                var el = found.el;
                try { el.scrollIntoView({ block: 'center', behavior: 'instant' }); } catch (e) {}
                el.focus();

                var tag = (el.tagName || '').toLowerCase();
                var method = 'unknown';

                if (tag === 'textarea' || tag === 'input') {
                    var prev = el.value || '';
                    var next = append ? (prev.length > 0 ? prev + '\n' + incoming : incoming) : incoming;
                    var proto = tag === 'textarea' ? window.HTMLTextAreaElement.prototype : window.HTMLInputElement.prototype;
                    var descriptor = Object.getOwnPropertyDescriptor(proto, 'value');
                    if (descriptor && descriptor.set) {
                        descriptor.set.call(el, next);
                    } else {
                        el.value = next;
                    }
                    el.dispatchEvent(new Event('input', { bubbles: true, composed: true }));
                    el.dispatchEvent(new Event('change', { bubbles: true }));
                    method = 'nativeValueSetter';
                } else {
                    var beforeText = (el.innerText || el.textContent || '');
                    var sel = window.getSelection();
                    var range = document.createRange();
                    range.selectNodeContents(el);
                    if (append) {
                        range.collapse(false);
                    }
                    if (sel) {
                        sel.removeAllRanges();
                        sel.addRange(range);
                    }
                    var textToInsert = (append && beforeText.trim().length > 0) ? ('\n' + incoming) : incoming;
                    var inserted = false;
                    try {
                        inserted = document.execCommand('insertText', false, textToInsert);
                        method = 'execCommand';
                    } catch (e) {
                        inserted = false;
                    }
                    var afterText = (el.innerText || el.textContent || '');
                    var looksInserted = append ? (afterText.length > beforeText.length) : (afterText.trim().length > 0);
                    if (!inserted || !looksInserted) {
                        try {
                            var dt = new DataTransfer();
                            dt.setData('text/plain', textToInsert);
                            var pasteEvt = new ClipboardEvent('paste', {
                                bubbles: true,
                                cancelable: true,
                                clipboardData: dt
                            });
                            el.dispatchEvent(pasteEvt);
                            method = 'pasteEvent';
                        } catch (e) {}
                        afterText = (el.innerText || el.textContent || '');
                        looksInserted = append ? (afterText.length > beforeText.length) : (afterText.trim().length > 0);
                    }
                    if (!looksInserted) {
                        if (append) {
                            el.appendChild(document.createTextNode(textToInsert));
                        } else {
                            el.textContent = textToInsert;
                        }
                        try {
                            el.dispatchEvent(new InputEvent('input', {
                                bubbles: true,
                                composed: true,
                                inputType: 'insertText',
                                data: textToInsert
                            }));
                        } catch (e) {
                            el.dispatchEvent(new Event('input', { bubbles: true }));
                        }
                        method = 'textContentFallback';
                    }
                }

                if (autoSend) {
                    scheduleSend();
                }

                return JSON.stringify({
                    ok: true,
                    method: method,
                    selector: found.sel,
                    sendScheduled: autoSend,
                    message: 'Metin enjekte edildi.'
                });
            })();
        """.trimIndent()
    }

    private fun buildClickSendScript(provider: AiProvider): String {
        val sendSelectors = provider.sendButtonSelectorsJsArray()
        return """
            (function() {
                var selectors = $sendSelectors;
                for (var i = 0; i < selectors.length; i++) {
                    var sel = selectors[i];
                    try {
                        var nodes = document.querySelectorAll(sel);
                        for (var j = 0; j < nodes.length; j++) {
                            var el = nodes[j];
                            var rects = el.getClientRects ? el.getClientRects() : [];
                            if (rects.length > 0 && !el.disabled && el.getAttribute('aria-disabled') !== 'true') {
                                el.click();
                                return JSON.stringify({ ok: true, method: 'click', selector: sel, message: 'Gönderildi.' });
                            }
                        }
                    } catch (e) {}
                }
                return JSON.stringify({ ok: false, message: 'Aktif gönder butonu bulunamadı.' });
            })();
        """.trimIndent()
    }

    private fun buildFocusPromptScript(provider: AiProvider): String {
        val promptSelectors = provider.promptSelectorsJsArray()
        return """
            (function() {
                var selectors = $promptSelectors;
                for (var i = 0; i < selectors.length; i++) {
                    var sel = selectors[i];
                    try {
                        var nodes = document.querySelectorAll(sel);
                        for (var j = 0; j < nodes.length; j++) {
                            var el = nodes[j];
                            var rects = el.getClientRects ? el.getClientRects() : [];
                            if (rects.length > 0) {
                                el.focus();
                                return JSON.stringify({ ok: true, method: 'focus', selector: sel, message: 'Odaklandı.' });
                            }
                        }
                    } catch (e) {}
                }
                return JSON.stringify({ ok: false, message: 'Odaklanacak giriş kutusu bulunamadı.' });
            })();
        """.trimIndent()
    }

    private fun buildReadPromptDraftScript(provider: AiProvider): String {
        val promptSelectors = provider.promptSelectorsJsArray()
        return """
            (function() {
                var selectors = $promptSelectors;
                for (var i = 0; i < selectors.length; i++) {
                    try {
                        var nodes = document.querySelectorAll(selectors[i]);
                        for (var j = 0; j < nodes.length; j++) {
                            var el = nodes[j];
                            var rects = el.getClientRects ? el.getClientRects() : [];
                            if (rects.length > 0) {
                                var tag = (el.tagName || '').toLowerCase();
                                return (tag === 'textarea' || tag === 'input') ? (el.value || '') : (el.innerText || el.textContent || '');
                            }
                        }
                    } catch (e) {}
                }
                return '';
            })();
        """.trimIndent()
    }

    private fun buildTriggerFileInputScript(provider: AiProvider): String {
        val fileSelectors = provider.fileInputSelectorsJsArray()
        return """
            (function() {
                var selectors = $fileSelectors;
                for (var i = 0; i < selectors.length; i++) {
                    var sel = selectors[i];
                    try {
                        var nodes = document.querySelectorAll(sel);
                        if (nodes.length > 0) {
                            var input = nodes[nodes.length - 1];
                            input.click();
                            return JSON.stringify({ ok: true, method: 'click', selector: sel, message: 'Dosya seçici tetiklendi.' });
                        }
                    } catch (e) {}
                }
                return JSON.stringify({ ok: false, message: 'Sayfada dosya giriş alanı bulunamadı.' });
            })();
        """.trimIndent()
    }

    private fun buildExtractLastResponseScript(provider: AiProvider): String {
        val providerId = quoteForJs(provider.id)
        return """
            (function() {
                var providerId = $providerId;
                var selectorMap = {
                    chatgpt: ['[data-message-author-role="assistant"]', 'article[data-testid^="conversation-turn-"]'],
                    claude: ['[data-testid="assistant-message"]', '.font-claude-response', '.font-claude-message'],
                    gemini: ['model-response', 'message-content', '.model-response-text']
                };
                var selectors = selectorMap[providerId] || ['main article', 'main'];
                var target = null;
                var matchedSel = '';
                for (var i = 0; i < selectors.length; i++) {
                    try {
                        var nodes = document.querySelectorAll(selectors[i]);
                        if (nodes.length > 0) {
                            target = nodes[nodes.length - 1];
                            matchedSel = selectors[i];
                            break;
                        }
                    } catch (e) {}
                }
                if (!target) {
                    return JSON.stringify({ ok: false, message: 'Asistan yanıtı bulunamadı.' });
                }
                var blocks = [];
                var pres = target.querySelectorAll('pre code, pre');
                for (var k = 0; k < pres.length; k++) {
                    var node = pres[k];
                    if (node.tagName.toLowerCase() === 'pre' && node.querySelector('code')) continue;
                    var code = (node.innerText || node.textContent || '').trim();
                    if (code.length > 0) blocks.push(code);
                }
                var text = (target.innerText || target.textContent || '').trim();
                return JSON.stringify({
                    ok: text.length > 0 || blocks.length > 0,
                    text: text,
                    codeBlocks: blocks,
                    selector: matchedSel,
                    message: ''
                });
            })();
        """.trimIndent()
    }

    private fun buildExtractCodeBlocksScript(provider: AiProvider): String {
        val providerId = quoteForJs(provider.id)
        return """
            (function() {
                var providerId = $providerId;
                var selectorMap = {
                    chatgpt: ['[data-message-author-role="assistant"]'],
                    claude: ['[data-testid="assistant-message"]', '.font-claude-response', '.font-claude-message'],
                    gemini: ['model-response', 'message-content', '.model-response-text']
                };
                var selectors = selectorMap[providerId] || [];
                var root = document;
                for (var i = 0; i < selectors.length; i++) {
                    try {
                        var nodes = document.querySelectorAll(selectors[i]);
                        if (nodes.length > 0) {
                            root = nodes[nodes.length - 1];
                            break;
                        }
                    } catch (e) {}
                }
                var result = [];
                var pres = root.querySelectorAll('pre code, pre');
                for (var k = 0; k < pres.length; k++) {
                    var node = pres[k];
                    if (node.tagName.toLowerCase() === 'pre' && node.querySelector('code')) continue;
                    var code = (node.innerText || node.textContent || '').trim();
                    if (code.length > 0) result.push(code);
                }
                return JSON.stringify(result);
            })();
        """.trimIndent()
    }

    private fun buildExtractSelectionScript(): String {
        return "(function() { try { return (window.getSelection() || '').toString(); } catch (e) { return ''; } })();"
    }

    // -------------------------------------------------------------------------
    // Yerel JS köprüsü (sadece izin verilen ve oturum dışı sayfalarda aktif)
    // -------------------------------------------------------------------------

    private inner class NativeJsBridge(
        private val provider: AiProvider,
        private val webView: WebView
    ) {
        @JavascriptInterface
        fun getProviderId(): String = provider.id

        @JavascriptInterface
        fun postEvent(event: String?, payload: String?) {
            val safeEvent = event?.trim().orEmpty()
            val safePayload = payload.orEmpty()
            if (safeEvent.isBlank() || safePayload.length > MAX_JS_EVENT_PAYLOAD_CHARS) return
            runOnMain {
                if (isDisposed) return@runOnMain
                val currentUrl = webView.url ?: return@runOnMain
                if (!provider.isAllowedHost(currentUrl) || isAuthPageUrl(provider, currentUrl)) {
                    return@runOnMain
                }
                callbacks.onJsEvent(provider, safeEvent, safePayload)
            }
        }
    }

    private class PopupHandle(
        val webView: WebView,
        var dialog: Dialog? = null,
        var hostedExternally: Boolean = false,
        var fallbackToParent: Boolean = false,
        var closeAction: (() -> Unit)? = null
    )

    // -------------------------------------------------------------------------
    // Yardımcı metotlar
    // -------------------------------------------------------------------------

    private fun syncNavigationState(provider: AiProvider, webView: WebView) {
        updateState(provider) {
            it.copy(
                currentUrl = webView.url ?: it.currentUrl,
                canGoBack = webView.canGoBack(),
                canGoForward = webView.canGoForward()
            )
        }
    }

    private fun updateState(
        provider: AiProvider,
        transform: (WebViewTabState) -> WebViewTabState
    ) {
        val current = getState(provider)
        val updated = transform(current)
        states[provider] = updated
        if (updated != current) {
            runOnMain { callbacks.onStateChanged(updated) }
        }
    }

    private fun teardownWebView(webView: WebView) {
        runCatching {
            (webView.parent as? ViewGroup)?.removeView(webView)
            webView.stopLoading()
            webView.removeJavascriptInterface(JS_BRIDGE_NAME)
            webView.setDownloadListener(null)
            webView.webChromeClient = WebChromeClient()
            webView.webViewClient = WebViewClient()
            webView.loadUrl("about:blank")
            webView.clearHistory()
            webView.destroy()
        }
    }

    private fun parseJsInjectionResult(raw: String?): JsInjectionResult {
        val jsonText = unwrapJsString(raw) ?: return JsInjectionResult(
            ok = false,
            message = "JavaScript sonucu alınamadı."
        )
        return runCatching {
            val obj = JSONObject(jsonText)
            JsInjectionResult(
                ok = obj.optBoolean("ok", false),
                method = obj.optString("method", ""),
                selector = obj.optString("selector", ""),
                message = obj.optString("message", ""),
                sendScheduled = obj.optBoolean("sendScheduled", false)
            )
        }.getOrElse {
            JsInjectionResult(ok = false, message = "Yanıt ayrıştırılamadı: ${it.message}")
        }
    }

    private fun parseExtractedMessage(raw: String?): ExtractedMessage {
        val jsonText = unwrapJsString(raw) ?: return ExtractedMessage(
            ok = false,
            message = "Sayfadan yanıt okunamadı."
        )
        return runCatching {
            val obj = JSONObject(jsonText)
            val blocksArr = obj.optJSONArray("codeBlocks")
            val blocks = if (blocksArr != null) {
                List(blocksArr.length()) { index -> blocksArr.optString(index, "") }
                    .filter { it.isNotBlank() }
            } else {
                emptyList()
            }
            ExtractedMessage(
                ok = obj.optBoolean("ok", false),
                text = obj.optString("text", ""),
                codeBlocks = blocks,
                selector = obj.optString("selector", ""),
                message = obj.optString("message", "")
            )
        }.getOrElse {
            ExtractedMessage(ok = false, message = "Yanıt ayrıştırılamadı: ${it.message}")
        }
    }

    private fun unwrapJsString(raw: String?): String? {
        if (raw.isNullOrBlank() || raw == "null") return null
        return runCatching {
            if (raw.startsWith("\"") && raw.endsWith("\"")) {
                JSONArray("[$raw]").getString(0)
            } else {
                raw
            }
        }.getOrDefault(raw)
    }

    private fun quoteForJs(text: String): String {
        return JSONObject.quote(text)
            .replace("\u2028", "\\u2028")
            .replace("\u2029", "\\u2029")
            .replace("</", "<\\/")
    }

    private fun buildDesktopUserAgent(sanitizedMobileUa: String): String {
        val chromeVersion = CHROME_VERSION_REGEX.find(sanitizedMobileUa)?.groupValues?.getOrNull(1)
        return if (!chromeVersion.isNullOrBlank()) {
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$chromeVersion Safari/537.36"
        } else {
            sanitizedMobileUa
                .replace(MOBILE_TOKEN_REGEX, "")
                .replace(ANDROID_TOKEN_REGEX, "X11; Linux x86_64")
                .replace(MULTI_SPACE_REGEX, " ")
                .trim()
        }
    }

    private fun findActivity(context: Context): Activity? {
        var current: Context? = context
        while (current is ContextWrapper) {
            if (current is Activity) return current
            current = current.baseContext
        }
        return null
    }

    private fun dp(context: Context, value: Int): Int {
        return (value * context.resources.displayMetrics.density).toInt()
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    companion object {
        const val JS_BRIDGE_NAME = "AiDroidNative"

        private const val MAX_JS_EVENT_PAYLOAD_CHARS = 512 * 1024
        private val WEBVIEW_BG_COLOR = Color.parseColor("#0B0F14")
        private val POPUP_BAR_COLOR = Color.parseColor("#131922")
        private val POPUP_BUTTON_COLOR = Color.parseColor("#253041")
        private val POPUP_TEXT_COLOR = Color.parseColor("#E8EDF5")

        private val GOOGLE_AUTH_HOST_REGEX =
            Regex("""^(?:accounts|consent|myaccount|ogs)\.google(?:\.[a-z]{2,3}){1,2}$""")
        private val CHROME_VERSION_REGEX = Regex("""Chrome/(\d+(?:\.\d+)*)""")
        private val MOBILE_TOKEN_REGEX = Regex("""\bMobile\b""")
        private val ANDROID_TOKEN_REGEX = Regex("""Android[^;)]*""")
        private val MULTI_SPACE_REGEX = Regex("""\s{2,}""")

        fun setDebugMode(enabled: Boolean) {
            runCatching { WebView.setWebContentsDebuggingEnabled(enabled) }
        }
    }
}
