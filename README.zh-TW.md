# SpatialFiles · 空間檔案櫃

[简体中文](README.md) · 繁體中文 · [English](README.en.md) · [日本語](README.ja.md) · [Русский](README.ru.md)

在 PICO Space Pro 上瀏覽本機或 USB 隨身碟的檔案，同時在另一個視窗查看圖片、翻閱 PDF 或追蹤傳輸進度。v1.0.0 適用於 Vibe Lab，介面預設為簡體中文，可隨時切換為英文。

![主視窗的來源清單、路徑與檔案格狀檢視](store/screens/real-cabinet-zh.png)

## 第一次使用

1. 點選「选择文件夹」，在系統選擇器中挑選可授權的資料夾，確認使用。應用程式會透過 Android 儲存空間存取架構（SAF）保留授權。若權限失效，請點「重新选择文件夹」。
2. 在主視窗 W1 切換格狀或清單檢視，依名稱、修改時間或大小排序。按 Ctrl/⌘ + F 搜尋，按 F2 重新命名。也能建立資料夾或確認刪除。
3. 點選圖片或 PDF 即可開啟預覽視窗 W2。試著縮放、旋轉、平移圖片再重設，或翻到 PDF 第二頁。按返回鍵可依序關閉對話方塊和預覽。
4. 從檔案選單將測試檔複製到可寫入的資料夾，在 W2 查看進度。失敗或取消後可重試。移動檔案會在複製成功後嘗試刪除原檔，初次測試建議先用複製。

設定中可降低透明度、選擇三種字級、減少動態效果，或關閉觸覺回饋與提示音。畫面由 Compose 使用範例資料繪製。

## 存取範圍與預覽限制

- 只有授權主儲存空間的 `Download` 根目錄後，才會顯示指向 `Download/GazeDrop` 的收件匣。若系統不允許選取該目錄，可授權一般子資料夾，或從系統分享選單傳入單一檔案預覽。分享單一檔案不會授予整個資料夾的存取權。
- **文字與 ZIP 顯示範例內容。** 解壓縮按鈕只會顯示提示，沒有實際解壓縮。影音檔等類型需要相容的外部應用程式。
- v1.0 不要求存取所有檔案，也未宣告 `INTERNET` 權限。SMB 表單截圖供介面測試使用，正式版無法連線至 NAS。

## 建置與驗證

專案使用 Kotlin 與 PICO Spatial SDK 6.3.4 Spatial Compose。準備 JDK 17、Android SDK 35 和 Build Tools 35.0.0，設定 `JAVA_HOME` 與 `ANDROID_HOME`。第二個指令需要透過 adb 連接相容的 arm64-v8a 頭戴裝置（API 32 或更新版本）。

```sh
./gradlew assembleDebug testDebugUnitTest
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

重新啟動應用程式，確認授權仍有效，再開啟剛複製的檔案核對內容。JVM 測試模擬 45 分鐘的操作，另需依清單在實機上測試 30 分鐘。

[產品規格](docs/SPEC.md) · [隱私權政策](docs/PRIVACY.md) · [畫面與互動](docs/SCREENS.md) · [穩定性檢查表](docs/SOAK_CHECKLIST.md) · [貢獻指南](CONTRIBUTING.md)

[Apache-2.0](LICENSE) · [素材來源](ASSET_CREDITS.md) · [第三方聲明](THIRD_PARTY_NOTICES.md)
