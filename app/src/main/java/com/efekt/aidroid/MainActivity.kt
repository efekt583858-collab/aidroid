package com.efekt.aidroid

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.os.Message
import android.provider.OpenableColumns
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.json.JSONObject
import org.json.JSONTokener
import java.io.BufferedReader
import java.io.InputStreamReader

private const val MAX_FILE_CHARS = 50_000

private enum class AiPlatform(val label: String, val url: String) {
    ChatGPT("ChatGPT", "https://chatgpt.com"),
    Claude("Claude", "https://claude.ai"),
    Gemini("Gemini", "https://gemini.google.com")
}

private data class PickedFile(
    val name: String,
    val content: String,
    val truncated: Boolean
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    background = Color(0xFF0A0A0C),
                    surface = Color(0xFF141418),
                    primary = Color(0xFF10B981),
                    onPrimary = Color(0xFF052E16),
                    onBackground = Color(0xFFF4F4F5),
                    onSurface = Color(0xFFF4F4F5)
                )
            ) {
                AidroidPocScreen()
            }
        }
    }

    override fun onPause() {
        super.onPause()
        CookieManager.getInstance().flush()
    }
}

@Composable
private fun AidroidPocScreen() {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    val bgColor = Color(0xFF0A0A0C)
    val surfaceColor = Color(0xFF141418)
    val borderColor = Color(0xFF27272A)
    val accentColor = Color(0xFF10B981)
    val textPrimary = Color(0xFFF4F4F5)
    val textMuted = Color(0xFFA1A1AA)

    val initialStatus = stringResource(R.string.status_ready)
    var selectedPlatform by remember { mutableStateOf(AiPlatform.ChatGPT) }
    var progress by remember { mutableIntStateOf(0) }
    var canGoBack by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf(initialStatus) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var popupWebView by remember { mutableStateOf<WebView?>(null) }
    var showClearDialog by remember { mutableStateOf(false) }
    var extractedCode by remember { mutableStateOf<String?>(null) }
    var extractedLength by remember { mutableIntStateOf(0) }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            val picked = readTextFromUri(context, uri, MAX_FILE_CHARS)
            val script = buildInjectScript(picked.name, picked.content)
            val wv = webViewRef
            if (wv == null) {
                statusText = context.getString(R.string.status_file_error, "WebView null")
                return@rememberLauncherForActivityResult
            }
            wv.evaluateJavascript(script) { raw ->
                val obj = parseJsObject(raw)
                if (obj?.optBoolean("ok") == true) {
                    statusText = if (picked.truncated) {
                        context.getString(
                            R.string.status_file_truncated,
                            picked.name,
                            picked.content.length
                        )
                    } else {
                        context.getString(
                            R.string.status_file_injected,
                            picked.name,
                            picked.content.length
                        )
                    }
                } else {
                    val err = obj?.optString("error").orEmpty().ifBlank { "unknown" }
                    statusText = context.getString(R.string.status_file_error, err)
                }
            }
        } catch (e: Exception) {
            statusText = context.getString(R.string.status_file_error, e.message ?: "read error")
        }
    }

    BackHandler(enabled = popupWebView != null || canGoBack) {
        if (popupWebView != null) {
            popupWebView = null
        } else {
            webViewRef?.goBack()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor)
            .systemBarsPadding()
            .imePadding()
    ) {
        // Top bar: Platform tabs + Reload + Clear
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(surfaceColor)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AiPlatform.entries.forEach { platform ->
                    val isSelected = platform == selectedPlatform
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSelected) accentColor else Color(0xFF202026))
                            .clickable {
                                selectedPlatform = platform
                                CookieManager.getInstance().flush()
                                webViewRef?.loadUrl(platform.url)
                                statusText = context.getString(R.string.status_loading, platform.label)
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = platform.label,
                            color = if (isSelected) Color(0xFF052E16) else textPrimary,
                            fontSize = 13.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            }

            IconButton(
                onClick = { webViewRef?.reload() },
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = stringResource(R.string.cd_reload),
                    tint = textPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }

            IconButton(
                onClick = { showClearDialog = true },
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = stringResource(R.string.cd_clear_cookies),
                    tint = textMuted,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        if (progress in 1..99) {
            LinearProgressIndicator(
                progress = { progress / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
                color = accentColor,
                trackColor = surfaceColor
            )
        } else {
            HorizontalDivider(thickness = 1.dp, color = borderColor)
        }

        // Main WebView
        AndroidView(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            factory = { ctx ->
                createMainWebView(
                    context = ctx,
                    onProgress = { progress = it },
                    onPageState = { wv -> canGoBack = wv.canGoBack() },
                    onPopupCreated = { popupWebView = it },
                    onPopupClosed = { popupWebView = null }
                ).also { wv ->
                    webViewRef = wv
                    wv.loadUrl(selectedPlatform.url)
                }
            },
            update = { wv ->
                canGoBack = wv.canGoBack()
            }
        )

        // Status strip
        HorizontalDivider(thickness = 1.dp, color = borderColor)
        Text(
            text = statusText,
            color = textMuted,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .background(surfaceColor)
                .padding(horizontal = 12.dp, vertical = 5.dp)
        )

        // JS injection test controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(surfaceColor)
                .padding(start = 10.dp, end = 10.dp, bottom = 10.dp, top = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = {
                    val wv = webViewRef ?: return@OutlinedButton
                    wv.evaluateJavascript(JS_TEST_SCRIPT) { raw ->
                        val obj = parseJsObject(raw)
                        if (obj?.optBoolean("ok") == true) {
                            statusText = context.getString(
                                R.string.status_js_ok,
                                obj.optString("host"),
                                obj.optString("selector")
                            )
                        } else {
                            val err = obj?.optString("error").orEmpty().ifBlank { "unknown" }
                            statusText = context.getString(R.string.status_js_error, err)
                        }
                    }
                },
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.btn_js_test),
                    fontSize = 12.sp,
                    maxLines = 1
                )
            }

            Button(
                onClick = { filePicker.launch(arrayOf("*/*")) },
                modifier = Modifier.weight(1.15f),
                colors = ButtonDefaults.buttonColors(
                    containerColor = accentColor,
                    contentColor = Color(0xFF052E16)
                ),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.btn_inject_file),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }

            OutlinedButton(
                onClick = {
                    val wv = webViewRef ?: return@OutlinedButton
                    wv.evaluateJavascript(JS_READ_CODE_SCRIPT) { raw ->
                        val obj = parseJsObject(raw)
                        if (obj?.optBoolean("ok") == true) {
                            val count = obj.optInt("count", 0)
                            val code = obj.optString("code", "")
                            if (count > 0 && code.isNotEmpty()) {
                                extractedLength = code.length
                                extractedCode = code
                                statusText = context.getString(
                                    R.string.status_code_found,
                                    count,
                                    code.length
                                )
                            } else {
                                statusText = context.getString(R.string.status_code_none)
                            }
                        } else {
                            val err = obj?.optString("error").orEmpty().ifBlank { "unknown" }
                            statusText = context.getString(R.string.status_js_error, err)
                        }
                    }
                },
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.btn_read_code),
                    fontSize = 12.sp,
                    maxLines = 1
                )
            }
        }
    }

    // OAuth / popup WebView dialog
    val activePopup = popupWebView
    if (activePopup != null) {
        DisposableEffect(activePopup) {
            onDispose { activePopup.destroy() }
        }
        Dialog(
            onDismissRequest = { popupWebView = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(bgColor)
                    .systemBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(surfaceColor)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.popup_title),
                        color = textPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp
                    )
                    IconButton(onClick = { popupWebView = null }) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.cd_close),
                            tint = textPrimary
                        )
                    }
                }
                AndroidView(
                    factory = { activePopup },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            }
        }
    }

    // Clear session confirmation dialog
    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text(stringResource(R.string.dialog_clear_title)) },
            text = { Text(stringResource(R.string.dialog_clear_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearDialog = false
                        CookieManager.getInstance().removeAllCookies {
                            CookieManager.getInstance().flush()
                            webViewRef?.post {
                                webViewRef?.clearCache(true)
                                webViewRef?.loadUrl(selectedPlatform.url)
                                statusText = context.getString(R.string.status_cookies_cleared)
                            }
                        }
                    }
                ) {
                    Text(stringResource(R.string.btn_clear), color = Color(0xFFEF4444))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text(stringResource(R.string.btn_cancel))
                }
            }
        )
    }

    // Extracted code preview dialog
    val codeToShow = extractedCode
    if (codeToShow != null) {
        AlertDialog(
            onDismissRequest = { extractedCode = null },
            title = {
                Text(
                    text = stringResource(R.string.dialog_code_title, extractedLength),
                    fontSize = 15.sp
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF0A0A0C))
                        .verticalScroll(rememberScrollState())
                        .padding(10.dp)
                ) {
                    Text(
                        text = codeToShow,
                        color = Color(0xFFE4E4E7),
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(codeToShow))
                        statusText = context.getString(R.string.status_copied)
                        extractedCode = null
                    }
                ) {
                    Text(stringResource(R.string.btn_copy), color = accentColor)
                }
            },
            dismissButton = {
                TextButton(onClick = { extractedCode = null }) {
                    Text(stringResource(R.string.btn_close))
                }
            }
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
private fun configureWebViewSettings(webView: WebView) {
    webView.settings.apply {
        javaScriptEnabled = true
        domStorageEnabled = true
        databaseEnabled = true
        cacheMode = WebSettings.LOAD_DEFAULT
        loadWithOverviewMode = true
        useWideViewPort = true
        setSupportMultipleWindows(true)
        javaScriptCanOpenWindowsAutomatically = true
        // Strip WebView markers (; wv and Version/x.x) to reduce OAuth blocks
        userAgentString = userAgentString
            .replace("; wv", "")
            .replace(Regex("Version/\\d+(\\.\\d+)?\\s*"), "")
    }
    val cookies = CookieManager.getInstance()
    cookies.setAcceptCookie(true)
    cookies.setAcceptThirdPartyCookies(webView, true)
}

