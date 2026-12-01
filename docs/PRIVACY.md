# Privacy

AI Usage Monitor is an Android app that runs entirely on your device. It has no telemetry, analytics, crash reporting, advertising, or server of its own. The project is not affiliated with Anthropic, OpenAI, Google, or xAI.

This policy covers every Google Play release of the app: closed testing, open testing, and production. All tracks receive the same build for a given version, with the same behavior described here. The debug-only screenshot demo, which uses fictional data, is not included in release builds.

## What the app connects to

The app connects only to the sign-in and usage servers of the providers you sign in to. Each OAuth token is sent only to the provider that issued it.

| Provider | Sign-in and token refresh | Usage |
| --- | --- | --- |
| Claude Code | `claude.com`, `platform.claude.com` | `api.anthropic.com` |
| Codex | `auth.openai.com` | `chatgpt.com` |
| Gemini | `accounts.google.com`, `oauth2.googleapis.com` | `cloudcode-pa.googleapis.com` |
| Grok | `auth.x.ai` (and the endpoints its OpenID discovery document lists) | `cli-chat-proxy.grok.com` |

Providers you have not signed in to are never contacted. Sign-in pages open in your browser (a Custom Tab when available), so your provider password is entered on the provider's own site and is never seen by the app. During sign-in, some providers redirect back to a short-lived listener on `127.0.0.1` on the phone; it accepts one callback and then closes.

The usage requests return account-level figures such as limit percentages, reset times, credits, auto-reload status, plan type, and the account e-mail address. The app does not read, send, or store your conversations, prompts, code, or files.

## What is stored on the device

All data is kept in the app's private storage:

- **OAuth tokens** for each signed-in provider, encrypted with an AES-GCM key held in the Android Keystore.
- **Latest usage snapshot** for each provider, including the account e-mail address and plan shown on its card, so the dashboard and widget can show the last reading while offline.
- **Usage history:** limit percentages and reset times with timestamps, kept for 30 days. It contains no tokens or account details.
- **Settings:** language, theme, refresh intervals, card order and colors, alert thresholds, and widget and notification preferences.

Signing out of a provider deletes its tokens and its usage history and clears its card. Uninstalling the app removes everything.

The app disables Android cloud backup. Tokens, the usage snapshot, usage history, and settings are also excluded from device-to-device transfer, and tokens cannot be decrypted on another device because the Keystore key never leaves the phone.

## Where usage is shown

Usage figures appear in the app, in the home-screen widget if you add one, and in notifications. Low-remaining and reset alerts, and the optional always-on usage notification, are controlled in Settings and per-provider card settings. Notification content follows your device's lock-screen notification settings.

When you export a history chart, the app saves a PNG or JPG image only to the location you choose in the system file picker. Nothing is shared unless you share that file yourself.

## Importing desktop credentials

If you choose to paste a CLI credentials file instead of signing in, the app reads only the text you paste. It never reads files from your computer. For providers that rotate refresh tokens, the phone and desktop then share one session, so one of them may need to sign in again after the other refreshes.

## Permissions

- **Internet and network state:** to reach the provider hosts listed above.
- **Notifications:** for usage alerts and the optional always-on notification.
- **Run at startup:** only to restore the always-on notification after a reboot or app update.

The source code is public, so these behaviors can be inspected.
