# Project update history

## Unreleased

### Commit message wrapping rule

Adds a "Git commit messages" section to `AGENTS.md` and `AGENTS.zh-TW.md`: commit messages must not be hard-wrapped, so the subject and each body paragraph or bullet stay on one line.

### Contributor release documentation

Adds a "Release builds" section to `docs/CONTRIBUTING.md` summarizing the shared release steps for every track, the per-version archive folder, the shared store screenshots, and the release notes folder, and adds `ui/UsageText.kt` to its list of UI contract files.

### Google Play listing link

Adds a Google Play badge, the official "Get it on Google Play" badge image, and a link to the published app listing to `README.md` and `README.zh-TW.md`, and mentions Google Play in the GitHub repository description.

### Image processing with Codex

`CLAUDE.md` now says that Claude Code can hand image processing to Codex with `codex exec`, and must inspect every resulting image before reporting the task complete.

### Merged release instructions

Combines the separate closed testing, open testing, and production release sections of `AGENTS.md` and `AGENTS.zh-TW.md` into one "Release builds" section that applies to every track. The release track now has to be confirmed along with the version name and code, and the release commit message names the track.

### Merged release output folder

Replaces the separate per-track archive folders (`build/outputs/closed-testing/alpha/`, `build/outputs/open-testing/`, and `build/outputs/production/`) in `AGENTS.md` and `AGENTS.zh-TW.md` with one shared folder, `build/outputs/release/version-VERSION_CODE (VERSION_NAME)/`, used by closed testing, open testing, and production releases. Moves the existing 1.0.0 (version code 1) artifacts to `build/outputs/release/version-1 (1.0.0)/`.

### Merged screenshot folders

Moves the store screenshots from `docs/store-listing/screenshots/production/` to `docs/store-listing/screenshots/app/` and `docs/store-listing/screenshots/store/`, shared by closed testing, open testing, and production releases. Updates `AGENTS.md`, `AGENTS.zh-TW.md`, both screenshot READMEs, `render.py`, and `generate.py` to the new paths, and changes the `capture.sh` default output to `docs/store-listing/screenshots/app`.

### Privacy policy release coverage

States in `docs/PRIVACY.md` that the policy covers closed testing, open testing, and production releases alike, that all tracks receive the same build for a version, and that the debug-only screenshot demo is not part of release builds.

### Release build documentation

Adds release build instructions to the Build section of `README.md` and `README.zh-TW.md`: upload-key signing through `keystore.properties`, the `bundleRelease` task, the shared per-version archive folder used by every release track, the shared store screenshots, and the release notes folder.

### Release notes rule in agent instructions

Adds a rule to every release section of `AGENTS.md` and `AGENTS.zh-TW.md`: before reporting a release complete, save its Google Play "What's new" text to `docs/store-listing/release-notes/<locale>/VERSION_NAME.txt` for English (US) and Traditional Chinese (Taiwan), matching the reported version information and within Play's 500-character limit. Also fixes "a open testing release" to "an open testing release".

### Screenshot README release wording

Updates both screenshot READMEs for the shared screenshot set: captures are described per release instead of per track, the `capture.sh` default output is noted, a refresh is noted to replace the screenshots for every track, and the instructions link points to the "Release builds" section of each locale's agent instructions.

### Store listing README

Adds `docs/store-listing/README.md` and its Traditional Chinese translation `README.zh-TW.md`, describing the listing folder layout shared by every release track, the description limits, the per-version release notes, the graphics generator, and links to the screenshot workflow and release instructions.

### Version name 1.0.0

Renames the first release from 0.1.0 to 1.0.0 (version code unchanged at 1): updates `versionName` in `version.properties`, the released history headings, the release-notes file names under `docs/store-listing/release-notes/`, and the version examples in `AGENTS.md`, `AGENTS.zh-TW.md`, and both store listing READMEs.

### Website update history sync script

Adds `tools/sync-history.sh`, which copies both app history files to the HoleyCC project and the holey.cc server, verifies them, and checks that the live update history page shows the newest released version. The server and folders come from an ignored `.env` file, described by `.env.example`, and both READMEs explain how to use it.

## 1.0.0 (2026-11-23)

### Always-on notification documentation and tests

Adds unit tests for the always-on notification's per-provider usage line, including stale readings and providers without usage. Updates the UI contract and bilingual READMEs with the always-on notification setting.

### Card order and widget verification

Adds unit tests for saved provider order, duplicate and unknown values, newly added providers, and boundary moves. Updates the UI contract and bilingual READMEs with card-order controls and widget pinning, scrolling, refresh, and display settings.

### Codex sign-in regression tests

Adds fictional network fixtures covering DNS recovery during device-code requests, approval polling, and browser and device authorization-code exchange, plus bounded retries for persistent DNS failures. Covers system-resolver fallback after active-network lookup errors or missing networks, successful primary resolution, and persistent lookup failures. Adds regression coverage for an in-flight DNS failure followed by a foreground wait, code expiry while backgrounded, and cancellation before network access resumes.

### Coding-agent instructions

Adds `AGENTS.md`, its Traditional Chinese translation `AGENTS.zh-TW.md`, and `CLAUDE.md`, covering the logic/UI ownership boundary, credential safety, bilingual documentation and history rules, verification, and release handling.

### Contributor, privacy, and security documentation

