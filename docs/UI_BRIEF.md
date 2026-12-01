# UI brief — AI Usage Monitor (Android)

You own **all visual and interaction design**. The function/logic layer is done and tested; build the UI on top of it.

## What the app is

A personal monitor that shows, for **Claude Code**, **Codex**, **Gemini**, and **Grok** subscriptions:

- **Limits** — Claude/Codex: 5-hour + weekly; Grok: weekly pool; Gemini: per-model quotas (Pro / Flash / Flash-Lite, usually daily). % remaining (or used) and reset countdown.
- **Credits** — Codex: prepaid credit balance; Claude: extra-usage spend vs. monthly cap; Grok: prepaid balance + on-demand spend vs. cap; Gemini: none (hide the row).
- **Auto-reload status** — Enabled / Disabled / Unknown (Gemini: hide).

The user checks it at a glance, mostly to answer "can I keep going, and when does it reset?".

## Ownership boundary (strict)

You MAY create/modify:
- `app/src/main/java/cc/holey/aiusagemonitor/ui/**` **except** these four contract files, which you must not edit:
  `ui/MainViewModel.kt`, `ui/UiModels.kt`, `ui/UsageFormat.kt`, `ui/UsageText.kt`, `ui/BrowserLauncher.kt`
- `ui/AppRoot.kt` (currently a placeholder — replace it; keep the `AppRoot(vm: MainViewModel)` signature, `MainActivity` calls it)
- `ui/widget/UsageWidget.kt` (placeholder — keep `object UsageWidgetUpdater { suspend fun updateAll(context: Context) }`)
- `app/src/main/res/**` (theme, colors, strings, icons, widget XML)
- `AndroidManifest.xml` — only to register the widget receiver
- `app/build.gradle.kts` — only if a UI-only AndroidX artifact is truly needed (Compose, Material3, icons-extended, Glance 1.1.1, Custom Tabs are already present)

You must NOT modify anything in `auth/`, `data/`, `net/`, `parse/`, `notify/`, `work/`, `model/`, `AppGraph.kt`, `MainActivity.kt`, or tests.
If the contract is missing something you need, don't change it — note it in your final message.

## Contract to build against

Read `ui/UiModels.kt` (states) and `ui/MainViewModel.kt` (actions) first; they are documented.

