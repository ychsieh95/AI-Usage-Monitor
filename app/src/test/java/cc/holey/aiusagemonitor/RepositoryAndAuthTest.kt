package cc.holey.aiusagemonitor

import cc.holey.aiusagemonitor.auth.ClaudeOAuth
import cc.holey.aiusagemonitor.auth.CodexOAuth
import cc.holey.aiusagemonitor.auth.CredentialImport
import cc.holey.aiusagemonitor.auth.OAuthTokens
import cc.holey.aiusagemonitor.auth.Pkce
import cc.holey.aiusagemonitor.auth.ReauthRequiredException
import cc.holey.aiusagemonitor.auth.TokenOrigin
import cc.holey.aiusagemonitor.auth.TokenStore
import cc.holey.aiusagemonitor.data.ProviderClient
import cc.holey.aiusagemonitor.data.Settings
import cc.holey.aiusagemonitor.data.SnapshotCodec
import cc.holey.aiusagemonitor.data.SnapshotPersistence
import cc.holey.aiusagemonitor.data.UsageRepository
import cc.holey.aiusagemonitor.model.Provider
import cc.holey.aiusagemonitor.model.ProviderUsage
import cc.holey.aiusagemonitor.model.UsageErrorKind
import cc.holey.aiusagemonitor.model.UsageSnapshot
import cc.holey.aiusagemonitor.model.UsageWindow
import cc.holey.aiusagemonitor.net.HttpStatusException
import cc.holey.aiusagemonitor.net.UsageApi
import cc.holey.aiusagemonitor.notify.UsageAlert
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.Base64

class FakeTokenStore : TokenStore {
    val map = mutableMapOf<Provider, OAuthTokens>()
    override val signedIn = MutableStateFlow<Set<Provider>>(emptySet())
    override fun load(provider: Provider) = map[provider]
    override fun save(provider: Provider, tokens: OAuthTokens) { map[provider] = tokens; signedIn.value = map.keys.toSet() }
    override fun clear(provider: Provider) { map.remove(provider); signedIn.value = map.keys.toSet() }
}

class MemPersistence : SnapshotPersistence {
    var snap = UsageSnapshot.EMPTY
    var fired = emptySet<String>()
    override fun loadSnapshot() = snap
    override fun saveSnapshot(snapshot: UsageSnapshot) { snap = snapshot }
    override fun loadFiredAlerts() = fired
    override fun saveFiredAlerts(keys: Set<String>) { fired = keys }
}

class RepositoryTest {
    private var nowMs = 1_000_000_000L
    private val store = FakeTokenStore()
    private val persistence = MemPersistence()
    private val posted = mutableListOf<UsageAlert>()
    private var fetches = 0
    private var refreshes = 0
    private var apiBehavior: (OAuthTokens) -> ProviderUsage = { okUsage(10.0) }

    private fun okUsage(used: Double) = ProviderUsage(
        Provider.CLAUDE, UsageWindow("five_hour", "5-hour", used, 300, nowMs / 1000 + 3600), null, fetchedAtEpochSec = nowMs / 1000,
    )

    private fun repo(refresher: suspend (OAuthTokens) -> OAuthTokens = { refreshes++; it.copy(accessToken = "new", refreshToken = "r2", expiresAtEpochMs = nowMs + 3_600_000) }) =
        UsageRepository(
            tokens = store,
            clients = mapOf(Provider.CLAUDE to ProviderClient(UsageApi { t, _ -> fetches++; apiBehavior(t) }, { refresher(it) })),
            persistence = persistence,
            settings = { Settings() },
            alerts = { posted += it },
            clockMs = { nowMs },
        )

    private fun signIn(expiresAt: Long? = nowMs + 3_600_000) =
        store.save(Provider.CLAUDE, OAuthTokens("a", "r", expiresAt, email = "me@example.com"))

    @Test fun signedOutProvidersAreSkipped() = runTest {
        val s = repo().refresh(force = true)
        assertFalse(s[Provider.CLAUDE].signedIn)
        assertEquals(0, fetches)
    }

    @Test fun successStoresUsageAndRespectsMinInterval() = runTest {
        signIn()
        val r = repo()
        val s = r.refresh()
        assertEquals(10.0, s[Provider.CLAUDE].usage!!.fiveHour!!.usedPercent, 0.0)
        assertEquals("me@example.com", s[Provider.CLAUDE].accountLabel)
        r.refresh(); assertEquals(1, fetches)          // within 25 s → skipped
        r.refresh(force = true); assertEquals(2, fetches)
        assertEquals(s[Provider.CLAUDE].usage, SnapshotCodec.decode(SnapshotCodec.encode(persistence.snap))[Provider.CLAUDE].usage)
    }

