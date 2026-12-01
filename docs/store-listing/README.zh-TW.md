# Google Play 商店資訊

[English (US)](README.md) | [繁體中文（台灣）](README.zh-TW.md)

此資料夾存放應用程式 Google Play 商店資訊中發布的所有內容，包含美式英文與繁體中文（台灣）。封閉測試、公開測試與正式版發行共用同一份商店資訊，因此這裡的檔案沒有各管道的副本。

## 目錄結構

```text
docs/store-listing/
  app-icon.png                    含透明度的 512 × 512 PNG
  feature-graphic.png             不含透明度的 1024 × 500 PNG（英文）
  feature-graphic.zh-TW.png       不含透明度的 1024 × 500 PNG（繁體中文）
  graphics-source/                產生上述圖片的 generate.py 與 launcher-icon.svg
  description/en-US/              short-description.txt 與 full-description.txt
  description/zh-TW/
  release-notes/en-US/            VERSION_NAME.txt，每個已發行版本一個檔案
  release-notes/zh-TW/
  screenshots/app/                capture.sh 擷取的原始模擬器截圖
  screenshots/store/STYLE-NAME/   完成的 Play 商店面板
```

## 說明文字

`short-description.txt` 與 `full-description.txt` 存放各語系的商店資訊文字。若變更新增、移除或修改其中描述的功能，請在同一次變更中更新兩種語系。簡短說明須在 80 個字元以內，完整說明須在 4,000 個字元以內。

## 發行說明

每次發行都會將其 Google Play「最新異動」文字儲存為 `release-notes/en-US/VERSION_NAME.txt` 與 `release-notes/zh-TW/VERSION_NAME.txt`，其中 `VERSION_NAME` 是該發行的版本名稱，例如 `1.0.0`。每個檔案須符合 Play 的 500 字元限制，並以單一換行結尾。同一個檔案適用於該版本發行的所有管道。不得變更先前版本的檔案；若版本在上傳前重新建置，請更新該版本自己的檔案。

## 圖片

`python3 -I docs/store-listing/graphics-source/generate.py` 會從 `launcher-icon.svg` 與 `screenshots/app/` 中各語系的深色主題截圖重新產生 `app-icon.png`、`feature-graphic.png` 與 `feature-graphic.zh-TW.png`。

## 截圖

所有管道共用同一組截圖。截圖只會在發行建置完成且維護者確認後重新擷取。擷取流程請見 [screenshots/README.zh-TW.md](screenshots/README.zh-TW.md)，完整的發行檢查清單請見 [AGENTS.zh-TW.md](../../AGENTS.zh-TW.md) 的「發行建置」章節。
