package cc.holey.aiusagemonitor.data

import cc.holey.aiusagemonitor.auth.OAuthTokens
import cc.holey.aiusagemonitor.auth.ReauthRequiredException
import cc.holey.aiusagemonitor.auth.TokenStore
import cc.holey.aiusagemonitor.model.Provider
import cc.holey.aiusagemonitor.model.ProviderState
import cc.holey.aiusagemonitor.model.UsageError
import cc.holey.aiusagemonitor.model.UsageErrorKind
import cc.holey.aiusagemonitor.model.UsageHistory
import cc.holey.aiusagemonitor.model.UsageRecord
import cc.holey.aiusagemonitor.model.UsageSnapshot
import cc.holey.aiusagemonitor.net.HttpStatusException
import cc.holey.aiusagemonitor.net.UnsupportedAccountException
import cc.holey.aiusagemonitor.net.UsageApi
import cc.holey.aiusagemonitor.notify.AlertEvaluator
import cc.holey.aiusagemonitor.notify.UsageAlert
import cc.holey.aiusagemonitor.parse.UsageParseException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerializationException
import java.io.IOException

/** The OAuth token server (not the usage endpoint) answered HTTP 429 while renewing an access token. */
class TokenRateLimitedException(val retryAfterSec: Long?) : IOException("Token server rate limited")

fun interface TokenRefresher {
    suspend fun refresh(tokens: OAuthTokens): OAuthTokens
}

interface SnapshotPersistence {
    fun loadSnapshot(): UsageSnapshot
    fun saveSnapshot(snapshot: UsageSnapshot)
    fun loadFiredAlerts(): Set<String>
    fun saveFiredAlerts(keys: Set<String>)
}

fun interface AlertSink {
    fun post(alerts: List<UsageAlert>)
}

data class ProviderClient(val api: UsageApi, val refresher: TokenRefresher)

/**
 * Single source of truth for usage. All network work for both providers funnels through [refresh],
 * which is serialized so the foreground poller and the background worker never race a token rotation.
 */
