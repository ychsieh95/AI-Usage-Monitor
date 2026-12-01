package cc.holey.aiusagemonitor.model

/** The two AI coding subscriptions this app monitors. */
enum class Provider(val displayName: String) {
    CLAUDE("Claude Code"),
    CODEX("Codex"),
    GEMINI("Gemini"),
    GROK("Grok"),
}

/**
 * One rate-limit window as reported by the provider.
 *
 * [usedPercent] is 0–100 as reported upstream; [remainingPercent] is derived.
 * [resetsAtEpochSec] is null when the provider has not started the window yet.
 */
data class UsageWindow(
    val id: String,
    val label: String,
    val usedPercent: Double,
    val windowMinutes: Int?,
    val resetsAtEpochSec: Long?,
) {
    val remainingPercent: Double get() = (100.0 - usedPercent).coerceIn(0.0, 100.0)
}

enum class AutoReloadStatus { ENABLED, DISABLED, UNKNOWN }

/**
 * Pay-as-you-go credit state.
 *
 * - Codex: [balance] is the prepaid credit balance; [unlimited] mirrors the API flag.
 * - Claude: "extra usage" — [used] is spend this cycle, [limit] the monthly cap, [enabled] whether extra usage is on.
 */
data class CreditInfo(
    val balance: Double? = null,
    val used: Double? = null,
    val limit: Double? = null,
    val currency: String? = null,
    val unlimited: Boolean = false,
    val enabled: Boolean? = null,
) {
    val usedFraction: Double?
        get() = if (used != null && limit != null && limit > 0) (used / limit).coerceIn(0.0, 1.0) else null
}

data class ProviderUsage(
    val provider: Provider,
    val fiveHour: UsageWindow?,
    val weekly: UsageWindow?,
    val otherWindows: List<UsageWindow> = emptyList(),
    val credits: CreditInfo? = null,
    val autoReload: AutoReloadStatus = AutoReloadStatus.UNKNOWN,
    val planType: String? = null,
    val limitReached: Boolean? = null,
    val fetchedAtEpochSec: Long,
)

enum class UsageErrorKind {
    /** Token rejected and could not be renewed — user must sign in again. */
    AUTH_EXPIRED,
    NETWORK,
    RATE_LIMITED,
    SERVER,
    PARSE,
    /** Signed in, but the provider doesn't serve this quota for the account type (e.g. Gemini personal accounts). */
    UNSUPPORTED_ACCOUNT,
    UNKNOWN,
}

data class UsageError(
    val kind: UsageErrorKind,
    val message: String,
    val atEpochSec: Long,
    /** For [UsageErrorKind.RATE_LIMITED]: don't call the provider again before this time. */
    val retryAfterEpochSec: Long? = null,
)

/** Everything the app knows about one provider right now. [usage] is the last good reading, kept across errors. */
data class ProviderState(
    val provider: Provider,
    val signedIn: Boolean,
    val accountLabel: String? = null,
    val usage: ProviderUsage? = null,
    val error: UsageError? = null,
    val lastAttemptEpochSec: Long? = null,
)

data class UsageSnapshot(
    val providers: Map<Provider, ProviderState>,
) {
    operator fun get(provider: Provider): ProviderState =
        providers[provider] ?: ProviderState(provider, signedIn = false)

    companion object {
        val EMPTY = UsageSnapshot(Provider.entries.associateWith { ProviderState(it, signedIn = false) })
    }
}
