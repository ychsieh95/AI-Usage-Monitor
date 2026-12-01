# Emulator screenshot workflow

[English (US)](README.md) | [繁體中文（台灣）](README.zh-TW.md)

This workflow captures real emulator pixels from the app's real screens. `capture.sh` builds and installs the debug app, then opens the debug-only `ScreenshotDemoActivity`, which renders the dashboard and its sheets with deterministic fictional data from `DemoFixtures`. The demo runs in a separate `:screenshot` process where `UsageMonitorApp` skips all startup work, so it never reads tokens, contacts a provider, posts notifications, schedules background work, or changes settings or history. Release builds do not merge `app/src/debug/`, so they contain neither the activity nor the fixtures.

The fixed fixture clock is `2026-06-15 09:41:00 Asia/Taipei` (`DemoFixtures.REFERENCE_TIME`), and every account is `alex@example.com`. The readings pass through the app's own `UsageFormat`, so each screen shows exactly what the app would show for the same usage. To change the fictional readings, edit `app/src/debug/java/cc/holey/aiusagemonitor/DemoFixtures.kt`, then run `bash tools/test.sh`.

## Requirements

- Linux with Bash and Python 3.
- The Android SDK with platform tools and the emulator, plus a complete JDK 17 for `tools/build-debug.sh`.
- An existing phone-profile AVD in portrait orientation, such as `Pixel_7_API_36d0`.
- KVM access when hardware acceleration is required.

Set `ANDROID_SDK_ROOT` or `ANDROID_HOME` when the SDK is not at `$HOME/Android/Sdk`. List existing AVDs with:

```bash
"${ANDROID_SDK_ROOT:-${ANDROID_HOME:-$HOME/Android/Sdk}}/emulator/emulator" -list-avds
```

The script deliberately does not download a system image, create or wipe an AVD, or clear app data. The debug build uses the canonical package ID, so an existing install signed with a different key must be removed by hand before the script can install over it.

## Capture

From the repository root, capture both languages for a release. The shared captures are written to `docs/store-listing/screenshots/app`, which is also the default when `--output` is omitted:

```bash
docs/store-listing/screenshots/capture.sh --avd "Pixel_7_API_36d0" \
  --output docs/store-listing/screenshots/app --locale all
```

To use a running emulator, check `adb devices -l` and select it explicitly:

```bash
docs/store-listing/screenshots/capture.sh --serial emulator-5554 --no-start \
  --output docs/store-listing/screenshots/app --locale all
```

`--locale all` writes separate `en-US/` and `zh-TW/` directories under the output directory, overwriting earlier captures with the same file names; `--locale en-US` or `--locale zh-TW` writes one. Use `--scenarios history,settings` for a subset, `--keep-emulator` to keep an emulator the script started, and `--timeout` to change the boot wait (180 seconds by default). Run `capture.sh --help` for every option.

The tool refuses physical devices, always scopes device commands with `adb -s`, locks portrait orientation, switches the status bar to System UI demo mode (09:41, full battery, no notification icons), and restores rotation and the status bar afterwards. It waits for a `screenshot-ready:SCENARIO` line from the `ScreenshotDemo` logcat tag, confirms that the isolated `:screenshot` process is running, and validates the PNG signature and portrait dimensions. It never resizes or crops.

| Scenario | Real app screen | Output |
| --- | --- | --- |
| `dashboard` | Dashboard with all four provider cards | `01-dashboard.png` |
| `history` | Claude Code usage history, last 24 hours | `02-history.png` |
| `card-settings` | Claude Code card settings | `03-card-settings.png` |
| `settings` | Settings | `04-settings.png` |
| `widget-settings` | Widget settings | `05-widget-settings.png` |
| `dark-theme` | Dashboard in the dark theme | `06-dark-theme.png` |

Bottom sheets open partially expanded, exactly as they do in the app. Captures use the app's brand colors rather than wallpaper-based dynamic color, so they do not depend on the emulator's wallpaper.

There is no capture for the home-screen widget or the always-on notification. Both read the real usage repository, and the demo never feeds fictional data into it; inventing those images would misrepresent the product.

## Folder layout

Closed testing, open testing, and production releases share one set of screenshots. `app/` holds the raw captures from `capture.sh`, and `store/` holds the finished Play Store panels:

```text
docs/store-listing/screenshots/app/en-US/01-dashboard.png
…
docs/store-listing/screenshots/app/zh-TW/06-dark-theme.png
docs/store-listing/screenshots/store/STYLE-NAME/en-US/
docs/store-listing/screenshots/store/STYLE-NAME/zh-TW/
docs/store-listing/screenshots/store/STYLE-NAME/source/
```

Keep each finished visual treatment in its own descriptive `STYLE-NAME` folder and never overwrite one style with another. A style's `source/` folder holds its background artwork and, when the panels are generated, the script that renders them from the `app/` captures, such as `python3 -I docs/store-listing/screenshots/store/midnight-panorama/source/render.py`. Screenshots are refreshed only after a release build and only when the user confirms, as described in the "Release builds" section of [AGENTS.md](../../../AGENTS.md). Because every track uses the same set, a refresh for one release replaces the screenshots for all tracks; earlier sets remain in Git history.

The store-level graphics belong at the root of `docs/store-listing/`: `app-icon.png` (512 × 512 PNG with alpha, rendered from the launcher icon's visible 72 × 72 dp region) and `feature-graphic.png` (1024 × 500 PNG without alpha) for English, with `feature-graphic.zh-TW.png` for the Traditional Chinese listing. `docs/store-listing/graphics-source/generate.py` regenerates all three from `launcher-icon.svg`, a conversion of the launcher vector, and each locale's dark-theme capture.

## Safety and troubleshooting

- **`adb` not found:** set the SDK environment variable or install Platform-Tools in SDK Manager.
- **ADB cannot open its server socket:** run the script from a normal host terminal; a restricted container or coding-agent sandbox can block ADB.
- **Unauthorized or offline:** let the AVD finish booting and inspect `adb devices -l`; select an emulator in the `device` state.
- **Multiple devices or AVD already running:** `--avd` reuses the single running emulator with that AVD name; otherwise pass `--serial`.
- **Install failure:** an app signed with another key is already installed. Uninstall it manually after confirming it holds no data you need.
- **Startup timeout:** increase `--timeout`, check KVM permissions and free storage, then inspect `/tmp/ai-usage-monitor-emulator-PORT.log`.
- **Scenario did not report ready:** run `adb -s SERIAL logcat -d -s ScreenshotDemo` and check for an unsupported scenario or a crash.

All records are fictional and local. Never replace them with real accounts, e-mail addresses, plans, usage, tokens, or credentials files. Captures must show only functionality that the app implements; framing, captions, or marketing artwork belongs in a separate, truthfully labeled step.
