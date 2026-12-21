package com.example.browser

import com.example.settings.SearchEngine
import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

object UrlUtils {

    private val DOMAIN_REGEX = Regex(
        "^(?:[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?\\.)+[a-zA-Z]{2,63}(?::\\d{1,5})?(?:/.*)?$"
    )
    private val IPV4_REGEX = Regex(
        "^(?:(?:25[0-5]|2[0-4]\\d|[01]?\\d\\d?)\\.){3}(?:25[0-5]|2[0-4]\\d|[01]?\\d\\d?)(?::\\d{1,5})?(?:/.*)?$"
    )
    private val BLOCKED_SCHEMES = setOf("javascript", "file", "data", "content", "vbscript")

    fun resolveInputToUrl(rawInput: String, searchEngine: SearchEngine): String {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return searchEngine.homeUrl

        val lower = trimmed.lowercase()
        val schemePrefix = lower.substringBefore(":", "")
        if (lower.contains(":") && schemePrefix in BLOCKED_SCHEMES) {
            return buildSearchUrl(trimmed, searchEngine)
        }

        if (lower.startsWith("https://") || lower.startsWith("http://")) {
            val parsed = runCatching { URI(trimmed) }.getOrNull()
            if (parsed != null && !parsed.host.isNullOrBlank()) {
                return trimmed
            }
            return buildSearchUrl(trimmed, searchEngine)
        }

        if (!trimmed.contains(" ") && (DOMAIN_REGEX.matches(trimmed) || IPV4_REGEX.matches(trimmed))) {
            return "https://$trimmed"
        }

        return buildSearchUrl(trimmed, searchEngine)
    }

    fun buildSearchUrl(query: String, searchEngine: SearchEngine): String {
        val encoded = URLEncoder.encode(query.trim(), StandardCharsets.UTF_8.name())
        return String.format(searchEngine.searchUrlTemplate, encoded)
    }

    fun isSafeWebUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val scheme = runCatching { URI(url).scheme?.lowercase() }.getOrNull()
        return scheme == "https" || scheme == "http"
    }

    fun isHttpsUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        return url.startsWith("https://", ignoreCase = true)
    }

    fun extractHost(url: String?): String {
        if (url.isNullOrBlank()) return ""
        return runCatching {
            val host = URI(url).host.orEmpty()
            host.removePrefix("www.")
        }.getOrDefault("")
    }
}
