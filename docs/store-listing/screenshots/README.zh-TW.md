# 模擬器截圖流程

[English (US)](README.md) | [繁體中文（台灣）](README.zh-TW.md)

此流程從應用程式的實際畫面擷取真實的模擬器畫素。`capture.sh` 會建置並安裝 Debug 版本，接著開啟 Debug 專用的 `ScreenshotDemoActivity`，以 `DemoFixtures` 中固定的虛構資料繪製儀表板及其面板。示範畫面在獨立的 `:screenshot` 處理程序中執行，`UsageMonitorApp` 會在該處理程序中略過所有啟動工作，因此不會讀取權杖、連線至任何服務、發送通知、排程背景工作，也不會變更設定或用量記錄。Release 建置不會合併 `app/src/debug/`，因此不含此活動與測試資料。

測試資料的固定時間為 `2026-06-15 09:41:00 Asia/Taipei`（`DemoFixtures.REFERENCE_TIME`），所有帳戶皆為 `alex@example.com`。用量數值會經過應用程式本身的 `UsageFormat`，因此每個畫面都與應用程式在相同用量下顯示的內容一致。若要變更虛構用量，請編輯 `app/src/debug/java/cc/holey/aiusagemonitor/DemoFixtures.kt`，再執行 `bash tools/test.sh`。

## 需求

- 具備 Bash 與 Python 3 的 Linux。
- 含 Platform-Tools 與模擬器的 Android SDK，以及供 `tools/build-debug.sh` 使用的完整 JDK 17。
- 已建立、直向畫面的手機規格 AVD，例如 `Pixel_7_API_36d0`。
- 需要硬體加速時，具備 KVM 存取權。

若 SDK 不在 `$HOME/Android/Sdk`，請設定 `ANDROID_SDK_ROOT` 或 `ANDROID_HOME`。列出現有 AVD：

```bash
"${ANDROID_SDK_ROOT:-${ANDROID_HOME:-$HOME/Android/Sdk}}/emulator/emulator" -list-avds
```

腳本刻意不下載系統映像檔、不建立或清除 AVD，也不清除應用程式資料。Debug 建置使用正式套件 ID，因此若裝置上已安裝以其他金鑰簽署的版本，須先手動移除，腳本才能覆蓋安裝。

## 擷取

從專案根目錄擷取發行版本的兩種語言截圖。共用截圖會寫入 `docs/store-listing/screenshots/app`，省略 `--output` 時也預設寫入此處：

```bash
docs/store-listing/screenshots/capture.sh --avd "Pixel_7_API_36d0" \
  --output docs/store-listing/screenshots/app --locale all
```

若要使用已啟動的模擬器，請先檢查 `adb devices -l`，再明確指定：

```bash
docs/store-listing/screenshots/capture.sh --serial emulator-5554 --no-start \
  --output docs/store-listing/screenshots/app --locale all
```

`--locale all` 會在輸出目錄下分別寫入 `en-US/` 與 `zh-TW/`，並覆寫先前同名的截圖；`--locale en-US` 或 `--locale zh-TW` 只寫入一種語言。使用 `--scenarios history,settings` 擷取部分畫面，`--keep-emulator` 保留由腳本啟動的模擬器，`--timeout` 調整開機等待時間（預設 180 秒）。執行 `capture.sh --help` 查看所有選項。

工具會拒絕實體裝置、所有裝置指令都以 `adb -s` 指定目標、鎖定直向畫面、將狀態列切換為 System UI 示範模式（09:41、電量全滿、不顯示通知圖示），並在結束後還原旋轉設定與狀態列。它會等待 `ScreenshotDemo` logcat 標籤輸出 `screenshot-ready:SCENARIO`、確認獨立的 `:screenshot` 處理程序正在執行，並驗證 PNG 簽章與直向尺寸。工具不會縮放或裁切圖片。

