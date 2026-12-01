package cc.holey.aiusagemonitor

import cc.holey.aiusagemonitor.auth.OAuthTokens
import cc.holey.aiusagemonitor.data.DateTimeFormat
import cc.holey.aiusagemonitor.data.DisplayMode
import cc.holey.aiusagemonitor.data.HistoryCodec
import cc.holey.aiusagemonitor.data.HistoryPersistence
import cc.holey.aiusagemonitor.data.ProviderClient
import cc.holey.aiusagemonitor.data.Settings
import cc.holey.aiusagemonitor.data.UsageRepository
import cc.holey.aiusagemonitor.model.Provider
import cc.holey.aiusagemonitor.model.ProviderUsage
import cc.holey.aiusagemonitor.model.UsageHistory
import cc.holey.aiusagemonitor.model.UsageRecord
import cc.holey.aiusagemonitor.model.UsageWindow
import cc.holey.aiusagemonitor.net.UsageApi
import cc.holey.aiusagemonitor.ui.HistoryRange
import cc.holey.aiusagemonitor.ui.UsageFormat
import cc.holey.aiusagemonitor.ui.history.HistoryImageFormat
import cc.holey.aiusagemonitor.ui.history.exportFileName
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

class UsageHistoryTest {
    private val t0 = 1_700_000_000L

    private fun usage(used: Double, at: Long, weekly: Double = 40.0) = ProviderUsage(
        Provider.CLAUDE,
        UsageWindow("five_hour", "5-hour", used, 300, at + 3600),
        UsageWindow("seven_day", "Weekly", weekly, 10080, at + 86_400),
        fetchedAtEpochSec = at,
    )

    @Test fun appendsOnlyChangedReadingsOrHourlyHeartbeat() {
        var records = UsageHistory.append(emptyList(), usage(10.0, t0), t0)
        assertEquals(1, records.size)
        records = UsageHistory.append(records, usage(10.0, t0), t0)           // same fetch again
        records = UsageHistory.append(records, usage(10.0, t0 + 60), t0 + 60) // unchanged; reset time jitters by 60 s
        assertEquals(1, records.size)
        records = UsageHistory.append(records, usage(12.5, t0 + 120), t0 + 120)
        assertEquals(2, records.size)
        records = UsageHistory.append(records, usage(12.5, t0 + 120 + UsageHistory.HEARTBEAT_SEC), t0 + 120 + UsageHistory.HEARTBEAT_SEC)
        assertEquals(3, records.size)
        val newWindow = usage(12.5, t0 + 200 + UsageHistory.HEARTBEAT_SEC).let { it.copy(fiveHour = it.fiveHour!!.copy(resetsAtEpochSec = t0 + 20_000)) }
        records = UsageHistory.append(records, newWindow, newWindow.fetchedAtEpochSec)
        assertEquals(4, records.size)                                          // same percent, but a new window started
    }

    @Test fun trimsOldRecordsAndCapsCount() {
        val old = UsageRecord(t0 - UsageHistory.RETENTION_SEC - 1, emptyList())
        val kept = UsageRecord(t0 - 10, emptyList())
        assertEquals(listOf(kept), UsageHistory.trim(listOf(old, kept), t0))
        val many = (1..UsageHistory.MAX_RECORDS + 5).map { UsageRecord(t0 - 10_000 + it, emptyList()) }
        val trimmed = UsageHistory.trim(many, t0)
        assertEquals(UsageHistory.MAX_RECORDS, trimmed.size)
        assertEquals(many.last(), trimmed.last())
    }

    @Test fun codecRoundTripsAndToleratesGarbage() {
        val history = mapOf(
            Provider.CLAUDE to UsageHistory.append(emptyList(), usage(10.0, t0), t0),
            Provider.GROK to emptyList(),
        )
        assertEquals(history, HistoryCodec.decode(HistoryCodec.encode(history)))
        assertEquals(emptyMap<Provider, List<UsageRecord>>(), HistoryCodec.decode("not json"))
        assertEquals(emptyList<UsageRecord>(), HistoryCodec.decode("""{"v":1,"providers":{"CLAUDE":[{"x":1}],"NOPE":[]}}""")[Provider.CLAUDE])
    }

