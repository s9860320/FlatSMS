# Privacy Policy — FlatSMS

*Last updated: 2026-12-14*

FlatSMS is designed to be **100% offline and private**.

## Data Collection & Sharing

- **No personal data is collected, stored on external servers, or shared with third parties.**
- **No analytics, telemetry, crash reporting SDKs, or advertising SDKs** are included.
- The `foss` build does not request the `INTERNET` permission.

## Permissions Used

As a default SMS/MMS application on Android, FlatSMS requests only the permissions required for core messaging functionality:

- **SMS / MMS (`READ_SMS`, `WRITE_SMS`, `RECEIVE_SMS`, `SEND_SMS`, `RECEIVE_MMS`, `RECEIVE_WAP_PUSH`)**: Read, display, organize, send, receive, and delete text and multimedia messages locally on your device.
- **Contacts (`READ_CONTACTS`)**: Display contact names and photos for message senders, and enable quick-reply actions for saved contacts.
- **Phone (`READ_PHONE_STATE`, `CALL_PHONE`)**: Support dual-SIM card selection and allow calling a message sender directly from a conversation.
- **Notifications (`POST_NOTIFICATIONS`)**: Display incoming message notifications with quick copy and delete actions.
- **Scheduled Messages & Startup (`SCHEDULE_EXACT_ALARM`, `RECEIVE_BOOT_COMPLETED`)**: Deliver scheduled SMS messages on time and restore schedules after a device reboot.
- **App Lock (`USE_BIOMETRIC` / `USE_FINGERPRINT`)**: Optional local biometric lock to protect access to your messages.

All message parsing (including one-time verification code detection) and folder organization (`inbox.db`) happen **strictly on your device**.

## Contact

If you have any questions about this privacy policy, please open an issue at:
https://github.com/s9860320/sms-inbox/issues

---

## 隱私權政策摘要（繁體中文）

FlatSMS 為 **100% 離線運作**的開源簡訊 App：
- **不蒐集、不儲存於外部伺服器、亦不與任何第三方分享您的個人資料或簡訊內容**。
- **不含廣告、不含追蹤器或任何第三方分析 SDK**，`foss` 版本不要求網路權限。
- 所有簡訊顯示、驗證碼擷取、排程傳送、生物辨識上鎖與資料夾分類皆僅在您的手機本機端完成。
