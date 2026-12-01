# Security Policy

## Supported version

Security fixes are provided for the latest published version.

## Reporting a vulnerability

Use the repository's private GitHub Security Advisory reporting flow. Do not post OAuth tokens, credential files, authorization codes, account e-mail addresses, or raw API responses in a public issue. If a reproduction needs a response body, redact tokens and account identifiers first.

## Trust boundary

**Credentials.** OAuth tokens are encrypted with a 256-bit AES-GCM key generated in and held by the Android Keystore, and the ciphertext is stored in app-private storage. Tokens are excluded from cloud backup and device-to-device transfer. If the key becomes unusable, for example after a restore onto another device, the stored tokens are discarded and the provider is shown as signed out.

**Network.** All provider traffic uses HTTPS through OkHttp with the system trust store. Each token is sent only to the provider that issued it (see [PRIVACY.md](PRIVACY.md) for the full host list). Tokens and request headers are never logged, and error bodies kept for display are truncated and must not contain tokens. The app has no analytics, crash reporting, or other third-party network destination.

**Sign-in.** Every provider uses OAuth with PKCE, matching its official CLI. The Claude Code client requests only the `user:profile user:inference` scopes. Codex, Gemini, and Grok sign-in redirect to a one-shot HTTP listener bound to `127.0.0.1` only; it answers a single matching callback and closes, or closes when sign-in times out or is cancelled. It is not reachable from other devices on the network. Manual paste of a callback URL or `code#state` is supported when the redirect does not return to the app.

**Token refresh.** Refreshes are serialized through `UsageRepository`, so background and foreground refreshes never race. A rotated refresh token is saved before it is used. A refresh token that has expired or been revoked surfaces as a "sign in again" error instead of retrying. The app honours `Retry-After` on HTTP 429 (or backs off for 5 minutes) and skips unforced refreshes closer than 25 seconds apart.

**Unofficial endpoints.** The usage endpoints are the same undocumented ones the providers' CLIs use. Responses are parsed leniently with every field optional; an unexpected response produces an error on the card and keeps the last good reading rather than crashing.

**Exported components.** The launcher activity, the home-screen widget receiver, and the boot receiver are exported because the system must reach them. The widget receiver can only redraw the widget. The boot receiver acts only on the system's boot-completed and app-updated broadcasts, which other apps cannot send, and then only re-posts the always-on notification. The notification's Refresh and swipe-away actions go to a separate, non-exported receiver that only the app's own notification can trigger, so other apps cannot force usage refreshes. No exported component accepts data that can read or change credentials.

**Imported credentials.** Pasted desktop credential files are parsed in memory and stored only through the encrypted token store. The pasted text itself is not kept.
