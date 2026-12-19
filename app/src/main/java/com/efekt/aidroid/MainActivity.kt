package com.efekt.aidroid

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.view.View
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.view.WindowCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ============================================================================
// 1. MODELS & PROVIDERS
// (Later splittable into AiProviders.kt)
// ============================================================================

private enum class AiProvider(
    val id: String,
    val title: String,
    val homeUrl: String,
    val hostMatch: String,
    val inputSelectors: List<String>,
    val codeSelectors: List<String>
) {
    CHATGPT(
        id = "chatgpt",
        title = "ChatGPT",
        homeUrl = "https://chatgpt.com",
        hostMatch = "chatgpt.com",
        inputSelectors = listOf(
            "#prompt-textarea",
            "div.ProseMirror[contenteditable=\"true\"]",
            "textarea[data-id]",
            "textarea"
        ),
        codeSelectors = listOf(
            "pre code",
            "[data-testid*=\"code\"] code",
            ".cm-content",
            "pre"
        )
    ),
    CLAUDE(
        id = "claude",
        title = "Claude",
        homeUrl = "https://claude.ai",
        hostMatch = "claude.ai",
        inputSelectors = listOf(
            "div.ProseMirror[contenteditable=\"true\"]",
            "div[contenteditable=\"true\"][enterkeyhint=\"enter\"]",
            "div[contenteditable=\"true\"]",
            "textarea"
        ),
        codeSelectors = listOf(
            "pre code",
            ".code-block__code",
            "[data-testid=\"code-block\"] code",
            ".cm-content",
            "pre"
        )
    ),
    GEMINI(
        id = "gemini",
        title = "Gemini",
        homeUrl = "https://gemini.google.com",
        hostMatch = "gemini.google.com",
        inputSelectors = listOf(
            "rich-textarea .ql-editor[contenteditable=\"true\"]",
            ".ql-editor[contenteditable=\"true\"]",
            "div[contenteditable=\"true\"][role=\"textbox\"]",
            "div[contenteditable=\"true\"]",
            "textarea"
        ),
        codeSelectors = listOf(
            "code-block code",
            ".formatted-code-block-internal-container code",
            "pre code",
            "code-block",
            "pre"
        )
    )
}

private enum class ThemeMode(val key: String) {
    SYSTEM("system"),
    DARK("dark"),
    LIGHT("light");

    companion object {
        fun fromKey(key: String?): ThemeMode = values().firstOrNull { it.key == key } ?: DARK
    }
}

private data class CodeBlockItem(
    val index: Int,
    val lang: String,
    val code: String,
    val isSelection: Boolean = false
)

private data class WorkspaceEntry(
    val documentId: String,
    val name: String,
    val mimeType: String,
    val sizeBytes: Long,
    val isDirectory: Boolean
)

private data class DiagnosticLogEntry(
    val time: String,
    val providerId: String,
    val level: String,
    val message: String
)

private data class ProviderRuntimeState(
    val currentUrl: String = "",
    val pageTitle: String = "",
    val progress: Int = 0,
    val isLoading: Boolean = false,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val hasError: Boolean = false,
    val lastError: String = ""
)

private data class ExtractionResult(
    val url: String,
    val title: String,
    val selection: String,
    val blocks: List<CodeBlockItem>,
    val error: String? = null
)

private data class SaveRequest(
    val suggestedName: String,
    val content: String
)

// ============================================================================
// 2. LOCALIZATION (TR / EN — independent from res/values to prevent missing key errors)
// ============================================================================

private data class AppStrings(
    val isTurkish: Boolean,
    val copyBtn: String,
    val attachBtn: String,
    val filesBtn: String,
    val toolsBtn: String,
    val back: String,
    val forward: String,
    val reload: String,
    val home: String,
    val close: String,
    val cancel: String,
    val save: String,
    val copy: String,
    val sendToChat: String,
    val overwriteTitle: String,
    val overwriteBody: String,
    val overwriteConfirm: String,
    val noCodeFound: String,
    val selectionCopied: (Int) -> String,
    val codeCopied: (Int, String) -> String,
    val codeBlocksTitle: String,
    val codeBlocksSubtitle: String,
    val exportFile: String,
    val saveToWorkspace: String,
    val fileSelectedCount: (Int) -> String,
    val fileCancelled: String,
    val filePickerFailed: String,
    val fileEmptyOrBinary: String,
    val fileInjectedOk: (String, Int) -> String,
    val fileInjectedFallbackClip: String,
    val fileReadError: (String) -> String,
    val fileSavedOk: (String) -> String,
    val fileSaveError: (String) -> String,
    val workspaceTitle: String,
    val workspacePickFolder: String,
    val workspaceChangeFolder: String,
    val workspaceNoFolder: String,
    val workspaceUpDir: String,
    val workspaceShowIgnored: String,
    val workspaceSendTree: String,
    val workspaceSendSelected: (Int) -> String,
    val workspaceNewFile: String,
    val workspaceEmptyDir: String,
    val workspaceTooManyChars: (Int) -> String,
    val workspaceNoSelectableText: String,
    val saveCodeTitle: String,
    val saveCodeFileNameLabel: String,
    val saveCodeDirHint: (String) -> String,
    val saveCodeNoWorkspaceHint: String,
    val toolsTitle: String,
    val toolsJsTest: String,
    val toolsCodeList: String,
    val toolsLogs: String,
    val toolsCustomJs: String,
    val toolsDesktopMode: (String) -> String,
    val toolsMultiWindow: String,
    val toolsMultiWindowDesc: String,
    val toolsClearSiteCache: (String) -> String,
    val toolsResetSiteStorage: (String) -> String,
    val toolsLanguage: String,
    val toolsTheme: String,
    val themeSystem: String,
    val themeDark: String,
    val themeLight: String,
    val logTitle: String,
    val logCopyAll: String,
    val logClear: String,
    val logCopied: String,
    val logEmpty: String,
    val customJsTitle: String,
    val customJsHint: String,
    val customJsRun: String,
    val customJsOutput: String,
    val popupTitle: String,
    val cacheCleared: (String) -> String,
    val storageReset: (String) -> String,
    val blankPageWarning: (String) -> String,
    val sslBlocked: String,
    val renderCrashRecovered: String,
    val truncatedNotice: (Int) -> String
) {
    companion object {
        fun forLang(langCode: String): AppStrings = if (langCode == "tr") tr() else en()

        private fun tr() = AppStrings(
            isTurkish = true,
            copyBtn = "Kopyala",
            attachBtn = "Ekle",
            filesBtn = "Proje",
            toolsBtn = "Araç",
            back = "Geri",
            forward = "İleri",
            reload = "Yenile",
            home = "Ana",
            close = "Kapat",
            cancel = "İptal",
            save = "Kaydet",
            copy = "Kopyala",
            sendToChat = "Sohbete Ekle",
            overwriteTitle = "Dosya Zaten Var",
            overwriteBody = "Bu klasörde aynı isimli dosya bulunuyor. Üzerine yazılsın mı?",
            overwriteConfirm = "Üzerine Yaz",
            noCodeFound = "Bu sayfada kod bloğu bulunamadı. Metni seçip tekrar deneyebilirsin.",
            selectionCopied = { n -> "Seçili metin kopyalandı ($n karakter)" },
            codeCopied = { n, lang ->
                val tag = if (lang.isNotBlank()) " [$lang]" else ""
                "Son kod kopyalandı$tag ($n karakter)"
            },
            codeBlocksTitle = "Algılanan Kod Blokları",
            codeBlocksSubtitle = "İstediğin bloğu kopyala veya doğrudan proje klasörüne kaydet.",
            exportFile = "Farklı Kaydet",
            saveToWorkspace = "Projeye Yaz",
            fileSelectedCount = { n -> "$n dosya yüklendi" },
            fileCancelled = "Dosya seçimi iptal edildi",
            filePickerFailed = "Dosya seçici açılamadı",
            fileEmptyOrBinary = "Dosya boş ya da metin olarak okunamadı",
            fileInjectedOk = { method, n -> "Sohbete eklendi ($method, $n karakter)" },
            fileInjectedFallbackClip = "Giriş kutusu bulunamadı; içerik panoya kopyalandı, yapıştırabilirsin.",
            fileReadError = { msg -> "Okuma hatası: $msg" },
            fileSavedOk = { name -> "Kaydedildi: $name" },
            fileSaveError = { msg -> "Kaydetme hatası: $msg" },
            workspaceTitle = "Çalışma Alanı (Proje)",
            workspacePickFolder = "Klasör Bağla",
            workspaceChangeFolder = "Klasörü Değiştir",
            workspaceNoFolder = "Henüz bir proje klasörü bağlanmadı. Dosya ağacı göndermek, çoklu dosya bağlamak veya AI kodlarını doğrudan diske yazmak için bir klasör seç.",
            workspaceUpDir = "Üst Klasör",
            workspaceShowIgnored = "Gizli/build klasörlerini göster",
            workspaceSendTree = "Ağacı Gönder",
            workspaceSendSelected = { n -> "Seçiliyi Gönder ($n)" },
            workspaceNewFile = "Yeni Dosya",
            workspaceEmptyDir = "Bu klasör boş.",
            workspaceTooManyChars = { max -> "Toplam içerik $max karakter sınırında kırpıldı." },
            workspaceNoSelectableText = "Okunabilir metin dosyası seçilmedi.",
            saveCodeTitle = "Kodu Dosyaya Kaydet",
            saveCodeFileNameLabel = "Dosya adı (ör. MainActivity.kt)",
            saveCodeDirHint = { path -> "Hedef klasör: $path" },
            saveCodeNoWorkspaceHint = "Klasör bağlı değil; Farklı Kaydet ile konum seçebilirsin.",
            toolsTitle = "aidroid Araçları",
            toolsJsTest = "JS Köprü Testi",
            toolsCodeList = "Kod Bloklarını Listele",
            toolsLogs = "Tanı ve Hata Kayıtları",
            toolsCustomJs = "Özel JS Çalıştır",
            toolsDesktopMode = { name -> "$name Masaüstü Görünüm (UA)" },
            toolsMultiWindow = "OAuth Pop-up Penceresi",
            toolsMultiWindowDesc = "Giriş pencerelerini uygulama içi üst pencerede aç (Claude/Google için önerilir)",
            toolsClearSiteCache = { name -> "$name Önbelleğini Temizle" },
            toolsResetSiteStorage = { name -> "$name Site Depolamasını Sıfırla" },
            toolsLanguage = "Dil: Türkçe / English",
            toolsTheme = "Tema",
            themeSystem = "Sistem",
            themeDark = "Koyu",
            themeLight = "Açık",
            logTitle = "Tanı & Konsol Logları",
            logCopyAll = "Tümünü Kopyala",
            logClear = "Temizle",
            logCopied = "Loglar panoya kopyalandı",
            logEmpty = "Henüz kayıt yok.",
            customJsTitle = "Özel JavaScript",
            customJsHint = "Sayfada çalıştırılacak JS kodunu yaz",
            customJsRun = "Çalıştır",
            customJsOutput = "Çıktı:",
            popupTitle = "Oturum / Pop-up Penceresi",
            cacheCleared = { name -> "$name önbelleği temizlendi ve yenileniyor" },
            storageReset = { name -> "$name site verileri sıfırlandı (giriş yenilenmeli)" },
            blankPageWarning = { name -> "$name boş sayfa döndürdü (Araç > Tanı Loglarına bak)" },
            sslBlocked = "Güvenli olmayan SSL bağlantısı engellendi",
            renderCrashRecovered = "WebView işlem hatasından kurtarıldı, sayfa yenileniyor",
            truncatedNotice = { max -> "... [kırpıldı: ilk $max karakter]" }
        )

        private fun en() = AppStrings(
            isTurkish = false,
            copyBtn = "Copy",
            attachBtn = "Attach",
            filesBtn = "Files",
            toolsBtn = "Tools",
            back = "Back",
            forward = "Fwd",
            reload = "Reload",
            home = "Home",
            close = "Close",
            cancel = "Cancel",
            save = "Save",
            copy = "Copy",
            sendToChat = "Inject to Chat",
            overwriteTitle = "File Already Exists",
            overwriteBody = "A file with the same name exists in this folder. Overwrite it?",
            overwriteConfirm = "Overwrite",
            noCodeFound = "No code block found on this page. Try selecting text manually.",
            selectionCopied = { n -> "Selection copied ($n chars)" },
            codeCopied = { n, lang ->
                val tag = if (lang.isNotBlank()) " [$lang]" else ""
                "Latest code copied$tag ($n chars)"
            },
            codeBlocksTitle = "Detected Code Blocks",
            codeBlocksSubtitle = "Copy any block or save it directly to your workspace folder.",
            exportFile = "Save As",
            saveToWorkspace = "Write to Workspace",
            fileSelectedCount = { n -> "$n file(s) attached" },
            fileCancelled = "File selection cancelled",
            filePickerFailed = "Could not open file picker",
            fileEmptyOrBinary = "File is empty or not readable as text",
            fileInjectedOk = { method, n -> "Injected ($method, $n chars)" },
            fileInjectedFallbackClip = "Input box not found; copied to clipboard so you can paste it.",
            fileReadError = { msg -> "Read error: $msg" },
            fileSavedOk = { name -> "Saved: $name" },
            fileSaveError = { msg -> "Save error: $msg" },
            workspaceTitle = "Workspace (Project)",
            workspacePickFolder = "Connect Folder",
            workspaceChangeFolder = "Change Folder",
            workspaceNoFolder = "No project folder connected yet. Connect a folder to send file trees, attach multiple files, or write AI code directly to disk.",
            workspaceUpDir = "Up",
            workspaceShowIgnored = "Show hidden/build folders",
            workspaceSendTree = "Send Tree",
            workspaceSendSelected = { n -> "Inject Selected ($n)" },
            workspaceNewFile = "New File",
            workspaceEmptyDir = "This folder is empty.",
            workspaceTooManyChars = { max -> "Combined content trimmed to $max characters." },
            workspaceNoSelectableText = "No readable text files selected.",
            saveCodeTitle = "Save Code to File",
            saveCodeFileNameLabel = "File name (e.g. MainActivity.kt)",
            saveCodeDirHint = { path -> "Target folder: $path" },
            saveCodeNoWorkspaceHint = "No workspace connected; use Save As to pick a location.",
            toolsTitle = "aidroid Tools",
            toolsJsTest = "JS Bridge Test",
            toolsCodeList = "List Code Blocks",
            toolsLogs = "Diagnostics & Logs",
            toolsCustomJs = "Run Custom JS",
            toolsDesktopMode = { name -> "$name Desktop Mode (UA)" },
            toolsMultiWindow = "OAuth Pop-up Window",
            toolsMultiWindowDesc = "Open login pop-ups in an in-app overlay (recommended for Claude/Google)",
            toolsClearSiteCache = { name -> "Clear $name Cache" },
            toolsResetSiteStorage = { name -> "Reset $name Site Storage" },
            toolsLanguage = "Language: English / Türkçe",
            toolsTheme = "Theme",
            themeSystem = "System",
            themeDark = "Dark",
            themeLight = "Light",
            logTitle = "Diagnostics & Console Logs",
            logCopyAll = "Copy All",
            logClear = "Clear",
            logCopied = "Logs copied to clipboard",
            logEmpty = "No log entries yet.",
            customJsTitle = "Custom JavaScript",
            customJsHint = "Write JS code to run on the active page",
            customJsRun = "Run",
            customJsOutput = "Output:",
            popupTitle = "Sign-in / Pop-up Window",
            cacheCleared = { name -> "$name cache cleared, reloading" },
            storageReset = { name -> "$name site storage reset (sign-in required)" },
            blankPageWarning = { name -> "$name returned a blank page (check Tools > Logs)" },
            sslBlocked = "Blocked insecure SSL connection",
            renderCrashRecovered = "Recovered from WebView render crash, reloading",
            truncatedNotice = { max -> "... [truncated: first $max chars]" }
        )
    }
}

