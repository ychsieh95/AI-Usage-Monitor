package cc.holey.aiusagemonitor.auth

import cc.holey.aiusagemonitor.net.requireSuccess
import cc.holey.aiusagemonitor.net.send
import cc.holey.aiusagemonitor.parse.UsageParseException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
 * SpaceXAI OAuth (OIDC + PKCE) as used by Grok Build CLI. Constants from xai-org/grok-build
 * `crates/codegen/xai-grok-login/src/config.rs`; endpoints come from OIDC discovery.
 * Loopback redirect `http://127.0.0.1:<random port>/callback`.
 */
class GrokOAuth(private val http: OkHttpClient, private val clock: () -> Long = System::currentTimeMillis) {
    companion object {
        const val ISSUER = "https://auth.x.ai"
        const val CLIENT_ID = "b1a00492-073a-47ea-816f-4c329264a828"
        const val CALLBACK_PATH = "/callback"
        const val CLIENT_VERSION = "1.0.45"
        /** Read-only subset of the CLI's default scopes (no conversation/workspace access). */
        val SCOPES = listOf("openid", "profile", "email", "offline_access", "grok-cli:access", "api:access")
        fun redirectUri(port: Int) = "http://127.0.0.1:$port$CALLBACK_PATH"
    }

    data class Discovery(val authorizationEndpoint: String, val tokenEndpoint: String)

    private val discoveryLock = Mutex()
    @Volatile private var discovery: Discovery? = null

    suspend fun discovery(): Discovery = discovery ?: discoveryLock.withLock {
        discovery ?: run {
            val body = http.send(Request.Builder().url("$ISSUER/.well-known/openid-configuration").build()).requireSuccess()
            val o = Json.parseToJsonElement(body) as? JsonObject ?: throw UsageParseException("Bad OIDC discovery document")
            fun s(k: String) = (o[k] as? JsonPrimitive)?.contentOrNull ?: throw UsageParseException("Discovery has no $k")
            Discovery(s("authorization_endpoint"), s("token_endpoint")).also { discovery = it }
        }
    }

    suspend fun authorizeUrl(pkce: Pkce, redirectUri: String): String =
        discovery().authorizationEndpoint.toHttpUrl().newBuilder()
            .addQueryParameter("response_type", "code")
            .addQueryParameter("client_id", CLIENT_ID)
            .addQueryParameter("redirect_uri", redirectUri)
            .addQueryParameter("scope", SCOPES.joinToString(" "))
            .addQueryParameter("code_challenge", pkce.challenge)
            .addQueryParameter("code_challenge_method", "S256")
            .addQueryParameter("state", pkce.state)
            .addQueryParameter("nonce", pkce.state.reversed())
            .addQueryParameter("referrer", "grok-build")
            .build().toString()

    suspend fun exchange(code: String, pkce: Pkce, redirectUri: String): OAuthTokens {
        val form = FormBody.Builder()
            .add("grant_type", "authorization_code")
            .add("code", code)
            .add("redirect_uri", redirectUri)
            .add("client_id", CLIENT_ID)
            .add("code_verifier", pkce.verifier)
            .build()
        val res = http.send(tokenRequest(form))
        if (res.code in listOf(400, 401, 403)) throw ReauthRequiredException("Grok sign-in was rejected (HTTP ${res.code}). Start again.")
        return parseTokenResponse(res.requireSuccess(), null, TokenOrigin.SIGN_IN)
    }

    suspend fun refresh(tokens: OAuthTokens): OAuthTokens {
        val refresh = tokens.refreshToken ?: throw ReauthRequiredException("Grok session has no refresh token. Sign in again.")
        val form = FormBody.Builder()
            .add("grant_type", "refresh_token")
            .add("refresh_token", refresh)
            .add("client_id", CLIENT_ID)
            .build()
        val res = http.send(tokenRequest(form))
        if (res.code in listOf(400, 401, 403)) throw ReauthRequiredException("Grok session expired (HTTP ${res.code}). Sign in again.")
        return parseTokenResponse(res.requireSuccess(), tokens, tokens.origin)
    }

    private suspend fun tokenRequest(form: FormBody) = Request.Builder().url(discovery().tokenEndpoint)
        .header("x-grok-client-version", CLIENT_VERSION)
        .post(form).build()

    internal fun parseTokenResponse(text: String, previous: OAuthTokens?, origin: TokenOrigin): OAuthTokens {
        val o = Json.parseToJsonElement(text) as? JsonObject ?: throw UsageParseException("Bad token response")
        fun s(k: String) = (o[k] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
        val access = s("access_token") ?: throw UsageParseException("Token response has no access_token")
        return fromTokens(access, s("id_token"), s("refresh_token") ?: previous?.refreshToken,
            (o["expires_in"] as? JsonPrimitive)?.longOrNull, origin, previous)
    }

    /** `accountId` holds the xAI user id (`sub`), sent as `x-userid` on usage calls. */
    fun fromTokens(access: String, idToken: String?, refresh: String?, expiresIn: Long?, origin: TokenOrigin,
                   previous: OAuthTokens? = null, userIdHint: String? = null, emailHint: String? = null): OAuthTokens {
        val id = Jwt.claims(idToken)
        val acc = Jwt.claims(access)
        fun c(o: JsonObject?, k: String) = (o?.get(k) as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
        val exp = expiresIn?.let { clock() + it * 1000 } ?: (acc?.get("exp") as? JsonPrimitive)?.longOrNull?.times(1000)
        return OAuthTokens(
            accessToken = access,
            refreshToken = refresh,
            expiresAtEpochMs = exp,
            scopes = SCOPES,
            accountId = userIdHint ?: c(id, "sub") ?: c(acc, "sub") ?: previous?.accountId,
            email = emailHint ?: c(id, "email") ?: previous?.email,
            planType = previous?.planType,
            origin = origin,
        )
    }
}
