package cc.holey.aiusagemonitor

import cc.holey.aiusagemonitor.auth.TokenOrigin
import cc.holey.aiusagemonitor.data.AppLanguage
import cc.holey.aiusagemonitor.data.AppTheme
import cc.holey.aiusagemonitor.data.DateTimeFormat
import cc.holey.aiusagemonitor.data.DisplayMode
import cc.holey.aiusagemonitor.data.ProviderAlertSettings
import cc.holey.aiusagemonitor.data.Settings
import cc.holey.aiusagemonitor.data.WidgetMode
import cc.holey.aiusagemonitor.model.AutoReloadStatus
import cc.holey.aiusagemonitor.model.CreditInfo
import cc.holey.aiusagemonitor.model.Provider
import cc.holey.aiusagemonitor.model.ProviderState
import cc.holey.aiusagemonitor.model.ProviderUsage
import cc.holey.aiusagemonitor.model.RecordedWindow
import cc.holey.aiusagemonitor.model.UsageRecord
import cc.holey.aiusagemonitor.model.UsageWindow
import cc.holey.aiusagemonitor.ui.DashboardUiState
import cc.holey.aiusagemonitor.ui.HistoryRange
import cc.holey.aiusagemonitor.ui.SettingsUiState
import cc.holey.aiusagemonitor.ui.UsageFormat
import cc.holey.aiusagemonitor.ui.UsageHistoryUi
import cc.holey.aiusagemonitor.ui.UsageText
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Deterministic, fictional data for the debug screenshot demo. Nothing here comes from a real account, and nothing
 * is written to preferences, the token store, or the history file. The values pass through the app's own
 * [UsageFormat], so the screens show exactly what the release app would show for the same readings.
 */
object DemoFixtures {
    val ZONE: ZoneId = ZoneId.of("Asia/Taipei")
    /** Fixed screenshot clock: 2026-06-15 09:41:00 Asia/Taipei. */
    val REFERENCE_TIME: Long = ZonedDateTime.of(2026, 6, 15, 9, 41, 0, 0, ZONE).toEpochSecond()
    private const val ACCOUNT = "alex@example.com"
    private const val FIVE_HOUR_MIN = 300
    private const val WEEK_MIN = 10080
    private const val DAY_MIN = 1440

    private val now get() = REFERENCE_TIME
    private fun inSec(d: Int = 0, h: Int = 0, m: Int = 0) = now + d * 86400L + h * 3600L + m * 60L

    fun settings(language: AppLanguage, theme: AppTheme) = Settings(
        backgroundRefreshMinutes = 30,
        displayMode = DisplayMode.REMAINING,
        providerOrder = Provider.entries.toList(),
        language = language,
        theme = theme,
        widgetMode = WidgetMode.PROGRESS_BAR,
        widgetProviders = setOf(Provider.CLAUDE, Provider.CODEX, Provider.GROK),
        providerAlerts = Provider.entries.associateWith { ProviderAlertSettings() } +
            (Provider.CLAUDE to ProviderAlertSettings(lowUsageThresholdPercent = 25)),
        dateTimeFormat = DateTimeFormat.YMD_SLASH,
        statusNotificationEnabled = true,
    )

    private fun state(provider: Provider, usage: ProviderUsage) =
        ProviderState(provider, signedIn = true, accountLabel = ACCOUNT, usage = usage, lastAttemptEpochSec = usage.fetchedAtEpochSec)

