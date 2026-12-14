<p align="center">
  <img alt="FlatSMS Logo" src="graphics/icon.svg" width="96" />
</p>

# FlatSMS

[![License: GPL-3.0](https://img.shields.io/badge/license-GPL--3.0-blue.svg)](LICENSE)
[![Platform: Android](https://img.shields.io/badge/platform-Android%208.0%2B-3DDC84?logo=android&logoColor=white)](https://github.com/s9860320/FlatSMS/releases)
[![Privacy: Offline](https://img.shields.io/badge/privacy-100%25%20offline-brightgreen)](PRIVACY.md)

**Languages:** [English](README.md) · [繁體中文](README_ZH-TW.md) · [简体中文](README_ZH-CN.md) · [日本語](README_JA.md)

**FlatSMS** 是一款重視隱私的開源 Android 簡訊 App，將簡訊視為**「扁平化收件匣（Inbox）」**而非聊天對話串。

現代人收簡訊多半不是為了聊天，而是接收一次性驗證碼（OTP）、銀行刷卡通知、物流與預約單。由於許多銀行與服務商共用簡訊門號，傳統以門號分組的對話串容易把毫不相關的訊息混成一團——FlatSMS 正是為了解決這個痛點而設計。

## 核心特色

- **預設逐則顯示（Unthreaded Inbox）**：每封收到的簡訊獨立成一列，最新置頂。點擊任一封會直接開啟對話並定位到該則簡訊，方便查看上下文或回覆；隨時也可從選單切換回「顯示對話」。
- **側邊抽屜資料夾與拖曳歸檔**：像整理 Email 一樣管理簡訊。點擊左上角圖示或在列表上向右滑即可開啟資料夾抽屜；長按選取簡訊後直接拖曳就能移入資料夾。刪除資料夾時，裡面的簡訊會安全退回收件匣。
- **摺疊通知直接一鍵複製／刪除**：每封簡訊擁有獨立通知（不會被系統摺疊成同一組），即使在未展開的摺疊狀態下，也能一鍵**複製驗證碼**或**直接刪除**。
- **精準離線驗證碼擷取**：支援繁中、簡中、英文與日文常見 OTP 格式，並主動排除卡號末四碼、客服電話、年份／日期、金額與網址中的數字干擾。
- **預設開啟資源回收筒**：既然通知上能一鍵刪除，預設啟用回收筒讓誤刪隨時救得回來。
- **100% 離線開源**：無廣告、無追蹤、`foss` 版本完全不要求網路權限。

## 設計說明與已知限制

- 收件匣直接讀取 Android 系統簡訊資料庫（Telephony Provider），不會重複儲存簡訊內容。
- 資料夾歸屬獨立存在 `inbox.db`，與上游資料庫結構完全隔離。
- 套件 ID 為 `io.github.s9860320.flatsms`，可與 Fossify Messages 同時安裝互不衝突。
- **已知限制**：資料夾分類綁定本機簡訊 ID，換機或還原簡訊備份後分類不會自動保留；若收件匣含有大量 MMS，初次載入會較慢。

## 從 GitHub Releases 安裝（Android 14+ 必看）

Android 14 以上系統會先限制手動安裝的 APK 成為預設簡訊 App，解除方式只要 3 步：
1. 開啟手機 **設定 → 應用程式 → FlatSMS**。
2. 點擊右上角 **⋮ → 允許受限制的設定**（驗證指紋或密碼）。
3. 回到預設應用程式設定，即可將 **FlatSMS** 設為預設訊息應用程式。

## 自行編譯

需要 JDK 17 與 Android SDK（compileSdk 36 / minSdk 26）。

```bash
# 執行單元測試
./gradlew testFossDebugUnitTest

# 編譯 Debug APK
./gradlew assembleFossDebug

# 編譯 Release APK（可透過 keystore.properties 或 SIGNING_* 環境變數簽章）
./gradlew assembleFossRelease
```

## 隱私權

FlatSMS 所有處理皆在裝置端離線完成，不蒐集也不上傳任何資料。詳見 [PRIVACY.md](PRIVACY.md)。

## 授權與致謝

FlatSMS 基於 FossifyOrg 的 [Fossify Messages](https://github.com/FossifyOrg/Messages) 開發，採用 **GNU General Public License v3.0 (GPL-3.0)** 授權，詳見 [LICENSE](LICENSE)。

自 [Fossify Messages](https://github.com/FossifyOrg/Messages) v1.10.3 修改（始於 2026-12-14），詳細變更日期與項目見 [CHANGELOG.md](CHANGELOG.md)。
