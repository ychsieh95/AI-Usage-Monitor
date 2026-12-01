package cc.holey.aiusagemonitor.auth

import cc.holey.aiusagemonitor.net.HttpStatusException
import cc.holey.aiusagemonitor.net.requireSuccess
import cc.holey.aiusagemonitor.net.send
import cc.holey.aiusagemonitor.parse.UsageParseException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Claude.ai subscription OAuth, mirroring Claude Code's "manual" (copy-the-code) flow.
 * Constants were taken from the Claude Code 2.1.x CLI bundle.
 */
class ClaudeOAuth(private val http: OkHttpClient, private val clock: () -> Long = System::currentTimeMillis) {
    companion object {
        const val CLIENT_ID = "9d1c250a-e61b-44d9-88ed-5944d1962f5e"
        const val AUTHORIZE_URL = "https://claude.com/cai/oauth/authorize"
        const val TOKEN_URL = "https://platform.claude.com/v1/oauth/token"
        const val REDIRECT_URI = "https://platform.claude.com/oauth/code/callback"
        /** Read-only needs: usage is a profile-level read. No API-key minting scope is requested. */
        val SCOPES = listOf("user:profile", "user:inference")
        private val JSON = "application/json".toMediaType()
    }

    fun authorizeUrl(pkce: Pkce): String = AUTHORIZE_URL.toHttpUrl().newBuilder()
        .addQueryParameter("code", "true")
        .addQueryParameter("client_id", CLIENT_ID)
        .addQueryParameter("response_type", "code")
        .addQueryParameter("redirect_uri", REDIRECT_URI)
        .addQueryParameter("scope", SCOPES.joinToString(" "))
        .addQueryParameter("code_challenge", pkce.challenge)
        .addQueryParameter("code_challenge_method", "S256")
        .addQueryParameter("state", pkce.state)
        .build().toString()

    /** The callback page shows `CODE#STATE`; users may also paste the full callback URL. */
    data class PastedCode(val code: String, val state: String?)

    fun parsePastedCode(input: String): PastedCode {
        val text = input.trim()
        require(text.isNotEmpty()) { "Paste the code shown after signing in." }
        if (text.startsWith("http")) {
            val url = text.toHttpUrl()
            val code = url.queryParameter("code") ?: throw IllegalArgumentException("That URL has no code.")
            return PastedCode(code.substringBefore('#'), url.queryParameter("state") ?: code.substringAfter('#', "").ifEmpty { null })
        }
        return PastedCode(text.substringBefore('#'), text.substringAfter('#', "").ifEmpty { null })
    }

    suspend fun exchange(pasted: String, pkce: Pkce): OAuthTokens {
        val p = parsePastedCode(pasted)
        if (p.state != null && p.state != pkce.state) throw IllegalArgumentException("This code belongs to a different sign-in attempt. Start again.")
        val body = buildJsonObject {
            put("grant_type", "authorization_code")
            put("code", p.code)
            put("state", pkce.state)
            put("client_id", CLIENT_ID)
            put("redirect_uri", REDIRECT_URI)
            put("code_verifier", pkce.verifier)
        }
        return post(body, previousRefresh = null, origin = TokenOrigin.SIGN_IN, previous = null)
    }

    suspend fun refresh(tokens: OAuthTokens): OAuthTokens {
        val refreshToken = tokens.refreshToken ?: throw ReauthRequiredException("Claude session has no refresh token. Sign in again.")
        val body = buildJsonObject {
            put("grant_type", "refresh_token")
            put("refresh_token", refreshToken)
            put("client_id", CLIENT_ID)
            if (tokens.scopes.isNotEmpty()) put("scope", tokens.scopes.joinToString(" "))
        }
        return post(body, refreshToken, tokens.origin, tokens)
    }

    private suspend fun post(body: JsonObject, previousRefresh: String?, origin: TokenOrigin, previous: OAuthTokens?): OAuthTokens {
        val req = Request.Builder().url(TOKEN_URL)
            .header("Accept", "application/json")
            .post(body.toString().toRequestBody(JSON))
            .build()
        val res = http.send(req)
        if (res.code in listOf(400, 401, 403)) {
            throw ReauthRequiredException("Claude sign-in was rejected (HTTP ${res.code}). Sign in again.")
        }
        return parseTokenResponse(res.requireSuccess(), previousRefresh, origin, previous, clock())
    }

    internal fun parseTokenResponse(text: String, previousRefresh: String?, origin: TokenOrigin, previous: OAuthTokens?, nowMs: Long): OAuthTokens {
        val o = Json.parseToJsonElement(text) as? JsonObject ?: throw UsageParseException("Bad token response")
        fun s(obj: JsonObject?, k: String) = (obj?.get(k) as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
        val access = s(o, "access_token") ?: throw UsageParseException("Token response has no access_token")
        val expiresIn = (o["expires_in"] as? JsonPrimitive)?.longOrNull
        val account = o["account"] as? JsonObject
        return OAuthTokens(
            accessToken = access,
            refreshToken = s(o, "refresh_token") ?: previousRefresh,
            expiresAtEpochMs = expiresIn?.let { nowMs + it * 1000 },
            scopes = s(o, "scope")?.split(' ')?.filter { it.isNotBlank() } ?: previous?.scopes ?: SCOPES,
            accountId = s(account, "uuid") ?: previous?.accountId,
            email = s(account, "email_address") ?: previous?.email,
            planType = previous?.planType,
            origin = origin,
        )
    }
}

internal fun HttpStatusException.isAuthFailure() = code == 401 || code == 403
