# Evergrove system-wide audit and gap list (2026-12-26)

## Inspection statement (AGENTS.md rule 8)
- **Date/time:** 2026-12-26 14:58 to about 15:20 UTC.
- **Repository / branch:** `HeWhoArose/Dayseed`, branch `claude/inspiring-gates-0q5fpd`.
- **Inspected remote commit:** `7a13ec44e07078832722dfa5e7694efa32dc8aa4` (`origin/main` and the branch are identical). **Imported workspace/base SHA:** same (fresh clone in a new container).
- **Method:** static inspection plus GitHub Actions run history. **No build or test was run in this session**: the new container has no Android SDK. The last executed evidence (3 of 3 full runs, 382 tests, lint 0 errors, debug build) is from the previous container at `1f7a32a`, with simulated Robolectric rendering, not a device.
- **Inspected:** `app/build.gradle.kts` (flags, signing, versions), `AndroidManifest.xml`, `res/xml/backup_rules.xml`, `data_extraction_rules.xml`, `gradle/libs.versions.toml`, `.github/workflows/android.yml`, GitHub Actions runs and logs, `SettingsPanels.kt` (privacy and automatic-backup text), `DayseedRepository.kt` and `WeeklyReminderEngine.kt` (quiet hours, caps), `AutoBackupManager.kt`, `DESIGN.md`, `CHANGELOG.md`, docs 09, 12, 25, 27, 28, 41, `metadata.json`.
- **Not inspected / BLOCKED:** whether signing material is tracked in git (a repo guard hook blocked the command, and I did not work around it); real device behaviour; GitHub repository settings (branch protection); the Android build in this container; full UI re-render.

## Gaps, most serious first
| # | Gap | Evidence | Severity |
|---|---|---|---|
| 1 | **CI has failed on every push since at least 2026-11-25** (six consecutive runs, latest on `7a13ec4`). Cause: `gradlew` is committed as mode `100644` (not executable), so the CI step exits with code 126 before any test starts. No automated check has protected `main` for a month; `main` accepts direct pushes. | GitHub run 50506530788, step "Unit tests, lint and debug APK"; `git ls-files -s gradlew` | High |
| 2 | **No real-device evidence for anything.** Notification permission prompt, backup folder picker, reminder delivery, TalkBack, updating over an existing install (including the Dayseed to Evergrove update), and large-screen or tablet behaviour are all NOT RUN. Stage C is not authorised. | docs/12, docs/49 | High |
| 3 | **Not release-ready.** Release builds use the debug signing configuration; code shrinking is off; the application id is a generated placeholder; no upload key, privacy-policy URL, data-safety answers or screenshots exist. Whether signing material is tracked in git could not be checked (blocked). | `app/build.gradle.kts` lines 54-79, 71 | High (owner) |
| 4 | **Automatic backup is unencrypted and its failures are silent.** It writes readable JSON into a folder that may be cloud-synced; the Privacy panel does not mention automatic backup at all; if folder permission is lost the only sign is a status line inside Settings. There is no password option and no nudge when no backup has run for a long time. App data is excluded from Android's own backups, so a lost phone loses everything unless a backup exists. | `AutoBackupManager.kt`, `SettingsPanels.kt` privacy text, `backup_rules.xml` | Medium-High |
| 5 | **Governance documents are stale.** `docs/27` and `docs/28` were last updated 2026-11-22 and contain no D-24x or D-25x entries, though AGENTS.md rule 4 requires them; the first-run flow, name, automatic backup, Journal week strip and Evergrove rename have no traceability rows. D-251's later UI changes have no decision number and the Journal week strip silently supersedes D-250. | doc history and grep counts | Medium |
| 6 | **DESIGN.md contradicts the shipped state.** It still says "Research baseline only... not approved for implementation", lists visual direction, typeface and palette as Open, and "Owner approval: not yet recorded", while a tokenised UI has shipped under D-213. CHANGELOG records only the 2026-10-17 planning package and no application releases. README's product-scope paragraph is outdated. Two documents share number 40; number 42 is missing. | `DESIGN.md` 6 and 150-158, `CHANGELOG.md` | Medium |
| 7 | **Accessibility target gap.** Journal calendar cells are 40 dp tall (reduced from 44 to fit the week strip) against the DESIGN.md aim of 48 dp. No TalkBack run exists. | `SharedCalendarComponents.kt` journal mode | Medium |
| 8 | **Test infrastructure is mitigated, not proven.** An intermittent failure (about 2 runs in 10) was addressed by hardening `MainDispatcherRule`; 10 of 10 later runs were clean, which is encouraging, not proof. No test covers the automatic-backup file writing (only the due-time and pruning rules), Journal week navigation arrows, or the first-run theme swatches. | docs/12 | Medium |
| 9 | **Dead and inconsistent code.** Quiet hours were removed from the product (D-248) but `setQuietHours`, presets, summary helpers, seeded `quiet_hours_*` settings and a `QUIET_HOURS` deferral path remain (the engine passes "no quiet hours"); a hidden `daily_reminder_cap` of 3 has no visible control. | `SettingsSupport.kt`, `WeeklyReminderEngine.kt`, `DayseedRepository.kt` | Low-Medium |
| 10 | **Offline claim vs build configuration.** The app has no network code or internet permission, but `metadata.json` declares a server-side Gemini capability and the build applies the Google secrets plugin; neither is used. Harmless today, confusing for a privacy-first product. | `metadata.json`, `app/build.gradle.kts` | Low |
| 11 | **Dependencies are behind**: Compose BoM 2024.09, AGP 9.1.1 (9.5.3 available), several AndroidX libraries; 28 lint warnings. Previously deferred by the owner (docs/41 7.3). | `libs.versions.toml`, lint output | Low |
| 12 | **Brand and tooling housekeeping.** Evergrove appears by name only in the welcome flow and About; the launcher icon was left unchanged by owner choice; repository, Gradle and AI Studio project still say Dayseed; each new cloud container loses its Android SDK because the environment has no setup script. | docs/49, this session | Low |

## What was checked and found sound
- Manifest: `allowBackup=false`, backup and device-transfer rules exclude database, preferences and files; only exported component is the launcher activity; no internet permission.
- Database schema version 4 and backup format 3 unchanged by the rebrand; restore round trip covered by tests.
- Version is 1.2.0 (build 4), consistent between the manifest, About and tests.

## Recommended next actions (none taken)
1. Make `gradlew` executable (or call `bash gradlew` in CI), watch the first green run, then consider requiring CI on `main`.
2. Put a debug build on a real phone and run the device checklist (docs/38) including the Dayseed to Evergrove update.
3. Decide release signing, application id and store listing items; check whether signing material is tracked.
4. Add automatic-backup wording to the Privacy panel, a visible failure or "no backup for N days" prompt, and optionally a password.
5. Reconcile docs 27, 28, DESIGN.md status, CHANGELOG and the decision log with the shipped UI.
6. Remove dead quiet-hours code and the unused Gemini metadata and secrets plugin, or document why they stay.
