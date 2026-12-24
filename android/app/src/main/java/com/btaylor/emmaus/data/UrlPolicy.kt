package com.btaylor.emmaus.data

import java.net.URI

/**
 * Allowlist for links handed to the system browser. Only HTTPS URLs with a
 * host are opened; file:, javascript:, mailto:, custom schemes and malformed
 * input are rejected so a future caller or bad link cannot launch another app
 * or read local files through a browser-open helper.
 */
object UrlPolicy {
    private val ALLOWED_SCHEMES = setOf("https")

    fun isAllowed(url: String): Boolean {
        val clean = url.trim()
        if (clean.isEmpty()) return false
        // Reject control characters instead of letting a parser normalise them.
        if (clean.any { it.code < 0x20 || it.code == 0x7f }) return false
        val uri = runCatching { URI(clean) }.getOrNull() ?: return false
        if (uri.scheme?.lowercase() !in ALLOWED_SCHEMES) return false
        return !uri.host.isNullOrBlank()
    }
}
