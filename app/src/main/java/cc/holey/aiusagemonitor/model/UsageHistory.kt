package cc.holey.aiusagemonitor.model

import kotlin.math.abs

/** One window's reading inside a [UsageRecord]. */
data class RecordedWindow(
    val id: String,
    val label: String,
    val usedPercent: Double,
    val resetsAtEpochSec: Long?,
)

/** A saved usage reading for one provider, taken from a successful fetch. */
data class UsageRecord(
    val atEpochSec: Long,
    val windows: List<RecordedWindow>,
)

/** Rules for which readings are kept as history. Pure, so it is unit-tested without storage. */
object UsageHistory {
    /** Records older than this are dropped. */
    const val RETENTION_SEC = 30L * 24 * 3600
    /** Hard cap per provider so the file stays small even with heavy use. */
    const val MAX_RECORDS = 2000
    /** An unchanged reading is still recorded this often, so quiet periods show up on the chart. */
    const val HEARTBEAT_SEC = 3600L
    /** Smaller moves than this (in percentage points) count as unchanged. */
    private const val CHANGE_EPSILON = 0.05
    /** Some providers report resets relative to now, so the time jitters; only a bigger move means a new window. */
    private const val RESET_JITTER_SEC = 300L

    fun record(usage: ProviderUsage): UsageRecord = UsageRecord(
        atEpochSec = usage.fetchedAtEpochSec,
        windows = listOfNotNull(usage.fiveHour, usage.weekly).plus(usage.otherWindows)
            .distinctBy { it.id }
            .map { RecordedWindow(it.id, it.label, it.usedPercent, it.resetsAtEpochSec) },
    )

    /**
     * Adds [usage] to [records] (oldest first) when it is a new reading that changed, or when the last record is
     * at least [HEARTBEAT_SEC] old; then trims to [RETENTION_SEC] and [MAX_RECORDS].
     */
    fun append(records: List<UsageRecord>, usage: ProviderUsage, nowEpochSec: Long): List<UsageRecord> {
        val next = record(usage)
        val last = records.lastOrNull()
        val keep = next.windows.isNotEmpty() && (
            last == null ||
                (next.atEpochSec > last.atEpochSec &&
                    (next.atEpochSec - last.atEpochSec >= HEARTBEAT_SEC || changed(last, next)))
            )
        return trim(if (keep) records + next else records, nowEpochSec)
    }

    fun trim(records: List<UsageRecord>, nowEpochSec: Long): List<UsageRecord> =
        records.filter { it.atEpochSec >= nowEpochSec - RETENTION_SEC }.takeLast(MAX_RECORDS)

    private fun changed(a: UsageRecord, b: UsageRecord): Boolean {
        if (a.windows.map { it.id } != b.windows.map { it.id }) return true
        return a.windows.zip(b.windows).any { (x, y) ->
            abs(x.usedPercent - y.usedPercent) >= CHANGE_EPSILON || resetMoved(x.resetsAtEpochSec, y.resetsAtEpochSec)
        }
    }

    private fun resetMoved(a: Long?, b: Long?): Boolean =
        if (a == null || b == null) a != b else abs(a - b) > RESET_JITTER_SEC
}
