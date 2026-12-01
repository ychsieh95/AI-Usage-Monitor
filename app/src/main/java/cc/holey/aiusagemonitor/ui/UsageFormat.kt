package cc.holey.aiusagemonitor.ui

import cc.holey.aiusagemonitor.auth.TokenOrigin
import cc.holey.aiusagemonitor.data.DateTimeFormat
import cc.holey.aiusagemonitor.data.DisplayMode
import cc.holey.aiusagemonitor.data.Settings
import cc.holey.aiusagemonitor.model.CreditInfo
import cc.holey.aiusagemonitor.model.Provider
import cc.holey.aiusagemonitor.model.ProviderState
import cc.holey.aiusagemonitor.model.UsageErrorKind
import cc.holey.aiusagemonitor.model.UsageWindow
import cc.holey.aiusagemonitor.model.UsageRecord
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.math.roundToInt

/** Pure mapping from domain state to [ProviderCardUi]. Unit-tested; UI should not duplicate this logic. */
object UsageFormat {
    /** Date and time per the user's [DateTimeFormat] setting. [locale] only affects SYSTEM and AM/PM markers. */
    fun dateTimeFormatter(format: DateTimeFormat, locale: Locale = Locale.getDefault()): DateTimeFormatter =
        format.dateTimePattern?.let { DateTimeFormatter.ofPattern(it, locale) }
            ?: DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).withLocale(locale)

    /** Time of day only, matching [dateTimeFormatter] (used for a retry within the next hour). */
    fun timeFormatter(format: DateTimeFormat, locale: Locale = Locale.getDefault()): DateTimeFormatter =
        format.timePattern?.let { DateTimeFormatter.ofPattern(it, locale) }
            ?: DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale)

    /** [epochSec] in [format], for the Settings choice list. */
    fun dateTimeExample(
        format: DateTimeFormat,
        epochSec: Long,
        zone: ZoneId = ZoneId.systemDefault(),
        locale: Locale = Locale.getDefault(),
    ): String = dateTimeFormatter(format, locale).withZone(zone).format(Instant.ofEpochSecond(epochSec))

    fun card(
        state: ProviderState,
        origin: TokenOrigin?,
        settings: Settings,
        now: Long,
        zone: ZoneId = ZoneId.systemDefault(),
        locale: Locale = Locale.getDefault(),
        text: UsageText = UsageText.English,
    ): ProviderCardUi {
        val u = state.usage
        val status = when {
            !state.signedIn -> CardStatus.SIGNED_OUT
            state.error != null && u != null -> CardStatus.STALE
            state.error != null -> CardStatus.ERROR
            u == null -> CardStatus.LOADING
            else -> CardStatus.OK
        }
        val win = { w: UsageWindow -> window(w, settings, now, text) }
        val fiveHour = u?.fiveHour?.let(win)
        val weekly = u?.weekly?.let(win)
        val others = u?.otherWindows.orEmpty().map(win)
        val main = listOfNotNull(fiveHour, weekly)
        val primary = main.ifEmpty { others.take(3) }
        val secondary = if (main.isEmpty()) others.drop(3) else others
        return ProviderCardUi(
            provider = state.provider,
            status = status,
            accountLabel = state.accountLabel,
            planLabel = u?.planType?.let(::planLabel),
            tokenOrigin = if (state.signedIn) origin else null,
            fiveHour = fiveHour,
            weekly = weekly,
            otherWindows = others,
            primaryWindows = primary,
            secondaryWindows = secondary,
            credits = u?.credits?.let { credits(state.provider, it, text) },
            autoReload = u?.autoReload ?: cc.holey.aiusagemonitor.model.AutoReloadStatus.UNKNOWN,
            limitReached = u?.limitReached == true,
            error = state.error?.let {
                ErrorUi(
                    it.kind, text.message(it.message),
                    needsReauth = it.kind == UsageErrorKind.AUTH_EXPIRED,
                    unsupported = it.kind == UsageErrorKind.UNSUPPORTED_ACCOUNT,
                    retryAtText = it.retryAfterEpochSec
                        ?.takeIf { at -> it.kind == UsageErrorKind.RATE_LIMITED && at > now }
                        ?.let { at -> timeFormatter(settings.dateTimeFormat, locale).withZone(zone).format(Instant.ofEpochSecond(at)) },
                )
            },
            fetchedAtEpochSec = u?.fetchedAtEpochSec,
            fetchedAgoText = u?.fetchedAtEpochSec?.let { text.updated(ago(now - it, text)) },
            accentArgb = settings.providerColors[state.provider],
        )
    }

    /**
     * One line for the always-on status notification, e.g. "Claude Code: 5-hour 82% · Weekly 64%". The notification
     * title names the display mode (remaining or used), so the percentages carry no suffix. [staleMark] is appended
     * when the reading is stale. Null for providers that are signed out or have no reading to show.
     */
    fun statusNotificationLine(card: ProviderCardUi, staleMark: String): String? {
        if (card.status == CardStatus.SIGNED_OUT || card.primaryWindows.isEmpty()) return null
        val limits = card.primaryWindows.joinToString(" · ") { "${it.label} ${it.displayPercent}%" }
        val stale = if (card.status == CardStatus.STALE) " $staleMark" else ""
        return "${card.provider.displayName}: $limits$stale"
    }

    /**
     * Builds the history sheet for [provider] from its saved [records] (oldest first).
     * [zone] and [locale] format the record times; they are parameters so tests are deterministic.
     */
    fun history(
        provider: Provider,
        records: List<UsageRecord>,
        settings: Settings,
        range: HistoryRange,
        now: Long,
        zone: ZoneId = ZoneId.systemDefault(),
        locale: Locale = Locale.getDefault(),
        text: UsageText = UsageText.English,
    ): UsageHistoryUi {
        val from = now - range.seconds
        val inRange = records.filter { it.atEpochSec in from..now }
        // The reading in effect when the range starts, drawn at the left edge so short ranges aren't blank.
        val carried = records.lastOrNull { it.atEpochSec < from }?.copy(atEpochSec = from)
        val charted = listOfNotNull(carried) + inRange
        val remaining = settings.displayMode == DisplayMode.REMAINING
        fun shown(used: Double) = if (remaining) (100.0 - used).coerceIn(0.0, 100.0) else used.coerceIn(0.0, 100.0)
        val labels = LinkedHashMap<String, String>()
        charted.forEach { r -> r.windows.forEach { labels.putIfAbsent(it.id, label(it.label, text)) } }
        val series = labels.map { (id, label) ->
            HistorySeriesUi(
                id = id,
                label = label,
                points = charted.mapNotNull { r ->
                    r.windows.find { it.id == id }?.let { HistoryPointUi(r.atEpochSec, (shown(it.usedPercent) / 100.0).toFloat()) }
                },
            )
        }
        val formatter = dateTimeFormatter(settings.dateTimeFormat, locale).withZone(zone)
        return UsageHistoryUi(
            provider = provider,
            range = range,
            displayMode = settings.displayMode,
            fromEpochSec = from,
            toEpochSec = now,
            toTimeText = formatter.format(Instant.ofEpochSecond(now)),
            series = series,
            records = inRange.asReversed().map { r ->
                HistoryRecordUi(
                    epochSec = r.atEpochSec,
                    timeText = formatter.format(Instant.ofEpochSecond(r.atEpochSec)),
                    values = r.windows.map { HistoryValueUi(label(it.label, text), shown(it.usedPercent).roundToInt()) },
                )
            },
        )
    }

    fun window(w: UsageWindow, settings: Settings, now: Long, text: UsageText = UsageText.English): WindowUi {
        val remaining = w.remainingPercent
        val shown = if (settings.displayMode == DisplayMode.REMAINING) remaining else w.usedPercent
        val threshold = settings.lowUsageThresholdPercent.toDouble()
        val severity = when {
            remaining <= 0.0 -> Severity.EXHAUSTED
            remaining <= threshold -> Severity.CRITICAL
            remaining <= threshold * 2 -> Severity.WARNING
            else -> Severity.NORMAL
        }
        val windowSec = w.windowMinutes?.times(60L)
        val untilReset = w.resetsAtEpochSec?.minus(now)
        val elapsedSec = if (windowSec != null && untilReset != null) (windowSec - untilReset).coerceIn(0, windowSec) else null
        val elapsedFraction = if (elapsedSec != null && windowSec != null && windowSec > 0) elapsedSec.toFloat() / windowSec else null

        // Linear projection: used% so far over elapsed time → time until 100%.
        var paceText: String? = null
        var onPace = false
        if (elapsedSec != null && untilReset != null && elapsedSec > 300 && w.usedPercent in 1.0..99.9) {
            val ratePerSec = w.usedPercent / elapsedSec
            val secsToEmpty = ((100.0 - w.usedPercent) / ratePerSec).toLong()
            if (secsToEmpty < untilReset) {
                onPace = true
                paceText = text.paceRunsOut(duration(secsToEmpty, text))
            }
        }
        return WindowUi(
            id = w.id,
            label = label(w.label, text),
            usedPercent = w.usedPercent,
            remainingPercent = remaining,
            displayPercent = shown.roundToInt(),
            displayFraction = (shown / 100.0).toFloat().coerceIn(0f, 1f),
            severity = severity,
            resetsAtEpochSec = w.resetsAtEpochSec,
            resetText = resetText(untilReset, text),
            elapsedFraction = elapsedFraction,
            paceMarkerFraction = elapsedFraction?.let {
                if (settings.displayMode == DisplayMode.REMAINING) 1f - it else it
            },
            elapsedPercent = elapsedFraction?.let { (it * 100).roundToInt() },
            onPaceToRunOut = onPace,
            paceText = paceText,
        )
    }

    fun credits(provider: Provider, c: CreditInfo, text: UsageText = UsageText.English): CreditsUi = when (provider) {
        Provider.GROK -> CreditsUi(
            primaryText = c.balance?.let { text.balance(money(it, c.currency)) } ?: "—",
            secondaryText = if (c.limit != null && c.limit > 0) text.onDemandOf(money(c.used ?: 0.0, c.currency), money(c.limit, c.currency))
            else if (c.enabled == false) text.onDemandOff() else null,
            usedFraction = c.usedFraction?.toFloat(),
        )
        Provider.GEMINI -> CreditsUi(primaryText = "—", secondaryText = null, usedFraction = null)
        Provider.CODEX -> CreditsUi(
            primaryText = when {
                c.unlimited -> text.unlimited()
                c.balance != null -> text.creditsAmount(amount(c.balance))
                else -> "—"
            },
            secondaryText = when (c.enabled) {
                false -> text.noCredits()
                else -> null
            },
            usedFraction = null,
        )
        Provider.CLAUDE -> CreditsUi(
            primaryText = if (c.used != null && c.limit != null) text.amountOf(money(c.used, c.currency), money(c.limit, c.currency))
            else if (c.used != null) money(c.used, c.currency) else "—",
            secondaryText = when (c.enabled) {
                true -> text.extraUsageOn()
                false -> text.extraUsageOff()
                null -> null
            },
            usedFraction = c.usedFraction?.toFloat(),
        )
    }

    fun resetText(untilResetSec: Long?, text: UsageText = UsageText.English): String = when {
        untilResetSec == null -> text.notStarted()
        untilResetSec <= 60 -> text.resetsSoon()
        else -> text.resetsIn(duration(untilResetSec, text))
    }

    /** 90061 → "1d 1h", 8040 → "2h 14m", 300 → "5m". */
    fun duration(sec: Long, text: UsageText = UsageText.English): String {
        val s = sec.coerceAtLeast(0)
        val d = s / 86400; val h = (s % 86400) / 3600; val m = (s % 3600) / 60
        return when {
            d > 0 -> text.durationDaysHours(d, h)
            h > 0 -> text.durationHoursMinutes(h, m)
            else -> text.durationMinutes(m.coerceAtLeast(1))
        }
    }

    fun ago(sec: Long, text: UsageText = UsageText.English): String = when {
        sec < 45 -> text.justNow()
        sec < 3600 -> text.minutesAgo((sec + 30) / 60)
        sec < 86400 -> text.hoursAgo(sec / 3600)
        else -> text.daysAgo(sec / 86400)
    }

    private val HOURS_LABEL = Regex("(\\d+)-hour")
    private val DAYS_LABEL = Regex("(\\d+)-day")
    private val MINUTES_LABEL = Regex("(\\d+)-min")

    /**
     * Translates the English window labels the parsers produce ("5-hour", "Weekly · Opus", "Additional · 7-day").
     * Parts that are names from the provider, such as models or limit names, are kept as they are.
     */
    fun label(raw: String, text: UsageText = UsageText.English): String = raw.split(" · ").joinToString(" · ") { part ->
        when (part) {
            "Weekly" -> text.weekly()
            "Monthly" -> text.monthly()
            "Credits" -> text.creditsWindow()
            "Additional" -> text.additional()
            else -> HOURS_LABEL.matchEntire(part)?.let { text.hoursWindow(it.groupValues[1].toInt()) }
                ?: DAYS_LABEL.matchEntire(part)?.let { text.daysWindow(it.groupValues[1].toInt()) }
                ?: MINUTES_LABEL.matchEntire(part)?.let { text.minutesWindow(it.groupValues[1].toInt()) }
                ?: part
        }
    }

    fun planLabel(raw: String): String = when (raw.lowercase(Locale.ROOT)) {
        "supergrok" -> "SuperGrok"
        "supergrok heavy", "supergrok_heavy" -> "SuperGrok Heavy"
        "max", "claude_max" -> "Max"
        "pro", "claude_pro" -> "Pro"
        "plus" -> "Plus"
        "team" -> "Team"
        "business" -> "Business"
        "enterprise" -> "Enterprise"
        "edu" -> "Edu"
        "free" -> "Free"
        else -> raw.replace('_', ' ').replaceFirstChar { it.titlecase(Locale.ROOT) }
    }

    private fun amount(v: Double) = String.format(Locale.US, "%,.2f", v)

    private fun money(v: Double, currency: String?) = when (currency?.uppercase(Locale.ROOT)) {
        null, "USD" -> "$" + amount(v)
        "EUR" -> "€" + amount(v)
        "GBP" -> "£" + amount(v)
        else -> "${amount(v)} $currency"
    }
}
