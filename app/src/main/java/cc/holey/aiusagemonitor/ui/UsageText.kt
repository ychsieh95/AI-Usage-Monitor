package cc.holey.aiusagemonitor.ui

import android.content.Context
import android.content.res.Configuration
import androidx.annotation.StringRes
import cc.holey.aiusagemonitor.R
import cc.holey.aiusagemonitor.data.AppLanguage
import java.util.Locale

/**
 * Words [UsageFormat] puts into generated text (reset countdowns, pace, "updated" times, credit lines, window labels)
 * and translations of the fixed English messages that the logic layer stores in errors and exceptions.
 *
 * [English] reproduces the original strings, so pure unit tests stay locale-independent. The app passes
 * [ResourceUsageText], which reads `res/values*` for the user's app language.
 */
interface UsageText {
    fun durationDaysHours(days: Long, hours: Long): String
    fun durationHoursMinutes(hours: Long, minutes: Long): String
    fun durationMinutes(minutes: Long): String
    fun resetsIn(duration: String): String
    fun resetsSoon(): String
    fun notStarted(): String
    fun paceRunsOut(duration: String): String
    fun justNow(): String
    fun minutesAgo(n: Long): String
    fun hoursAgo(n: Long): String
    fun daysAgo(n: Long): String
    fun updated(ago: String): String

    fun weekly(): String
    fun monthly(): String
    fun creditsWindow(): String
    fun additional(): String
    fun hoursWindow(n: Int): String
    fun daysWindow(n: Int): String
    fun minutesWindow(n: Int): String

    fun balance(money: String): String
    fun onDemandOf(used: String, limit: String): String
    fun onDemandOff(): String
    fun unlimited(): String
    fun creditsAmount(amount: String): String
    fun noCredits(): String
    fun amountOf(used: String, limit: String): String
    fun extraUsageOn(): String
    fun extraUsageOff(): String

    /** Translates a known English logic-layer message; anything unrecognized is returned unchanged. */
    fun message(english: String): String

    companion object {
        val English: UsageText = EnglishUsageText
    }
}

private object EnglishUsageText : UsageText {
    override fun durationDaysHours(days: Long, hours: Long) = "${days}d ${hours}h"
    override fun durationHoursMinutes(hours: Long, minutes: Long) = "${hours}h ${minutes.toString().padStart(2, '0')}m"
    override fun durationMinutes(minutes: Long) = "${minutes}m"
    override fun resetsIn(duration: String) = "Resets in $duration"
    override fun resetsSoon() = "Resets soon"
    override fun notStarted() = "Not started"
    override fun paceRunsOut(duration: String) = "At this pace: runs out in ~$duration"
    override fun justNow() = "just now"
    override fun minutesAgo(n: Long) = "${n}m ago"
    override fun hoursAgo(n: Long) = "${n}h ago"
    override fun daysAgo(n: Long) = "${n}d ago"
    override fun updated(ago: String) = "Updated $ago"
    override fun weekly() = "Weekly"
    override fun monthly() = "Monthly"
    override fun creditsWindow() = "Credits"
    override fun additional() = "Additional"
    override fun hoursWindow(n: Int) = "$n-hour"
    override fun daysWindow(n: Int) = "$n-day"
    override fun minutesWindow(n: Int) = "$n-min"
    override fun balance(money: String) = "$money balance"
    override fun onDemandOf(used: String, limit: String) = "On-demand $used of $limit"
    override fun onDemandOff() = "On-demand off"
    override fun unlimited() = "Unlimited"
    override fun creditsAmount(amount: String) = "$amount credits"
    override fun noCredits() = "No credits"
    override fun amountOf(used: String, limit: String) = "$used of $limit"
    override fun extraUsageOn() = "Extra usage on"
    override fun extraUsageOff() = "Extra usage off"
    override fun message(english: String) = english
}

/** [context] resources in the app's chosen [language] (unchanged for [AppLanguage.SYSTEM]). */
fun localizedContext(context: Context, language: AppLanguage): Context {
    val tag = language.tag ?: return context
    val configuration = Configuration(context.resources.configuration).apply { setLocale(Locale.forLanguageTag(tag)) }
    return context.createConfigurationContext(configuration)
}

/** [UsageText] backed by string resources in the app's chosen [language]. */
class ResourceUsageText(context: Context, language: AppLanguage) : UsageText {
    private val res = localizedContext(context, language).resources
    private fun s(@StringRes id: Int, vararg args: Any) = res.getString(id, *args)

