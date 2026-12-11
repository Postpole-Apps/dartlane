# Dartlane backlog: next 6 build issues (next-6a)

Ordered by expected impact on installs, retention and Pro conversion. Each spec is sized for one issue, one branch `issue-<number>`, one PR to `main`.

**Basis:** code on `main` at commit 72de387 and merged work (bootstrap, engine, levels/progress/backup, game screen). Open GitHub issues could not be listed when this doc was written, so check the open-issue list for overlap before starting any item.

**Already shipped (skipped):** engine/solver/generator, 3 intro levels, Levels screen with chapters and Continue, autosave/resume, JSON backup, game screen (undo, restart, cleared card, haptics, TalkBack descriptions), in-app review policy, in-app update, Pro screen and billing plumbing, analytics events.

**Gaps found in code:**
- `DefaultLevelFlowHooks` is a no-op.
- Pro screen still shows placeholder text (`pro_feature_1..3`).
- `hints` is saved and recorded, but no hint feature exists.
- No first-run guidance.
- `GameViewModel.load()` and `saveNow()` have no error handling.

**Flags:** none of the six touches Room migrations, the backup format, billing logic or security. Item 1 only *reads* the existing Pro entitlement (`ProViewModel.isPro`).

Every spec's acceptance criteria include the repo check: `./gradlew assembleDebug testDebugUnitTest lint` is green, and its result summary goes in the PR body. Standing rules for every item: no versionCode/versionName changes, no `.github/workflows` edits, no secrets, no new paid services, copy never claims the app works without internet, and the only data message is "Your data is stored on your device."

---

## 1. Hint button (free allowance, unlimited with Pro)

**Problem.** Players who get stuck on a hard level have no help and leave. `hints` is already stored in the saved game and in `LevelResult`, but nothing increments it. Hints are the natural, non-intrusive reason to buy Pro.

**Exact behaviour.**
- The game screen gets a Hint button next to Undo and Restart.
- Tapping it highlights, for about 1.5 s, one dart that can currently exit (not blocked). The choice is deterministic: the lowest id of the exit-able darts that keeps the level solvable, via the existing `Solver`. The highlight uses the existing `Color.kt` palette, plus a TalkBack announcement ("Hint: dart at row R, column C").
- Each use increments `hints` and saves like any other change. Hints do not count as taps.
- Free players get 3 hints per level; the counter is the saved `hints`, so it survives resume. After 3, the button opens the Pro screen via `ProGate`/`onUpgrade` instead of giving a hint. Pro players are unlimited.
- Log a new analytics event `hint_used` with `level_band` only. No raw level number.
- Disabled when the level is cleared or no dart can exit.

**Acceptance criteria.**
- Hint button visible and working on every level; limit and Pro bypass as above.
- Resuming a saved game keeps the used-hint count.
- `./gradlew assembleDebug testDebugUnitTest lint` passes; result summary pasted in the PR.

**Tests.**
- Unit: `GameViewModelTest` covers a hint picks a solvable exit, increments `hints`, leaves `taps` unchanged, and is refused after 3 for non-Pro but allowed for Pro.
- Unit: autosave round trip keeps `hints`.
- A Robolectric/Compose test in `GameScreenTest` for the button state.

**Do-not-touch.**
- Billing code (`billing/*`), Room schema, `SavedGameCodec` format, `BackupRepository`.
- Engine rules (`Rules.kt`); add a read-only helper outside the engine if needed.
- `DefaultLevelFlowHooks`; do not add ads.

---

## 2. Real Pro offer: copy, value list and gentle entry points

**Problem.** The Pro screen shows "Feature one (placeholder)" strings, and the only entry point is Settings. Nothing explains what Pro gives, so conversion will be near zero even once hints exist.

**Exact behaviour.**
- Replace `pro_feature_1..3` with real, short benefit lines matching what ships (unlimited hints from item 1, plus items only if they exist). Remove the "placeholder" wording and the code comment.
- Add one non-blocking entry point: on the cleared card, for non-Pro players on levels that are a multiple of 25 (first clear only), show a small secondary "Go Pro" text button below Next level. It never delays Next level and never appears in the first 10 levels.
- Log existing `PRO_SCREEN_VIEW` through the normal path, plus a new `pro_entry_tap` event with param `source` = `settings` | `hint_limit` | `cleared_card`.
- Price stays dynamic from Play (existing `NoHardcodedPriceTest` must keep passing).

**Acceptance criteria.**
- No "placeholder" text remains in `strings.xml`.
- Cleared-card entry shows only under the stated conditions and navigates to the Pro screen.
- `./gradlew assembleDebug testDebugUnitTest lint` passes; summary in the PR.

**Tests.**
- Unit: pure function `shouldOfferPro(level, isPro, firstClear)` boundaries (9, 10, 25, 26, 50; Pro true).
- `CopyRulesTest` and `NoHardcodedPriceTest` still pass; add a test that no string resource contains "placeholder".

**Do-not-touch.**
- `BillingRepository`, `PlayBillingGateway`, product ids, entitlement caching.
- Pricing text, which must come from Play.

---

## 3. Crash-safety: game load/save failures must not crash or hang

**Problem.** In `GameViewModel`, `load()` runs inside `viewModelScope.launch` with no `try/catch`. If `progress.loadSavedGame` or `levels.board(level)` throws (DataStore IO error, corrupt state), the app crashes or the screen stays on a blank loading state forever. `saveNow()` also lets a failed `saveGame` propagate. `finish()` already guards `recordClear`; load and save do not.

