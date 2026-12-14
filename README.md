# viit-tracker

Your VIIT attendance, without the portal.

viit-tracker is an Android app for VIIT students that turns the college
attendance portal into a fast, offline-friendly dashboard. Check where you
stand, see how many classes you can safely miss, and keep the whole semester's
register in your pocket.

[![Android release workflow](https://github.com/naveenxd/viit-tracker/actions/workflows/android-release.yml/badge.svg)](https://github.com/naveenxd/viit-tracker/actions/workflows/android-release.yml)

## What it does

**Know the answer before you skip.** The dashboard shows your overall
percentage, attendance by subject, and a safe-bunk buffer calculated against
your target. A projection card lets you ask "what if I miss the next three
periods?" and see the result before it happens.

**See today at a glance.** Today's periods, present/absent badges and the
latest fetch time sit on the home screen. If a refresh fails, the app keeps
the last snapshot and says how old it is instead of pretending it is current.

**Carry the register.** Every day and subject is available as a scrollable
matrix, with month paging, holiday marking and CSV, JSON or PDF export. The
PDF is a clean, printable report you can send without opening a spreadsheet.

**Keep the timetable close.** A weekly timetable with day-by-day swiping,
faculty allocations and a home-screen widget that survives small launchers.

**Make it yours.** Light, dark and AMOLED themes, a 24-hour clock option,
reduced-motion support, five profile-card styles, and full/standard/minimal
widget layouts.

## Home-screen widget

The widget is a real 4×2 Android widget — not a launcher shortcut. It shows
your attendance percentage, today's subjects and the skippable-period count,
then adapts down to small hosts by hiding secondary rows. Tap it to refresh
without opening the app; the same background job services scheduled refreshes.
When cached data is old, the widget says so.

## Notifications

- **Attendance alerts** — a low-attendance warning when you drop below target.
- **Morning digest** — one quiet notification at 8:00 with today's timetable.
- **Update notices** — GitHub APK builds can announce a new release.

All three are controlled from Settings. The app asks for notification
permission only when you enable one, never at cold start.

## Privacy and security

- Portal credentials are stored in Android's encrypted storage, not in plain
  preferences.
- The Profile tab can be locked behind fingerprint or face unlock. If the
  biometric is removed, the tab stays locked instead of silently opening.
- Downloaded APK updates are verified against both the published SHA-256 and
  the installed app's signing certificate before the installer is invoked.
- Crash reports never include your roll number or password, and can be turned
  off in Settings.
- The app talks to the configured attendance service; it does not scrape the
  portal directly from your phone.

## Install

1. Download the latest APK from
   [Releases](https://github.com/naveenxd/viit-tracker/releases).
2. Allow installation from your browser or file manager when prompted.
3. Open the app, sign in with your VIIT portal credentials and pick your
   update channel.

The sideload build updates itself in-app. The Play build updates through
Google Play and intentionally ships without the self-update permission.

## Build from source

Requirements:

- JDK 21
- Android SDK 36 (minSdk 24)
- Android Studio latest stable (optional)

```bash
git clone https://github.com/naveenxd/viit-tracker.git
cd viit-tracker

./gradlew :androidApp:assembleGithubDebug
adb install -r androidApp/build/outputs/apk/github/debug/androidApp-github-debug.apk
```

Add `sdk.dir=/path/to/Android/Sdk` to `local.properties` if the SDK is not
found automatically. The debug package is `com.vignan.tracker.debug`, so it
installs alongside the release app.

### Flavors

| Flavor | Purpose |
|---|---|
| `github` | Sideload APK with in-app GitHub updates |
| `play` | Play Store AAB, updated by Google Play |

```bash
./gradlew :androidApp:assemblePlayDebug
./gradlew :androidApp:testGithubDebugUnitTest :shared:testAndroidHostTest
```

### Release builds

```bash
VERSION_CODE=6 VERSION_NAME=1.2.1 ENABLE_ABI_SPLITS=true \
  ./gradlew :androidApp:assembleGithubRelease

VERSION_CODE=6 VERSION_NAME=1.2.1 ./gradlew :androidApp:bundlePlayRelease
```

An AAB cannot be installed directly; upload it to Play Console or use internal
testing.

## Releases

Pushing a `v*` tag runs the release workflow:

1. Unit tests and Android lint must pass.
2. Universal and per-ABI GitHub APKs are built and published.
3. `version.json` is refreshed on `main` for in-app updates.
4. A Play AAB is uploaded as a workflow artifact.

```bash
git tag v1.2.1
git push origin v1.2.1
```

Keep `VERSION_CODE` strictly increasing and never reuse a code on Play.

## Built with

- Kotlin Multiplatform + Compose Multiplatform (Material 3)
- Ktor (OkHttp) + kotlinx.serialization
- AndroidX activity, lifecycle, security-crypto
- WorkManager for background refresh and alerts
- Gradle wrapper, AGP 9

Android only by design: the audience is VIIT students on Android.

## Project layout

```text
androidApp/   Android app, widget, workers, update flow
shared/       Compose UI, domain logic, platform abstractions
tool/release/ version.json generation
changelog/    per-release "what's new" notes
```

## Contributing

Bug reports and pull requests are welcome. Run the unit tests before opening a
PR, and keep widget/notification behavior covered when you change it.

## License

No license file is present yet. Treat the code as all rights reserved until
one is added.

## Disclaimer

VIIT Tracker is an unofficial, student-built companion app and is not affiliated with, endorsed by, or officially connected to Vignan's Institute of Information Technology (VIIT).
