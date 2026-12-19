aidroid_screen_kt = r'''package com.efekt.aidroid

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

// =============================================================================
// Theme & Palette (OLED-friendly dark high-contrast aesthetic)
// =============================================================================

object AiDroidPalette {
    val Background = Color(0xFF090B10)
    val Surface = Color(0xFF10141C)
    val SurfaceElevated = Color(0xFF161C27)
    val SurfaceCard = Color(0xFF1A2130)
    val SurfaceInput = Color(0xFF0D1118)
    val Hairline = Color(0xFF252E3F)
    val HairlineSoft = Color(0xFF1C2331)

    val TextPrimary = Color(0xFFF1F5F9)
    val TextSecondary = Color(0xFF9AA6BA)
    val TextMuted = Color(0xFF6B778D)

    val Success = Color(0xFF22C55E)
    val SuccessBg = Color(0xFF0F291E)
    val Warning = Color(0xFFF59E0B)
    val WarningBg = Color(0xFF2B200B)
    val Danger = Color(0xFFEF4444)
    val DangerBg = Color(0xFF2D1418)
    val Info = Color(0xFF38BDF8)
    val DefaultAccent = Color(0xFF6366F1)
}

private fun parseColorHex(hex: String, fallback: Color = AiDroidPalette.DefaultAccent): Color {
    return runCatching {
        Color(android.graphics.Color.parseColor(hex.trim()))
    }.getOrDefault(fallback)
}

// =============================================================================
// Decoupled UI State & Callback Contracts
// (AiProviders.kt ve WebViewBridge.kt MainActivity üzerinden doğrudan bağlanır)
// =============================================================================

@Immutable
data class AiDroidProviderItem(
    val id: String,
    val displayName: String,
    val shortLabel: String,
    val homeUrl: String,
    val accentColorHex: String = "#6366F1"
)

@Immutable
data class AiDroidTabItem(
    val id: String,
    val providerId: String,
    val title: String,
    val url: String = "",
    val isLoading: Boolean = false,
    val progress: Float = 0f,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val desktopMode: Boolean = false,
    val lastError: String? = null
)

@Immutable
data class AiDroidCodeBlock(
    val id: String,
    val index: Int,
    val language: String,
    val suggestedFileName: String,
    val code: String,
    val detectedPathHint: String? = null
) {
    val lineCount: Int get() = if (code.isEmpty()) 0 else code.count { it == '\n' } + 1
    val byteSize: Int get() = code.toByteArray(Charsets.UTF_8).size

    companion object {
        fun fromRaw(
            index: Int,
            language: String,
            code: String,
            id: String = "block_${index}_${code.hashCode()}"
        ): AiDroidCodeBlock {
            val detected = detectCodeFileName(code, language, index)
            return AiDroidCodeBlock(
                id = id,
                index = index,
                language = language.ifBlank { "text" },
                suggestedFileName = detected.fileName,
                code = code,
                detectedPathHint = detected.pathHint
            )
        }
    }
}

enum class AiDroidLogLevel {
    INFO, WARN, ERROR, JS
}

@Immutable
data class AiDroidLogEntry(
    val id: String,
    val timestamp: String,
    val level: AiDroidLogLevel,
    val source: String,
    val message: String
)

@Immutable
data class AiDroidPromptTemplate(
    val id: String,
    val labelTr: String,
    val labelEn: String,
    val bodyTr: String,
    val bodyEn: String
)

@Immutable
data class AiDroidScreenState(
    val providers: List<AiDroidProviderItem> = emptyList(),
    val activeProviderId: String = "",
    val tabs: List<AiDroidTabItem> = emptyList(),
    val activeTabId: String = "",
    val extractedBlocks: List<AiDroidCodeBlock> = emptyList(),
    val isExtractingCode: Boolean = false,
    val consoleLogs: List<AiDroidLogEntry> = emptyList(),
    val workspaceTreeUri: Uri? = null,
    val workspaceRootDocId: String? = null,
    val isTurkish: Boolean = true,
    val isToolbarCollapsed: Boolean = false,
    val bridgeConnected: Boolean = true,
    val appSubtitle: String = "aidroid"
) {
    val activeProvider: AiDroidProviderItem?
        get() = providers.firstOrNull { it.id == activeProviderId } ?: providers.firstOrNull()

    val activeTab: AiDroidTabItem?
        get() = tabs.firstOrNull { it.id == activeTabId }
            ?: tabs.firstOrNull { it.providerId == activeProvider?.id }
            ?: tabs.firstOrNull()
}

data class AiDroidScreenCallbacks(
    val onSelectProvider: (providerId: String) -> Unit = {},
    val onSelectTab: (tabId: String) -> Unit = {},
    val onNewTab: (providerId: String) -> Unit = {},
    val onCloseTab: (tabId: String) -> Unit = {},
    val onGoBack: () -> Unit = {},
    val onGoForward: () -> Unit = {},
    val onReload: () -> Unit = {},
    val onGoHome: () -> Unit = {},
    val onNavigateUrl: (url: String) -> Unit = {},
    val onToggleDesktopMode: (enabled: Boolean) -> Unit = {},
    val onInjectPrompt: (prompt: String, autoSend: Boolean) -> Unit = { _, _ -> },
    val onRequestExtractCodeBlocks: () -> Unit = {},
    val onTestJsBridge: () -> Unit = {},
    val onClearConsoleLogs: () -> Unit = {},
    val onWorkspaceConnected: (treeUri: Uri, rootDocId: String) -> Unit = { _, _ -> },
    val onWorkspaceDisconnected: () -> Unit = {},
    val onToggleLanguage: (isTurkish: Boolean) -> Unit = {},
    val onToggleToolbarCollapsed: (collapsed: Boolean) -> Unit = {},
    val onOpenExternalBrowser: (url: String) -> Unit = {},
    val onStatusMessage: ((message: String) -> Unit)? = null
)

object AiDroidDefaults {
    val templates: List<AiDroidPromptTemplate> = listOf(
        AiDroidPromptTemplate(
            id = "full_file",
            labelTr = "Tam Dosya Ver",
            labelEn = "Full File",
            bodyTr = "Lütfen kısaltma yapmadan ve '... existing code ...' bırakmadan dosyanın eksiksiz tam halini tek bir kod bloğunda ver. İlk satıra dosya adını yorum olarak yaz.",
            bodyEn = "Please return the complete file inside a single code block without omissions or placeholders. Put the filename as a comment on the first line."
        ),
        AiDroidPromptTemplate(
            id = "debug_fix",
            labelTr = "Hata Çöz",
            labelEn = "Debug Fix",
            bodyTr = "Aşağıdaki derleme/çalışma zamanı hatasının kök nedenini bul ve sadece gereken temiz düzeltmeyi uygula:\n\n",
            bodyEn = "Find the root cause of the build/runtime error below and apply the cleanest fix:\n\n"
        ),
        AiDroidPromptTemplate(
            id = "code_review",
            labelTr = "İncele & Hızlandır",
            labelEn = "Review",
            bodyTr = "Bu kodu bellek, çökme riski, null güvenliği ve mobil performans açısından incele; somut sorunları madde madde çıkar ve düzeltilmiş halini ver.",
            bodyEn = "Review this code for crash risks, null safety, memory leaks, and mobile performance; list concrete issues and provide the fixed version."
        ),
        AiDroidPromptTemplate(
            id = "checkpoint",
            labelTr = "Bağlam Özeti",
            labelEn = "Checkpoint",
            bodyTr = "Olası oturum sıfırlamasına karşı şu anki proje durumunu, kesinleşen dosya/metot adlarını, tamamlananları ve sıradaki tek adımı kompakt bir özet olarak yaz.",
            bodyEn = "Write a compact checkpoint summary covering current project state, confirmed file/method names, completed work, and the single next step."
        ),
        AiDroidPromptTemplate(
            id = "gha_check",
            labelTr = "CI/Build Kontrol",
            labelEn = "CI Check",
            bodyTr = "Bu Kotlin/Jetpack Compose kodunu GitHub Actions Debug APK derlemesi açısından kontrol et: eksik import, deprecated API, sürüm uyuşmazlığı veya tip hatası var mı?",
            bodyEn = "Audit this Kotlin/Jetpack Compose code for GitHub Actions Debug APK compilation: check missing imports, deprecated APIs, version mismatches, and type errors."
        )
    )
}

// =============================================================================
// Internal UI Helper Models
// =============================================================================

private enum class ActiveSheet {
    NONE, TABS, FILES, PROMPT, CODES, TOOLS
}

private enum class FilesSheetTab {
    QUICK, WORKSPACE
}

private data class WorkspaceBreadcrumb(
    val docId: String,
    val label: String
)

private data class PendingConflictSave(
    val fileName: String,
    val content: String,
    val targetDocId: String,
    val treeUri: Uri
)

private data class RenameSaveDraft(
    val initialName: String,
    val content: String
)

private data class FilePreviewData(
    val title: String,
    val subtitle: String,
    val content: String,
    val truncated: Boolean,
    val uri: Uri?
)

private data class BatchSaveSummary(
    val savedNames: List<String>,
    val skippedNames: List<String>,
    val failedPairs: List<Pair<String, String>>
)

private data class DetectedFileInfo(
    val fileName: String,
    val pathHint: String?
)

// =============================================================================
// Main Composable
// =============================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiDroidScreen(
    state: AiDroidScreenState,
    callbacks: AiDroidScreenCallbacks,
    modifier: Modifier = Modifier,
    webViewContent: @Composable (provider: AiDroidProviderItem?, tab: AiDroidTabItem?) -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val isTr = state.isTurkish

    val activeProvider = state.activeProvider
    val activeTab = state.activeTab
    val accentColor by animateColorAsState(
        targetValue = parseColorHex(activeProvider?.accentColorHex ?: "#6366F1"),
        animationSpec = tween(260),
        label = "providerAccent"
    )

    // Sheet & dialog state
    var activeSheet by remember { mutableStateOf(ActiveSheet.NONE) }
    var filesSheetTab by remember { mutableStateOf(FilesSheetTab.QUICK) }

    // Inline feedback banner (positioned safely above bottom dock)
    var toastText by remember { mutableStateOf<String?>(null) }
    var toastIsError by remember { mutableStateOf(false) }
    var toastVersion by remember { mutableStateOf(0) }

    fun notify(message: String, isError: Boolean = false) {
        toastText = message
        toastIsError = isError
        toastVersion += 1
        callbacks.onStatusMessage?.invoke(message)
    }

    LaunchedEffect(toastVersion) {
        if (toastText != null) {
            delay(3200)
            toastText = null
        }
    }

    // Prompt draft persists across sheet opens/closes
    var promptDraft by rememberSaveable { mutableStateOf("") }
    var autoSendPrompt by rememberSaveable { mutableStateOf(false) }

    // Workspace browser state keyed to active tree URI & root docId
    val treeUri = state.workspaceTreeUri
    val rootDocId = state.workspaceRootDocId
    var currentDirDocId by remember(treeUri, rootDocId) { mutableStateOf(rootDocId) }
    var breadcrumbs by remember(treeUri, rootDocId) {
        mutableStateOf(
            if (rootDocId != null) {
                listOf(WorkspaceBreadcrumb(rootDocId, FileBridge.prettyTreePath(rootDocId).ifBlank { "/" }))
            } else {
                emptyList()
            }
        )
    }
    var workspaceEntries by remember(treeUri, rootDocId) { mutableStateOf<List<BridgeEntry>>(emptyList()) }
    var workspaceLoading by remember { mutableStateOf(false) }
    var workspaceError by remember { mutableStateOf<String?>(null) }
    var workspaceSearch by remember { mutableStateOf("") }
    var showIgnoredFiles by remember { mutableStateOf(false) }
    var selectedDocIds by remember(treeUri, rootDocId) { mutableStateOf<Set<String>>(emptySet()) }

    // Code block custom filenames & dialogs
    var customBlockNames by remember { mutableStateOf>(emptyMap()) }
    var pendingConflict by remember { mutableStateOf<PendingConflictSave?>(null) }
    var renameDraft by remember { mutableStateOf<RenameSaveDraft?>(null) }
    var showCreateFileDialog by remember { mutableStateOf(false) }
    var previewData by remember { mutableStateOf<FilePreviewData?>(null) }
    var batchSummary by remember { mutableStateOf<BatchSaveSummary?>(null) }
    var pendingCreateDocContent by remember { mutableStateOf<String?>(null) }
    var busyOperation by remember { mutableStateOf(false) }

    // Helper: refresh current workspace directory
    fun loadDirectory(targetDocId: String) {
        val activeTree = treeUri ?: return
        scope.launch {
            workspaceLoading = true
            workspaceError = null
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    FileBridge.listDirectory(
                        context = context,
                        treeUri = activeTree,
                        dirDocId = targetDocId,
                        includeIgnored = showIgnoredFiles
                    )
                }
            }
            workspaceLoading = false
            result.onSuccess { list ->
                workspaceEntries = list
                currentDirDocId = targetDocId
            }.onFailure { err ->
                workspaceError = err.message ?: if (isTr) "Klasör okunamadı." else "Could not read folder."
            }
        }
    }

    LaunchedEffect(treeUri, rootDocId, showIgnoredFiles) {
        val activeDir = currentDirDocId ?: rootDocId
        if (treeUri != null && activeDir != null) {
            loadDirectory(activeDir)
        } else {
            workspaceEntries = emptyList()
        }
    }

    // SAF Activity Result Launchers
    val pickTreeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { pickedUri ->
        if (pickedUri != null) {
            val persisted = FileBridge.persistTreePermission(context, pickedUri)
            val resolvedRoot = runCatching { DocumentsContract.getTreeDocumentId(pickedUri) }.getOrNull()
            if (resolvedRoot != null) {
                callbacks.onWorkspaceConnected(pickedUri, resolvedRoot)
                filesSheetTab = FilesSheetTab.WORKSPACE
                notify(
                    if (isTr) {
                        if (persisted) "Çalışma alanı bağlandı." else "Klasör geçici olarak bağlandı."
                    } else {
                        if (persisted) "Workspace connected." else "Folder connected temporarily."
                    }
                )
            } else {
                notify(
                    if (isTr) "Klasör kimliği okunamadı." else "Failed to resolve folder ID.",
                    isError = true
                )
            }
        }
    }

    val pickFilesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            busyOperation = true
            val (payload, anyTruncated, countOk, skippedBinary) = withContext(Dispatchers.IO) {
                val blocks = mutableListOf<String>()
                var totalChars = 0
                var truncated = false
                var okCount = 0
                var binaryCount = 0
                for (uri in uris) {
                    if (totalChars >= FileBridge.MAX_PROMPT_INJECT_CHARS) {
                        truncated = true
                        break
                    }
                    val meta = FileBridge.getFileMeta(context, uri)
                    if (FileBridge.isLikelyBinaryName(meta.displayName)) {
                        binaryCount++
                        continue
                    }
                    val textRes = FileBridge.readTextFromUri(
                        context = context,
                        uri = uri,
                        maxBytes = FileBridge.MAX_SINGLE_FILE_BYTES
                    )
                    if (textRes.isBinary) {
                        binaryCount++
                        continue
                    }
                    if (!textRes.ok || textRes.text.isBlank()) continue
                    val formatted = FileBridge.formatCodeBlockForPrompt(
                        fileName = textRes.displayName,
                        content = textRes.text,
                        truncated = textRes.truncated,
                        isTurkish = isTr
                    )
                    val remaining = FileBridge.MAX_PROMPT_INJECT_CHARS - totalChars
                    if (formatted.length > remaining) {
                        blocks.add(formatted.take(remaining))
                        truncated = true
                        okCount++
                        break
                    }
                    blocks.add(formatted)
                    totalChars += formatted.length + 2
                    if (textRes.truncated) truncated = true
                    okCount++
                }
                Quadruple(blocks.joinToString("\n\n"), truncated, okCount, binaryCount)
            }
            busyOperation = false
            if (payload.isNotBlank()) {
                callbacks.onInjectPrompt(payload, false)
                activeSheet = ActiveSheet.NONE
                val msg = buildString {
                    append(if (isTr) "$countOk dosya enjekte edildi" else "Injected $countOk file(s)")
                    if (anyTruncated) append(if (isTr) " (kırpıldı)" else " (truncated)")
                    if (skippedBinary > 0) append(if (isTr) ", $skippedBinary binary atlandı" else ", skipped $skippedBinary binary")
                }
                notify(msg)
            } else {
                notify(
                    if (isTr) "Seçilen dosyalar metin olarak okunamadı." else "Selected files could not be read as text.",
                    isError = true
                )
            }
        }
    }

    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { targetUri ->
        val content = pendingCreateDocContent
        pendingCreateDocContent = null
        if (targetUri != null && content != null) {
            scope.launch {
                val res = withContext(Dispatchers.IO) {
                    FileBridge.writeTextToUri(context, targetUri, content)
                }
                if (res.ok) {
                    notify(
                        if (isTr) "${res.displayName} kaydedildi (${FileBridge.formatReadableSize(res.bytesWritten.toLong())})"
                        else "Saved ${res.displayName} (${FileBridge.formatReadableSize(res.bytesWritten.toLong())})"
                    )
                } else {
                    notify(res.error ?: if (isTr) "Kaydetme hatası." else "Save failed.", isError = true)
                }
            }
        }
    }

    // Save helper directly into current SAF workspace folder
    fun saveToWorkspace(fileName: String, content: String, overwrite: Boolean) {
        val activeTree = treeUri
        val activeDir = currentDirDocId ?: rootDocId
        if (activeTree == null || activeDir == null) {
            notify(
                if (isTr) "Önce Çalışma Alanı klasörü bağla." else "Connect a workspace folder first.",
                isError = true
            )
            activeSheet = ActiveSheet.FILES
            filesSheetTab = FilesSheetTab.WORKSPACE
            return
        }
        val safeName = FileBridge.sanitizeFileName(fileName)
        scope.launch {
            busyOperation = true
            val res = withContext(Dispatchers.IO) {
                FileBridge.writeFileToDirectory(
                    context = context,
                    treeUri = activeTree,
                    parentDocId = activeDir,
                    fileName = safeName,
                    content = content,
                    overwriteExisting = overwrite
                )
            }
            busyOperation = false
            when {
                res.ok -> {
                    notify(
                        if (isTr) "${res.displayName} klasöre kaydedildi"
                        else "Saved ${res.displayName} to workspace"
                    )
                    loadDirectory(activeDir)
                }
                res.alreadyExists -> {
                    pendingConflict = PendingConflictSave(
                        fileName = safeName,
                        content = content,
                        targetDocId = activeDir,
                        treeUri = activeTree
                    )
                }
                else -> {
                    notify(res.error ?: if (isTr) "Dosya yazılamadı." else "Write failed.", isError = true)
                }
            }
        }
    }

    // Batch save all extracted blocks into current SAF workspace folder
    fun saveAllBlocksToWorkspace() {
        val activeTree = treeUri
        val activeDir = currentDirDocId ?: rootDocId
        if (activeTree == null || activeDir == null) {
            notify(
                if (isTr) "Önce Çalışma Alanı klasörü bağla." else "Connect a workspace folder first.",
                isError = true
            )
            activeSheet = ActiveSheet.FILES
            filesSheetTab = FilesSheetTab.WORKSPACE
            return
        }
        if (state.extractedBlocks.isEmpty()) return
        scope.launch {
            busyOperation = true
            val summary = withContext(Dispatchers.IO) {
                val saved = mutableListOf<String>()
                val skipped = mutableListOf<String>()
                val failed = mutableListOf<Pair<String, String>>()
                for (block in state.extractedBlocks) {
                    val chosen = FileBridge.sanitizeFileName(
                        customBlockNames[block.id] ?: block.suggestedFileName
                    )
                    val res = FileBridge.writeFileToDirectory(
                        context = context,
                        treeUri = activeTree,
                        parentDocId = activeDir,
                        fileName = chosen,
                        content = block.code,
                        overwriteExisting = false
                    )
                    when {
                        res.ok -> saved.add(res.displayName)
                        res.alreadyExists -> skipped.add(chosen)
                        else -> failed.add(chosen to (res.error ?: "error"))
                    }
                }
                BatchSaveSummary(saved, skipped, failed)
            }
            busyOperation = false
            batchSummary = summary
            loadDirectory(activeDir)
        }
    }

    // Inject folder tree text into prompt composer or directly to WebView
    fun handleInjectDirectoryTree(intoComposer: Boolean) {
        val activeTree = treeUri
        val activeDir = currentDirDocId ?: rootDocId
        if (activeTree == null || activeDir == null) {
            notify(
                if (isTr) "Önce Çalışma Alanı klasörü bağla." else "Connect a workspace folder first.",
                isError = true
            )
            return
        }
        scope.launch {
            busyOperation = true
            val treeText = withContext(Dispatchers.IO) {
                FileBridge.buildDirectoryTree(
                    context = context,
                    treeUri = activeTree,
                    rootDocId = activeDir,
                    maxDepth = 4,
                    maxEntries = 180
                )
            }
            busyOperation = false
            val header = if (isTr) "Proje klasör yapısı:" else "Project directory structure:"
            val block = "$header\n```text\n$treeText```"
            if (intoComposer) {
                promptDraft = if (promptDraft.isBlank()) block else "$promptDraft\n\n$block"
                activeSheet = ActiveSheet.PROMPT
                notify(if (isTr) "Klasör ağacı editöre eklendi" else "Directory tree added to composer")
            } else {
                callbacks.onInjectPrompt(block, false)
                activeSheet = ActiveSheet.NONE
                notify(if (isTr) "Klasör ağacı enjekte edildi" else "Directory tree injected")
            }
        }
    }

    // Inject selected files from SAF workspace
    fun handleInjectSelectedEntries() {
        val chosenEntries = workspaceEntries.filter { it.documentId in selectedDocIds && !it.isDirectory }
        if (chosenEntries.isEmpty()) return
        scope.launch {
            busyOperation = true
            val (payload, truncated) = withContext(Dispatchers.IO) {
                FileBridge.buildMultiFilePromptPayload(
                    context = context,
                    entries = chosenEntries,
                    isTurkish = isTr,
                    maxTotalChars = FileBridge.MAX_PROMPT_INJECT_CHARS
                )
            }
            busyOperation = false
            if (payload.isBlank()) {
                notify(
                    if (isTr) "Seçili dosyalardan metin okunamadı." else "No readable text found in selected files.",
                    isError = true
                )
            } else {
                callbacks.onInjectPrompt(payload, false)
                selectedDocIds = emptySet()
                activeSheet = ActiveSheet.NONE
                notify(
                    if (isTr) {
                        "${chosenEntries.size} dosya enjekte edildi" + if (truncated) " (kırpıldı)" else ""
                    } else {
                        "Injected ${chosenEntries.size} file(s)" + if (truncated) " (truncated)" else ""
                    }
                )
            }
        }
    }

    // System back handling: restore toolbar first, otherwise navigate WebView back
    BackHandler(enabled = state.isToolbarCollapsed || (activeTab?.canGoBack == true)) {
        if (state.isToolbarCollapsed) {
            callbacks.onToggleToolbarCollapsed(false)
        } else {
            callbacks.onGoBack()
        }
    }

    // =========================================================================
    // Root Layout
    // =========================================================================

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(AiDroidPalette.Background)
    ) {
        // Collapsible Top Chrome
        AnimatedVisibility(
            visible = !state.isToolbarCollapsed,
            enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AiDroidPalette.Surface)
                    .statusBarsPadding()
            ) {
                TopChromeBar(
                    providers = state.providers,
                    activeProviderId = activeProvider?.id.orEmpty(),
                    accentColor = accentColor,
                    tabsCount = state.tabs.size,
                    activeTab = activeTab,
                    isTr = isTr,
                    onSelectProvider = { id ->
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        callbacks.onSelectProvider(id)
                    },
                    onOpenTabs = { activeSheet = ActiveSheet.TABS },
                    onCollapse = { callbacks.onToggleToolbarCollapsed(true) },
                    onCopyUrl = {
                        val currentUrl = activeTab?.url.orEmpty()
                        if (currentUrl.isNotBlank()) {
                            FileBridge.copyToClipboard(context, "aidroid_url", currentUrl)
                            notify(if (isTr) "URL kopyalandı" else "URL copied")
                        }
                    },
                    onReload = callbacks.onReload
                )
                AccentProgressBar(
                    visible = activeTab?.isLoading == true,
                    progress = activeTab?.progress ?: 0f,
                    accentColor = accentColor
                )
                Hairline()
            }
        }

        // Full-bleed WebView container + unobtrusive overlays
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            webViewContent(activeProvider, activeTab)

            // Network/Page error strip
            val tabError = activeTab?.lastError
            if (!tabError.isNullOrBlank()) {
                ErrorStripOverlay(
                    message = tabError,
                    isTr = isTr,
                    onRetry = callbacks.onReload,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                )
            }

            // Busy pill (file IO / tree build)
            AnimatedVisibility(
                visible = busyOperation,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = AiDroidPalette.SurfaceElevated.copy(alpha = 0.96f),
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = accentColor
                        )
                        Text(
                            text = if (isTr) "İşleniyor..." else "Working...",
                            color = AiDroidPalette.TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            // Toast / status feedback above dock
            AnimatedVisibility(
                visible = toastText != null,
                enter = slideInVertically(initialOffsetY = { it / 2 }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it / 2 }) + fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                toastText?.let { msg ->
                    StatusToastPill(
                        message = msg,
                        isError = toastIsError,
                        accentColor = accentColor
                    )
                }
            }

            // Zen/Fullscreen restore button
            if (state.isToolbarCollapsed) {
                Surface(
                    onClick = { callbacks.onToggleToolbarCollapsed(false) },
                    shape = CircleShape,
                    color = AiDroidPalette.SurfaceElevated.copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .navigationBarsPadding()
                        .padding(16.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = AiDroidIcons.Expand,
                            contentDescription = if (isTr) "Araç çubuğunu göster" else "Show bars",
                            tint = accentColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (isTr) "Menü" else "Bars",
                            color = AiDroidPalette.TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        // Bottom Thumb-Friendly Action Dock
        AnimatedVisibility(
            visible = !state.isToolbarCollapsed,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AiDroidPalette.Surface)
                    .navigationBarsPadding()
            ) {
                Hairline()
                BottomActionDock(
                    canGoBack = activeTab?.canGoBack == true,
                    canGoForward = activeTab?.canGoForward == true,
                    extractedCount = state.extractedBlocks.size,
                    workspaceConnected = treeUri != null,
                    errorLogsCount = state.consoleLogs.count { it.level == AiDroidLogLevel.ERROR },
                    accentColor = accentColor,
                    isTr = isTr,
                    onBack = callbacks.onGoBack,
                    onForward = callbacks.onGoForward,
                    onOpenFiles = { activeSheet = ActiveSheet.FILES },
                    onOpenPrompt = { activeSheet = ActiveSheet.PROMPT },
                    onOpenCodes = {
                        activeSheet = ActiveSheet.CODES
                        if (state.extractedBlocks.isEmpty()) {
                            callbacks.onRequestExtractCodeBlocks()
                        }
                    },
                    onOpenTools = { activeSheet = ActiveSheet.TOOLS }
                )
            }
        }
    }

    // =========================================================================
    // Modal Bottom Sheets
    // =========================================================================

    if (activeSheet != ActiveSheet.NONE) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { activeSheet = ActiveSheet.NONE },
            sheetState = sheetState,
            containerColor = AiDroidPalette.Surface,
            contentColor = AiDroidPalette.TextPrimary,
            dragHandle = {
                BottomSheetDefaults.DragHandle(color = AiDroidPalette.Hairline)
            }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .navigationBarsPadding()
            ) {
                when (activeSheet) {
                    ActiveSheet.TABS -> TabsSheetContent(
                        providers = state.providers,
                        tabs = state.tabs,
                        activeTabId = activeTab?.id.orEmpty(),
                        activeProviderId = activeProvider?.id.orEmpty(),
                        accentColor = accentColor,
                        isTr = isTr,
                        onSelectTab = { id ->
                            callbacks.onSelectTab(id)
                            activeSheet = ActiveSheet.NONE
                        },
                        onCloseTab = callbacks.onCloseTab,
                        onNewTab = { pid ->
                            callbacks.onNewTab(pid)
                            activeSheet = ActiveSheet.NONE
                        }
                    )

                    ActiveSheet.FILES -> FilesAndWorkspaceSheetContent(
                        currentTab = filesSheetTab,
                        onSelectTab = { filesSheetTab = it },
                        treeUri = treeUri,
                        rootDocId = rootDocId,
                        breadcrumbs = breadcrumbs,
                        entries = workspaceEntries,
                        selectedDocIds = selectedDocIds,
                        isLoading = workspaceLoading,
                        errorMessage = workspaceError,
                        searchQuery = workspaceSearch,
                        showIgnored = showIgnoredFiles,
                        accentColor = accentColor,
                        isTr = isTr,
                        onSearchChanged = { workspaceSearch = it },
                        onToggleShowIgnored = { showIgnoredFiles = it },
                        onPickFiles = { pickFilesLauncher.launch(arrayOf("*/*")) },
                        onInjectClipboard = {
                            val clipText = FileBridge.readClipboardText(context)
                            if (clipText.isBlank()) {
                                notify(
                                    if (isTr) "Pano boş." else "Clipboard is empty.",
                                    isError = true
                                )
                            } else {
                                val clipped = clipText.take(FileBridge.MAX_PROMPT_INJECT_CHARS)
                                val suffix = if (clipText.length > FileBridge.MAX_PROMPT_INJECT_CHARS) {
                                    if (isTr) "\n... [kırpıldı]" else "\n... [truncated]"
                                } else ""
                                callbacks.onInjectPrompt(clipped + suffix, false)
                                activeSheet = ActiveSheet.NONE
                                notify(
                                    if (isTr) "Pano içeriği enjekte edildi"
                                    else "Clipboard content injected"
                                )
                            }
                        },
                        onConnectWorkspace = { pickTreeLauncher.launch(treeUri) },
                        onDisconnectWorkspace = {
                            callbacks.onWorkspaceDisconnected()
                            selectedDocIds = emptySet()
                            workspaceEntries = emptyList()
                            breadcrumbs = emptyList()
                            notify(if (isTr) "Çalışma alanı bağlantısı kesildi" else "Workspace disconnected")
                        },
                        onRefreshWorkspace = {
                            val dir = currentDirDocId ?: rootDocId
                            if (dir != null) loadDirectory(dir)
                        },
                        onNavigateBreadcrumb = { crumb ->
                            val idx = breadcrumbs.indexOfFirst { it.docId == crumb.docId }
                            if (idx >= 0) {
                                breadcrumbs = breadcrumbs.take(idx + 1)
                            }
                            selectedDocIds = emptySet()
                            loadDirectory(crumb.docId)
                        },
                        onEntryClicked = { entry ->
                            if (entry.isDirectory) {
                                breadcrumbs = breadcrumbs + WorkspaceBreadcrumb(entry.documentId, entry.name)
                                selectedDocIds = emptySet()
                                loadDirectory(entry.documentId)
                            } else if (FileBridge.isLikelyBinaryName(entry.name)) {
                                notify(
                                    if (isTr) "Binary dosya metin olarak açılamaz."
                                    else "Binary file cannot be opened as text.",
                                    isError = true
                                )
                            } else {
                                scope.launch {
                                    busyOperation = true
                                    val res = FileBridge.readTextFromUriAsync(
                                        context,
                                        entry.uri,
                                        FileBridge.MAX_SINGLE_FILE_BYTES
                                    )
                                    busyOperation = false
                                    if (res.ok) {
                                        previewData = FilePreviewData(
                                            title = res.displayName,
                                            subtitle = FileBridge.formatReadableSize(entry.sizeBytes),
                                            content = res.text,
                                            truncated = res.truncated,
                                            uri = entry.uri
                                        )
                                    } else {
                                        notify(res.error ?: "Read error", isError = true)
                                    }
                                }
                            }
                        },
                        onToggleEntrySelect = { docId ->
                            selectedDocIds = if (docId in selectedDocIds) {
                                selectedDocIds - docId
                            } else {
                                selectedDocIds + docId
                            }
                        },
                        onSelectAllVisibleTextFiles = { visible ->
                            val textIds = visible
                                .filter { !it.isDirectory && !FileBridge.isLikelyBinaryName(it.name) }
                                .map { it.documentId }
                                .toSet()
                            selectedDocIds = if (textIds.isNotEmpty() && selectedDocIds.containsAll(textIds)) {
                                emptySet()
                            } else {
                                textIds
                            }
                        },
                        onInjectSelected = ::handleInjectSelectedEntries,
                        onInjectTreeDirect = { handleInjectDirectoryTree(intoComposer = false) },
                        onInjectTreeToComposer = { handleInjectDirectoryTree(intoComposer = true) },
                        onCreateNewFile = { showCreateFileDialog = true }
                    )

                    ActiveSheet.PROMPT -> PromptComposerSheetContent(
                        draft = promptDraft,
                        autoSend = autoSendPrompt,
                        hasWorkspace = treeUri != null,
                        accentColor = accentColor,
                        isTr = isTr,
                        onDraftChanged = { promptDraft = it },
                        onAutoSendChanged = { autoSendPrompt = it },
                        onPasteClipboard = {
                            val clip = FileBridge.readClipboardText(context)
                            if (clip.isBlank()) {
                                notify(if (isTr) "Pano boş." else "Clipboard is empty.", isError = true)
                            } else {
                                promptDraft = if (promptDraft.isBlank()) clip else "$promptDraft\n$clip"
                            }
                        },
                        onAttachTree = { handleInjectDirectoryTree(intoComposer = true) },
                        onClear = { promptDraft = "" },
                        onSend = {
                            if (promptDraft.isBlank()) {
                                notify(if (isTr) "Önce metin yaz." else "Enter prompt text first.", isError = true)
                            } else {
                                val clipped = promptDraft.take(FileBridge.MAX_PROMPT_INJECT_CHARS)
                                callbacks.onInjectPrompt(clipped, autoSendPrompt)
                                activeSheet = ActiveSheet.NONE
                                notify(
                                    if (isTr) {
                                        if (autoSendPrompt) "Prompt gönderildi" else "Prompt editöre yazıldı"
                                    } else {
                                        if (autoSendPrompt) "Prompt sent" else "Prompt injected"
                                    }
                                )
                            }
                        }
                    )

                    ActiveSheet.CODES -> CodeExtractorSheetContent(
                        blocks = state.extractedBlocks,
                        isExtracting = state.isExtractingCode,
                        hasWorkspace = treeUri != null,
                        customNames = customBlockNames,
                        accentColor = accentColor,
                        isTr = isTr,
                        onRefresh = callbacks.onRequestExtractCodeBlocks,
                        onEditName = { block, currentName ->
                            renameDraft = RenameSaveDraft(initialName = currentName, content = block.code)
                        },
                        onNameOverride = { blockId, newName ->
                            customBlockNames = customBlockNames + (blockId to newName)
                        },
                        onCopy = { block ->
                            val label = customBlockNames[block.id] ?: block.suggestedFileName
                            FileBridge.copyToClipboard(context, label, block.code)
                            notify(if (isTr) "$label kopyalandı" else "Copied $label")
                        },
                        onSaveWorkspace = { block ->
                            val chosen = customBlockNames[block.id] ?: block.suggestedFileName
                            saveToWorkspace(chosen, block.code, overwrite = false)
                        },
                        onSaveAs = { block ->
                            val chosen = FileBridge.sanitizeFileName(
                                customBlockNames[block.id] ?: block.suggestedFileName
                            )
                            pendingCreateDocContent = block.code
                            createDocumentLauncher.launch(chosen)
                        },
                        onShare = { block ->
                            val chosen = customBlockNames[block.id] ?: block.suggestedFileName
                            val shareOk = shareFileSafely(context, chosen, block.code)
                            if (!shareOk) {
                                notify(
                                    if (isTr) "Paylaşım başlatılamadı (FileProvider ayarını kontrol et)."
                                    else "Could not share file (check FileProvider config).",
                                    isError = true
                                )
                            }
                        },
                        onBatchSave = ::saveAllBlocksToWorkspace
                    )

                    ActiveSheet.TOOLS -> ToolsAndConsoleSheetContent(
                        activeTab = activeTab,
                        activeProvider = activeProvider,
                        bridgeConnected = state.bridgeConnected,
                        isTr = isTr,
                        logs = state.consoleLogs,
                        accentColor = accentColor,
                        onNavigateUrl = { raw ->
                            val normalized = normalizeUserUrl(raw)
                            if (normalized != null) {
                                callbacks.onNavigateUrl(normalized)
                                activeSheet = ActiveSheet.NONE
                            } else {
                                notify(if (isTr) "Geçerli bir URL gir." else "Enter a valid URL.", isError = true)
                            }
                        },
                        onGoHome = {
                            callbacks.onGoHome()
                            activeSheet = ActiveSheet.NONE
                        },
                        onReload = {
                            callbacks.onReload()
                            activeSheet = ActiveSheet.NONE
                        },
                        onToggleDesktopMode = callbacks.onToggleDesktopMode,
                        onToggleLanguage = callbacks.onToggleLanguage,
                        onTestJsBridge = callbacks.onTestJsBridge,
                        onCollapseBars = {
                            activeSheet = ActiveSheet.NONE
                            callbacks.onToggleToolbarCollapsed(true)
                        },
                        onOpenExternal = {
                            val url = activeTab?.url?.ifBlank { activeProvider?.homeUrl.orEmpty() }.orEmpty()
                            if (url.isNotBlank()) callbacks.onOpenExternalBrowser(url)
                        },
                        onCopyLogs = {
                            val dump = state.consoleLogs.joinToString("\n") {
                                "[${it.timestamp}] [${it.level.name}] ${it.source}: ${it.message}"
                            }
                            FileBridge.copyToClipboard(context, "aidroid_logs", dump)
                            notify(if (isTr) "Konsol kayıtları kopyalandı" else "Console logs copied")
                        },
                        onClearLogs = callbacks.onClearConsoleLogs
                    )

                    ActiveSheet.NONE -> Unit
                }
            }
        }
    }

    // =========================================================================
    // Dialogs
    // =========================================================================

    pendingConflict?.let { conflict ->
        ConflictOverwriteDialog(
            fileName = conflict.fileName,
            isTr = isTr,
            accentColor = accentColor,
            onOverwrite = {
                pendingConflict = null
                saveToWorkspace(conflict.fileName, conflict.content, overwrite = true)
            },
            onSaveCopy = {
                pendingConflict = null
                val renamed = deduplicateFileName(conflict.fileName)
                saveToWorkspace(renamed, conflict.content, overwrite = false)
            },
            onDismiss = { pendingConflict = null }
        )
    }

    renameDraft?.let { draft ->
        RenameSaveDialog(
            initialName = draft.initialName,
            hasWorkspace = treeUri != null,
            isTr = isTr,
            accentColor = accentColor,
            onSaveWorkspace = { newName ->
                renameDraft = null
                saveToWorkspace(newName, draft.content, overwrite = false)
            },
            onSaveAs = { newName ->
                renameDraft = null
                pendingCreateDocContent = draft.content
                createDocumentLauncher.launch(FileBridge.sanitizeFileName(newName))
            },
            onDismiss = { renameDraft = null }
        )
    }

    if (showCreateFileDialog) {
        CreateWorkspaceFileDialog(
            isTr = isTr,
            accentColor = accentColor,
            initialClipboard = FileBridge.readClipboardText(context),
            onCreate = { fileName, body ->
                showCreateFileDialog = false
                saveToWorkspace(fileName, body, overwrite = false)
            },
            onDismiss = { showCreateFileDialog = false }
        )
    }

    previewData?.let { preview ->
        FilePreviewDialog(
            preview = preview,
            isTr = isTr,
            accentColor = accentColor,
            onCopy = {
                FileBridge.copyToClipboard(context, preview.title, preview.content)
                notify(if (isTr) "${preview.title} kopyalandı" else "Copied ${preview.title}")
            },
            onInject = {
                val payload = FileBridge.formatCodeBlockForPrompt(
                    fileName = preview.title,
                    content = preview.content,
                    truncated = preview.truncated,
                    isTurkish = isTr
                )
                callbacks.onInjectPrompt(payload, false)
                previewData = null
                activeSheet = ActiveSheet.NONE
                notify(if (isTr) "${preview.title} enjekte edildi" else "Injected ${preview.title}")
            },
            onDismiss = { previewData = null }
        )
    }

    batchSummary?.let { summary ->
        BatchSaveReportDialog(
            summary = summary,
            isTr = isTr,
            accentColor = accentColor,
            onDismiss = { batchSummary = null }
        )
    }
}

private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

// =============================================================================
// Top Chrome & Bottom Dock
// =============================================================================

@Composable
private fun TopChromeBar(
    providers: List<AiDroidProviderItem>,
    activeProviderId: String,
    accentColor: Color,
    tabsCount: Int,
    activeTab: AiDroidTabItem?,
    isTr: Boolean,
    onSelectProvider: (String) -> Unit,
    onOpenTabs: () -> Unit,
    onCollapse: () -> Unit,
    onCopyUrl: () -> Unit,
    onReload: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        // Row 1: Provider Pill Switcher + Tab Counter + Focus toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LazyRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(providers, key = { it.id }) { provider ->
                    val selected = provider.id == activeProviderId
                    val pColor = parseColorHex(provider.accentColorHex)
                    Surface(
                        onClick = { onSelectProvider(provider.id) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) pColor.copy(alpha = 0.18f) else AiDroidPalette.SurfaceElevated,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (selected) pColor.copy(alpha = 0.72f) else AiDroidPalette.HairlineSoft
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (selected) pColor else AiDroidPalette.TextMuted.copy(alpha = 0.5f))
                            )
                            Text(
                                text = provider.shortLabel,
                                color = if (selected) AiDroidPalette.TextPrimary else AiDroidPalette.TextSecondary,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(6.dp))

            // Compact Tabs Counter Pill
            Surface(
                onClick = onOpenTabs,
                shape = RoundedCornerShape(8.dp),
                color = AiDroidPalette.SurfaceElevated,
                border = BorderStroke(1.dp, AiDroidPalette.Hairline)
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 30.dp, height = 28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = maxOf(tabsCount, 1).toString(),
                        color = accentColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.width(2.dp))

            IconButton(
                onClick = onCollapse,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = AiDroidIcons.Collapse,
                    contentDescription = if (isTr) "Tam ekran" else "Fullscreen",
                    tint = AiDroidPalette.TextSecondary,
                    modifier = Modifier.size(17.dp)
                )
            }
        }

        // Row 2: Slim URL / Status strip
        val hostLabel = extractHostLabel(activeTab?.url.orEmpty())
        if (hostLabel.isNotBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 8.dp, bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { onCopyUrl() }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = AiDroidIcons.Lock,
                        contentDescription = null,
                        tint = if (activeTab?.url?.startsWith("https://") == true) AiDroidPalette.Success else AiDroidPalette.TextMuted,
                        modifier = Modifier.size(11.dp)
                    )
                    Text(
                        text = activeTab?.title?.takeIf { it.isNotBlank() && it != hostLabel }
                            ?.let { "$hostLabel · $it" } ?: hostLabel,
                        color = AiDroidPalette.TextMuted,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (activeTab?.desktopMode == true) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = accentColor.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = "PC",
                                color = accentColor,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                IconButton(
                    onClick = onReload,
                    modifier = Modifier.size(26.dp)
                ) {
                    Icon(
                        imageVector = AiDroidIcons.Refresh,
                        contentDescription = if (isTr) "Yenile" else "Reload",
                        tint = AiDroidPalette.TextSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AccentProgressBar(
    visible: Boolean,
    progress: Float,
    accentColor: Color
) {
    val safeProgress = progress.coerceIn(0.05f, 1f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(2.dp)
            .background(Color.Transparent)
    ) {
        if (visible) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(safeProgress)
                    .fillMaxHeight()
                    .background(accentColor)
            )
        }
    }
}

@Composable
private fun ErrorStripOverlay(
    message: String,
    isTr: Boolean,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = AiDroidPalette.DangerBg.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, AiDroidPalette.Danger.copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = AiDroidIcons.Warning,
                contentDescription = null,
                tint = AiDroidPalette.Danger,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = message,
                color = AiDroidPalette.TextPrimary,
                fontSize = 12.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            TextButton(
                onClick = onRetry,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(
                    text = if (isTr) "Tekrar" else "Retry",
                    color = AiDroidPalette.Danger,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun StatusToastPill(
    message: String,
    isError: Boolean,
    accentColor: Color
) {
    val borderTint = if (isError) AiDroidPalette.Danger.copy(alpha = 0.6f) else accentColor.copy(alpha = 0.55f)
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isError) AiDroidPalette.DangerBg else AiDroidPalette.SurfaceElevated,
        border = BorderStroke(1.dp, borderTint),
        shadowElevation = 6.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = if (isError) AiDroidIcons.Warning else AiDroidIcons.Check,
                contentDescription = null,
                tint = if (isError) AiDroidPalette.Danger else AiDroidPalette.Success,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = message,
                color = AiDroidPalette.TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun BottomActionDock(
    canGoBack: Boolean,
    canGoForward: Boolean,
    extractedCount: Int,
    workspaceConnected: Boolean,
    errorLogsCount: Int,
    accentColor: Color,
    isTr: Boolean,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onOpenFiles: () -> Unit,
    onOpenPrompt: () -> Unit,
    onOpenCodes: () -> Unit,
    onOpenTools: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Back / Forward pair
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onBack,
                enabled = canGoBack,
                modifier = Modifier.size(38.dp)
            ) {
                Icon(
                    imageVector = AiDroidIcons.ArrowLeft,
                    contentDescription = if (isTr) "Geri" else "Back",
                    tint = if (canGoBack) AiDroidPalette.TextPrimary else AiDroidPalette.TextMuted.copy(alpha = 0.35f),
                    modifier = Modifier.size(19.dp)
                )
            }
            IconButton(
                onClick = onForward,
                enabled = canGoForward,
                modifier = Modifier.size(38.dp)
            ) {
                Icon(
                    imageVector = AiDroidIcons.ArrowRight,
                    contentDescription = if (isTr) "İleri" else "Forward",
                    tint = if (canGoForward) AiDroidPalette.TextPrimary else AiDroidPalette.TextMuted.copy(alpha = 0.35f),
                    modifier = Modifier.size(19.dp)
                )
            }
        }

        // Core Aidroid Bridge Controls
        DockActionButton(
            icon = AiDroidIcons.Folder,
            label = if (isTr) "Dosya" else "Files",
            badgeText = null,
            dotColor = if (workspaceConnected) AiDroidPalette.Success else null,
            accentColor = accentColor,
            onClick = onOpenFiles
        )
        DockActionButton(
            icon = AiDroidIcons.Send,
            label = "Prompt",
            badgeText = null,
            dotColor = null,
            accentColor = accentColor,
            highlighted = true,
            onClick = onOpenPrompt
        )
        DockActionButton(
            icon = AiDroidIcons.Code,
            label = if (isTr) "Kodlar" else "Code",
            badgeText = if (extractedCount > 0) extractedCount.toString() else null,
            dotColor = null,
            accentColor = accentColor,
            onClick = onOpenCodes
        )
        DockActionButton(
            icon = AiDroidIcons.Terminal,
            label = if (isTr) "Araç" else "Tools",
            badgeText = if (errorLogsCount > 0) "!" else null,
            dotColor = null,
            badgeIsError = errorLogsCount > 0,
            accentColor = accentColor,
            onClick = onOpenTools
        )
    }
}

@Composable
private fun DockActionButton(
    icon: ImageVector,
    label: String,
    badgeText: String?,
    dotColor: Color?,
    accentColor: Color,
    highlighted: Boolean = false,
    badgeIsError: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (highlighted) accentColor.copy(alpha = 0.16f) else Color.Transparent,
        border = if (highlighted) BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)) else null
    ) {
        Box(
            modifier = Modifier
                .widthIn(min = 56.dp)
                .padding(horizontal = 9.dp, vertical = 6.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Box {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = if (highlighted) accentColor else AiDroidPalette.TextPrimary,
                        modifier = Modifier.size(19.dp)
                    )
                    if (dotColor != null) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .align(Alignment.TopEnd)
                                .clip(CircleShape)
                                .background(dotColor)
                                .border(1.dp, AiDroidPalette.Surface, CircleShape)
                        )
                    }
                    if (!badgeText.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .clip(CircleShape)
                                .background(if (badgeIsError) AiDroidPalette.Danger else accentColor)
                                .padding(horizontal = 4.dp, vertical = 0.dp)
                        ) {
                            Text(
                                text = badgeText,
                                color = Color.White,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                Text(
                    text = label,
                    color = if (highlighted) accentColor else AiDroidPalette.TextSecondary,
                    fontSize = 10.sp,
                    fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
    }
}

// =============================================================================
// Sheet 1: Tab Manager
// =============================================================================

@Composable
private fun TabsSheetContent(
    providers: List<AiDroidProviderItem>,
    tabs: List<AiDroidTabItem>,
    activeTabId: String,
    activeProviderId: String,
    accentColor: Color,
    isTr: Boolean,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onNewTab: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (isTr) "Açık Sekmeler (${tabs.size})" else "Open Tabs (${tabs.size})",
                color = AiDroidPalette.TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
            Button(
                onClick = { onNewTab(activeProviderId) },
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Icon(
                    imageVector = AiDroidIcons.Plus,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = if (isTr) "Yeni Sekme" else "New Tab",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // Quick launch buttons per provider
        if (providers.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(providers, key = { "new_${it.id}" }) { p ->
                    val pColor = parseColorHex(p.accentColorHex)
                    Surface(
                        onClick = { onNewTab(p.id) },
                        shape = RoundedCornerShape(9.dp),
                        color = AiDroidPalette.SurfaceElevated,
                        border = BorderStroke(1.dp, pColor.copy(alpha = 0.45f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = AiDroidIcons.Plus,
                                contentDescription = null,
                                tint = pColor,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = p.displayName,
                                color = AiDroidPalette.TextPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 360.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (tabs.isEmpty()) {
                item {
                    EmptyHintCard(
                        title = if (isTr) "Henüz sekme yok" else "No tabs yet",
                        subtitle = if (isTr) "Yukarıdan bir sağlayıcı seçerek yeni oturum aç."
                        else "Start a new session by picking a provider above."
                    )
                }
            } else {
                items(tabs, key = { it.id }) { tab ->
                    val isSelected = tab.id == activeTabId
                    val provider = providers.firstOrNull { it.id == tab.providerId }
                    val pColor = parseColorHex(provider?.accentColorHex ?: "#6366F1")
                    Surface(
                        onClick = { onSelectTab(tab.id) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) pColor.copy(alpha = 0.14f) else AiDroidPalette.SurfaceCard,
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) pColor.copy(alpha = 0.7f) else AiDroidPalette.HairlineSoft
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(pColor)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tab.title.ifBlank { provider?.displayName ?: tab.providerId },
                                    color = AiDroidPalette.TextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = extractHostLabel(tab.url).ifBlank { provider?.shortLabel ?: "" },
                                    color = AiDroidPalette.TextMuted,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (tabs.size > 1) {
                                IconButton(
                                    onClick = { onCloseTab(tab.id) },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = AiDroidIcons.Close,
                                        contentDescription = if (isTr) "Kapat" else "Close",
                                        tint = AiDroidPalette.TextSecondary,
                                        modifier = Modifier.size(16.dp)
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

// =============================================================================
// Sheet 2: Files & SAF Workspace Browser
// =============================================================================

@Composable
private fun FilesAndWorkspaceSheetContent(
    currentTab: FilesSheetTab,
    onSelectTab: (FilesSheetTab) -> Unit,
    treeUri: Uri?,
    rootDocId: String?,
    breadcrumbs: List<WorkspaceBreadcrumb>,
    entries: List<BridgeEntry>,
    selectedDocIds: Set<String>,
    isLoading: Boolean,
    errorMessage: String?,
    searchQuery: String,
    showIgnored: Boolean,
    accentColor: Color,
    isTr: Boolean,
    onSearchChanged: (String) -> Unit,
    onToggleShowIgnored: (Boolean) -> Unit,
    onPickFiles: () -> Unit,
    onInjectClipboard: () -> Unit,
    onConnectWorkspace: () -> Unit,
    onDisconnectWorkspace: () -> Unit,
    onRefreshWorkspace: () -> Unit,
    onNavigateBreadcrumb: (WorkspaceBreadcrumb) -> Unit,
    onEntryClicked: (BridgeEntry) -> Unit,
    onToggleEntrySelect: (String) -> Unit,
    onSelectAllVisibleTextFiles: (List<BridgeEntry>) -> Unit,
    onInjectSelected: () -> Unit,
    onInjectTreeDirect: () -> Unit,
    onInjectTreeToComposer: () -> Unit,
    onCreateNewFile: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Segmented toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(AiDroidPalette.SurfaceInput)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            SegmentedPill(
                label = if (isTr) "Hızlı Ekle" else "Quick Attach",
                selected = currentTab == FilesSheetTab.QUICK,
                accentColor = accentColor,
                modifier = Modifier.weight(1f),
                onClick = { onSelectTab(FilesSheetTab.QUICK) }
            )
            SegmentedPill(
                label = if (isTr) "Çalışma Alanı" else "Workspace",
                selected = currentTab == FilesSheetTab.WORKSPACE,
                accentColor = accentColor,
                modifier = Modifier.weight(1f),
                onClick = { onSelectTab(FilesSheetTab.WORKSPACE) }
            )
        }

        if (currentTab == FilesSheetTab.QUICK) {
            ActionCardTile(
                icon = AiDroidIcons.Upload,
                title = if (isTr) "Dosya Seç ve Enjekte Et" else "Pick & Inject Files",
                subtitle = if (isTr)
                    "Tek veya çoklu metin/kod dosyası (maks. ${FileBridge.MAX_SINGLE_FILE_BYTES / 1000}KB/dosya, ${FileBridge.MAX_PROMPT_INJECT_CHARS / 1000}K karakter toplam)"
                else
                    "Single or multi text/code files (max ${FileBridge.MAX_SINGLE_FILE_BYTES / 1000}KB/file, ${FileBridge.MAX_PROMPT_INJECT_CHARS / 1000}K chars total)",
                accentColor = accentColor,
                onClick = onPickFiles
            )
            ActionCardTile(
                icon = AiDroidIcons.Clipboard,
                title = if (isTr) "Pano İçeriğini Enjekte Et" else "Inject Clipboard Content",
                subtitle = if (isTr) "Kopyaladığın kod veya hata logunu doğrudan sohbete aktar."
                else "Send copied code or stacktrace directly into the chat box.",
                accentColor = AiDroidPalette.Info,
                onClick = onInjectClipboard
            )
            if (treeUri != null && rootDocId != null) {
                ActionCardTile(
                    icon = AiDroidIcons.Tree,
                    title = if (isTr) "Klasör Ağacını Gönder" else "Inject Directory Tree",
                    subtitle = FileBridge.prettyTreePath(breadcrumbs.lastOrNull()?.docId ?: rootDocId),
                    accentColor = AiDroidPalette.Success,
                    onClick = onInjectTreeDirect
                )
            } else {
                ActionCardTile(
                    icon = AiDroidIcons.Folder,
                    title = if (isTr) "Proje Klasörü Bağla (SAF)" else "Connect Project Folder (SAF)",
                    subtitle = if (isTr) "Doğrudan aidroid/Godot gibi klasörlerden dosya oku ve kaydet."
                    else "Read & save code directly inside local folders.",
                    accentColor = AiDroidPalette.Warning,
                    onClick = onConnectWorkspace
                )
            }
        } else {
            // WORKSPACE TAB
            if (treeUri == null || rootDocId == null) {
                EmptyHintCard(
                    title = if (isTr) "Çalışma alanı bağlı değil" else "No workspace connected",
                    subtitle = if (isTr)
                        "Kalıcı okuma/yazma izniyle bir proje klasörü bağla; kodları tek dokunuşla içeri al veya diske yaz."
                    else
                        "Grant persistent read/write access to a folder to inject and save files in one tap."
                )
                Button(
                    onClick = onConnectWorkspace,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = accentColor)
                ) {
                    Icon(
                        imageVector = AiDroidIcons.Folder,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isTr) "Klasör Seç" else "Select Folder",
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            } else {
                // Breadcrumbs + Toolbar row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LazyRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        items(breadcrumbs, key = { it.docId }) { crumb ->
                            val isLast = crumb.docId == breadcrumbs.lastOrNull()?.docId
                            Surface(
                                onClick = { onNavigateBreadcrumb(crumb) },
                                shape = RoundedCornerShape(7.dp),
                                color = if (isLast) accentColor.copy(alpha = 0.16f) else AiDroidPalette.SurfaceElevated
                            ) {
                                Text(
                                    text = crumb.label,
                                    color = if (isLast) accentColor else AiDroidPalette.TextSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = if (isLast) FontWeight.SemiBold else FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    IconButton(onClick = onCreateNewFile, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = AiDroidIcons.Plus,
                            contentDescription = if (isTr) "Yeni dosya" else "New file",
                            tint = accentColor,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    IconButton(onClick = onRefreshWorkspace, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = AiDroidIcons.Refresh,
                            contentDescription = if (isTr) "Yenile" else "Refresh",
                            tint = AiDroidPalette.TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                // Search bar + Quick actions row
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchChanged,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = {
                        Text(
                            text = if (isTr) "Bu klasörde ara..." else "Filter this folder...",
                            fontSize = 12.sp
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = AiDroidIcons.Search,
                            contentDescription = null,
                            tint = AiDroidPalette.TextMuted,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchChanged("") }) {
                                Icon(
                                    imageVector = AiDroidIcons.Close,
                                    contentDescription = null,
                                    tint = AiDroidPalette.TextMuted,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    },
                    shape = RoundedCornerShape(10.dp),
                    textStyle = TextStyle(color = AiDroidPalette.TextPrimary, fontSize = 13.sp),
                    colors = darkFieldColors(accentColor)
                )

                val filtered = remember(entries, searchQuery) {
                    if (searchQuery.isBlank()) entries
                    else entries.filter { it.name.contains(searchQuery.trim(), ignoreCase = true) }
                }

                // Filter/Action chips
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        CompactChipButton(
                            label = if (isTr) "Ağaç Enjekte" else "Inject Tree",
                            icon = AiDroidIcons.Tree,
                            accentColor = accentColor,
                            onClick = onInjectTreeDirect
                        )
                    }
                    item {
                        CompactChipButton(
                            label = if (isTr) "Ağaç → Editör" else "Tree → Prompt",
                            icon = AiDroidIcons.Edit,
                            accentColor = AiDroidPalette.Info,
                            onClick = onInjectTreeToComposer
                        )
                    }
                    item {
                        CompactChipButton(
                            label = if (isTr) "Tümünü Seç" else "Select Text",
                            icon = AiDroidIcons.Check,
                            accentColor = AiDroidPalette.Success,
                            onClick = { onSelectAllVisibleTextFiles(filtered) }
                        )
                    }
                    item {
                        FilterChip(
                            selected = showIgnored,
                            onClick = { onToggleShowIgnored(!showIgnored) },
                            label = {
                                Text(
                                    text = if (isTr) "Gizli/Build" else "Hidden",
                                    fontSize = 11.sp
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = AiDroidPalette.SurfaceElevated,
                                labelColor = AiDroidPalette.TextSecondary,
                                selectedContainerColor = accentColor.copy(alpha = 0.2f),
                                selectedLabelColor = accentColor
                            )
                        )
                    }
                    item {
                        CompactChipButton(
                            label = if (isTr) "Değiştir" else "Switch",
                            icon = AiDroidIcons.Folder,
                            accentColor = AiDroidPalette.Warning,
                            onClick = onConnectWorkspace
                        )
                    }
                    item {
                        CompactChipButton(
                            label = if (isTr) "Kes" else "Unlink",
                            icon = AiDroidIcons.Close,
                            accentColor = AiDroidPalette.Danger,
                            onClick = onDisconnectWorkspace
                        )
                    }
                }

                // Directory listing
                when {
                    isLoading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                color = accentColor,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                    !errorMessage.isNullOrBlank() -> {
                        EmptyHintCard(
                            title = if (isTr) "Okuma hatası" else "Read error",
                            subtitle = errorMessage
                        )
                    }
                    filtered.isEmpty() -> {
                        EmptyHintCard(
                            title = if (isTr) "Boş klasör" else "Empty folder",
                            subtitle = if (isTr) "Filtreye uyan dosya bulunamadı." else "No files match your filter."
                        )
                    }
                    else -> {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 290.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            items(filtered, key = { it.documentId }) { entry ->
                                val isBinary = !entry.isDirectory && FileBridge.isLikelyBinaryName(entry.name)
                                val isSelected = entry.documentId in selectedDocIds
                                Surface(
                                    onClick = { onEntryClicked(entry) },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isSelected) accentColor.copy(alpha = 0.14f) else AiDroidPalette.SurfaceCard,
                                    border = BorderStroke(
                                        1.dp,
                                        if (isSelected) accentColor.copy(alpha = 0.6f) else AiDroidPalette.HairlineSoft
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = when {
                                                entry.isDirectory -> AiDroidIcons.Folder
                                                isBinary -> AiDroidIcons.Warning
                                                else -> AiDroidIcons.Code
                                            },
                                            contentDescription = null,
                                            tint = when {
                                                entry.isDirectory -> AiDroidPalette.Warning
                                                isBinary -> AiDroidPalette.TextMuted
                                                else -> accentColor
                                            },
                                            modifier = Modifier.size(17.dp)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = entry.name,
                                                color = if (isBinary) AiDroidPalette.TextMuted else AiDroidPalette.TextPrimary,
                                                fontSize = 13.sp,
                                                fontWeight = if (entry.isDirectory) FontWeight.SemiBold else FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            val metaText = when {
                                                entry.isDirectory -> if (isTr) "Klasör" else "Folder"
                                                isBinary -> "${FileBridge.formatReadableSize(entry.sizeBytes)} · binary"
                                                else -> FileBridge.formatReadableSize(entry.sizeBytes)
                                            }
                                            if (metaText.isNotBlank()) {
                                                Text(
                                                    text = metaText,
                                                    color = AiDroidPalette.TextMuted,
                                                    fontSize = 10.sp
                                                )
                                            }
                                        }
                                        if (!entry.isDirectory && !isBinary) {
                                            Box(
                                                modifier = Modifier
                                                    .size(28.dp)
                                                    .clip(CircleShape)
                                                    .clickable { onToggleEntrySelect(entry.documentId) },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(18.dp)
                                                        .clip(RoundedCornerShape(5.dp))
                                                        .background(if (isSelected) accentColor else Color.Transparent)
                                                        .border(
                                                            1.5.dp,
                                                            if (isSelected) accentColor else AiDroidPalette.TextMuted,
                                                            RoundedCornerShape(5.dp)
                                                        ),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    if (isSelected) {
                                                        Icon(
                                                            imageVector = AiDroidIcons.Check,
                                                            contentDescription = null,
                                                            tint = Color.White,
                                                            modifier = Modifier.size(12.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        } else if (entry.isDirectory) {
                                            Icon(
                                                imageVector = AiDroidIcons.ArrowRight,
                                                contentDescription = null,
                                                tint = AiDroidPalette.TextMuted,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Multi-file inject action bar
                AnimatedVisibility(visible = selectedDocIds.isNotEmpty()) {
                    Button(
                        onClick = onInjectSelected,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = accentColor)
                    ) {
                        Icon(
                            imageVector = AiDroidIcons.Upload,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isTr)
                                "Seçili ${selectedDocIds.size} dosyayı enjekte et"
                            else
                                "Inject ${selectedDocIds.size} selected file(s)",
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }
    }
}

// =============================================================================
// Sheet 3: Prompt Composer
// =============================================================================

@Composable
private fun PromptComposerSheetContent(
    draft: String,
    autoSend: Boolean,
    hasWorkspace: Boolean,
    accentColor: Color,
    isTr: Boolean,
    onDraftChanged: (String) -> Unit,
    onAutoSendChanged: (Boolean) -> Unit,
    onPasteClipboard: () -> Unit,
    onAttachTree: () -> Unit,
    onClear: () -> Unit,
    onSend: () -> Unit
) {
    val overLimit = draft.length > FileBridge.MAX_PROMPT_INJECT_CHARS
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (isTr) "Prompt Oluşturucu" else "Prompt Composer",
                color = AiDroidPalette.TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "${draft.length} / ${FileBridge.MAX_PROMPT_INJECT_CHARS}",
                color = if (overLimit) AiDroidPalette.Danger else AiDroidPalette.TextMuted,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace
            )
        }

        // Quick developer templates
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(AiDroidDefaults.templates, key = { it.id }) { tpl ->
                CompactChipButton(
                    label = if (isTr) tpl.labelTr else tpl.labelEn,
                    icon = AiDroidIcons.Spark,
                    accentColor = accentColor,
                    onClick = {
                        val text = if (isTr) tpl.bodyTr else tpl.bodyEn
                        onDraftChanged(if (draft.isBlank()) text else "$draft\n\n$text")
                    }
                )
            }
        }

        OutlinedTextField(
            value = draft,
            onValueChange = onDraftChanged,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 140.dp, max = 260.dp),
            placeholder = {
                Text(
                    text = if (isTr) "Mesajını, hata logunu veya talimatını yaz..." else "Type your prompt, stacktrace, or instruction...",
                    fontSize = 13.sp
                )
            },
            textStyle = TextStyle(
                color = AiDroidPalette.TextPrimary,
                fontSize = 13.sp,
                fontFamily = FontFamily.Monospace,
                lineHeight = 19.sp
            ),
            shape = RoundedCornerShape(12.dp),
            colors = darkFieldColors(accentColor)
        )

        // Utility row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CompactChipButton(
                label = if (isTr) "Yapıştır" else "Paste",
                icon = AiDroidIcons.Clipboard,
                accentColor = AiDroidPalette.Info,
                onClick = onPasteClipboard
            )
            if (hasWorkspace) {
                CompactChipButton(
                    label = if (isTr) "Ağaç Ekle" else "Add Tree",
                    icon = AiDroidIcons.Tree,
                    accentColor = AiDroidPalette.Success,
                    onClick = onAttachTree
                )
            }
            if (draft.isNotBlank()) {
                CompactChipButton(
                    label = if (isTr) "Temizle" else "Clear",
                    icon = AiDroidIcons.Trash,
                    accentColor = AiDroidPalette.Danger,
                    onClick = onClear
                )
            }
        }

        // Auto-send toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(AiDroidPalette.SurfaceCard)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isTr) "Otomatik Gönder" else "Auto-Send",
                    color = AiDroidPalette.TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = if (isTr) "Kapalıysa yalnızca sohbet kutusuna yazar."
                    else "When off, inserts into the chat input only.",
                    color = AiDroidPalette.TextMuted,
                    fontSize = 11.sp
                )
            }
            Switch(
                checked = autoSend,
                onCheckedChange = onAutoSendChanged,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = accentColor,
                    uncheckedThumbColor = AiDroidPalette.TextSecondary,
                    uncheckedTrackColor = AiDroidPalette.SurfaceInput
                )
            )
        }

        Button(
            onClick = onSend,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = accentColor)
        ) {
            Icon(
                imageVector = AiDroidIcons.Send,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (isTr) {
                    if (autoSend) "Enjekte Et ve Gönder" else "Sohbet Kutusuna Yaz"
                } else {
                    if (autoSend) "Inject & Send" else "Inject to Input"
                },
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp
            )
        }
    }
}

// =============================================================================
// Sheet 4: Code Block Extractor & Saver
// =============================================================================

@Composable
private fun CodeExtractorSheetContent(
    blocks: List<AiDroidCodeBlock>,
    isExtracting: Boolean,
    hasWorkspace: Boolean,
    customNames: Map<String, String>,
    accentColor: Color,
    isTr: Boolean,
    onRefresh: () -> Unit,
    onEditName: (AiDroidCodeBlock, String) -> Unit,
    onNameOverride: (String, String) -> Unit,
    onCopy: (AiDroidCodeBlock) -> Unit,
    onSaveWorkspace: (AiDroidCodeBlock) -> Unit,
    onSaveAs: (AiDroidCodeBlock) -> Unit,
    onShare: (AiDroidCodeBlock) -> Unit,
    onBatchSave: () -> Unit
) {
    var langFilter by remember { mutableStateOf<String?>(null) }
    var expandedIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    val availableLangs = remember(blocks) {
        blocks.map { it.language.lowercase(Locale.ROOT) }.distinct()
    }
    val visibleBlocks = remember(blocks, langFilter) {
        if (langFilter == null) blocks
        else blocks.filter { it.language.equals(langFilter, ignoreCase = true) }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = if (isTr) "Çıkarılan Kodlar (${blocks.size})" else "Extracted Code (${blocks.size})",
                    color = AiDroidPalette.TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                if (blocks.isNotEmpty()) {
                    val totalLines = blocks.sumOf { it.lineCount }
                    Text(
                        text = if (isTr) "Toplam $totalLines satır" else "$totalLines lines total",
                        color = AiDroidPalette.TextMuted,
                        fontSize = 11.sp
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (blocks.size > 1 && hasWorkspace) {
                    OutlinedButton(
                        onClick = onBatchSave,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.55f)),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = if (isTr) "Tümünü Kaydet" else "Save All",
                            color = accentColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Button(
                    onClick = onRefresh,
                    enabled = !isExtracting,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    if (isExtracting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(13.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                    } else {
                        Icon(
                            imageVector = AiDroidIcons.Refresh,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = if (isTr) "Tara" else "Scan",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Language Filter Chips
        if (availableLangs.size > 1) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    FilterChip(
                        selected = langFilter == null,
                        onClick = { langFilter = null },
                        label = { Text(if (isTr) "Tümü" else "All", fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = AiDroidPalette.SurfaceElevated,
                            labelColor = AiDroidPalette.TextSecondary,
                            selectedContainerColor = accentColor.copy(alpha = 0.2f),
                            selectedLabelColor = accentColor
                        )
                    )
                }
                items(availableLangs, key = { it }) { lang ->
                    FilterChip(
                        selected = langFilter == lang,
                        onClick = { langFilter = if (langFilter == lang) null else lang },
                        label = { Text(lang, fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = AiDroidPalette.SurfaceElevated,
                            labelColor = AiDroidPalette.TextSecondary,
                            selectedContainerColor = accentColor.copy(alpha = 0.2f),
                            selectedLabelColor = accentColor
                        )
                    )
                }
            }
        }

        if (visibleBlocks.isEmpty()) {
            EmptyHintCard(
                title = if (isExtracting) {
                    if (isTr) "Sayfa taranıyor..." else "Scanning page..."
                } else {
                    if (isTr) "Kod bloğu bulunamadı" else "No code blocks found"
                },
                subtitle = if (isTr)
                    "Sohbette kod cevabı oluştuktan sonra 'Tara' butonuna bas."
                else
                    "Tap 'Scan' once the AI finishes rendering a code block."
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(visibleBlocks, key = { it.id }) { block ->
                    val effectiveName = customNames[block.id] ?: block.suggestedFileName
                    val isExpanded = block.id in expandedIds
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = AiDroidPalette.SurfaceCard,
                        border = BorderStroke(1.dp, AiDroidPalette.Hairline)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateContentSize()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Header row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = accentColor.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = block.language.uppercase(Locale.ROOT),
                                        color = accentColor,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { onEditName(block, effectiveName) }
                                ) {
                                    Text(
                                        text = effectiveName,
                                        color = AiDroidPalette.TextPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = buildString {
                                            append("${block.lineCount} ")
                                            append(if (isTr) "satır" else "lines")
                                            append(" · ")
                                            append(FileBridge.formatReadableSize(block.byteSize.toLong()))
                                            block.detectedPathHint?.let { append(" · $it") }
                                        },
                                        color = AiDroidPalette.TextMuted,
                                        fontSize = 10.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { onEditName(block, effectiveName) },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        imageVector = AiDroidIcons.Edit,
                                        contentDescription = if (isTr) "Yeniden adlandır" else "Rename",
                                        tint = AiDroidPalette.TextSecondary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        expandedIds = if (isExpanded) expandedIds - block.id else expandedIds + block.id
                                    },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isExpanded) AiDroidIcons.Collapse else AiDroidIcons.Expand,
                                        contentDescription = if (isTr) "Genişlet" else "Expand",
                                        tint = AiDroidPalette.TextSecondary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }

                            // Code preview box
                            val previewText = if (isExpanded) {
                                block.code
                            } else {
                                block.code.lineSequence().take(7).joinToString("\n").let { head ->
                                    if (block.lineCount > 7) "$head\n..." else head
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = AiDroidPalette.SurfaceInput,
                                border = BorderStroke(1.dp, AiDroidPalette.HairlineSoft),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                SelectionContainer {
                                    Text(
                                        text = previewText,
                                        color = Color(0xFFD5E1F2),
                                        fontSize = 11.sp,
                                        lineHeight = 16.sp,
                                        fontFamily = FontFamily.Monospace,
                                        modifier = Modifier
                                            .horizontalScroll(rememberScrollState())
                                            .padding(10.dp)
                                    )
                                }
                            }

                            // Action row
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                item {
                                    CompactChipButton(
                                        label = if (isTr) "Kopyala" else "Copy",
                                        icon = AiDroidIcons.Copy,
                                        accentColor = accentColor,
                                        onClick = { onCopy(block) }
                                    )
                                }
                                item {
                                    CompactChipButton(
                                        label = if (isTr) "Klasöre Yaz" else "Save Folder",
                                        icon = AiDroidIcons.Save,
                                        accentColor = AiDroidPalette.Success,
                                        onClick = {
                                            onNameOverride(block.id, effectiveName)
                                            onSaveWorkspace(block)
                                        }
                                    )
                                }
                                item {
                                    CompactChipButton(
                                        label = if (isTr) "Farklı Kaydet" else "Save As",
                                        icon = AiDroidIcons.Download,
                                        accentColor = AiDroidPalette.Info,
                                        onClick = { onSaveAs(block) }
                                    )
                                }
                                item {
                                    CompactChipButton(
                                        label = if (isTr) "Paylaş" else "Share",
                                        icon = AiDroidIcons.Share,
                                        accentColor = AiDroidPalette.Warning,
                                        onClick = { onShare(block) }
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

// =============================================================================
// Sheet 5: Tools, Browser Controls & JS Debug Console
// =============================================================================

@Composable
private fun ToolsAndConsoleSheetContent(
    activeTab: AiDroidTabItem?,
    activeProvider: AiDroidProviderItem?,
    bridgeConnected: Boolean,
    isTr: Boolean,
    logs: List<AiDroidLogEntry>,
    accentColor: Color,
    onNavigateUrl: (String) -> Unit,
    onGoHome: () -> Unit,
    onReload: () -> Unit,
    onToggleDesktopMode: (Boolean) -> Unit,
    onToggleLanguage: (Boolean) -> Unit,
    onTestJsBridge: () -> Unit,
    onCollapseBars: () -> Unit,
    onOpenExternal: () -> Unit,
    onCopyLogs: () -> Unit,
    onClearLogs: () -> Unit
) {
    val focusManager = LocalFocusManager.current
    var urlInput by remember(activeTab?.url) {
        mutableStateOf(activeTab?.url?.ifBlank { activeProvider?.homeUrl.orEmpty() }.orEmpty())
    }
    var onlyErrors by remember { mutableStateOf(false) }
    val filteredLogs = remember(logs, onlyErrors) {
        if (onlyErrors) logs.filter { it.level == AiDroidLogLevel.ERROR || it.level == AiDroidLogLevel.WARN }
        else logs
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header + Bridge indicator
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (isTr) "Araçlar & Konsol" else "Tools & Console",
                color = AiDroidPalette.TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
            Surface(
                shape = CircleShape,
                color = if (bridgeConnected) AiDroidPalette.SuccessBg else AiDroidPalette.DangerBg,
                border = BorderStroke(
                    1.dp,
                    if (bridgeConnected) AiDroidPalette.Success.copy(alpha = 0.5f) else AiDroidPalette.Danger.copy(alpha = 0.5f)
                )
            ) {
                Text(
                    text = if (bridgeConnected) {
                        if (isTr) "JS Köprü Aktif" else "JS Bridge Ready"
                    } else {
                        if (isTr) "Köprü Bekliyor" else "Bridge Idle"
                    },
                    color = if (bridgeConnected) AiDroidPalette.Success else AiDroidPalette.Danger,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                )
            }
        }

        // URL Input Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = urlInput,
                onValueChange = { urlInput = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                placeholder = { Text("https://...", fontSize = 12.sp) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(
                    onGo = {
                        focusManager.clearFocus()
                        onNavigateUrl(urlInput)
                    }
                ),
                textStyle = TextStyle(color = AiDroidPalette.TextPrimary, fontSize = 12.sp),
                shape = RoundedCornerShape(10.dp),
                colors = darkFieldColors(accentColor)
            )
            Button(
                onClick = {
                    focusManager.clearFocus()
                    onNavigateUrl(urlInput)
                },
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp)
            ) {
                Text(if (isTr) "Git" else "Go", color = Color.White, fontWeight = FontWeight.SemiBold)
            }
        }

        // Quick action chips
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item {
                CompactChipButton(
                    label = if (isTr) "Ana Sayfa" else "Home",
                    icon = AiDroidIcons.Home,
                    accentColor = accentColor,
                    onClick = onGoHome
                )
            }
            item {
                CompactChipButton(
                    label = if (isTr) "Yenile" else "Reload",
                    icon = AiDroidIcons.Refresh,
                    accentColor = AiDroidPalette.Info,
                    onClick = onReload
                )
            }
            item {
                CompactChipButton(
                    label = if (isTr) "Köprüyü Test Et" else "Test JS Bridge",
                    icon = AiDroidIcons.Terminal,
                    accentColor = AiDroidPalette.Success,
                    onClick = onTestJsBridge
                )
            }
            item {
                CompactChipButton(
                    label = if (isTr) "Tam Ekran" else "Fullscreen",
                    icon = AiDroidIcons.Collapse,
                    accentColor = AiDroidPalette.Warning,
                    onClick = onCollapseBars
                )
            }
            item {
                CompactChipButton(
                    label = if (isTr) "Dış Tarayıcı" else "Open Browser",
                    icon = AiDroidIcons.External,
                    accentColor = AiDroidPalette.TextSecondary,
                    onClick = onOpenExternal
                )
            }
        }

        // Toggles card
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = AiDroidPalette.SurfaceCard,
            border = BorderStroke(1.dp, AiDroidPalette.HairlineSoft)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                SettingToggleRow(
                    title = if (isTr) "Masaüstü Görünümü (PC UA)" else "Desktop Mode (PC UA)",
                    subtitle = if (isTr) "Web sitesini masaüstü arayüzüyle yükler." else "Loads desktop layout & user agent.",
                    checked = activeTab?.desktopMode == true,
                    accentColor = accentColor,
                    onCheckedChange = onToggleDesktopMode
                )
                Hairline()
                SettingToggleRow(
                    title = if (isTr) "Türkçe Arayüz" else "Turkish UI",
                    subtitle = if (isTr) "Kapalıysa İngilizce prompt & etiketler kullanılır." else "Switch labels and prompt headers to Turkish.",
                    checked = isTr,
                    accentColor = accentColor,
                    onCheckedChange = onToggleLanguage
                )
            }
        }

        // Console Log Panel
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (isTr) "JS & Köprü Logları (${filteredLogs.size})" else "JS & Bridge Logs (${filteredLogs.size})",
                color = AiDroidPalette.TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    onClick = { onlyErrors = !onlyErrors },
                    shape = RoundedCornerShape(6.dp),
                    color = if (onlyErrors) AiDroidPalette.DangerBg else AiDroidPalette.SurfaceElevated,
                    border = BorderStroke(1.dp, if (onlyErrors) AiDroidPalette.Danger else AiDroidPalette.Hairline)
                ) {
                    Text(
                        text = if (isTr) "Hatalar" else "Errors",
                        color = if (onlyErrors) AiDroidPalette.Danger else AiDroidPalette.TextSecondary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                if (logs.isNotEmpty()) {
                    IconButton(onClick = onCopyLogs, modifier = Modifier.size(28.dp)) {
                        Icon(
                            imageVector = AiDroidIcons.Copy,
                            contentDescription = if (isTr) "Kopyala" else "Copy",
                            tint = AiDroidPalette.TextSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    IconButton(onClick = onClearLogs, modifier = Modifier.size(28.dp)) {
                        Icon(
                            imageVector = AiDroidIcons.Trash,
                            contentDescription = if (isTr) "Temizle" else "Clear",
                            tint = AiDroidPalette.Danger,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(10.dp),
            color = AiDroidPalette.SurfaceInput,
            border = BorderStroke(1.dp, AiDroidPalette.HairlineSoft),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 90.dp, max = 210.dp)
        ) {
            if (filteredLogs.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isTr) "Kayıt yok." else "No logs recorded.",
                        color = AiDroidPalette.TextMuted,
                        fontSize = 12.sp
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    items(filteredLogs.reversed(), key = { it.id }) { entry ->
                        val lvlColor = when (entry.level) {
                            AiDroidLogLevel.ERROR -> AiDroidPalette.Danger
                            AiDroidLogLevel.WARN -> AiDroidPalette.Warning
                            AiDroidLogLevel.JS -> accentColor
                            AiDroidLogLevel.INFO -> AiDroidPalette.Info
                        }
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = entry.level.name,
                                    color = lvlColor,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                                Text(
                                    text = "${entry.timestamp} · ${entry.source}",
                                    color = AiDroidPalette.TextMuted,
                                    fontSize = 9.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            Text(
                                text = entry.message,
                                color = AiDroidPalette.TextPrimary,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                lineHeight = 14.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

// =============================================================================
// Dialogs
// =============================================================================

@Composable
private fun ConflictOverwriteDialog(
    fileName: String,
    isTr: Boolean,
    accentColor: Color,
    onOverwrite: () -> Unit,
    onSaveCopy: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AiDroidPalette.SurfaceElevated,
        titleContentColor = AiDroidPalette.TextPrimary,
        textContentColor = AiDroidPalette.TextSecondary,
        title = {
            Text(
                text = if (isTr) "Dosya Zaten Var" else "File Already Exists",
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Text(
                text = if (isTr)
                    "'$fileName' bu klasörde zaten bulunuyor. Üzerine mi yazılsın, yoksa kopya olarak mı kaydedilsin?"
                else
                    "'$fileName' already exists in this folder. Overwrite it or save a numbered copy?",
                fontSize = 13.sp
            )
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = onSaveCopy) {
                    Text(if (isTr) "Kopya Kaydet" else "Save Copy", color = accentColor)
                }
                Button(
                    onClick = onOverwrite,
                    colors = ButtonDefaults.buttonColors(containerColor = AiDroidPalette.Danger)
                ) {
                    Text(if (isTr) "Üzerine Yaz" else "Overwrite", color = Color.White)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isTr) "İptal" else "Cancel", color = AiDroidPalette.TextSecondary)
            }
        }
    )
}

@Composable
private fun RenameSaveDialog(
    initialName: String,
    hasWorkspace: Boolean,
    isTr: Boolean,
    accentColor: Color,
    onSaveWorkspace: (String) -> Unit,
    onSaveAs: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AiDroidPalette.SurfaceElevated,
        titleContentColor = AiDroidPalette.TextPrimary,
        textContentColor = AiDroidPalette.TextSecondary,
        title = {
            Text(
                text = if (isTr) "Dosya Adını Düzenle" else "Edit File Name",
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                label = { Text(if (isTr) "Dosya adı" else "Filename") },
                textStyle = TextStyle(color = AiDroidPalette.TextPrimary, fontFamily = FontFamily.Monospace),
                shape = RoundedCornerShape(10.dp),
                colors = darkFieldColors(accentColor)
            )
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(
                    onClick = { onSaveAs(FileBridge.sanitizeFileName(name)) },
                    enabled = name.isNotBlank()
                ) {
                    Text(if (isTr) "Farklı Kaydet" else "Save As", color = AiDroidPalette.Info)
                }
                if (hasWorkspace) {
                    Button(
                        onClick = { onSaveWorkspace(FileBridge.sanitizeFileName(name)) },
                        enabled = name.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = accentColor)
                    ) {
                        Text(if (isTr) "Kaydet" else "Save", color = Color.White)
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isTr) "İptal" else "Cancel", color = AiDroidPalette.TextSecondary)
            }
        }
    )
}

@Composable
private fun CreateWorkspaceFileDialog(
    isTr: Boolean,
    accentColor: Color,
    initialClipboard: String,
    onCreate: (fileName: String, content: String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("new_file.kt") }
    var body by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AiDroidPalette.SurfaceElevated,
        titleContentColor = AiDroidPalette.TextPrimary,
        textContentColor = AiDroidPalette.TextSecondary,
        title = {
            Text(
                text = if (isTr) "Yeni Dosya Oluştur" else "Create New File",
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(if (isTr) "Dosya adı" else "File name") },
                    textStyle = TextStyle(color = AiDroidPalette.TextPrimary, fontFamily = FontFamily.Monospace),
                    shape = RoundedCornerShape(10.dp),
                    colors = darkFieldColors(accentColor)
                )
                OutlinedTextField(
                    value = body,
                    onValueChange = { body = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 90.dp, max = 170.dp),
                    label = { Text(if (isTr) "İçerik (opsiyonel)" else "Content (optional)") },
                    textStyle = TextStyle(
                        color = AiDroidPalette.TextPrimary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp
                    ),
                    shape = RoundedCornerShape(10.dp),
                    colors = darkFieldColors(accentColor)
                )
                if (initialClipboard.isNotBlank()) {
                    TextButton(
                        onClick = { body = initialClipboard },
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Text(
                            text = if (isTr) "Panodan doldur" else "Fill from clipboard",
                            color = accentColor,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(FileBridge.sanitizeFileName(name), body) },
                enabled = name.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = accentColor)
            ) {
                Text(if (isTr) "Oluştur" else "Create", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isTr) "İptal" else "Cancel", color = AiDroidPalette.TextSecondary)
            }
        }
    )
}

@Composable
private fun FilePreviewDialog(
    preview: FilePreviewData,
    isTr: Boolean,
    accentColor: Color,
    onCopy: () -> Unit,
    onInject: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AiDroidPalette.SurfaceElevated,
        titleContentColor = AiDroidPalette.TextPrimary,
        textContentColor = AiDroidPalette.TextSecondary,
        title = {
            Column {
                Text(
                    text = preview.title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val info = buildString {
                    if (preview.subtitle.isNotBlank()) append(preview.subtitle)
                    if (preview.truncated) {
                        if (isNotEmpty()) append(" · ")
                        append(if (isTr) "kırpıldı" else "truncated")
                    }
                }
                if (info.isNotBlank()) {
                    Text(text = info, color = AiDroidPalette.TextMuted, fontSize = 11.sp)
                }
            }
        },
        text = {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = AiDroidPalette.SurfaceInput,
                border = BorderStroke(1.dp, AiDroidPalette.HairlineSoft),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
            ) {
                SelectionContainer {
                    Text(
                        text = preview.content.ifBlank { if (isTr) "(boş dosya)" else "(empty file)" },
                        color = Color(0xFFD5E1F2),
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .horizontalScroll(rememberScrollState())
                            .padding(10.dp)
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = onCopy) {
                    Text(if (isTr) "Kopyala" else "Copy", color = AiDroidPalette.Info)
                }
                Button(
                    onClick = onInject,
                    colors = ButtonDefaults.buttonColors(containerColor = accentColor)
                ) {
                    Text(if (isTr) "Enjekte Et" else "Inject", color = Color.White)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isTr) "Kapat" else "Close", color = AiDroidPalette.TextSecondary)
            }
        }
    )
}

@Composable
private fun BatchSaveReportDialog(
    summary: BatchSaveSummary,
    isTr: Boolean,
    accentColor: Color,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AiDroidPalette.SurfaceElevated,
        titleContentColor = AiDroidPalette.TextPrimary,
        textContentColor = AiDroidPalette.TextSecondary,
        title = {
            Text(
                text = if (isTr) "Toplu Kayıt Özeti" else "Batch Save Summary",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (summary.savedNames.isNotEmpty()) {
                    Text(
                        text = if (isTr) "Kaydedilen (${summary.savedNames.size}): ${summary.savedNames.joinToString(", ")}"
                        else "Saved (${summary.savedNames.size}): ${summary.savedNames.joinToString(", ")}",
                        color = AiDroidPalette.Success,
                        fontSize = 12.sp
                    )
                }
                if (summary.skippedNames.isNotEmpty()) {
                    Text(
                        text = if (isTr) "Zaten var / atlandı (${summary.skippedNames.size}): ${summary.skippedNames.joinToString(", ")}"
                        else "Already existed / skipped (${summary.skippedNames.size}): ${summary.skippedNames.joinToString(", ")}",
                        color = AiDroidPalette.Warning,
                        fontSize = 12.sp
                    )
                }
                if (summary.failedPairs.isNotEmpty()) {
                    Text(
                        text = if (isTr) "Hata (${summary.failedPairs.size}): ${summary.failedPairs.joinToString { "${it.first} (${it.second})" }}"
                        else "Failed (${summary.failedPairs.size}): ${summary.failedPairs.joinToString { "${it.first} (${it.second})" }}",
                        color = AiDroidPalette.Danger,
                        fontSize = 12.sp
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = accentColor)
            ) {
                Text(if (isTr) "Tamam" else "OK", color = Color.White)
            }
        }
    )
}

// =============================================================================
// Shared UI Atoms
// =============================================================================

@Composable
private fun Hairline() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(AiDroidPalette.HairlineSoft)
    )
}

@Composable
private fun SegmentedPill(
    label: String,
    selected: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(9.dp),
        color = if (selected) accentColor.copy(alpha = 0.22f) else Color.Transparent,
        border = if (selected) BorderStroke(1.dp, accentColor.copy(alpha = 0.55f)) else null
    ) {
        Text(
            text = label,
            color = if (selected) AiDroidPalette.TextPrimary else AiDroidPalette.TextSecondary,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(vertical = 8.dp)
        )
    }
}

@Composable
private fun ActionCardTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accentColor: Color,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(13.dp),
        color = AiDroidPalette.SurfaceCard,
        border = BorderStroke(1.dp, AiDroidPalette.HairlineSoft)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accentColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = AiDroidPalette.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = subtitle,
                    color = AiDroidPalette.TextMuted,
                    fontSize = 11.sp,
                    lineHeight = 15.sp
                )
            }
            Icon(
                imageVector = AiDroidIcons.ArrowRight,
                contentDescription = null,
                tint = AiDroidPalette.TextMuted,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun CompactChipButton(
    label: String,
    icon: ImageVector,
    accentColor: Color,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(9.dp),
        color = AiDroidPalette.SurfaceElevated,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                color = AiDroidPalette.TextPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    accentColor: Color,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = AiDroidPalette.TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                color = AiDroidPalette.TextMuted,
                fontSize = 11.sp
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = accentColor,
                uncheckedThumbColor = AiDroidPalette.TextSecondary,
                uncheckedTrackColor = AiDroidPalette.SurfaceInput
            )
        )
    }
}

@Composable
private fun EmptyHintCard(
    title: String,
    subtitle: String
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = AiDroidPalette.SurfaceCard,
        border = BorderStroke(1.dp, AiDroidPalette.HairlineSoft),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                color = AiDroidPalette.TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                color = AiDroidPalette.TextMuted,
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
                lineHeight = 16.sp
            )
        }
    }
}

@Composable
private fun darkFieldColors(accentColor: Color) = OutlinedTextFieldDefaults.colors(
    focusedTextColor = AiDroidPalette.TextPrimary,
    unfocusedTextColor = AiDroidPalette.TextPrimary,
    focusedContainerColor = AiDroidPalette.SurfaceInput,
    unfocusedContainerColor = AiDroidPalette.SurfaceInput,
    cursorColor = accentColor,
    focusedBorderColor = accentColor,
    unfocusedBorderColor = AiDroidPalette.Hairline,
    focusedLabelColor = accentColor,
    unfocusedLabelColor = AiDroidPalette.TextMuted,
    focusedPlaceholderColor = AiDroidPalette.TextMuted,
    unfocusedPlaceholderColor = AiDroidPalette.TextMuted
)

// =============================================================================
// Utility Helpers
// =============================================================================

private val HEADER_FILE_REGEX = Regex(
    """^(?://|#|/\*|<!--|--)\s*([A-Za-z0-9_.\-/]+\.[A-Za-z0-9]{1,8})\s*(?:\*/|-->)?$"""
)
private val KOTLIN_TOP_DECL_REGEX = Regex(
    """^(?:public\s+|internal\s+|private\s+|abstract\s+|open\s+|data\s+|sealed\s+|enum\s+)*(?:class|object|interface)\s+([A-Za-z_][A-Za-z0-9_]*)"""
)

private fun detectCodeFileName(code: String, lang: String, index: Int): DetectedFileInfo {
    val firstLines = code.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.take(4).toList()
    for (line in firstLines) {
        val match = HEADER_FILE_REGEX.find(line)
        if (match != null) {
            val rawPath = match.groupValues[1].trim()
            val baseName = FileBridge.sanitizeFileName(rawPath.substringAfterLast('/'))
            val hint = if (rawPath.contains('/')) rawPath else null
            return DetectedFileInfo(fileName = baseName, pathHint = hint)
        }
    }
    val lowerLang = lang.lowercase(Locale.ROOT)
    if (lowerLang == "kotlin" || lowerLang == "kt") {
        for (line in code.lineSequence().take(40)) {
            val match = KOTLIN_TOP_DECL_REGEX.find(line.trim())
            if (match != null) {
                val declName = match.groupValues[1]
                return DetectedFileInfo(fileName = FileBridge.sanitizeFileName("$declName.kt"), pathHint = null)
            }
        }
    }
    return DetectedFileInfo(
        fileName = FileBridge.suggestFileName(lang, index),
        pathHint = null
    )
}

private fun deduplicateFileName(fileName: String): String {
    val dot = fileName.lastIndexOf('.')
    val stamp = (System.currentTimeMillis() / 1000L) % 1000L
    return if (dot > 0) {
        val stem = fileName.substring(0, dot)
        val ext = fileName.substring(dot)
        "${stem}_$stamp$ext"
    } else {
        "${fileName}_$stamp"
    }
}

private fun extractHostLabel(rawUrl: String): String {
    if (rawUrl.isBlank()) return ""
    return runCatching {
        Uri.parse(rawUrl).host?.removePrefix("www.").orEmpty()
    }.getOrDefault("")
}

private fun normalizeUserUrl(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isBlank()) return null
    val withScheme = when {
        trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed
        trimmed.contains(".") && !trimmed.contains(" ") -> "https://$trimmed"
        else -> return null
    }
    val host = runCatching { Uri.parse(withScheme).host }.getOrNull()
    return if (!host.isNullOrBlank()) withScheme else null
}

private fun shareFileSafely(context: Context, fileName: String, content: String): Boolean {
    return runCatching {
        val safeName = FileBridge.sanitizeFileName(fileName)
        val uri = FileBridge.exportToCacheFile(context, safeName, content)
        val mime = FileBridge.guessMimeFromFileName(safeName)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, safeName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(sendIntent, safeName).apply {
            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
        true
    }.getOrDefault(false)
}

// =============================================================================
// Zero-Dependency Crisp Vector Icons (no material-icons-extended needed!)
// =============================================================================

private object AiDroidIcons {
    private fun strokeIcon(name: String, block: PathBuilder.() -> Unit): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
                pathBuilder = block
            )
        }.build()

    val ArrowLeft: ImageVector by lazy {
        strokeIcon("arrow_left") {
            moveTo(15f, 18f); lineTo(9f, 12f); lineTo(15f, 6f)
        }
    }

    val ArrowRight: ImageVector by lazy {
        strokeIcon("arrow_right") {
            moveTo(9f, 18f); lineTo(15f, 12f); lineTo(9f, 6f)
        }
    }

    val Refresh: ImageVector by lazy {
        strokeIcon("refresh") {
            moveTo(20f, 12f)
            curveTo(20f, 16.4f, 16.4f, 20f, 12f, 20f)
            curveTo(7.6f, 20f, 4f, 16.4f, 4f, 12f)
            curveTo(4f, 7.6f, 7.6f, 4f, 12f, 4f)
            curveTo(14.8f, 4f, 17.3f, 5.5f, 18.7f, 7.8f)
            moveTo(19f, 4f); lineTo(19f, 8.2f); lineTo(14.8f, 8.2f)
        }
    }

    val Plus: ImageVector by lazy {
        strokeIcon("plus") {
            moveTo(12f, 5f); lineTo(12f, 19f)
            moveTo(5f, 12f); lineTo(19f, 12f)
        }
    }

    val Close: ImageVector by lazy {
        strokeIcon("close") {
            moveTo(6f, 6f); lineTo(18f, 18f)
            moveTo(18f, 6f); lineTo(6f, 18f)
        }
    }

    val Check: ImageVector by lazy {
        strokeIcon("check") {
            moveTo(5f, 12.5f); lineTo(9.8f, 17.2f); lineTo(19f, 7f)
        }
    }

    val Folder: ImageVector by lazy {
        strokeIcon("folder") {
            moveTo(3f, 7.5f)
            curveTo(3f, 6.4f, 3.9f, 5.5f, 5f, 5.5f)
            lineTo(9.5f, 5.5f); lineTo(11.5f, 7.8f); lineTo(19f, 7.8f)
            curveTo(20.1f, 7.8f, 21f, 8.7f, 21f, 9.8f)
            lineTo(21f, 17.5f)
            curveTo(21f, 18.6f, 20.1f, 19.5f, 19f, 19.5f)
            lineTo(5f, 19.5f)
            curveTo(3.9f, 19.5f, 3f, 18.6f, 3f, 17.5f)
            close()
        }
    }

    val Code: ImageVector by lazy {
        strokeIcon("code") {
            moveTo(8.5f, 8f); lineTo(4f, 12f); lineTo(8.5f, 16f)
            moveTo(15.5f, 8f); lineTo(20f, 12f); lineTo(15.5f, 16f)
            moveTo(13.5f, 6f); lineTo(10.5f, 18f)
        }
    }

    val Send: ImageVector by lazy {
        strokeIcon("send") {
            moveTo(21f, 3f); lineTo(10f, 14f)
            moveTo(21f, 3f); lineTo(14.5f, 21f); lineTo(10f, 14f); lineTo(3f, 9.5f); close()
        }
    }

    val Terminal: ImageVector by lazy {
        strokeIcon("terminal") {
            moveTo(4f, 6f); lineTo(20f, 6f); lineTo(20f, 18f); lineTo(4f, 18f); close()
            moveTo(8f, 10f); lineTo(11f, 12.5f); lineTo(8f, 15f)
            moveTo(13f, 15f); lineTo(16.5f, 15f)
        }
    }

    val Upload: ImageVector by lazy {
        strokeIcon("upload") {
            moveTo(12f, 16f); lineTo(12f, 5f)
            moveTo(7.5f, 9.5f); lineTo(12f, 5f); lineTo(16.5f, 9.5f)
            moveTo(5f, 19f); lineTo(19f, 19f)
        }
    }

    val Download: ImageVector by lazy {
        strokeIcon("download") {
            moveTo(12f, 4f); lineTo(12f, 15f)
            moveTo(7.5f, 10.5f); lineTo(12f, 15f); lineTo(16.5f, 10.5f)
            moveTo(5f, 19f); lineTo(19f, 19f)
        }
    }

    val Save: ImageVector by lazy {
        strokeIcon("save") {
            moveTo(5f, 4f); lineTo(16.5f, 4f); lineTo(20f, 7.5f); lineTo(20f, 20f); lineTo(4f, 20f); lineTo(4f, 5f); close()
            moveTo(8f, 4f); lineTo(8f, 9f); lineTo(15f, 9f); lineTo(15f, 4f)
            moveTo(8f, 20f); lineTo(8f, 14f); lineTo(16f, 14f); lineTo(16f, 20f)
        }
    }

    val Copy: ImageVector by lazy {
        strokeIcon("copy") {
            moveTo(9f, 9f); lineTo(19f, 9f); lineTo(19f, 19f); lineTo(9f, 19f); close()
            moveTo(15f, 9f); lineTo(15f, 5f); lineTo(5f, 5f); lineTo(5f, 15f); lineTo(9f, 15f)
        }
    }

    val Share: ImageVector by lazy {
        strokeIcon("share") {
            moveTo(16.5f, 6.5f); lineTo(7.5f, 11.2f)
            moveTo(16.5f, 17.5f); lineTo(7.5f, 12.8f)
            moveTo(18f, 5f); lineTo(19f, 6f); lineTo(18f, 7f); lineTo(17f, 6f); close()
            moveTo(18f, 17f); lineTo(19f, 18f); lineTo(18f, 19f); lineTo(17f, 18f); close()
            moveTo(6f, 11f); lineTo(7f, 12f); lineTo(6f, 13f); lineTo(5f, 12f); close()
        }
    }

    val Search: ImageVector by lazy {
        strokeIcon("search") {
            moveTo(11f, 4f)
            curveTo(14.9f, 4f, 18f, 7.1f, 18f, 11f)
            curveTo(18f, 14.9f, 14.9f, 18f, 11f, 18f)
            curveTo(7.1f, 18f, 4f, 14.9f, 4f, 11f)
            curveTo(4f, 7.1f, 7.1f, 4f, 11f, 4f)
            moveTo(16.2f, 16.2f); lineTo(20.2f, 20.2f)
        }
    }

    val Edit: ImageVector by lazy {
        strokeIcon("edit") {
            moveTo(4f, 20f); lineTo(8f, 19f); lineTo(19f, 8f); lineTo(16f, 5f); lineTo(5f, 16f); close()
            moveTo(13.5f, 7.5f); lineTo(16.5f, 10.5f)
        }
    }

    val Trash: ImageVector by lazy {
        strokeIcon("trash") {
            moveTo(4f, 7f); lineTo(20f, 7f)
            moveTo(9f, 7f); lineTo(9f, 4.5f); lineTo(15f, 4.5f); lineTo(15f, 7f)
            moveTo(6.5f, 7f); lineTo(7.5f, 20f); lineTo(16.5f, 20f); lineTo(17.5f, 7f)
        }
    }

    val Tree: ImageVector by lazy {
        strokeIcon("tree") {
            moveTo(6f, 4f); lineTo(6f, 18f); lineTo(12f, 18f)
            moveTo(6f, 10f); lineTo(12f, 10f)
            moveTo(14f, 8f); lineTo(20f, 8f); lineTo(20f, 12f); lineTo(14f, 12f); close()
            moveTo(14f, 16f); lineTo(20f, 16f); lineTo(20f, 20f); lineTo(14f, 20f); close()
        }
    }

    val Clipboard: ImageVector by lazy {
        strokeIcon("clipboard") {
            moveTo(9f, 5f); lineTo(15f, 5f); lineTo(15f, 3.5f); lineTo(9f, 3.5f); close()
            moveTo(9f, 5f); lineTo(6f, 5f); lineTo(6f, 20f); lineTo(18f, 20f); lineTo(18f, 5f); lineTo(15f, 5f)
            moveTo(9.5f, 11f); lineTo(14.5f, 11f)
            moveTo(9.5f, 15f); lineTo(14.5f, 15f)
        }
    }

    val Lock: ImageVector by lazy {
        strokeIcon("lock") {
            moveTo(6f, 11f); lineTo(18f, 11f); lineTo(18f, 20f); lineTo(6f, 20f); close()
            moveTo(8.5f, 11f); lineTo(8.5f, 8f)
            curveTo(8.5f, 5.8f, 10f, 4.2f, 12f, 4.2f)
            curveTo(14f, 4.2f, 15.5f, 5.8f, 15.5f, 8f)
            lineTo(15.5f, 11f)
        }
    }

    val Home: ImageVector by lazy {
        strokeIcon("home") {
            moveTo(4f, 11f); lineTo(12f, 4f); lineTo(20f, 11f)
            moveTo(6.5f, 10f); lineTo(6.5f, 19.5f); lineTo(17.5f, 19.5f); lineTo(17.5f, 10f)
        }
    }

    val Warning: ImageVector by lazy {
        strokeIcon("warning") {
            moveTo(12f, 4f); lineTo(21f, 19.5f); lineTo(3f, 19.5f); close()
            moveTo(12f, 10f); lineTo(12f, 14f)
            moveTo(12f, 16.8f); lineTo(12f, 17f)
        }
    }

    val Expand: ImageVector by lazy {
        strokeIcon("expand") {
            moveTo(14f, 4f); lineTo(20f, 4f); lineTo(20f, 10f)
            moveTo(10f, 20f); lineTo(4f, 20f); lineTo(4f, 14f)
            moveTo(20f, 4f); lineTo(13.5f, 10.5f)
            moveTo(4f, 20f); lineTo(10.5f, 13.5f)
        }
    }

    val Collapse: ImageVector by lazy {
        strokeIcon("collapse") {
            moveTo(4f, 10f); lineTo(10f, 10f); lineTo(10f, 4f)
            moveTo(20f, 14f); lineTo(14f, 14f); lineTo(14f, 20f)
            moveTo(10f, 10f); lineTo(4f, 4f)
            moveTo(14f, 14f); lineTo(20f, 20f)
        }
    }

    val External: ImageVector by lazy {
        strokeIcon("external") {
            moveTo(14f, 4f); lineTo(20f, 4f); lineTo(20f, 10f)
            moveTo(20f, 4f); lineTo(11f, 13f)
            moveTo(18f, 13f); lineTo(18f, 19f); lineTo(5f, 19f); lineTo(5f, 6f); lineTo(11f, 6f)
        }
    }

    val Spark: ImageVector by lazy {
        strokeIcon("spark") {
            moveTo(12f, 3.5f); lineTo(14.1f, 9.9f); lineTo(20.5f, 12f); lineTo(14.1f, 14.1f)
            lineTo(12f, 20.5f); lineTo(9.9f, 14.1f); lineTo(3.5f, 12f); lineTo(9.9f, 9.9f); close()
        }
    }
}
'''

