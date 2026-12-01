package cc.holey.aiusagemonitor.auth

import cc.holey.aiusagemonitor.net.requireSuccess
import cc.holey.aiusagemonitor.net.send
import cc.holey.aiusagemonitor.net.HttpResult
import cc.holey.aiusagemonitor.parse.UsageParseException
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.UnknownHostException

/**
 * ChatGPT-account OAuth as used by Codex CLI (browser flow with a localhost:1455 callback).
 * Constants were taken from the Codex CLI 0.164 binary.
 */
class CodexOAuth(
    private val http: OkHttpClient,
    private val clock: () -> Long = System::currentTimeMillis,
    private val issuer: String = ISSUER,
    private val awaitSignInReady: suspend () -> Unit = {},
) {
    companion object {
        const val CLIENT_ID = "app_EMoamEEZ73f0CkXaXp7hrann"
        const val ISSUER = "https://auth.openai.com"
        const val TOKEN_URL = "$ISSUER/oauth/token"
        const val CALLBACK_PORT = 1455
        const val REDIRECT_URI = "http://localhost:$CALLBACK_PORT/auth/callback"
        const val SCOPES = "openid profile email offline_access"
        const val DEVICE_CODE_TTL_MS = 15 * 60_000L
        private const val AUTH_CLAIM = "https://api.openai.com/auth"
        private val JSON = "application/json".toMediaType()
    }

    fun authorizeUrl(pkce: Pkce): String = "$issuer/oauth/authorize".toHttpUrl().newBuilder()
        .addQueryParameter("response_type", "code")
        .addQueryParameter("client_id", CLIENT_ID)
        .addQueryParameter("redirect_uri", REDIRECT_URI)
        .addQueryParameter("scope", SCOPES)
        .addQueryParameter("code_challenge", pkce.challenge)
        .addQueryParameter("code_challenge_method", "S256")
        .addQueryParameter("id_token_add_organizations", "true")
        .addQueryParameter("codex_cli_simplified_flow", "true")
        .addQueryParameter("state", pkce.state)
        .addQueryParameter("originator", "codex_cli_rs")
        .build().toString()

    /** Extracts `code` from a pasted callback URL (fallback when the loopback listener was not reached). */
    fun parseCallback(input: String, pkce: Pkce): String {
        val text = input.trim()
        val url = (if (text.startsWith("http")) text else "$REDIRECT_URI?$text".replace("??", "?")).toHttpUrl()
        url.queryParameter("error")?.let { throw IllegalArgumentException(url.queryParameter("error_description") ?: it) }
        val state = url.queryParameter("state")
        if (state != null && state != pkce.state) throw IllegalArgumentException("This callback belongs to a different sign-in attempt. Start again.")
        return url.queryParameter("code") ?: throw IllegalArgumentException("That URL has no code.")
    }

    suspend fun exchange(code: String, pkce: Pkce): OAuthTokens = exchange(code, pkce.verifier, REDIRECT_URI)

    private suspend fun exchange(code: String, verifier: String, redirectUri: String, deadline: Long? = null): OAuthTokens {
        val form = FormBody.Builder()
            .add("grant_type", "authorization_code")
            .add("code", code)
            .add("redirect_uri", redirectUri)
            .add("client_id", CLIENT_ID)
            .add("code_verifier", verifier)
            .build()
        val res = sendSignInRequest(Request.Builder().url("$issuer/oauth/token").post(form).build(), deadline)
        if (res.code in listOf(400, 401, 403)) throw ReauthRequiredException("Codex sign-in was rejected (HTTP ${res.code}). Start again.")
        return parseTokenResponse(res.requireSuccess(), null, TokenOrigin.SIGN_IN, null)
    }

    // ---- Device code flow (`codex login --device-auth`; openai/codex `codex-rs/login/src/device_code_auth.rs`) ----
    // Preferred on Android: no localhost listener, so it survives the app being frozen while the browser is open.

    data class DeviceCode(val verificationUrl: String, val userCode: String, val deviceAuthId: String, val intervalSec: Long)

    suspend fun requestDeviceCode(): DeviceCode {
        val body = buildJsonObject { put("client_id", CLIENT_ID) }
        val res = sendSignInRequest(Request.Builder().url("$issuer/api/accounts/deviceauth/usercode")
            .post(body.toString().toRequestBody(JSON)).build())
        if (res.code == 404) throw IllegalStateException("Device code sign-in isn't available for this account. Use the browser sign-in instead.")
        val o = Json.parseToJsonElement(res.requireSuccess()) as? JsonObject ?: throw UsageParseException("Bad device code response")
        fun s(vararg k: String) = k.firstNotNullOfOrNull { (o[it] as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank) }
        return DeviceCode(
            verificationUrl = "$issuer/codex/device",
            userCode = s("user_code", "usercode") ?: throw UsageParseException("Device code response has no user_code"),
            deviceAuthId = s("device_auth_id") ?: throw UsageParseException("Device code response has no device_auth_id"),
            intervalSec = (s("interval")?.trim()?.toLongOrNull() ?: 5L).coerceIn(1, 30),
        )
    }

    /**
     * Polls until the user approves [code] in the browser (403/404 = still pending), then exchanges
     * the returned authorization code. Cancel the coroutine to stop; times out after 15 minutes.
     */
    suspend fun completeDeviceCode(code: DeviceCode, sleep: suspend (Long) -> Unit = { kotlinx.coroutines.delay(it) }): OAuthTokens {
        val deadline = clock() + DEVICE_CODE_TTL_MS
        val body = buildJsonObject { put("device_auth_id", code.deviceAuthId); put("user_code", code.userCode) }.toString()
        while (true) {
            val res = sendSignInRequest(Request.Builder().url("$issuer/api/accounts/deviceauth/token").post(body.toRequestBody(JSON)).build(), deadline)
            if (res.code in 200..299) {
                val o = Json.parseToJsonElement(res.body) as? JsonObject ?: throw UsageParseException("Bad device token response")
                fun s(k: String) = (o[k] as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank)
                    ?: throw UsageParseException("Device token response has no $k")
                return exchange(s("authorization_code"), s("code_verifier"), "$issuer/deviceauth/callback", deadline)
            }
            if (res.code != 403 && res.code != 404) throw ReauthRequiredException("Codex device sign-in failed (HTTP ${res.code}). Start again.")
            if (clock() >= deadline) throw IllegalStateException("The sign-in code expired. Start again.")
            sleep(code.intervalSec * 1000)
        }
    }

    // A DNS failure happens before a request reaches the server, so retrying cannot consume
    // an authorization code twice. Keep retries bounded and let cancellation stop the delay.
    private suspend fun sendSignInRequest(request: Request, deadline: Long? = null): HttpResult {
        suspend fun sendWhenReady(): HttpResult {
            // Android can deny a cached app's network access while its browser is foreground.
            // Recheck before every attempt, including retries after an in-flight DNS failure.
            awaitSignInReady()
            if (deadline != null && clock() >= deadline) {
                throw IllegalStateException("The sign-in code expired. Start again.")
            }
            return http.send(request)
        }
        repeat(2) {
            try {
                return sendWhenReady()
            } catch (_: UnknownHostException) {
                delay(750)
            }
        }
        return sendWhenReady()
    }

    suspend fun refresh(tokens: OAuthTokens): OAuthTokens {
        val refreshToken = tokens.refreshToken ?: throw ReauthRequiredException("Codex session has no refresh token. Sign in again.")
        val body = buildJsonObject {
            put("client_id", CLIENT_ID)
            put("grant_type", "refresh_token")
            put("refresh_token", refreshToken)
            put("scope", "openid profile email")
        }
        val res = http.send(Request.Builder().url("$issuer/oauth/token").post(body.toString().toRequestBody(JSON)).build())
        if (res.code in listOf(400, 401, 403)) throw ReauthRequiredException("Codex session expired (HTTP ${res.code}). Sign in again.")
        return parseTokenResponse(res.requireSuccess(), refreshToken, tokens.origin, tokens)
    }

    internal fun parseTokenResponse(text: String, previousRefresh: String?, origin: TokenOrigin, previous: OAuthTokens?): OAuthTokens {
        val o = Json.parseToJsonElement(text) as? JsonObject ?: throw UsageParseException("Bad token response")
        fun s(k: String) = (o[k] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
        val access = s("access_token") ?: throw UsageParseException("Token response has no access_token")
        return fromTokens(
            access = access,
            idToken = s("id_token"),
            refresh = s("refresh_token") ?: previousRefresh,
            accountIdHint = previous?.accountId,
            origin = origin,
            fallbackExpiresIn = (o["expires_in"] as? JsonPrimitive)?.longOrNull,
            previous = previous,
        )
    }

    /** Builds tokens from raw strings, deriving expiry/account/email/plan from the JWT claims. */
    fun fromTokens(
        access: String,
        idToken: String?,
        refresh: String?,
        accountIdHint: String?,
        origin: TokenOrigin,
        fallbackExpiresIn: Long? = null,
        previous: OAuthTokens? = null,
    ): OAuthTokens {
        val accessClaims = Jwt.claims(access)
        val idClaims = Jwt.claims(idToken)
        fun authClaim(c: JsonObject?, k: String) = ((c?.get(AUTH_CLAIM) as? JsonObject)?.get(k) as? JsonPrimitive)?.contentOrNull
        val exp = (accessClaims?.get("exp") as? JsonPrimitive)?.longOrNull?.times(1000)
            ?: fallbackExpiresIn?.let { clock() + it * 1000 }
        return OAuthTokens(
            accessToken = access,
            refreshToken = refresh,
            expiresAtEpochMs = exp,
            scopes = SCOPES.split(' '),
            accountId = accountIdHint ?: authClaim(idClaims, "chatgpt_account_id") ?: authClaim(accessClaims, "chatgpt_account_id"),
            email = (idClaims?.get("email") as? JsonPrimitive)?.contentOrNull ?: previous?.email,
            planType = authClaim(idClaims, "chatgpt_plan_type") ?: authClaim(accessClaims, "chatgpt_plan_type") ?: previous?.planType,
            origin = origin,
        )
    }
}
