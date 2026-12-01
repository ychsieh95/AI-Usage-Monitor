package cc.holey.aiusagemonitor.net

import cc.holey.aiusagemonitor.auth.GrokOAuth
import cc.holey.aiusagemonitor.auth.OAuthTokens
import cc.holey.aiusagemonitor.model.ProviderUsage
import cc.holey.aiusagemonitor.parse.GeminiUsageParser
import cc.holey.aiusagemonitor.parse.GrokUsageParser
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/** The account can sign in, but the provider no longer serves this quota for its account type. */
class UnsupportedAccountException(message: String) : Exception(message)

class GeminiUsageApi(private val http: OkHttpClient, private val base: String = BASE) : UsageApi {
    companion object {
        const val BASE = "https://cloudcode-pa.googleapis.com/v1internal"
        const val USER_AGENT = "GeminiCLI/0.30.0 (android; arm64)"
        private val JSON = "application/json".toMediaType()
        private const val LOAD_BODY = """{"metadata":{"ideType":"IDE_UNSPECIFIED","platform":"PLATFORM_UNSPECIFIED","pluginType":"GEMINI"}}"""
        private val UNSUPPORTED_MARKERS = listOf("TOS_NOT_SUPPORTED", "NOT_SUPPORTED_BY_CLIENT", "no longer supported", "not supported for this account")
    }

    /** Project/tier rarely change; cache per account to keep each refresh to one quota call. */
    @Volatile private var cachedTier: Pair<String, GeminiUsageParser.Tier>? = null

    override suspend fun fetch(tokens: OAuthTokens, nowEpochSec: Long): ProviderUsage {
        val key = tokens.email ?: tokens.refreshToken ?: tokens.accessToken
        val tier = cachedTier?.takeIf { it.first == key }?.second
            ?: GeminiUsageParser.parseLoadCodeAssist(post("loadCodeAssist", LOAD_BODY, tokens)).also { cachedTier = key to it }
        val body = tier.projectId?.let { """{"project":"${it.replace("\"", "")}"}""" } ?: "{}"
        return GeminiUsageParser.parse(post("retrieveUserQuota", body, tokens), tier, nowEpochSec)
    }

    private suspend fun post(method: String, body: String, tokens: OAuthTokens): String {
        val req = Request.Builder().url("$base:$method")
            .header("Authorization", "Bearer ${tokens.accessToken}")
            .header("Accept", "application/json")
            .header("User-Agent", USER_AGENT)
            .post(body.toRequestBody(JSON))
            .build()
        val res = http.send(req)
        if (res.code in 400..403 && UNSUPPORTED_MARKERS.any { res.body.contains(it, ignoreCase = true) }) {
            throw UnsupportedAccountException(
                "Google no longer serves Gemini CLI quota for this account type (personal, AI Pro and Ultra accounts moved to Antigravity in June 2026). Workspace and Code Assist accounts still work."
            )
        }
        return res.requireSuccess()
    }
}

class GrokUsageApi(private val http: OkHttpClient, private val base: String = BASE) : UsageApi {
    companion object {
        const val BASE = "https://cli-chat-proxy.grok.com/v1"
    }

    @Volatile private var cachedSettings: String? = null

    override suspend fun fetch(tokens: OAuthTokens, nowEpochSec: Long): ProviderUsage = coroutineScope {
        val billing = async { get("billing?format=credits", tokens).requireSuccess() }
        // Auto top-up and plan are best-effort: their failure must not hide the usage numbers.
        val topup = async { runCatching { get("auto-topup-rule", tokens).takeIf { it.code in 200..299 }?.body }.getOrNull() }
        val settings = async {
            cachedSettings ?: runCatching { get("settings", tokens).takeIf { it.code in 200..299 }?.body }.getOrNull()?.also { cachedSettings = it }
        }
        val usage = GrokUsageParser.parse(billing.await(), topup.await(), settings.await(), nowEpochSec)
        if (usage.planType == null && tokens.planType != null) usage.copy(planType = tokens.planType) else usage
    }

    private suspend fun get(path: String, tokens: OAuthTokens): HttpResult = http.send(
        Request.Builder().url("$base/$path")
            .header("Authorization", "Bearer ${tokens.accessToken}")
            .header("X-XAI-Token-Auth", "xai-grok-cli")
            .header("x-grok-client-version", GrokOAuth.CLIENT_VERSION)
            .header("x-grok-client-mode", "headless")
            .header("Accept", "application/json")
            .apply { tokens.accountId?.let { header("x-userid", it) } }
            .build()
    )
}
