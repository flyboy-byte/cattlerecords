# Cattle Records

Herd records for a small cattle farm: a native Android app. **The UI must be stupid simple**: that outranks features.

- Build and test: `JAVA_HOME=/usr/lib/jvm/java-21-openjdk ./gradlew testDebugUnitTest assembleDebug lintDebug`
- Local debug APK: `app/build/outputs/apk/debug/app-debug.apk`
- Releasing (only when asked): bump `versionName` (X.Y.Z, **no betas**) and `versionCode` in `app/build.gradle.kts`,
  note it in `FEATURES.md`, commit, push, then `./release.sh notes.md` (`DRY=1` to check without publishing).
  CI builds unsigned; the script signs locally (cert `ff739cf5…`; `.release-props`, not in git, points to the signing settings). The key is never stored
  in this repo or its CI. Tag `vX.Y.Z`, one asset `cattle-records-X.Y.Z.apk`: phone updaters rely on that.
- Kotlin, Compose, Room. Works offline, no account. The internet is **only** for self-update (`Update.kt`, FocusFence
  style), voice typing with the user's own Groq key (`Voice.kt`: audio and cow names go to Groq) and sharing records
  between phones once joined to a sync server (`Sync.kt`). Settings also posts typed feedback (no records or logs) to
  that server's `/feedback`. Never send records anywhere else; never put a key or join
  code in the repo or APK.
- Sync: `server/cowsync.py` (stdlib only; test `python3 -B -m unittest discover -s server`). Newest change to a record
  wins. The phone diffs the database against `noBackupFilesDir/sync.json`, so the database layout has no sync columns:
  **a new entity field must be added to `Sync.kt`'s encode and decode**, and a new table to `records()`, `decode()`, `put()`, `drop()` and the
  server's `TABLES` (and a new animal field to `Merge.kt`). `SyncTest` runs two phones against the real script. Server release: `server/release.sh notes.md`
  (tag `server-vX.Y.Z`, never "latest", or phones stop seeing app updates).
  **A new synced table: update the running server before releasing the app**, or the old server rejects the whole sync.
  Also raise `KINDS` in `Sync.kt`, so phones that skipped the records while older ask for them again.
- Logs (`AppLog.kt`) never hold keys, codes, tokens or dictated words.
- In `app/src/main/java/com/flyboybyte/cattlerecords/`: `Records.kt` (model and rules), `HerdScreens.kt` (main tree, import, matching, calf entry, More),
  `Database.kt`, `MainActivity.kt` (navigation), `Ui.kt` (shared pieces), `Screens.kt` (to-do, one animal, edit, log), `MoreScreens.kt` (bull, to-do, past cows),
  `Settings.kt`, `Reminders.kt`, `Voice.kt`, `Update.kt`, `Sync.kt`, `AppLog.kt`,
  `MilkScreen.kt` (milk cows and calendar),
  `Yearly.kt` (year counts, compare, print, preg check day), `Work.kt` (count, note for several),
  `Safety.kt` (deleted, clashes, copy), `Merge.kt` (joining two herd books), `Retro.kt` (our own pop-ups, date picker, tick boxes, themes).
- Tests need no emulator (Robolectric, `sdk = [35]`). Database layouts are in `app/schemas/`; add a migration test per version.
- Real records: any entity change needs a Room version bump and migration, never a destructive one.
  Copy, restore and spreadsheets are in `Safety.kt` (removed 2026-12-05, asked back 2026-12-07). A new record type must
  be in `Sync.kt`'s `records()`, `decode()`, `textOf()`, `put()` and `drop()`, which the copy file uses too. Prefer a new
  table to a new field on an old one: an older phone editing that record would wipe the field.
- README is for users: super simple, screenshots (`docs/screenshots/`, from `ShotsTest`), no build instructions.
- Medicine, weights and expenses were removed from the UI; their tables and enum values stay so old records load.
  The same goes for pastures and the map (taken out after 1.7.0; code at tag `v1.7.0`): not the focus, don't bring back unasked.
- UI rules: big buttons, plain words, one job per screen, confirm before anything destructive.
- **The look is retro simplicity (owner's words, 2026-12-05) and is required:** read `docs/DESIGN.md` before any UI
  work, including web pages, maps and pictures. `DesignTest` enforces it; don't loosen the test to get a change through.
- Look at screens before calling UI work done: `SHOTS=<dir> ./gradlew testDebugUnitTest --rerun-tasks --tests '*ShotsTest'` writes PNGs.
- `web-prototype/` is the first draft, superseded by the app (native Kotlin was chosen, 2026-12-04). Don't extend it.
- Feature list and owner choices: `FEATURES.md`. Current direction: `docs/INTENT.md`.