with open("AiDroidScreen.kt", "w", encoding="utf-8") as f:
    f.write(aidroid_screen_kt)

# --- Exhaustive Static Audit ---
import re

def strip_strings_and_comments(code):
    out = []
    i = 0
    n = len(code)
    while i < n:
        if code.startswith('"""', i):
            j = code.find('"""', i + 3)
            out.append(' ' * ((j + 3 - i) if j != -1 else n - i))
            i = (j + 3) if j != -1 else n
        elif code.startswith('//', i):
            j = code.find('\n', i)
            out.append(' ' * ((j - i) if j != -1 else n - i))
            i = j if j != -1 else n
        elif code.startswith('/*', i):
            j = code.find('*/', i + 2)
            out.append(' ' * ((j + 2 - i) if j != -1 else n - i))
            i = (j + 2) if j != -1 else n
        elif code[i] == '"':
            j = i + 1
            while j < n:
                if code[j] == '\\':
                    j += 2
                    continue
                if code[j] == '"':
                    j += 1
                    break
                j += 1
            out.append(' ' * (j - i))
            i = j
        elif code[i] == "'":
            j = i + 1
            while j < n:
                if code[j] == '\\':
                    j += 2
                    continue
                if code[j] == "'":
                    j += 1
                    break
                j += 1
            out.append(' ' * (j - i))
            i = j
        else:
            out.append(code[i])
            i += 1
    return ''.join(out)