private fun allowInWebView(request: WebResourceRequest?): Boolean {
    val scheme = request?.url?.scheme?.lowercase().orEmpty()
    return scheme != "http" && scheme != "https" && scheme != "about"
}

private fun createMainWebView(
    context: Context,
    onProgress: (Int) -> Unit,
    onPageState: (WebView) -> Unit,
    onPopupCreated: (WebView) -> Unit,
    onPopupClosed: () -> Unit
): WebView {
    return WebView(context).apply {
        configureWebViewSettings(this)

        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                return allowInWebView(request)
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                CookieManager.getInstance().flush()
                if (view != null) onPageState(view)
            }
        }

        webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                onProgress(newProgress)
            }

            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message?
            ): Boolean {
                val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                val popup = WebView(context).apply {
                    configureWebViewSettings(this)
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            v: WebView?,
                            request: WebResourceRequest?
                        ): Boolean {
                            return allowInWebView(request)
                        }

                        override fun onPageFinished(v: WebView?, url: String?) {
                            super.onPageFinished(v, url)
                            CookieManager.getInstance().flush()
                        }
                    }
                    webChromeClient = object : WebChromeClient() {
                        override fun onCloseWindow(window: WebView?) {
                            onPopupClosed()
                        }
                    }
                }
                transport.webView = popup
                resultMsg.sendToTarget()
                onPopupCreated(popup)
                return true
            }
        }
    }
}

