# Keyword Alert

An Android app that plays a special tone whenever a notification on your phone contains
a keyword or phrase you choose (for example **VTO**), so it doesn't get buried in chat.

## What it does
- Reads incoming notifications (with your permission) from all apps, or only the apps you pick.
- Matches keywords as whole words, ignoring case. Chat notifications are checked message by message.
- Plays a distinct chime (or any tone you pick), vibrates, and shows a "Keyword spotted" notification.
  Tapping it opens the original chat.
- Can ring through the alarm volume, so it still sounds when the phone is on silent or vibrate.
- Won't ring twice for the same message, even when the chat app re-posts its notification.
- Keeps a list of recent matches.
- "Check for update" downloads and installs the newest release from this repo.

## Releasing a new version
Bump the number in `version.txt` (by 0.0.1) and push to main; GitHub Actions builds and publishes the APK as a release.


Versions go up by 0.0.1 each release. The build needs the `KEYSTORE_PASSWORD` secret
(Settings → Secrets and variables → Actions). Every release is signed with the same key
in `signing/`, which is what lets updates install over the old version.
