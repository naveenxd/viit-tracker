# Codebase Audit — viit-tracker

Date: 13 Dec 2026. Scope: all Kotlin/XML/Gradle files outside build output.
App size: about 20,000 lines of Kotlin (shared + androidApp). Tests: 34 tests, 473 lines.

## Verdict in short

The app works and the recent security work is good. It is not a toy.
But parts around it are half done: multiplatform is Android only in practice,
some code is dead, the backend is not in this repo, analytics has no off switch,
release builds are not shrunk, and CI does not run the tests that exist.

---

## 1. Half baked — started, not finished

### 1.1 "Multiplatform" that only runs on Android
- `shared/` has only `androidMain`, `commonMain`, `commonTest`.
  No iOS, Desktop, or JVM target exists in `shared/build.gradle.kts`.
- All `expect/actual` pairs have only an Android actual: Platform, CredentialStore,
  DeviceTilt, SheetBackdrop, SystemBars, AppBackHandler.
- `commonMain` code uses `java.util.Calendar`, `java.util.Date`, `java.text.SimpleDateFormat`
  in `ProjectionCard.kt`, `DashboardScreen.kt`, `ReportScreen.kt`, `TodayPeriodBunkCard.kt`.
  This code cannot run on iOS or Desktop. It only looks multiplatform.
- Fix choice: either (a) say "Android app with shared code" and drop the expect/actual layer,
  or (b) move all dates to `kotlinx-datetime`, add real targets, and write the missing actuals.
  Do not keep the middle state.

### 1.2 Dead code that looks live
- `Greeting.kt` + `GreetingUtil.kt`: template sample code. No caller uses them.
- Bunk simulator API: `simulateBunk()` exists in `ApiClient`, `AttendanceRepository`,
  and DTOs, but no screen calls it. Zero callers outside those three files.
  The projection screen does its own local maths. So this is either an abandoned
  server feature or a missing button. Remove it or wire it.
- `res/xml/glance_widget_provider.xml`: never referenced. The widget uses classic
  `RemoteViews` (`WidgetUpdater.kt`, 723 lines). This XML is a leftover from a
  Glance plan that was dropped.
- `composeResources/drawable/compose-multiplatform.xml`: template leftover, no use found.
- `ApiClient.apiKeyProvider`: always `{ null }`. The `X-API-Key` header is never sent.
  Nobody passes a key. Dead parameter.
- Unused dependencies: `lifecycle-viewmodel-compose` / `runtime-compose` are declared
  in `shared`, and a different lifecycle version in `androidApp`, but no `ViewModel`
  class exists anywhere in the code.

### 1.3 Analytics: app side done, rest missing
- `AnalyticsPinger.kt` is finished and careful (hash on device, once per IST day,
  debug builds off).
- But the server is not in this repo: no Worker code, no D1 schema, no `wrangler.toml`.
  The same is true for the attendance API Worker and the KV config store.
  If that one Cloudflare account is lost, the app cannot be rebuilt from this repo.
- `ANALYTICS.local.md` is a local draft. It is excluded by `.git/info/exclude`,
  not by `.gitignore`, so a fresh clone tool or another machine can commit it by mistake.
- The draft's own open questions are still open in code: no Settings opt-out toggle.
  `PRIVACY.md` says plainly there is no toggle. The draft recommends one for Play review.
- `ANALYTICS_KEY` is written into the APK as a BuildConfig string. Anyone can extract it.
  The header is fine as a spam filter only if the server rate-limits hard. That server
  code is not here to check.
- Default analytics URL is hard-coded in `androidApp/build.gradle.kts` (`workers.dev`),
  while the comment above it says config is "injected, not committed".

### 1.4 API endpoint discovery is a workaround, not a design
- `ApiClient` fetches an unsigned config doc from `kv.devh.in` (a UUID path hard-coded
  in source), and if JSON parsing fails, it regex-extracts the first `https://` URL in the text.
- The host pin to `*.nxd2k26.workers.dev` + HTTPS-only check is good and stops most attacks.
- But a regex-scraped URL from an unsigned doc is fragile. One format change on that
  service and first-run users fall back to the bundled URL silently. There is no log line.

### 1.5 Release build is not finished
- `isMinifyEnabled = false` in release. The `proguard-rules.pro` file is the untouched
  template (all comments). `isShrinkResources` is not set.
  Result: release APKs carry dead code and full names. This also means the checksum
  feature works harder than needed, and reverse engineering is trivial.
- No `LICENSE` file. The README says so itself. Do not call the repo open source yet.

### 1.6 Play release is half automated
- CI builds the AAB and uploads it as a workflow artifact, then a human uploads it
  in Play Console by hand. The workflow comment admits this.
- `VERSION_CODE` comes from `github.run_number`. That counter is per workflow, and
  manual + tag runs share it. It works, but it is not a version you control.
- CI runs no tests and no lint. Both jobs only assemble. A broken unit test still ships.

