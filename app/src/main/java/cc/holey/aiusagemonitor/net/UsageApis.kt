package cc.holey.aiusagemonitor.net

import cc.holey.aiusagemonitor.auth.OAuthTokens
import cc.holey.aiusagemonitor.model.ProviderUsage
import cc.holey.aiusagemonitor.parse.ClaudeUsageParser
import cc.holey.aiusagemonitor.parse.CodexUsageParser
import okhttp3.OkHttpClient
import okhttp3.Request

/** Fetches one provider's usage with an already-valid access token. Throws [HttpStatusException] on non-2xx. */
fun interface UsageApi {
    suspend fun fetch(tokens: OAuthTokens, nowEpochSec: Long): ProviderUsage
}

class ClaudeUsageApi(private val http: OkHttpClient, private val url: String = URL) : UsageApi {
    companion object {
        const val URL = "https://api.anthropic.com/api/oauth/usage"
        const val USER_AGENT = "claude-cli/2.1.286 (external, cli)"
    }

    override suspend fun fetch(tokens: OAuthTokens, nowEpochSec: Long): ProviderUsage {
        val req = Request.Builder().url(url)
            .header("Authorization", "Bearer ${tokens.accessToken}")
            .header("anthropic-beta", "oauth-2025-04-20")
            .header("Accept", "application/json")
            .header("User-Agent", USER_AGENT)
            .build()
        val usage = ClaudeUsageParser.parse(http.send(req).requireSuccess(), nowEpochSec)
        return if (usage.planType == null && tokens.planType != null) usage.copy(planType = tokens.planType) else usage
    }
}

class CodexUsageApi(private val http: OkHttpClient, private val url: String = URL) : UsageApi {
    companion object {
        const val URL = "https://chatgpt.com/backend-api/wham/usage"
        const val USER_AGENT = "codex_cli_rs/0.164.0"
    }

    override suspend fun fetch(tokens: OAuthTokens, nowEpochSec: Long): ProviderUsage {
        val req = Request.Builder().url(url)
            .header("Authorization", "Bearer ${tokens.accessToken}")
            .header("Accept", "application/json")
            .header("User-Agent", USER_AGENT)
            .header("originator", "codex_cli_rs")
            .apply { tokens.accountId?.let { header("ChatGPT-Account-Id", it) } }
            .build()
        val usage = CodexUsageParser.parse(http.send(req).requireSuccess(), nowEpochSec)
        return if (usage.planType == null && tokens.planType != null) usage.copy(planType = tokens.planType) else usage
    }
}
