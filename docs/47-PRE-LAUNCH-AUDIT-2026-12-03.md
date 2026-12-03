# Pre-launch audit: first launch, tutorial, first-asked settings, release config (2026-12-03)

Inspected: branch `claude/inspiring-gates-0q5fpd` at `29ae711` (workspace equals remote; `git fetch` run 2026-12-03). Paths: `TodayScreen.kt` 220-340 and 750-1116 (first-use scene), `MainActivity.kt` 135-160, `SettingsScreen.kt`/`SettingsPanels.kt` (week start, notifications), `DaypartVisuals.kt` 68-73, `app/build.gradle.kts` 11-80, `AndroidManifest.xml`. Not inspected: device behaviour, Play Console requirements, store assets. Source inspection plus `:app:lintDebug` (exit 0, 0 errors, 26 warnings, 2026-12-03, Robolectric-era toolchain, JDK 21). Nothing here is a release claim (Stage C/D NOT OPEN).

## First launch today
1. Today shows a first-use scene: "Welcome to Dayseed", "Plant Your First Habit", "Explore Dayseed", and a collapsed "Set Up Dayseed" list holding week start, alerts and Restore Backup.
2. The Android notification dialog opens by itself the first time the app starts (once, `MainActivity`), before the user has read anything.

## Findings
| # | Finding | Severity |
|---|---|---|
| 1 | No first-run setup is actually *asked*: week start and alerts sit behind a collapsed "Set Up Dayseed" button that most people will skip. | High |
| 2 | The notification permission appears with no explanation, on top of the welcome screen. If declined it is never asked again in context, yet reminders default on, so reminders silently never arrive. | High |
| 3 | No name: greeting is generic and there is nowhere to set one. | Medium (requested) |
| 4 | No tutorial or help anywhere (Settings has only About). New users get no explanation of the + pop-up, streaks, Grove or Journal. | High (requested) |
| 5 | Week start offers only Monday or Sunday; Saturday is missing. In first run it is a "(tap to switch)" text line with no button look. | Medium |
| 6 | D-126 (Auto Backup choice during setup) is not present in the first-run screens. | Medium (approved decision unmet) |
| 7 | "Allow" and "Restore Backup" buttons are 40dp (below the 48dp target used elsewhere). "Alerts: Ready/Off" is jargon. | Low |
| 8 | Greeting reads "Good night" from 19:00 (D-245 night start), which feels early; "Good evening" until about 21:00 reads better. | Low |

## Release configuration (blockers for a store release)
| # | Finding | Severity |
|---|---|---|
| R1 | The **release build is signed with the debug keystore that is committed in the repo**. A store release needs an owner-held upload keystore (never committed). | Blocker |
| R2 | `applicationId` is `com.aistudio.dayseed.wkqmfl` (generated placeholder). It cannot be changed after publishing. | Blocker (owner decision) |
| R3 | Code shrinking (R8) is off; `versionCode 2` / `versionName 1.0.1`. Acceptable for a first release but should be a deliberate choice. | Info |
| R4 | Lint: 0 errors; warnings are outdated library versions and two oversized vector icons. | Info |
| R5 | Automated tests are Robolectric only; no device, TalkBack or reminder-delivery run has been done. | Gap |

## Recommended first-run flow (proposal, needs owner approval)
Three short skippable steps, then an optional tutorial, every answer editable later in Settings:
1. **Welcome + name** (optional). "What should we call you?" Stored only on the device; greeting becomes "Good morning, Sam". Skip keeps the plain greeting.
2. **Week starts on** Monday, Sunday or Saturday (default follows the device locale).
3. **Reminders**: one line explaining why, then the system permission dialog on tap (not at launch). Decline is fine and the app says reminders are off.
Then a three-card "How Dayseed works" (tap + to log, streaks grow your Grove, Journal for how it felt), skippable and reopenable from Settings > About. Auto Backup (D-126) is offered as a fourth optional line or via Settings with a reminder.

## Status after implementation (D-251)
Findings 1-5 and 7 are addressed in code (first-run flow, permission asked in context, Saturday, name, tour, 48dp targets in the new screens). Finding 6 (Auto Backup choice, D-126) and finding 8 (greeting wording) are **not** changed. R1-R3 (release signing, application id, shrinking) are **not** changed and remain owner decisions before any store release.
