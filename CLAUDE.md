# Cattle Records

Herd records for Logan's dad: a native Android app. **The UI must be stupid simple**: that outranks features.

- Build and test: `JAVA_HOME=/usr/lib/jvm/java-21-openjdk ./gradlew testDebugUnitTest assembleDebug lintDebug`
- Local debug APK: `app/build/outputs/apk/debug/app-debug.apk`
- CI: `.github/workflows/build.yml` tests, lints and uploads an **unsigned** release APK. Sign it on the laptop with drag-tree's release key (`apksigner`, settings in `~/projects/drag-tree/android/local.properties`), check cert `ff739cf5…`, attach to a GitHub release. The key is not stored in this repo or its CI. Bump `versionCode` every release.
- Kotlin, Compose, Room. Offline, no account, no server, no internet permission.
- In `app/src/main/java/com/flyboybyte/cattlerecords/`: `Records.kt` (model and rules), `HerdScreens.kt` (main tree, import, matching, calf entry, More),
  `Database.kt`, `MainActivity.kt` (navigation), `Ui.kt` (shared pieces), `Screens.kt` (to-do, one animal, edit, log), `MoreScreens.kt` (bull, expenses),
  `MilkScreen.kt` (milk cows and calendar).
- Tests need no emulator (Robolectric, `sdk = [35]`). Database layouts are in `app/schemas/`; add a migration test per version.
- Real records: any entity change needs a Room version bump and migration, never a destructive one.
  The in-app backup was removed on 2026-12-05 at Logan's request; don't add it back unasked.
- UI rules: big buttons, plain words, one job per screen, confirm before anything destructive.
- Look at screens before calling UI work done: `SHOTS=<dir> ./gradlew testDebugUnitTest --rerun-tasks --tests '*ShotsTest'` writes PNGs.
- `web-prototype/` is the first draft, superseded by the app (Logan chose native Kotlin, 2026-12-04). Don't extend it.
- Feature list and owner choices: `FEATURES.md`. Current direction: `docs/INTENT.md`.