private fun readTextFromUri(context: Context, uri: Uri, maxChars: Int): PickedFile {
    var displayName = "file.txt"
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    val value = cursor.getString(idx)
                    if (!value.isNullOrBlank()) displayName = value
                }
            }
        }

    val sb = StringBuilder()
    var truncated = false
    context.contentResolver.openInputStream(uri)?.use { stream ->
        BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
            val buf = CharArray(4096)
            while (sb.length < maxChars) {
                val toRead = minOf(buf.size, maxChars - sb.length)
                val read = reader.read(buf, 0, toRead)
                if (read == -1) break
                sb.appendRange(buf, 0, read)
            }
            if (reader.read() != -1) {
                truncated = true
            }
        }
    } ?: error("Cannot open file stream")

    return PickedFile(displayName, sb.toString(), truncated)
}

private fun parseJsObject(raw: String?): JSONObject? {
    if (raw.isNullOrBlank() || raw == "null") return null
    return try {
        val unwrapped = when (val value = JSONTokener(raw).nextValue()) {
            is String -> value
            else -> raw
        }
        JSONObject(unwrapped)
    } catch (_: Exception) {
        null
    }
}

private val JS_TEST_SCRIPT = """
(function() {
  try {
    var selectors = [
      '#prompt-textarea',
      'div.ProseMirror[contenteditable="true"]',
      'div.ql-editor[contenteditable="true"]',
      'rich-textarea div[contenteditable="true"]',
      'textarea',
      'div[contenteditable="true"]'
    ];
    var foundSel = 'NOT FOUND';
    for (var i = 0; i < selectors.length; i++) {
      var el = document.querySelector(selectors[i]);
      if (el) { foundSel = selectors[i]; break; }
    }
    var old = document.getElementById('aidroid-poc-badge');
    if (old) old.remove();
    var badge = document.createElement('div');
    badge.id = 'aidroid-poc-badge';
    badge.textContent = 'aidroid JS OK • ' + foundSel;
    badge.style.cssText = 'position:fixed;top:12px;right:12px;z-index:2147483647;background:#10b981;color:#052e16;padding:6px 10px;border-radius:999px;font:600 12px/1.2 sans-serif;box-shadow:0 4px 12px rgba(0,0,0,0.4);';
    document.body.appendChild(badge);
    setTimeout(function() { if (badge.parentNode) badge.remove(); }, 3500);
    return JSON.stringify({
      ok: true,
      host: location.host || 'unknown',
      selector: foundSel
    });
  } catch (e) {
    return JSON.stringify({ ok: false, error: String(e) });
  }
})();
""".trimIndent()

