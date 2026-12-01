package cc.holey.aiusagemonitor

import cc.holey.aiusagemonitor.auth.CredentialImport
import cc.holey.aiusagemonitor.auth.GeminiOAuth
import cc.holey.aiusagemonitor.auth.GrokOAuth
import cc.holey.aiusagemonitor.auth.OAuthCallback
import cc.holey.aiusagemonitor.auth.Pkce
import cc.holey.aiusagemonitor.auth.TokenOrigin
import cc.holey.aiusagemonitor.data.Settings
import cc.holey.aiusagemonitor.model.AutoReloadStatus
import cc.holey.aiusagemonitor.model.Provider
import cc.holey.aiusagemonitor.model.ProviderState
import cc.holey.aiusagemonitor.parse.GeminiUsageParser
import cc.holey.aiusagemonitor.parse.GrokUsageParser
import cc.holey.aiusagemonitor.ui.UsageFormat
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class GeminiGrokTest {
    private val now = 1_764_000_000L // 2025-11-24T16:00:00Z
    private val http = OkHttpClient()
    private fun jwt(payload: String) = "h." + Base64.getUrlEncoder().withoutPadding().encodeToString(payload.toByteArray()) + ".s"

    @Test fun geminiQuotaBucketsPerModel() {
        val tier = GeminiUsageParser.parseLoadCodeAssist(
            """{"currentTier":{"id":"standard-tier","name":"Gemini Code Assist Standard"},"cloudaicompanionProject":"proj-1"}""")
        assertEquals(GeminiUsageParser.Tier("Standard", "proj-1"), tier)
        val u = GeminiUsageParser.parse(
            """{"buckets":[
              {"modelId":"gemini-2.5-flash","remainingFraction":0.9,"resetTime":"2025-11-25T00:00:00Z","tokenType":"REQUESTS"},
              {"modelId":"gemini-2.5-pro","remainingFraction":0.25,"resetTime":"2025-11-25T00:00:00Z","tokenType":"REQUESTS"},
              {"modelId":"gemini-2.5-pro","remainingFraction":0.6,"tokenType":"TOKENS"},
              {"modelId":"gemini-2.5-flash-lite","remainingFraction":1},
              {"remainingFraction":0.1}]}""", tier, now)
        assertEquals(listOf("Gemini 2.5 Pro", "Gemini 2.5 Flash", "Gemini 2.5 Flash-Lite"), u.otherWindows.map { it.label })
        assertEquals(75.0, u.otherWindows[0].usedPercent, 1e-9) // tightest pro bucket wins
        assertEquals(1764028800L, u.otherWindows[0].resetsAtEpochSec)
        assertNull(u.fiveHour); assertNull(u.weekly); assertNull(u.credits)
        assertEquals("Standard", u.planType)

        val card = UsageFormat.card(ProviderState(Provider.GEMINI, true, usage = u), TokenOrigin.SIGN_IN, Settings(), now)
        assertEquals(3, card.primaryWindows.size)
        assertEquals(25, card.primaryWindows[0].displayPercent)
        assertTrue(card.secondaryWindows.isEmpty())
    }

    @Test fun grokWeeklyPoolCreditsAndAutoTopUp() {
        val u = GrokUsageParser.parse(
            """{"config":{"creditUsagePercent":43.0,
                "currentPeriod":{"type":"USAGE_PERIOD_TYPE_WEEKLY","start":"2025-11-20T00:00:00Z","end":"2025-11-27T00:00:00Z"},
                "prepaidBalance":{"val":1446},"onDemandCap":{"val":5000},"onDemandUsed":{}},
                "onDemandEnabled":true,"subscriptionTier":"SuperGrok Heavy"}""",
            """{"rule":{"enabled":true,"topupAmount":{"val":1000}}}""", null, now)
        val w = u.weekly!!
        assertEquals(43.0, w.usedPercent, 0.0)
        assertEquals(10080, w.windowMinutes)
        assertEquals(1764201600L, w.resetsAtEpochSec)
        assertEquals(14.46, u.credits!!.balance!!, 1e-9)
        assertEquals(0.0, u.credits!!.used!!, 0.0)
        assertEquals(50.0, u.credits!!.limit!!, 0.0)
        assertEquals(AutoReloadStatus.ENABLED, u.autoReload)
        assertEquals("SuperGrok Heavy", u.planType)

        val card = UsageFormat.card(ProviderState(Provider.GROK, true, usage = u), TokenOrigin.SIGN_IN, Settings(), now)
        assertEquals(listOf("Weekly"), card.primaryWindows.map { it.label })
        assertEquals("$14.46 balance", card.credits!!.primaryText)
        assertEquals("On-demand $0.00 of $50.00", card.credits!!.secondaryText)
    }

    @Test fun grokZeroUsageWeekAndMissingRule() {
        val u = GrokUsageParser.parse(
            """{"config":{"currentPeriod":{"type":"USAGE_PERIOD_TYPE_WEEKLY","start":"2025-11-20T00:00:00Z","end":"2025-11-27T00:00:00Z"}}}""",
            """{}""", """{"subscription_tier_display":"SuperGrok"}""", now)
        assertEquals(0.0, u.weekly!!.usedPercent, 0.0)          // proto3 omitted the zero
        assertEquals(AutoReloadStatus.DISABLED, u.autoReload)    // no rule configured
        assertEquals("SuperGrok", u.planType)
        assertNull(u.credits!!.balance)
        val noTopup = GrokUsageParser.parse("""{"config":{"creditUsagePercent":5}}""", null, null, now)
        assertEquals(AutoReloadStatus.UNKNOWN, noTopup.autoReload)
        assertEquals("Credits", noTopup.otherWindows.single().label)
    }

    @Test fun oauthUrlsAndCallbacks() {
        val p = Pkce.create()
        val g = GeminiOAuth(http).authorizeUrl(p, GeminiOAuth.redirectUri(43123))
        assertTrue(g.contains("redirect_uri=http%3A%2F%2F127.0.0.1%3A43123%2Foauth2callback"))
        assertTrue(g.contains("access_type=offline"))
        assertEquals("abc", OAuthCallback.code("http://127.0.0.1:43123/oauth2callback?state=${p.state}&code=abc", p))
        assertEquals("xyz", OAuthCallback.code("code=xyz&state=${p.state}", p))
        try { OAuthCallback.code("http://127.0.0.1:1/callback?error=access_denied", p); throw AssertionError() } catch (_: IllegalArgumentException) {}
    }

    @Test fun grokTokensAndImport() {
        val t = GrokOAuth(http).parseTokenResponse(
            """{"access_token":"${jwt("""{"exp":10}""")}","id_token":"${jwt("""{"sub":"user-1","email":"g@x.ai"}""")}","refresh_token":"R","expires_in":3600}""",
            null, TokenOrigin.SIGN_IN)
        assertEquals("user-1", t.accountId); assertEquals("g@x.ai", t.email); assertEquals("R", t.refreshToken)

        val imported = CredentialImport.grok(
            """{"https://accounts.x.ai/sign-in":{"key":"old","user_id":"legacy"},
               "https://auth.x.ai::b1a00492-073a-47ea-816f-4c329264a828":{"key":"K","refresh_token":"R2","expires_at":"2025-12-01T00:00:00Z","user_id":"u9","email":"e@x"}}""",
            GrokOAuth(http))
        assertEquals("K", imported.accessToken); assertEquals("u9", imported.accountId)
        assertEquals(1764547200000L, imported.expiresAtEpochMs); assertEquals(TokenOrigin.IMPORTED, imported.origin)

        val gem = CredentialImport.gemini("""{"access_token":"A","refresh_token":"R","expiry_date":1764000000000,"id_token":"${jwt("""{"email":"me@gmail.com"}""")}"}""")
        assertEquals("me@gmail.com", gem.email); assertEquals(1764000000000L, gem.expiresAtEpochMs)
    }
}

