# Cattle Records

Herd records for a small cattle farm: a native Android app. **The UI must be stupid simple**: that outranks features.

- Build and test: `JAVA_HOME=/usr/lib/jvm/java-21-openjdk ./gradlew testDebugUnitTest assembleDebug lintDebug`
- Local debug APK: `app/build/outputs/apk/debug/app-debug.apk`
- Releasing (only when asked): bump `versionName` (X.Y.Z, **no betas**) and `versionCode` in `app/build.gradle.kts`,
  note it in `FEATURES.md`, commit, push, then `./release.sh notes.md` (`DRY=1` to check without publishing).
  CI builds unsigned; the script signs locally (cert `ff739cf5…`; `.release-props`, not in git, points to the signing settings). The key is never stored
  in this repo or its CI. Tag `vX.Y.Z`, one asset `cattle-records-X.Y.Z.apk`: phone updaters rely on that.
- Kotlin, Compose, Room. Offline, no account, no server. The internet is **only** for self-update
  (`Update.kt`, FocusFence style) and voice typing with the user's own Groq key (`Voice.kt`: audio and cow names go to
  Groq). Never send records anywhere else; never put a key in the repo or APK.
- In `app/src/main/java/com/flyboybyte/cattlerecords/`: `Records.kt` (model and rules), `HerdScreens.kt` (main tree, import, matching, calf entry, More),
  `Database.kt`, `MainActivity.kt` (navigation), `Ui.kt` (shared pieces), `Screens.kt` (to-do, one animal, edit, log), `MoreScreens.kt` (bull, to-do, past cows),
  `Settings.kt`, `Reminders.kt`, `Voice.kt`, `Update.kt`,
  `MilkScreen.kt` (milk cows and calendar).
- Tests need no emulator (Robolectric, `sdk = [35]`). Database layouts are in `app/schemas/`; add a migration test per version.
- Real records: any entity change needs a Room version bump and migration, never a destructive one.
  The in-app backup was removed on 2026-12-05 by the owner; don't add it back unasked.
- README is for users: super simple, screenshots (`docs/screenshots/`, from `ShotsTest`), no build instructions.
- Medicine, weights and expenses were removed from the UI; their tables and enum values stay so old records load.
- UI rules: big buttons, plain words, one job per screen, confirm before anything destructive.
- Look at screens before calling UI work done: `SHOTS=<dir> ./gradlew testDebugUnitTest --rerun-tasks --tests '*ShotsTest'` writes PNGs.
- `web-prototype/` is the first draft, superseded by the app (native Kotlin was chosen, 2026-12-04). Don't extend it.
- Feature list and owner choices: `FEATURES.md`. Current direction: `docs/INTENT.md`.
