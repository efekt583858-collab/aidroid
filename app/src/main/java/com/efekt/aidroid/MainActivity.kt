package com.efekt.aidroid

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

private class MainPrefs(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("aidroid_prefs", Context.MODE_PRIVATE)

    var isTurkish: Boolean
        get() = prefs.getBoolean("is_turkish", Locale.getDefault().language == "tr")
        set(value) = prefs.edit().putBoolean("is_turkish", value).apply()

    var lastProviderId: String
        get() = prefs.getString("last_provider", AiProvider.DEFAULT.id) ?: AiProvider.DEFAULT.id
        set(value) = prefs.edit().putString("last_provider", value).apply()

    var workspaceTreeUri: String?
        get() = prefs.getString("workspace_tree_uri", null)
        set(value) = prefs.edit().putString("workspace_tree_uri", value).apply()

    var workspaceRootDocId: String?
        get() = prefs.getString("workspace_root_doc_id", null)
        set(value) = prefs.edit().putString("workspace_root_doc_id", value).apply()

    fun isDesktopMode(providerId: String): Boolean =
        prefs.getBoolean("desktop_ua_$providerId", false)

    fun setDesktopMode(providerId: String, enabled: Boolean) {
        prefs.edit().putBoolean("desktop_ua_$providerId", enabled).apply()
    }
}

class MainActivity : ComponentActivity() {

    private lateinit var prefs: MainPrefs
    private val mainHandler = Handler(Looper.getMainLooper())
    private var fileChooserCallbackProvider: AiProvider? = null
    private var webViewBridgeRef: WebViewBridge? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        CookieManager.getInstance().setAcceptCookie(true)
        WebViewBridge.setDebugMode(true)
        prefs = MainPrefs(this)

