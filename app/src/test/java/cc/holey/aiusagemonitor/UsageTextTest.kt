package cc.holey.aiusagemonitor

import cc.holey.aiusagemonitor.data.Settings
import cc.holey.aiusagemonitor.model.CreditInfo
import cc.holey.aiusagemonitor.model.Provider
import cc.holey.aiusagemonitor.model.ProviderState
import cc.holey.aiusagemonitor.model.ProviderUsage
import cc.holey.aiusagemonitor.model.UsageError
import cc.holey.aiusagemonitor.model.UsageErrorKind
import cc.holey.aiusagemonitor.model.UsageWindow
import cc.holey.aiusagemonitor.ui.UsageFormat
import cc.holey.aiusagemonitor.ui.UsageMessages
import cc.holey.aiusagemonitor.ui.UsageText
import java.io.File
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

class UsageTextTest {
    /** Marks every translated word, so a test can see which parts of generated text went through [UsageText]. */
    private val marked = object : UsageText by UsageText.English {
        override fun weekly() = "[weekly]"
        override fun additional() = "[additional]"
        override fun hoursWindow(n: Int) = "[$n h]"
        override fun daysWindow(n: Int) = "[$n d]"
        override fun durationHoursMinutes(hours: Long, minutes: Long) = "[$hours:$minutes]"
        override fun resetsIn(duration: String) = "[reset $duration]"
        override fun minutesAgo(n: Long) = "[$n min ago]"
        override fun updated(ago: String) = "[updated $ago]"
        override fun amountOf(used: String, limit: String) = "[$used/$limit]"
        override fun extraUsageOn() = "[extra on]"
        override fun message(english: String) = "[msg $english]"
    }

    @Test fun englishKeepsParserLabels() {
        listOf("5-hour", "Weekly", "Weekly · Opus", "Additional · 7-day", "Gemini 2.5 Pro", "GPT-5 · 5-hour").forEach {
            assertEquals(it, UsageFormat.label(it))
        }
    }

    @Test fun translatesOnlyGenericLabelParts() {
        assertEquals("[5 h]", UsageFormat.label("5-hour", marked))
        assertEquals("[weekly] · Opus", UsageFormat.label("Weekly · Opus", marked))
        assertEquals("[additional] · [7 d]", UsageFormat.label("Additional · 7-day", marked))
        assertEquals("Gemini 2.5 Pro", UsageFormat.label("Gemini 2.5 Pro", marked))
    }

    @Test fun cardRoutesGeneratedTextThroughUsageText() {
        val now = 1_000_000L
        val state = ProviderState(
            Provider.CLAUDE,
            signedIn = true,
            usage = ProviderUsage(
                Provider.CLAUDE,
                fiveHour = UsageWindow("five_hour", "5-hour", 10.0, 300, now + 2 * 3600 + 14 * 60),
                weekly = null,
                credits = CreditInfo(used = 6.32, limit = 100.0, currency = "USD", enabled = true),
                fetchedAtEpochSec = now - 300,
            ),
            error = UsageError(UsageErrorKind.NETWORK, "Network unavailable.", now),
        )
        val card = UsageFormat.card(state, null, Settings(), now, locale = Locale.US, text = marked)
        val window = card.fiveHour!!
        assertEquals("[5 h]", window.label)
        assertEquals("[reset [2:14]]", window.resetText)
        assertEquals("[updated [5 min ago]]", card.fetchedAgoText)
        assertEquals("[$6.32/$100.00]", card.credits!!.primaryText)
        assertEquals("[extra on]", card.credits!!.secondaryText)
        assertEquals("[msg Network unavailable.]", card.error!!.message)
    }

    // ---- Resource consistency ----

