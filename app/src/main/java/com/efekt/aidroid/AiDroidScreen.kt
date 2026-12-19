package com.efekt.aidroid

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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

object AiDroidPalette {
    val Background = Color(0xFF0A0A0D)
    val Surface = Color(0xFF13131A)
    val SurfaceVariant = Color(0xFF1C1C26)
    val SurfaceElevated = Color(0xFF232330)
    val Border = Color(0xFF262635)
    val Accent = Color(0xFF6366F1)
    val AccentSoft = Color(0xFF1E1F3A)
    val TextPrimary = Color(0xFFF3F4F6)
    val TextSecondary = Color(0xFF9CA3AF)
    val TextMuted = Color(0xFF6B7280)
    val Success = Color(0xFF10B981)
    val Warning = Color(0xFFF59E0B)
    val Error = Color(0xFFEF4444)
}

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
    val url: String,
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
    val code: String,
    val suggestedFileName: String
) {
    companion object {
        fun fromRaw(index: Int, language: String, code: String): AiDroidCodeBlock {
            val cleanLang = language.trim().lowercase(Locale.ROOT)
            val ext = when (cleanLang) {
                "kotlin", "kt" -> "kt"
                "java" -> "java"
                "python", "py" -> "py"
                "javascript", "js" -> "js"
                "typescript", "ts" -> "ts"
                "html" -> "html"
                "css" -> "css"
                "json" -> "json"
                "xml" -> "xml"
                "yaml", "yml" -> "yml"
                "markdown", "md" -> "md"
                "bash", "sh", "shell" -> "sh"
                "sql" -> "sql"
                "c" -> "c"
                "cpp", "c++" -> "cpp"
                "rust", "rs" -> "rs"
                "go" -> "go"
                else -> "txt"
            }
            return AiDroidCodeBlock(
                id = "block_$index",
                index = index,
                language = cleanLang.ifEmpty { "text" },
                code = code,
                suggestedFileName = "snippet_${index + 1}.$ext"
            )
        }
    }
}

enum class AiDroidLogLevel { INFO, WARN, ERROR, JS }

@Immutable
data class AiDroidLogEntry(
    val id: String,
    val timestamp: String,
    val level: AiDroidLogLevel,
    val source: String,
    val message: String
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
    val bridgeConnected: Boolean = false
)

