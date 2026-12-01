package cc.holey.aiusagemonitor

import android.app.Application
import android.content.Context
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import cc.holey.aiusagemonitor.auth.ClaudeOAuth
import cc.holey.aiusagemonitor.auth.CodexOAuth
import cc.holey.aiusagemonitor.auth.GeminiOAuth
import cc.holey.aiusagemonitor.auth.GrokOAuth
import cc.holey.aiusagemonitor.auth.KeystoreTokenStore
import cc.holey.aiusagemonitor.data.FileHistoryPersistence
import cc.holey.aiusagemonitor.data.PrefsSnapshotPersistence
import cc.holey.aiusagemonitor.data.ProviderClient
import cc.holey.aiusagemonitor.data.SettingsStore
import cc.holey.aiusagemonitor.data.UsageRepository
import cc.holey.aiusagemonitor.model.Provider
import cc.holey.aiusagemonitor.net.ClaudeUsageApi
import cc.holey.aiusagemonitor.net.CodexUsageApi
import cc.holey.aiusagemonitor.net.GeminiUsageApi
import cc.holey.aiusagemonitor.net.GrokUsageApi
import cc.holey.aiusagemonitor.net.Http
import cc.holey.aiusagemonitor.notify.UsageNotifier
import cc.holey.aiusagemonitor.ui.notification.StatusNotification
import cc.holey.aiusagemonitor.ui.widget.UsageWidgetUpdater
import cc.holey.aiusagemonitor.work.RefreshScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Manual dependency graph; one per process. */
class AppGraph private constructor(context: Context) {
    val appContext: Context = context.applicationContext
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val http = Http.client(appContext)
    val settingsStore = SettingsStore(appContext)
    val tokenStore = KeystoreTokenStore(appContext)
    val claudeOAuth = ClaudeOAuth(http)
    val codexOAuth = CodexOAuth(http, awaitSignInReady = {
        ProcessLifecycleOwner.get().lifecycle.currentStateFlow.first {
            it.isAtLeast(Lifecycle.State.STARTED)
        }
    })
    val geminiOAuth = GeminiOAuth(http)
    val grokOAuth = GrokOAuth(http)
    val notifier = UsageNotifier(appContext)
    val repository = UsageRepository(
        tokens = tokenStore,
        clients = mapOf(
            Provider.CLAUDE to ProviderClient(ClaudeUsageApi(http), claudeOAuth::refresh),
            Provider.CODEX to ProviderClient(CodexUsageApi(http), codexOAuth::refresh),
            Provider.GEMINI to ProviderClient(GeminiUsageApi(http), geminiOAuth::refresh),
            Provider.GROK to ProviderClient(GrokUsageApi(http), grokOAuth::refresh),
        ),
        persistence = PrefsSnapshotPersistence(appContext),
        settings = { settingsStore.settings.value },
        alerts = notifier,
        onSnapshotChanged = {
            UsageWidgetUpdater.updateAll(appContext)
            StatusNotification.update(appContext)
        },
        historyStore = FileHistoryPersistence(appContext),
    )

    companion object {
        @Volatile private var instance: AppGraph? = null
        fun get(context: Context): AppGraph =
            instance ?: synchronized(this) { instance ?: AppGraph(context).also { instance = it } }
    }
}

/** Process-name suffix of the debug-only screenshot demo (see `app/src/debug/AndroidManifest.xml`). */
const val SCREENSHOT_PROCESS_SUFFIX = ":screenshot"

class UsageMonitorApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // The debug-only screenshot demo runs in its own process with fictional data; it must not read tokens,
        // poll providers, post notifications, or schedule work. Release builds never start this process.
        if (getProcessName().endsWith(SCREENSHOT_PROCESS_SUFFIX)) return
        val graph = AppGraph.get(this)
        graph.notifier.createChannel()
        StatusNotification.createChannel(this)
        // Restores the always-on notification whenever the process starts (including WorkManager wake-ups).
        StatusNotification.update(this)
        RefreshScheduler.apply(this, graph.settingsStore.settings.value.backgroundRefreshMinutes)
        graph.scope.launch {
            graph.settingsStore.settings.map { it.backgroundRefreshMinutes }.distinctUntilChanged().drop(1)
                .collect { RefreshScheduler.apply(this@UsageMonitorApp, it) }
        }
        graph.scope.launch {
            graph.settingsStore.settings.map {
                listOf(it.displayMode, it.providerOrder, it.widgetMode, it.widgetProviders, it.widgetOpacityPercent, it.language)
            }
                .distinctUntilChanged().drop(1).collect {
                    UsageWidgetUpdater.updateAll(this@UsageMonitorApp)
                }
        }
        graph.scope.launch {
            graph.settingsStore.settings.map {
                listOf(it.statusNotificationEnabled, it.displayMode, it.providerOrder, it.language)
            }
                .distinctUntilChanged().drop(1).collect {
                    StatusNotification.update(this@UsageMonitorApp)
                }
        }
        ProcessLifecycleOwner.get().lifecycle.addObserver(ForegroundPoller(graph))
    }
}

/** Polls while any activity is visible; WorkManager covers the background. */
private class ForegroundPoller(private val graph: AppGraph) : DefaultLifecycleObserver {
    private var job: Job? = null

    override fun onStart(owner: LifecycleOwner) {
        job?.cancel()
        // Picks up a notification permission granted from system settings while the app was away.
        StatusNotification.update(graph.appContext)
        job = graph.scope.launch {
            // Coming back to the app refreshes anything older than the 25 s minimum…
            graph.repository.refresh(force = false)
            // …then each provider is polled on its own interval; a short tick keeps each one close to schedule.
            while (isActive) {
                delay(POLL_TICK_MS)
                val settings = graph.settingsStore.settings.value
                graph.repository.refresh(force = false) { settings.foregroundSeconds(it).toLong() }
            }
        }
    }

    override fun onStop(owner: LifecycleOwner) {
        job?.cancel(); job = null
    }

    private companion object {
        const val POLL_TICK_MS = 5_000L
    }
}
