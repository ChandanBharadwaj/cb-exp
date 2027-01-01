# Kere

A private, offline Android app that shows this month's money as a lake. The full specification is in
[docs/spec.md](docs/spec.md), and the review of it is in [docs/spec-review.md](docs/spec-review.md).

**Status: build step 1 of 8.** The Surface and the dive to the Shallows, with sample data. Nothing is
tracked or saved yet, apart from the last seen water level.

## Build and install

You need JDK 21 and the Android SDK (platform 37.2). Put `sdk.dir=/path/to/sdk` in `local.properties`.

```
./gradlew test check              # all tests, and the no-internet check
./gradlew :app:assembleRelease    # app/build/outputs/apk/release/app-release.apk
adb install -r app/build/outputs/apk/release/app-release.apk
```

Use the release build to judge motion. The debug build is much slower.

On an emulator without a GPU, start it with `-gpu swangle_indirect`. The older software renderer draws the
lake as a white area.

## Modules

| Module | Holds |
|---|---|
| `money` | Money rules in plain Kotlin. Every number on screen comes from here |
| `scene` | Camera, motion, shapes and the Filament scene. `SceneHost` is its only Android-specific file |
| `app` | Compose screens, touch and the sample controls |

`capture`, `importer` and `data` arrive with the build steps that need them.

## Changing a 3D material

Edit `scene/src/main/materials`, then compile with `matc` from the same
[Filament release](https://github.com/google/filament/releases) as `gradle/libs.versions.toml`:

```
MATC=/path/to/filament/bin/matc tools/build-materials.sh
```

The compiled files in `scene/src/main/assets/materials` are committed, so a normal build does not need `matc`.
