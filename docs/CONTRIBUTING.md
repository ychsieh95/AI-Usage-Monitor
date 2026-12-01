# Contributing

Issues and pull requests are welcome. Coding agents and human contributors follow the same rules, which are written down in [AGENTS.md](../AGENTS.md); this page summarizes them.

## Requirements

- JDK 17 (for example `/usr/lib/jvm/java-17-openjdk-amd64`)
- Android SDK with compile SDK 36
- An Android 9 (API 28) or later device or emulator for manual testing

The Gradle wrapper (Gradle 8.13, AGP 8.13.2, Kotlin 2.2.10) is included. Do not upgrade Gradle, the Android Gradle Plugin, or Kotlin as part of an unrelated change.

## Before submitting a change

```sh
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64
bash tools/test.sh          # JVM unit tests + bilingual history checks
bash tools/build-debug.sh   # required for any source or resource change
```

For UI changes, install the debug build (`adb install -r app/build/outputs/apk/debug/app-debug.apk`) and check the affected screen in both light and dark themes. Use signed-out states or `@Preview` sample data with fictional accounts. Do not sign in to real accounts on a shared emulator, and do not include real usage figures, e-mail addresses, or plan details in screenshots.

## Guidelines

- **Keep changes focused.** Add or update unit tests in `app/src/test/` for behavior changes, especially parsers and anything in `ui/UsageFormat.kt`.
- **Respect the logic/UI boundary.** UI code in `ui/` uses only the contract in `ui/UiModels.kt`, `ui/MainViewModel.kt`, `ui/UsageFormat.kt`, `ui/UsageText.kt`, and `ui/BrowserLauncher.kt`. If the contract changes, update [UI_BRIEF.md](UI_BRIEF.md) in the same change.
- **Adding a provider** touches every layer: an OAuth client in `auth/`, a lenient parser in `parse/`, a `UsageApi` in `net/`, a `ProviderClient` in `AppGraph.kt`, credential import in `auth/CredentialImport.kt`, a sign-in branch in `MainViewModel`, and parser tests.
- **Parse defensively.** The usage endpoints are unofficial. Treat every field as optional, never crash on unexpected responses, keep the last good reading on error, and note in a code comment where each constant came from (CLI version or upstream source file).
- **No new network destinations.** The app talks only to each provider's own sign-in and usage hosts. Do not add analytics, crash reporting, ads, or any other service.
- **Keep translations in sync.** Interface text in `res/values/` and `res/values-zh-rTW/` must match, and so must `README.md` and `README.zh-TW.md`. Do not hard-wrap prose in README or agent instruction files.
- **Record every change** in the right bilingual history pair under [update-history/](update-history/): `app/` for changes that affect the installed app, `project/` for tooling, tests, and documentation. Add entries under the `Unreleased` (`未發行`) group, sorted alphabetically by English title, with matching Traditional Chinese entries. `tools/test.sh` checks this.

## Credentials and secrets

- Never commit OAuth tokens, credential files, captured API responses containing tokens or account identifiers, keystores, or their passwords. `keystore.properties`, `debug-keystore.properties`, and `*.keystore` / `*.jks` files are ignored by Git; keep it that way.
- Do not read your own desktop credential files (`~/.claude/.credentials.json`, `~/.codex/auth.json`, `~/.gemini/oauth_creds.json`, `~/.grok/auth.json`) while developing or testing. Use fictional fixtures in unit tests.
- Never log tokens or include them in error messages, snapshots, or test output.

## Development signing

Debug builds use the package ID `cc.holey.aiusagemonitor`. To sign them with a dedicated local key instead of the standard Android debug key, create the ignored `debug-keystore.properties` with `storeFile` (relative to the repository root), `storePassword`, `keyAlias`, and `keyPassword`. Release builds are signed separately with the upload key described by an untracked `keystore.properties`.

## Release builds

Releases are prepared by the maintainer; contributors do not need the upload key. Closed testing, open testing, and production releases follow the same steps:

- Confirm the release track, version name, and version code before changing release metadata or building.
- Build the Android App Bundle with `./gradlew :app:bundleRelease`, signed with the Play upload key from `keystore.properties`, and verify that its signing certificate matches the previous accepted upload.
- Archive the bundle and its R8 mapping file in `build/outputs/release/version-VERSION_CODE (VERSION_NAME)/`. All tracks share this folder; quote the path in shell commands because it contains a space and parentheses.
- Store screenshots are regenerated only when the maintainer confirms. All tracks share one set: raw captures in `store-listing/screenshots/app/` and finished panels in `store-listing/screenshots/store/` (see [store-listing/screenshots/](store-listing/screenshots/)).
- Save each version's Google Play "What's new" text in English (US) and Traditional Chinese (Taiwan) under [store-listing/release-notes/](store-listing/release-notes/), within Play's 500-character limit.

The full checklist is in the "Release builds" section of [AGENTS.md](../AGENTS.md).