    private fun strings(dir: String): Map<String, String> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("src/main/res/$dir/strings.xml"))
        val nodes = doc.getElementsByTagName("string")
        return (0 until nodes.length).associate { i ->
            val e = nodes.item(i) as Element
            e.getAttribute("name") to e.textContent.replace("\\'", "'").replace("\\\"", "\"")
        }
    }

    private val english = strings("values")
    private val chinese = strings("values-zh-rTW")
    private val placeholder = Regex("%(\\d+)\\$([sd])")
    private fun generated(map: Map<String, String>) = map.filterKeys { it.startsWith("fmt_") || it.startsWith("msg_") }

    @Test fun chineseHasEveryGeneratedStringWithTheSamePlaceholders() {
        assertEquals(generated(english).keys, generated(chinese).keys)
        generated(english).forEach { (name, en) ->
            val zh = chinese.getValue(name)
            assertEquals(name, placeholder.findAll(en).map { it.value }.toSet(), placeholder.findAll(zh).map { it.value }.toSet())
        }
    }

    @Test fun englishResourcesMatchTheBuiltInEnglishText() {
        val en = UsageText.English
        fun res(name: String, vararg args: Any) = String.format(Locale.US, english.getValue(name), *args)
        assertEquals(en.durationDaysHours(1, 1), res("fmt_duration_days_hours", 1L, 1L))
        assertEquals(en.durationHoursMinutes(2, 4), res("fmt_duration_hours_minutes", 2L, 4L))
        assertEquals(en.durationMinutes(5), res("fmt_duration_minutes", 5L))
        assertEquals(en.resetsIn("2h 14m"), res("fmt_resets_in", "2h 14m"))
        assertEquals(en.resetsSoon(), res("fmt_resets_soon"))
        assertEquals(en.notStarted(), res("fmt_not_started"))
        assertEquals(en.paceRunsOut("1h 05m"), res("fmt_pace_runs_out", "1h 05m"))
        assertEquals(en.justNow(), res("fmt_just_now"))
        assertEquals(en.minutesAgo(3), res("fmt_minutes_ago", 3L))
        assertEquals(en.hoursAgo(3), res("fmt_hours_ago", 3L))
        assertEquals(en.daysAgo(3), res("fmt_days_ago", 3L))
        assertEquals(en.updated("just now"), res("fmt_updated", "just now"))
        assertEquals(en.weekly(), res("fmt_window_weekly"))
        assertEquals(en.monthly(), res("fmt_window_monthly"))
        assertEquals(en.creditsWindow(), res("fmt_window_credits"))
        assertEquals(en.additional(), res("fmt_window_additional"))
        assertEquals(en.hoursWindow(5), res("fmt_window_hours", 5))
        assertEquals(en.daysWindow(7), res("fmt_window_days", 7))
        assertEquals(en.minutesWindow(30), res("fmt_window_minutes", 30))
        assertEquals(en.balance("$1.00"), res("fmt_credits_balance", "$1.00"))
        assertEquals(en.onDemandOf("$1.00", "$2.00"), res("fmt_credits_on_demand_of", "$1.00", "$2.00"))
        assertEquals(en.onDemandOff(), res("fmt_credits_on_demand_off"))
        assertEquals(en.unlimited(), res("fmt_credits_unlimited"))
        assertEquals(en.creditsAmount("715.00"), res("fmt_credits_amount", "715.00"))
        assertEquals(en.noCredits(), res("fmt_credits_none"))
        assertEquals(en.amountOf("$1.00", "$2.00"), res("fmt_credits_of", "$1.00", "$2.00"))
        assertEquals(en.extraUsageOn(), res("fmt_extra_usage_on"))
        assertEquals(en.extraUsageOff(), res("fmt_extra_usage_off"))
    }

    @Test fun everyMessagePatternMatchesItsEnglishResource() {
        val names = R.string::class.java.fields.associate { it.getInt(null) to it.name }
        UsageMessages.PATTERNS.forEach { (pattern, id) ->
            val name = names.getValue(id)
            val numericFirst = name in setOf("msg_service_error", "msg_unexpected_response", "msg_device_sign_in_failed")
            val second = if (name == "msg_import_no_token") "access_token" else "401"
            val sample = english.getValue(name)
                .replace("%1\$s", if (numericFirst) "503" else "Codex")
                .replace("%2\$s", second)
            assertTrue("$name: '$sample' does not match ${pattern.pattern}", pattern.matches(sample))
        }
    }

    @Test fun messagePatternsCoverTheRepositoryMessages() {
        listOf(
            "Session expired. Sign in again.",
            "Usage service error (HTTP 502).",
            "Couldn't read the usage response. The API may have changed.",
            "Gemini session expired (HTTP 401). Sign in again.",
            "Claude sign-in was rejected (HTTP 400). Sign in again.",
            "No Claude accessToken found in the pasted JSON.",
        ).forEach { message -> assertTrue(message, UsageMessages.PATTERNS.any { it.first.matches(message) }) }
    }
}
