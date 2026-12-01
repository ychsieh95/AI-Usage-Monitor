package cc.holey.aiusagemonitor

import cc.holey.aiusagemonitor.data.DisplayMode
import cc.holey.aiusagemonitor.data.Settings
import cc.holey.aiusagemonitor.model.CreditInfo
import cc.holey.aiusagemonitor.model.Provider
import cc.holey.aiusagemonitor.model.ProviderState
import cc.holey.aiusagemonitor.model.ProviderUsage
import cc.holey.aiusagemonitor.model.UsageWindow
import cc.holey.aiusagemonitor.notify.AlertEvaluator
import cc.holey.aiusagemonitor.notify.UsageAlert
import cc.holey.aiusagemonitor.ui.Severity
import cc.holey.aiusagemonitor.ui.UsageFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertAndFormatTest {
    private val now = 1_000_000L
    private val settings = Settings(lowUsageThresholdPercent = 20)

    private fun win(used: Double, resetsAt: Long?, id: String = "five_hour", minutes: Int = 300) =
        UsageWindow(id, "5-hour", used, minutes, resetsAt)

    private fun usage(five: UsageWindow?, weekly: UsageWindow? = null) =
        ProviderUsage(Provider.CODEX, five, weekly, fetchedAtEpochSec = now)

    @Test fun lowAlertFiresOncePerCycle() {
        val cur = usage(win(85.0, now + 3600))
        val r1 = AlertEvaluator.evaluate(null, cur, settings, emptySet(), now)
        assertEquals(1, r1.alerts.size)
        assertTrue(r1.alerts[0] is UsageAlert.LowRemaining)
        // Same cycle, reset time jittered by 2 s → no repeat.
        val r2 = AlertEvaluator.evaluate(cur, usage(win(90.0, now + 3602)), settings, r1.firedKeys, now + 60)
        assertTrue(r2.alerts.isEmpty())
        // Next cycle → fires again.
        val r3 = AlertEvaluator.evaluate(cur, usage(win(85.0, now + 3600 + 18000)), settings, r2.firedKeys, now + 4000)
        assertEquals(1, r3.alerts.count { it is UsageAlert.LowRemaining })
    }

    @Test fun resetDetected() {
        val prev = usage(win(60.0, now))
        val cur = usage(win(0.0, null))
        val r = AlertEvaluator.evaluate(prev, cur, settings, emptySet(), now + 30)
        assertEquals(listOf(UsageAlert.WindowReset::class), r.alerts.map { it::class })
    }

    @Test fun noResetBeforeResetTime() {
        val prev = usage(win(60.0, now + 3600))
        val r = AlertEvaluator.evaluate(prev, usage(win(10.0, now + 3600)), settings, emptySet(), now)
        assertTrue(r.alerts.isEmpty())
    }

    @Test fun alertsRespectToggles() {
        val r = AlertEvaluator.evaluate(null, usage(win(99.0, now + 10)), settings.copy(lowUsageAlertEnabled = false), emptySet(), now)
        assertTrue(r.alerts.isEmpty())
    }

    @Test fun windowFormattingAndPace() {
        // 2h into a 5h window with 60% used → runs out in ~1h20m, before the 3h reset.
        val w = UsageFormat.window(win(60.0, now + 3 * 3600), settings, now)
        assertEquals(40, w.displayPercent)
        assertEquals(Severity.WARNING, w.severity)
        assertEquals("Resets in 3h 00m", w.resetText)
        assertEquals(0.4f, w.elapsedFraction!!, 0.001f)
        assertEquals(40, w.elapsedPercent)
        // Remaining mode: an even pace at 40% elapsed leaves 60%, so the dot sits at 0.6.
        assertEquals(0.6f, w.paceMarkerFraction!!, 0.001f)
        assertTrue(w.onPaceToRunOut)
        assertEquals("At this pace: runs out in ~1h 20m", w.paceText)

        val used = UsageFormat.window(win(10.0, now + 4 * 3600), settings.copy(displayMode = DisplayMode.USED), now)
        assertEquals(10, used.displayPercent)
        assertFalse(used.onPaceToRunOut)
        // Used mode: 1h into a 5h window → the dot sits at 20% used.
        assertEquals(0.2f, used.paceMarkerFraction!!, 0.001f)
        assertEquals(null, UsageFormat.window(win(0.0, null), settings, now).paceMarkerFraction)
        assertEquals(Severity.EXHAUSTED, UsageFormat.window(win(100.0, null), settings, now).severity)
        assertEquals("Not started", UsageFormat.window(win(0.0, null), settings, now).resetText)
    }

    @Test fun cardAccentFollowsProviderColorSetting() {
        val state = ProviderState(Provider.CODEX, signedIn = true, usage = usage(win(10.0, null)))
        assertNull(UsageFormat.card(state, null, settings, now).accentArgb)
        val custom = settings.copy(providerColors = mapOf(Provider.CODEX to 0xFFC0392B))
        assertEquals(0xFFC0392B, UsageFormat.card(state, null, custom, now).accentArgb)
        assertNull(UsageFormat.card(state.copy(provider = Provider.GROK), null, custom, now).accentArgb)
    }

    @Test fun rateLimitedCardShowsRetryTime() {
        val error = cc.holey.aiusagemonitor.model.UsageError(
            cc.holey.aiusagemonitor.model.UsageErrorKind.RATE_LIMITED, "Rate limited by the usage service.", now, retryAfterEpochSec = now + 300,
        )
        val state = ProviderState(Provider.CODEX, signedIn = true, usage = usage(win(10.0, null)), error = error)
        val card = UsageFormat.card(state, null, settings, now, java.time.ZoneOffset.UTC)
        assertEquals("13:51", card.error!!.retryAtText) // 1_000_300 s after the epoch is 13:51 UTC
        val twelveHour = settings.copy(dateTimeFormat = cc.holey.aiusagemonitor.data.DateTimeFormat.MDY_12H)
        assertEquals("1:51 PM", UsageFormat.card(state, null, twelveHour, now, java.time.ZoneOffset.UTC, java.util.Locale.US).error!!.retryAtText)
        assertNull(UsageFormat.card(state, null, settings, now + 301).error!!.retryAtText) // wait is over
    }

        @Test fun creditsText() {
        val codex = UsageFormat.credits(Provider.CODEX, CreditInfo(balance = 1715.0, enabled = true))
        assertEquals("1,715.00 credits", codex.primaryText)
        assertNull(codex.usedFraction)
        val claude = UsageFormat.credits(Provider.CLAUDE, CreditInfo(used = 6.32, limit = 100.0, currency = "USD", enabled = true))
        assertEquals("$6.32 of $100.00", claude.primaryText)
        assertEquals("Extra usage on", claude.secondaryText)
        assertEquals(0.0632f, claude.usedFraction!!, 0.0001f)
    }

    @Test fun durations() {
        assertEquals("1d 1h", UsageFormat.duration(90061))
        assertEquals("2h 14m", UsageFormat.duration(8040))
        assertEquals("5m", UsageFormat.duration(300))
        assertEquals("just now", UsageFormat.ago(10))
    }

    @Test fun statusNotificationLineListsPrimaryLimits() {
        val five = win(18.0, now + 3600)
        val weekly = UsageWindow("weekly", "Weekly", 36.0, 10080, now + 86400)
        val state = ProviderState(Provider.CODEX, signedIn = true, usage = usage(five, weekly))
        val card = UsageFormat.card(state, null, settings, now)
        assertEquals("Codex: 5-hour 82% · Weekly 64%", UsageFormat.statusNotificationLine(card, "(stale)"))
        val staleState = state.copy(error = cc.holey.aiusagemonitor.model.UsageError(
            cc.holey.aiusagemonitor.model.UsageErrorKind.NETWORK, "offline", now,
        ))
        val stale = UsageFormat.card(staleState, null, settings, now)
        assertEquals("Codex: 5-hour 82% · Weekly 64% (stale)", UsageFormat.statusNotificationLine(stale, "(stale)"))
    }

    @Test fun statusNotificationLineSkipsProvidersWithoutReadings() {
        val signedOut = UsageFormat.card(ProviderState(Provider.CLAUDE, signedIn = false), null, settings, now)
        assertNull(UsageFormat.statusNotificationLine(signedOut, "(stale)"))
        val loading = UsageFormat.card(ProviderState(Provider.CLAUDE, signedIn = true), null, settings, now)
        assertNull(UsageFormat.statusNotificationLine(loading, "(stale)"))
    }
}
