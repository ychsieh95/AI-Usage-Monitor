# AI Usage Monitor

[![Android 9+](https://img.shields.io/badge/Android-9%2B-3DDC84?logo=android&logoColor=white)](https://developer.android.com/about/versions/pie) [![CI](https://github.com/ychsieh95/AI-Usage-Monitor/actions/workflows/ci.yml/badge.svg)](https://github.com/ychsieh95/AI-Usage-Monitor/actions/workflows/ci.yml) [![Google Play](https://img.shields.io/badge/Google_Play-AI_Usage_Monitor-414141?logo=googleplay&logoColor=white)](https://play.google.com/store/apps/details?id=cc.holey.aiusagemonitor)

[English](README.md) | [繁體中文（台灣）](README.zh-TW.md)

AI Usage Monitor is an Android app that shows how much of your AI coding subscriptions you have left: **Claude Code**, **Codex**, **Gemini**, and **Grok**. Each provider card shows its usage limits with reset countdowns, credits, and auto-reload status. A home-screen widget and notifications keep you informed without opening the app.

The app talks only to each provider's own sign-in and usage servers. It has no ads, analytics, or tracking, and this project is not affiliated with Anthropic, OpenAI, Google, or xAI.

<a href="https://play.google.com/store/apps/details?id=cc.holey.aiusagemonitor"><img alt="Get it on Google Play" src="https://play.google.com/intl/en_us/badges/static/images/badges/en_badge_web_generic.png" height="80"></a>

## Features

- **Usage limits at a glance:** shows remaining (or used) percentage, a reset countdown, and a time-elapsed marker for every limit window.
- **Burn-rate warning:** projects your current pace, for example "At this pace: runs out in ~1h 20m", so you can slow down before you hit a limit.
- **Credits and auto-reload:** shows prepaid balances, extra-usage spend against its cap, and whether auto-reload (auto top-up) is on.
- **Usage history:** tap the History button on a card to see a chart and a list of saved readings for the last 30 minutes, 1 hour, 12 hours, 24 hours, 7 days, or 30 days. Use the export button to save the chart as a PNG or JPG image. Records stay on the device for 30 days and are deleted when you sign out of that provider.
- **Per-provider card settings:** use the settings button on each usage card to pick its card color and choose its low-remaining threshold and reset notifications.
- **Background refresh:** checks each provider every 120 seconds while the app is open and every 30 minutes in the background. The while-open interval is set per provider from the settings button on its card (60 seconds or less shows a rate-limit warning); the background interval is in Settings. Android WorkManager handles background work without a special background permission, although the system may delay it to protect battery.
- **Card order:** use “Reorder cards” on the dashboard or in Settings to move providers up or down. Your order is saved for the dashboard and widget; signed-in providers stay first.
- **Home-screen widget:** add it from Settings with “Add home-screen widget”, or from your launcher’s widget picker. Choose text or progress-bar mode and which providers appear. Resize or scroll it, tap Refresh for current usage, or tap a provider to open the app.
- **Always-on notification:** turn on “Show usage in a pinned notification” in Settings to keep every signed-in provider’s limits in the notification shade. It updates with each refresh, including background refresh, offers a Refresh action, and comes back if swiped away or after a restart.
- **Language and theme:** in Settings, follow the device language or switch the app and widget between English (US) and Traditional Chinese (Taiwan), and choose a System, Light, or Dark app theme.
- **Remaining or used:** switch the whole app between "left" and "used" percentages.

## What is shown per provider

| | Claude Code | Codex | Gemini | Grok |
| --- | --- | --- | --- | --- |
| Limits | 5-hour, weekly, and model-scoped weekly (for example Opus) | 5-hour, weekly, and additional model limits | Per-model quotas (Pro / Flash / Flash-Lite), usually daily | Weekly SuperGrok pool (shared across Grok products) |
| Credits | Extra-usage spend against the monthly cap | Prepaid credit balance | — | Prepaid balance and on-demand spend against its cap |
| Auto-reload | Explicit flag if present, otherwise extra usage on/off | Explicit flag if present, otherwise Unknown | — | Auto top-up rule (enabled or disabled) |
| Usage source | `api.anthropic.com/api/oauth/usage` | `chatgpt.com/backend-api/wham/usage` | `cloudcode-pa.googleapis.com` `retrieveUserQuota` | `cli-chat-proxy.grok.com/v1/billing` |

These are the same **unofficial** endpoints the official CLIs use. They can change without notice. When a response can't be read, the card shows an error and keeps the last good reading.

## Signing in

Each provider gets its own session on the phone, using the same sign-in method as its official CLI:

- **Claude Code:** approve on claude.ai, then paste the `code#state` shown on the page into the app. The app requests only the `user:profile user:inference` scopes.
- **Codex:** sign in on auth.openai.com. The app listens on `127.0.0.1:1455`, the same callback Codex CLI uses, so sign-in finishes automatically.
- **Gemini:** sign in with Google through the Gemini CLI client. Sign-in finishes automatically through a local callback.
- **Grok:** sign in through SpaceXAI (`auth.x.ai`) with the Grok Build client. Sign-in finishes automatically through a local callback.

If an automatic sign-in doesn't return to the app, copy the final browser URL and paste it into the sign-in sheet.

> **Gemini account types:** On 2026-06-18, Google stopped serving Gemini CLI quota to personal, Google AI Pro, and Ultra accounts; those plans moved to Antigravity. Google Workspace and Gemini Code Assist accounts still work. For unsupported accounts, the Gemini card shows a clear message instead of retrying.

**Advanced: importing desktop credentials.** Instead of signing in, you can paste a CLI credentials file:

| Provider | File | Shares the desktop session? |
| --- | --- | --- |
| Claude Code | `~/.claude/.credentials.json` | Yes. Refresh tokens rotate, so after either device refreshes, the other may need to sign in again. |
| Codex | `~/.codex/auth.json` | Yes, with the same rotation caveat. |
| Gemini | `~/.gemini/oauth_creds.json` | Yes, but Google doesn't rotate refresh tokens, so the desktop stays signed in. |
| Grok | `~/.grok/auth.json` | Yes, with the same rotation caveat. |

Prefer signing in on the phone when you can.

## Privacy and security

- OAuth tokens are encrypted with an AES-GCM key held in the Android Keystore. They are excluded from cloud backup and device transfer.
- Tokens are sent only to the provider that issued them. They are never logged or included in error messages.
- Rotated refresh tokens are saved before they are used. Refreshes are serialized, so a background refresh and a foreground poll never race each other.
- The app honours `Retry-After` on HTTP 429 (or backs off for 5 minutes) and skips unforced refreshes closer than 25 seconds apart.

## Build

Requirements: JDK 17 and the Android SDK (compile SDK 36). The Gradle wrapper (Gradle 8.13, AGP 8.13.2, Kotlin 2.2.10) is included.

GitHub Actions ([.github/workflows/ci.yml](.github/workflows/ci.yml)) runs the same tests and debug build on every push to `main` and every pull request, and keeps the debug APK as a build artifact for 14 days. CI never has access to release signing keys.

```sh
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64
bash tools/test.sh          # unit tests + history checks
bash tools/build-debug.sh   # app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Debug and release builds use the canonical package ID `cc.holey.aiusagemonitor` and the normal localized app name. For a dedicated development signing key, create the ignored `debug-keystore.properties` file with `storeFile` (relative to the repository root), `storePassword`, `keyAlias`, and `keyPassword`, pointing to a local keystore such as `.signing/development.keystore`. Without that file, Gradle uses the standard Android debug key. Keep the same local keystore and properties for subsequent updates; never commit them.

Google Play release builds are Android App Bundles signed with the Play upload key, described by the ignored `keystore.properties` file with the same four keys; without it, release builds stay unsigned. Build one with `./gradlew :app:bundleRelease`. Closed testing, open testing, and production releases follow the same steps: each version's bundle and R8 mapping file are archived in `build/outputs/release/version-VERSION_CODE (VERSION_NAME)/`, all tracks share one set of store screenshots in [docs/store-listing/screenshots/](docs/store-listing/screenshots/), and each version's "What's new" text is saved in [docs/store-listing/release-notes/](docs/store-listing/release-notes/). The full release checklist is in [AGENTS.md](AGENTS.md).

The app requires Android 9 (API 28) or later.

### Website update history

The [update history page](https://holey.cc/Tools/AiUsageMonitor/History) on holey.cc reads copies of both app history files. After a release, copy `.env.example` to `.env` and fill it in if you have not done so, then run `bash tools/sync-history.sh` to copy the files to the local HoleyCC project and the server. It shows what it will do and asks first; add `-n` to only check and compare. It needs SSH access to the server.

## Project layout

```text
app/src/main/java/cc/holey/aiusagemonitor/
  model/   domain types (UsageWindow, CreditInfo, AutoReloadStatus, ProviderState…)
  parse/   lenient JSON parsers for each provider (unit-tested)
  auth/    PKCE, per-provider OAuth, loopback callback server, credential import, Keystore token store
  net/     OkHttp and the usage API clients
  data/    UsageRepository (refresh, retry, backoff), settings, snapshot cache
  notify/  AlertEvaluator (pure) and notifications
  work/    WorkManager periodic refresh
  ui/      UI contract (MainViewModel, UiModels, UsageFormat), screens, theme, widget
```

Logic and UI are kept separate: screens use only the contract in `ui/UiModels.kt`, and design guidance lives in [docs/UI_BRIEF.md](docs/UI_BRIEF.md). Contributor and coding-agent rules are in [AGENTS.md](AGENTS.md). Change history is in [docs/update-history/](docs/update-history/). Google Play listing text and the emulator screenshot workflow, which uses a debug-only demo with fictional data from `app/src/debug/`, are in [docs/store-listing/](docs/store-listing/).
