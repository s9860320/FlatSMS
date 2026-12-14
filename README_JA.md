<p align="center">
  <img alt="FlatSMS Logo" src="graphics/icon.svg" width="96" />
</p>

# FlatSMS

[![License: GPL-3.0](https://img.shields.io/badge/license-GPL--3.0-blue.svg)](LICENSE)
[![Platform: Android](https://img.shields.io/badge/platform-Android%208.0%2B-3DDC84?logo=android&logoColor=white)](https://github.com/s9860320/FlatSMS/releases)
[![Privacy: Offline](https://img.shields.io/badge/privacy-100%25%20offline-brightgreen)](PRIVACY.md)

**Languages:** [English](README.md) · [繁體中文](README_ZH-TW.md) · [简体中文](README_ZH-CN.md) · [日本語](README_JA.md)

**FlatSMS** は、SMS をチャットスレッドではなく**フラットな受信トレイ（Inbox）**として扱う、プライバシー重視のオープンソース Android SMS アプリです。

現代の SMS の大半はワンタイムパスコード（OTP）、決済通知、配送・予約案内です。同じ発信元番号を複数のサービスが共有するため、従来のスレッド表示では無関係な通知が混在してしまいます。FlatSMS はその煩雑さを解消します。

## 主な機能

- **スレッド化しない受信トレイ（デフォルト）**：受信したすべての SMS を新しい順に 1 件ずつ表示します。タップすると該当メッセージのスレッド位置に直接移動し、メニューからいつでも従来のスレッド表示に切り替えられます。
- **ドロワーフォルダ＆ドラッグ整理**：メールのようにフォルダで分類できます。上部アイコンまたはリスト上の右スワイプでドロワーを開き、長押し選択からドラッグ＆ドロップでフォルダへ移動できます。
- **折りたたみ通知からワンタップでコピー＆削除**：メッセージごとに独立した通知を表示し、折りたたまれた状態のまま**認証コードのコピー**や**削除**が 1 タップで行えます。
- **オフライン OTP 自動抽出**：英語・日本語・中国語（繁体／簡体）の認証コード形式に対応し、カード下 4 桁・電話番号・日付・金額・URL 内の誤検出を除外します。
- **ゴミ箱をデフォルト有効化**：通知からのワンタップ削除でも誤削除を復元できます。
- **完全オフライン・オープンソース**：広告・トラッキングなし、`foss` ビルドではインターネット権限も不要です。

## GitHub Releases からのインストール（Android 14 以降）

Android 14 以降では、手動インストールした APK をデフォルト SMS アプリに設定する前に制限解除が必要です：
1. **設定 → アプリ → FlatSMS** を開きます。
2. 右上の **⋮ → 制限付き設定を許可** をタップします。
3. デフォルトの SMS アプリとして **FlatSMS** を選択します。

## プライバシー

すべての処理はお使いの端末内で完結し、個人データの収集・外部送信は一切行いません。詳細は [PRIVACY.md](PRIVACY.md) をご覧ください。

## ライセンスと謝辞

FlatSMS は FossifyOrg による [Fossify Messages](https://github.com/FossifyOrg/Messages) のフォークであり、**GNU General Public License v3.0 (GPL-3.0)** のもとで公開されています。詳細は [LICENSE](LICENSE) をご覧ください。

[Fossify Messages](https://github.com/FossifyOrg/Messages) v1.10.3 をベースに 2026-12-14 より改変しています。変更履歴は [CHANGELOG.md](CHANGELOG.md) をご覧ください。