- `vm.dashboard: StateFlow<DashboardUiState>` — one `ProviderCardUi` per provider (Claude, Codex, Gemini, Grok — iterate `Provider.entries`, never hard-code two) with fully computed fields.
  **Render meters from `primaryWindows` (big) and `secondaryWindows` (collapsible)** — not from `fiveHour`/`weekly`, which are null for Gemini/Grok-style providers.
  `status: CardStatus` (SIGNED_OUT / LOADING / OK / STALE / ERROR), `fiveHour`/`weekly: WindowUi?`
  (`displayPercent`, `displayFraction`, `severity`, `resetText`, `elapsedFraction`, `paceMarkerFraction`, `elapsedPercent`, `onPaceToRunOut`, `paceText`),
  `otherWindows`, `credits: CreditsUi?`, `autoReload`, `limitReached`, `error: ErrorUi?` (`needsReauth`), `planLabel`,
  `accountLabel`, `tokenOrigin` (IMPORTED → small "shared with desktop" badge), `fetchedAgoText`.
  `error.unsupported` (e.g. Gemini personal accounts after Google's June 2026 change) → show the message and a "Sign out" action, no retry.
  `isRefreshing`, `displayMode` (REMAINING or USED — label the number accordingly: "left" vs "used").
- Card order is persisted in `Settings.providerOrder`. `vm.moveProvider(provider, direction)` moves a provider one position (`-1` or `1`); render `dashboard.cards` in the supplied order within the signed-in and signed-out groups. Expose an accessible reorder dialog from the dashboard and Settings, with disabled boundary arrows and automatic saving. The widget uses the same order.
- `vm.addHomeScreenWidget()` requests launcher pinning; Settings exposes an “Add home-screen widget” action. Unsupported launchers receive instructions through `vm.events`.
- `vm.setStatusNotification(enabled)` toggles `Settings.statusNotificationEnabled`, the always-on notification rendered by `ui/notification/StatusNotification` from `UsageFormat.card` + `UsageFormat.statusNotificationLine` (one line per signed-in provider with primary windows and bare percentages, e.g. "Claude Code: 5-hour 82% · Weekly 64%"; stale readings marked). The title names the display mode: "AI usage (remaining)" or "AI usage (used)". It uses `DecoratedCustomViewStyle`: the collapsed view joins the lines into one marquee-scrolling line (`res/layout/notification_status_collapsed.xml`) and the expanded view wraps one line per provider (`notification_status_expanded.xml`). It is ongoing and silent on its own low-importance channel, re-posted on swipe (delete intent), boot, app update, process start, and every snapshot change; Settings requests `POST_NOTIFICATIONS` when it is turned on and calls `vm.onNotificationPermissionGranted()` after a grant.
- `vm.settings: StateFlow<SettingsUiState>` and setters for display mode, app language (System/English/Traditional Chinese), app theme (System/Light/Dark), foreground/background refresh intervals, widget style/provider visibility, per-provider low-remaining and reset alerts, and per-provider card colors (`setProviderColor`).
- `vm.history(provider, range): Flow<UsageHistoryUi>` for the history sheet: chart `series` (points already converted to the display mode, oldest first, starting with the last earlier reading carried in at the range start) and `records` (newest first, with formatted `timeText`), built by `UsageFormat.history` from records the repository saves after each refresh.
- `vm.signIn: StateFlow<SignInState>` + `beginSignIn(provider)`, `submitSignInInput(text)`, `cancelSignIn()`.
  - `AwaitingBrowser.pasteRequired == true` → show a required paste field (Claude always; Codex only if its loopback failed).
  - Codex with `pasteRequired == false` completes by itself; show "Waiting for browser…" + optional paste fallback.
  - Show `pasteHint` text. Provide "Open sign-in page again" (`openInBrowser(context, authorizeUrl)`).
- `SignInState.AwaitingDeviceCode` (Codex): show `userCode` large and monospaced with a copy button, a primary "Open sign-in page" button that copies the code to the clipboard and opens `verificationUrl` via `openInBrowser`, a short instruction ("Enter this code on the OpenAI page, then come back — sign-in finishes automatically"), an expiry countdown from `expiresAtEpochSec`, and a small secondary "Use browser redirect instead" → `vm.beginBrowserSignIn(provider)`. No paste field.
- `vm.importCredentials(provider, json)` — **advanced** option, behind a disclosure, with this warning:
  "Uses your desktop session. When either device refreshes the token, the other may need to sign in again."
  Show `vm.importFileHint(provider)` as the file to paste; show the sign-out warning only when `vm.importRotatesTokens(provider)`.
- `vm.signOut(provider)` (confirm first), `vm.refresh()`.
- `vm.events: SharedFlow<UiEvent>` — collect once at the root: `OpenUrl` → `openInBrowser(context, url)`;
  `Message` → snackbar; `SignedIn` → snackbar "Signed in to …" and close the sign-in UI.

## Screens

1. **Dashboard** (home). Signed-in providers first, then a compact row/list of signed-out providers with "Sign in" (don't waste a full card on each). A 1–2 provider setup should fit without scrolling.
   Per provider: name, plan, account; two primary meters (5-hour, Weekly) with the big percentage, bar/ring,
   reset countdown, an even-pace dot at `paceMarkerFraction` (already flipped for Remaining mode, described for screen readers with `elapsedPercent`, and tappable to open a dialog that explains it with "using too fast" and "using slowly" example bars), and a pace warning when `onPaceToRunOut`.
   Credits + auto-reload in a compact row. `otherWindows` as a collapsible secondary section.
   Severity colors: NORMAL / WARNING / CRITICAL / EXHAUSTED (accessible contrast; never color-only — add an icon or label).
   STALE: show data dimmed plus the error, with `ErrorUi.retryAtText` as "Retrying at …" while rate limited; ERROR/needsReauth: clear action ("Sign in again" → beginSignIn, else "Retry" → refresh).
   SIGNED_OUT: inviting card with "Sign in" button. LOADING: skeleton.
   Pull-to-refresh, "Updated 2m ago", toggle remaining/used.
   Each card header has a History button (history icon) followed by a settings button. History opens a bottom sheet with a 30m / 1h / 12h / 24h / 7d / 30d selector (short labels, spoken in full), a chip per limit, a captioned line chart (exportable as PNG/JPG from a header icon via the system file picker, captioned with `toTimeText`; dates and times follow `Settings.dateTimeFormat` via `UsageFormat.dateTimeFormatter`, and the caption reads "Remaining · Last 24 hours · up to …" and auto-sizes to one line, breaking before "up to" only as a last resort), and the record list; show an explanatory empty state when the range has no records.
2. **Sign-in** (sheet or screen) driven entirely by `SignInState`, including Failed with retry, and the import disclosure.
3. **Settings**: display mode, theme (System/Light/Dark, applied by recreating the activity), language (System/English/Traditional Chinese), date and time format (dropdown showing `UsageFormat.dateTimeExample` for each choice), background interval (0 shown as "Off"), widget style/provider visibility, accounts section (sign in/out per provider), and an About section at the end: app version from `BuildConfig`, the author, an e-mail link (`openEmail`), the contact page and source code links (`openInBrowser`), and the unofficial-API note. Widget and per-provider card configuration (card color choice, while-open refresh interval chosen with a stepped slider over `foregroundChoicesSec` defaulting to `Settings.DEFAULT_FOREGROUND_SECONDS` with a rate-limit warning at `FAST_FOREGROUND_SECONDS` or less, set with `vm.setProviderForegroundSeconds`, plus alerts) use responsive bottom sheets with descriptive option cards and aligned controls,
   and on Android 13+ request `POST_NOTIFICATIONS` when the user enables an alert (and on first sign-in).
   An "About" line noting the APIs are unofficial and may change.
4. **Home-screen widget** (Jetpack Glance): configurable text or progress-bar view of selected signed-in providers' `primaryWindows` remaining + reset countdown; use a neutral base, visible gaps between provider cards, dashboard provider accents, an in-widget action that cycles background transparency without opening the app, and a settings shortcut for the remaining widget controls;
   tap opens `MainActivity`, and a separate Refresh action fetches current usage while respecting server backoff. Use a scrollable layout, adapt narrow widgets by stacking limits, respect the saved card order and remaining/used display mode, and distinguish stale/error states. Settings changes update existing widgets. Data: `AppGraph.get(context).repository.snapshot.value` mapped with
   `UsageFormat.card(state, repository.tokenOrigin(p), settings, nowSec, text = ResourceUsageText(context, settings.language))` — reuse, don't re-derive.
   Implement `UsageWidgetUpdater.updateAll` with `GlanceAppWidget.updateAll`, swallow exceptions. Register receiver + `appwidget-provider` XML
   (resizable; sensible minWidth/minHeight; `updatePeriodMillis="0"` — the repository pushes updates).

## Visual direction

Material 3, dynamic color on Android 12+ with a solid fallback palette, full light/dark support, edge-to-edge.
Give each of the four providers its own default accent color (a `Provider` → color mapping, exhaustive `when`) so cards are distinguishable at a glance, and let the user override it per provider from the card settings sheet (`ProviderCardUi.accentArgb`, set with `vm.setProviderColor`; null means default). Identify each provider by its own mark via `ui/components/ProviderLogo` (Claude, OpenAI for Codex, Gemini, Grok vector drawables in `res/drawable/ic_provider_*.xml`; single-color marks are tinted with the theme's content color). The dashboard top bar shows the full-color app icon and title left-aligned (`ic_app_logo.xml`, kept in sync with the launcher foreground). Calm, data-dense, glanceable; large numerals for the two primary meters.
Replace the placeholder launcher icon (`res/drawable/ic_launcher_foreground.xml`, adaptive icon) with an original gauge-style icon
and add a monochrome layer. Put every user-facing string in `res/values/strings.xml` **and** provide a complete Traditional Chinese (Taiwan) translation in `res/values-zh-rTW/strings.xml` (natural Taiwan usage, e.g. 剩餘, 已使用, 重置, 點數, 自動儲值). Text produced by `UsageFormat` (reset and pace text, "updated" times, window labels, credit lines) comes from `UsageText`, and known logic-layer messages (errors, sign-in and import messages) are translated by `UsageText.message`, so both follow the app language through `ResourceUsageText`. Don't re-derive them; plan and model names from providers stay as the provider spells them.
Add `@Preview`s with sample `ProviderCardUi` data (fake data only in previews).

## Code style

Write normal, readable Kotlin: one statement per line, standard formatting, and split the UI into files under `ui/` (e.g. `ui/theme/`, `ui/dashboard/`, `ui/signin/`, `ui/settings/`, `ui/components/`). No extremely long lines.

## Done means

`JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 ./gradlew --offline :app:assembleDebug :app:testDebugUnitTest` succeeds.