// ============================================================================
// 3. PREFERENCES (Persists settings & SAF Workspace URI)
// ============================================================================

private class AidroidPrefs(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("aidroid_prefs", Context.MODE_PRIVATE)

    var languageCode: String
        get() {
            val saved = prefs.getString("lang", null)
            if (saved == "tr" || saved == "en") return saved
            return if (Locale.getDefault().language == "tr") "tr" else "en"
        }
        set(value) = prefs.edit().putString("lang", value).apply()

    var themeMode: ThemeMode
        get() = ThemeMode.fromKey(prefs.getString("theme", ThemeMode.DARK.key))
        set(value) = prefs.edit().putString("theme", value.key).apply()

    var lastProviderId: String
        get() = prefs.getString("last_provider", AiProvider.CHATGPT.id) ?: AiProvider.CHATGPT.id
        set(value) = prefs.edit().putString("last_provider", value).apply()

    var multiWindowOAuth: Boolean
        get() = prefs.getBoolean("multi_window_oauth", true)
        set(value) = prefs.edit().putBoolean("multi_window_oauth", value).apply()

    var workspaceTreeUri: String?
        get() = prefs.getString("workspace_tree_uri", null)
        set(value) = prefs.edit().putString("workspace_tree_uri", value).apply()

    fun isDesktopMode(providerId: String): Boolean =
        prefs.getBoolean("desktop_ua_$providerId", false)

    fun setDesktopMode(providerId: String, enabled: Boolean) {
        prefs.edit().putBoolean("desktop_ua_$providerId", enabled).apply()
    }
}

// ============================================================================
// 4. JAVASCRIPT BRIDGE & SITE SELECTORS
// (Later splittable into JsScripts.kt / AiProviders.kt)
// ============================================================================

private object JsScripts {

    fun decodeJsString(raw: String?): String? {
        if (raw.isNullOrBlank() || raw == "null" || raw == "undefined") return null
        return try {
            JSONArray("[$raw]").getString(0)
        } catch (_: Exception) {
            raw.trim('"')
        }
    }

    private fun jsonArrayOfStrings(list: List<String>): String {
        val arr = JSONArray()
        list.forEach { arr.put(it) }
        return arr.toString()
    }

    // Traverses document + Shadow DOM roots + same-origin iframes safely
    private const val DEEP_QUERY_HELPER = """
        function __queryAllDeep(selectors, root, results, seen) {
            root = root || document;
            results = results || [];
            seen = seen || new Set();
            for (let s = 0; s < selectors.length; s++) {
                let matched = [];
                try { matched = root.querySelectorAll(selectors[s]); } catch (_) {}
                for (let i = 0; i < matched.length; i++) {
                    const el = matched[i];
                    if (!seen.has(el)) {
                        seen.add(el);
                        results.push(el);
                    }
                }
            }
            let all = [];
            try { all = root.querySelectorAll('*'); } catch (_) {}
            for (let i = 0; i < all.length; i++) {
                const el = all[i];
                if (el.shadowRoot) {
                    __queryAllDeep(selectors, el.shadowRoot, results, seen);
                }
                if (el.tagName === 'IFRAME') {
                    try {
                        if (el.contentDocument) {
                            __queryAllDeep(selectors, el.contentDocument, results, seen);
                        }
                    } catch (_) {}
                }
            }
            return results;
        }
    """

    fun buildDiagnosticTestJs(provider: AiProvider): String {
        val inputSels = jsonArrayOfStrings(provider.inputSelectors)
        val codeSels = jsonArrayOfStrings(provider.codeSelectors)
        return """
            (function() {
                try {
                    $DEEP_QUERY_HELPER
                    const inputs = __queryAllDeep($inputSels);
                    const codes = __queryAllDeep($codeSels);
                    const bodyTextLen = document.body ? (document.body.innerText || '').trim().length : 0;
                    const fileInputs = document.querySelectorAll('input[type="file"]').length;
                    return JSON.stringify({
                        ok: true,
                        provider: ${JSONObject.quote(provider.title)},
                        url: location.href,
                        title: document.title || '',
                        readyState: document.readyState,
                        bodyTextLen: bodyTextLen,
                        inputCount: inputs.length,
                        codeNodeCount: codes.length,
                        fileInputCount: fileInputs,
                        cookiePresent: document.cookie && document.cookie.length > 0,
                        ua: navigator.userAgent
                    });
                } catch (e) {
                    return JSON.stringify({ ok: false, error: String(e) });
                }
            })();
        """.trimIndent()
    }

    fun buildExtractCodeJs(provider: AiProvider): String {
        val codeSels = jsonArrayOfStrings(provider.codeSelectors)
        return """
            (function() {
                try {
                    $DEEP_QUERY_HELPER
                    let selection = '';
                    try { selection = (window.getSelection() || '').toString().trim(); } catch (_) {}

                    const nodes = __queryAllDeep($codeSels);
                    const filtered = nodes.filter(function(el) {
                        for (let j = 0; j < nodes.length; j++) {
                            if (nodes[j] !== el && el.contains(nodes[j])) return false;
                        }
                        return true;
                    });

                    const detectLang = function(el) {
                        const sources = [el, el.parentElement, el.parentElement ? el.parentElement.parentElement : null];
                        for (let k = 0; k < sources.length; k++) {
                            const s = sources[k];
                            if (!s) continue;
                            const cls = String(s.className || '');
                            const m = cls.match(/(?:language|lang)-([a-zA-Z0-9_+#-]+)/);
                            if (m && m[1]) return m[1].toLowerCase();
                            const dataLang = s.getAttribute && (s.getAttribute('data-language') || s.getAttribute('data-lang'));
                            if (dataLang) return dataLang.toLowerCase();
                        }
                        const container = el.closest && el.closest('pre, code-block, .code-block, [data-testid*="code"]');
                        if (container) {
                            const header = container.querySelector('.code-block-decoration, .text-xs, span, [class*="header"], [class*="lang"]');
                            if (header) {
                                const h = (header.innerText || header.textContent || '').trim().split(/\s+/)[0] || '';
                                if (/^[a-zA-Z0-9+#_-]{1,16}$/.test(h) && !/^(copy|kopyala|run|code|edit)$/i.test(h)) {
                                    return h.toLowerCase();
                                }
                            }
                        }
                        return '';
                    };

                    const blocks = [];
                    const seenTexts = new Set();
                    for (let i = 0; i < filtered.length; i++) {
                        const el = filtered[i];
                        const text = (el.innerText || el.textContent || '').replace(/\u00a0/g, ' ').trim();
                        if (text.length < 3) continue;
                        if (seenTexts.has(text)) continue;
                        seenTexts.add(text);
                        blocks.push({
                            lang: detectLang(el),
                            code: text
                        });
                    }

                    return JSON.stringify({
                        url: location.href,
                        title: document.title || '',
                        selection: selection,
                        blocks: blocks
                    });
                } catch (e) {
                    return JSON.stringify({
                        url: location.href,
                        title: document.title || '',
                        selection: '',
                        blocks: [],
                        error: String(e)
                    });
                }
            })();
        """.trimIndent()
    }

