# 專案更新記錄

## 未發行

### 提交訊息不換行規則

在 `AGENTS.md` 與 `AGENTS.zh-TW.md` 新增「Git 提交訊息」章節：提交訊息不得硬換行，標題以及內文的每個段落或項目都須維持在單一行。

### 貢獻者發行文件

在 `docs/CONTRIBUTING.md` 新增「Release builds」章節，摘要說明所有管道共用的發行步驟、各版本封存資料夾、共用的商店截圖與發行說明資料夾，並在其 UI 合約檔案清單中加入 `ui/UsageText.kt`。

### Google Play 商店連結

在 `README.md` 與 `README.zh-TW.md` 加入 Google Play 徽章、官方「立即前往 Google Play 下載」徽章圖片與已上架應用程式頁面的連結，並在 GitHub 儲存庫說明中提及 Google Play。

### 使用 Codex 處理圖片

`CLAUDE.md` 現在說明 Claude Code 可透過 `codex exec` 將圖片處理交給 Codex，且必須在回報任務完成前檢查每張產出的圖片。

### 合併發行指示

將 `AGENTS.md` 與 `AGENTS.zh-TW.md` 中分開的封閉測試、公開測試與正式版發行章節合併為適用於所有管道的單一「發行建置」章節。現在須與版本名稱及版本代碼一併確認發行管道，發行提交訊息也須註明管道。

### 合併發行產物資料夾

將 `AGENTS.md` 與 `AGENTS.zh-TW.md` 中各管道分開的封存資料夾（`build/outputs/closed-testing/alpha/`、`build/outputs/open-testing/` 與 `build/outputs/production/`）改為封閉測試、公開測試與正式版發行共用的單一資料夾 `build/outputs/release/version-VERSION_CODE (VERSION_NAME)/`。並將現有 1.0.0（版本代碼 1）的產物移至 `build/outputs/release/version-1 (1.0.0)/`。

### 合併截圖資料夾

將商店截圖從 `docs/store-listing/screenshots/production/` 移至封閉測試、公開測試與正式版發行共用的 `docs/store-listing/screenshots/app/` 與 `docs/store-listing/screenshots/store/`。將 `AGENTS.md`、`AGENTS.zh-TW.md`、兩份截圖 README、`render.py` 與 `generate.py` 更新為新路徑，並將 `capture.sh` 的預設輸出改為 `docs/store-listing/screenshots/app`。

### 隱私權政策的發行涵蓋範圍

在 `docs/PRIVACY.md` 說明此政策同樣涵蓋封閉測試、公開測試與正式版發行，所有管道在同一版本中取得相同的建置，且僅供 Debug 的截圖示範模式不包含在發行建置中。

### 發行建置文件

在 `README.md` 與 `README.zh-TW.md` 的建置章節新增發行建置說明：透過 `keystore.properties` 以上傳金鑰簽署、`bundleRelease` 工作、所有發行管道共用的各版本封存資料夾、共用的商店截圖，以及發行說明資料夾。

### 代理指示中的發行說明規則

在 `AGENTS.md` 與 `AGENTS.zh-TW.md` 的每個發行章節新增規則：回報發行完成前，須將 Google Play「最新異動」文字儲存至美式英文與繁體中文（台灣）的 `docs/store-listing/release-notes/<locale>/VERSION_NAME.txt`，內容須與回報的版本資訊一致，並符合 Play 的 500 字元限制。另修正英文版中「a open testing release」的文法。

### 截圖 README 發行用語

更新兩份截圖 README 以配合共用的截圖組：改以發行版本而非發行管道描述擷取、註明 `capture.sh` 的預設輸出、說明重新擷取會取代所有管道的截圖，並將指示連結指向各語系代理指示的「發行建置」章節。

### 商店資訊 README

新增 `docs/store-listing/README.md` 及其繁體中文翻譯 `README.zh-TW.md`，說明所有發行管道共用的商店資訊目錄結構、說明文字長度限制、各版本的發行說明、圖片產生腳本，並連結至截圖流程與發行指示。

### 版本名稱 1.0.0

