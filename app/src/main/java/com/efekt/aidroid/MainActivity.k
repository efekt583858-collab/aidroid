package com.efekt.aidroid

import android.annotation.SuppressLint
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

        // Çerezleri ve üçüncü parti çerezleri global olarak aç (Giriş için kritik)
        CookieManager.getInstance().setAcceptCookie(true)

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

        // Dosya seçici (WebView içindeki dosya yükleme butonları ve 'Dosya Aktar' için)
        val fileChooserLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenMultipleDocuments()
        ) { uris ->
            if (uris.isNotEmpty()) {
                filePathCallback?.onReceiveValue(uris.toTypedArray())
            } else {
                filePathCallback?.onReceiveValue(null)
            }
            filePathCallback = null
        }

        Column(modifier = Modifier.fillMaxSize()) {
            // 1. Sekme Çubuğu
            TabRow(selectedTabIndex = selectedTabIndex) {
                urls.forEachIndexed { index, (title, _) ->
                    Tab(
                        selected = selectedTabIndex == index,
                        onClick = {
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
                        // Sayfadaki son kod bloğunu okuma denemesi
                        val jsReadCode = """
                            (function() {
                                const codes = document.querySelectorAll('pre code');
                                if (codes.length > 0) return codes[codes.length - 1].innerText;
                                return 'Kod bloğu bulunamadı.';
                            })();
                        """.trimIndent()
                        webViewRef?.evaluateJavascript(jsReadCode) { result ->
                            val preview = result?.take(120) ?: "Boş"
                            Toast.makeText(context, "Kod: $preview", Toast.LENGTH_LONG).show()
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Kodu Oku")
                }

                Button(
                    onClick = {
                        fileChooserLauncher.launch(arrayOf("*/*"))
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

                        // Üçüncü parti çerezleri bu WebView için de aç
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

                        settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            databaseEnabled = true
                            javaScriptCanOpenWindowsAutomatically = true
                            setSupportMultipleWindows(true) // OAuth pop-up'ları için önemli
                            useWideViewPort = true
                            loadWithOverviewMode = true
                            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE

                            // Kritik: 'wv' ibaresini kaldırıp standart mobil Chrome User-Agent'ı kullan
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
                                // Tüm http/https yönlendirmelerini WebView içinde tut
                                return if (url.startsWith("http://") || url.startsWith("https://")) {
                                    false
                                } else {
                                    true
                                }
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                super.onPageFinished(view, url)
                                CookieManager.getInstance().flush() // Oturum çerezlerini diske kaydet
                            }
                        }

                        webChromeClient = object : WebChromeClient() {
                            // Dosya yükleme butonlarına tıklandığında çalışır
                            override fun onShowFileChooser(
                                webView: WebView?,
                                filePathCallback: ValueCallback<Array<Uri>>?,
                                fileChooserParams: FileChooserParams?
                            ): Boolean {
                                this@MainActivity.filePathCallback?.onReceiveValue(null)
                                this@MainActivity.filePathCallback = filePathCallback
                                fileChooserLauncher.launch(arrayOf("*/*"))
                                return true
                            }

                            // Google / Apple gibi yeni pencere açan giriş (OAuth) akışlarını aynı WebView'a yönlendir
                            override fun onCreateWindow(
                                view: WebView?,
                                isDialog: Boolean,
                                isUserGesture: Boolean,
                                resultMsg: Message?
                            ): Boolean {
                                val newWebView = WebView(ctx)
                                newWebView.webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(
                                        v: WebView?,
                                        request: WebResourceRequest?
                                    ): Boolean {
                                        view?.loadUrl(request?.url.toString())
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
