# Evergrove brand migration: inventory, plan and report (2026-12-19)

Owner instruction (2026-12-19): rebrand the existing Android app from **Dayseed** to **Evergrove: Habit & Journal** as a controlled migration, not a rewrite. Recorded as **D-252**. Stage C and Stage D remain NOT OPEN; nothing here is published or submitted.

## Phase 0: preconditions (inspected 2026-12-19 15:25 UTC)
- Repository `HeWhoArose/Dayseed`, branch `claude/inspiring-gates-0q5fpd`, initial commit **`81c0f4660bce27bc57130b5c2c90bc2fc6caa6be`**, equal to `origin/main` at that time. Working tree clean (apart from test-regenerated evidence images, restored).
- `:app:assembleDebug` succeeded before any change (exit 0, 18.9 MB APK).

## Migration inventory
| Area | Finding | Decision |
|---|---|---|
| Display name | `strings.xml` `app_name` = Dayseed; also a brand constant and about 60 user-visible strings (welcome, tutorial, Settings, About, privacy, errors, reminders, backup messages, readable-export header) | **Change** to Evergrove |
| Launcher icon | Adaptive icon (seed, sprout and horizon arc) + legacy PNGs; contains no text | **Visual unchanged** (preserves the botanical identity); asset comments renamed. A grove-style variant is offered separately for owner choice |
| Splash screen | No custom splash; Android's system splash uses the launcher icon | Nothing to change |
| In-app brand | `DayseedBrandLogo` wordmark and motto text, emblem descriptions | **Change** wordmark text and descriptions; keep the emblem and motto |
| Application id | `com.aistudio.dayseed.wkqmfl` | **Preserve** (changing it creates a different app and loses installed data) |
| Code package and identifiers | `com.example.dayseed`, `Dayseed*` classes, test tags, `Theme.Dayseed`, `dayseed_chime` | **Preserve** (not user-visible; renaming is a refactor, not a rebrand) |
| Signing | Release is signed with the committed debug keystore; no upload key | **Unchanged**; owner action before any store release |
| Play Store configuration | None in the repository | Draft listing text added as a document only |
| Database | `dayseed.db`, schema version 4 | **Preserve** |
| Backup format | `backup_kind` `dayseed_portable_backup`, format and schema version 3, `dayseed_encrypted_backup_v1`, `dayseed_readable_journal_export` | **Preserve** so files from either name restore |
| Backup file names | `dayseed-backup-DATE.dayseed.json` (manual), `dayseed-backup-DATE.json` (automatic) | **Change** new files to `evergrove-backup-DATE.json`; automatic backup pruning recognises both names; internal safety files keep `.dayseed.json` |
| Notifications | Channel ids `dayseed_reminders_v2` (legacy `dayseed_reminders`), alarm actions, WorkManager names, delivery keys, `dayseed_ui_prefs` | **Preserve** ids (changing would orphan scheduled reminders and the user's channel settings); notification subtext and channel description reworded |
| Stored sample-data matcher | Cleanup helper matches the old demo text "Started Dayseed today..." | **Preserve** (it identifies stored rows) |
| Monetisation | No billing library, product ids or entitlement code; documents only (`docs/06`, `docs/33`) | Nothing to migrate |
| Gradle and repo names | `rootProject.name = "Dayseed"`, GitHub repository `Dayseed`, AI Studio `metadata.json` name | **Unchanged**; renaming is outward-facing, owner decision |
| Themes | The app has **seven** appearances (four botanical, three plain), not five | Reported; unchanged |
| "Add Progress" screen | Renamed "Today's log" earlier (D-250) | Verified under that name |

## Phase 1: changes made
- App label "Evergrove"; version raised to **1.2.0 (build 4)** so installed copies update.
- All visible "Dayseed" text in app code changed to "Evergrove" (with "an Evergrove" grammar): onboarding, tutorial, Settings, About, privacy, restore messages, habit-entry errors, reminder wording, readable export header.
- Backup and automatic-backup file names use `evergrove-` and remain restorable and prunable alongside old files.
- README, DESIGN.md heading, this report and a draft store listing updated; history kept.

## Left for the owner
Store listing submission, upload keystore, repository and AI Studio project rename, and whether to adopt a refreshed icon.

## Phase 2 and 3: verification evidence (2026-12-19, UTC, JDK 21, Gradle 9.3.1, Robolectric sdk 34, Linux container; not a device)
| Check | Command | Result |
|---|---|---|
| Unit tests | `./gradlew cleanTestDebugUnitTest :app:testDebugUnitTest`, three consecutive runs on `1f7a32a` | PASSED 3 of 3: 382 tests, 11 skipped (opt-in), 0 failures each |
| Lint | `:app:lintDebug` | 0 errors, 28 warnings (library versions, two oversized vector icons) |
| Debug build | `:app:assembleDebug` | PASSED, `app-debug.apk` 18.95 MB |
| New regression tests | `EvergroveBrandMigrationTest` (5 tests) | PASSED: visible name; application id, database name and version, channel id preserved; backup marker and version unchanged and a backup restores into a fresh database; automatic-backup names and pruning across both prefixes; guard that no visible "Dayseed" string remains in app code |
| Tests updated for new wording | four existing tests | now expect "Evergrove" |
| Rendered screens | screenshot suite at 360dp, 320dp, 1.5x text, dark, all seven appearances at four times of day | Inspected Today, Your Habits, Habit Detail, Today's log, Journal, Insights, Settings, Living Grove, first-run flow and the theme sheet: no clipping, overlap or contrast regressions seen. The launcher icon is unchanged (checked from its PNG). No custom splash exists. The About sheet and the system launcher are dialogs or OS surfaces the harness cannot capture: NOT RUN |
| Real device, TalkBack, real reminder, real update over an existing install | n/a | NOT RUN |

Database and backup compatibility: schema version 4 and backup format 3 unchanged; backup round trip passed; a backup made before the rename uses the same markers and restores the same way (covered by the unchanged format plus the existing restore suite). Purchases: none exist in the app, so there is nothing to migrate or test.
