# Dartlane backlog: next 6 build issues (next-6)

Six self-contained, ready-to-build specs. Each is sized for one issue, one branch `issue-<number>`, one PR to `main` from up-to-date `main`.

**Basis:** `main` at commit 9e2918d, `README.md`, `CLAUDE.md`, and the earlier backlog docs `next-6a.md` and `next-6b.md`.

**Already shipped on main (skipped):** engine, solver and generator; Levels screen with chapters, clean-clear marks and Continue; autosave and resume; JSON backup; hints with a daily allowance; intro tips and How to play; Haptics and Sound switches; crash-safe game load/save and app-start scope; ads, consent and Remove ads; Pro screen, board themes and the Expert track; automatic Pro prompts; in-app review and in-app update.

**Not duplicated (open):** #33 Erase progress, #34 crash-safety audit of Levels/Settings/Pro/billing, #35 view-model and screen test coverage, #36 accessibility pass, #37 store readiness docs. Nothing below edits what those own (see each item's Do-not-touch).

**Mix:** missing V1 feature (stats), navigation for a 9,999-level catalogue, a Pro trigger, release-build crash-safety, layout/state robustness tests, and backup hardening.

**Standing rules for every item:** no versionCode/versionName changes, no `.github/workflows` edits, no secrets or `google-services.json`, no new paid services, copy never says the app works without internet, and the only data message is "Your data is stored on your device." One PR from up-to-date `main`, body contains "Closes #N", no stacking. Every item's acceptance criteria include `./gradlew assembleDebug testDebugUnitTest lint` green, with the result summary pasted in the PR body.

**Overlap checks before starting:** items 1 and 2 touch `strings.xml` and the Levels or Settings screens, as do #33, #34 and #36. Start from the latest `main` and keep each diff to its own rows.

---

## 1. "Your stats" screen (local, read-only)

**Problem.** Players who replay for clean clears have no overview of how far they have come, and a puzzle game keeps people longer when progress is visible. The data already exists in `level_result` (`bestTaps`, `bestBumps`, `hintsUsed`, `firstClearedAt`) but is only shown per level.

**Exact behaviour.**
- Settings → Progress gets a "Your stats" row that opens a new `stats` route (single activity, same nav graph).
- The screen shows, for the Main track: levels cleared, clean clears, total bumps across best runs, and the first-clear date of level 1 formatted for the device locale. If Pro is active and the Expert track has results, show the same numbers for Expert in a second section. Both values come from the existing `ProgressRepository.resultsFor(track)` flows. No new storage, no Room or DataStore keys.
- With no results, show one friendly empty line (new string) instead of zeros.
- Numbers use plurals resources. Section titles are headings for TalkBack.
- Log the existing `screen_view` path only; no new event and no raw level numbers.
- If the flow fails, show the same empty state and call `analytics.recordNonFatal(e)`. Rethrow `CancellationException`.

**Acceptance criteria.**
- The row opens the screen and Back returns to Settings.
- Counts match the stored results for cleared-clean, cleared-with-bumps and uncleared levels.
- Expert numbers appear only when there are Expert results and Pro is active.
- `./gradlew assembleDebug testDebugUnitTest lint` passes; summary in the PR body.

**Tests.**
- Unit: a pure function `statsFor(results)` for 0, 1 and many results, with and without clean clears.
- Unit: `StatsViewModel` with a fake progress source, including a throwing source (empty state plus non-fatal) and cancellation rethrown.
- Compose (Robolectric): empty state and a populated state render their text.
- `CopyRulesTest` keeps passing.