clean = strip_strings_and_comments(aidroid_screen_kt)
print("Total lines:", aidroid_screen_kt.count('\n') + 1)
print("Total chars:", len(aidroid_screen_kt))
print("Braces {}:", clean.count('{'), clean.count('}'))
print("Parens ():", clean.count('('), clean.count(')'))
print("Brackets []:", clean.count('['), clean.count(']'))

# Check FileBridge references against exact FileBridge_3.kt symbols
fb_valid = {
    "MAX_SINGLE_FILE_BYTES", "MAX_PROMPT_INJECT_CHARS", "DEFAULT_SHARE_SUBDIR",
    "IGNORED_DIRS", "BINARY_EXTENSIONS", "buildFileChooserIntent", "parseFileChooserResult",
    "copyToClipboard", "readClipboardText", "getDisplayName", "getFileMeta",
    "readTextFromUri", "readTextFromUriAsync", "formatCodeBlockForPrompt",
    "buildMultiFilePromptPayload", "persistTreePermission", "listDirectory",
    "buildDirectoryTree", "findChildByName", "writeFileToDirectory", "writeTextToUri",
    "exportToCacheFile", "isLikelyBinaryName", "guessMimeFromFileName", "suggestFileName",
    "formatReadableSize", "prettyTreePath", "sanitizeFileName"
}
fb_refs = set(re.findall(r'FileBridge\.([A-Za-z0-9_]+)', aidroid_screen_kt))
print("FileBridge refs:", sorted(fb_refs))
print("Invalid FileBridge refs:", fb_refs - fb_valid)

# Check AiDroidIcons references vs definitions
icon_defs = set(re.findall(r'val\s+([A-Z][A-Za-z0-9_]*)\s*:\s*ImageVector', aidroid_screen_kt))
icon_refs = set(re.findall(r'AiDroidIcons\.([A-Za-z0-9_]+)', aidroid_screen_kt))
print("Missing icons:", icon_refs - icon_defs)
print("Unused icons:", icon_defs - icon_refs)

# Check risky imports / deprecated APIs
for bad in [
    "material.icons", "java.time", "LocalClipboardManager", "Divider(",
    "CreateDocument()", "combinedClickable", "FlowRow", "basicMarquee", "TODO("
]:
    if bad in aidroid_screen_kt:
        print("WARNING found:", bad)
print("Risky pattern check complete.")

# Check Kotlin parameter named-argument consistency for FileBridge calls
for m in re.finditer(r'FileBridge\.(\w+)\s*\(([^)]*)\)', aidroid_screen_kt, re.S):
    fn = m.group(1)
    if fn in {"listDirectory", "buildDirectoryTree", "writeFileToDirectory", "buildMultiFilePromptPayload", "formatCodeBlockForPrompt"}:
        print(f"Call {fn}:", ' '.join(m.group(2).split())[:140])
