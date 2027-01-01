# Kere

A private, offline Android app that answers one question: how much can I still spend this month?

**Status: first version of the new design, with sample data.** Payments, bills and plans can be changed, but
nothing is saved when the app closes.

The design is described in [docs/design.md](docs/design.md). The money rules come from
[docs/spec.md](docs/spec.md), reviewed in [docs/spec-review.md](docs/spec-review.md).

## Build and install

You need JDK 21 and the Android SDK (platform 37.2). Put `sdk.dir=/path/to/sdk` in `local.properties`.

```
./gradlew test check              # all tests, and the no-internet check
./gradlew :app:assembleRelease    # app/build/outputs/apk/release/app-release.apk
adb install -r app/build/outputs/apk/release/app-release.apk
```

## Modules

| Module | Holds |
|---|---|
| `money` | Money rules in plain Kotlin. Every number on screen comes from here |
| `app` | Compose screens, and `MoneyModel`, which holds the month and can undo each change |

`capture`, `importer` and `data` arrive with the build steps that need them.
