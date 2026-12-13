# Implementation notes (Dec 2026 audit fixes)

Done:
- Removed dead code: greeting sample, bunk-simulator endpoint chain (local maths stays), unused Glance XML, sample drawable, dead API-key parameter.
- One version list (`gradle/libs.versions.toml`) for all libraries; stable lifecycle 2.9.4 (2.11 needs compileSdk 37, not usable here). Material3 stays alpha07 because the Compose pair must match; the app build passes with it.
- Login limit survives app kill (failures saved in plain prefs, not secrets).
- Update install fails closed when the release hash is missing.
- Saved report/register/profile data expires after 7 days (old data without a date stamp still works).
- Display settings are plain prefs; only password/attendance data stay encrypted.
- Store interface split into credential / cache / settings sections (same Android impl file).
- `AttendanceViewModel` owns the repository; roll number, password visibility and remember-me survive process death (password text itself is not saved).
- Background checks every ~6 hours: widget refresh, low-attendance alert, and (github flavor only) update-available notice. Play flavor never self-updates.
- Crash reports: saved on device first, sent on next launch if enabled in Settings. Server endpoint is not in this repo, so sending can fail until the server adds it.
- Share CSV buttons in Report and Register. Optional fingerprint lock for Profile (falls back open when no fingerprint is set up). Tablet/large-screen centered layout for the whole app.
- `LICENSE` (MIT), `CONTRIBUTING.md`, PR template, dependabot, `.gitignore` fixes, new unit tests.

Skipped on purpose:
- Analytics opt-out toggle and backend code in repo (your skip #1). The server code is not in this repo, so it cannot be added here alone.
- iOS/Desktop (your skip #7) and multi-language localization (your call).
- CI test/lint step: left for when the Play release is done, per your message.
- Minify/shrink: stays off, per your message (it caused issues).
- Large rewrites not done: splitting the big screen files, moving encrypted storage to a new library, moving all screen state into a ViewModel. These are risky without a device test, so they were not faked.
- Dates stay with Android `java.*` code because the app is Android only. This code would need a change only if you ever add iOS/Desktop.
