package com.efekt.aidroid

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import android.webkit.WebChromeClient
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.Locale

data class BridgeFileMeta(
    val uri: Uri,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long
)

data class BridgeTextResult(
    val ok: Boolean,
    val displayName: String = "",
    val text: String = "",
    val truncated: Boolean = false,
    val isBinary: Boolean = false,
    val error: String? = null
)

data class BridgeSaveResult(
    val ok: Boolean,
    val uri: Uri? = null,
    val displayName: String = "",
    val bytesWritten: Int = 0,
    val alreadyExists: Boolean = false,
    val error: String? = null
)

data class BridgeEntry(
    val documentId: String,
    val uri: Uri,
    val name: String,
    val mimeType: String,
    val sizeBytes: Long,
    val isDirectory: Boolean
)

/**
 * AiProviders.kt ve WebViewBridge.kt ile uyumlu,
 * MainActivity.kt içerisindeki dosya/pano/SAF çalışma alanı işlemlerini
 * tek bir modülde toplayan FileBridge katmanı.
 */
object FileBridge {

    const val MAX_SINGLE_FILE_BYTES = 200_000
    const val MAX_PROMPT_INJECT_CHARS = 45_000
    const val DEFAULT_SHARE_SUBDIR = "aidroid_exports"

    private const val BINARY_CHECK_BYTES = 2048
    private const val COPY_BUFFER_SIZE = 4096

    val IGNORED_DIRS = setOf(
        ".git", "build", ".gradle", "node_modules", ".idea", "__pycache__", ".godot", ".kotlin"
    )

    val BINARY_EXTENSIONS = setOf(
        "png", "jpg", "jpeg", "webp", "gif", "bmp", "ico",
        "mp3", "wav", "ogg", "flac", "m4a",
        "mp4", "mkv", "avi", "mov", "webm",
        "zip", "rar", "7z", "tar", "gz",
        "apk", "aab", "dex", "class", "jar", "so",
        "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx",
        "ttf", "otf", "woff", "woff2", "bin"
    )

    // -------------------------------------------------------------------------
    // WebView <input type="file"> (WebViewBridge.kt uyumlu)
    // -------------------------------------------------------------------------

    /**
     * WebViewBridgeCallbacks.onFileChooserRequested içinde gelen FileChooserParams
     * değerine göre sistem dosya seçici Intent'i üretir.
     */
    fun buildFileChooserIntent(
        params: WebChromeClient.FileChooserParams?,
        chooserTitle: String = "Dosya Seç"
    ): Intent {
        val acceptMimes = params?.acceptTypes
            ?.map { it.trim() }
            ?.filter { it.isNotBlank() }
            ?.mapNotNull { normalizeAcceptTokenToMime(it) }
            ?.distinct()
            ?: emptyList()

        val allowMultiple = params?.mode == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE

        val contentIntent = Intent(Intent.ACTION_GET_CONTENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            when {
                acceptMimes.size == 1 -> type = acceptMimes[0]
                acceptMimes.size > 1 -> {
                    type = "*/*"
                    putExtra(Intent.EXTRA_MIME_TYPES, acceptMimes.toTypedArray())
                }
                else -> type = "*/*"
            }
            if (allowMultiple) {
                putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            }
        }
        return Intent.createChooser(contentIntent, chooserTitle)
    }

    /**
     * ActivityResult sonucunu WebViewBridge.deliverFileChooserResult(...)
     * metodunun beklediği Uri[] dizisine dönüştürür.
     */
    fun parseFileChooserResult(resultCode: Int, data: Intent?): Array<Uri>? {
        if (resultCode != android.app.Activity.RESULT_OK || data == null) return null
        val clip = data.clipData
        if (clip != null && clip.itemCount > 0) {
            return Array(clip.itemCount) { index -> clip.getItemAt(index).uri }
        }
        val single = data.data
        if (single != null) {
            return arrayOf(single)
        }
        return runCatching {
            WebChromeClient.FileChooserParams.parseResult(resultCode, data)
        }.getOrNull()
    }

    // -------------------------------------------------------------------------
    // Pano (Clipboard)
    // -------------------------------------------------------------------------

