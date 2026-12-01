# 程式開發代理的儲存庫指示

[English (US)](AGENTS.md)

這些指示適用於整個儲存庫。此檔案是 `AGENTS.md` 的繁體中文（台灣）翻譯；Codex 直接讀取 `AGENTS.md`，Claude Code 則透過 `CLAUDE.md` 匯入 `AGENTS.md`。兩者內容不一致時，以 `AGENTS.md` 為準。

## 專案背景

- AI Usage Monitor 是以 Kotlin 搭配 Jetpack Compose、Material 3、WorkManager 與 Jetpack Glance 撰寫的 Android 應用程式。它會顯示 Claude Code、Codex、Gemini 與 Grok 的訂閱用量（5 小時與每週限制、各模型配額、點數及自動儲值狀態）。應用程式原始碼與資源位於 `app/src/main/`；JVM 單元測試位於 `app/src/test/`。
- 建置與功能細節請參閱 `README.md`。變更英文（`README.md`，預設）或繁體中文（台灣）（`README.zh-TW.md`）文件時，請保持兩者一致；`res/values/` 與 `res/values-zh-rTW/` 中的英文與繁體中文介面文字也必須保持一致。
- 不得在任何 README 檔案、`AGENTS.md`、`AGENTS.zh-TW.md` 或 `CLAUDE.md` 中對文字段落強制換行。無論長度為何，每個段落都應保持在單一原始碼行。保留 Markdown 結構，包括獨立的標題、清單項目、表格列、空白行及程式碼區塊格式。
- Google Play 商店資訊文字位於 `docs/store-listing/description/en-US/` 與 `docs/store-listing/description/zh-TW/`。若變更新增、移除或修改其中描述的功能，請在同一項變更中更新兩種語系，並符合 Play 的字數限制（簡短說明 80 個字元，完整說明 4,000 個字元）。
- 讓變更保持聚焦，並保留使用者既有的工作。不得將產生的建置輸出或簽署金鑰當作原始檔案編輯。
- 變更 `AGENTS.md` 時，請同步更新 `AGENTS.zh-TW.md`，使兩個檔案的章節、規則與路徑保持一致。

## 架構與分工

- 邏輯層位於 `model/`、`parse/`、`auth/`、`net/`、`data/`、`notify/`、`work/` 與 `AppGraph.kt`。UI 層位於 `ui/` 與 `res/`。
- UI 合約由 `ui/UiModels.kt`、`ui/MainViewModel.kt`、`ui/UsageFormat.kt`、`ui/UsageText.kt` 與 `ui/BrowserLauncher.kt` 組成。UI 程式碼只能讀取這些模型並呼叫 `MainViewModel` 的動作，不得直接存取邏輯層套件。呈現邏輯（百分比、嚴重程度、倒數、使用速度、點數文字）屬於 `UsageFormat` 並須有單元測試，不應寫在 composable 中。
- `UsageFormat` 產生的所有文字都必須經過 `UsageText`：呼叫端依應用程式語言傳入 `ResourceUsageText`，而預設的 `UsageText.English` 讓單元測試不受語系影響。新增產生的文字時，請新增 `UsageText` 方法、在 `res/values/` 與 `res/values-zh-rTW/` 中新增對應的 `fmt_` 字串，並提供相符的 `UsageText.English` 值。新增或變更邏輯層中固定的英文訊息（錯誤、OAuth 或匯入例外、登入提示）時，請在 `UsageMessages` 中新增或更新其樣式，並在兩種語系中提供 `msg_` 字串；`UsageTextTest` 會檢查兩者是否一致。
- 視覺與互動設計遵循 `docs/UI_BRIEF.md`。合約變更時，請在同一項變更中更新 `docs/UI_BRIEF.md`。
- 每個服務提供者都走相同的路徑：`auth/` 中的 OAuth 用戶端、`parse/` 中的寬鬆解析器、`net/` 中的 `UsageApi`、`AppGraph` 中的 `ProviderClient`、`auth/CredentialImport.kt` 中的憑證匯入，以及 `MainViewModel` 中的登入分支。新增服務提供者時須涵蓋上述每一處，並加入解析器測試。

## 網路、憑證與隱私