| 情境 | 實際應用程式畫面 | 輸出 |
| --- | --- | --- |
| `dashboard` | 含四張服務卡片的儀表板 | `01-dashboard.png` |
| `history` | Claude Code 過去 24 小時的用量記錄 | `02-history.png` |
| `card-settings` | Claude Code 卡片設定 | `03-card-settings.png` |
| `settings` | 設定 | `04-settings.png` |
| `widget-settings` | 小工具設定 | `05-widget-settings.png` |
| `dark-theme` | 深色主題的儀表板 | `06-dark-theme.png` |

底部面板會以部分展開的狀態開啟，與應用程式中的行為完全相同。截圖使用應用程式的品牌色彩，而非依桌布產生的動態色彩，因此不受模擬器桌布影響。

本流程不擷取主畫面小工具或常駐通知。兩者都讀取實際的用量資料存放庫，而示範模式從不將虛構資料寫入其中；自行捏造這些畫面會誤導使用者對產品的認知。

## 目錄結構

封閉測試、公開測試與正式版發行共用同一組截圖。`app/` 存放 `capture.sh` 擷取的原始截圖，`store/` 存放完成的 Play 商店面板：

```text
docs/store-listing/screenshots/app/en-US/01-dashboard.png
…
docs/store-listing/screenshots/app/zh-TW/06-dark-theme.png
docs/store-listing/screenshots/store/STYLE-NAME/en-US/
docs/store-listing/screenshots/store/STYLE-NAME/zh-TW/
docs/store-listing/screenshots/store/STYLE-NAME/source/
```

每種完成的視覺處理方式請保存在各自以風格命名的 `STYLE-NAME` 資料夾中，不得以一種風格覆寫另一種風格。各風格的 `source/` 資料夾存放背景圖片；若面板由程式產生，也會存放從 `app/` 截圖繪製面板的腳本，例如 `python3 -I docs/store-listing/screenshots/store/midnight-panorama/source/render.py`。截圖只會在發行建置完成且使用者確認後重新擷取，詳見 [AGENTS.zh-TW.md](../../../AGENTS.zh-TW.md) 的「發行建置」章節。由於所有管道使用同一組截圖，為某次發行重新擷取會取代所有管道的截圖；先前的截圖仍保留在 Git 記錄中。

商店層級的圖片應放在 `docs/store-listing/` 根目錄：`app-icon.png`（含透明度的 512 × 512 PNG，由啟動器圖示可見的 72 × 72 dp 範圍繪製）與英文用的 `feature-graphic.png`（不含透明度的 1024 × 500 PNG），以及繁體中文商店資訊用的 `feature-graphic.zh-TW.png`。`docs/store-listing/graphics-source/generate.py` 可從 `launcher-icon.svg`（由啟動器向量圖轉換而成）與各語系的深色主題截圖重新產生這三張圖片。

## 安全性與疑難排解

- **找不到 `adb`：**設定 SDK 環境變數，或在 SDK Manager 中安裝 Platform-Tools。
- **ADB 無法開啟伺服器通訊端：**請從一般主機終端機執行腳本；受限制的容器或程式開發代理沙箱可能會阻擋 ADB。
- **未授權或離線：**等待 AVD 完成開機並檢查 `adb devices -l`，選擇狀態為 `device` 的模擬器。
- **多部裝置或 AVD 已在執行：**`--avd` 會重複使用唯一一個名稱相符且正在執行的模擬器；否則請傳入 `--serial`。
- **安裝失敗：**裝置上已安裝以其他金鑰簽署的應用程式。確認其中沒有需要的資料後，請手動解除安裝。
- **啟動逾時：**增加 `--timeout`、檢查 KVM 權限與可用儲存空間，再查看 `/tmp/ai-usage-monitor-emulator-PORT.log`。
- **情境未回報就緒：**執行 `adb -s SERIAL logcat -d -s ScreenshotDemo`，檢查是否為不支援的情境或發生當機。

所有記錄皆為虛構且僅存在本機。切勿替換為真實帳戶、電子郵件地址、方案、用量、權杖或憑證檔案。截圖只能呈現應用程式已實作的功能；外框、說明文字或行銷圖片應在另外標示清楚的處理步驟中製作。
