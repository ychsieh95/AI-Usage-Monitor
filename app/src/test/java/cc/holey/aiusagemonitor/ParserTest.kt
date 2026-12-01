package cc.holey.aiusagemonitor

import cc.holey.aiusagemonitor.model.AutoReloadStatus
import cc.holey.aiusagemonitor.parse.ClaudeUsageParser
import cc.holey.aiusagemonitor.parse.CodexUsageParser
import cc.holey.aiusagemonitor.parse.UsageParseException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ParserTest {
    private val now = 1_764_000_000L

    @Test fun claudeFullResponse() {
        val u = ClaudeUsageParser.parse(
            """{"five_hour":{"utilization":12.0,"resets_at":"2026-07-31T17:50:00.441718+00:00"},
               "seven_day":{"utilization":2.0,"resets_at":"2026-08-02T07:00:00.441741+00:00"},
               "seven_day_opus":null,"seven_day_sonnet":{"utilization":40,"resets_at":null},
               "extra_usage":{"is_enabled":true,"monthly_limit":100,"used_credits":6.32,"currency":"USD"}}""", now)
        assertEquals(12.0, u.fiveHour!!.usedPercent, 0.0)
        assertEquals(88.0, u.fiveHour!!.remainingPercent, 0.0)
        assertEquals(1785520200L, u.fiveHour!!.resetsAtEpochSec)
        assertEquals(10080, u.weekly!!.windowMinutes)
        assertEquals(listOf("Weekly · Sonnet"), u.otherWindows.map { it.label })
        assertEquals(6.32, u.credits!!.used!!, 0.0)
        assertEquals(100.0, u.credits!!.limit!!, 0.0)
        assertEquals(AutoReloadStatus.ENABLED, u.autoReload)
        assertEquals(false, u.limitReached)
    }

    @Test fun claudeExplicitAutoReloadWinsOverExtraUsageFlag() {
        val u = ClaudeUsageParser.parse("""{"five_hour":{"utilization":100},"extra_usage":{"is_enabled":true,"auto_reload":{"enabled":false}}}""", now)
        assertEquals(AutoReloadStatus.DISABLED, u.autoReload)
        assertEquals(true, u.limitReached)
        assertNull(u.fiveHour!!.resetsAtEpochSec)
    }

    @Test fun claudeNoExtraUsageIsUnknown() {
        val u = ClaudeUsageParser.parse("""{"five_hour":{"utilization":1},"seven_day":{"utilization":2}}""", now)
        assertEquals(AutoReloadStatus.UNKNOWN, u.autoReload)
        assertNull(u.credits)
    }

    @Test(expected = UsageParseException::class) fun claudeRejectsUnrelatedJson() {
        ClaudeUsageParser.parse("""{"error":{"type":"x"}}""", now)
    }

    @Test fun humanize() {
        assertEquals("Weekly · OAuth Apps", ClaudeUsageParser.humanize("seven_day_oauth_apps"))
    }

    @Test fun codexRestResponse() {
        val u = CodexUsageParser.parse(
            """{"plan_type":"pro","rate_limit":{"allowed":true,"limit_reached":false,
               "primary_window":{"used_percent":7,"limit_window_seconds":18000,"reset_after_seconds":9000,"reset_at":1764009000},
               "secondary_window":{"used_percent":31.5,"limit_window_seconds":604800,"reset_after_seconds":100}},
               "credits":{"has_credits":true,"unlimited":false,"balance":"715.5"},
               "additional_rate_limits":[{"limit_name":"GPT-5-Codex-Mini","rate_limit":{"primary_window":{"used_percent":50,"limit_window_seconds":18000,"reset_at":1764001000}}}]}""", now)
        assertEquals("pro", u.planType)
        assertEquals(7.0, u.fiveHour!!.usedPercent, 0.0)
        assertEquals(1764009000L, u.fiveHour!!.resetsAtEpochSec)
        assertEquals("five_hour", u.fiveHour!!.id)
        assertEquals(now + 100, u.weekly!!.resetsAtEpochSec)
        assertEquals(715.5, u.credits!!.balance!!, 0.0)
        assertEquals(true, u.credits!!.enabled)
        assertEquals(AutoReloadStatus.UNKNOWN, u.autoReload)
        assertEquals(listOf("GPT-5-Codex-Mini · 5-hour"), u.otherWindows.map { it.label })
        assertEquals(false, u.limitReached)
    }

    @Test fun codexWindowsSlottedByDurationNotPosition() {
        // Free plans can report only a weekly window, as primary.
        val u = CodexUsageParser.parse("""{"rate_limit":{"primary_window":{"used_percent":3,"limit_window_seconds":604800}}}""", now)
        assertNull(u.fiveHour)
        assertEquals(3.0, u.weekly!!.usedPercent, 0.0)
    }

    @Test fun codexAppServerCamelCaseWithAutoReload() {
        val u = CodexUsageParser.parse(
            """{"id":1,"result":{"rateLimitsByLimitId":{"codex":{"primary":{"usedPercent":20,"windowDurationMins":300,"resetsAt":1764003600},
               "secondary":{"usedPercent":60,"windowDurationMins":10080},
               "credits":{"hasCredits":true,"unlimited":false,"balance":"715","autoReloadEnabled":true}}}}}""", now)
        assertEquals(20.0, u.fiveHour!!.usedPercent, 0.0)
        assertEquals(60.0, u.weekly!!.usedPercent, 0.0)
        assertEquals(AutoReloadStatus.ENABLED, u.autoReload)
        assertTrue(u.otherWindows.isEmpty())
    }

    @Test fun codexUnknownDurationsFallBackToPosition() {
        val u = CodexUsageParser.parse("""{"rate_limit":{"primary_window":{"used_percent":1},"secondary_window":{"used_percent":2}}}""", now)
        assertEquals(1.0, u.fiveHour!!.usedPercent, 0.0)
        assertEquals(2.0, u.weekly!!.usedPercent, 0.0)
    }
}