將第一個發行版本從 0.1.0 改名為 1.0.0（版本代碼維持 1）：更新 `version.properties` 中的 `versionName`、已發行記錄的版本標題、`docs/store-listing/release-notes/` 下的發行說明檔名，以及 `AGENTS.md`、`AGENTS.zh-TW.md` 與兩份商店資訊 README 中的版本範例。

### 網站更新紀錄同步指令稿

新增 `tools/sync-history.sh`，將兩份應用程式記錄檔複製到 HoleyCC 專案與 holey.cc 伺服器、驗證檔案，並檢查線上的更新紀錄頁面是否顯示最新的已發行版本。伺服器與資料夾設定取自不納入版本控制的 `.env`，格式請見 `.env.example`；兩份 README 皆說明使用方式。

## 1.0.0 (2026-11-23)

### 常駐通知文件與測試

新增常駐通知各服務用量文字的單元測試，涵蓋上次讀取的資料與沒有用量的服務。更新 UI 合約與雙語 README，說明常駐通知設定。

### 卡片順序與小工具驗證

新增服務順序單元測試，涵蓋已儲存順序、重複及未知值、新增服務與邊界移動。更新 UI 合約與雙語 README，說明卡片順序控制，以及小工具釘選、捲動、更新與顯示設定。

### Codex 登入迴歸測試

新增虛構網路測試資料，涵蓋裝置代碼請求、核准輪詢、瀏覽器與裝置授權碼交換期間的 DNS 恢復，以及持續 DNS 失敗時的重試次數限制。另涵蓋目前使用中網路查詢失敗或無可用網路時改用系統解析器、主要解析器成功，以及持續查詢失敗的情況。另新增迴歸測試，涵蓋傳送中的請求遇到 DNS 失敗後等待回到前景、背景等待期間代碼過期，以及恢復網路存取前取消登入。

### 程式開發代理指示

新增 `AGENTS.md`、其繁體中文翻譯 `AGENTS.zh-TW.md` 與 `CLAUDE.md`，內容涵蓋邏輯與 UI 的分工界線、憑證安全、雙語文件與記錄規則、驗證方式及發行流程。

### 貢獻、隱私與安全性文件

為 Android 應用程式重寫 `docs/CONTRIBUTING.md`、`docs/PRIVACY.md` 與 `docs/SECURITY.md`，取代沿用自無關桌面專案的內容。內容現涵蓋貢獻者的 Gradle 建置、測試與更新記錄要求及憑證規則；連線的服務主機、裝置上的資料、備份排除與權限；以及 Keystore 權杖儲存、OAuth 與本機回呼登入、權杖更新和對外公開元件的信任邊界。

### 開發簽署

移除偵錯版套件後綴，並透過已排除追蹤的 debug-keystore.properties 支援專屬的本機開發簽署金鑰。文件說明標準套件 ID、本機簽署設定，以及後續更新須保留相同私密金鑰，並維持正式版上傳簽署的獨立設定。

### 文件

新增英文 `README.md`（預設）與繁體中文 `README.zh-TW.md`，以及 `docs/UI_BRIEF.md` 中的 UI 設計說明。設計說明現已涵蓋服務標誌、頂端列全彩圖示、各服務卡片顏色與用量記錄面板，單元測試也涵蓋記錄的儲存規則、保存與格式化。

### GitHub Actions CI

新增 `.github/workflows/ci.yml`，在每次推送至 `main`、每個 Pull Request 及手動觸發時執行單元測試與記錄檢查並建置 Debug APK，將 APK 保留為 14 天的建置產物，並在失敗時上傳測試報告。它只使用唯讀的存放庫權限，永遠無法存取發行簽署金鑰，並使用支援 Node 24 的動作版本（`actions/checkout@v7`、`actions/setup-java@v6`、`actions/upload-artifact@v7`，以及維持 MIT 授權的 `gradle/actions/setup-gradle@v5`）。另在兩份 README 中新增 CI 徽章與說明，並在 `docs/UI_BRIEF.md` 記錄「關於」區段。

### 本地化用量文字測試

為產生文字的抽象層新增單元測試：確認限制名稱與卡片文字都經由此抽象層產生、英文輸出維持不變、英文字串資源與內建英文文字一致、兩種語系具有相同的產生文字鍵值與預留位置，且每個邏輯層訊息樣式都符合對應的英文資源。截圖示範模式現在也會以擷取的語系顯示這些文字，且 `AGENTS.md`、`AGENTS.zh-TW.md` 與 `docs/UI_BRIEF.md` 已說明如何新增產生的文字與訊息。