    @Test fun tokenServerRateLimitIsReportedSeparately() = runTest {
        signIn(expiresAt = nowMs + 60_000) // due for renewal
        val r = repo(refresher = { throw HttpStatusException(429, "", 120) })
        val err = r.refresh(force = true)[Provider.CLAUDE].error!!
        assertEquals(UsageErrorKind.RATE_LIMITED, err.kind)
        assertTrue(err.message.contains("sign-in server"))
        assertEquals(nowMs / 1000 + 120, err.retryAfterEpochSec)
        assertEquals(0, fetches)
    }

    @Test fun usageEndpointRateLimitKeepsItsOwnMessage() = runTest {
        signIn()
        apiBehavior = { throw HttpStatusException(429, "", null) }
        val err = repo().refresh(force = true)[Provider.CLAUDE].error!!
        assertTrue(err.message.contains("usage service"))
        assertEquals(nowMs / 1000 + UsageRepository.DEFAULT_RATE_LIMIT_BACKOFF_SEC, err.retryAfterEpochSec)
    }

    @Test fun perProviderIntervalGatesUnforcedRefreshes() = runTest {
        signIn()
        val r = repo()
        r.refresh(); assertEquals(1, fetches)
        nowMs += 60_000
        r.refresh(intervalSec = { 120L }); assertEquals(1, fetches)     // 60 s < 120 s: not due, nothing fetched
        assertFalse(r.refreshing.value)
        r.refresh(); assertEquals(2, fetches)                            // default 25 s minimum still applies elsewhere
        nowMs += 121_000
        r.refresh(intervalSec = { 120L }); assertEquals(3, fetches)
        r.refresh(force = true, intervalSec = { 120L }); assertEquals(4, fetches) // force ignores the interval
    }

    @Test fun defaultForegroundIntervalIs120Seconds() {
        assertEquals(120, Settings().foregroundSeconds(Provider.CLAUDE))
        assertEquals(60, Settings(providerForegroundSeconds = mapOf(Provider.CLAUDE to 60)).foregroundSeconds(Provider.CLAUDE))
        assertEquals(120, Settings(providerForegroundSeconds = mapOf(Provider.CLAUDE to 60)).foregroundSeconds(Provider.CODEX))
    }

    @Test fun expiringTokenIsRenewedAndPersistedBeforeFetch() = runTest {
        signIn(expiresAt = nowMs + 60_000)
        var seen: String? = null
        apiBehavior = { seen = it.accessToken; okUsage(5.0) }
        repo().refresh(force = true)
        assertEquals(1, refreshes)
        assertEquals("new", seen)
        assertEquals("r2", store.map[Provider.CLAUDE]!!.refreshToken)
    }

    @Test fun unauthorizedTriggersOneRenewalAndRetry() = runTest {
        signIn()
        apiBehavior = { if (it.accessToken == "a") throw HttpStatusException(401, "", null) else okUsage(1.0) }
        val s = repo().refresh(force = true)
        assertEquals(1, refreshes); assertEquals(2, fetches)
        assertNull(s[Provider.CLAUDE].error)
    }

    @Test fun rejectedRefreshMeansReauth() = runTest {
        signIn()
        apiBehavior = { throw HttpStatusException(401, "", null) }
        val s = repo(refresher = { throw ReauthRequiredException("Sign in again") }).refresh(force = true)
        assertEquals(UsageErrorKind.AUTH_EXPIRED, s[Provider.CLAUDE].error!!.kind)
    }

    @Test fun errorsKeepLastGoodDataAndRateLimitBacksOff() = runTest {
        signIn()
        val r = repo()
        r.refresh(force = true)
        nowMs += 60_000
        apiBehavior = { throw HttpStatusException(429, "", 120) }
        val s = r.refresh(force = true)
        assertEquals(UsageErrorKind.RATE_LIMITED, s[Provider.CLAUDE].error!!.kind)
        assertNotNull(s[Provider.CLAUDE].usage)
        nowMs += 60_000
        r.refresh(force = true); assertEquals(2, fetches) // still inside Retry-After even when forced
        nowMs += 61_000
        apiBehavior = { throw IOException("offline") }
        assertEquals(UsageErrorKind.NETWORK, r.refresh(force = true)[Provider.CLAUDE].error!!.kind)
    }

