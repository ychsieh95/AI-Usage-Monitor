package cc.holey.aiusagemonitor.notify

import cc.holey.aiusagemonitor.data.Settings
import cc.holey.aiusagemonitor.data.ProviderAlertSettings
import cc.holey.aiusagemonitor.model.Provider
import cc.holey.aiusagemonitor.model.ProviderUsage
import cc.holey.aiusagemonitor.model.UsageWindow

sealed interface UsageAlert {
    val provider: Provider
    val window: UsageWindow
    val key: String

    data class LowRemaining(override val provider: Provider, override val window: UsageWindow, override val key: String) : UsageAlert
    data class WindowReset(override val provider: Provider, override val window: UsageWindow, override val key: String) : UsageAlert
}

/**
 * Decides which notifications a new reading should raise. Pure: the caller persists [Result.firedKeys].
 * Each alert fires at most once per window cycle (cycle = reset time bucketed to 10 minutes,
 * because Codex's reported reset time jitters by a second or two between calls).
 */
object AlertEvaluator {
    private const val CYCLE_BUCKET_SEC = 600L
    private const val MAX_KEYS = 64

    data class Result(val alerts: List<UsageAlert>, val firedKeys: Set<String>)

    fun evaluate(
        previous: ProviderUsage?,
        current: ProviderUsage,
        settings: Settings,
        firedKeys: Set<String>,
        nowEpochSec: Long,
    ): Result {
        val alerts = mutableListOf<UsageAlert>()
        val fired = LinkedHashSet(firedKeys)
        val providerSettings = settings.providerAlerts[current.provider] ?: ProviderAlertSettings(
            settings.lowUsageAlertEnabled,
            settings.lowUsageThresholdPercent,
            settings.resetAlertEnabled,
        )

        for ((prevWin, curWin) in pairs(previous, current)) {
            if (providerSettings.lowUsageAlertEnabled && curWin.remainingPercent <= providerSettings.lowUsageThresholdPercent) {
                val key = "low:${current.provider}:${curWin.id}:${cycle(curWin)}"
                if (fired.add(key)) alerts += UsageAlert.LowRemaining(current.provider, curWin, key)
            }
            if (providerSettings.resetAlertEnabled && prevWin != null && didReset(prevWin, curWin, nowEpochSec)) {
                val key = "reset:${current.provider}:${curWin.id}:${cycle(prevWin)}"
                if (fired.add(key)) alerts += UsageAlert.WindowReset(current.provider, curWin, key)
            }
        }
        return Result(alerts, fired.toList().takeLast(MAX_KEYS).toSet())
    }

    private fun pairs(previous: ProviderUsage?, current: ProviderUsage): List<Pair<UsageWindow?, UsageWindow>> =
        listOfNotNull(
            current.fiveHour?.let { previous?.fiveHour to it },
            current.weekly?.let { previous?.weekly to it },
        )

    /** A window reset if its old reset time has passed and usage dropped (or a new cycle started). */
    internal fun didReset(prev: UsageWindow, cur: UsageWindow, now: Long): Boolean {
        val prevReset = prev.resetsAtEpochSec ?: return false
        if (prev.usedPercent < 1.0) return false
        if (now < prevReset - 60) return false
        val newCycle = cur.resetsAtEpochSec == null || cur.resetsAtEpochSec > prevReset + CYCLE_BUCKET_SEC
        return cur.usedPercent < prev.usedPercent && (newCycle || cur.usedPercent < 1.0)
    }

    private fun cycle(w: UsageWindow) = w.resetsAtEpochSec?.let { (it + CYCLE_BUCKET_SEC / 2) / CYCLE_BUCKET_SEC } ?: "none"
}
