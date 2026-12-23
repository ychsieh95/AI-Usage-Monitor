# AI Usage Monitor

[![Android 9+](https://img.shields.io/badge/Android-9%2B-3DDC84?logo=android&logoColor=white)](https://developer.android.com/about/versions/pie) [![CI](https://github.com/ychsieh95/AI-Usage-Monitor/actions/workflows/ci.yml/badge.svg)](https://github.com/ychsieh95/AI-Usage-Monitor/actions/workflows/ci.yml) [![Google Play](https://img.shields.io/badge/Google_Play-AI_Usage_Monitor-414141?logo=googleplay&logoColor=white)](https://play.google.com/store/apps/details?id=cc.holey.aiusagemonitor)

[English](README.md) | [繁體中文（台灣）](README.zh-TW.md)

AI Usage Monitor 是一款 Android 應用程式，顯示你的 AI 程式開發訂閱還剩下多少用量，支援 **Claude Code**、**Codex**、**Gemini** 與 **Grok**。每張服務卡片會顯示用量限制與重置倒數、點數及自動儲值狀態。透過主畫面小工具與通知，不必開啟應用程式也能掌握狀況。

本應用程式只會連線到各服務提供者自己的登入與用量伺服器，不含廣告、分析或追蹤功能。本專案與 Anthropic、OpenAI、Google 或 xAI 無關聯。

<a href="https://play.google.com/store/apps/details?id=cc.holey.aiusagemonitor"><img alt="立即前往 Google Play 下載" src="https://play.google.com/intl/en_us/badges/static/images/badges/zh-tw_badge_web_generic.png" height="80"></a>

## 功能特色

- **用量限制一目了然：**每個限制時段都會顯示剩餘（或已使用）百分比、重置倒數，以及已經過時間的標記。
- **使用速度警示：**依目前的使用速度推估，例如「照目前速度：約 1 小時 20 分後用完」，讓你在達到上限前放慢腳步。
- **點數與自動儲值：**顯示預付餘額、額外用量相對於上限的花費，以及自動儲值（自動加值）是否開啟。
- **用量記錄：**點選卡片上的「記錄」按鈕，即可查看過去 30 分鐘、1 小時、12 小時、24 小時、7 天或 30 天的用量圖表與已儲存的記錄。可使用匯出按鈕將圖表儲存為 PNG 或 JPG 圖片。記錄只保存在此裝置上 30 天，登出該服務時會一併刪除。
- **各服務卡片設定：**使用每張用量卡片的設定按鈕，選擇卡片顏色，並分別設定低剩餘用量門檻與重置通知。
- **背景更新：**開啟應用程式時每 120 秒檢查一次各服務，在背景時每 30 分鐘更新一次。開啟時的間隔可從各卡片的設定按鈕分別調整（60 秒以下會顯示速率限制警告），背景間隔則在設定中調整。背景工作由 Android WorkManager 處理，不需要特殊的背景執行權限，但系統可能為了節省電力而延後執行。
- **卡片順序：**在儀表板或設定中選擇「調整卡片順序」，即可將服務往上或往下移動。順序會儲存並套用至儀表板與小工具，已登入的服務會排在前面。
- **主畫面小工具：**在設定中選擇「新增主畫面小工具」，或從啟動器的小工具選單新增。可選擇文字或進度條模式及要顯示的服務、調整大小或捲動內容，並可點選「更新」讀取最新用量或點選服務開啟應用程式。
- **常駐通知：**在設定中開啟「在固定通知中顯示用量」，即可在通知欄持續顯示所有已登入服務的用量限制。每次更新（包括背景更新）都會同步內容，提供「更新」動作，被滑掉或重新開機後也會重新出現。
- **語言與主題：**可在設定中讓應用程式與小工具跟隨裝置語言，或切換為美式英文或繁體中文（台灣），並選擇跟隨系統、淺色或深色的應用程式主題。
- **剩餘或已使用：**可將整個應用程式切換為顯示「剩餘」或「已使用」百分比。

## 各服務顯示的內容

| | Claude Code | Codex | Gemini | Grok |
| --- | --- | --- | --- | --- |
| 限制 | 5 小時、每週，以及特定模型的每週限制（例如 Opus） | 5 小時、每週，以及其他模型限制 | 各模型配額（Pro／Flash／Flash-Lite），通常每日重置 | SuperGrok 每週用量池（各 Grok 產品共用） |
| 點數 | 額外用量相對於每月上限的花費 | 預付點數餘額 | — | 預付餘額，以及隨用隨付花費相對於上限 |
| 自動儲值 | 若有明確欄位則依其顯示，否則依額外用量開啟／關閉 | 若有明確欄位則依其顯示，否則為「未知」 | — | 自動加值規則（啟用或停用） |
| 用量來源 | `api.anthropic.com/api/oauth/usage` | `chatgpt.com/backend-api/wham/usage` | `cloudcode-pa.googleapis.com` `retrieveUserQuota` | `cli-chat-proxy.grok.com/v1/billing` |

這些是官方 CLI 使用的相同**非官方**端點，可能隨時變更而不另行通知。若無法讀取回應，卡片會顯示錯誤並保留最後一次的正確數值。

## 登入

每個服務在手機上都有自己的工作階段，並使用與官方 CLI 相同的登入方式：

- **Claude Code：**在 claude.ai 核准後，將頁面上顯示的 `code#state` 貼回應用程式。應用程式只要求 `user:profile user:inference` 權限範圍。
- **Codex：**在 auth.openai.com 登入。應用程式會監聽 `127.0.0.1:1455`，與 Codex CLI 使用相同的回呼位址，因此會自動完成登入。
- **Gemini：**透過 Gemini CLI 用戶端以 Google 帳號登入，並經由本機回呼自動完成。
- **Grok：**透過 SpaceXAI（`auth.x.ai`）以 Grok Build 用戶端登入，並經由本機回呼自動完成。

若自動登入沒有回到應用程式，請複製瀏覽器最後的網址，貼到登入畫面中。

> **Gemini 帳號類型：**Google 自 2026-06-18 起停止為個人、Google AI Pro 與 Ultra 帳號提供 Gemini CLI 配額，這些方案已移轉至 Antigravity。Google Workspace 與 Gemini Code Assist 帳號仍可使用。遇到不支援的帳號時，Gemini 卡片會清楚說明原因，而不會一再重試。

**進階：匯入桌面版憑證。**除了登入，也可以貼上 CLI 的憑證檔案：

| 服務 | 檔案 | 是否與桌面版共用工作階段？ |
| --- | --- | --- |
| Claude Code | `~/.claude/.credentials.json` | 是。更新權杖會輪替，任一裝置更新後，另一方可能需要重新登入。 |
| Codex | `~/.codex/auth.json` | 是，同樣有輪替的問題。 |
| Gemini | `~/.gemini/oauth_creds.json` | 是，但 Google 不會輪替更新權杖，因此桌面版會維持登入。 |
| Grok | `~/.grok/auth.json` | 是，同樣有輪替的問題。 |

能在手機上登入時，請優先使用登入方式。

## 隱私與安全

- OAuth 權杖以 Android Keystore 保管的 AES-GCM 金鑰加密，並排除於雲端備份與裝置轉移之外。
- 權杖只會傳送給簽發它的服務提供者，不會被記錄或放入錯誤訊息中。
- 輪替後的更新權杖會先保存再使用。更新作業會依序執行，因此背景更新與前景輪詢不會互相衝突。
- 收到 HTTP 429 時會遵守 `Retry-After`（或等待 5 分鐘），且非強制的更新若間隔不到 25 秒會略過。

## 建置

需求：JDK 17 與 Android SDK（compile SDK 36）。專案已附 Gradle wrapper（Gradle 8.13、AGP 8.13.2、Kotlin 2.2.10）。

GitHub Actions（[.github/workflows/ci.yml](.github/workflows/ci.yml)）會在每次推送至 `main` 及每個 Pull Request 時執行相同的測試與 Debug 建置，並將 Debug APK 保留為建置產物 14 天。CI 永遠無法存取發行簽署金鑰。

```sh
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64
bash tools/test.sh          # 單元測試與記錄檔檢查
bash tools/build-debug.sh   # app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

偵錯版與正式版皆使用標準套件 ID `cc.holey.aiusagemonitor` 與正常的在地化應用程式名稱。若要使用專屬的開發簽署金鑰，請建立已排除追蹤的 `debug-keystore.properties`，設定 `storeFile`（相對於儲存庫根目錄）、`storePassword`、`keyAlias` 與 `keyPassword`，並指向本機金鑰庫，例如 `.signing/development.keystore`。若沒有此檔案，Gradle 會使用標準 Android 偵錯金鑰。後續更新請保留相同的本機金鑰庫與設定檔，切勿將它們提交至版本控制。

Google Play 發行建置為以 Play 上傳金鑰簽署的 Android App Bundle，金鑰由已排除追蹤、包含相同四個設定的 `keystore.properties` 描述；若沒有此檔案，發行建置會維持未簽署。請以 `./gradlew :app:bundleRelease` 建置。封閉測試、公開測試與正式版發行採用相同步驟：每個版本的套件與 R8 對應檔封存在 `build/outputs/release/version-VERSION_CODE (VERSION_NAME)/`，所有管道共用 [docs/store-listing/screenshots/](docs/store-listing/screenshots/) 中的同一組商店截圖，每個版本的「最新異動」文字則儲存在 [docs/store-listing/release-notes/](docs/store-listing/release-notes/)。完整的發行檢查清單請見 [AGENTS.zh-TW.md](AGENTS.zh-TW.md)。

需要 Android 9（API 28）以上版本。

### 網站更新紀錄

holey.cc 的[更新紀錄頁面](https://holey.cc/Tools/AiUsageMonitor/History/zh-tw)會讀取兩份應用程式記錄檔的副本。發行後，若尚未設定，請先將 `.env.example` 複製為 `.env` 並填入設定，再執行 `bash tools/sync-history.sh`，將檔案複製到本機的 HoleyCC 專案與伺服器。指令稿會先列出要執行的動作並詢問；加上 `-n` 則只檢查與比較。需要可透過 SSH 存取伺服器。

## 專案結構

```text
app/src/main/java/cc/holey/aiusagemonitor/
  model/   領域型別（UsageWindow、CreditInfo、AutoReloadStatus、ProviderState…）
  parse/   各服務的寬鬆 JSON 解析器（有單元測試）
  auth/    PKCE、各服務 OAuth、本機回呼伺服器、憑證匯入、Keystore 權杖儲存
  net/     OkHttp 與各用量 API 用戶端
  data/    UsageRepository（更新、重試、退避）、設定、快照快取
  notify/  AlertEvaluator（純函式）與通知
  work/    WorkManager 定期更新
  ui/      UI 合約（MainViewModel、UiModels、UsageFormat）、畫面、主題、小工具
```

邏輯與 UI 彼此分離：畫面只使用 `ui/UiModels.kt` 中的合約，設計指引位於 [docs/UI_BRIEF.md](docs/UI_BRIEF.md)。貢獻者與程式開發代理的規則請見 [AGENTS.zh-TW.md](AGENTS.zh-TW.md)，變更記錄位於 [docs/update-history/](docs/update-history/)。Google Play 商店資訊文字與模擬器截圖流程（使用 `app/src/debug/` 中僅供 Debug、採用虛構資料的示範模式）位於 [docs/store-listing/](docs/store-listing/)。