data class AiDroidScreenCallbacks(
    val onSelectProvider: (String) -> Unit = {},
    val onSelectTab: (String) -> Unit = {},
    val onNewTab: (String) -> Unit = {},
    val onCloseTab: (String) -> Unit = {},
    val onGoBack: () -> Unit = {},
    val onGoForward: () -> Unit = {},
    val onReload: () -> Unit = {},
    val onGoHome: () -> Unit = {},
    val onNavigateUrl: (String) -> Unit = {},
    val onToggleDesktopMode: (Boolean) -> Unit = {},
    val onInjectPrompt: (String, Boolean) -> Unit = { _, _ -> },
    val onRequestExtractCodeBlocks: () -> Unit = {},
    val onTestJsBridge: () -> Unit = {},
    val onClearConsoleLogs: () -> Unit = {},
    val onWorkspaceConnected: (Uri, String) -> Unit = { _, _ -> },
    val onWorkspaceDisconnected: () -> Unit = {},
    val onToggleLanguage: (Boolean) -> Unit = {},
    val onToggleToolbarCollapsed: (Boolean) -> Unit = {},
    val onOpenExternalBrowser: (String) -> Unit = {}
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiDroidScreen(
    state: AiDroidScreenState,
    callbacks: AiDroidScreenCallbacks,
    modifier: Modifier = Modifier,
    webViewContent: @Composable (AiDroidProviderItem?, AiDroidTabItem?) -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current

    val activeProvider = remember(state.providers, state.activeProviderId) {
        state.providers.find { it.id == state.activeProviderId } ?: state.providers.firstOrNull()
    }
    val activeTab = remember(state.tabs, state.activeTabId) {
        state.tabs.find { it.id == state.activeTabId } ?: state.tabs.firstOrNull()
    }

    var showToolsSheet by rememberSaveable { mutableStateOf(false) }
    var showCodeSheet by rememberSaveable { mutableStateOf(false) }
    var showWorkspaceSheet by rememberSaveable { mutableStateOf(false) }
    var showConsoleSheet by rememberSaveable { mutableStateOf(false) }
    var showPromptDialog by rememberSaveable { mutableStateOf(false) }
    var showUrlDialog by rememberSaveable { mutableStateOf(false) }
    var customBlockNames by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    val tr = state.isTurkish

    fun showStatus(msg: String) {
        statusBanner = msg
        scope.launch {
            delay(2600)
            if (statusBanner == msg) statusBanner = null
        }
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            runCatching {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                context.contentResolver.takePersistableUriPermission(treeUri, flags)
                val docId = DocumentsContract.getTreeDocumentId(treeUri)
                callbacks.onWorkspaceConnected(treeUri, docId)
                showStatus(if (tr) "Klasör bağlandı" else "Folder connected")
            }.onFailure {
                showStatus(if (tr) "Klasör izni alınamadı" else "Failed to grant folder permission")
            }
        }
    }

    val fileToPromptLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        val name = FileBridge.resolveDisplayName(context, uri)
                        val text = FileBridge.readTextFromUri(context, uri, maxChars = 120_000)
                        name to text
                    }
                }
                result.onSuccess { (name, text) ->
                    val prompt = buildString {
                        append("File: ").append(name).append('
')
                        append("```").append('
')
                        append(text).append('
')
                        append("```")
                    }
                    callbacks.onInjectPrompt(prompt, false)
                    showToolsSheet = false
                    showStatus(if (tr) "$name prompt'a eklendi" else "$name injected")
                }.onFailure {
                    showStatus(if (tr) "Dosya okunamadı: ${it.message}" else "Read error: ${it.message}")
                }
            }
        }
    }

    BackHandler(enabled = showToolsSheet || showCodeSheet || showWorkspaceSheet || showConsoleSheet || showPromptDialog || showUrlDialog) {
        when {
            showPromptDialog -> showPromptDialog = false
            showUrlDialog -> showUrlDialog = false
            showCodeSheet -> showCodeSheet = false
            showWorkspaceSheet -> showWorkspaceSheet = false
            showConsoleSheet -> showConsoleSheet = false
            showToolsSheet -> showToolsSheet = false
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(AiDroidPalette.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        // Top Provider & Control Bar
        AnimatedVisibility(
            visible = !state.isToolbarCollapsed,
            enter = fadeIn(tween(150)) + slideInVertically(),
            exit = fadeOut(tween(120)) + slideOutVertically()
        ) {
            Surface(
                color = AiDroidPalette.Surface,
                border = BorderStroke(0.5.dp, AiDroidPalette.Border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            state.providers.forEach { provider ->
                                val selected = provider.id == activeProvider?.id
                                val accent = parseHexColor(provider.accentColorHex, AiDroidPalette.Accent)
                                val bg by animateColorAsState(
                                    targetValue = if (selected) accent.copy(alpha = 0.22f) else AiDroidPalette.SurfaceVariant,
                                    label = "provider_bg"
                                )
                                val border by animateColorAsState(
                                    targetValue = if (selected) accent else AiDroidPalette.Border,
                                    label = "provider_border"
                                )
                                Surface(
                                    color = bg,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, border),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            callbacks.onSelectProvider(provider.id)
                                        }
                                ) {
                                    Text(
                                        text = provider.shortLabel,
                                        color = if (selected) AiDroidPalette.TextPrimary else AiDroidPalette.TextSecondary,
                                        fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }

                        CompactIconChip(
                            label = if (tr) "TR" else "EN",
                            onClick = { callbacks.onToggleLanguage(!tr) }
                        )
                        CompactIconChip(
                            label = if (tr) "Araç" else "Tools",
                            accent = showToolsSheet,
                            onClick = { showToolsSheet = true }
                        )
                    }

                    // Slim loading bar
                    if (activeTab?.isLoading == true) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.dp)
                                .background(AiDroidPalette.SurfaceVariant)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(activeTab.progress.coerceIn(0.05f, 1f))
                                    .fillMaxHeight()
                                    .background(AiDroidPalette.Accent)
                            )
                        }
                    }
                }
            }
        }

        // Main WebView Container
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(AiDroidPalette.Background)
        ) {
            webViewContent(activeProvider, activeTab)

            // Status toast overlay
            androidx.compose.animation.AnimatedVisibility(
                visible = statusBanner != null,
                enter = fadeIn() + slideInVertically { -it },
                exit = fadeOut() + slideOutVertically { -it },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 10.dp, start = 16.dp, end = 16.dp)
            ) {
                Surface(
                    color = AiDroidPalette.SurfaceElevated,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, AiDroidPalette.Accent.copy(alpha = 0.6f))
                ) {
                    Text(
                        text = statusBanner.orEmpty(),
                        color = AiDroidPalette.TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }

            // Expand pill when toolbar is collapsed
            if (state.isToolbarCollapsed) {
                Surface(
                    color = AiDroidPalette.Surface.copy(alpha = 0.92f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, AiDroidPalette.Border),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .clickable { callbacks.onToggleToolbarCollapsed(false) }
                ) {
                    Text(
                        text = if (tr) "Menü" else "Menu",
                        color = AiDroidPalette.TextPrimary,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }

        // Bottom Navigation Strip
        Surface(
            color = AiDroidPalette.Surface,
            border = BorderStroke(0.5.dp, AiDroidPalette.Border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                NavActionButton(
                    label = "<",
                    enabled = activeTab?.canGoBack == true,
                    onClick = callbacks.onGoBack
                )
                NavActionButton(
                    label = ">",
                    enabled = activeTab?.canGoForward == true,
                    onClick = callbacks.onGoForward
                )
                NavActionButton(
                    label = "↻",
                    enabled = true,
                    onClick = callbacks.onReload
                )
                NavActionButton(
                    label = "⌂",
                    enabled = true,
                    onClick = callbacks.onGoHome
                )
                NavActionButton(
                    label = if (tr) "Kod" else "Code",
                    enabled = true,
                    onClick = {
                        callbacks.onRequestExtractCodeBlocks()
                        showCodeSheet = true
                    }
                )
                NavActionButton(
                    label = if (tr) "Dosya" else "Files",
                    enabled = true,
                    onClick = { showWorkspaceSheet = true }
                )
                NavActionButton(
                    label = if (tr) "Log" else "Log",
                    enabled = true,
                    onClick = { showConsoleSheet = true }
                )
            }
        }
    }

    // Tools Bottom Sheet
    if (showToolsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showToolsSheet = false },
            containerColor = AiDroidPalette.Surface,
            contentColor = AiDroidPalette.TextPrimary,
            dragHandle = { BottomSheetDefaults.DragHandle(color = AiDroidPalette.Border) }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (tr) "aidroid Araçlar" else "aidroid Tools",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = AiDroidPalette.TextPrimary
                )

                // Desktop UA switch
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(AiDroidPalette.SurfaceVariant)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (tr) "Masaüstü Modu (UA)" else "Desktop Mode (UA)",
                            color = AiDroidPalette.TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = if (tr) "Sayfayı masaüstü tarayıcı olarak yükler" else "Loads site with desktop user-agent",
                            color = AiDroidPalette.TextSecondary,
                            fontSize = 11.sp
                        )
                    }
                    Switch(
                        checked = activeTab?.desktopMode == true,
                        onCheckedChange = { callbacks.onToggleDesktopMode(it) },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = AiDroidPalette.Accent)
                    )
                }

                // Toolbar collapse toggle
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(AiDroidPalette.SurfaceVariant)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (tr) "Üst Çubuğu Gizle" else "Collapse Top Bar",
                        color = AiDroidPalette.TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Switch(
                        checked = state.isToolbarCollapsed,
                        onCheckedChange = { callbacks.onToggleToolbarCollapsed(it) },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = AiDroidPalette.Accent)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { fileToPromptLauncher.launch(arrayOf("*/*")) },
                        colors = ButtonDefaults.buttonColors(containerColor = AiDroidPalette.Accent),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (tr) "Dosya → Prompt" else "File → Prompt", fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            showToolsSheet = false
                            showPromptDialog = true
                        },
                        border = BorderStroke(1.dp, AiDroidPalette.Border),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (tr) "Prompt Enjekte" else "Inject Prompt", color = AiDroidPalette.TextPrimary, fontSize = 12.sp)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            callbacks.onTestJsBridge()
                            showToolsSheet = false
                            showStatus(if (tr) "JS Köprüsü test edildi" else "JS Bridge tested")
                        },
                        border = BorderStroke(1.dp, AiDroidPalette.Border),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (tr) "JS Test" else "JS Test", color = AiDroidPalette.TextPrimary, fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            showToolsSheet = false
                            showUrlDialog = true
                        },
                        border = BorderStroke(1.dp, AiDroidPalette.Border),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (tr) "URL Git" else "Go to URL", color = AiDroidPalette.TextPrimary, fontSize = 12.sp)
                    }
                }

                activeTab?.url?.takeIf { it.isNotBlank() }?.let { currentUrl ->
                    TextButton(
                        onClick = {
                            callbacks.onOpenExternalBrowser(currentUrl)
                            showToolsSheet = false
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (tr) "Dış Tarayıcıda Aç" else "Open in External Browser",
                            color = AiDroidPalette.TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }
    }

    // Extracted Code Blocks Sheet
    if (showCodeSheet) {
        ModalBottomSheet(
            onDismissRequest = { showCodeSheet = false },
            containerColor = AiDroidPalette.Surface,
            contentColor = AiDroidPalette.TextPrimary,
            dragHandle = { BottomSheetDefaults.DragHandle(color = AiDroidPalette.Border) }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (tr) "Kod Blokları (${state.extractedBlocks.size})" else "Code Blocks (${state.extractedBlocks.size})",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    TextButton(onClick = { callbacks.onRequestExtractCodeBlocks() }) {
                        Text(if (tr) "Yeniden Tara" else "Rescan", color = AiDroidPalette.Accent)
                    }
                }

                if (state.isExtractingCode) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = AiDroidPalette.Accent, modifier = Modifier.size(28.dp))
                    }
                } else if (state.extractedBlocks.isEmpty()) {
                    Text(
                        text = if (tr) "Sayfada henüz kod bloğu bulunamadı." else "No code blocks found on this page yet.",
                        color = AiDroidPalette.TextSecondary,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(vertical = 24.dp)
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(vertical = 8.dp)
                    ) {
                        items(state.extractedBlocks, key = { it.id }) { block ->
                            val fileName = customBlockNames[block.id] ?: block.suggestedFileName
                            Surface(
                                color = AiDroidPalette.SurfaceVariant,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, AiDroidPalette.Border),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${block.language.uppercase(Locale.ROOT)} • $fileName",
                                            color = AiDroidPalette.Accent,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = "${block.code.lines().size}L",
                                            color = AiDroidPalette.TextMuted,
                                            fontSize = 11.sp
                                        )
                                    }

                                    SelectionContainer {
                                        Text(
                                            text = block.code.take(400) + if (block.code.length > 400) "
..." else "",
                                            color = AiDroidPalette.TextPrimary,
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 11.sp,
                                            lineHeight = 15.sp,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(AiDroidPalette.Background)
                                                .padding(8.dp)
                                        )
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                FileBridge.copyToClipboard(context, fileName, block.code)
                                                showStatus(if (tr) "Kopyalandı" else "Copied")
                                            },
                                            border = BorderStroke(1.dp, AiDroidPalette.Border),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(if (tr) "Kopyala" else "Copy", color = AiDroidPalette.TextPrimary, fontSize = 11.sp)
                                        }
                                        Button(
                                            onClick = {
                                                val treeUri = state.workspaceTreeUri
                                                val rootId = state.workspaceRootDocId
                                                if (treeUri != null && rootId != null) {
                                                    scope.launch {
                                                        val ok = withContext(Dispatchers.IO) {
                                                            runCatching {
                                                                FileBridge.writeFileToTree(context, treeUri, rootId, fileName, block.code)
                                                            }.isSuccess
                                                        }
                                                        showStatus(
                                                            if (ok) (if (tr) "$fileName kaydedildi" else "Saved $fileName")
                                                            else (if (tr) "Kayıt hatası" else "Save failed")
                                                        )
                                                    }
                                                } else {
                                                    showCodeSheet = false
                                                    showWorkspaceSheet = true
                                                    showStatus(if (tr) "Önce klasör bağla" else "Connect a folder first")
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = AiDroidPalette.Accent),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(if (tr) "Kaydet" else "Save", fontSize = 11.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Workspace (SAF) Sheet
    if (showWorkspaceSheet) {
        ModalBottomSheet(
            onDismissRequest = { showWorkspaceSheet = false },
            containerColor = AiDroidPalette.Surface,
            contentColor = AiDroidPalette.TextPrimary,
            dragHandle = { BottomSheetDefaults.DragHandle(color = AiDroidPalette.Border) }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (tr) "Çalışma Alanı (SAF)" else "Workspace (SAF)",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Surface(
                    color = AiDroidPalette.SurfaceVariant,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, AiDroidPalette.Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val connected = state.workspaceTreeUri != null && state.workspaceRootDocId != null
                        Text(
                            text = if (connected) {
                                if (tr) "Durum: Bağlı" else "Status: Connected"
                            } else {
                                if (tr) "Durum: Bağlı değil" else "Status: Disconnected"
                            },
                            color = if (connected) AiDroidPalette.Success else AiDroidPalette.TextSecondary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                        if (connected) {
                            Text(
                                text = state.workspaceRootDocId.orEmpty(),
                                color = AiDroidPalette.TextMuted,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { folderPickerLauncher.launch(null) },
                        colors = ButtonDefaults.buttonColors(containerColor = AiDroidPalette.Accent),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (tr) "Klasör Seç" else "Select Folder", fontSize = 12.sp)
                    }
                    if (state.workspaceTreeUri != null) {
                        OutlinedButton(
                            onClick = {
                                callbacks.onWorkspaceDisconnected()
                                showStatus(if (tr) "Bağlantı kesildi" else "Disconnected")
                            },
                            border = BorderStroke(1.dp, AiDroidPalette.Error.copy(alpha = 0.6f)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (tr) "Bağlantıyı Kes" else "Disconnect", color = AiDroidPalette.Error, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }

    // Console Logs Sheet
    if (showConsoleSheet) {
        ModalBottomSheet(
            onDismissRequest = { showConsoleSheet = false },
            containerColor = AiDroidPalette.Surface,
            contentColor = AiDroidPalette.TextPrimary,
            dragHandle = { BottomSheetDefaults.DragHandle(color = AiDroidPalette.Border) }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (tr) "Konsol Logları (${state.consoleLogs.size})" else "Console Logs (${state.consoleLogs.size})",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    TextButton(onClick = callbacks.onClearConsoleLogs) {
                        Text(if (tr) "Temizle" else "Clear", color = AiDroidPalette.Error)
                    }
                }

                if (state.consoleLogs.isEmpty()) {
                    Text(
                        text = if (tr) "Kayıt yok." else "No logs yet.",
                        color = AiDroidPalette.TextSecondary,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(vertical = 20.dp)
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        contentPadding = PaddingValues(vertical = 8.dp)
                    ) {
                        items(state.consoleLogs.reversed(), key = { it.id }) { log ->
                            val tint = when (log.level) {
                                AiDroidLogLevel.ERROR -> AiDroidPalette.Error
                                AiDroidLogLevel.WARN -> AiDroidPalette.Warning
                                AiDroidLogLevel.JS -> AiDroidPalette.Accent
                                AiDroidLogLevel.INFO -> AiDroidPalette.TextSecondary
                            }
                            Text(
                                text = "[${log.timestamp}] [${log.source}] ${log.message}",
                                color = tint,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(AiDroidPalette.Background)
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    // Inject Prompt Dialog
    if (showPromptDialog) {
        var promptText by remember { mutableStateOf("") }
        var autoSend by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showPromptDialog = false },
            containerColor = AiDroidPalette.Surface,
            title = { Text(if (tr) "Prompt Enjekte Et" else "Inject Prompt", color = AiDroidPalette.TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = promptText,
                        onValueChange = { promptText = it },
                        placeholder = { Text(if (tr) "Metni yaz..." else "Type prompt...") },
                        minLines = 3,
                        maxLines = 8,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = AiDroidPalette.Accent,
                            unfocusedBorderColor = AiDroidPalette.Border,
                            focusedTextColor = AiDroidPalette.TextPrimary,
                            unfocusedTextColor = AiDroidPalette.TextPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (tr) "Otomatik Gönder" else "Auto-send", color = AiDroidPalette.TextSecondary, fontSize = 13.sp)
                        Switch(checked = autoSend, onCheckedChange = { autoSend = it })
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (promptText.isNotBlank()) {
                            callbacks.onInjectPrompt(promptText, autoSend)
                        }
                        showPromptDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AiDroidPalette.Accent)
                ) {
                    Text(if (tr) "Gönder" else "Inject")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPromptDialog = false }) {
                    Text(if (tr) "İptal" else "Cancel", color = AiDroidPalette.TextSecondary)
                }
            }
        )
    }

    // Navigate URL Dialog
    if (showUrlDialog) {
        var urlText by remember { mutableStateOf(activeTab?.url.orEmpty()) }
        AlertDialog(
            onDismissRequest = { showUrlDialog = false },
            containerColor = AiDroidPalette.Surface,
            title = { Text(if (tr) "URL'ye Git" else "Go to URL", color = AiDroidPalette.TextPrimary) },
            text = {
                OutlinedTextField(
                    value = urlText,
                    onValueChange = { urlText = it },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(
                        onGo = {
                            if (urlText.isNotBlank()) callbacks.onNavigateUrl(urlText.trim())
                            focusManager.clearFocus()
                            showUrlDialog = false
                        }
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AiDroidPalette.Accent,
                        unfocusedBorderColor = AiDroidPalette.Border,
                        focusedTextColor = AiDroidPalette.TextPrimary,
                        unfocusedTextColor = AiDroidPalette.TextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (urlText.isNotBlank()) callbacks.onNavigateUrl(urlText.trim())
                        showUrlDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AiDroidPalette.Accent)
                ) {
                    Text(if (tr) "Git" else "Go")
                }
            },
            dismissButton = {
                TextButton(onClick = { showUrlDialog = false }) {
                    Text(if (tr) "İptal" else "Cancel", color = AiDroidPalette.TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun CompactIconChip(
    label: String,
    accent: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        color = if (accent) AiDroidPalette.AccentSoft else AiDroidPalette.SurfaceVariant,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, if (accent) AiDroidPalette.Accent else AiDroidPalette.Border),
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            color = if (accent) AiDroidPalette.Accent else AiDroidPalette.TextPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun NavActionButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            color = if (enabled) AiDroidPalette.TextPrimary else AiDroidPalette.TextMuted.copy(alpha = 0.45f),
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

private fun parseHexColor(hex: String, fallback: Color): Color {
    return runCatching {
        Color(android.graphics.Color.parseColor(hex))
    }.getOrDefault(fallback)
}