### 正式版應用程式截圖

在 `docs/store-listing/screenshots/production/app/` 新增第一批美式英文與繁體中文（台灣）應用程式截圖：儀表板、用量記錄、卡片設定、設定、小工具設定與深色主題儀表板。這些截圖以 `capture.sh` 在 `Pixel_7_API_36d0` 模擬器上使用虛構示範資料擷取，解析度為 1080 × 2400，並已包含中文用量文字。

### 正式版商店截圖

在 `docs/store-listing/screenshots/production/store/` 新增第一批 `midnight-panorama` 風格的 Play 商店面板，包含美式英文與繁體中文（台灣）版本。每張 1080 × 2400 面板都以簡短的功能標題，搭配加上裝置外框、未經修改的對應正式版截圖，並共用同一張全景背景。`source/` 存放全景背景與 `render.py`，可從應用程式截圖重新產生所有面板。

### 專案設定與工具

建立 Gradle wrapper 建置（Gradle 8.13、AGP 8.13.2、Kotlin 2.2.10、JDK 17）、涵蓋解析器、OAuth 輔助功能、通知判斷、格式化與資料存放庫的 JVM 單元測試，以及 `tools/test.sh` 與 `tools/build-debug.sh` 腳本。

### 發行簽署

以未納入版本控制的 `keystore.properties` 所描述的 Play 上傳金鑰簽署發行建置；若沒有該檔案，發行建置會維持未簽署。建置版本 1.0.0（版本代碼 1）的第一個正式版 Android App Bundle，並連同 R8 對應檔封存在 `build/outputs/production/version-1/`。

### 發行管道指示

將 `AGENTS.md` 與 `AGENTS.zh-TW.md` 中的發行建置指示分為封閉測試、公開測試與正式版三種管道，與 LINE 通知強化工具專案一致。每種管道各有產物資料夾、Play 上傳金鑰簽章驗證、重新產生截圖前的確認步驟，以及各自的應用程式與商店截圖資料夾。另新增規則，要求雙語 Play 商店資訊文字隨功能變更同步更新。

### 截圖示範模式與擷取腳本

新增 Debug 專用的 `ScreenshotDemoActivity` 與虛構的 `DemoFixtures`，透過應用程式本身的格式化邏輯繪製實際的儀表板、用量記錄、卡片設定、設定、小工具設定與深色主題畫面。它在獨立的 `:screenshot` 處理程序中執行，應用程式啟動時會略過權杖、輪詢、通知與背景工作，且 Release 建置不包含此功能。新增 `docs/store-listing/screenshots/capture.sh`，可在模擬器上建置並安裝 Debug 版本、以固定的示範狀態列擷取美式英文與繁體中文（台灣）截圖，並驗證每個 PNG。將儀表板頂端應用程式列抽出為共用元件、新增測試資料單元測試，並更新截圖 README、README 與發行指示以使用此腳本。

### 商店圖示與主題圖片

新增 Google Play 高解析度圖示 `docs/store-listing/app-icon.png`（含透明度的 512 × 512）與英文及繁體中文商店資訊用的主題圖片 `docs/store-listing/feature-graphic.png`、`docs/store-listing/feature-graphic.zh-TW.png`（不含透明度的 1024 × 500），由 Codex 製作。圖示由啟動器自適應圖示忠實轉換的 SVG 繪製，並裁切為啟動器實際顯示的 72 × 72 dp 範圍，讓標誌填滿整個方形；主題圖片則以圓角圖示方塊中的應用程式名稱與簡短標語，搭配深色主題的正式版截圖。`docs/store-listing/graphics-source/` 存放 SVG 與產生腳本。

### 商店資訊文字

新增 `docs/store-listing/`，內含美式英文與繁體中文（台灣）的 Google Play 簡短說明與完整說明、存放於 `release-notes/<locale>/1.0.0.txt` 的 1.0.0「最新異動」發行說明（皆在 Play 的 500 字元限制內），以及雙語截圖指引，涵蓋各發行管道與語系的資料夾結構、擷取的畫面、商店圖片尺寸與虛構資料規則。