        setContent {
            val colors = darkColorScheme(
                primary = Color(0xFF6366F1),
                onPrimary = Color.White,
                background = AiDroidPalette.Background,
                surface = AiDroidPalette.Surface,
                onBackground = AiDroidPalette.TextPrimary,
                onSurface = AiDroidPalette.TextPrimary
            )

            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView)?.apply {
                    isAppearanceLightStatusBars = false
                    isAppearanceLightNavigationBars = false
                }
            }

            MaterialTheme(colorScheme = colors) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = AiDroidPalette.Background
                ) {
                    val providers = remember {
                        AiProvider.values().map { p ->
                            AiDroidProviderItem(
                                id = p.id,
                                displayName = p.displayName,
                                shortLabel = p.shortLabel,
                                homeUrl = p.homeUrl,
                                accentColorHex = when (p) {
                                    AiProvider.CHATGPT -> "#10A37F"
                                    AiProvider.CLAUDE -> "#D97757"
                                    AiProvider.GEMINI -> "#4285F4"
                                }
                            )
                        }
                    }

                    var activeProviderId by remember { mutableStateOf(prefs.lastProviderId) }
                    var isTurkish by remember { mutableStateOf(prefs.isTurkish) }
                    var isToolbarCollapsed by remember { mutableStateOf(false) }
                    var isExtractingCode by remember { mutableStateOf(false) }

                    var workspaceTreeUri by remember {
                        mutableStateOf(
                            prefs.workspaceTreeUri?.let { runCatching { Uri.parse(it) }.getOrNull() }
                        )
                    }
                    var workspaceRootDocId by remember { mutableStateOf(prefs.workspaceRootDocId) }

                    val extractedBlocks = remember { mutableStateListOf<AiDroidCodeBlock>() }
                    val consoleLogs = remember { mutableStateListOf<AiDroidLogEntry>() }

                    val tabStatesMap = remember {
                        mutableStateMapOf<String, WebViewTabState>().apply {
                            AiProvider.values().forEach { p ->
                                put(
                                    p.id,
                                    WebViewTabState(
                                        provider = p,
                                        isDesktopMode = prefs.isDesktopMode(p.id)
                                    )
                                )
                            }
                        }
                    }

                    fun appendLog(level: AiDroidLogLevel, source: String, message: String) {
                        val ts = SimpleDateFormat("HH:mm:ss", Locale.ROOT).format(Date())
                        mainHandler.post {
                            consoleLogs.add(
                                AiDroidLogEntry(
                                    id = UUID.randomUUID().toString(),
                                    timestamp = ts,
                                    level = level,
                                    source = source,
                                    message = message
                                )
                            )
                            if (consoleLogs.size > 200) {
                                consoleLogs.removeAt(0)
                            }
                        }
                    }

                    fun showToast(msg: String) {
                        mainHandler.post {
                            Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
                        }
                    }

                    val fileChooserLauncher = rememberLauncherForActivityResult(
                        contract = ActivityResultContracts.StartActivityForResult()
                    ) { result ->
                        val provider = fileChooserCallbackProvider
                        fileChooserCallbackProvider = null
                        if (provider != null) {
                            val uris = FileBridge.parseFileChooserResult(result.resultCode, result.data)
                            webViewBridgeRef?.deliverFileChooserResult(provider, uris)
                        }
                    }

                    val bridge = remember {
                        WebViewBridge(
                            callbacks = object : WebViewBridgeCallbacks {
                                override fun onStateChanged(state: WebViewTabState) {
                                    tabStatesMap[state.provider.id] = state
                                }

                                override fun onFileChooserRequested(
                                    provider: AiProvider,
                                    params: WebChromeClient.FileChooserParams?,
                                    callback: ValueCallback<Array<Uri>>
                                ): Boolean {
                                    fileChooserCallbackProvider = provider
                                    return try {
                                        val intent = FileBridge.buildFileChooserIntent(
                                            params = params,
                                            chooserTitle = if (isTurkish) "Dosya Seç" else "Select File"
                                        )
                                        fileChooserLauncher.launch(intent)
                                        true
                                    } catch (e: Exception) {
                                        fileChooserCallbackProvider = null
                                        appendLog(
                                            AiDroidLogLevel.ERROR,
                                            provider.id,
                                            "FileChooser error: ${e.message}"
                                        )
                                        false
                                    }
                                }

                                override fun onExternalUrlRequested(provider: AiProvider, url: String) {
                                    runCatching {
                                        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                    }.onFailure {
                                        appendLog(
                                            AiDroidLogLevel.WARN,
                                            provider.id,
                                            "Cannot open URL: $url"
                                        )
                                    }
                                }

                                override fun onDownloadRequested(request: FileDownloadRequest) {
                                    appendLog(
                                        AiDroidLogLevel.INFO,
                                        request.provider.id,
                                        "Download requested: ${request.url.take(80)}"
                                    )
                                    runCatching {
                                        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(request.url)))
                                    }
                                }

                                override fun onPermissionRequested(
                                    provider: AiProvider,
                                    request: PermissionRequest
                                ): Boolean = false

                                override fun onAuthStateChanged(
                                    provider: AiProvider,
                                    isAuthPage: Boolean,
                                    url: String
                                ) {
                                    if (isAuthPage) {
                                        appendLog(
                                            AiDroidLogLevel.INFO,
                                            provider.id,
                                            "OAuth page opened: ${url.take(60)}"
                                        )
                                    }
                                }

                                override fun onJsEvent(
                                    provider: AiProvider,
                                    event: String,
                                    payload: String
                                ) {
                                    appendLog(AiDroidLogLevel.JS, provider.id, "$event: $payload")
                                }

                                override fun onConsoleMessage(
                                    provider: AiProvider,
                                    level: String,
                                    message: String,
                                    sourceId: String,
                                    lineNumber: Int
                                ) {
                                    val mapped = when (level.uppercase(Locale.ROOT)) {
                                        "ERROR" -> AiDroidLogLevel.ERROR
                                        "WARNING" -> AiDroidLogLevel.WARN
                                        else -> AiDroidLogLevel.INFO
                                    }
                                    if (mapped == AiDroidLogLevel.ERROR || mapped == AiDroidLogLevel.WARN) {
                                        appendLog(mapped, provider.id, "$message [L$lineNumber]")
                                    }
                                }
                            }
                        ).also { webViewBridgeRef = it }
                    }

                    DisposableEffect(Unit) {
                        onDispose {
                            bridge.destroyAll()
                            webViewBridgeRef = null
                        }
                    }

                    val activeProvider = AiProvider.fromId(activeProviderId)

                    val tabs = providers.map { pItem ->
                        val st = tabStatesMap[pItem.id]
                        AiDroidTabItem(
                            id = pItem.id,
                            providerId = pItem.id,
                            title = st?.pageTitle ?: pItem.displayName,
                            url = st?.currentUrl ?: pItem.homeUrl,
                            isLoading = st?.isLoading == true,
                            progress = (st?.progress ?: 0) / 100f,
                            canGoBack = st?.canGoBack == true,
                            canGoForward = st?.canGoForward == true,
                            desktopMode = st?.isDesktopMode == true,
                            lastError = st?.lastError
                        )
                    }

                    LaunchedEffect(activeProviderId) {
                        bridge.onTabSelected(activeProvider)
                        val savedDesktop = prefs.isDesktopMode(activeProvider.id)
                        if (bridge.getState(activeProvider).isDesktopMode != savedDesktop) {
                            bridge.setDesktopMode(activeProvider, savedDesktop, reload = false)
                        }
                    }

                    val screenState = AiDroidScreenState(
                        providers = providers,
                        activeProviderId = activeProvider.id,
                        tabs = tabs,
                        activeTabId = activeProvider.id,
                        extractedBlocks = extractedBlocks.toList(),
                        isExtractingCode = isExtractingCode,
                        consoleLogs = consoleLogs.toList(),
                        workspaceTreeUri = workspaceTreeUri,
                        workspaceRootDocId = workspaceRootDocId,
                        isTurkish = isTurkish,
                        isToolbarCollapsed = isToolbarCollapsed,
                        bridgeConnected = true
                    )

                    val callbacks = AiDroidScreenCallbacks(
                        onSelectProvider = { id ->
                            activeProviderId = id
                            prefs.lastProviderId = id
                        },
                        onSelectTab = { id ->
                            activeProviderId = id
                            prefs.lastProviderId = id
                        },
                        onNewTab = { id ->
                            activeProviderId = id
                            prefs.lastProviderId = id
                            bridge.goHome(AiProvider.fromId(id))
                        },
                        onCloseTab = { id ->
                            bridge.resetProvider(AiProvider.fromId(id))
                        },
                        onGoBack = { bridge.goBack(activeProvider) },
                        onGoForward = { bridge.goForward(activeProvider) },
                        onReload = { bridge.reload(activeProvider) },
                        onGoHome = { bridge.goHome(activeProvider) },
                        onNavigateUrl = { url -> bridge.navigate(activeProvider, url) },
                        onToggleDesktopMode = { enabled ->
                            prefs.setDesktopMode(activeProvider.id, enabled)
                            bridge.setDesktopMode(activeProvider, enabled, reload = true)
                            appendLog(
                                AiDroidLogLevel.INFO,
                                activeProvider.id,
                                "Desktop UA = $enabled"
                            )
                        },
                        onInjectPrompt = { prompt, autoSend ->
                            bridge.injectPrompt(activeProvider, prompt, autoSend = autoSend) { res ->
                                appendLog(
                                    if (res.ok) AiDroidLogLevel.JS else AiDroidLogLevel.WARN,
                                    activeProvider.id,
                                    "Inject: ${res.message} (${res.method})"
                                )
                                if (!res.ok) {
                                    FileBridge.copyToClipboard(
                                        this@MainActivity,
                                        "aidroid_fallback",
                                        prompt
                                    )
                                    showToast(
                                        if (isTurkish) "Giriş kutusu bulunamadı, panoya kopyalandı."
                                        else "Input not found, copied to clipboard."
                                    )
                                }
                            }
                        },
                        onRequestExtractCodeBlocks = {
                            isExtractingCode = true
                            bridge.extractCodeBlocks(activeProvider) { blocks ->
                                isExtractingCode = false
                                extractedBlocks.clear()
                                blocks.forEachIndexed { idx, code ->
                                    extractedBlocks.add(
                                        AiDroidCodeBlock.fromRaw(
                                            index = idx,
                                            language = "",
                                            code = code
                                        )
                                    )
                                }
                                appendLog(
                                    AiDroidLogLevel.INFO,
                                    activeProvider.id,
                                    "Extracted ${blocks.size} code block(s)"
                                )
                            }
                        },
                        onTestJsBridge = {
                            bridge.readPromptDraft(activeProvider) { draft ->
                                appendLog(
                                    AiDroidLogLevel.JS,
                                    activeProvider.id,
                                    "Bridge OK · draft=${draft.length} chars"
                                )
                            }
                        },
                        onClearConsoleLogs = { consoleLogs.clear() },
                        onWorkspaceConnected = { treeUri, rootDocId ->
                            workspaceTreeUri = treeUri
                            workspaceRootDocId = rootDocId
                            prefs.workspaceTreeUri = treeUri.toString()
                            prefs.workspaceRootDocId = rootDocId
                            appendLog(AiDroidLogLevel.INFO, "workspace", "Connected: $rootDocId")
                        },
                        onWorkspaceDisconnected = {
                            workspaceTreeUri = null
                            workspaceRootDocId = null
                            prefs.workspaceTreeUri = null
                            prefs.workspaceRootDocId = null
                            appendLog(AiDroidLogLevel.INFO, "workspace", "Disconnected")
                        },
                        onToggleLanguage = { tr ->
                            isTurkish = tr
                            prefs.isTurkish = tr
                        },
                        onToggleToolbarCollapsed = { collapsed ->
                            isToolbarCollapsed = collapsed
                        },
                        onOpenExternalBrowser = { url ->
                            runCatching {
                                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            }
                        }
                    )

                    AiDroidScreen(
                        state = screenState,
                        callbacks = callbacks,
                        webViewContent = { providerItem, _ ->
                            val targetProvider = AiProvider.fromId(providerItem?.id)
                            AndroidView(
                                modifier = Modifier.fillMaxSize(),
                                factory = { ctx ->
                                    bridge.getOrCreateWebView(ctx, targetProvider)
                                },
                                update = { _ ->
                                    bridge.getOrCreateWebView(this@MainActivity, targetProvider)
                                }
                            )
                        }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        webViewBridgeRef?.onHostResume()
    }

    override fun onPause() {
        super.onPause()
        webViewBridgeRef?.onHostPause()
    }

    override fun onDestroy() {
        webViewBridgeRef?.destroyAll()
        webViewBridgeRef = null
        super.onDestroy()
    }
}
