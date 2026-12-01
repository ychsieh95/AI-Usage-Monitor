# Repository instructions for coding agents

These instructions apply to the entire repository. Codex reads this file directly; Claude Code imports it through `CLAUDE.md`. [繁體中文（台灣）](AGENTS.zh-TW.md) is a translation of this file; `AGENTS.md` takes precedence if they differ.

## Project context

- AI Usage Monitor is an Android app written in Kotlin with Jetpack Compose, Material 3, WorkManager, and Jetpack Glance. It shows subscription usage (5-hour and weekly limits, per-model quotas, credits, and auto-reload status) for Claude Code, Codex, Gemini, and Grok. App source and resources are in `app/src/main/`; JVM unit tests are in `app/src/test/`.
- Read `README.md` for build and feature details. Keep English (`README.md`, the default) and Traditional Chinese (Taiwan) (`README.zh-TW.md`) documentation consistent when changing either, and keep English and Traditional Chinese interface text consistent in `res/values/` and `res/values-zh-rTW/`.
- Do not hard-wrap prose in any README file, `AGENTS.md`, `AGENTS.zh-TW.md`, or `CLAUDE.md`. Keep each paragraph on one source line, regardless of length. Preserve Markdown structure, including separate headings, list items, table rows, blank lines, and code-block formatting.
- Google Play listing text is in `docs/store-listing/description/en-US/` and `docs/store-listing/description/zh-TW/`. When a change adds, removes, or alters a feature described there, update both locales in the same change and keep them within Play's limits (80 characters for the short description, 4,000 for the full description).
- Keep changes focused and preserve existing user work. Do not edit generated build output or signing keys as source files.
- When changing `AGENTS.md`, update `AGENTS.zh-TW.md` in the same change so both files keep the same sections, rules, and paths.

## Architecture and ownership

- The logic layer lives in `model/`, `parse/`, `auth/`, `net/`, `data/`, `notify/`, `work/`, and `AppGraph.kt`. The UI layer lives in `ui/` and `res/`.
- The UI contract is `ui/UiModels.kt`, `ui/MainViewModel.kt`, `ui/UsageFormat.kt`, `ui/UsageText.kt`, and `ui/BrowserLauncher.kt`. UI code reads only these models and calls only `MainViewModel` actions; it must not reach into the logic packages. Presentation logic (percentages, severity, countdowns, pace, credit text) belongs in `UsageFormat` with unit tests, not in composables.
- Every word `UsageFormat` generates goes through `UsageText`: callers pass `ResourceUsageText` for the app language, and the `UsageText.English` default keeps unit tests locale-independent. When adding generated text, add a `UsageText` method, its `fmt_` strings in both `res/values/` and `res/values-zh-rTW/`, and a matching `UsageText.English` value. When adding or changing a fixed English message in the logic layer (errors, OAuth or import exceptions, sign-in hints), add or update its pattern in `UsageMessages` and its `msg_` strings in both locales; `UsageTextTest` checks that they stay in step.
- Visual and interaction design follows `docs/UI_BRIEF.md`. When the contract changes, update `docs/UI_BRIEF.md` in the same change.
- Every provider is wired through the same path: an OAuth client in `auth/`, a lenient parser in `parse/`, a `UsageApi` in `net/`, a `ProviderClient` in `AppGraph`, credential import in `auth/CredentialImport.kt`, and a sign-in branch in `MainViewModel`. Adding a provider means touching each of these and adding parser tests.

## Network, credentials, and privacy

- The app talks only to each provider's own auth and usage hosts. Do not add analytics, crash reporting, ads, or any other network destination without an explicit user request.
- The usage endpoints are unofficial and undocumented. Parse defensively (every field optional), never crash on unexpected shapes, keep the last good reading on error, and record where each constant came from (CLI version or upstream source file) in a code comment.
- Treat OAuth tokens as secrets. Never log them, never include them in error messages or snapshots, and never commit real credentials, credential files, or captured responses containing tokens or account identifiers. Tokens stay in the Keystore-encrypted `TokenStore` and are excluded from backup and device transfer.
- Do not read local desktop credential files (for example `~/.claude/.credentials.json`, `~/.codex/auth.json`, `~/.gemini/oauth_creds.json`, or `~/.grok/auth.json`) during development or testing. Use fictional fixtures in unit tests.
- Refresh logic must persist rotated refresh tokens before using them, stay serialized through `UsageRepository.refresh`, and respect `Retry-After` and the minimum refresh interval.

## Required history for every change

- Every task that changes repository files must record each change in the appropriate bilingual history pair before the task is complete.
- Record changes that affect the installed app in `docs/update-history/app/README.en-US.md` and `docs/update-history/app/README.zh-TW.md`. Do not add repository maintenance, tooling, test infrastructure, documentation-only work, or coding-agent instructions to them.
- Record repository maintenance, tooling, test infrastructure, documentation-only work, and coding-agent instructions in `docs/update-history/project/README.en-US.md` and `docs/update-history/project/README.zh-TW.md`. If a task includes both app and project changes, update both bilingual pairs with their respective details.
- Describe each distinct change clearly. Related edits can share one entry; do not create a separate entry for every file or for the history edit itself.
- Add entries to the existing upcoming version group. If none exists, create one upcoming version group above the released versions, following the repository's version naming. Use `Unreleased` in English and `未發行` in Traditional Chinese.
- Use `## VERSION (DATE)` for version groups and `### Change title` for entries. Entry bodies in the app history must be plain-text paragraphs so they can be shown in the app later.
- Sort entries alphabetically by English title within each version. Mirror that entry order in Traditional Chinese. Keep versions, dates, and changes aligned between both files.
- Preserve released history. Do not bump `version.properties` merely to record a development change. When preparing a release, keep the released history heading consistent with its `versionName`.