**Exact behaviour.**
- Wrap `load()`: on a non-cancellation exception from `loadSavedGame`, call `analytics.recordNonFatal(e)` and fall back to a fresh `GameState.start(levels.board(level))`. If building the board itself fails, show a simple error state with a Back/Levels button (new string) instead of a blank screen.
- Wrap `saveNow()` and the `onStop` save: on failure, record a non-fatal, keep `dirty = true` so the next save retries, and never crash.
- `CancellationException` is always rethrown.
- No behaviour change on the success path.

**Acceptance criteria.**
- A throwing `GameProgress` fake no longer crashes the view model; the level is playable from a fresh board.
- A throwing `LevelRepository` yields the error state, not an infinite spinner.
- `./gradlew assembleDebug testDebugUnitTest lint` passes; summary in the PR.

**Tests.**
- Unit in `GameViewModelTest`/`GameAutosaveTest` with throwing fakes: load fallback, non-fatal recorded, save retry after failure, cancellation not swallowed.
- Compose test in `GameScreenTest` for the error state.

**Do-not-touch.**
- `ProgressRepository`/`ProgressStore` semantics, `SavedGameCodec` format, Room schema, `BackupRepository`.
- Engine code.

---

## 4. First-run guidance on levels 1-3

**Problem.** New players land on level 1 with no explanation of "tap a dart to slide it out; blocked darts bump". The intro levels exist but nothing tells the player what to do, which risks day-0 drop-off.

**Exact behaviour.**
- On levels 1-3 only, show a one-line hint above the board while the level is not cleared. Level 1: "Tap a dart to slide it off the board." Level 2: "A dart can't leave if another one is in its way. Clear the blocker first." Level 3: "Plan the order. Undo is free."
- The hint disappears for the rest of that level after the player's first successful exit on level 1, and after the first tap on levels 2-3.
- Hints on levels 1-3 never show again once that level is cleared (derived from existing progress, so no new storage, no Room or DataStore keys).
- Text is a string resource. It is also exposed to TalkBack as a polite live region.
- Log a new event `tutorial_complete` once, when level 3 is first cleared (`level_band` = `1_10`).

**Acceptance criteria.**
- Hint text shows on levels 1-3 until dismissed or cleared, never on level 4+.
- A replay of an already-cleared intro level shows no hint.
- `./gradlew assembleDebug testDebugUnitTest lint` passes; summary in the PR.

**Tests.**
- Unit: pure function `tutorialHint(level, cleared, taps)` for all branches.
- Compose test in `GameScreenTest`: hint visible on level 1 at 0 taps, gone after the first exit.
- `CopyRulesTest` still passes (no offline wording).

**Do-not-touch.**
- `IntroLevels` codes, `GOLDEN_V1`, generator, and any golden or determinism tests.
- DataStore keys and Room schema, backup format.

---

## 5. Clean-clear marks on the Levels grid and cleared card

**Problem.** Replay is the main retention loop for a puzzle game, but the Levels grid only shows cleared or not. `LevelResult` already stores `bumps`, yet players can't see which levels they cleared perfectly or have a reason to go back.

**Exact behaviour.**
- A level tile shows a small "clean" marker (extra icon beside the cleared tick, using existing theme colours) when its best result has `bumps == 0`.
- Each chapter header gains a clean count: "12 cleared · 7 clean", pluralised via a string resource.
- The cleared card shows "Clean clear: no bumps" (existing string) and, when the level was cleared with bumps, a new line "Replay for a clean clear" with a button that restarts the level. Replay uses the existing results-merge rule, so a better run replaces the old one and a worse one never does.
- Tile content descriptions for TalkBack include "clean".
- No new storage; read from the existing `results` flow.

**Acceptance criteria.**
- Clean marker and chapter clean count are correct for cleared-clean, cleared-with-bumps and uncleared levels.
- `./gradlew assembleDebug testDebugUnitTest lint` passes; summary in the PR.

**Tests.**
- Unit in `LevelsScreenTest`/view model: tile state mapping and chapter clean counts (0, some, all).
- Unit: a worse replay does not remove the clean marker (uses existing `ProgressRepositoryTest` patterns).
- Compose test for the content description.

**Do-not-touch.**
- `LevelResult` entity and Room schema (no migration), `BackupRepository` format, `ProgressRepository.recordClear` logic.

---

## 6. Polish: sound and haptics settings

**Problem.** Haptics fire on every tap with no way to turn them off, and the game has no sound. Players on public transport or with sensory preferences have no control, and the feedback feels flat without audio. Both are common one-star-review causes.

**Exact behaviour.**
- Settings gets a "Feedback" section with two switches: Haptics (default on) and Sound (default on). Both are stored in `SettingsRepository` as new DataStore preference keys (DataStore only; no Room).
- `GameScreen` skips `performExitHaptic`/`performBumpHaptic` when Haptics is off.
- Add two short, royalty-free-or-self-made sounds (exit, bump) played with `SoundPool`, respecting the system media volume, released in `onStop`/`DisposableEffect`, and skipped when Sound is off or the ringer is in silent mode. Only bundle assets whose licence is recorded in a new `docs/ASSETS.md` line; if no clean licence is available, generate the tones with `AudioTrack` instead. No network.
- No audio focus is requested, so music keeps playing.
- Log nothing new.

**Acceptance criteria.**
- Both switches persist across restarts and take effect immediately in the game.
- Sound plays only when enabled; `SoundPool` is released, with no leaks.
- `./gradlew assembleDebug testDebugUnitTest lint` passes; summary in the PR.

**Tests.**
- Unit: `SettingsDefaultsTest` extended for the two new defaults and setters.
- Unit: pure function deciding feedback (`feedbackFor(outcome, settings)`) for all combinations.
- Compose test in `SettingsScreen` for the switches.

**Do-not-touch.**
- The `progress` DataStore and the backup file format; the new keys go in the settings DataStore only.
- Room schema, billing, analytics event names, `AndroidManifest` permissions (none needed).