    override fun durationDaysHours(days: Long, hours: Long) = s(R.string.fmt_duration_days_hours, days, hours)
    override fun durationHoursMinutes(hours: Long, minutes: Long) = s(R.string.fmt_duration_hours_minutes, hours, minutes)
    override fun durationMinutes(minutes: Long) = s(R.string.fmt_duration_minutes, minutes)
    override fun resetsIn(duration: String) = s(R.string.fmt_resets_in, duration)
    override fun resetsSoon() = s(R.string.fmt_resets_soon)
    override fun notStarted() = s(R.string.fmt_not_started)
    override fun paceRunsOut(duration: String) = s(R.string.fmt_pace_runs_out, duration)
    override fun justNow() = s(R.string.fmt_just_now)
    override fun minutesAgo(n: Long) = s(R.string.fmt_minutes_ago, n)
    override fun hoursAgo(n: Long) = s(R.string.fmt_hours_ago, n)
    override fun daysAgo(n: Long) = s(R.string.fmt_days_ago, n)
    override fun updated(ago: String) = s(R.string.fmt_updated, ago)
    override fun weekly() = s(R.string.fmt_window_weekly)
    override fun monthly() = s(R.string.fmt_window_monthly)
    override fun creditsWindow() = s(R.string.fmt_window_credits)
    override fun additional() = s(R.string.fmt_window_additional)
    override fun hoursWindow(n: Int) = s(R.string.fmt_window_hours, n)
    override fun daysWindow(n: Int) = s(R.string.fmt_window_days, n)
    override fun minutesWindow(n: Int) = s(R.string.fmt_window_minutes, n)
    override fun balance(money: String) = s(R.string.fmt_credits_balance, money)
    override fun onDemandOf(used: String, limit: String) = s(R.string.fmt_credits_on_demand_of, used, limit)
    override fun onDemandOff() = s(R.string.fmt_credits_on_demand_off)
    override fun unlimited() = s(R.string.fmt_credits_unlimited)
    override fun creditsAmount(amount: String) = s(R.string.fmt_credits_amount, amount)
    override fun noCredits() = s(R.string.fmt_credits_none)
    override fun amountOf(used: String, limit: String) = s(R.string.fmt_credits_of, used, limit)
    override fun extraUsageOn() = s(R.string.fmt_extra_usage_on)
    override fun extraUsageOff() = s(R.string.fmt_extra_usage_off)

    override fun message(english: String): String {
        for ((pattern, id) in UsageMessages.PATTERNS) {
            val match = pattern.matchEntire(english) ?: continue
            return s(id, *match.groupValues.drop(1).toTypedArray())
        }
        return english
    }
}

/** Patterns for [ResourceUsageText.message]; internal so a unit test can check them against `values/strings.xml`. */
internal object UsageMessages {
    /**
     * Fixed English messages from `data/UsageRepository.classify`, the OAuth clients, credential import, and the
     * Gemini usage API. Captured groups become the string's `%n$s` arguments. Keep in step with those sources.
     */
    val PATTERNS: List<Pair<Regex, Int>> = listOf(
        "Sign in again\\." to R.string.msg_sign_in_again,
        "Not supported for this account\\." to R.string.msg_not_supported,
        "Session expired\\. Sign in again\\." to R.string.msg_session_expired,
        "Rate limited by the usage service\\." to R.string.msg_rate_limited,
        "Usage service error \\(HTTP (\\d+)\\)\\." to R.string.msg_service_error,
        "Unexpected response \\(HTTP (\\d+)\\)\\." to R.string.msg_unexpected_response,
        "Rate limited by the sign-in server while renewing access\\." to R.string.msg_token_rate_limited,
        "Couldn't read the usage response\\. The API may have changed\\." to R.string.msg_parse,
        "Network unavailable\\." to R.string.msg_network,
        "(.+) sign-in was rejected \\(HTTP (\\d+)\\)\\. Start again\\." to R.string.msg_sign_in_rejected_start,
        "(.+) sign-in was rejected \\(HTTP (\\d+)\\)\\. Sign in again\\." to R.string.msg_sign_in_rejected_sign_in,
        "(.+) session expired \\(HTTP (\\d+)\\)\\. Sign in again\\." to R.string.msg_provider_session_expired,
        "(.+) session has no refresh token\\. Sign in again\\." to R.string.msg_no_refresh_token,
        "Codex device sign-in failed \\(HTTP (\\d+)\\)\\. Start again\\." to R.string.msg_device_sign_in_failed,
        "Google no longer serves Gemini CLI quota for this account type.*" to R.string.msg_gemini_unsupported,
        "That URL has no code\\." to R.string.msg_url_no_code,
        "This code belongs to a different sign-in attempt\\. Start again\\." to R.string.msg_code_other_attempt,
        "This callback belongs to a different sign-in attempt\\. Start again\\." to R.string.msg_callback_other_attempt,
        "Paste the full URL from the browser's address bar\\." to R.string.msg_paste_full_url,
        "Device code sign-in isn't available for this account\\. Use the browser sign-in instead\\." to R.string.msg_device_code_unavailable,
        "The sign-in code expired\\. Start again\\." to R.string.msg_sign_in_code_expired,
        "No (\\S+) (accessToken|access_token) found in the pasted JSON\\." to R.string.msg_import_no_token,
    ).map { (pattern, id) -> Regex(pattern) to id }
}