private fun buildInjectScript(fileName: String, content: String): String {
    val payload = "--- File: $fileName ---\n$content\n"
    val quotedPayload = JSONObject.quote(payload)
    return """
    (function() {
      try {
        var text = $quotedPayload;
        var selectors = [
          '#prompt-textarea',
          'div.ProseMirror[contenteditable="true"]',
          'div.ql-editor[contenteditable="true"]',
          'rich-textarea div[contenteditable="true"]',
          'textarea',
          'div[contenteditable="true"]'
        ];
        var el = null;
        var matched = '';
        for (var i = 0; i < selectors.length; i++) {
          var candidate = document.querySelector(selectors[i]);
          if (candidate) {
            el = candidate;
            matched = selectors[i];
            break;
          }
        }
        if (!el) {
          return JSON.stringify({ ok: false, error: 'Input box not found' });
        }
        el.focus();
        var tag = (el.tagName || '').toUpperCase();
        if (tag === 'TEXTAREA' || tag === 'INPUT') {
          var proto = tag === 'TEXTAREA' ? window.HTMLTextAreaElement.prototype : window.HTMLInputElement.prototype;
          var setter = Object.getOwnPropertyDescriptor(proto, 'value').set;
          var prev = el.value || '';
          setter.call(el, prev + text);
          el.dispatchEvent(new Event('input', { bubbles: true }));
          el.dispatchEvent(new Event('change', { bubbles: true }));
          return JSON.stringify({ ok: true, selector: matched, method: 'value-setter' });
        }
        var ok = false;
        try {
          ok = document.execCommand('insertText', false, text);
        } catch (ignored) {}
        if (!ok) {
          el.innerText = (el.innerText || '') + text;
          el.dispatchEvent(new InputEvent('input', { bubbles: true, inputType: 'insertText', data: text }));
        }
        return JSON.stringify({ ok: true, selector: matched, method: ok ? 'execCommand' : 'innerText' });
      } catch (e) {
        return JSON.stringify({ ok: false, error: String(e) });
      }
    })();
    """.trimIndent()
}

private val JS_READ_CODE_SCRIPT = """
(function() {
  try {
    var nodes = document.querySelectorAll('pre code, code-block code, pre');
    var blocks = [];
    for (var i = 0; i < nodes.length; i++) {
      var n = nodes[i];
      if (n.tagName === 'PRE' && n.querySelector('code')) continue;
      var txt = (n.innerText || n.textContent || '').trim();
      if (txt.length > 0) blocks.push(txt);
    }
    if (blocks.length === 0) {
      return JSON.stringify({ ok: true, count: 0, code: '' });
    }
    return JSON.stringify({
      ok: true,
      count: blocks.length,
      code: blocks[blocks.length - 1]
    });
  } catch (e) {
    return JSON.stringify({ ok: false, error: String(e) });
  }
})();
""".trimIndent()