- 應用程式只會連線到各服務提供者自己的驗證與用量主機。未經使用者明確要求，不得加入分析、當機回報、廣告或任何其他網路目的地。
- 用量端點屬於非官方且未公開文件的 API。請以防禦性方式解析（每個欄位皆為選用）、遇到非預期格式時不得當機、發生錯誤時保留最後一次的正確數值，並在程式碼註解中記錄每個常數的來源（CLI 版本或上游原始碼檔案）。
- 將 OAuth 權杖視為機密。不得記錄權杖、不得將其放入錯誤訊息或快照，也不得提交真實憑證、憑證檔案，或含有權杖或帳號識別資訊的擷取回應。權杖只保存在以 Keystore 加密的 `TokenStore` 中，並排除於備份與裝置轉移之外。
- 開發或測試期間不得讀取本機桌面版憑證檔案（例如 `~/.claude/.credentials.json`、`~/.codex/auth.json`、`~/.gemini/oauth_creds.json` 或 `~/.grok/auth.json`）。單元測試請使用虛構的測試資料。
- 更新權杖的邏輯必須先保存輪替後的更新權杖再使用它、必須透過 `UsageRepository.refresh` 序列化執行，並遵守 `Retry-After` 與最短更新間隔。

## 每項變更必須記錄的歷程

- 每項變更儲存庫檔案的工作，都必須在完成前將每項變更記錄到適當的雙語記錄檔組。
- 影響已安裝應用程式的變更，請記錄在 `docs/update-history/app/README.en-US.md` 與 `docs/update-history/app/README.zh-TW.md`。不得加入儲存庫維護、工具、測試基礎設施、純文件工作或程式開發代理指示。
- 儲存庫維護、工具、測試基礎設施、純文件工作及程式開發代理指示，請記錄在 `docs/update-history/project/README.en-US.md` 與 `docs/update-history/project/README.zh-TW.md`。若工作同時包含應用程式與專案變更，請以各自的細節更新兩組雙語記錄檔。
- 清楚描述每項不同的變更。相關的編輯可共用一個項目；不要為每個檔案或記錄檔本身的編輯建立個別項目。
- 將項目加入既有的即將發行版本群組。若不存在，請依照儲存庫的版本命名方式，在已發行版本上方建立一個即將發行版本群組。英文使用 `Unreleased`，繁體中文使用 `未發行`。
- 版本群組使用 `## VERSION (DATE)`，項目使用 `### Change title`。應用程式記錄檔的項目內文必須是純文字段落，以便日後在應用程式中顯示。
- 在每個版本中，依英文標題的字母順序排列項目，並在繁體中文中沿用相同的項目順序。兩個檔案的版本、日期與變更內容必須保持一致。
- 保留已發行的記錄。不要只為了記錄開發中的變更而調升 `version.properties`。準備發行時，已發行記錄的標題必須與其 `versionName` 一致。

## 驗證與完成

- 使用 Gradle wrapper 搭配 JDK 17：`export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64`，然後執行 `./gradlew ...`。未經使用者明確要求，不得升級 Android Gradle Plugin、Kotlin 或 Gradle 版本。
- 每次變更後執行 `bash tools/test.sh`。它會執行 JVM 單元測試，並檢查雙語記錄檔的結構、分類與字母排序。
- 變更 Android 原始碼或資源時，也請執行 `bash tools/build-debug.sh`。
- 變更 UI 後，請在虛擬裝置上安裝偵錯版本，並以淺色與深色主題驗證受影響的畫面。只能使用未登入狀態或含虛構帳號的 `@Preview` 範例資料；不得在共用模擬器上登入真實帳號，也不得在螢幕截圖中擷取真實用量、電子郵件地址或方案資訊。若有裝置或工具限制導致無法完成，請回報。
- Debug 專用的截圖示範模式位於 `app/src/debug/`（`ScreenshotDemoActivity` 與 `DemoFixtures`），並在獨立的 `:screenshot` 處理程序中執行，`UsageMonitorApp` 會在該處理程序中略過所有啟動工作。請保持其資料為虛構、不得移入 `app/src/main/`，並讓 `ScreenshotDemoActivity`、`docs/store-listing/screenshots/capture.sh` 與兩份截圖 README 中的情境清單保持一致。若變更影響已擷取的畫面，請在虛擬裝置上執行 `capture.sh` 並檢查受影響的圖片。
- 完成前，請確認每項變更都已記錄在適當的雙語記錄檔組中。回報變更內容、通過的檢查，以及無法執行的檢查。

