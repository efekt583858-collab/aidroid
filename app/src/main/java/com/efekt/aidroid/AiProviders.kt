package com.efekt.aidroid

import androidx.compose.ui.graphics.Color
import java.net.URI
import java.util.Locale

enum class AiProvider(
    val id: String,
    val displayName: String,
    val shortLabel: String,
    val homeUrl: String,
    val accentColor: Color,
    val containerColor: Color,
    val allowedHosts: Set<String>,
    val authHosts: Set<String>,
    val promptSelectors: List<String>,
    val sendButtonSelectors: List<String>,
    val fileInputSelectors: List<String>,
    val requiresGoogleAuth: Boolean
) {
    CHATGPT(
        id = "chatgpt",
        displayName = "ChatGPT",
        shortLabel = "GPT",
        homeUrl = "https://chatgpt.com/",
        accentColor = Color(0xFF10A37F),
        containerColor = Color(0xFF0E2A23),
        allowedHosts = setOf(
            "chatgpt.com",
            "chat.openai.com",
            "openai.com",
            "auth.openai.com",
            "auth0.openai.com",
            "accounts.google.com",
            "accounts.youtube.com",
            "myaccount.google.com",
            "appleid.apple.com",
            "login.microsoftonline.com",
            "challenges.cloudflare.com"
        ),
        authHosts = setOf(
            "auth.openai.com",
            "auth0.openai.com",
            "accounts.google.com",
            "accounts.youtube.com",
            "myaccount.google.com",
            "appleid.apple.com",
            "login.microsoftonline.com",
            "challenges.cloudflare.com"
        ),
        promptSelectors = listOf(
            "#prompt-textarea",
            "div[contenteditable='true']#prompt-textarea",
            "textarea[name='prompt-textarea']",
            "div[contenteditable='true'][data-placeholder]",
            "main div[contenteditable='true']",
            "main textarea"
        ),
        sendButtonSelectors = listOf(
            "button[data-testid='send-button']",
            "button[aria-label*='Send' i]",
            "button[aria-label*='gönder' i]"
        ),
        fileInputSelectors = listOf(
            "input[type='file']"
        ),
        requiresGoogleAuth = false
    ),

    CLAUDE(
        id = "claude",
        displayName = "Claude",
        shortLabel = "Claude",
        homeUrl = "https://claude.ai/new",
        accentColor = Color(0xFFD97757),
        containerColor = Color(0xFF2B1C16),
        allowedHosts = setOf(
            "claude.ai",
            "anthropic.com",
            "auth.anthropic.com",
            "accounts.google.com",
            "accounts.youtube.com",
            "myaccount.google.com",
            "challenges.cloudflare.com"
        ),
        authHosts = setOf(
            "auth.anthropic.com",
            "accounts.google.com",
            "accounts.youtube.com",
            "myaccount.google.com",
            "challenges.cloudflare.com"
        ),
        promptSelectors = listOf(
            "div.ProseMirror[contenteditable='true']",
            "div[contenteditable='true'][enterkeyhint='enter']",
            "fieldset div[contenteditable='true']",
            "div[contenteditable='true']"
        ),
        sendButtonSelectors = listOf(
            "button[aria-label='Send Message']",
            "button[aria-label*='Send' i]",
            "button[aria-label*='gönder' i]"
        ),
        fileInputSelectors = listOf(
            "input[data-testid='file-upload']",
            "input[type='file']"
        ),
        requiresGoogleAuth = false
    ),

    GEMINI(
        id = "gemini",
        displayName = "Gemini",
        shortLabel = "Gemini",
        homeUrl = "https://gemini.google.com/app",
        accentColor = Color(0xFF4285F4),
        containerColor = Color(0xFF132238),
        allowedHosts = setOf(
            "gemini.google.com",
            "accounts.google.com",
            "accounts.youtube.com",
            "myaccount.google.com",
            "ogs.google.com",
            "g.co",
            "google.com",
            "googleapis.com"
        ),
        authHosts = setOf(
            "accounts.google.com",
            "accounts.youtube.com",
            "myaccount.google.com"
        ),
        promptSelectors = listOf(
            "rich-textarea div.ql-editor[contenteditable='true']",
            "div.ql-editor[contenteditable='true']",
            "rich-textarea [contenteditable='true']",
            "textarea[aria-label]",
            "div[contenteditable='true']"
        ),
        sendButtonSelectors = listOf(
            "button.send-button",
            "button[aria-label*='Send message' i]",
            "button[aria-label*='Send' i]",
            "button[aria-label*='gönder' i]"
        ),
        fileInputSelectors = listOf(
            "input[type='file']"
        ),
        requiresGoogleAuth = true
    );

    fun isAllowedHost(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val trimmed = url.trim()
        if (trimmed.startsWith("about:blank", ignoreCase = true)) return true
        val host = AiProviderConfig.extractHost(trimmed) ?: return false
        return AiProviderConfig.matchesHost(host, allowedHosts)
    }

    fun isAuthUrl(url: String?): Boolean {
        val host = AiProviderConfig.extractHost(url) ?: return false
        if (AiProviderConfig.matchesHost(host, authHosts)) return true
        val path = AiProviderConfig.extractPath(url) ?: return false
        return path.startsWith("/auth") ||
            path.startsWith("/login") ||
            path.startsWith("/signin") ||
            path.contains("/oauth")
    }

    fun promptSelectorsJsArray(): String = AiProviderConfig.toJsArrayLiteral(promptSelectors)

    fun sendButtonSelectorsJsArray(): String = AiProviderConfig.toJsArrayLiteral(sendButtonSelectors)

    fun fileInputSelectorsJsArray(): String = AiProviderConfig.toJsArrayLiteral(fileInputSelectors)

    companion object {
        val DEFAULT: AiProvider = CHATGPT

        fun fromId(id: String?): AiProvider {
            if (id.isNullOrBlank()) return DEFAULT
            val normalized = id.trim().lowercase(Locale.ROOT)
            return values().firstOrNull { it.id == normalized } ?: DEFAULT
        }

        fun findByHomeHost(url: String?): AiProvider? {
            val host = AiProviderConfig.extractHost(url) ?: return null
            return values().firstOrNull { provider ->
                val homeHost = AiProviderConfig.extractHost(provider.homeUrl)
                homeHost != null && (host == homeHost || host.endsWith(".$homeHost"))
            }
        }
    }
}