### 1.7 Widget background refresh
- The widget updates on tap (JobScheduler one-shot) and hourly via `updatePeriodMillis`.
- There is no periodic WorkManager job. Android may delay or drop the hourly update
  with no retry logic beyond the tap path.
- Realme Shelf / Oppo catalogue listing is documented in the README as "not implemented".
  Correctly diagnosed, but still missing.

---

## 2. What can be fixed (bugs and risks)

### High priority
1. **Login rate limit resets on app kill.** `LoginAttemptLimiter` keeps failures in
   memory only. Force-stop the app and the 10/hour limit is gone. Persist failure
   timestamps (encrypted prefs already exist) or accept it and say so in code comments.
2. **Checksum check fails open.** `UpdateInstaller.verifyChecksum()` returns silently
   when the expected hash is blank. A manifest bug then installs an unverified APK.
   Fail closed for release, or log loudly.
3. **Pre-release libraries in production.** Material3 `1.11.0-alpha07`,
   Lifecycle `2.11.0-beta01`, security-crypto `1.1.0-alpha06` (see 3.2). Alpha/beta
   APIs can break or change behaviour between builds. Pin stable releases.
4. **Silent failures everywhere.** `runCatching` swallows errors in cache reads,
   analytics, updater, and credential store. If `EncryptedSharedPreferences` fails to
   open, `prefsUnavailable` is set for the whole process and credentials quietly become
   memory-only; the user finds out only at next launch when logged out. Add a log
   (even a plain `Log.e` / Timber) and a user message for the credential-store case.
5. **No crash reporting.** One `Log.e` in `WidgetRefreshJob` is the only logging in the
   app. You will not learn about release crashes except through user reports.

### Medium priority
6. **Duplicate and drifting versions.** Ktor 2.3.12, coroutines 1.8.1, serialization 1.7.3
   are hard-coded in both `shared/build.gradle.kts` and `androidApp/build.gradle.kts`,
   outside the version catalog. Lifecycle is 2.11.0-beta01 in `shared` but 2.8.6 in
   `androidApp`. security-crypto is declared twice (catalog + hard-coded in androidApp).
   One catalog entry each; delete the rest.
7. **Old networking stack.** Ktor 2.3.12 and coroutines 1.8.1 are from 2024. Upgrade
   through the catalog, not by editing two files.
8. **Caches never expire.** `ResponseCache` keys (`register_v1`, `profile_v1`,
   `report_v1_*`) have no TTL. Old data paints instantly (intended), but nothing forces
   a refresh if the background refresh keeps failing. Add a "fetched at" stamp per entry
   and mark data stale after a set time. Report cache keeps the last 12 ranges — good.
9. **Login form loses state.** `AttendanceScreen` uses plain `remember`, not
   `rememberSaveable`. Rotation is handled by `configChanges`, but process death
   (low memory kill) wipes the typed roll number and password. Use a ViewModel or
   `rememberSaveable` for the form fields (not the password text itself, if you prefer).
10. **Global mutable singletons.** `AppSettings` (object with `var` state),
    `AppContextProvider.context` (static var holding a Context), `AppDistribution.label`.
    These work, but they make tests order-dependent and hide lifecycle bugs.
    `AppContextProvider` also only ever points at the last activity's context pattern;
    it is set to `applicationContext`, which is safe — keep it that way and comment why.
11. **`POST_NOTIFICATIONS` asked at first launch** only so a background widget toast
    shows on Android 13+. A permission with no notification feature behind it is a
    Play review and user-trust risk. Either add a real notification (see §4) or
    drop the permission and the toast.

### Lower priority
12. Stale branches: `claude/nice-meitner-sylv1p`, `claude/profile-styles` on origin,
    plus a local `backup/todays-changes-20260922`. Delete or merge them.
13. `tool/release/__pycache__/` exists in the tree. Add `__pycache__/` to `.gitignore`.

---

## 3. What can be improved (structure and quality)

### 3.1 God files and the god interface
Files over 500 lines: ProfileStyles (1519), DashboardScreen (1307), ProfileScreen (1251),
ReportScreen (1121), ProjectionCard (1119), TimetableScreen (1074), RegisterScreen (935),
SettingsScreen (789), HomeWidget (766), WidgetUpdater (723), ProjectionMarkSheet (666),
github UpdateOverlay (655). Large files are hard to test and hard to review.
Split by screen section (one file per card/section), not by helper dumping.

`CredentialStore` is one interface with ~20 methods mixing four jobs: credentials,
attendance/response caches, API URL, and UI preferences (theme, clock, motion, profile
style). Split into `CredentialStore`, `AttendanceCacheStore`, `SettingsStore`.
The current split is also uneven in the implementation: theme/amoled/motion/profile-style
live in plain UI prefs (with a mirror), target % lives only in plain prefs, while
24h-clock, Sunday-classes and register-pinned live only in encrypted prefs. Pick one
rule: secrets encrypted, preferences plain. That also removes the "mirror must never lag"
comment chains in `CredentialStore.android.kt`.