    @Test fun lowUsageAlertPosted() = runTest {
        signIn()
        apiBehavior = { okUsage(95.0) }
        repo().refresh(force = true)
        assertEquals(1, posted.size)
    }

    @Test fun signOutClearsState() = runTest {
        signIn()
        val r = repo(); r.refresh(force = true)
        r.signOut(Provider.CLAUDE)
        assertFalse(r.snapshot.value[Provider.CLAUDE].signedIn)
        assertNull(store.map[Provider.CLAUDE])
    }
}

class AuthTest {
    private val http = OkHttpClient()

    @Test fun pkceChallengeMatchesRfc7636Vector() {
        assertEquals("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM", Pkce.challengeFor("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"))
    }

    @Test fun claudeAuthorizeUrlAndPastedCode() {
        val o = ClaudeOAuth(http)
        val p = Pkce.create()
        val url = o.authorizeUrl(p)
        assertTrue(url.startsWith("https://claude.com/cai/oauth/authorize?code=true&client_id=9d1c250a"))
        assertTrue(url.contains("redirect_uri=https%3A%2F%2Fplatform.claude.com%2Foauth%2Fcode%2Fcallback"))
        assertEquals(ClaudeOAuth.PastedCode("abc", "st"), o.parsePastedCode("  abc#st \n"))
        assertEquals(ClaudeOAuth.PastedCode("abc", "st"), o.parsePastedCode("https://platform.claude.com/oauth/code/callback?code=abc&state=st"))
    }

    @Test fun claudeTokenResponse() {
        val t = ClaudeOAuth(http).parseTokenResponse(
            """{"access_token":"A","refresh_token":"R","expires_in":28800,"scope":"user:profile user:inference","account":{"uuid":"u1","email_address":"x@y.z"}}""",
            null, TokenOrigin.SIGN_IN, null, 1000L)
        assertEquals(1000L + 28_800_000L, t.expiresAtEpochMs)
        assertEquals("x@y.z", t.email)
        assertEquals(listOf("user:profile", "user:inference"), t.scopes)
    }

    private fun jwt(payload: String) = "h." + Base64.getUrlEncoder().withoutPadding().encodeToString(payload.toByteArray()) + ".s"

    @Test fun codexCallbackAndClaims() {
        val o = CodexOAuth(http)
        val p = Pkce.create()
        assertEquals("C", o.parseCallback("http://localhost:1455/auth/callback?code=C&state=${p.state}", p))
        val t = o.fromTokens(
            access = jwt("""{"exp":2000,"https://api.openai.com/auth":{"chatgpt_account_id":"acc","chatgpt_plan_type":"plus"}}"""),
            idToken = jwt("""{"email":"me@x.y"}"""), refresh = "R", accountIdHint = null, origin = TokenOrigin.SIGN_IN,
        )
        assertEquals(2_000_000L, t.expiresAtEpochMs)
        assertEquals("acc", t.accountId)
        assertEquals("plus", t.planType)
        assertEquals("me@x.y", t.email)
    }

    @Test(expected = IllegalArgumentException::class) fun codexCallbackStateMismatch() {
        CodexOAuth(http).parseCallback("http://localhost:1455/auth/callback?code=C&state=other", Pkce.create())
    }

    @Test fun importDesktopFiles() {
        val c = CredentialImport.claude("""{"claudeAiOauth":{"accessToken":"A","refreshToken":"R","expiresAt":123,"scopes":["user:profile"],"subscriptionType":"max"}}""")
        assertEquals(TokenOrigin.IMPORTED, c.origin); assertEquals("max", c.planType); assertEquals(123L, c.expiresAtEpochMs)
        val x = CredentialImport.codex("""{"OPENAI_API_KEY":null,"tokens":{"id_token":"${jwt("{}")}","access_token":"${jwt("{\"exp\":5}")}","refresh_token":"R","account_id":"acc"}}""", CodexOAuth(http))
        assertEquals("acc", x.accountId); assertEquals(5000L, x.expiresAtEpochMs)
    }

    @Test fun tokensRoundTrip() {
        val t = OAuthTokens("A", "R", 5, listOf("s1"), "acc", "e", "pro", TokenOrigin.IMPORTED)
        assertEquals(t, OAuthTokens.fromJson(t.toJson()))
        assertFalse(t.toString().contains("A,"))
    }
}
