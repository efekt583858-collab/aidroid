package com.efekt.aidroid

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Message
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

class MainActivity : ComponentActivity() {

    private var filePathCallback: ValueCallback<Array<Uri>>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        CookieManager.getInstance().setAcceptCookie(true)
        WebView.setWebContentsDebuggingEnabled(true)

        setContent {
            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AiDroidPoCScreen()
                }
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    @Composable
    fun AiDroidPoCScreen() {
        val context = LocalContext.current
        val urls = listOf(
            "ChatGPT" to "https://chatgpt.com",
            "Claude" to "https://claude.ai",
            "Gemini" to "https://gemini.google.com"
        )
        var selectedTabIndex by remember { mutableIntStateOf(0) }
        var webViewRef by remember { mutableStateOf<WebView?>(null) }

        // WebView <input type="file"> ile tam uyumlu Intent launcher
        val fileChooserLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.StartActivityForResult()
        ) { result ->
            val callback = filePathCallback
            if (callback != null) {
                val results = WebChromeClient.FileChooserParams.parseResult(
                    result.resultCode,
                    result.data
                )
                callback.onReceiveValue(results)
                filePathCallback = null
            }
        }

        Column(modifier = Modifier.fillMaxSize()) {
            // 1. Sekme Çubuğu
            TabRow(selectedTabIndex = selectedTabIndex) {
                urls.forEachIndexed { index, (title, _) ->
                    Tab(
                        selected = selectedTabIndex == index,
                        onClick = {
                            CookieManager.getInstance().flush()
                            selectedTabIndex = index
                            webViewRef?.loadUrl(urls[index].second)
                        },
                        text = { Text(title) }
                    )
                }
            }

            // 2. PoC Aksiyon Butonları
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        webViewRef?.evaluateJavascript(
                            "alert('aidroid JS Köprüsü Çalışıyor! URL: ' + window.location.href);"
                        ) { result ->
                            Toast.makeText(context, "JS Yanıt: $result", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("JS Test")
                }

                Button(
                    onClick = {
                        // Son kod bloğunu bul, JSON kaçışlarını temizle ve Android panosuna kopyala
                        val jsReadCode = """
                            (function() {
                                const codes = document.querySelectorAll('pre code, pre');
                                if (codes.length > 0) return codes[codes.length - 1].innerText;
                                return '';
                            })();
                        """.trimIndent()
                        webViewRef?.evaluateJavascript(jsReadCode) { rawResult ->
                            if (rawResult.isNullOrEmpty() || rawResult == "null" || rawResult == "\"\"") {
                                Toast.makeText(context, "Kod bloğu bulunamadı.", Toast.LENGTH_SHORT).show()
                            } else {
                                // evaluateJavascript çıktısı JSON string olarak gelir, onu çözelim
                                val cleanCode = org.json.JSONTokener(rawResult).nextValue().toString()
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                val clip = ClipData.newPlainText("aidroid_code", cleanCode)
                                clipboard.setPrimaryClip(clip)
                                Toast.makeText(context, "Kod panoya kopyalandı (${cleanCode.length} karakter)", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Kodu Kopyala")
                }

                Button(
                    onClick = {
                        // Sayfadaki dosya input'unu tetikle
                        val jsTriggerFile = """
                            (function() {
                                const input = document.querySelector('input[type="file"]');
                                if (input) { input.click(); return 'OK'; }
                                return 'NOT_FOUND';
                            })();
                        """.trimIndent()
                        webViewRef?.evaluateJavascript(jsTriggerFile) { res ->
                            if (res != "\"OK\"") {
                                Toast.makeText(context, "Önce sitedeki ataş/dosya butonuna bas", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Dosya")
                }
            }

            // 3. WebView Alanı
            AndroidView(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                factory = { ctx ->
                    WebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )

                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

                        settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            databaseEnabled = true
                            allowFileAccess = true
                            allowContentAccess = true
                            javaScriptCanOpenWindowsAutomatically = true
                            setSupportMultipleWindows(true)
                            useWideViewPort = true
                            loadWithOverviewMode = true
                            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                            cacheMode = WebSettings.LOAD_DEFAULT

                            val defaultUA = userAgentString
                            userAgentString = defaultUA
                                .replace("; wv", "")
                                .replace(Regex("Version/\\d+\\.\\d+ "), "")
                        }

                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean {
                                val url = request?.url?.toString() ?: return false
                                return if (url.startsWith("http://") || url.startsWith("https://")) {
                                    false
                                } else {
                                    true
                                }
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                super.onPageFinished(view, url)
                                CookieManager.getInstance().flush()
                            }
                        }

                        webChromeClient = object : WebChromeClient() {
                            override fun onShowFileChooser(
                                webView: WebView?,
                                filePathCallback: ValueCallback<Array<Uri>>?,
                                fileChooserParams: FileChooserParams?
                            ): Boolean {
                                this@MainActivity.filePathCallback?.onReceiveValue(null)
                                this@MainActivity.filePathCallback = filePathCallback

                                val intent = fileChooserParams?.createIntent() ?: Intent(Intent.ACTION_GET_CONTENT).apply {
                                    addCategory(Intent.CATEGORY_OPENABLE)
                                    type = "*/*"
                                }
                                return try {
                                    fileChooserLauncher.launch(intent)
                                    true
                                } catch (e: Exception) {
                                    this@MainActivity.filePathCallback = null
                                    Toast.makeText(ctx, "Dosya seçici açılamadı", Toast.LENGTH_SHORT).show()
                                    false
                                }
                            }

                            override fun onCreateWindow(
                                view: WebView?,
                                isDialog: Boolean,
                                isUserGesture: Boolean,
                                resultMsg: Message?
                            ): Boolean {
                                val newWebView = WebView(ctx).apply {
                                    settings.javaScriptEnabled = true
                                    settings.domStorageEnabled = true
                                }
                                newWebView.webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(
                                        v: WebView?,
                                        request: WebResourceRequest?
                                    ): Boolean {
                                        val targetUrl = request?.url?.toString()
                                        if (!targetUrl.isNullOrEmpty()) {
                                            view?.loadUrl(targetUrl)
                                        }
                                        return true
                                    }
                                }
                                val transport = resultMsg?.obj as? WebView.WebViewTransport
                                transport?.webView = newWebView
                                resultMsg?.sendToTarget()
                                return true
                            }
                        }

                        loadUrl(urls[selectedTabIndex].second)
                        webViewRef = this
                    }
                }
            )
        }
    }
}
