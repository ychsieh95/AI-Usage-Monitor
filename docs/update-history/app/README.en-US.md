# App update history

## 1.0.0 (2026-11-23)

### About section in Settings

Settings now ends with an About section showing the app version, the author, an e-mail link to contact@holey.cc, the contact page, and a link to the source code on GitHub, followed by the note about unofficial provider APIs.

### Always-on usage notification

Settings has a new Always-on notification switch. When it is on, a silent, pinned notification lists every signed-in provider's main limits on one line that scrolls sideways when it is too long to fit (expand the notification to see each provider on its own wrapped line), shows whether the percentages are remaining or used in its title, and shows when usage was last updated. It updates with each refresh, including background refresh, has a Refresh action, comes back if it is swiped away, and is restored after the phone restarts. Turning the switch off removes it.

### App icon and provider logos

The top bar now shows the full-color app icon instead of a tinted outline, with the icon and title aligned to the left. Provider cards, the sign-in sheet, card settings, and the list of providers to connect show the Claude, OpenAI (Codex), current multicolor Gemini, and Grok logos instead of a letter or colored dot.

### App identity and naming

Uses cc.holey.aiusagemonitor as the installed package ID for development builds and restores the normal localized app name, replacing the temporary Codex fix installation.

### Card ordering

Adds a Reorder cards action to the dashboard and Settings. Move providers up or down with accessible arrow controls; the order is saved automatically and shared with the home-screen widget. Signed-in providers remain ahead of signed-out providers.

### Claude Code and Codex usage monitoring

Shows Claude Code and Codex 5-hour and weekly limits with reset countdowns, burn-rate warnings, credits, and auto-reload status. Accounts are signed in on the phone with each provider's OAuth flow, or imported from desktop credential files, and tokens are encrypted with the Android Keystore.

### Codex device-code sign-in

Codex now signs in with a one-time code that you enter on the OpenAI page, and the app finishes sign-in when you return. This replaces the localhost browser redirect, which could not reach the app on phones that freeze background apps, such as Samsung devices. The browser redirect remains available as a secondary option.

### Codex sign-in background recovery

Pauses Codex sign-in requests while the app is in the background and resumes them when you return from the browser. This prevents phones that restrict background network access from ending device-code sign-in with a DNS error. Expired codes are rejected before another request is sent, and cancellation still stops a pending sign-in.

### Codex sign-in network recovery

Falls back to Android’s system resolver when active-network DNS fails, so a network-specific lookup error does not immediately block sign-in. Retries brief DNS lookup failures throughout Codex sign-in, including while waiting for device-code approval and exchanging the authorization code. Persistent DNS failures stop after three attempts so the app can show the existing network guidance.

### Custom card colors

Each provider's card settings now include a card color choice. The selected color is used for the card's accent strip, usage bars, and the home-screen widget, and Reset returns to the provider's default color. The settings button is now labeled as card settings.

### Date and time format option

Settings has a new Date and time format choice, used for usage history records, the history chart caption, and retry times. Choose yyyy/MM/dd HH:mm (the default), yyyy-MM-dd HH:mm, dd/MM/yyyy HH:mm, MM/dd/yyyy with 12-hour time, or the device's own format; each choice is shown with the current time as an example.

### Even-pace dot on usage bars

The dot on each usage bar now marks an even pace through the reset window in both display modes. In Remaining mode it sits where the amount left would be if usage were spread evenly, so a bar that ends before the dot means usage is running fast; in Used mode a bar past the dot means the same. Tap the dot to open a dialog that explains it, shows how much of the window has passed, and illustrates with example bars what using too fast and using slowly look like; screen readers announce the same and offer the dot as a button.

### Gemini and Grok support

Adds Gemini per-model quotas through Google sign-in, and the Grok weekly usage pool, prepaid balance, on-demand spending, and auto top-up status through SpaceXAI sign-in. Gemini personal, AI Pro, and Ultra accounts show a clear unsupported-account message because Google no longer serves Gemini CLI quota to them.

### Home-screen widget, alerts, and background refresh

Adds a resizable home-screen widget, notifications for low remaining usage and limit resets, refreshing every 60 seconds while the app is open, and configurable background refresh. Settings can pin the widget to a supported launcher, with manual setup instructions for other launchers. The widget now follows saved card order and remaining/used mode, scrolls through connected providers, stacks limits at narrow widths, shows stale and error states, includes a Refresh action, and uses readable light and dark colors.