## Verification and completion

- Use the Gradle wrapper with JDK 17: `export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64`, then `./gradlew ...`. Do not upgrade the Android Gradle Plugin, Kotlin, or Gradle versions without an explicit user request.
- Run `bash tools/test.sh` after every change. It runs the JVM unit tests and checks the bilingual history structure, separation, and alphabetical ordering.
- For Android source or resource changes, also run `bash tools/build-debug.sh`.
- After UI changes, install the debug build on the virtual device and verify the affected screen in light and dark themes. Use only signed-out states or `@Preview` sample data with fictional accounts; never sign in to real accounts on a shared emulator or capture real usage, e-mail addresses, or plan details in screenshots. Report any device or tooling limitation that prevents completion.
- The debug-only screenshot demo lives in `app/src/debug/` (`ScreenshotDemoActivity` and `DemoFixtures`) and runs in the isolated `:screenshot` process, where `UsageMonitorApp` skips all startup work. Keep its data fictional, keep it out of `app/src/main/`, and keep the scenario list in `ScreenshotDemoActivity`, `docs/store-listing/screenshots/capture.sh`, and both screenshot READMEs in step. When a change alters a captured screen, run `capture.sh` on the virtual device and inspect the affected images.
- Before finishing, check that every change is represented in the appropriate bilingual history pair. Report what changed, which checks passed, and any checks that could not run.

## Git commit messages

- Do not hard-wrap commit messages. Write the subject and each body paragraph or bullet as a single line, and separate paragraphs with a blank line. This applies to commits you create and to messages you suggest for the user to commit.

## Release builds

These rules apply to every Google Play release track: closed testing, open testing, and production.

- Before preparing a release, use the release track, version name, and version code supplied by the user. If any of them is missing or ambiguous, ask the user to provide or confirm it before changing release metadata or building artifacts.
- Archive release artifacts under `build/outputs/release/version-VERSION_CODE (VERSION_NAME)/`, where `VERSION_CODE` is the confirmed numeric Android version code and `VERSION_NAME` is the confirmed version name, for example `build/outputs/release/version-1 (1.0.0)/`. All tracks share this folder, so do not create per-track copies of the same version; quote the path in shell commands because it contains a space and parentheses.
- The Android App Bundle (`.aab`) for upload must be signed with the existing Play upload key described by an untracked `keystore.properties`. Never present an unsigned bundle as upload-ready, and never commit keystores or their passwords. Verify the final archived bundle signature and confirm that its signing-certificate fingerprint matches the previous accepted Play upload bundle.
- After every release build, ask the user whether to regenerate the screenshots for this release. Do not refresh or modify any screenshots unless the user confirms. If the user declines, leave all screenshot files unchanged and note in the release report that screenshots were not regenerated.
- If the user confirms, refresh all English (US) and Traditional Chinese (Taiwan) screenshots from the same source revision on the virtual device using the debug screenshot demo. Run `bash docs/store-listing/screenshots/capture.sh --serial EMULATOR_SERIAL --no-start --locale all --output docs/store-listing/screenshots/app` to update `docs/store-listing/screenshots/app/en-US/` and `docs/store-listing/screenshots/app/zh-TW/`, inspect the captured images, and record the refresh in the bilingual project history before reporting the release complete.
- When regenerating screenshots, also update the finished English (US) and Traditional Chinese (Taiwan) Play Store screenshots under `docs/store-listing/screenshots/store/`. Keep each complete visual treatment in a descriptive style-name subdirectory, with its own `en-US/`, `zh-TW/`, and `source/` directories; do not overwrite one style with another. Preserve each style consistently across every panel and both locales, use concise feature-led copy and framed current app captures, keep the panel composition, visual progression, and translated meaning aligned between locales, and inspect every finished image before reporting the release complete.
- Before reporting a release complete, save its Google Play "What's new" text to `docs/store-listing/release-notes/en-US/VERSION_NAME.txt` and `docs/store-listing/release-notes/zh-TW/VERSION_NAME.txt`, where `VERSION_NAME` is the confirmed version name. Each file holds the same text as the matching locale in the reported version information, stays within Play's 500-character limit, and ends with a single newline. Do not change the files of earlier versions; if a version is rebuilt before upload, update its own files.
- After completing a release, provide a Git commit message that follows the style of previous release commits and names the track, such as `Release 1.0.0 (1) to production`. If the release changes include `AGENTS.md`, provide two commit messages: one for all release changes except `AGENTS.md` and its corresponding project-history entry, and one for `AGENTS.md` with that history entry.

Use this exact version-information format when reporting a completed release:

```php-template
<zh-TW>
在此輸入或貼上 zh-TW 的版本資訊
</zh-TW>
<en-US>
在此輸入或貼上 en-US 的版本資訊
</en-US>
```
