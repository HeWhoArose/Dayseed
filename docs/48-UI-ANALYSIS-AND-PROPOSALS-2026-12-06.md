# Whole-UI analysis and proposed alternatives (2026-12-06)

Method: current screens rendered by the Robolectric screenshot suite at 360dp (light) on `main` `2929f3e` plus later docs; reviewed with the installed `design-review` (0-4 rubric), `critiquing-visual-design` (eight principles) and `no-slop-ui` skills. `DESIGN.md` is the design authority, so the no-slop-ui rules that conflict with Dayseed's approved rounded botanical identity (pill shapes, 14dp+ radii, soft tints) were **not** applied. The `rcs-frontend` and `better-design` skills were installed but not used: they create new visual identities, which this audit does not propose. Renders are not a device test. Mockups are **proposals only**; nothing here is approved or implemented.

| Screen | Score | Main reason |
|---|---|---|
| Today | 3/4 | Progress card, week strip and a transient Undo bar push habits down: only about 3.5 rows are visible. |
| Habits | 2/4 | Tall cards, a lone Grove button, a full-width search box and a three-dot menu per card; about 3 habits per screen. |
| Habit Detail | 3/4 | Good Recent days; collapsed cards "Lifetime Progress & Rules" and "Lifecycle" still read as internal terms. |
| Journal | 3/4 | Month calendar takes about 60% of the first screen; entries start below the fold (owner asked for the calendar to stay open). |
| Insights, Trends | 3/4 | Clear 14-day graph; weekly board below is dense. |
| Insights, Stats | 2/4 | Metric-card grid with zero values ("Weekly goals met 0 / 0") and two bare counts. |
| Day Detail | 3/4 | Same fact stated twice per habit ("Done · goal reached" and "Goal met (100%)"). |
| Settings | 3/4 | Week start appears as a row, inline chips and a sheet. |
| New Habit | 3/4 | Calm and progressive; nothing material. |
| Grove | 3/4 | Tidier after D-250; the painting is the focal point. |
| First-run flow | 3/4 | Clear; one primary action per step. |

## Proposals with pictures (only where it pays off)
1. **Today** (`today-before-after.png`): merge the progress card and week strip into one compact card; greeting uses the saved name; five habits fit above the fold instead of three and a half. Nielsen #8 (aesthetic and minimalist design).
2. **Habits** (`habits-before-after.png`): one grouped list with a chevron per row; Grove and search move to the header; the per-card menu moves to Habit Detail. Roughly twice as many habits per screen. Nielsen #8, #6.
3. **Journal** (`journal-before-after.png`): calendar shown as a week strip with "Show month"; entries appear on the first screen with their mood. The month view stays one tap away, so the owner's "calendar out in the open" intent is kept for the current week. Needs owner approval because it changes D-250.

## Smaller fixes without mockups
- Insights Stats: hide tiles that are 0 / 0; merge "Amounts logged" and "Check-ins" into one sentence.
- Day Detail: show one status line per habit.
- Settings: keep the chips and drop the duplicate sheet entry for week start.

Not decided: the Habits per-card menu removal and the Journal week strip are behaviour changes and wait for the owner's Accept / Modify / Defer.