**Do-not-touch.**
- `LevelResult` entity, Room schema (no migration), `BackupRepository` format, `ProgressRepository.recordClear`.
- The Erase progress row and dialog (#33) and the Settings accessibility work (#36); add only your own row.
- Billing code, ads code.

---

## 2. Jump to a chapter on the Levels screen

**Problem.** The catalogue has 200 chapters of 50 levels (`LevelCatalog`, `MAX_LEVEL` 9,999). `LevelsScreen` opens scrolled to the current level and lists every chapter before it, so a player at chapter 80 who wants to replay a level from chapter 3 must scroll about 80 headers. Replay is the retention loop (clean clears), so reaching old levels must be quick.

**Exact behaviour.**
- A small "Chapters" action in the Levels top bar opens a bottom sheet listing chapters `1..chapterOf(currentLevel)`, each row showing "Chapter N" and "x of 50 cleared" (reuse the `chapter_cleared` plural).
- Tapping a row closes the sheet and scrolls the grid to that chapter's header with `gridState.scrollToItem`; no level is started by the jump.
- A "Current level" row at the top scrolls back to the current tile (the same offset logic that runs on open).
- The sheet is lazy (`LazyColumn`), so 200 rows cost nothing. Chapter rows beyond the current chapter are never listed.
- The same action appears on the Expert levels screen only if it uses the same grid; otherwise leave Expert unchanged and say so in the PR body.
- No analytics events. Strings in `strings.xml`; the sheet title is a heading.

**Acceptance criteria.**
- From a state with the current level in chapter 40, tapping Chapter 3 brings that header into view, and "Current level" brings the current tile back.
- The sheet never lists a locked chapter.
- `./gradlew assembleDebug testDebugUnitTest lint` passes; summary in the PR body.

**Tests.**
- Unit: a pure function `chapterRows(currentLevel, cleared)` (chapter 1 only, mid catalogue, the last chapter, cleared counts 0 and 50) and a pure `gridIndexOfChapter(chapter)` that matches the existing index arithmetic in `LevelsScreen`.
- Compose (Robolectric): the action opens the sheet; selecting a row dismisses it.

**Do-not-touch.**
- `LevelTile` semantics and Levels content descriptions, clean-mark logic, the Continue card, the Pro card.
- `LevelCatalog` constants, Room schema, billing.
- The Levels crash-safety guards (#34) and Levels accessibility changes (#36). Keep your diff to the top bar and the new sheet.

---

## 3. Release-build safety: R8 rules and a minified smoke test

**Problem.** Release builds run with `isMinifyEnabled = true`, but CI only runs the debug build, so an R8 break would first show up on a player's device. `app/proguard-rules.pro` also contains a stale rule, `-keep class com.postpole.dartlane.data.Item { *; }`, for a class that no longer exists, which hides real gaps.

**Exact behaviour.**
- Run `./gradlew assembleRelease` locally (unsigned is fine) and record the result. Fix any R8 error or warning that blocks the build by adding the narrowest `-keep` or `-dontwarn` rule, each with a one-line comment saying which library needs it.
- Delete the stale `data.Item` rule. Keep the existing line-number and `-dontwarn` rules.
- Check what is read by reflection or by name in the release build and add keep rules only where needed: Room entities and DAOs, Hilt-generated classes, the Play Billing and UMP libraries, Firebase Analytics and Crashlytics, and the `SavedGameCodec`/backup JSON field names if they use reflection. If a library already ships consumer rules, add nothing.
- Add a JVM test `ProguardRulesTest` that reads `app/proguard-rules.pro` and fails if a `-keep class <name>` rule names a class that is not found under `app/src/main`, so stale rules cannot return.
- Do not turn minification off and do not add `-dontobfuscate` or `-dontoptimize`.
- In the PR body, list each rule added or removed and why.

**Acceptance criteria.**
- `./gradlew assembleRelease` succeeds without signing secrets. State its result in the PR body.
- `ProguardRulesTest` passes and fails if the stale rule is put back.
- `./gradlew assembleDebug testDebugUnitTest lint` passes; summary in the PR body.

**Tests.**
- Unit: `ProguardRulesTest` as above.
- Existing `MigrationTest`, `BackupRepositoryTest` and `SavedGameTest` keep passing unchanged.

**Do-not-touch.**
- `versionCode`/`versionName`, signing configuration, `.github/workflows`, `ci-templates/*`.
- The manifest AD_ID permission (never add `tools:node="remove"`), `google-services.json` handling.
- Any app code. Rules, the new test and docs only.

---

## 4. Free Expert sample as the Pro trigger

**Problem.** Expert is the strongest reason to buy Pro, but a non-Pro player can only see a locked card (`cd_expert_locked`, "Part of Pro"). Nobody pays for something they have never played. The automatic Pro prompts (#10) show copy and board colours; none lets the player taste Expert.

**Exact behaviour.**
- A non-Pro player can play Expert levels 1-3 for free. Level 4 onwards, and the rest of the track, stay Pro. A Pro player is unchanged.
- The Expert card on Levels, for non-Pro, opens the Expert track limited to the 3 sample levels. Below them one locked row says "More Expert boards are part of Pro" with an "Upgrade to Pro" button that opens the Pro screen through the existing `ProGate`.
- The limit is one constant, `EXPERT_FREE_LEVELS = 3`, used by one pure function `expertPlayable(level, isPro)`. Read the entitlement only through the existing `billing.isPro`; do not change billing code.
- `AppNavHost` currently leaves every Expert route when `isPro == false`. Change it so that it only leaves when the route is a level above `EXPERT_FREE_LEVELS`, and keep the existing behaviour for `isPro == null` (unknown). If Pro is lost mid-way, stored Expert results are never deleted.
- Clearing the third sample level shows a normal cleared card; its Next level button opens the Pro screen instead of level 4 (for non-Pro only).
- Log one new event `expert_sample_cleared` with `level_band` only, once per sample level when first cleared.

**Acceptance criteria.**
- Non-Pro: Expert levels 1-3 playable, 4+ unreachable from the UI and from a restored back stack. Pro: no change.
- Losing Pro keeps Expert data and re-locks only levels above 3.
- `./gradlew assembleDebug testDebugUnitTest lint` passes; summary in the PR body.

**Tests.**
- Unit: `expertPlayable` for levels 1, 3, 4, with `isPro` true, false and unknown.
- Update `ExpertRelockTest` deliberately for the new rule, keeping the Pro-lost and unknown-state cases. State each changed assertion in the PR body.
- Unit: the event is logged once per sample level, with no raw level number.
- `NoHardcodedPriceTest` and `CopyRulesTest` keep passing.

**Do-not-touch.**
- `BillingRepository`, `PlayBillingGateway`, product ids, entitlement caching, price text (always from Play).
- The Pro prompt policy and store (#10) and the Pro screen copy.
- Expert generation (`LevelGenerator`, goldens) and Room schema.

---

## 5. Rotation, process death and large-screen robustness

**Problem.** Players rotate phones, switch apps mid-level, and use tablets and foldables. The game saves on stop, but nothing proves the board keeps its state through a configuration change, a process kill and a resize, and `BoardSizing` is only tested for portrait phones. A lost board mid-level or a clipped board would be an instant uninstall.

**Exact behaviour.** Tests first; change production code only where a test finds a real fault, and list each fix in the PR body.
- Rotation: a Robolectric Compose test recreates the activity during a level with taps, bumps and an undo, and asserts the same board, tap/bump/hint counts and undo stack afterwards.
- Process death: with a fake `GameProgress`, build a `GameViewModel`, play moves, trigger the stop-time save, build a fresh view model against the same fake, and assert the resumed state equals the saved one (including after a failed save followed by a successful one).
- Sizes: extend `BoardSizingTest` for landscape phone, 600dp tablet, a 1.5 aspect foldable, and a 2.0 font scale, and assert the board fits inside the available area, stays square and keeps cells at least the minimum tap size where the screen allows.
- If the board cannot fit at the minimum tap size, the board scrolls or scales (whichever `BoardSizing` already does); do not change the rule, only prove it.
- Check `MainActivity` handles `configChanges` or recreation consistently (no double-collecting, no repeated `level_start` event after rotation). Fix and test if it does.

**Acceptance criteria.**
- The new tests exist, pass, and fail if the state is not restored (state one mutation you tried).
- No `level_start` is logged again after a rotation of the same level.
- `./gradlew assembleDebug testDebugUnitTest lint` passes; summary in the PR body.

**Tests.** This item is the tests: `GameRotationTest`, `GameProcessDeathTest`, an extended `BoardSizingTest`, and a one-line event-count assertion in `GameEventsTest`.

**Do-not-touch.**
- `SavedGameCodec` format, Room schema, `BackupRepository`, engine rules.
- Animation timing, board drawing geometry, and no lint suppressions or baselines.
- Existing assertions in the touched test files may not be weakened or deleted.

---

## 6. Backup import hardening: hostile and oversized files

**Problem.** Restore reads a user-chosen file. `BackupRepository.parse` already rejects out-of-range levels and negative counts, but nothing proves it survives truncated JSON, wrong types, a huge file, duplicate levels, a saved-game string that does not decode, or a file from a newer version, and a crash on a bad file is both a crash-safety and a trust problem.

**Exact behaviour.** Tests first; fix `BackupRepository` only where a test shows a crash or a partial write.
- Add a table-driven `BackupHardeningTest` that feeds `importJson`/`parse`: empty input, whitespace, a truncated object, `null`, an array instead of an object, a string where a number is expected, a level of 0, 10,000 and `Int.MAX_VALUE`, negative taps, bumps and hints, duplicate levels (the better run wins, using the existing merge rule), an unknown extra field (ignored), a `format` other than the current `BackupRepository.FORMAT` (1) or a wrong `app` value (rejected with `InvalidBackupException`), a saved-game string that is invalid for `SavedGameCodec` (the whole import is rejected and nothing is written), and invalid UTF-8.
- Add an input size cap (reject files over a sane limit, for example 5 MB) with a named constant. `importJson` currently calls `input.readBytes()`, so replace it with a bounded read that stops at the cap instead of loading the whole stream. The cap must be above the size of a file holding all 9,999 Main-track results (the backup covers `level_result` only; do not add Expert); prove it with a test.
- Import is all-or-nothing: if any row is invalid, no row is written. Assert the database is unchanged after every rejected file.
- Rejected files throw `InvalidBackupException` (never an unchecked parse exception), and the Settings import path shows the existing `backup_import_invalid` message. Do not change that copy.
- `CancellationException` is rethrown.

**Acceptance criteria.**
- Every case in the table either imports exactly what is valid or is rejected with the database untouched.
- An export of a full 9,999-level Main-track result set re-imports under the size cap.
- `./gradlew assembleDebug testDebugUnitTest lint` passes; summary in the PR body.

**Tests.** `BackupHardeningTest` as above, reusing `ProgressTestEnv`; one `SettingsViewModel` case that an oversize file produces the invalid-file event, if the existing import event test setup allows it without adding the view model tests owned by #35.

**Do-not-touch.**
- The backup file format and `FORMAT` (1): no new fields, no renames.
- Room schema, `ProgressRepository.recordClear`, billing, the Erase progress work (#33).
- Settings screen layout, and the Settings view model tests owned by #35.