    fun buildInjectTextJs(provider: AiProvider, payloadText: String): String {
        val inputSels = jsonArrayOfStrings(provider.inputSelectors)
        val quoted = JSONObject.quote(payloadText)
        return """
            (function() {
                try {
                    $DEEP_QUERY_HELPER
                    const payload = $quoted;
                    const candidates = __queryAllDeep($inputSels);
                    const isVisible = function(el) {
                        if (!el) return false;
                        const rect = el.getBoundingClientRect ? el.getBoundingClientRect() : null;
                        if (rect && rect.width > 0 && rect.height > 0) return true;
                        return el.offsetParent !== null;
                    };

                    let target = null;
                    for (let i = 0; i < candidates.length; i++) {
                        const el = candidates[i];
                        if (!isVisible(el)) continue;
                        if (el.disabled || el.readOnly) continue;
                        target = el;
                        break;
                    }
                    if (!target && candidates.length > 0) target = candidates[0];
                    if (!target) return JSON.stringify({ ok: false, method: 'INPUT_NOT_FOUND' });

                    target.focus();

                    if (target.tagName === 'TEXTAREA' || target.tagName === 'INPUT') {
                        const proto = target.tagName === 'TEXTAREA' ? HTMLTextAreaElement.prototype : HTMLInputElement.prototype;
                        const desc = Object.getOwnPropertyDescriptor(proto, 'value');
                        const nextVal = (target.value ? target.value + '\n\n' : '') + payload;
                        if (desc && desc.set) {
                            desc.set.call(target, nextVal);
                        } else {
                            target.value = nextVal;
                        }
                        target.dispatchEvent(new Event('input', { bubbles: true }));
                        target.dispatchEvent(new Event('change', { bubbles: true }));
                        return JSON.stringify({ ok: true, method: 'TEXTAREA', len: payload.length });
                    }

                    // ContentEditable (ProseMirror on ChatGPT/Claude, Quill on Gemini)
                    const beforeLen = (target.innerText || target.textContent || '').length;
                    try {
                        const sel = window.getSelection();
                        const range = document.createRange();
                        range.selectNodeContents(target);
                        range.collapse(false);
                        sel.removeAllRanges();
                        sel.addRange(range);
                    } catch (_) {}

                    const textToInsert = (beforeLen > 0 ? '\n\n' : '') + payload;

                    // Strategy 1: Synthetic paste event (cleanest for ProseMirror/Quill)
                    try {
                        const dt = new DataTransfer();
                        dt.setData('text/plain', textToInsert);
                        const pasteEv = new ClipboardEvent('paste', {
                            clipboardData: dt,
                            bubbles: true,
                            cancelable: true
                        });
                        target.dispatchEvent(pasteEv);
                    } catch (_) {}

                    const afterPasteLen = (target.innerText || target.textContent || '').length;
                    if (afterPasteLen > beforeLen + Math.min(2, payload.length - 1)) {
                        return JSON.stringify({ ok: true, method: 'PASTE_EVENT', len: payload.length });
                    }

                    // Strategy 2: execCommand('insertText')
                    let execOk = false;
                    try {
                        execOk = document.execCommand('insertText', false, textToInsert);
                    } catch (_) {}
                    target.dispatchEvent(new InputEvent('input', { bubbles: true, data: textToInsert, inputType: 'insertText' }));
                    const afterExecLen = (target.innerText || target.textContent || '').length;
                    if (execOk || afterExecLen > beforeLen) {
                        return JSON.stringify({ ok: true, method: 'EXEC_INSERT', len: payload.length });
                    }

                    // Strategy 3: Direct fallback paragraph append
                    const p = document.createElement('p');
                    p.textContent = textToInsert;
                    target.appendChild(p);
                    target.dispatchEvent(new Event('input', { bubbles: true }));
                    return JSON.stringify({ ok: true, method: 'DOM_APPEND', len: payload.length });
                } catch (e) {
                    return JSON.stringify({ ok: false, method: 'JS_ERROR', error: String(e) });
                }
            })();
        """.trimIndent()
    }

    fun buildResetSiteStorageJs(): String = """
        (async function() {
            try { localStorage.clear(); } catch (_) {}
            try { sessionStorage.clear(); } catch (_) {}
            try {
                if (navigator.serviceWorker && navigator.serviceWorker.getRegistrations) {
                    const regs = await navigator.serviceWorker.getRegistrations();
                    for (const r of regs) { await r.unregister(); }
                }
            } catch (_) {}
            try {
                if (window.caches && window.caches.keys) {
                    const keys = await window.caches.keys();
                    for (const k of keys) { await window.caches.delete(k); }
                }
            } catch (_) {}
            return 'RESET_OK';
        })();
    """.trimIndent()

    fun buildBlankCheckJs(): String = """
        (function() {
            try {
                const len = document.body ? (document.body.innerText || '').trim().length : 0;
                const nodes = document.body ? document.body.querySelectorAll('*').length : 0;
                return JSON.stringify({ len: len, nodes: nodes, url: location.href });
            } catch (e) {
                return JSON.stringify({ len: -1, nodes: -1, url: location.href });
            }
        })();
    """.trimIndent()

    fun parseExtractionResult(raw: String?): ExtractionResult {
        val decoded = decodeJsString(raw) ?: return ExtractionResult("", "", "", emptyList(), "NULL_RESPONSE")
        return try {
            val obj = JSONObject(decoded)
            val blocksArr = obj.optJSONArray("blocks") ?: JSONArray()
            val blocks = mutableListOf<CodeBlockItem>()
            for (i in 0 until blocksArr.length()) {
                val item = blocksArr.optJSONObject(i) ?: continue
                val code = item.optString("code", "")
                if (code.isNotBlank()) {
                    blocks.add(
                        CodeBlockItem(
                            index = i,
                            lang = item.optString("lang", ""),
                            code = code
                        )
                    )
                }
            }
            ExtractionResult(
                url = obj.optString("url", ""),
                title = obj.optString("title", ""),
                selection = obj.optString("selection", ""),
                blocks = blocks,
                error = if (obj.has("error")) obj.optString("error") else null
            )
        } catch (e: Exception) {
            ExtractionResult("", "", "", emptyList(), e.message ?: "PARSE_ERROR")
        }
    }

    fun suggestFileName(lang: String, index: Int): String {
        val ext = when (lang.lowercase(Locale.ROOT)) {
            "kotlin", "kt" -> "kt"
            "java" -> "java"
            "python", "py" -> "py"
            "javascript", "js" -> "js"
            "typescript", "ts" -> "ts"
            "tsx" -> "tsx"
            "jsx" -> "jsx"
            "html", "htm" -> "html"
            "css" -> "css"
            "json" -> "json"
            "xml" -> "xml"
            "yaml", "yml" -> "yml"
            "gdscript", "gd" -> "gd"
            "bash", "sh", "shell" -> "sh"
            "sql" -> "sql"
            "markdown", "md" -> "md"
            "c" -> "c"
            "cpp", "c++", "cc" -> "cpp"
            "csharp", "cs", "c#" -> "cs"
            "rust", "rs" -> "rs"
            "go", "golang" -> "go"
            else -> "txt"
        }
        return if (ext == "kt") "Snippet_${index + 1}.kt" else "code_${index + 1}.$ext"
    }

    fun guessMimeFromFileName(fileName: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return when (ext) {
            "kt", "java", "py", "js", "ts", "gd", "c", "cpp", "h", "cs", "rs", "go", "sh", "txt", "md", "gradle", "kts" -> "text/plain"
            "html", "htm" -> "text/html"
            "css" -> "text/css"
            "json" -> "application/json"
            "xml" -> "text/xml"
            "csv" -> "text/csv"
            else -> "text/plain"
        }
    }
}

// ============================================================================
// 5. ANDROID STORAGE, CLIPBOARD & WORKSPACE BRIDGE
// (Later splittable into FileBridge.kt)
// ============================================================================

private object WorkspaceBridge {

    private val IGNORED_DIRS = setOf(
        ".git", "build", ".gradle", "node_modules", ".idea", "__pycache__", ".godot", ".kotlin"
    )

    private val BINARY_EXTENSIONS = setOf(
        "png", "jpg", "jpeg", "webp", "gif", "bmp", "ico", "mp3", "wav", "ogg", "flac",
        "mp4", "mkv", "avi", "zip", "rar", "7z", "tar", "gz", "apk", "aab", "dex",
        "class", "jar", "so", "pdf", "doc", "docx", "xls", "xlsx", "ttf", "otf", "woff", "woff2", "bin"
    )

    const val MAX_SINGLE_FILE_BYTES = 200_000
    const val MAX_PROMPT_INJECT_CHARS = 45_000

    fun copyToClipboard(context: Context, label: String, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    fun getDisplayName(context: Context, uri: Uri): String {
        return try {
            context.contentResolver.query(
                uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "file.txt"
        } catch (_: Exception) {
            uri.lastPathSegment?.substringAfterLast('/') ?: "file.txt"
        }
    }

    fun readTextFromUri(context: Context, uri: Uri, maxBytes: Int = MAX_SINGLE_FILE_BYTES): Pair<String, Boolean> {
        val out = ByteArrayOutputStream()
        var truncated = false
        context.contentResolver.openInputStream(uri)?.use { input ->
            val buffer = ByteArray(4096)
            var total = 0
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                val remaining = maxBytes - total
                if (read > remaining) {
                    out.write(buffer, 0, remaining)
                    truncated = true
                    break
                } else {
                    out.write(buffer, 0, read)
                    total += read
                }
            }
        } ?: throw IllegalStateException("Cannot open stream")
        val bytes = out.toByteArray()
        // Quick binary guard (null byte check in first 2KB)
        val checkLen = minOf(bytes.size, 2048)
        for (i in 0 until checkLen) {
            if (bytes[i] == 0.toByte()) {
                return Pair("", false)
            }
        }
        return Pair(String(bytes, Charsets.UTF_8), truncated)
    }

    fun formatCodeBlockForPrompt(fileName: String, content: String, truncated: Boolean, s: AppStrings): String {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        val notice = if (truncated) "\n${s.truncatedNotice(MAX_SINGLE_FILE_BYTES)}" else ""
        val prefix = if (s.isTurkish) "Dosya" else "File"
        return "$prefix: $fileName\n```$ext\n$content$notice\n```"
    }

    fun isLikelyBinaryName(name: String): Boolean {
        val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return ext in BINARY_EXTENSIONS
    }

    fun listDirectory(
        context: Context,
        treeUri: Uri,
        dirDocId: String,
        includeIgnored: Boolean
    ): List<WorkspaceEntry> {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, dirDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE
        )
        val items = mutableListOf<WorkspaceEntry>()
        try {
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_SIZE)
                while (cursor.moveToNext()) {
                    val docId = cursor.getString(idIdx) ?: continue
                    val name = cursor.getString(nameIdx) ?: continue
                    val mime = cursor.getString(mimeIdx) ?: ""
                    val size = if (cursor.isNull(sizeIdx)) 0L else cursor.getLong(sizeIdx)
                    val isDir = mime == DocumentsContract.Document.MIME_TYPE_DIR
                    if (!includeIgnored && isDir && name in IGNORED_DIRS) continue
                    if (!includeIgnored && name.startsWith(".") && name != ".github") continue
                    items.add(WorkspaceEntry(docId, name, mime, size, isDir))
                }
            }
        } catch (_: Exception) {
            return emptyList()
        }
        return items.sortedWith(compareBy<WorkspaceEntry>({ !it.isDirectory }, { it.name.lowercase(Locale.ROOT) }))
    }

    fun buildDirectoryTree(
        context: Context,
        treeUri: Uri,
        rootDocId: String,
        maxDepth: Int = 4,
        maxEntries: Int = 180
    ): String {
        val sb = StringBuilder()
        var count = 0
        fun walk(docId: String, prefix: String, depth: Int) {
            if (depth > maxDepth || count >= maxEntries) return
            val children = listDirectory(context, treeUri, docId, includeIgnored = false)
            children.forEachIndexed { idx, entry ->
                if (count >= maxEntries) return
                count++
                val isLast = idx == children.lastIndex
                val branch = if (isLast) "└── " else "├── "
                val nextPrefix = prefix + if (isLast) "    " else "│   "
                sb.append(prefix).append(branch).append(entry.name)
                if (entry.isDirectory) sb.append("/")
                sb.append("\n")
                if (entry.isDirectory) {
                    walk(entry.documentId, nextPrefix, depth + 1)
                }
            }
        }
        val rootName = rootDocId.substringAfterLast(':').substringAfterLast('/').ifBlank { "workspace" }
        sb.append(rootName).append("/\n")
        walk(rootDocId, "", 0)
        if (count >= maxEntries) {
            sb.append("... (truncated at ").append(maxEntries).append(" entries)\n")
        }
        return sb.toString()
    }

    fun findChildByName(
        context: Context,
        treeUri: Uri,
        parentDocId: String,
        fileName: String
    ): WorkspaceEntry? {
        return listDirectory(context, treeUri, parentDocId, includeIgnored = true)
            .firstOrNull { !it.isDirectory && it.name == fileName }
    }

    fun writeFileToDirectory(
        context: Context,
        treeUri: Uri,
        parentDocId: String,
        fileName: String,
        content: String,
        overwriteExisting: Boolean
    ): Uri {
        val existing = findChildByName(context, treeUri, parentDocId, fileName)
        val targetUri: Uri = if (existing != null) {
            if (!overwriteExisting) throw IllegalStateException("EXISTS")
            DocumentsContract.buildDocumentUriUsingTree(treeUri, existing.documentId)
        } else {
            val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
            val mime = JsScripts.guessMimeFromFileName(fileName)
            DocumentsContract.createDocument(context.contentResolver, parentUri, mime, fileName)
                ?: throw IllegalStateException("Document creation returned null")
        }

        val stream = try {
            context.contentResolver.openOutputStream(targetUri, "wt")
        } catch (_: Exception) {
            context.contentResolver.openOutputStream(targetUri, "w")
        } ?: throw IllegalStateException("Cannot open output stream")

        stream.use { out ->
            out.write(content.toByteArray(Charsets.UTF_8))
            out.flush()
        }
        return targetUri
    }

    fun writeTextToUri(context: Context, uri: Uri, content: String) {
        val stream = try {
            context.contentResolver.openOutputStream(uri, "wt")
        } catch (_: Exception) {
            context.contentResolver.openOutputStream(uri, "w")
        } ?: throw IllegalStateException("Cannot open output stream")
        stream.use { out ->
            out.write(content.toByteArray(Charsets.UTF_8))
            out.flush()
        }
    }

    fun formatReadableSize(bytes: Long): String = when {
        bytes <= 0L -> ""
        bytes < 1024L -> "${bytes}B"
        bytes < 1024L * 1024L -> "${bytes / 1024L}KB"
        else -> String.format(Locale.ROOT, "%.1fMB", bytes / (1024f * 1024f))
    }

    fun prettyTreePath(docId: String): String {
        val afterColon = docId.substringAfter(':', docId)
        return if (afterColon.isBlank()) "/" else "/$afterColon"
    }
}

