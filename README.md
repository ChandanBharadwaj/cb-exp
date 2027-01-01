# Kere

A private Android app for one person that answers one question: how much can I still spend this month?

It reads payment alerts as they arrive (bank SMS, bank email, PhonePe, Google Pay), keeps bills and festival
money aside, and shows one number. Once a month you upload a sheet of your statements to check nothing was missed.

- What every screen is: [docs/screens.md](docs/screens.md)
- The rules behind the numbers: [docs/spec.md](docs/spec.md), reviewed in [docs/spec-review.md](docs/spec-review.md)
- How the app is put together: [docs/design.md](docs/design.md)
- The design it was built from, as a web page you can click through: `docs/prototype/index.html`

## Build and install

You need JDK 21 and the Android SDK (platform 37.2). Put `sdk.dir=/path/to/sdk` in `local.properties`.

```
./gradlew test                    # every test
./gradlew :app:assembleRelease    # app/build/outputs/apk/release/app-release.apk
adb install -r app/build/outputs/apk/release/app-release.apk
```

### If the phone says "App blocked to protect your device"

In India and some other countries, Google Play Protect refuses any app file opened from a file manager, a browser
or a chat app when the app can read notifications. Kere reads notifications to see payment alerts, so a tap on the
APK is refused. It is not about who signed the file.

Install from a computer instead, which Play Protect's block does not cover:

1. On the phone: Settings, About phone, Software information, tap "Build number" seven times. Then Settings,
   Developer options, turn on "USB debugging".
2. Join the phone to the computer by cable and accept the question on the phone.
3. Run `adb install -r kere.apk`. `adb` comes in Google's "SDK Platform-Tools" download.

The other way is to turn off "Scan apps with Play Protect" in the Play Store (your picture, Play Protect, the
gear), install, and turn it on again. Play Protect may then ask about Kere when it next scans.

## Signing

Android only installs an update over an app when both are signed with the same key. An app cannot sign itself,
so the key is given to the build, not typed into a screen of the app.

Without a key of your own the build uses the debug key of the computer it runs on. A build from another
computer then refuses to install over it: make a backup in the app (Settings, Backup), uninstall, install,
and restore.

To use your own key, once:

```
mkdir signing
keytool -genkeypair -v -keystore signing/kere.jks -alias kere -keyalg RSA -keysize 4096 -validity 10000
```

and create `signing/keystore.properties`:

```
storeFile=kere.jks
storePassword=...
keyAlias=kere
keyPassword=...
```

The `signing` folder is ignored by git. Keep a copy of it somewhere safe: without it, no later build can
update the app.

## Modules

| Module | Holds | Uses |
|---|---|---|
| `money` | Everything the app knows (`Store`) and every money rule. Plain Kotlin | Nothing |
| `capture` | Reading the text of payment alerts, and telling when two alerts are one payment. Plain Kotlin | Nothing |
| `importer` | Reading and writing `.xlsx` and `.csv`, matching rows to payments, balance checks. Plain Kotlin | Nothing |
| `app` | Screens, the notification listener, places, reminders, storage | All |

## What leaves the phone

Only two things, and never anything about money:

- A position, sent to the phone's own map service to find the name of an area, if "Save where I pay" is on.
- The area of the map on screen, sent to the map service whose address is in Settings, Places.

How the data is protected on the phone, and what a security review changed, is in `docs/security.md`.