### Language, widget, and per-provider alert settings

Adds an English and Traditional Chinese language selector, text and progress-bar widget modes, background transparency, controls for which providers appear in the widget, and alert settings on each provider card. Redesigned widget and alert configuration sheets use spacious option cards, clear descriptions, aligned controls, provider accents, and visual mode previews. The home-screen widget now uses a neutral palette, visible spacing between distinct provider cards, dashboard-matched accents, and a direct settings shortcut. Its header cycles transparency through 0%, 25%, 50%, 75%, and 100% without opening the app; each tap advances to the next level, and the widget also shows setting and usage changes while it stays active. Settings also explains that scheduled refresh uses Android WorkManager without a special background permission and may be delayed by battery management.

### Modernized dashboard and Codex sign-in

Refreshes the dashboard and sign-in experience with a compact app bar, clearer account cards, streamlined usage meters, and a polished responsive sign-in sheet. Codex sign-in now resolves through Android's active network to recover cleanly after VPN changes, retries brief DNS lookup failures, explains persistent network problems clearly, and offers browser sign-in as a fallback.

### Notification Refresh limited to the app

Other apps on the phone can no longer trigger the always-on notification's Refresh or re-post actions, so they cannot force extra usage requests to providers. The notification still comes back after a reboot or app update, and its Refresh button works as before.

### Per-provider refresh interval

The while-open refresh interval moved from Settings to each provider's card settings, so each provider can be checked on its own schedule, and is chosen with a slider from 30 seconds to 15 minutes (30 sec, 1, 2, 5, 10, and 15 min) that shows intervals of a minute or more in minutes. The default is now 120 seconds instead of 60, because frequent checks could make Claude's usage service answer "Rate limited by the usage service". Choosing 60 seconds or less shows a warning about this. Installs that still used the old 60-second default move to 120 seconds; other chosen intervals are kept for every provider.

### Rate-limit messages and retry time

When a provider is rate limiting, the card now says whether the usage service or the sign-in server is responsible, because renewing access can be limited separately from reading usage. The card also shows when the app will try again, for example "Retrying at 14:32".

### Red Sign out buttons in Settings

Sign out buttons in Settings, including the confirmation dialog, now use the theme’s red error color so the destructive action stands out in light and dark themes.

### Redesigned launcher icon

Introduces a completely new usage-gauge launcher icon with four unequal provider-colored ranges and a compact, precisely centered monospaced AI monogram. A matching meter-and-monogram silhouette preserves the concept for Android themed icons.

### Theme and system language options

Adds a Theme setting with System, Light, and Dark choices, and a System choice for Language that follows the device language. System is now the default for both. Theme applies to the app; the home-screen widget follows the device theme and the chosen language.

### Traditional Chinese usage details

Reset countdowns, burn-rate warnings, update times, limit names such as 5-hour and Weekly, credit and extra-usage lines, error messages, and sign-in hints now follow the app language. Traditional Chinese (Taiwan) shows them in Chinese on the dashboard, usage history, home-screen widget, and always-on notification; English text is unchanged. Plan and model names from providers are still shown as the provider spells them.

### Usage history

Each usage card has a new History button before its settings button. The app saves a record whenever a refresh brings new usage, and at least once an hour while usage stays the same, keeping 30 days of records on the device only. The history sheet shows a chart for each limit over the last 30 minutes, 1 hour, 12 hours, 24 hours, 7 days, or 30 days, starting from the last earlier record when usage has not changed within the period, followed by every record with its time, in the current remaining or used display mode. The caption above the chart, such as "Remaining · Last 24 hours · up to" its end time, shrinks slightly to stay on one line, moving "up to" and its time onto a second line only when it still would not fit. An export button in the sheet's header saves the chart, with a caption naming the provider, limit, display mode, period, and time, as a PNG or JPG image wherever you choose. Signing out of a provider deletes its history.

### Usage history stays on this device

Usage history is no longer copied to a new phone during device-to-device transfer, matching how sign-in tokens, cached usage, and settings are already handled. Cloud backup remains turned off.