class UsageRepository(
    private val tokens: TokenStore,
    private val clients: Map<Provider, ProviderClient>,
    private val persistence: SnapshotPersistence,
    private val settings: () -> Settings,
    private val alerts: AlertSink,
    private val clockMs: () -> Long = System::currentTimeMillis,
    private val onSnapshotChanged: suspend (UsageSnapshot) -> Unit = {},
    private val historyStore: HistoryPersistence = NoHistoryPersistence,
) {
    companion object {
        /** Refresh access tokens this long before they expire. */
        const val TOKEN_MARGIN_MS = 5 * 60_000L
        /** Unforced refreshes closer together than this are skipped (keeps us polite to undocumented APIs). */
        const val MIN_INTERVAL_SEC = 25L
        const val DEFAULT_RATE_LIMIT_BACKOFF_SEC = 300L
    }

    private val mutex = Mutex()
    private val _snapshot = MutableStateFlow(reconcile(persistence.loadSnapshot()))
    val snapshot: StateFlow<UsageSnapshot> = _snapshot.asStateFlow()
    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()
    private val _history = MutableStateFlow(historyStore.loadHistory())
    /** Saved readings per provider, oldest first. Updated after each refresh that produced a new reading. */
    val history: StateFlow<Map<Provider, List<UsageRecord>>> = _history.asStateFlow()

    private fun now() = clockMs() / 1000

    /** Align cached state with which providers actually have tokens (tokens may have been cleared). */
    private fun reconcile(s: UsageSnapshot): UsageSnapshot {
        val signed = tokens.signedIn.value
        return UsageSnapshot(Provider.entries.associateWith { p ->
            val st = s[p]
            if (p in signed) st.copy(signedIn = true, accountLabel = st.accountLabel ?: tokens.load(p)?.email)
            else ProviderState(p, signedIn = false)
        })
    }

    /**
     * Refreshes every signed-in provider. With [force], ignores [MIN_INTERVAL_SEC] (but never a server Retry-After).
     * Without it, [intervalSec] can ask for a longer per-provider gap since the last attempt (the foreground poller
     * passes each provider's setting); when no provider is due, nothing is fetched and [refreshing] stays false.
     */
    suspend fun refresh(force: Boolean = false, intervalSec: ((Provider) -> Long)? = null): UsageSnapshot = mutex.withLock {
        val gap = { p: Provider -> maxOf(MIN_INTERVAL_SEC, intervalSec?.invoke(p) ?: 0L) }
        if (!force) {
            val current = reconcile(_snapshot.value)
            val now = now()
            val due = Provider.entries.any { p ->
                val st = current[p]
                st.signedIn && clients.containsKey(p) && (st.lastAttemptEpochSec == null || now - st.lastAttemptEpochSec >= gap(p))
            }
            if (!due) return@withLock current
        }
        _refreshing.value = true
        try {
            val before = reconcile(_snapshot.value)
            val results = coroutineScope {
                Provider.entries.map { p -> async { p to refreshOne(p, before[p], force, gap(p)) } }.map { it.await() }
            }
            val after = UsageSnapshot(results.toMap())
            raiseAlerts(before, after)
            recordHistory(before, after)
            publish(after)
            after
        } finally {
            _refreshing.value = false
        }
    }

    private suspend fun refreshOne(p: Provider, prev: ProviderState, force: Boolean, gapSec: Long): ProviderState {
        if (!prev.signedIn) return prev
        val client = clients[p] ?: return prev
        val now = now()
        prev.error?.retryAfterEpochSec?.let { if (now < it && !force) return prev }
        prev.error?.takeIf { it.kind == UsageErrorKind.RATE_LIMITED }?.retryAfterEpochSec?.let { if (now < it) return prev }
        if (!force && prev.lastAttemptEpochSec != null && now - prev.lastAttemptEpochSec < gapSec) return prev

        return try {
            var t = tokens.load(p) ?: return ProviderState(p, signedIn = false)
            var renewed = false
            if (t.expiresWithin(clockMs(), TOKEN_MARGIN_MS)) {
                t = renew(p, t, client); renewed = true
            }
            val usage = try {
                client.api.fetch(t, now)
            } catch (e: HttpStatusException) {
                // A token can be revoked before its recorded expiry; one renewal + retry is worth it.
                if ((e.code == 401 || e.code == 403) && !renewed && t.refreshToken != null) {
                    t = renew(p, t, client)
                    client.api.fetch(t, now)
                } else throw e
            }
            prev.copy(usage = usage, error = null, lastAttemptEpochSec = now, accountLabel = t.email ?: prev.accountLabel)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            prev.copy(error = classify(e, now), lastAttemptEpochSec = now)
        }
    }

    private suspend fun renew(p: Provider, t: OAuthTokens, client: ProviderClient): OAuthTokens {
        val fresh = try {
            client.refresher.refresh(t)
        } catch (e: HttpStatusException) {
            if (e.code == 429) throw TokenRateLimitedException(e.retryAfterSec) else throw e
        }
        tokens.save(p, fresh) // persist immediately: the old refresh token is now dead
        return fresh
    }

    internal fun classify(e: Exception, now: Long): UsageError = when (e) {
        is ReauthRequiredException -> UsageError(UsageErrorKind.AUTH_EXPIRED, e.message ?: "Sign in again.", now)
        is UnsupportedAccountException -> UsageError(UsageErrorKind.UNSUPPORTED_ACCOUNT, e.message ?: "Not supported for this account.", now, retryAfterEpochSec = now + 3600)
        is HttpStatusException -> when (e.code) {
            401, 403 -> UsageError(UsageErrorKind.AUTH_EXPIRED, "Session expired. Sign in again.", now)
            429 -> UsageError(
                UsageErrorKind.RATE_LIMITED, "Rate limited by the usage service.", now,
                retryAfterEpochSec = backoffUntil(now, e.retryAfterSec),
            )
            in 500..599 -> UsageError(UsageErrorKind.SERVER, "Usage service error (HTTP ${e.code}).", now)
            else -> UsageError(UsageErrorKind.UNKNOWN, "Unexpected response (HTTP ${e.code}).", now)
        }
        is TokenRateLimitedException -> UsageError(
            UsageErrorKind.RATE_LIMITED, "Rate limited by the sign-in server while renewing access.", now,
            retryAfterEpochSec = backoffUntil(now, e.retryAfterSec),
        )
        is UsageParseException, is SerializationException, is IllegalArgumentException ->
            UsageError(UsageErrorKind.PARSE, "Couldn't read the usage response. The API may have changed.", now)
        is IOException -> UsageError(UsageErrorKind.NETWORK, "Network unavailable.", now)
        else -> UsageError(UsageErrorKind.UNKNOWN, e.message ?: e.javaClass.simpleName, now)
    }

    /** Honors the server's Retry-After within 30 s–1 h, else [DEFAULT_RATE_LIMIT_BACKOFF_SEC]. */
    private fun backoffUntil(now: Long, retryAfterSec: Long?) =
        now + (retryAfterSec ?: DEFAULT_RATE_LIMIT_BACKOFF_SEC).coerceIn(30, 3600)

    private fun raiseAlerts(before: UsageSnapshot, after: UsageSnapshot) {
        var fired = persistence.loadFiredAlerts()
        val all = mutableListOf<UsageAlert>()
        for (p in Provider.entries) {
            val cur = after[p].usage ?: continue
            val prevUsage = before[p].usage
            if (prevUsage === cur) continue // not refreshed this round
            val r = AlertEvaluator.evaluate(prevUsage, cur, settings(), fired, now())
            fired = r.firedKeys
            all += r.alerts
        }
        persistence.saveFiredAlerts(fired)
        if (all.isNotEmpty()) alerts.post(all)
    }

    private suspend fun recordHistory(before: UsageSnapshot, after: UsageSnapshot) {
        val now = now()
        var history = _history.value
        for (p in Provider.entries) {
            val usage = after[p].usage ?: continue
            if (before[p].usage === usage) continue // not refreshed this round
            history = history + (p to UsageHistory.append(history[p].orEmpty(), usage, now))
        }
        if (history != _history.value) saveHistory(history)
    }

    private suspend fun saveHistory(history: Map<Provider, List<UsageRecord>>) {
        _history.value = history
        withContext(Dispatchers.IO) { historyStore.saveHistory(history) }
    }

    private suspend fun publish(s: UsageSnapshot) {
        _snapshot.value = s
        persistence.saveSnapshot(s)
        runCatching { onSnapshotChanged(s) }
    }

    /** Stores tokens from a completed sign-in/import and fetches immediately. */
    suspend fun onSignedIn(p: Provider, t: OAuthTokens): UsageSnapshot {
        mutex.withLock {
            tokens.save(p, t)
            publish(_snapshot.value.let { UsageSnapshot(it.providers + (p to ProviderState(p, signedIn = true, accountLabel = t.email))) })
        }
        return refresh(force = true)
    }

    suspend fun signOut(p: Provider) = mutex.withLock {
        tokens.clear(p)
        if (_history.value.containsKey(p)) saveHistory(_history.value - p)
        publish(UsageSnapshot(_snapshot.value.providers + (p to ProviderState(p, signedIn = false))))
    }

    fun tokenOrigin(p: Provider) = tokens.load(p)?.origin
}