## Git 提交訊息

- 提交訊息不得硬換行。標題以及內文的每個段落或項目都須寫成單一行，段落之間以一個空行分隔。此規則適用於你建立的提交，以及你建議使用者提交的訊息。

## 發行建置

以下規則適用於所有 Google Play 發行管道：封閉測試、公開測試與正式版。

- 準備發行版本前，請使用使用者提供的發行管道、版本名稱與版本代碼。若任一值缺漏或不明確，請在變更發行中繼資料或建置產物前，請使用者提供或確認。
- 將發行產物封存在 `build/outputs/release/version-VERSION_CODE (VERSION_NAME)/`，其中 `VERSION_CODE` 是已確認的數字 Android 版本代碼，`VERSION_NAME` 是已確認的版本名稱，例如 `build/outputs/release/version-1 (1.0.0)/`。所有管道共用此資料夾，因此不得為同一版本建立各管道的副本；路徑含有空格與括號，在 shell 指令中請加上引號。
- 用於上傳的 Android App Bundle（`.aab`）必須以未納入版本控制的 `keystore.properties` 所描述的現有 Play 上傳金鑰簽署。不得將未簽署的套件當作可上傳版本，也不得提交金鑰庫或其密碼。請驗證最終封存套件的簽章，並確認其簽署憑證指紋與先前獲接受的 Play 上傳套件相符。
- 每次完成發行建置後，請詢問使用者是否要為此發行版本重新產生截圖。除非使用者確認，否則不得重新整理或修改任何截圖。若使用者拒絕，請保持所有截圖檔案不變，並在發行報告中註明未重新產生截圖。
- 若使用者確認，請在虛擬裝置上使用 Debug 截圖示範模式，從同一個原始碼版本重新擷取所有英文（美國）與繁體中文（台灣）截圖。執行 `bash docs/store-listing/screenshots/capture.sh --serial EMULATOR_SERIAL --no-start --locale all --output docs/store-listing/screenshots/app` 以更新 `docs/store-listing/screenshots/app/en-US/` 與 `docs/store-listing/screenshots/app/zh-TW/`，檢查擷取的圖片，並在回報發行完成前將此次更新記錄在雙語專案記錄中。
- 重新產生截圖時，也請更新 `docs/store-listing/screenshots/store/` 下已完成的英文（美國）與繁體中文（台灣）Play 商店截圖。將每種完整的視覺處理方式保存在以風格命名的子目錄中，各自包含 `en-US/`、`zh-TW/` 與 `source/` 目錄；不得以一種風格覆寫另一種風格。在每張面板與兩種語系中一致地保留各風格，使用精簡且以功能為主的文案及加框的最新應用程式畫面，讓各語系的面板構圖、視覺進程與翻譯含意保持一致，並在回報發行完成前檢查每張完成的圖片。
- 回報發行完成前，請將其 Google Play「最新異動」文字儲存至 `docs/store-listing/release-notes/en-US/VERSION_NAME.txt` 與 `docs/store-listing/release-notes/zh-TW/VERSION_NAME.txt`，其中 `VERSION_NAME` 是已確認的版本名稱。每個檔案的內容須與回報的版本資訊中對應語系的文字相同、符合 Play 的 500 字元限制，並以單一換行結尾。不得變更先前版本的檔案；若版本在上傳前重新建置，請更新該版本自己的檔案。
- 完成發行後，請提供符合先前發行提交風格並註明發行管道的 Git 提交訊息，例如 `Release 1.0.0 (1) to production`。若發行變更包含 `AGENTS.md`，請提供兩則提交訊息：一則涵蓋除 `AGENTS.md` 及其對應專案記錄項目以外的所有發行變更，另一則涵蓋 `AGENTS.md` 與該記錄項目。

回報已完成的發行時，請使用以下確切的版本資訊格式：

```php-template
<zh-TW>
在此輸入或貼上 zh-TW 的版本資訊
</zh-TW>
<en-US>
在此輸入或貼上 en-US 的版本資訊
</en-US>
```
