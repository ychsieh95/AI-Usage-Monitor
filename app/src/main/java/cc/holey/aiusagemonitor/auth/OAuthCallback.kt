package cc.holey.aiusagemonitor.auth

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Extracts `code` from a loopback redirect URL (auto-captured or pasted), validating `state`. */
object OAuthCallback {
    fun code(input: String, pkce: Pkce): String {
        val text = input.trim()
        val url = text.toHttpUrlOrNull() ?: "http://127.0.0.1/callback?${text.removePrefix("?")}".toHttpUrlOrNull()
            ?: throw IllegalArgumentException("Paste the full URL from the browser's address bar.")
        url.queryParameter("error")?.let { throw IllegalArgumentException(url.queryParameter("error_description") ?: it) }
        val state = url.queryParameter("state")
        if (state != null && state != pkce.state) throw IllegalArgumentException("This callback belongs to a different sign-in attempt. Start again.")
        return url.queryParameter("code") ?: throw IllegalArgumentException("That URL has no code.")
    }
}