// ============================================================================
// 6. WEBVIEW CONFIGURATOR (Cookie/UA/OAuth/FileChooser/Diagnostics)
// (Later splittable into WebViewBridge.kt)
// ============================================================================

private object WebViewConfigurator {

    private var cachedDefaultMobileUa: String? = null

    fun resolveUserAgent(rawDefaultUa: String, desktopMode: Boolean): String {
        if (cachedDefaultMobileUa == null) {
            cachedDefaultMobileUa = rawDefaultUa
                .replace("; wv", "")
                .replace(Regex("Version/\\d+\\.\\d+\\s*"), "")
                .replace(Regex("\\s{2,}"), " ")
                .trim()
        }
        if (!desktopMode) return cachedDefaultMobileUa!!
        val chromeMatch = Regex("Chrome/(\\d+\\.\\d+\\.\\d+\\.\\d+)").find(rawDefaultUa)
        val chromeVer = chromeMatch?.groupValues?.getOrNull(1) ?: "131.0.0.0"
        return "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$chromeVer Safari/537.36"
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun configureSettings(
        webView: WebView,
        desktopMode: Boolean,
        multiWindow: Boolean,
        darkBackground: Boolean
    ) {
        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)
        cookieManager.setAcceptThirdPartyCookies(webView, true)

        webView.setBackgroundColor(
            if (darkBackground) Color.parseColor("#0F1115") else Color.parseColor("#FFFFFF")
        )

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            @Suppress("DEPRECATION")
            databaseEnabled = true
            allowContentAccess = true
            allowFileAccess = false
            @Suppress("DEPRECATION")
            allowFileAccessFromFileURLs = false
            @Suppress("DEPRECATION")
            allowUniversalAccessFromFileURLs = false
            javaScriptCanOpenWindowsAutomatically = true
            setSupportMultipleWindows(multiWindow)
            useWideViewPort = true
            loadWithOverviewMode = true
            builtInZoomControls = false
            displayZoomControls = false
            mediaPlaybackRequiresUserGesture = false
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            cacheMode = WebSettings.LOAD_DEFAULT
            userAgentString = resolveUserAgent(userAgentString, desktopMode)
        }
    }

    fun handleSpecialScheme(context: Context, view: WebView?, url: String, onLog: (String, String) -> Unit): Boolean {
        if (url.startsWith("http://") || url.startsWith("https://") || url.startsWith("about:blank")) {
            return false
        }
        if (url.startsWith("intent://")) {
            return try {
                val intent = Intent.parseUri(url, Intent.URI_INTENT_SCHEME)
                val fallback = intent.getStringExtra("browser_fallback_url")
                try {
                    context.startActivity(intent)
                } catch (_: Exception) {
                    if (!fallback.isNullOrBlank()) {
                        view?.loadUrl(fallback)
                    } else {
                        onLog("WARN", "No app found for intent URL")
                    }
                }
                true
            } catch (e: Exception) {
                onLog("WARN", "Intent parse skipped: ${e.message}")
                true
            }
        }
        return try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            true
        } catch (_: Exception) {
            onLog("WARN", "Unsupported scheme ignored: ${url.take(40)}")
            true
        }
    }
}

// ============================================================================
// 7. MAIN ACTIVITY & JETPACK COMPOSE UI
// (Later splittable into MainActivity.kt + AiDroidScreen.kt)
// ============================================================================

class MainActivity : ComponentActivity() {

    private var filePathCallback: ValueCallback<Array<Uri>>? = null
    private val webViews = mutableMapOf<String, WebView>()
    private var popupWebViewRef: WebView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        CookieManager.getInstance().setAcceptCookie(true)
        WebView.setWebContentsDebuggingEnabled(true)

        val prefs = AidroidPrefs(this)

