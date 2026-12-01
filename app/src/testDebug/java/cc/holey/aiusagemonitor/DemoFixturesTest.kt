package cc.holey.aiusagemonitor

import cc.holey.aiusagemonitor.data.AppLanguage
import cc.holey.aiusagemonitor.data.AppTheme
import cc.holey.aiusagemonitor.model.Provider
import cc.holey.aiusagemonitor.ui.CardStatus
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DemoFixturesTest {
    private val settings = DemoFixtures.settings(AppLanguage.EN_US, AppTheme.LIGHT)

    @Test
    fun dashboardShowsEveryProviderSignedInWithFictionalAccounts() {
        val cards = DemoFixtures.dashboard(settings, Locale.US).cards
        assertEquals(Provider.entries.toList(), cards.map { it.provider })
        assertTrue(cards.all { it.status == CardStatus.OK })
        assertTrue(cards.all { it.accountLabel!!.endsWith("@example.com") })
    }

    @Test
    fun claudeFiveHourWindowShowsTheBurnRateWarning() {
        val claude = DemoFixtures.dashboard(settings, Locale.US).cards.first { it.provider == Provider.CLAUDE }
        val fiveHour = claude.fiveHour!!
        assertEquals(36, fiveHour.displayPercent)
        assertTrue(fiveHour.onPaceToRunOut)
    }

    @Test
    fun historyCoversTheDayAndEndsAtTheDashboardReading() {
        val records = DemoFixtures.claudeHistory()
        assertTrue(records.zipWithNext().all { (a, b) -> a.atEpochSec < b.atEpochSec })
        assertTrue(records.last().atEpochSec <= DemoFixtures.REFERENCE_TIME)
        assertTrue(records.flatMap { it.windows }.all { it.usedPercent in 0.0..100.0 })
        assertEquals(64.0, records.last().windows.first { it.id == "five_hour" }.usedPercent, 1.0)
        val history = DemoFixtures.history(settings, Locale.US)
        assertTrue(history.records.isNotEmpty())
        assertEquals(listOf("five_hour", "seven_day", "seven_day_opus"), history.series.map { it.id })
    }
}
