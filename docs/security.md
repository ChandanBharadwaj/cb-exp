# Security review

Kere was checked against the owner's Android security checklist (17 items and two more on notifications and maps).
This page says, for each item, what Kere does, what was changed, and what was left out and why.

Kere has no account, no server, no password and no payments of its own. It holds one person's spending on one phone.
Several items on the list protect a login or a server; those are marked "does not apply".

## What the review changed

| # | Found | Changed |
|---|---|---|
| 9 | The record (`kere.json`) was a plain file in the app's private folder. | It is now locked with AES-256-GCM. The key is made and held by Android Keystore and cannot be copied off the phone (`data/Seal.kt`). A file saved by an older version is read once and saved again, locked. |
| 9 | If the file could not be opened, the app started empty without saying so. | It says so, keeps the file, tries three times first, and takes the record back by itself once the key answers again. |
| 9 | "Delete everything" left behind saved map pictures, reminders on screen, and any file put aside as unreadable. In one case it also left the old record on the disk. | All are removed (`Repo.wipe`, `Device.forget`). |
| 12, 14 | Nothing stated that only encrypted connections and only the phone's built-in certificates are allowed. Android's defaults did it. | `res/xml/network.xml` states it, so a later change cannot loosen it unnoticed. A map picture is fetched over `https` only, whatever address is saved. |
| 4 | A map service key typed into Settings, Places was written into backups. | The map address is left out of backups, and a backup can never set it. |
| 11 | With the lock on, Kere could still appear in recent apps if the other switch was off. | A locked Kere is always hidden from recent apps and screenshots. |
| 3 | Libraries could write routine messages to the phone's log. | Verbose, debug and info messages are removed from release builds. Kere itself writes none. |
| 17 | Reminders named the bill on any lock screen. | Reminders are marked private, with a version that names nothing for lock screens set to hide private content. |
| – | The checker for Android versions had never been run. Reading a picked file and fetching map pictures used a call that needs Android 13, so sheet upload, restore and the map failed on Android 10 to 12. | Replaced, and `./gradlew :app:lintRelease` now passes with no errors. |

## Item by item

**Code protection**

1. Shrinking and resource shrinking: on, with `proguard-android-optimize.txt`. The release build was run on an emulator end to end.
2. Keep rules: three narrow rules for the saved file's format. `mapping.txt` stays in `app/build/outputs/mapping` and is not in the app file.
3. Not debuggable in release. Log messages: see above.
4. No secrets in the code. Nothing to fetch from a server. The signing key is read from a folder that git ignores.

**Root and tamper detection**

5. Play Integrity: does not apply. It is checked by a server, and Kere has none. Nothing in Kere grants access to anything outside the phone.
6. Root and emulator checks: left out. On a rooted phone another app can read any app's data, and a check inside Kere cannot stop that; it would only refuse to work for the owner. The file lock above is what limits the damage.
7. Checking the signing certificate at run time: left out. It guards a server or a licence against a repacked app. Android already refuses to install an update signed with a different key.

**Stored data**

8. Passwords and tokens: Kere has none. The one thing in ordinary preferences is the time the last notification was seen.
9. The record: see above. SQLCipher does not apply, because there is no database.
10. Android's cloud backup and device transfer are off (`allowBackup`, `fullBackupContent`, `dataExtractionRules`). Nothing is written to shared storage except a backup or export the owner saves, in a place they choose.
11. Screenshots and recent apps: hidden by default (Settings, Privacy and lock), and always while there is a password. Only the launcher screen and the notification listener are open to other apps, and the listener can be bound only by Android itself.

**Network**

12. Encrypted connections only: see above.
13. Certificate pinning: left out. The only host is the map service, which is not Kere's, can be changed by the owner, and renews its certificates on its own schedule. A pin would break the map without protecting money data, none of which is sent.
14. Certificates added by a user are not trusted.
15. No WebView. No error shows a stack trace or any stored value.

**Notifications and maps**

16. Other apps' notifications are read only by the listener, which Android alone can bind. One-time codes are dropped before anything is stored. Messages that are not clearly payments are never stored. Kept alert text is deleted after 120 days, and is inside the locked file until then.
17. Kere's own reminders: see above. Their tap action cannot be altered by another app (`FLAG_IMMUTABLE`).
18. Map key: none is built in. An owner's own key stays on the phone.
19. What a map request holds: the numbers of one map square, and a fixed app name. No position, no identifier, no amount. Place names come from the phone's own map service, which is sent one position. "Open in Maps" hands one position to the map app the owner picks, and only on a tap. Exact positions are deleted after 120 days and are never in a backup or export. Nothing is written to the log.
20. Location permission: precise, and "all the time", because the owner asked for the place to be saved when an alert arrives and one shop must be told from the next. Kere works with it off.

## The password and the fingerprint

Added after the review, at the owner's request. Kere can be locked with a password of its own, and then opened
with a fingerprint or face as well.

- **What is kept.** Never the password: a salted PBKDF2-HMAC-SHA256 hash, 310,000 rounds, in a file of its own
  (`lock.bin`), locked with the same Keystore key as the record (`data/Gate.kt`). It is not in the record, so it
  is never in a backup, and a restore or an undo cannot change it.
- **Wrong tries.** Four are free. After the fifth, each new try waits: 30 seconds, 1 minute, 5 minutes, then
  15 minutes each. The count is saved before the answer is given, and the wait starts again in full whenever Kere
  starts, so closing Kere, restarting the phone or changing the clock does not shorten it.
- **Fingerprint or face.** Kere does not take the phone's word that a finger matched. A random key is locked away
  under a second Keystore key that only a strong (class 3) fingerprint or face releases, and Kere opens only when
  that same key comes back (`MainActivity.bioOpen`). Android destroys that Keystore key when a fingerprint or face
  is added to the phone, so someone who knows the phone's PIN cannot add their own finger and walk in: Kere then
  asks for the password and turns the fingerprint off.
- **When it locks.** Every time Kere leaves the screen. The one exception is choosing a file or a place to save,
  which Kere itself started, for up to two minutes.
- **While locked.** Nothing under the lock screen can be seen, touched or read by a screen reader. Recent apps
  and screenshots are blocked. Alerts are still counted in the background.
- **Forgotten password.** It cannot be shown or reset, by anyone. The lock screen offers one way out: delete
  everything on the phone, then restore a backup. There is no server and no second secret to fall back on, and
  falling back on the phone's PIN would make the password worth no more than the PIN.
- **What it does not do.** The password decides who may look at Kere. It is not the key to the file, because
  alerts are saved while Kere is locked. Someone with root on the unlocked phone is stopped by neither.

- **Typing it.** The field shows dots, cannot be copied or cut, and hands dots, never the password, to a screen
  reader or any other app that reads the screen. The keyboard is told not to suggest or learn it.
- **Android's fingerprint sheet** is only ever put up while Kere itself is in front.

To check: `GateTest` and `LockTest`. On an emulator with a real enrolled fingerprint, the release build unlocked
with it, refused a finger that was not enrolled, and after a second fingerprint was added to the phone it refused
the fingerprint and asked for the password.

## Left for the owner

- **Sign with your own key** (README, Signing). Until then a release is signed with the build computer's debug key. It installs and works, but another computer cannot build an update for it.
- **A saved backup is not locked.** It is a plain file so that it can be read on any phone. Keep it somewhere private. A password-locked backup can be added if wanted.
- **The phone's screen lock** still matters: it protects the Keystore keys, and the fingerprint needs it.
- **Do not forget Kere's password**, and keep a backup. Without the password the only way in is to start again.