        setContent {
            var languageCode by remember { mutableStateOf(prefs.languageCode) }
            var themeMode by remember { mutableStateOf(prefs.themeMode) }
            val strings = remember(languageCode) { AppStrings.forLang(languageCode) }
            val systemDark = isSystemInDarkTheme()
            val useDark = when (themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
            }

            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView)?.apply {
                    isAppearanceLightStatusBars = !useDark
                    isAppearanceLightNavigationBars = !useDark
                }
            }

            val colors = if (useDark) {
                darkColorScheme(
                    primary = ComposeColor(0xFF7C9CFF),
                    onPrimary = ComposeColor(0xFF0A1020),
                    secondary = ComposeColor(0xFF3FD1A7),
                    background = ComposeColor(0xFF0F1115),
                    surface = ComposeColor(0xFF171A21),
                    surfaceVariant = ComposeColor(0xFF212631),
                    onBackground = ComposeColor(0xFFE7ECF5),
                    onSurface = ComposeColor(0xFFE7ECF5),
                    onSurfaceVariant = ComposeColor(0xFF9EA9BE),
                    outline = ComposeColor(0xFF2E3545)
                )
            } else {
                lightColorScheme(
                    primary = ComposeColor(0xFF2F5BFF),
                    onPrimary = ComposeColor.White,
                    secondary = ComposeColor(0xFF0D9473),
                    background = ComposeColor(0xFFF6F7FB),
                    surface = ComposeColor.White,
                    surfaceVariant = ComposeColor(0xFFEAEEF5),
                    onBackground = ComposeColor(0xFF141821),
                    onSurface = ComposeColor(0xFF141821),
                    onSurfaceVariant = ComposeColor(0xFF5A657A),
                    outline = ComposeColor(0xFFD5DCE8)
                )
            }

            MaterialTheme(colorScheme = colors) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AiDroidApp(
                        prefs = prefs,
                        s = strings,
                        useDark = useDark,
                        themeMode = themeMode,
                        onToggleLanguage = {
                            val next = if (languageCode == "tr") "en" else "tr"
                            prefs.languageCode = next
                            languageCode = next
                        },
                        onChangeTheme = { next ->
                            prefs.themeMode = next
                            themeMode = next
                        },
                        webViews = webViews,
                        onSetFilePathCallback = { cb ->
                            filePathCallback?.onReceiveValue(null)
                            filePathCallback = cb
                        },
                        onDeliverFileResult = { uris ->
                            filePathCallback?.onReceiveValue(uris)
                            filePathCallback = null
                        },
                        onSetPopupWebView = { popup ->
                            popupWebViewRef = popup
                        }
                    )
                }
            }
        }
    }

    override fun onPause() {
        super.onPause()
        CookieManager.getInstance().flush()
        webViews.values.forEach { it.onPause() }
        popupWebViewRef?.onPause()
    }

    override fun onResume() {
        super.onResume()
        webViews.values.forEach { it.onResume() }
        popupWebViewRef?.onResume()
    }

    override fun onDestroy() {
        filePathCallback?.onReceiveValue(null)
        filePathCallback = null
        popupWebViewRef?.let {
            (it.parent as? ViewGroup)?.removeView(it)
            it.destroy()
        }
        popupWebViewRef = null
        webViews.values.forEach {
            (it.parent as? ViewGroup)?.removeView(it)
            it.destroy()
        }
        webViews.clear()
        super.onDestroy()
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun AiDroidApp(
    prefs: AidroidPrefs,
    s: AppStrings,
    useDark: Boolean,
    themeMode: ThemeMode,
    onToggleLanguage: () -> Unit,
    onChangeTheme: (ThemeMode) -> Unit,
    webViews: MutableMap<String, WebView>,
    onSetFilePathCallback: (ValueCallback<Array<Uri>>?) -> Unit,
    onDeliverFileResult: (Array<Uri>?) -> Unit,
    onSetPopupWebView: (WebView?) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val providers = remember { AiProvider.values().toList() }

    val initialTab = remember {
        providers.indexOfFirst { it.id == prefs.lastProviderId }.coerceAtLeast(0)
    }
    var selectedTabIndex by remember { mutableIntStateOf(initialTab) }
    val activeProvider = providers[selectedTabIndex]

    val providerStates = remember {
        mutableStateMapOf<String, ProviderRuntimeState>().apply {
            providers.forEach { put(it.id, ProviderRuntimeState(currentUrl = it.homeUrl)) }
        }
    }
    val logs = remember { mutableStateListOf<DiagnosticLogEntry>() }

    var multiWindowEnabled by remember { mutableStateOf(prefs.multiWindowOAuth) }
    var desktopModeMap by remember {
        mutableStateOf(providers.associate { it.id to prefs.isDesktopMode(it.id) })
    }

    var workspaceTreeUri by remember { mutableStateOf(prefs.workspaceTreeUri?.let { Uri.parse(it) }) }

    // Dialog states
    var showToolsDialog by remember { mutableStateOf(false) }
    var showCodeDialog by remember { mutableStateOf(false) }
    var showWorkspaceDialog by remember { mutableStateOf(false) }
    var showLogDialog by remember { mutableStateOf(false) }
    var showCustomJsDialog by remember { mutableStateOf(false) }
    var popupWebView by remember { mutableStateOf<WebView?>(null) }
    var popupUrl by remember { mutableStateOf("") }

    var detectedBlocks by remember { mutableStateOf<List<CodeBlockItem>>(emptyList()) }
    var saveRequest by remember { mutableStateOf<SaveRequest?>(null) }
    var pendingExportContent by remember { mutableStateOf<String?>(null) }
    var lastWorkspaceDirId by remember { mutableStateOf<String?>(null) }

    // Keep reference to the host FrameLayout holding persistent provider WebViews
    var containerRef by remember { mutableStateOf<FrameLayout?>(null) }

    fun addLog(providerId: String, level: String, message: String) {
        val ts = SimpleDateFormat("HH:mm:ss", Locale.ROOT).format(Date())
        mainHandler.post {
            logs.add(0, DiagnosticLogEntry(ts, providerId, level, message))
            if (logs.size > 120) {
                while (logs.size > 120) { logs.removeAt(logs.lastIndex) }
            }
        }
    }

    fun updateState(providerId: String, transform: (ProviderRuntimeState) -> ProviderRuntimeState) {
        val old = providerStates[providerId] ?: ProviderRuntimeState()
        providerStates[providerId] = transform(old)
    }

    fun showToast(msg: String, long: Boolean = false) {
        Toast.makeText(context, msg, if (long) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()
    }

    fun activeWebView(): WebView? = webViews[activeProvider.id]

    fun injectPayloadToActiveChat(payload: String, autoFallbackCopy: Boolean = true) {
        val wv = activeWebView() ?: return
        val clipped = if (payload.length > WorkspaceBridge.MAX_PROMPT_INJECT_CHARS) {
            showToast(s.workspaceTooManyChars(WorkspaceBridge.MAX_PROMPT_INJECT_CHARS), long = true)
            payload.take(WorkspaceBridge.MAX_PROMPT_INJECT_CHARS) +
                "\n" + s.truncatedNotice(WorkspaceBridge.MAX_PROMPT_INJECT_CHARS)
        } else {
            payload
        }
        val js = JsScripts.buildInjectTextJs(activeProvider, clipped)
        wv.evaluateJavascript(js) { raw ->
            val decoded = JsScripts.decodeJsString(raw)
            try {
                val obj = JSONObject(decoded ?: "{}")
                if (obj.optBoolean("ok", false)) {
                    val method = obj.optString("method", "OK")
                    val len = obj.optInt("len", clipped.length)
                    showToast(s.fileInjectedOk(method, len), long = true)
                    addLog(activeProvider.id, "INFO", "Injected $len chars via $method")
                } else {
                    val err = obj.optString("error", obj.optString("method", "FAIL"))
                    addLog(activeProvider.id, "WARN", "Inject failed: $err")
                    if (autoFallbackCopy) {
                        WorkspaceBridge.copyToClipboard(context, "aidroid_attach", clipped)
                        showToast(s.fileInjectedFallbackClip, long = true)
                    }
                }
            } catch (e: Exception) {
                if (autoFallbackCopy) {
                    WorkspaceBridge.copyToClipboard(context, "aidroid_attach", clipped)
                    showToast(s.fileInjectedFallbackClip, long = true)
                }
                addLog(activeProvider.id, "ERROR", "Inject parse error: ${e.message}")
            }
        }
    }

    // 1. Native <input type="file"> launcher for WebChromeClient
    val webFileChooserLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val uris: Array<Uri>? = try {
            if (result.resultCode == Activity.RESULT_OK && result.data != null) {
                val data = result.data!!
                when {
                    data.clipData != null && data.clipData!!.itemCount > 0 -> {
                        Array(data.clipData!!.itemCount) { i -> data.clipData!!.getItemAt(i).uri }
                    }
                    data.data != null -> arrayOf(data.data!!)
                    else -> WebChromeClient.FileChooserParams.parseResult(result.resultCode, data)
                }
            } else {
                null
            }
        } catch (e: Exception) {
            addLog(activeProvider.id, "ERROR", "FileChooser parse error: ${e.message}")
            null
        }
        onDeliverFileResult(uris)
        if (uris != null && uris.isNotEmpty()) {
            showToast(s.fileSelectedCount(uris.size))
            addLog(activeProvider.id, "INFO", "WebView file upload: ${uris.size} file(s)")
        } else {
            showToast(s.fileCancelled)
        }
    }

    // 2. Single file -> read & inject text directly into chat input
    val attachDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            try {
                val name = withContext(Dispatchers.IO) { WorkspaceBridge.getDisplayName(context, uri) }
                val (content, truncated) = withContext(Dispatchers.IO) {
                    WorkspaceBridge.readTextFromUri(context, uri)
                }
                if (content.isBlank()) {
                    showToast(s.fileEmptyOrBinary, long = true)
                    return@launch
                }
                val formatted = WorkspaceBridge.formatCodeBlockForPrompt(name, content, truncated, s)
                injectPayloadToActiveChat(formatted)
            } catch (e: Exception) {
                showToast(s.fileReadError(e.message ?: "?"), long = true)
                addLog(activeProvider.id, "ERROR", "Attach read failed: ${e.message}")
            }
        }
    }

    // 3. SAF Workspace Folder Picker
    val workspaceFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        try {
            context.contentResolver.takePersistableUriPermission(uri, flags)
        } catch (e: SecurityException) {
            addLog("workspace", "WARN", "Persist permission warning: ${e.message}")
        }
        prefs.workspaceTreeUri = uri.toString()
        workspaceTreeUri = uri
        lastWorkspaceDirId = DocumentsContract.getTreeDocumentId(uri)
        addLog("workspace", "INFO", "Workspace connected: $uri")
    }

    // 4. Save As / Export Document Picker (works even without workspace)
    val exportDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        val content = pendingExportContent
        pendingExportContent = null
        if (uri == null || content == null) return@rememberLauncherForActivityResult
        scope.launch {
            try {
                withContext(Dispatchers.IO) { WorkspaceBridge.writeTextToUri(context, uri, content) }
                val name = withContext(Dispatchers.IO) { WorkspaceBridge.getDisplayName(context, uri) }
                showToast(s.fileSavedOk(name), long = true)
                addLog("workspace", "INFO", "Exported file: $name")
            } catch (e: Exception) {
                showToast(s.fileSaveError(e.message ?: "?"), long = true)
                addLog("workspace", "ERROR", "Export failed: ${e.message}")
            }
        }
    }

    fun closePopup() {
        popupWebView?.let { pw ->
            (pw.parent as? ViewGroup)?.removeView(pw)
            pw.destroy()
        }
        popupWebView = null
        popupUrl = ""
        onSetPopupWebView(null)
    }

    // Creates a dedicated WebView for a provider lazily inside the persistent FrameLayout
    fun getOrCreateWebView(provider: AiProvider, host: FrameLayout): WebView {
        webViews[provider.id]?.let { return it }

        val wv = WebView(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            val isDesktop = desktopModeMap[provider.id] == true
            WebViewConfigurator.configureSettings(this, isDesktop, multiWindowEnabled, useDark)

            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?
                ): Boolean {
                    val url = request?.url?.toString() ?: return false
                    return WebViewConfigurator.handleSpecialScheme(context, view, url) { lvl, msg ->
                        addLog(provider.id, lvl, msg)
                    }
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    super.onPageStarted(view, url, favicon)
                    updateState(provider.id) {
                        it.copy(
                            currentUrl = url ?: it.currentUrl,
                            isLoading = true,
                            hasError = false
                        )
                    }
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    CookieManager.getInstance().flush()
                    val finishedUrl = url ?: ""
                    updateState(provider.id) {
                        it.copy(
                            currentUrl = finishedUrl,
                            pageTitle = view?.title ?: "",
                            isLoading = false,
                            progress = 100,
                            canGoBack = view?.canGoBack() == true,
                            canGoForward = view?.canGoForward() == true
                        )
                    }
                    // Detect silent blank SPA screens (especially Claude post-OAuth)
                    if (finishedUrl.startsWith("https://")) {
                        mainHandler.postDelayed({
                            view?.evaluateJavascript(JsScripts.buildBlankCheckJs()) { raw ->
                                try {
                                    val obj = JSONObject(JsScripts.decodeJsString(raw) ?: "{}")
                                    val textLen = obj.optInt("len", -1)
                                    val nodes = obj.optInt("nodes", -1)
                                    if (textLen == 0 && nodes in 0..8) {
                                        addLog(
                                            provider.id,
                                            "WARN",
                                            "Blank DOM detected ($nodes nodes) at ${obj.optString("url")}"
                                        )
                                        if (provider == activeProvider) {
                                            showToast(s.blankPageWarning(provider.title), long = true)
                                        }
                                    }
                                } catch (_: Exception) { }
                            }
                        }, 2000L)
                    }
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?
                ) {
                    super.onReceivedError(view, request, error)
                    val desc = error?.description?.toString() ?: "Unknown error"
                    if (request?.isForMainFrame == true) {
                        updateState(provider.id) { it.copy(hasError = true, lastError = desc) }
                        addLog(provider.id, "ERROR", "MainFrame ${error?.errorCode}: $desc (${request.url})")
                    }
                }

                override fun onReceivedHttpError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    errorResponse: WebResourceResponse?
                ) {
                    super.onReceivedHttpError(view, request, errorResponse)
                    if (request?.isForMainFrame == true) {
                        val code = errorResponse?.statusCode ?: 0
                        addLog(provider.id, "HTTP", "$code on ${request.url}")
                        if (code >= 400) {
                            updateState(provider.id) { it.copy(hasError = true, lastError = "HTTP $code") }
                        }
                    }
                }

                override fun onReceivedSslError(
                    view: WebView?,
                    handler: SslErrorHandler?,
                    error: SslError?
                ) {
                    handler?.cancel()
                    addLog(provider.id, "SSL", "Cancelled SSL error ${error?.primaryError} (${error?.url})")
                    showToast(s.sslBlocked, long = true)
                }

                override fun onRenderProcessGone(
                    view: WebView?,
                    detail: RenderProcessGoneDetail?
                ): Boolean {
                    val didCrash = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) detail?.didCrash() else null
                    addLog(provider.id, "CRASH", "RenderProcessGone (didCrash=$didCrash)")
                    webViews.remove(provider.id)
                    view?.let { dead ->
                        (dead.parent as? ViewGroup)?.removeView(dead)
                        dead.destroy()
                    }
                    showToast(s.renderCrashRecovered, long = true)
                    if (provider == activeProvider) {
                        mainHandler.post {
                            val recreated = getOrCreateWebView(provider, host)
                            recreated.visibility = View.VISIBLE
                        }
                    }
                    return true
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    super.onProgressChanged(view, newProgress)
                    updateState(provider.id) {
                        it.copy(
                            progress = newProgress,
                            isLoading = newProgress < 100,
                            canGoBack = view?.canGoBack() == true,
                            canGoForward = view?.canGoForward() == true
                        )
                    }
                }

                override fun onReceivedTitle(view: WebView?, title: String?) {
                    super.onReceivedTitle(view, title)
                    updateState(provider.id) { it.copy(pageTitle = title ?: "") }
                }

                override fun onShowFileChooser(
                    webView: WebView?,
                    filePathCallback: ValueCallback<Array<Uri>>?,
                    fileChooserParams: FileChooserParams?
                ): Boolean {
                    onSetFilePathCallback(filePathCallback)
                    val acceptMimes = fileChooserParams?.acceptTypes
                        ?.map { it.trim() }
                        ?.filter { it.contains("/") && it.length > 2 }
                        ?.distinct()
                        ?: emptyList()
                    val allowMulti = fileChooserParams?.mode == FileChooserParams.MODE_OPEN_MULTIPLE

                    val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        when {
                            acceptMimes.size == 1 -> type = acceptMimes[0]
                            acceptMimes.size > 1 -> {
                                type = "*/*"
                                putExtra(Intent.EXTRA_MIME_TYPES, acceptMimes.toTypedArray())
                            }
                            else -> type = "*/*"
                        }
                        if (allowMulti) putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                    }

                    return try {
                        webFileChooserLauncher.launch(Intent.createChooser(intent, s.attachBtn))
                        true
                    } catch (e: Exception) {
                        onDeliverFileResult(null)
                        addLog(provider.id, "ERROR", "FileChooser launch failed: ${e.message}")
                        showToast(s.filePickerFailed, long = true)
                        false
                    }
                }

                override fun onCreateWindow(
                    view: WebView?,
                    isDialog: Boolean,
                    isUserGesture: Boolean,
                    resultMsg: Message?
                ): Boolean {
                    val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                    if (!multiWindowEnabled) {
                        // Fallback single-window bridge
                        val temp = WebView(context)
                        temp.webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                v: WebView?,
                                request: WebResourceRequest?
                            ): Boolean {
                                val u = request?.url?.toString()
                                if (!u.isNullOrBlank()) view?.loadUrl(u)
                                v?.destroy()
                                return true
                            }
                        }
                        transport.webView = temp
                        resultMsg.sendToTarget()
                        return true
                    }

                    // Real in-app popup WebView preserving window.opener & cookies (best for OAuth/Claude)
                    closePopup()
                    val newPopup = WebView(context).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        WebViewConfigurator.configureSettings(
                            this,
                            desktopMode = desktopModeMap[provider.id] == true,
                            multiWindow = false,
                            darkBackground = useDark
                        )
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                v: WebView?,
                                request: WebResourceRequest?
                            ): Boolean {
                                val url = request?.url?.toString() ?: return false
                                return WebViewConfigurator.handleSpecialScheme(context, v, url) { lvl, msg ->
                                    addLog(provider.id, lvl, "Popup: $msg")
                                }
                            }

                            override fun onPageStarted(v: WebView?, url: String?, favicon: Bitmap?) {
                                super.onPageStarted(v, url, favicon)
                                if (!url.isNullOrBlank()) popupUrl = url
                            }

                            override fun onPageFinished(v: WebView?, url: String?) {
                                super.onPageFinished(v, url)
                                CookieManager.getInstance().flush()
                                if (!url.isNullOrBlank()) popupUrl = url
                                addLog(provider.id, "INFO", "Popup loaded: ${url?.take(80)}")
                            }
                        }
                        webChromeClient = object : WebChromeClient() {
                            override fun onCloseWindow(window: WebView?) {
                                closePopup()
                            }
                        }
                    }
                    popupWebView = newPopup
                    onSetPopupWebView(newPopup)
                    transport.webView = newPopup
                    resultMsg.sendToTarget()
                    addLog(provider.id, "INFO", "Opened OAuth pop-up window")
                    return true
                }

                override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                    if (consoleMessage != null) {
                        val lvl = consoleMessage.messageLevel()
                        if (lvl == ConsoleMessage.MessageLevel.ERROR || lvl == ConsoleMessage.MessageLevel.WARNING) {
                            addLog(
                                provider.id,
                                lvl.name,
                                "${consoleMessage.message().take(180)} [L${consoleMessage.lineNumber()}]"
                            )
                        }
                    }
                    return true
                }
            }

            addLog(provider.id, "INFO", "Loading ${provider.homeUrl} (desktop=$isDesktop, multiWin=$multiWindowEnabled)")
            loadUrl(provider.homeUrl)
        }

        webViews[provider.id] = wv
        host.addView(wv)
        return wv
    }

    // Keep visibility & dark background synchronized
    LaunchedEffect(selectedTabIndex, containerRef) {
        val host = containerRef ?: return@LaunchedEffect
        val target = getOrCreateWebView(activeProvider, host)
        webViews.forEach { (id, wv) ->
            wv.visibility = if (id == activeProvider.id) View.VISIBLE else View.GONE
        }
        target.requestFocus()
        updateState(activeProvider.id) {
            it.copy(
                canGoBack = target.canGoBack(),
                canGoForward = target.canGoForward(),
                currentUrl = target.url ?: it.currentUrl
            )
        }
    }

    LaunchedEffect(useDark) {
        val bg = if (useDark) Color.parseColor("#0F1115") else Color.parseColor("#FFFFFF")
        webViews.values.forEach { it.setBackgroundColor(bg) }
    }

    // Hardware Back navigation
    BackHandler {
        when {
            popupWebView != null -> closePopup()
            activeWebView()?.canGoBack() == true -> activeWebView()?.goBack()
            else -> (context as? Activity)?.finish()
        }
    }

    fun triggerQuickCopyOrList(openListAlways: Boolean = false) {
        val wv = activeWebView() ?: return
        wv.evaluateJavascript(JsScripts.buildExtractCodeJs(activeProvider)) { raw ->
            val result = JsScripts.parseExtractionResult(raw)
            if (result.error != null) {
                addLog(activeProvider.id, "ERROR", "Code extract error: ${result.error}")
            }
            val list = buildList {
                if (result.selection.isNotBlank()) {
                    add(CodeBlockItem(-1, "selection", result.selection, isSelection = true))
                }
                addAll(result.blocks)
            }
            detectedBlocks = list

            if (openListAlways) {
                showCodeDialog = true
                return@evaluateJavascript
            }

            when {
                result.selection.isNotBlank() -> {
                    WorkspaceBridge.copyToClipboard(context, "aidroid_selection", result.selection)
                    showToast(s.selectionCopied(result.selection.length))
                }
                result.blocks.isNotEmpty() -> {
                    val last = result.blocks.last()
                    WorkspaceBridge.copyToClipboard(context, "aidroid_code", last.code)
                    showToast(s.codeCopied(last.code.length, last.lang))
                }
                else -> {
                    showToast(s.noCodeFound, long = true)
                }
            }
        }
    }

    fun runJsBridgeTest() {
        val wv = activeWebView() ?: return
        wv.evaluateJavascript(JsScripts.buildDiagnosticTestJs(activeProvider)) { raw ->
            val decoded = JsScripts.decodeJsString(raw) ?: "null"
            addLog(activeProvider.id, "TEST", decoded.take(300))
            try {
                val obj = JSONObject(decoded)
                val summary = buildString {
                    append(obj.optString("provider")).append(" — ").append(obj.optString("readyState"))
                    append("\nURL: ").append(obj.optString("url").take(55))
                    append("\nInput: ").append(obj.optInt("inputCount"))
                    append(" | Code: ").append(obj.optInt("codeNodeCount"))
                    append(" | FileInput: ").append(obj.optInt("fileInputCount"))
                    append(" | Text: ").append(obj.optInt("bodyTextLen"))
                }
                showToast(summary, long = true)
            } catch (_: Exception) {
                showToast("JS Test: ${decoded.take(150)}", long = true)
            }
        }
    }

    val activeState = providerStates[activeProvider.id] ?: ProviderRuntimeState()

    // ========================================================================
    // ROOT SCREEN LAYOUT (Proper status/nav/IME padding fixes POCO F6 overlap!)
    // ========================================================================
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        // 1. Provider Tabs
        TabRow(
            selectedTabIndex = selectedTabIndex,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.primary
        ) {
            providers.forEachIndexed { index, provider ->
                val st = providerStates[provider.id]
                val isSelected = selectedTabIndex == index
                Tab(
                    selected = isSelected,
                    onClick = {
                        CookieManager.getInstance().flush()
                        selectedTabIndex = index
                        prefs.lastProviderId = provider.id
                    },
                    text = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            val dotColor = when {
                                st?.hasError == true -> ComposeColor(0xFFEF4444)
                                webViews.containsKey(provider.id) -> ComposeColor(0xFF22C55E)
                                else -> MaterialTheme.colorScheme.outline
                            }
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(dotColor)
                            )
                            Text(
                                text = provider.title,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                fontSize = 14.sp
                            )
                        }
                    }
                )
            }
        }

        // 2. Sleek loading progress bar (Compose version-agnostic)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.5.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            if (activeState.isLoading && activeState.progress in 1..99) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction = (activeState.progress / 100f).coerceIn(0.02f, 1f))
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.primary)
                )
            }
        }

        // 3. Compact Action Bar (4 single-line buttons fit cleanly on POCO F6)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 6.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ToolbarChipButton(
                label = s.copyBtn,
                onClick = { triggerQuickCopyOrList(openListAlways = false) },
                modifier = Modifier.weight(1f),
                primary = true
            )
            ToolbarChipButton(
                label = s.attachBtn,
                onClick = { attachDocLauncher.launch(arrayOf("*/*")) },
                modifier = Modifier.weight(1f)
            )
            ToolbarChipButton(
                label = s.filesBtn,
                onClick = { showWorkspaceDialog = true },
                modifier = Modifier.weight(1f),
                accent = workspaceTreeUri != null
            )
            ToolbarChipButton(
                label = s.toolsBtn,
                onClick = { showToolsDialog = true },
                modifier = Modifier.weight(1f)
            )
            // Compact reload action
            Surface(
                modifier = Modifier
                    .height(34.dp)
                    .clickable {
                        CookieManager.getInstance().flush()
                        activeWebView()?.reload()
                    },
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("↻", fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }

        // Hairline separator
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(MaterialTheme.colorScheme.outline)
        )

        // 4. Persistent Multi-Provider WebView Container
        AndroidView(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            factory = { ctx ->
                FrameLayout(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    containerRef = this
                }
            }
        )
    }

    // ========================================================================
    // DIALOGS / SHEETS
    // ========================================================================

    // OAuth / Window.open Pop-up Overlay Dialog
    if (popupWebView != null) {
        PopupWebViewDialog(
            title = s.popupTitle,
            url = popupUrl,
            closeLabel = s.close,
            popup = popupWebView!!,
            onDismiss = { closePopup() }
        )
    }

    // Tools Menu Dialog
    if (showToolsDialog) {
        val currentDesktop = desktopModeMap[activeProvider.id] == true
        ToolsDialog(
            s = s,
            provider = activeProvider,
            state = activeState,
            themeMode = themeMode,
            desktopMode = currentDesktop,
            multiWindowOAuth = multiWindowEnabled,
            onBack = {
                activeWebView()?.takeIf { it.canGoBack() }?.goBack()
                showToolsDialog = false
            },
            onForward = {
                activeWebView()?.takeIf { it.canGoForward() }?.goForward()
                showToolsDialog = false
            },
            onHome = {
                activeWebView()?.loadUrl(activeProvider.homeUrl)
                showToolsDialog = false
            },
            onReload = {
                activeWebView()?.reload()
                showToolsDialog = false
            },
            onJsTest = {
                showToolsDialog = false
                runJsBridgeTest()
            },
            onOpenCodeList = {
                showToolsDialog = false
                triggerQuickCopyOrList(openListAlways = true)
            },
            onOpenLogs = {
                showToolsDialog = false
                showLogDialog = true
            },
            onOpenCustomJs = {
                showToolsDialog = false
                showCustomJsDialog = true
            },
            onToggleDesktop = { enabled ->
                prefs.setDesktopMode(activeProvider.id, enabled)
                desktopModeMap = desktopModeMap.toMutableMap().apply { put(activeProvider.id, enabled) }
                activeWebView()?.let { wv ->
                    WebViewConfigurator.configureSettings(wv, enabled, multiWindowEnabled, useDark)
                    wv.reload()
                }
                addLog(activeProvider.id, "INFO", "Desktop UA = $enabled")
            },
            onToggleMultiWindow = { enabled ->
                prefs.multiWindowOAuth = enabled
                multiWindowEnabled = enabled
                webViews.forEach { (id, wv) ->
                    WebViewConfigurator.configureSettings(wv, desktopModeMap[id] == true, enabled, useDark)
                }
                addLog("app", "INFO", "MultiWindow OAuth = $enabled")
            },
            onClearCache = {
                activeWebView()?.let { wv ->
                    wv.clearCache(true)
                    wv.reload()
                }
                showToast(s.cacheCleared(activeProvider.title))
                addLog(activeProvider.id, "INFO", "Cleared cache & reloaded")
                showToolsDialog = false
            },
            onResetSiteStorage = {
                activeWebView()?.let { wv ->
                    wv.evaluateJavascript(JsScripts.buildResetSiteStorageJs()) {
                        wv.clearCache(true)
                        wv.clearHistory()
                        wv.loadUrl(activeProvider.homeUrl)
                    }
                }
                showToast(s.storageReset(activeProvider.title), long = true)
                addLog(activeProvider.id, "WARN", "Reset localStorage/sessionStorage/SW/Cache")
                showToolsDialog = false
            },
            onToggleLanguage = onToggleLanguage,
            onChangeTheme = onChangeTheme,
            onDismiss = { showToolsDialog = false }
        )
    }

    // Detected Code Blocks List Dialog
    if (showCodeDialog) {
        CodeBlocksDialog(
            s = s,
            blocks = detectedBlocks,
            onCopy = { item ->
                WorkspaceBridge.copyToClipboard(context, "aidroid_code", item.code)
                showToast(s.codeCopied(item.code.length, item.lang))
            },
            onSave = { item ->
                showCodeDialog = false
                saveRequest = SaveRequest(
                    suggestedName = JsScripts.suggestFileName(item.lang, item.index.coerceAtLeast(0)),
                    content = item.code
                )
            },
            onDismiss = { showCodeDialog = false }
        )
    }

    // Save Code to Workspace OR Save As Dialog
    saveRequest?.let { req ->
        SaveCodeDialog(
            s = s,
            request = req,
            hasWorkspace = workspaceTreeUri != null,
            currentDirPath = lastWorkspaceDirId?.let { WorkspaceBridge.prettyTreePath(it) } ?: "/",
            onExportAs = { fileName ->
                pendingExportContent = req.content
                saveRequest = null
                exportDocumentLauncher.launch(fileName.ifBlank { req.suggestedName })
            },
            onSaveToWorkspace = { fileName, overwriteConfirmed ->
                val tree = workspaceTreeUri ?: return@SaveCodeDialog
                val dirId = lastWorkspaceDirId ?: DocumentsContract.getTreeDocumentId(tree)
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) {
                            WorkspaceBridge.writeFileToDirectory(
                                context, tree, dirId, fileName, req.content, overwriteConfirmed
                            )
                        }
                        showToast(s.fileSavedOk(fileName), long = true)
                        addLog("workspace", "INFO", "Wrote $fileName (${req.content.length} chars)")
                        saveRequest = null
                    } catch (e: Exception) {
                        showToast(s.fileSaveError(e.message ?: "?"), long = true)
                        addLog("workspace", "ERROR", "Write error: ${e.message}")
                    }
                }
            },
            onCheckExists = { fileName ->
                val tree = workspaceTreeUri ?: return@SaveCodeDialog false
                val dirId = lastWorkspaceDirId ?: DocumentsContract.getTreeDocumentId(tree)
                withContext(Dispatchers.IO) {
                    WorkspaceBridge.findChildByName(context, tree, dirId, fileName) != null
                }
            },
            onDismiss = { saveRequest = null }
        )
    }

    // Workspace File Explorer Dialog (Desktop Context Bridge!)
    if (showWorkspaceDialog) {
        WorkspaceDialog(
            s = s,
            treeUri = workspaceTreeUri,
            onPickFolder = { workspaceFolderLauncher.launch(null) },
            onDirectoryChanged = { docId -> lastWorkspaceDirId = docId },
            onSendTree = { treeText ->
                showWorkspaceDialog = false
                injectPayloadToActiveChat("```\n$treeText```")
            },
            onSendFiles = { selectedEntries ->
                showWorkspaceDialog = false
                val tree = workspaceTreeUri ?: return@WorkspaceDialog
                scope.launch {
                    val parts = mutableListOf<String>()
                    var totalChars = 0
                    var truncatedAny = false
                    withContext(Dispatchers.IO) {
                        for (entry in selectedEntries) {
                            if (entry.isDirectory || WorkspaceBridge.isLikelyBinaryName(entry.name)) continue
                            if (totalChars >= WorkspaceBridge.MAX_PROMPT_INJECT_CHARS) {
                                truncatedAny = true
                                break
                            }
                            try {
                                val docUri = DocumentsContract.buildDocumentUriUsingTree(tree, entry.documentId)
                                val (text, trunc) = WorkspaceBridge.readTextFromUri(context, docUri)
                                if (text.isNotBlank()) {
                                    val block = WorkspaceBridge.formatCodeBlockForPrompt(entry.name, text, trunc, s)
                                    parts.add(block)
                                    totalChars += block.length
                                    if (trunc) truncatedAny = true
                                }
                            } catch (e: Exception) {
                                addLog("workspace", "ERROR", "Skip ${entry.name}: ${e.message}")
                            }
                        }
                    }
                    if (parts.isEmpty()) {
                        showToast(s.workspaceNoSelectableText, long = true)
                    } else {
                        if (truncatedAny) {
                            showToast(s.workspaceTooManyChars(WorkspaceBridge.MAX_PROMPT_INJECT_CHARS))
                        }
                        injectPayloadToActiveChat(parts.joinToString("\n\n"))
                    }
                }
            },
            onCreateNewFile = {
                showWorkspaceDialog = false
                saveRequest = SaveRequest(suggestedName = "notes.txt", content = "")
            },
            onDismiss = { showWorkspaceDialog = false }
        )
    }

    // Diagnostics & Console Log Dialog
    if (showLogDialog) {
        LogDialog(
            s = s,
            logs = logs,
            activeState = activeState,
            desktopMode = desktopModeMap[activeProvider.id] == true,
            onCopyAll = {
                val dump = buildString {
                    appendLine("aidroid Diagnostics (${activeProvider.title})")
                    appendLine("URL: ${activeState.currentUrl}")
                    appendLine("DesktopUA: ${desktopModeMap[activeProvider.id] == true}")
                    appendLine("MultiWindowOAuth: $multiWindowEnabled")
                    appendLine("UA: ${activeWebView()?.settings?.userAgentString ?: "N/A"}")
                    appendLine("---")
                    logs.forEach { appendLine("[${it.time}] [${it.providerId}] [${it.level}] ${it.message}") }
                }
                WorkspaceBridge.copyToClipboard(context, "aidroid_logs", dump)
                showToast(s.logCopied)
            },
            onClear = { logs.clear() },
            onDismiss = { showLogDialog = false }
        )
    }

    // Custom JS Runner Dialog
    if (showCustomJsDialog) {
        CustomJsDialog(
            s = s,
            onRun = { code, onResult ->
                val wv = activeWebView()
                if (wv == null) {
                    onResult("WebView not ready")
                } else {
                    wv.evaluateJavascript(code) { raw ->
                        val decoded = JsScripts.decodeJsString(raw) ?: raw ?: "null"
                        onResult(decoded)
                        addLog(activeProvider.id, "JS", decoded.take(160))
                    }
                }
            },
            onCopyOutput = { out ->
                WorkspaceBridge.copyToClipboard(context, "aidroid_js_out", out)
                showToast(s.logCopied)
            },
            onDismiss = { showCustomJsDialog = false }
        )
    }
}

