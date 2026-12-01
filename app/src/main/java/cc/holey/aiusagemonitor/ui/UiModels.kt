package cc.holey.aiusagemonitor.ui

import cc.holey.aiusagemonitor.auth.TokenOrigin
import cc.holey.aiusagemonitor.data.DisplayMode
import cc.holey.aiusagemonitor.data.Settings
import cc.holey.aiusagemonitor.model.AutoReloadStatus
import cc.holey.aiusagemonitor.model.Provider
import cc.holey.aiusagemonitor.model.UsageErrorKind

/*
 * ===== UI CONTRACT =====
 * Everything a screen or widget needs, already computed. UI code must not reach into
 * data/, auth/, net/ or parse/ — read these models and call MainViewModel actions only.
 */

data class DashboardUiState(
    val cards: List<ProviderCardUi>,
    val isRefreshing: Boolean,
    /** Newest successful fetch across providers, or null if never. */
    val lastUpdatedEpochSec: Long?,
    /** Ticks every 15 s so countdowns stay fresh; pass to [UsageFormat] helpers if recomputing. */
    val nowEpochSec: Long,
    val displayMode: DisplayMode,
)

enum class CardStatus {
    /** Not signed in — show a sign-in call to action. */
    SIGNED_OUT,
    /** Signed in but no reading yet. */
    LOADING,
    OK,
    /** Showing last good data while the latest attempt failed ([ProviderCardUi.error] set). */
    STALE,
    /** Failed and there is no data to show. */
    ERROR,
}

enum class Severity { NORMAL, WARNING, CRITICAL, EXHAUSTED }

data class ProviderCardUi(
    val provider: Provider,
    val status: CardStatus,
    /** e.g. user e-mail when known. */
    val accountLabel: String?,
    /** e.g. "Max", "Pro", "Plus". */
    val planLabel: String?,
    /** IMPORTED tokens share the desktop session — show a subtle badge. */
    val tokenOrigin: TokenOrigin?,
    val fiveHour: WindowUi?,
    val weekly: WindowUi?,
    /** Model-/feature-scoped windows (Claude "Weekly · Opus", Codex additional limits, Gemini per-model quotas). */
    val otherWindows: List<WindowUi>,
    /**
     * What to render as the card's big meters — use this rather than fiveHour/weekly directly.
     * Claude/Codex: [5-hour, Weekly]. Grok: [Weekly]. Gemini: up to 3 per-model quotas (Pro, Flash, Flash-Lite).
     */
    val primaryWindows: List<WindowUi>,
    /** Everything else, for a collapsible "More limits" section. */
    val secondaryWindows: List<WindowUi>,
    val credits: CreditsUi?,
    val autoReload: AutoReloadStatus,
    /** True when the provider says a limit is currently hit. */
    val limitReached: Boolean,
    val error: ErrorUi?,
    val fetchedAtEpochSec: Long?,
    /** "Updated 2m ago" */
    val fetchedAgoText: String?,
    /** User-chosen card accent as 0xAARRGGBB, or null for the provider's default accent. */
    val accentArgb: Long? = null,
)

data class WindowUi(
    val id: String,
    val label: String,
    val usedPercent: Double,
    val remainingPercent: Double,
    /** The number to show big, per [DisplayMode] (remaining or used), rounded. */
    val displayPercent: Int,
    /** 0f..1f bar fill matching [displayPercent]. */
    val displayFraction: Float,
    val severity: Severity,
    val resetsAtEpochSec: Long?,
    /** "Resets in 2h 14m", "Resets soon", or "Not started". */
    val resetText: String,
    /** Fraction 0..1 of the window's time that has elapsed, when known (for a time marker on the bar). */
    val elapsedFraction: Float?,
    /**
     * Where to draw the even-pace dot on the bar, matching [displayFraction]: the elapsed fraction in
     * Used mode, and 1 − elapsed in Remaining mode. A bar past the dot (Used) or short of it (Remaining)
     * means usage is running faster than an even pace. Null when the window timing is unknown.
     */
    val paceMarkerFraction: Float? = null,
    /** [elapsedFraction] as a rounded percent, for the dot's explanation dialog and accessibility description. */
    val elapsedPercent: Int? = null,
    /** True when the current burn rate would exhaust the window before it resets. */
    val onPaceToRunOut: Boolean,
    /** "At this pace: runs out in ~1h 05m" — only when [onPaceToRunOut]. */
    val paceText: String?,
)