class CodexDeviceCodeTest {
    @Test fun deviceCodePollsUntilApprovedThenExchanges() = kotlinx.coroutines.test.runTest {
        val server = okhttp3.mockwebserver.MockWebServer()
        server.enqueue(okhttp3.mockwebserver.MockResponse().setBody("""{"device_auth_id":"dev-1","user_code":"ABCD-1234","interval":"5"}"""))
        server.enqueue(okhttp3.mockwebserver.MockResponse().setResponseCode(403))
        server.enqueue(okhttp3.mockwebserver.MockResponse().setResponseCode(404))
        server.enqueue(okhttp3.mockwebserver.MockResponse().setBody("""{"authorization_code":"AC","code_challenge":"CC","code_verifier":"CV"}"""))
        server.enqueue(okhttp3.mockwebserver.MockResponse().setBody("""{"access_token":"A","refresh_token":"R","id_token":"x.e30.y"}"""))
        server.start()
        val issuer = server.url("/").toString().trimEnd('/')
        val oauth = cc.holey.aiusagemonitor.auth.CodexOAuth(okhttp3.OkHttpClient(), issuer = issuer)
        val sleeps = mutableListOf<Long>()

        val code = oauth.requestDeviceCode()
        assertEquals("ABCD-1234", code.userCode)
        assertEquals("$issuer/codex/device", code.verificationUrl)
        val tokens = oauth.completeDeviceCode(code) { sleeps += it }

        assertEquals("A", tokens.accessToken)
        assertEquals(listOf(5000L, 5000L), sleeps)
        assertEquals("/api/accounts/deviceauth/usercode", server.takeRequest().path)
        repeat(3) { assertTrue(server.takeRequest().body.readUtf8().contains("\"device_auth_id\":\"dev-1\"")) }
        val exchange = server.takeRequest()
        assertEquals("/oauth/token", exchange.path)
        val form = exchange.body.readUtf8()
        assertTrue(form.contains("code=AC") && form.contains("code_verifier=CV"))
        assertTrue(form.contains("redirect_uri=" + java.net.URLEncoder.encode("$issuer/deviceauth/callback", "UTF-8")))
        server.shutdown()
    }
}
