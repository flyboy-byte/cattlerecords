# Cattle Records

Simple herd records for Android. Big buttons, plain words, works with no signal. No account, and the app has no internet permission.

**Status:** beta, not yet tested on a phone.

## What it does
- Find a cow by tag number or name
- Record medicine (with a "do not sell" withdrawal warning), weights, breeding, calving and notes
- A page for milk cows, with AI details and dry-off dates
- Bull in and out, with the calving window
- Keep a simple list of expenses with yearly totals
- Show who is calving soon
- Mark animals sold or dead
- Save and load a backup, or export a spreadsheet

## Install
Download the APK from [Releases](https://github.com/flyboy-byte/cattlerecords/releases), open it on the phone and allow the install.

> [!IMPORTANT]
> Records live on the phone. Use **Backup** regularly and keep the file somewhere else. If Android's phone backup is on, a copy may also go to your Google account.

## Build
Needs JDK 21 and the Android SDK (platform 35).

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug
```

CI builds an unsigned release APK; releases are signed separately.