    @Test fun formatFiltersRangeAndFollowsDisplayMode() {
        var records = UsageHistory.append(emptyList(), usage(10.0, t0 - 3 * 86_400), t0)
        records = UsageHistory.append(records, usage(30.0, t0 - 3600), t0)
        records = UsageHistory.append(records, usage(45.0, t0 - 60), t0)
        val day = UsageFormat.history(Provider.CLAUDE, records, Settings(), HistoryRange.DAY, t0, ZoneOffset.UTC)
        assertEquals(2, day.records.size)
        assertEquals(t0 - 60, day.records.first().epochSec)          // newest first
        assertEquals(55, day.records.first().values.first().displayPercent) // remaining
        assertEquals(listOf("5-hour", "Weekly"), day.series.map { it.label })
        val line = day.series.first().points
        assertEquals(t0 - 86_400, line.first().epochSec)               // 3-day-old reading carried in at the range start
        assertEquals(listOf(0.90f, 0.70f, 0.55f), line.map { it.fraction })
        assertTrue(day.records.first().timeText.isNotBlank())
        assertEquals("2023/11/14 22:13", day.toTimeText)
        assertEquals("2023/11/14 22:12", day.records.first().timeText)

        val used = UsageFormat.history(
            Provider.CLAUDE, records, Settings(displayMode = DisplayMode.USED), HistoryRange.WEEK, t0, ZoneOffset.UTC,
        )
        assertEquals(3, used.records.size)
        assertEquals(45, used.records.first().values.first().displayPercent)
    }

    @Test fun shortRangeCarriesInTheLastEarlierReading() {
        var records = UsageHistory.append(emptyList(), usage(10.0, t0 - 7200), t0)
        records = UsageHistory.append(records, usage(20.0, t0 - 600), t0)
        val half = UsageFormat.history(Provider.CLAUDE, records, Settings(), HistoryRange.HALF_HOUR, t0, ZoneOffset.UTC)
        assertEquals(1, half.records.size)
        val line = half.series.first().points
        assertEquals(listOf(t0 - 1800, t0 - 600), line.map { it.epochSec }) // carried-in point at the range start
        assertEquals(0.90f, line.first().fraction, 0.001f)

        val quiet = UsageFormat.history(Provider.CLAUDE, records.take(1), Settings(), HistoryRange.HOUR, t0, ZoneOffset.UTC)
        assertTrue(quiet.records.isEmpty())
        assertEquals(1, quiet.series.first().points.size)
    }

    @Test fun dateTimeFormatsFollowSetting() {
        val utc = ZoneOffset.UTC
        fun ex(f: DateTimeFormat) = UsageFormat.dateTimeExample(f, t0, utc, java.util.Locale.US)
        assertEquals("2023/11/14 22:13", ex(DateTimeFormat.YMD_SLASH))
        assertEquals("2023-11-14 22:13", ex(DateTimeFormat.YMD_DASH))
        assertEquals("14/11/2023 22:13", ex(DateTimeFormat.DMY))
        assertEquals("11/14/2023 10:13 PM", ex(DateTimeFormat.MDY_12H))
        assertTrue(ex(DateTimeFormat.SYSTEM).isNotBlank())
        val records = UsageHistory.append(emptyList(), usage(10.0, t0 - 60), t0)
        val dmy = UsageFormat.history(Provider.CLAUDE, records, Settings(dateTimeFormat = DateTimeFormat.DMY), HistoryRange.DAY, t0, utc)
        assertEquals("14/11/2023 22:12", dmy.records.first().timeText)
        assertEquals("14/11/2023 22:13", dmy.toTimeText)
    }

    @Test fun exportFileNameIsSafeAndDescriptive() {
        val png = exportFileName(Provider.CLAUDE, "Weekly · Opus", HistoryRange.WEEK, HistoryImageFormat.PNG)
        assertTrue(png, png.matches(Regex("ai-usage-claude-code-weekly-opus-7d-\\d{8}-\\d{4}\\.png")))
        val jpg = exportFileName(Provider.CODEX, null, HistoryRange.HALF_HOUR, HistoryImageFormat.JPG)
        assertTrue(jpg, jpg.matches(Regex("ai-usage-codex-30m-\\d{8}-\\d{4}\\.jpg")))
    }

    private class MemHistory : HistoryPersistence {
        var saved: Map<Provider, List<UsageRecord>> = emptyMap()
        override fun loadHistory() = saved
        override fun saveHistory(history: Map<Provider, List<UsageRecord>>) { saved = history }
    }

    @Test fun repositoryRecordsRefreshesAndClearsOnSignOut() = runTest {
        var nowMs = t0 * 1000
        var used = 10.0
        val store = FakeTokenStore().apply { save(Provider.CLAUDE, OAuthTokens("a", "r", nowMs + 3_600_000)) }
        val history = MemHistory()
        val repo = UsageRepository(
            tokens = store,
            clients = mapOf(Provider.CLAUDE to ProviderClient(UsageApi { _, now -> usage(used, now) }, { it })),
            persistence = MemPersistence(),
            settings = { Settings() },
            alerts = { },
            clockMs = { nowMs },
            historyStore = history,
        )
        repo.refresh(force = true)
        nowMs += 60_000; used = 20.0
        repo.refresh(force = true)
        assertEquals(2, repo.history.value[Provider.CLAUDE]!!.size)
        assertEquals(repo.history.value, history.saved)
        repo.signOut(Provider.CLAUDE)
        assertEquals(null, history.saved[Provider.CLAUDE])
    }
}