    fun copyToClipboard(context: Context, label: String, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    fun readClipboardText(context: Context): String {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = clipboard.primaryClip ?: return ""
        if (clip.itemCount == 0) return ""
        return clip.getItemAt(0).coerceToText(context)?.toString().orEmpty()
    }

    // -------------------------------------------------------------------------
    // Dosya bilgisi ve metin okuma
    // -------------------------------------------------------------------------

    fun getDisplayName(context: Context, uri: Uri): String {
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
            ?: uri.lastPathSegment?.substringAfterLast('/')
            ?: "file.txt"
    }

    fun getFileMeta(context: Context, uri: Uri): BridgeFileMeta {
        var name = uri.lastPathSegment?.substringAfterLast('/') ?: "file.txt"
        var size = 0L
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                        name = cursor.getString(nameIdx)
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        size = cursor.getLong(sizeIdx)
                    }
                }
            }
        }
        val mime = context.contentResolver.getType(uri)
            ?.takeIf { it.isNotBlank() }
            ?: guessMimeFromFileName(name)
        return BridgeFileMeta(uri = uri, displayName = name, mimeType = mime, sizeBytes = size)
    }

    fun readTextFromUri(
        context: Context,
        uri: Uri,
        maxBytes: Int = MAX_SINGLE_FILE_BYTES
    ): BridgeTextResult {
        val displayName = getDisplayName(context, uri)
        if (isLikelyBinaryName(displayName)) {
            return BridgeTextResult(
                ok = false,
                displayName = displayName,
                isBinary = true,
                error = "İkili (binary) dosya metin olarak okunamaz."
            )
        }
        return runCatching {
            val stream: InputStream = context.contentResolver.openInputStream(uri)
                ?: return BridgeTextResult(
                    ok = false,
                    displayName = displayName,
                    error = "Dosya akışı açılamadı."
                )
            val out = ByteArrayOutputStream()
            var truncated = false
            stream.use { input ->
                val buffer = ByteArray(COPY_BUFFER_SIZE)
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
            }
            val bytes = out.toByteArray()
            val checkLen = minOf(bytes.size, BINARY_CHECK_BYTES)
            for (i in 0 until checkLen) {
                if (bytes[i] == 0.toByte()) {
                    return BridgeTextResult(
                        ok = false,
                        displayName = displayName,
                        isBinary = true,
                        error = "Dosya içeriği metin değil (binary)."
                    )
                }
            }
            BridgeTextResult(
                ok = true,
                displayName = displayName,
                text = String(bytes, Charsets.UTF_8),
                truncated = truncated
            )
        }.getOrElse { error ->
            BridgeTextResult(
                ok = false,
                displayName = displayName,
                error = error.message ?: "Okuma hatası"
            )
        }
    }

    suspend fun readTextFromUriAsync(
        context: Context,
        uri: Uri,
        maxBytes: Int = MAX_SINGLE_FILE_BYTES
    ): BridgeTextResult = withContext(Dispatchers.IO) {
        readTextFromUri(context, uri, maxBytes)
    }

    // -------------------------------------------------------------------------
    // Prompt biçimlendirme (WebViewBridge.injectPrompt ile doğrudan kullanım)
    // -------------------------------------------------------------------------

    fun formatCodeBlockForPrompt(
        fileName: String,
        content: String,
        truncated: Boolean = false,
        isTurkish: Boolean = true
    ): String {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        val prefix = if (isTurkish) "Dosya" else "File"
        val notice = if (truncated) {
            if (isTurkish) {
                "\n... [kırpıldı: ilk $MAX_SINGLE_FILE_BYTES bayt]"
            } else {
                "\n... [truncated: first $MAX_SINGLE_FILE_BYTES bytes]"
            }
        } else {
            ""
        }
        return "$prefix: $fileName\n```$ext\n$content$notice\n```"
    }

    fun buildMultiFilePromptPayload(
        context: Context,
        entries: List<BridgeEntry>,
        isTurkish: Boolean = true,
        maxTotalChars: Int = MAX_PROMPT_INJECT_CHARS
    ): Pair<String, Boolean> {
        val parts = mutableListOf<String>()
        var totalChars = 0
        var truncatedAny = false

        for (entry in entries) {
            if (entry.isDirectory || isLikelyBinaryName(entry.name)) continue
            if (totalChars >= maxTotalChars) {
                truncatedAny = true
                break
            }
            val result = readTextFromUri(context, entry.uri)
            if (!result.ok || result.text.isBlank()) continue
            val block = formatCodeBlockForPrompt(
                fileName = entry.name,
                content = result.text,
                truncated = result.truncated,
                isTurkish = isTurkish
            )
            val remaining = maxTotalChars - totalChars
            if (block.length > remaining) {
                parts.add(block.take(remaining))
                truncatedAny = true
                break
            }
            parts.add(block)
            totalChars += block.length + 2
            if (result.truncated) truncatedAny = true
        }
        return parts.joinToString("\n\n") to truncatedAny
    }

    // -------------------------------------------------------------------------
    // SAF Çalışma Alanı (Workspace) ve Dosya Kaydetme
    // -------------------------------------------------------------------------

    fun persistTreePermission(context: Context, treeUri: Uri): Boolean {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        return runCatching {
            context.contentResolver.takePersistableUriPermission(treeUri, flags)
            true
        }.getOrDefault(false)
    }

    fun listDirectory(
        context: Context,
        treeUri: Uri,
        dirDocId: String,
        includeIgnored: Boolean = false
    ): List<BridgeEntry> {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, dirDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE
        )
        val items = mutableListOf<BridgeEntry>()
        runCatching {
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
                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                    items.add(
                        BridgeEntry(
                            documentId = docId,
                            uri = docUri,
                            name = name,
                            mimeType = mime,
                            sizeBytes = size,
                            isDirectory = isDir
                        )
                    )
                }
            }
        }
        return items.sortedWith(
            compareBy<BridgeEntry>({ !it.isDirectory }, { it.name.lowercase(Locale.ROOT) })
        )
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
    ): BridgeEntry? {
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
    ): BridgeSaveResult {
        val safeName = sanitizeFileName(fileName)
        val existing = findChildByName(context, treeUri, parentDocId, safeName)
        if (existing != null && !overwriteExisting) {
            return BridgeSaveResult(
                ok = false,
                uri = existing.uri,
                displayName = safeName,
                alreadyExists = true,
                error = "Aynı isimde dosya zaten var."
            )
        }
        return runCatching {
            val targetUri: Uri = if (existing != null) {
                existing.uri
            } else {
                val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
                val mime = guessMimeFromFileName(safeName)
                DocumentsContract.createDocument(context.contentResolver, parentUri, mime, safeName)
                    ?: throw IllegalStateException("Dosya oluşturulamadı.")
            }
            val bytes = content.toByteArray(Charsets.UTF_8)
            val stream = runCatching {
                context.contentResolver.openOutputStream(targetUri, "wt")
            }.getOrNull() ?: context.contentResolver.openOutputStream(targetUri, "w")
                ?: throw IllegalStateException("Çıkış akışı açılamadı.")
            stream.use { out ->
                out.write(bytes)
                out.flush()
            }
            BridgeSaveResult(
                ok = true,
                uri = targetUri,
                displayName = safeName,
                bytesWritten = bytes.size
            )
        }.getOrElse { error ->
            BridgeSaveResult(
                ok = false,
                displayName = safeName,
                error = error.message ?: "Yazma hatası"
            )
        }
    }

    fun writeTextToUri(context: Context, uri: Uri, content: String): BridgeSaveResult {
        val name = getDisplayName(context, uri)
        return runCatching {
            val bytes = content.toByteArray(Charsets.UTF_8)
            val stream = runCatching {
                context.contentResolver.openOutputStream(uri, "wt")
            }.getOrNull() ?: context.contentResolver.openOutputStream(uri, "w")
                ?: throw IllegalStateException("Çıkış akışı açılamadı.")
            stream.use { out ->
                out.write(bytes)
                out.flush()
            }
            BridgeSaveResult(
                ok = true,
                uri = uri,
                displayName = name,
                bytesWritten = bytes.size
            )
        }.getOrElse { error ->
            BridgeSaveResult(
                ok = false,
                uri = uri,
                displayName = name,
                error = error.message ?: "Yazma hatası"
            )
        }
    }

    /**
     * Önbellekte geçici dosya oluşturup FileProvider URI döndürür (paylaşım / dışa aktarım için).
     */
    fun exportToCacheFile(
        context: Context,
        fileName: String,
        content: String,
        subDir: String = DEFAULT_SHARE_SUBDIR
    ): Uri {
        val dir = File(context.cacheDir, subDir).apply { if (!exists()) mkdirs() }
        val file = File(dir, sanitizeFileName(fileName))
        FileOutputStream(file).use { out ->
            out.write(content.toByteArray(Charsets.UTF_8))
            out.flush()
        }
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    // -------------------------------------------------------------------------
    // Yardımcı metotlar
    // -------------------------------------------------------------------------

    fun isLikelyBinaryName(name: String): Boolean {
        val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return ext in BINARY_EXTENSIONS
    }

    fun guessMimeFromFileName(fileName: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return when (ext) {
            "kt", "kts", "java", "py", "js", "ts", "tsx", "jsx", "gd",
            "c", "cpp", "h", "cs", "rs", "go", "sh", "txt", "md", "gradle", "toml", "ini" -> "text/plain"
            "html", "htm" -> "text/html"
            "css" -> "text/css"
            "json" -> "application/json"
            "xml" -> "text/xml"
            "yaml", "yml" -> "text/plain"
            "csv" -> "text/csv"
            else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "text/plain"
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

    fun sanitizeFileName(rawName: String): String {
        val cleaned = rawName.trim()
            .replace(Regex("""[\\/:*?"<>|]"""), "_")
            .trim('.')
        return cleaned.ifBlank { "file.txt" }
    }

    private fun normalizeAcceptTokenToMime(token: String): String? {
        val clean = token.trim().lowercase(Locale.ROOT)
        if (clean.contains("/") && clean.length > 2) return clean
        if (clean.startsWith(".")) {
            val ext = clean.removePrefix(".")
            return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
        }
        return null
    }
}