object AiProviderConfig {
    private val WV_REGEX = Regex(""";\s*wv\b""", RegexOption.IGNORE_CASE)
    private val VERSION_REGEX = Regex("""\s*Version/\d+(?:\.\d+)*""", RegexOption.IGNORE_CASE)
    private val MULTI_SPACE_REGEX = Regex("""\s{2,}""")

    /**
     * WebView kaynaklı "; wv" ve "Version/x.x" ibarelerini kaldırarak
     * Google/OAuth ve bot kontrolleriyle uyumlu mobil Chrome User-Agent üretir.
     */
    fun sanitizeUserAgent(defaultUserAgent: String): String {
        if (defaultUserAgent.isBlank()) return defaultUserAgent
        return defaultUserAgent
            .replace(WV_REGEX, "")
            .replace(VERSION_REGEX, "")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
    }

    internal fun extractHost(url: String?): String? {
        if (url.isNullOrBlank()) return null
        val trimmed = url.trim()
        if (trimmed.startsWith("about:blank", ignoreCase = true)) return null
        val candidate = if (trimmed.contains("://")) trimmed else "https://$trimmed"
        return runCatching {
            URI(candidate).host?.lowercase(Locale.ROOT)?.removePrefix("www.")
        }.getOrNull()
    }

    internal fun extractPath(url: String?): String? {
        if (url.isNullOrBlank()) return null
        val trimmed = url.trim()
        if (trimmed.startsWith("about:blank", ignoreCase = true)) return null
        val candidate = if (trimmed.contains("://")) trimmed else "https://$trimmed"
        return runCatching {
            URI(candidate).rawPath?.lowercase(Locale.ROOT)
        }.getOrNull()
    }

    internal fun matchesHost(host: String, domainSet: Set<String>): Boolean {
        return domainSet.any { domain ->
            val normalized = domain.lowercase(Locale.ROOT).removePrefix("www.")
            host == normalized || host.endsWith(".$normalized")
        }
    }

    internal fun toJsArrayLiteral(items: List<String>): String {
        return items.joinToString(prefix = "[", postfix = "]", separator = ", ") { raw ->
            val escaped = raw
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
            "\"$escaped\""
        }
    }
}
