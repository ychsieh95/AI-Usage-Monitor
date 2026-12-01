package cc.holey.aiusagemonitor.auth

import cc.holey.aiusagemonitor.net.requireSuccess
import cc.holey.aiusagemonitor.net.send
import cc.holey.aiusagemonitor.parse.UsageParseException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Google OAuth as used by Gemini CLI (installed-app client published in google-gemini/gemini-cli,
 * `packages/core/src/code_assist/oauth2.ts`). Loopback redirect on a random 127.0.0.1 port.
 * Google does not rotate refresh tokens, so importing `~/.gemini/oauth_creds.json` doesn't sign the desktop out.
 */
class GeminiOAuth(private val http: OkHttpClient, private val clock: () -> Long = System::currentTimeMillis) {
    companion object {
        const val CLIENT_ID = "681255809395-oo8ft2oprdrnp9e3aqf6av3hmdib135j.apps.googleusercontent.com"
        /** Installed-app secret; Google documents it as non-confidential for this client type. */
        const val CLIENT_SECRET = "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"
        const val AUTHORIZE_URL = "https://accounts.google.com/o/oauth2/v2/auth"
        const val TOKEN_URL = "https://oauth2.googleapis.com/token"
        const val CALLBACK_PATH = "/oauth2callback"
        val SCOPES = listOf(
            "https://www.googleapis.com/auth/cloud-platform",
            "https://www.googleapis.com/auth/userinfo.email",
            "https://www.googleapis.com/auth/userinfo.profile",
        )
        fun redirectUri(port: Int) = "http://127.0.0.1:$port$CALLBACK_PATH"
    }

    fun authorizeUrl(pkce: Pkce, redirectUri: String): String = AUTHORIZE_URL.toHttpUrl().newBuilder()
        .addQueryParameter("client_id", CLIENT_ID)
        .addQueryParameter("redirect_uri", redirectUri)
        .addQueryParameter("response_type", "code")
        .addQueryParameter("scope", SCOPES.joinToString(" "))
        .addQueryParameter("access_type", "offline")
        .addQueryParameter("prompt", "consent") // guarantees a refresh token on re-sign-in
        .addQueryParameter("code_challenge", pkce.challenge)
        .addQueryParameter("code_challenge_method", "S256")
        .addQueryParameter("state", pkce.state)
        .build().toString()

    suspend fun exchange(code: String, pkce: Pkce, redirectUri: String): OAuthTokens {
        val form = FormBody.Builder()
            .add("grant_type", "authorization_code")
            .add("code", code)
            .add("redirect_uri", redirectUri)
            .add("client_id", CLIENT_ID)
            .add("client_secret", CLIENT_SECRET)
            .add("code_verifier", pkce.verifier)
            .build()
        val res = http.send(Request.Builder().url(TOKEN_URL).post(form).build())
        if (res.code in listOf(400, 401, 403)) throw ReauthRequiredException("Google sign-in was rejected (HTTP ${res.code}). Start again.")
        return parseTokenResponse(res.requireSuccess(), null, TokenOrigin.SIGN_IN)
    }

    suspend fun refresh(tokens: OAuthTokens): OAuthTokens {
        val refresh = tokens.refreshToken ?: throw ReauthRequiredException("Gemini session has no refresh token. Sign in again.")
        val form = FormBody.Builder()
            .add("grant_type", "refresh_token")
            .add("refresh_token", refresh)
            .add("client_id", CLIENT_ID)
            .add("client_secret", CLIENT_SECRET)
            .build()
        val res = http.send(Request.Builder().url(TOKEN_URL).post(form).build())
        if (res.code in listOf(400, 401, 403)) throw ReauthRequiredException("Gemini session expired (HTTP ${res.code}). Sign in again.")
        return parseTokenResponse(res.requireSuccess(), tokens, tokens.origin)
    }

    internal fun parseTokenResponse(text: String, previous: OAuthTokens?, origin: TokenOrigin): OAuthTokens {
        val o = Json.parseToJsonElement(text) as? JsonObject ?: throw UsageParseException("Bad token response")
        fun s(k: String) = (o[k] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
        val access = s("access_token") ?: throw UsageParseException("Token response has no access_token")
        val idClaims = Jwt.claims(s("id_token"))
        return OAuthTokens(
            accessToken = access,
            refreshToken = s("refresh_token") ?: previous?.refreshToken,
            expiresAtEpochMs = (o["expires_in"] as? JsonPrimitive)?.longOrNull?.let { clock() + it * 1000 },
            scopes = s("scope")?.split(' ') ?: SCOPES,
            accountId = previous?.accountId,
            email = (idClaims?.get("email") as? JsonPrimitive)?.contentOrNull ?: previous?.email,
            planType = previous?.planType,
            origin = origin,
        )
    }
}