### 3.2 EncryptedSharedPreferences is a dead end
`androidx.security:security-crypto` is deprecated by Google. It also forces the
synchronized-block-plus-mirror hacks because opening the store on the main thread is slow.
Plan a move to DataStore + a Keystore-wrapped key (or Tink), behind the existing
`CredentialStore` interface so screens do not change. This is the best moment to do the
interface split in 3.1, in the same change.

### 3.3 No ViewModel, state lives in the screen
Dependencies declare ViewModel support, but `AttendanceScreen` owns session state with
`remember` + three `LaunchedEffect`s, and every screen creates its own
`AttendanceRepository()` via `remember`. Introduce one `AttendanceViewModel`
(StateFlow for session/data/error) and let the widget path reuse the repository only.
This fixes 2.9 too and makes repository logic testable without Compose.

### 3.4 Tests: good tests, too few, not run
34 tests cover pure logic well: status maths, Code128, limiter, cache keys, URL pinning,
bunk summary. Missing entirely: `AttendanceRepository` (session expiry, logout race),
`ApiClient` error mapping, `CredentialStore.android`, `WidgetUpdater` rendering,
`UpdateInstaller` checksum, any Compose UI test (Espresso is a dependency with no tests).
Add the CI step first (`./gradlew test` + `lint`), then add tests for the repository
and updater, which carry the riskiest logic.

### 3.5 Two updater UIs will drift
github `UpdateOverlay` (655 lines) and play `UpdateOverlay` (201 lines) are separate
implementations of "check for update". The split itself is right (Play must not
self-update, and CI verifies the Play manifest). But shared states (checking, up to
date, failed, retry) are re-implemented. Extract the shared UI states; keep only the
download/install actions flavor-specific.

### 3.6 Dates, strings, accessibility
- Replace `java.*` date code in commonMain with `kotlinx-datetime`. One library,
  removes ~17 direct `java.util` uses and unblocks any future iOS/Desktop target.
- All user text is hard-coded English in Compose. `composeResources` holds only a
  drawable. If localisation is ever wanted, this is a big sweep; do it while splitting
  the god files, file by file.
- Motion exists as a setting (§ good), but check `contentDescription = null` uses:
  many are decorative (fine), icons-only buttons need labels. Do one pass with
  TalkBack and group by screen. The widget (RemoteViews) needs the same pass.

### 3.7 What is already good — keep it
Host pinning + HTTPS-only API URL, encrypted-only credentials with legacy plaintext
cleanup, `allowBackup=false`, `usesCleartextTraffic=false`, session expiry wipe,
shared fetch mutex between app and widget, checksum-verified updates, CI refusing
debug-signed tag releases, and the Play-manifest permission check in CI.
Recent commits (v1.4.0/v1.4.1) show this hardening was deliberate. Do not undo it.

---

## 4. What can be added (features, in value order)

1. **Analytics opt-out toggle + backend in repo.** One Settings switch, one
   `wrangler`/D1 folder in the repo with the Worker and schema. Closes the privacy
   gap in §1.3 and the Play Data Safety question in one move.
2. **Danger alerts.** A real notification when attendance crosses the target line
   (user-set %), plus "classes today" morning widget/notification. This also gives
   `POST_NOTIFICATIONS` a real reason to exist. Needs a periodic WorkManager job —
   which also fixes the widget refresh gap in §1.7.
3. **Crash reporting (opt-in, no Firebase needed if you keep the no-SDK rule).**
   A `POST /crash` to your own Worker with the same privacy rules as the pinger.
4. **Export/share.** Attendance report + register export to CSV/PDF/share sheet.
   Students need this for records; the data is already parsed.
5. **Biometric/profile lock.** Optional fingerprint unlock for the profile/fees data,
   which is the most personal screen. Fits the existing encrypted store work.
6. **Tablet/foldable and Glance widget.** Adaptive layouts for large screens, and a
   real Glance widget (the XML already exists) with size options and a config screen.
   Decide: finish Glance or delete the file (§1.2). Do not leave both.
7. **iOS/Desktop — only if wanted.** §1.1(b). This is a large project (date lib,
   actuals for tilt/blur/back/system bars, Ktor engine, credential store, widget
   replacement). Do not start it as a side task.
8. **Housekeeping adds:** `LICENSE`, `CONTRIBUTING.md`, PR template, dependabot/renovate
   for Gradle deps (weekly, stable channels only — aligns with §2.3).

---

## Suggested order

1. Delete dead code (§1.2) + add `.gitignore` fixes (§2.13, §1.3). Half an hour.
2. CI: run tests + lint on every PR (§1.6, §3.4). Add `LICENSE`.
3. One version catalog, stable versions, minify+shrink on (§1.5, §2.3, §2.6).
4. ViewModel + store split + limiter/checksum fixes (§2.1, §2.2, §3.1–3.3).
5. Analytics toggle + backend in repo (§1.3, §4.1).
6. Then features in §4 order.
