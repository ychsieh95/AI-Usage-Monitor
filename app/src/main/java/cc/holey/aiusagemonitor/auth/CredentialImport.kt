package cc.holey.aiusagemonitor.auth

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

/**
 * Imports the desktop CLI credential files as an alternative to signing in on the phone:
 * - Claude Code: `~/.claude/.credentials.json`  → `{"claudeAiOauth": {accessToken, refreshToken, expiresAt, scopes, subscriptionType}}`
 * - Codex:       `~/.codex/auth.json`           → `{"tokens": {id_token, access_token, refresh_token, account_id}}`
 *
 * - Gemini:      `~/.gemini/oauth_creds.json`   → `{access_token, refresh_token, expiry_date (ms), id_token}`
 * - Grok:        `~/.grok/auth.json`            → `{"https://auth.x.ai::<client>": {key, refresh_token, expires_at, user_id, email}}`
 *
 * Caveat surfaced in the UI: Claude, Codex and Grok rotate refresh tokens, so once the phone refreshes,
 * the desktop copy stops refreshing and the CLI will ask to sign in again (and vice-versa).
 */
object CredentialImport {
    fun claude(text: String): OAuthTokens {
        val root = parse(text)
        val o = (root["claudeAiOauth"] as? JsonObject) ?: root
        fun s(vararg k: String) = k.firstNotNullOfOrNull { (o[it] as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank) }
        val access = s("accessToken", "access_token") ?: throw IllegalArgumentException("No Claude accessToken found in the pasted JSON.")
        return OAuthTokens(
            accessToken = access,
            refreshToken = s("refreshToken", "refresh_token"),
            expiresAtEpochMs = (o["expiresAt"] as? JsonPrimitive)?.longOrNull,
            scopes = (o["scopes"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty(),
            planType = s("subscriptionType"),
            origin = TokenOrigin.IMPORTED,
        )
    }

    fun codex(text: String, oauth: CodexOAuth): OAuthTokens {
        val root = parse(text)
        val t = (root["tokens"] as? JsonObject) ?: root
        fun s(vararg k: String) = k.firstNotNullOfOrNull { (t[it] as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank) }
        val access = s("access_token", "accessToken") ?: throw IllegalArgumentException("No Codex access_token found in the pasted JSON.")
        return oauth.fromTokens(
            access = access,
            idToken = s("id_token", "idToken"),
            refresh = s("refresh_token", "refreshToken"),
            accountIdHint = s("account_id", "accountId"),
            origin = TokenOrigin.IMPORTED,
        )
    }

    fun gemini(text: String): OAuthTokens {
        val o = parse(text)
        fun s(k: String) = (o[k] as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank)
        val access = s("access_token") ?: throw IllegalArgumentException("No Gemini access_token found in the pasted JSON.")
        return OAuthTokens(
            accessToken = access,
            refreshToken = s("refresh_token"),
            expiresAtEpochMs = (o["expiry_date"] as? JsonPrimitive)?.longOrNull,
            scopes = s("scope")?.split(' ').orEmpty(),
            email = (Jwt.claims(s("id_token"))?.get("email") as? JsonPrimitive)?.contentOrNull,
            origin = TokenOrigin.IMPORTED,
        )
    }

    fun grok(text: String, oauth: GrokOAuth): OAuthTokens {
        val root = parse(text)
        // auth.json maps scope keys to entries; prefer the SpaceXAI OAuth entry, then any entry with a key.
        val entry = root.entries.sortedByDescending { it.key.startsWith(GrokOAuth.ISSUER) }
            .firstNotNullOfOrNull { (it.value as? JsonObject)?.takeIf { e -> e["key"] != null } }
            ?: root.takeIf { it["key"] != null }
            ?: throw IllegalArgumentException("No Grok session found in the pasted JSON.")
        fun s(k: String) = (entry[k] as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank)
        val expiresAt = (entry["expires_at"] as? JsonPrimitive)?.let { p ->
            p.longOrNull?.let { if (it < 100_000_000_000L) it * 1000 else it }
                ?: p.contentOrNull?.let { runCatching { java.time.OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull() }
        }
        return oauth.fromTokens(
            access = s("key")!!, idToken = null, refresh = s("refresh_token"), expiresIn = null,
            origin = TokenOrigin.IMPORTED, userIdHint = s("user_id"), emailHint = s("email"),
        ).let { if (expiresAt != null) it.copy(expiresAtEpochMs = expiresAt) else it }
    }

    private fun parse(text: String): JsonObject =
        runCatching { Json.parseToJsonElement(text.trim()) as JsonObject }.getOrNull()
            ?: throw IllegalArgumentException("That is not a JSON credentials file.")
}
