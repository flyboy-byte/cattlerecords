# Cattle Records

Simple herd records for Android. Big buttons, plain words, works with no signal. No account, and the app has no internet permission.

**Status:** version 1.1.0. Tested by automated tests, not yet tried on a real phone.

## What it does
- **Get the herd in:** pick a tag color and a run of numbers, then switch off the ones you don't have
- **Match calves:** tap a mother, then tap her calves
- **See the herd:** one line per mama cow with this year's calving date; open a cow to see her family
- **Add a calf:** number, heifer or steer, save. The date is already today
- **Milk cows, kept apart (under More):** heat, AI and calving dates, with a calendar
- **Also under More:** things to do, bull dates and expenses
- Medicine with a "do not sell" warning, weights, breeding, notes, sold and died

## Install and keep it updated
**Automatic updates (recommended):** install [Obtainium](https://github.com/ImranR98/Obtainium), tap **Add app**, paste
`https://github.com/flyboy-byte/cattlerecords` and install. It checks for new releases and offers the update.

**By hand:** download the APK from [Releases](https://github.com/flyboy-byte/cattlerecords/releases/latest), open it on the
phone and allow the install.

The app itself has no internet permission.

> [!IMPORTANT]
> Records live only on the phone; the app has no backup of its own. If Android's phone backup is on, a copy may go to your Google account.

## Build
Needs JDK 21 and the Android SDK (platform 35).

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug
```

CI builds an unsigned release APK; releases are signed separately.

## License
[GPL-3.0](LICENSE)