// ============================================================================
// REUSABLE UI COMPONENTS & DIALOGS
// ============================================================================

@Composable
private fun ToolbarChipButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    accent: Boolean = false
) {
    val bg = when {
        primary -> MaterialTheme.colorScheme.primary
        accent -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.22f)
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val fg = when {
        primary -> MaterialTheme.colorScheme.onPrimary
        accent -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.onSurface
    }
    val borderColor = when {
        primary -> MaterialTheme.colorScheme.primary
        accent -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f)
        else -> MaterialTheme.colorScheme.outline
    }
    Surface(
        modifier = modifier
            .height(34.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = bg,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
            Text(
                text = label,
                color = fg,
                fontSize = 12.sp,
                fontWeight = if (primary || accent) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PopupWebViewDialog(
    title: String,
    url: String,
    closeLabel: String,
    popup: WebView,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (url.isNotBlank()) {
                            Text(
                                text = url,
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    TextButton(onClick = onDismiss) { Text(closeLabel) }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(MaterialTheme.colorScheme.outline)
                )
                androidx.compose.runtime.key(popup) {
                    AndroidView(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        factory = {
                            (popup.parent as? ViewGroup)?.removeView(popup)
                            popup
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ToolsDialog(
    s: AppStrings,
    provider: AiProvider,
    state: ProviderRuntimeState,
    themeMode: ThemeMode,
    desktopMode: Boolean,
    multiWindowOAuth: Boolean,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onHome: () -> Unit,
    onReload: () -> Unit,
    onJsTest: () -> Unit,
    onOpenCodeList: () -> Unit,
    onOpenLogs: () -> Unit,
    onOpenCustomJs: () -> Unit,
    onToggleDesktop: (Boolean) -> Unit,
    onToggleMultiWindow: (Boolean) -> Unit,
    onClearCache: () -> Unit,
    onResetSiteStorage: () -> Unit,
    onToggleLanguage: () -> Unit,
    onChangeTheme: (ThemeMode) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 680.dp),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(s.toolsTitle, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Text(
                            state.currentUrl.ifBlank { provider.homeUrl },
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    TextButton(onClick = onDismiss) { Text(s.close) }
                }

                // Navigation row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = onBack,
                        enabled = state.canGoBack,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f)
                    ) { Text("← ${s.back}", fontSize = 12.sp, maxLines = 1) }
                    OutlinedButton(
                        onClick = onForward,
                        enabled = state.canGoForward,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f)
                    ) { Text("${s.forward} →", fontSize = 12.sp, maxLines = 1) }
                    OutlinedButton(
                        onClick = onHome,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f)
                    ) { Text(s.home, fontSize = 12.sp, maxLines = 1) }
                    OutlinedButton(
                        onClick = onReload,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f)
                    ) { Text(s.reload, fontSize = 12.sp, maxLines = 1) }
                }

                Box(Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outline))

                // Core Bridge actions
                Button(onClick = onOpenCodeList, modifier = Modifier.fillMaxWidth()) {
                    Text(s.toolsCodeList)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(onClick = onJsTest, modifier = Modifier.weight(1f)) {
                        Text(s.toolsJsTest, fontSize = 12.sp, maxLines = 1)
                    }
                    OutlinedButton(onClick = onOpenCustomJs, modifier = Modifier.weight(1f)) {
                        Text(s.toolsCustomJs, fontSize = 12.sp, maxLines = 1)
                    }
                }
                OutlinedButton(onClick = onOpenLogs, modifier = Modifier.fillMaxWidth()) {
                    Text(s.toolsLogs)
                }

                Box(Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outline))

                // Toggles
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(s.toolsDesktopMode(provider.title), fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Switch(checked = desktopMode, onCheckedChange = onToggleDesktop)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(s.toolsMultiWindow, fontSize = 13.sp)
                        Text(
                            s.toolsMultiWindowDesc,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = multiWindowOAuth, onCheckedChange = onToggleMultiWindow)
                }

                // Theme picker
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(s.toolsTheme, fontSize = 13.sp, modifier = Modifier.padding(end = 4.dp))
                    listOf(
                        ThemeMode.DARK to s.themeDark,
                        ThemeMode.LIGHT to s.themeLight,
                        ThemeMode.SYSTEM to s.themeSystem
                    ).forEach { (mode, label) ->
                        val active = mode == themeMode
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .height(32.dp)
                                .clickable { onChangeTheme(mode) },
                            shape = RoundedCornerShape(8.dp),
                            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    label,
                                    fontSize = 11.sp,
                                    color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                OutlinedButton(onClick = onToggleLanguage, modifier = Modifier.fillMaxWidth()) {
                    Text(s.toolsLanguage, fontSize = 12.sp)
                }

                Box(Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outline))

                // Recovery buttons (useful for Claude white screen!)
                OutlinedButton(onClick = onClearCache, modifier = Modifier.fillMaxWidth()) {
                    Text(s.toolsClearSiteCache(provider.title), fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = onResetSiteStorage,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ComposeColor(0xFFEF4444))
                ) {
                    Text(s.toolsResetSiteStorage(provider.title), fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun CodeBlocksDialog(
    s: AppStrings,
    blocks: List<CodeBlockItem>,
    onCopy: (CodeBlockItem) -> Unit,
    onSave: (CodeBlockItem) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(min = 240.dp, max = 660.dp),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(s.codeBlocksTitle, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(
                            s.codeBlocksSubtitle,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = onDismiss) { Text(s.close) }
                }
                Spacer(Modifier.height(8.dp))
                if (blocks.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            s.noCodeFound,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(blocks.reversed()) { item ->
                            val badge = when {
                                item.isSelection -> "selection"
                                item.lang.isNotBlank() -> item.lang
                                else -> "code #${item.index + 1}"
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            "$badge  •  ${item.code.length} chars",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            TextButton(
                                                onClick = { onCopy(item) },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                            ) { Text(s.copy, fontSize = 12.sp) }
                                            TextButton(
                                                onClick = { onSave(item) },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                            ) { Text(s.save, fontSize = 12.sp) }
                                        }
                                    }
                                    Text(
                                        text = item.code.take(360) + if (item.code.length > 360) "\n..." else "",
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState())
                                            .padding(top = 4.dp)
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

@Composable
private fun SaveCodeDialog(
    s: AppStrings,
    request: SaveRequest,
    hasWorkspace: Boolean,
    currentDirPath: String,
    onExportAs: (String) -> Unit,
    onSaveToWorkspace: (String, Boolean) -> Unit,
    onCheckExists: suspend (String) -> Boolean,
    onDismiss: () -> Unit
) {
    var fileName by remember { mutableStateOf(request.suggestedName) }
    var askOverwrite by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    if (askOverwrite) {
        AlertDialog(
            onDismissRequest = { askOverwrite = false },
            title = { Text(s.overwriteTitle) },
            text = { Text("${s.overwriteBody}\n($fileName)") },
            confirmButton = {
                Button(onClick = {
                    askOverwrite = false
                    onSaveToWorkspace(fileName.trim(), true)
                }) { Text(s.overwriteConfirm) }
            },
            dismissButton = {
                TextButton(onClick = { askOverwrite = false }) { Text(s.cancel) }
            }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(s.saveCodeTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = fileName,
                    onValueChange = { fileName = it },
                    label = { Text(s.saveCodeFileNameLabel, fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    if (hasWorkspace) s.saveCodeDirHint(currentDirPath) else s.saveCodeNoWorkspaceHint,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    "${request.content.length} chars",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = { onExportAs(fileName.trim()) }) {
                    Text(s.exportFile, fontSize = 12.sp, maxLines = 1)
                }
                if (hasWorkspace) {
                    Button(
                        enabled = fileName.isNotBlank(),
                        onClick = {
                            val clean = fileName.trim()
                            scope.launch {
                                val exists = onCheckExists(clean)
                                if (exists) askOverwrite = true else onSaveToWorkspace(clean, false)
                            }
                        }
                    ) { Text(s.saveToWorkspace, fontSize = 12.sp, maxLines = 1) }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(s.cancel) }
        }
    )
}

@Composable
private fun WorkspaceDialog(
    s: AppStrings,
    treeUri: Uri?,
    onPickFolder: () -> Unit,
    onDirectoryChanged: (String) -> Unit,
    onSendTree: (String) -> Unit,
    onSendFiles: (List<WorkspaceEntry>) -> Unit,
    onCreateNewFile: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var includeIgnored by remember { mutableStateOf(false) }
    var dirStack by remember { mutableStateOf<List<String>>(emptyList()) }
    var entries by remember { mutableStateOf<List<WorkspaceEntry>>(emptyList()) }
    val selectedDocs = remember { mutableStateMapOf<String, WorkspaceEntry>() }

    LaunchedEffect(treeUri) {
        if (treeUri != null) {
            val rootId = DocumentsContract.getTreeDocumentId(treeUri)
            dirStack = listOf(rootId)
            onDirectoryChanged(rootId)
        } else {
            dirStack = emptyList()
            entries = emptyList()
        }
    }

    val currentDirId = dirStack.lastOrNull()
    LaunchedEffect(treeUri, currentDirId, includeIgnored) {
        if (treeUri != null && currentDirId != null) {
            onDirectoryChanged(currentDirId)
            entries = withContext(Dispatchers.IO) {
                WorkspaceBridge.listDirectory(context, treeUri, currentDirId, includeIgnored)
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(min = 320.dp, max = 680.dp),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(s.workspaceTitle, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    TextButton(onClick = onDismiss) { Text(s.close) }
                }

                if (treeUri == null || currentDirId == null) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        s.workspaceNoFolder,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(18.dp))
                    Button(onClick = onPickFolder, modifier = Modifier.fillMaxWidth()) {
                        Text(s.workspacePickFolder)
                    }
                } else {
                    Text(
                        WorkspaceBridge.prettyTreePath(currentDirId),
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(8.dp))

                    // Top folder actions
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(
                            onClick = onPickFolder,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.weight(1f)
                        ) { Text(s.workspaceChangeFolder, fontSize = 11.sp, maxLines = 1) }

                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val treeText = withContext(Dispatchers.IO) {
                                        WorkspaceBridge.buildDirectoryTree(context, treeUri, currentDirId)
                                    }
                                    onSendTree(treeText)
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.weight(1f)
                        ) { Text(s.workspaceSendTree, fontSize = 11.sp, maxLines = 1) }

                        OutlinedButton(
                            onClick = onCreateNewFile,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) { Text("+", fontSize = 14.sp) }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        if (dirStack.size > 1) {
                            TextButton(
                                onClick = { dirStack = dirStack.dropLast(1) },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                            ) { Text("↑ ${s.workspaceUpDir}", fontSize = 12.sp) }
                        } else {
                            Spacer(Modifier.width(1.dp))
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                s.workspaceShowIgnored,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Checkbox(checked = includeIgnored, onCheckedChange = { includeIgnored = it })
                        }
                    }

                    Box(Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outline))

                    // File list
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .heightIn(max = 360.dp)
                    ) {
                        if (entries.isEmpty()) {
                            item {
                                Text(
                                    s.workspaceEmptyDir,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(18.dp)
                                )
                            }
                        } else {
                            items(entries, key = { it.documentId }) { entry ->
                                val isBinary = !entry.isDirectory && WorkspaceBridge.isLikelyBinaryName(entry.name)
                                val isChecked = selectedDocs.containsKey(entry.documentId)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            if (entry.isDirectory) {
                                                dirStack = dirStack + entry.documentId
                                            } else if (!isBinary) {
                                                if (isChecked) {
                                                    selectedDocs.remove(entry.documentId)
                                                } else {
                                                    selectedDocs[entry.documentId] = entry
                                                }
                                            }
                                        }
                                        .padding(horizontal = 6.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = when {
                                            entry.isDirectory -> "📁"
                                            isBinary -> "🧊"
                                            else -> "📄"
                                        },
                                        fontSize = 16.sp,
                                        modifier = Modifier.padding(end = 10.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            entry.name,
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            color = if (isBinary) {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            }
                                        )
                                        if (!entry.isDirectory) {
                                            val sz = WorkspaceBridge.formatReadableSize(entry.sizeBytes)
                                            if (sz.isNotBlank()) {
                                                Text(
                                                    sz,
                                                    fontSize = 10.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                    if (!entry.isDirectory && !isBinary) {
                                        Checkbox(
                                            checked = isChecked,
                                            onCheckedChange = { checked ->
                                                if (checked) selectedDocs[entry.documentId] = entry
                                                else selectedDocs.remove(entry.documentId)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Button(
                        enabled = selectedDocs.isNotEmpty(),
                        onClick = { onSendFiles(selectedDocs.values.toList()) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(s.workspaceSendSelected(selectedDocs.size))
                    }
                }
            }
        }
    }
}

@Composable
private fun LogDialog(
    s: AppStrings,
    logs: List<DiagnosticLogEntry>,
    activeState: ProviderRuntimeState,
    desktopMode: Boolean,
    onCopyAll: () -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(min = 260.dp, max = 650.dp),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(s.logTitle, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    TextButton(onClick = onDismiss) { Text(s.close) }
                }
                Text(
                    "URL: ${activeState.currentUrl}\nDesktopUA: $desktopMode | Progress: ${activeState.progress}%",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(onClick = onCopyAll, modifier = Modifier.weight(1f)) {
                        Text(s.logCopyAll, fontSize = 12.sp)
                    }
                    OutlinedButton(onClick = onClear, modifier = Modifier.weight(1f)) {
                        Text(s.logClear, fontSize = 12.sp)
                    }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outline))
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(max = 420.dp)
                        .padding(top = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (logs.isEmpty()) {
                        item {
                            Text(
                                s.logEmpty,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    } else {
                        items(logs) { entry ->
                            val color = when (entry.level) {
                                "ERROR", "CRASH", "SSL" -> ComposeColor(0xFFEF4444)
                                "WARN", "HTTP" -> ComposeColor(0xFFF59E0B)
                                "TEST", "JS" -> MaterialTheme.colorScheme.secondary
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            Text(
                                text = "[${entry.time}] [${entry.providerId}/${entry.level}] ${entry.message}",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.5.sp,
                                color = color
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CustomJsDialog(
    s: AppStrings,
    onRun: (String, (String) -> Unit) -> Unit,
    onCopyOutput: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var script by remember {
        mutableStateOf("return document.title + ' | ' + location.href;")
    }
    var output by remember { mutableStateOf("") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(max = 600.dp),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(s.customJsTitle, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    TextButton(onClick = onDismiss) { Text(s.close) }
                }
                OutlinedTextField(
                    value = script,
                    onValueChange = { script = it },
                    label = { Text(s.customJsHint, fontSize = 11.sp) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp),
                    textStyle = androidx.compose.ui.text.TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp
                    )
                )
                Button(
                    onClick = {
                        val trimmed = script.trim()
                        val wrapped = if (trimmed.startsWith("return ")) {
                            "(function() { try { $trimmed } catch(e) { return String(e); } })();"
                        } else {
                            trimmed
                        }
                        onRun(wrapped) { res -> output = res }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(s.customJsRun)
                }
                if (output.isNotBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(s.customJsOutput, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        TextButton(onClick = { onCopyOutput(output) }) { Text(s.copy, fontSize = 11.sp) }
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = output,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            modifier = Modifier
                                .padding(10.dp)
                                .horizontalScroll(rememberScrollState())
                        )
                    }
                }
            }
        }
    }
}