data class CreditsUi(
    /** Headline, e.g. "715.00 credits", "$6.32 of $100.00", "$14.46 balance", "Unlimited". */
    val primaryText: String,
    /** e.g. "Extra usage on", "Extra usage off", "No credits", "On-demand $0.00 of $50.00". */
    val secondaryText: String?,
    /** For Claude spend-vs-cap meter; null when not a capped amount. */
    val usedFraction: Float?,
)

data class ErrorUi(
    val kind: UsageErrorKind,
    val message: String,
    /** Show a "Sign in again" action instead of "Retry". */
    val needsReauth: Boolean,
    /** Account type not served (e.g. Gemini personal accounts) — show the message, offer "Sign out", no retry. */
    val unsupported: Boolean = false,
    /** Local time of the next automatic attempt while rate limited, e.g. "14:32"; null when not waiting. */
    val retryAtText: String? = null,
)

/** Sign-in flow. Only one provider signs in at a time. */
sealed interface SignInState {
    data object Idle : SignInState

    /**
     * Browser step. UI should open [authorizeUrl] (MainViewModel emits [UiEvent.OpenUrl] once automatically)
     * and offer a text field:
     * - CLAUDE: required — user pastes the `code#state` shown on the callback page.
     * - CODEX: optional fallback — completes automatically via localhost callback; paste the
     *   final browser URL only if it didn't.
     */
    data class AwaitingBrowser(
        val provider: Provider,
        val authorizeUrl: String,
        val pasteRequired: Boolean,
        val pasteHint: String,
    ) : SignInState

    /**
     * Device-code step (Codex). Show [userCode] large with a copy button and an "Open sign-in page"
     * button that copies the code and opens [verificationUrl]. The app polls in the background and
     * finishes by itself when the user returns; there is nothing to paste. [expiresAtEpochSec] is for a countdown.
     * Offer "Use browser redirect instead" → `vm.beginBrowserSignIn(provider)` as a small secondary action.
     */
    data class AwaitingDeviceCode(
        val provider: Provider,
        val verificationUrl: String,
        val userCode: String,
        val expiresAtEpochSec: Long,
    ) : SignInState

    data class Exchanging(val provider: Provider) : SignInState
    data class Failed(val provider: Provider, val message: String) : SignInState
}

sealed interface UiEvent {
    data class OpenUrl(val url: String) : UiEvent
    data class Message(val text: String) : UiEvent
    data class SignedIn(val provider: Provider) : UiEvent
}

/** Time span shown in the usage history sheet. */
enum class HistoryRange(val seconds: Long) {
    HALF_HOUR(1800),
    HOUR(3600),
    HALF_DAY(12L * 3600),
    DAY(24L * 3600),
    WEEK(7L * 24 * 3600),
    MONTH(30L * 24 * 3600),
}

/** Usage history for one provider, already filtered to [range] and converted to [displayMode]. */
data class UsageHistoryUi(
    val provider: Provider,
    val range: HistoryRange,
    val displayMode: DisplayMode,
    /** Start and end of the chart's time axis. */
    val fromEpochSec: Long,
    val toEpochSec: Long,
    /** [toEpochSec] in the user's date-time format, for the chart caption. */
    val toTimeText: String = "",
    /**
     * One chart line per window seen in the range, primary windows first. Records are saved only on change (or
     * hourly), so each line starts with the last earlier reading carried in at [fromEpochSec] when there is one.
     */
    val series: List<HistorySeriesUi>,
    /** Records inside the range only, newest first. May be empty while [series] still has a carried-in reading. */
    val records: List<HistoryRecordUi>,
)

data class HistorySeriesUi(
    val id: String,
    val label: String,
    /** Oldest first. */
    val points: List<HistoryPointUi>,
)

data class HistoryPointUi(
    val epochSec: Long,
    /** 0f..1f on the chart's vertical axis, matching the display mode. */
    val fraction: Float,
)

data class HistoryRecordUi(
    val epochSec: Long,
    /** Local date and time in the user's [DateTimeFormat] setting, e.g. "2026/11/20 13:27". */
    val timeText: String,
    val values: List<HistoryValueUi>,
)

data class HistoryValueUi(
    val label: String,
    /** Rounded percent per display mode (remaining or used). */
    val displayPercent: Int,
)

/** For the settings screen: current values plus allowed choices. */
data class SettingsUiState(
    val settings: Settings,
    val foregroundChoicesSec: List<Int> = Settings.FOREGROUND_CHOICES,
    val backgroundChoicesMin: List<Int> = Settings.BACKGROUND_CHOICES,
    val thresholdRange: IntRange = Settings.THRESHOLD_RANGE,
)
