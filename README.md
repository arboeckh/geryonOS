# geryonOS
<img width="850" height="850" alt="image" src="https://github.com/user-attachments/assets/5e59c47e-069b-4bda-9b32-5c79cac22266" />

NFC-tag app control. Tap the phone on a tag to trigger behaviour.

- `android/`: Kotlin + Compose
- `ios/`: Swift + SwiftUI (not started)

App ID `io.github.arboeckh.geryon` · tags hold `geryon://tag/<id>`

## Android

Needs JDK 17 and the Android SDK (platform 37.2), with `sdk.dir` set in `android/local.properties`.

```bash
cd android && JAVA_HOME=/opt/homebrew/opt/openjdk@17 ./gradlew :app:installDebug
```

## Blocking

Code lives in `android/app/src/main/java/io/github/arboeckh/geryon/`.

- `block/`: the rule engine. It has no Android dependencies apart from `BlockRepository`.
  - **Catalogue** (`assets/catalog.json`): *targets* (one app plus its domains, e.g. YouTube) and *categories* (groups of targets plus domains). A category marked `hard` is always blocked.
  - **Config**: *profiles* (block or allow rules on targets and categories), the always-on base profile, and *tag bindings* (tag id → action).
  - **State**: active profiles, timed grants, and whether the base profile is paused.
  - **Policy**: decides each app or domain. The stack, top layer wins: hard → grants → active profiles (newest first) → base → allow.
- `enforce/`: carries out the policy. `AppBlocker` is an accessibility service that covers a blocked app with an overlay the moment it opens, then sends it home. Domain blocking is a DNS VPN (in progress).

Tag actions: start a profile on a timer, toggle a profile, grant (pick one target to unlock for N minutes), and lockdown (clear grants and resume the base profile).

## Look

An engraved page: ink on paper with red rubrics (`ui/Theme.kt`, `ui/Plates.kt`). The unlock screen is **Malebolge**, the apps standing round a pit; their icons are drawn in `design/icons/` and converted to `res/drawable/app_*.xml`. A restore tag breaks the circle before Christ appears (`ui/RestoredScreen.kt`).

Credits: [IM Fell English](https://github.com/google/fonts/tree/main/ofl/imfellenglish) by Igino Marini (SIL OFL); [The Transfiguration](https://commons.wikimedia.org/wiki/File:Gustave_Dore_-_The_Transfiguration.jpg) by Gustave Doré (public domain).

## Unlocking with the prayer

The app opens on **Unlock**: every app and site that can be locked, as icons round the pit. Tap a locked one (or **Pray to unlock** on the block screen), say the Jesus Prayer aloud, and it opens for the chosen time. No tag needed. Tapping an unlocked icon locks it again. A grant tag opens this screen with the tag's apps and time.

Speech is recognised on the phone by [Vosk](https://alphacephei.com/vosk/) (`prayer/`), so it works offline, also on GrapheneOS without Google services. The first build downloads the model (`vosk-model-small-en-us-0.15`, 41 MB, Apache 2.0, checksum-pinned in `app/build.gradle.kts`) and bundles it in the APK.