    val providers: Map<Provider, ProviderState> = mapOf(
        Provider.CLAUDE to state(
            Provider.CLAUDE,
            ProviderUsage(
                provider = Provider.CLAUDE,
                // 64% used with 2h 06m left of 5 h: on pace to run out before the reset.
                fiveHour = UsageWindow("five_hour", "5-hour", 64.0, FIVE_HOUR_MIN, inSec(h = 2, m = 6)),
                weekly = UsageWindow("seven_day", "Weekly", 41.0, WEEK_MIN, inSec(d = 2, h = 5)),
                otherWindows = listOf(UsageWindow("seven_day_opus", "Weekly · Opus", 58.0, WEEK_MIN, inSec(d = 2, h = 5))),
                credits = CreditInfo(used = 6.32, limit = 100.0, currency = "USD", enabled = true),
                autoReload = AutoReloadStatus.ENABLED,
                planType = "max",
                fetchedAtEpochSec = now - 60,
            ),
        ),
        Provider.CODEX to state(
            Provider.CODEX,
            ProviderUsage(
                provider = Provider.CODEX,
                fiveHour = UsageWindow("five_hour", "5-hour", 22.0, FIVE_HOUR_MIN, inSec(h = 3, m = 40)),
                weekly = UsageWindow("weekly", "Weekly", 47.0, WEEK_MIN, inSec(d = 4, h = 2)),
                credits = CreditInfo(balance = 715.0),
                planType = "plus",
                fetchedAtEpochSec = now - 60,
            ),
        ),
        Provider.GEMINI to state(
            Provider.GEMINI,
            ProviderUsage(
                provider = Provider.GEMINI,
                fiveHour = null,
                weekly = null,
                otherWindows = listOf(
                    UsageWindow("gemini:gemini-2.5-pro", "Gemini 2.5 Pro", 35.0, DAY_MIN, inSec(h = 14, m = 19)),
                    UsageWindow("gemini:gemini-2.5-flash", "Gemini 2.5 Flash", 12.0, DAY_MIN, inSec(h = 14, m = 19)),
                    UsageWindow("gemini:gemini-2.5-flash-lite", "Gemini 2.5 Flash-Lite", 3.0, DAY_MIN, inSec(h = 14, m = 19)),
                ),
                planType = "Standard",
                fetchedAtEpochSec = now - 120,
            ),
        ),
        Provider.GROK to state(
            Provider.GROK,
            ProviderUsage(
                provider = Provider.GROK,
                fiveHour = null,
                weekly = UsageWindow("weekly", "Weekly", 28.0, WEEK_MIN, inSec(d = 5, h = 11)),
                credits = CreditInfo(balance = 14.46, used = 0.0, limit = 50.0, currency = "USD", enabled = true),
                autoReload = AutoReloadStatus.DISABLED,
                planType = "supergrok",
                fetchedAtEpochSec = now - 60,
            ),
        ),
    )

    fun dashboard(settings: Settings, locale: Locale, text: UsageText = UsageText.English) = DashboardUiState(
        cards = settings.providerOrder.map {
            UsageFormat.card(providers.getValue(it), TokenOrigin.SIGN_IN, settings, now, ZONE, locale, text)
        },
        isRefreshing = false,
        lastUpdatedEpochSec = now - 60,
        nowEpochSec = now,
        displayMode = settings.displayMode,
    )

    fun settingsUi(settings: Settings) = SettingsUiState(settings)

    /**
     * Twenty-four hours of Claude readings every 20 minutes: the 5-hour window climbs and resets every five hours
     * while the weekly window rises slowly, ending at the dashboard's current values.
     */
    fun claudeHistory(): List<UsageRecord> {
        val step = 20 * 60L
        val count = (26 * 3600L / step).toInt()
        val fiveHourReset = inSec(h = 2, m = 6)
        val weeklyReset = inSec(d = 2, h = 5)
        val windowSec = FIVE_HOUR_MIN * 60L
        // Used % each earlier 5-hour window reached by its reset, newest first; the current window ends at 64%.
        val peaks = listOf(72.0, 45.0, 88.0, 30.0, 61.0, 52.0)
        val currentElapsed = windowSec - (fiveHourReset - now)
        return (count downTo 0).map { i ->
            val at = now - 60 - i * step
            val fiveResetAt = at + Math.floorMod(fiveHourReset - at, windowSec)
            val windowsBack = ((fiveHourReset - fiveResetAt) / windowSec).toInt()
            val elapsed = windowSec - (fiveResetAt - at)
            val fiveUsed = if (windowsBack == 0) 64.0 * elapsed / currentElapsed
            else peaks[(windowsBack - 1) % peaks.size] * elapsed / windowSec
            val weeklyUsed = 41.0 - i * 0.35
            val opusUsed = 58.0 - i * 0.5
            UsageRecord(
                atEpochSec = at,
                windows = listOf(
                    RecordedWindow("five_hour", "5-hour", (fiveUsed.coerceIn(0.0, 100.0) * 10).roundToInt() / 10.0, fiveResetAt),
                    RecordedWindow("seven_day", "Weekly", weeklyUsed.coerceAtLeast(0.0), weeklyReset),
                    RecordedWindow("seven_day_opus", "Weekly · Opus", opusUsed.coerceAtLeast(0.0), weeklyReset),
                ),
            )
        }
    }

    fun history(settings: Settings, locale: Locale, text: UsageText = UsageText.English): UsageHistoryUi =
        UsageFormat.history(Provider.CLAUDE, claudeHistory(), settings, HistoryRange.DAY, now, ZONE, locale, text)
}
