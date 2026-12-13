# Fossify Messages

## About this fork

A personal fork that treats SMS as an inbox of notifications instead of a set of chats. Senders
of codes, receipts and bookings often share one number, so grouping by number mixes unrelated
messages; here every received message stands on its own.

- **Inbox view** (the default; switch with *Show conversations* in the main menu). Each received
  message is a row of its own, newest first. Tapping one opens its conversation at that message,
  ready for a reply. The conversation view and everything in it work as upstream.
- **Folders.** A message is either in the inbox or in one folder. The folders are in a drawer,
  opened with the icon in the top bar or by swiping right over the list. Hold a message and
  drag it: the drawer slides out and the message moves to the folder it is dropped on. The
  bottom of the drawer creates a folder, and holding one there renames or deletes it. Deleting
  a folder returns its messages to the inbox.
- **Search** is an icon in the top bar instead of a permanent field.
- **One notification per message**, with up to three actions: copy (just the code, when the
  message carries one), delete and mark as read. Messages from saved contacts offer reply first.
  The system shows actions on unfolded notifications only, so a folded one has copy and delete
  icons of its own, and each message is kept out of the bundle that would hide them.
- **The recycle bin is on by default**, because delete is now one tap away on every notification.

Design notes:

- The inbox reads the telephony provider directly; nothing about messages is stored twice.
- Folder data lives in its own database (`inbox.db`), so upstream schema changes never collide
  with it. A message is identified by provider id, SMS/MMS and date: the provider reuses ids of
  deleted messages, and the date keeps a stale entry from attaching itself to a newer message.
- Folders are filled by hand. There are no sorting rules.

Known limits:

- Folder membership does not survive moving to another phone or restoring a backup, since
  message ids change.
- Received MMS are read one at a time, so an inbox with very many of them loads slowly.
- The app still carries the Fossify name and application id. Both must change before this is
  handed to anyone else.

<img alt="Logo" src="graphics/icon.webp" width="120" />

<a href='https://play.google.com/store/apps/details?id=org.fossify.messages'><img alt='Get it on Google Play' src='https://play.google.com/intl/en_us/badges/static/images/badges/en_badge_web_generic.png' height=80/></a> <a href="https://f-droid.org/packages/org.fossify.messages/"><img src="https://fdroid.gitlab.io/artwork/badge/get-it-on-en.svg" alt="Get it on F-Droid" height=80/></a> <a href="https://apt.izzysoft.de/fdroid/index/apk/org.fossify.messages"><img src="https://gitlab.com/IzzyOnDroid/repo/-/raw/master/assets/IzzyOnDroid.png" alt="Get it on IzzyOnDroid" height=80/></a>

Fossify Messages is your trusted messaging companion, designed to enhance your messaging experience in various ways.

**📱 STAY CONNECTED WITH EASE:**  
With Fossify Messages, you can effortlessly send SMS and MMS messages to stay connected with your loved ones. Enjoy SMS/MMS based group messaging and express yourself with photos, emojis, and quick greetings.

**🚫 BLOCK UNWANTED MESSAGES:**  
Take control of your messaging experience with a robust blocking feature, easily preventing unwanted messages, even from unknown contacts. You can also export and import blocked numbers for hassle-free backup. Additionally, customize your experience by preventing messages with specific words or phrases from reaching your inbox.

**🔒 EFFORTLESS SMS BACKUP:**  
Say goodbye to worries about losing important messages. Fossify Messages offers convenient SMS backup functionality by allowing you to export and import your messages. This feature ensures that you can easily switch devices without losing your valuable conversations.

**🚀 LIGHTNING-FAST AND LIGHTWEIGHT:**  
Despite its powerful features, Fossify Messages boasts a remarkably small app size, making it quick and easy to download and install. Experience speed and efficiency while enjoying the peace of mind that comes with SMS backup.

**🔐 ENHANCED PRIVACY:**  
Customize what appears on your lock screen for added privacy. Choose to display only the sender, message content, or nothing at all. Your messages are in your control.

**🔍 EFFICIENT MESSAGE SEARCH:**  
Say goodbye to endless scrolling through conversations. Fossify Messages simplifies message retrieval with a quick and efficient search feature. Find what you need, when you need it.

**🌈 MODERN DESIGN & USER-FRIENDLY INTERFACE:**  
Enjoy a clean, modern design with a user-friendly interface. The app features a material design and a dark theme option, providing a visually appealing and comfortable user experience.

**🌐 OPEN-SOURCE TRANSPARENCY:**  
Your privacy is a top priority. Fossify Messages operates without requiring an internet connection, guaranteeing message security and stability. Our app is completely free of ads and does not request unnecessary permissions. Moreover, it is fully open-source, providing you with peace of mind, as you have access to the source code for security and privacy audits.

Make the switch to Fossify Messages and experience messaging the way it should be – private, efficient, and user-friendly. Download now and join our community committed to safeguarding your messaging experience.

➡️ Explore more Fossify apps: https://www.fossify.org<br>
➡️ Open-Source Code: https://www.github.com/FossifyOrg<br>
➡️ Join the community on Reddit: https://www.reddit.com/r/Fossify<br>
➡️ Connect on Telegram: https://t.me/Fossify

<div align="center">
<img alt="App image" src="fastlane/metadata/android/en-US/images/phoneScreenshots/1_en-US.png" width="30%">
<img alt="App image" src="fastlane/metadata/android/en-US/images/phoneScreenshots/2_en-US.png" width="30%">
<img alt="App image" src="fastlane/metadata/android/en-US/images/phoneScreenshots/3_en-US.png" width="30%">
</div>