Rewrites `docs/CONTRIBUTING.md`, `docs/PRIVACY.md`, and `docs/SECURITY.md` for the Android app, replacing content carried over from an unrelated desktop project. They now cover the Gradle build, test and history requirements, and credential rules for contributors; the provider hosts contacted, on-device data, backup exclusions, and permissions; and the Keystore token storage, OAuth and loopback sign-in, refresh, and exported-component trust boundary.

### Development signing

Removes the debug package suffix and supports a dedicated local development signing key through ignored debug-keystore.properties. Documents the canonical package ID, local signing configuration, and keeping the same private key for future updates, while keeping release upload signing separate.

### Documentation

Adds the English `README.md` (default) and Traditional Chinese `README.zh-TW.md`, and the UI design brief in `docs/UI_BRIEF.md`. The brief now describes provider logos, the full-color top-bar icon, per-provider card colors, and the usage history sheet, and unit tests cover history recording, storage, and formatting.

### GitHub Actions CI

Adds `.github/workflows/ci.yml`, which runs the unit tests and history checks and builds the debug APK on every push to `main`, every pull request, and on demand, keeping the APK as a 14-day artifact and uploading test reports on failure. It uses read-only repository permissions and never has access to release signing keys, and uses Node 24 action versions (`actions/checkout@v7`, `actions/setup-java@v6`, `actions/upload-artifact@v7`, and `gradle/actions/setup-gradle@v5`, which stays MIT-licensed). Adds a CI badge and a CI note to both READMEs, and documents the About section in `docs/UI_BRIEF.md`.

### Localized usage text tests

Adds unit tests for the generated-text abstraction: window labels and card text are routed through it, English output is unchanged, English string resources match the built-in English text, both locales have the same generated-text keys and placeholders, and every logic-layer message pattern matches its English resource. The screenshot demo now renders this text in the captured locale, and `AGENTS.md`, `AGENTS.zh-TW.md`, and `docs/UI_BRIEF.md` describe how to add generated text and messages.

### Production app screenshots

Adds the first English (US) and Traditional Chinese (Taiwan) app screenshots under `docs/store-listing/screenshots/production/app/`: dashboard, usage history, card settings, settings, widget settings, and the dark-theme dashboard. They were captured with `capture.sh` on the `Pixel_7_API_36d0` emulator at 1080 × 2400 from fictional demo data, with the Chinese usage text in place.

### Production store screenshots

Adds the first finished Play Store panels in the `midnight-panorama` style under `docs/store-listing/screenshots/production/store/`, in English (US) and Traditional Chinese (Taiwan). Each 1080 × 2400 panel pairs a short feature headline with the matching unedited production capture in a device frame, over one shared panorama background. `source/` holds the panorama and `render.py`, which regenerates every panel from the app captures.

### Project setup and tooling

Sets up the Gradle wrapper build (Gradle 8.13, AGP 8.13.2, Kotlin 2.2.10, JDK 17), JVM unit tests for parsers, OAuth helpers, alerts, formatting, and the repository, and the `tools/test.sh` and `tools/build-debug.sh` scripts.

### Release signing

Signs release builds with the Play upload key described by an untracked `keystore.properties`; without that file, release builds stay unsigned. Builds the first production Android App Bundle for version 1.0.0 (version code 1) and archives it with its R8 mapping file under `build/outputs/production/version-1/`.

### Release track instructions

Splits the release-build instructions in `AGENTS.md` and `AGENTS.zh-TW.md` into closed testing, open testing, and production tracks, matching the LINE Notification Enhancer project. Each track has its own artifact folder, Play upload-key signature verification, a confirmation step before regenerating screenshots, and per-track app and store screenshot folders. Adds a rule to keep the bilingual Play listing text in step with feature changes.

### Screenshot demo mode and capture script

Adds a debug-only `ScreenshotDemoActivity` with fictional `DemoFixtures` that renders the real dashboard, history, card settings, settings, widget settings, and dark-theme screens through the app's own formatting. It runs in an isolated `:screenshot` process where app startup skips tokens, polling, notifications, and background work, and release builds do not include it. Adds `docs/store-listing/screenshots/capture.sh`, which builds and installs the debug app on an emulator, captures English (US) and Traditional Chinese (Taiwan) screenshots with a fixed demo status bar, and validates each PNG. Extracts the dashboard top app bar into a shared composable, adds fixture unit tests, and updates the screenshot READMEs, READMEs, and release instructions to use the script.

### Store icon and feature graphic

Adds the Google Play hi-res icon `docs/store-listing/app-icon.png` (512 × 512 with alpha) and feature graphics `docs/store-listing/feature-graphic.png` and `docs/store-listing/feature-graphic.zh-TW.png` (1024 × 500 without alpha) for the English and Traditional Chinese listings, created with Codex. The icon is rendered from a faithful SVG conversion of the launcher's adaptive icon, cropped to the 72 × 72 dp region launchers show so the mark fills the square, and the feature graphic pairs the app name in a rounded icon tile and a short tagline with the dark-theme production capture. `docs/store-listing/graphics-source/` holds the SVG and the generator script.

### Store listing text

Adds `docs/store-listing/` with English (US) and Traditional Chinese (Taiwan) Google Play short and full descriptions, the 1.0.0 "What's new" release notes in `release-notes/<locale>/1.0.0.txt` (each under Play's 500-character limit), plus bilingual screenshot guidance covering the per-track and locale folder layout, captured screens, store graphic sizes, and fictional-data rules.
