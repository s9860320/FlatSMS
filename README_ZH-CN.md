<p align="center">
  <img alt="FlatSMS Logo" src="graphics/icon.svg" width="96" />
</p>

# FlatSMS

[![License: GPL-3.0](https://img.shields.io/badge/license-GPL--3.0-blue.svg)](LICENSE)
[![Platform: Android](https://img.shields.io/badge/platform-Android%208.0%2B-3DDC84?logo=android&logoColor=white)](https://github.com/s9860320/FlatSMS/releases)
[![Privacy: Offline](https://img.shields.io/badge/privacy-100%25%20offline-brightgreen)](PRIVACY.md)

**Languages:** [English](README.md) · [繁體中文](README_ZH-TW.md) · [简体中文](README_ZH-CN.md) · [日本語](README_JA.md)

**FlatSMS** 是一款注重隐私的开源 Android 短信应用，将短信视为**扁平化收件箱（Inbox）**而非聊天对话串。

如今短信大多用于接收验证码（OTP）、银行消费通知、物流和预约提醒。由于很多机构共用发送号码，传统的对话视图会把毫无关系的通知混在一起。FlatSMS 正是为解决这一痛点而生。

## 核心特性

- **默认逐条显示（Unthreaded Inbox）**：每条收到的短信独立成行，按时间倒序排列。点击任意短信即可直接进入对话并定位到该条消息，也可随时在菜单中切换回「显示对话」。
- **侧边抽屉文件夹与拖拽归档**：像整理邮件一样管理短信。点击顶部图标或在列表向右滑动打开文件夹抽屉；长按选中短信并直接拖拽即可移入文件夹。删除文件夹时，其中的短信会安全回到收件箱。
- **折叠通知一键复制／删除**：每条短信拥有独立通知，不会被系统折叠合并。即便在未展开状态下，也能直接点击**复制验证码**或**删除**。
- **离线验证码识别**：支持简繁中文、英文和日文常见 OTP 格式，并自动排除卡号尾号、客服电话、年份／日期、金额与网址中的数字干扰。
- **默认开启回收站**：配合通知栏一键删除，避免误删重要信息。
- **100% 离线开源**：无广告、无统计追踪，`foss` 版本无需网络权限。

## 从 GitHub Releases 安装（Android 14+ 必看）

Android 14 及以上系统会限制手动安装的 APK 设为默认短信应用，解除步骤：
1. 打开手机 **设置 → 应用 → FlatSMS**。
2. 点击右上角 **⋮ → 允许受限制的设置**。
3. 返回默认应用设置，即可将 **FlatSMS** 设为默认短信应用。

## 隐私说明

FlatSMS 所有解析与存储均在本地离线完成，不收集也不上传任何个人数据。详见 [PRIVACY.md](PRIVACY.md)。

## 开源许可与致谢

FlatSMS 基于 FossifyOrg 的 [Fossify Messages](https://github.com/FossifyOrg/Messages) 开发，遵循 **GNU General Public License v3.0 (GPL-3.0)** 协议，详见 [LICENSE](LICENSE)。

基于 [Fossify Messages](https://github.com/FossifyOrg/Messages) v1.10.3 修改（始于 2026-12-14），详细变更日期与内容见 [CHANGELOG.md](CHANGELOG.md)。
