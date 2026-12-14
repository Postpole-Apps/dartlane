# Dartlane backlog: next 6 build issues (next-6b)

Six self-contained, ready-to-build issues. Each is sized for one issue, one branch `issue-<number>-<short-name>`, one PR to `main` from up-to-date `main`.

**Basis:** `main` at commit 0aeefb7 (engine, levels/progress/backup, game screen, hints, intro tips, haptics setting, crash-safe load/save and app-start scope), plus `docs/backlog/next-6a.md`, `README.md` and `CLAUDE.md`.

**Not duplicated (open or merged):**
- Open: #8 (ads, consent, Remove ads), #9 (real Pro screen, board themes, Expert track), #10 (automatic Pro prompts), #23 (clean-clear marks and replay).
- Merged: hints, intro tips and How to play, the haptics switch, game load/save crash-safety, crash-safe app-start scope, in-app review, in-app update.
- Not planned here: anything the open issues above already own, including the Pro screen copy and the Levels tile content descriptions.

**Mix:** missing spec feature (sound), player data control, crash-safety, unit and Compose test coverage, accessibility, store readiness.

**Overlap checks before starting any item:**
- Item 1 and #8 both touch `SettingsScreen.kt` and `strings.xml`. Item 2 does too. Start from the latest `main` and keep each diff to its own rows.
- Item 5 must not edit `LevelTile` semantics, because #23 owns them.
- Item 4 must not add a `ProScreenTest`, because #9 owns it.

---

## 1. Sound effects with a Sound switch

**Problem.** The game has haptics (with a switch) but no sound, so exits and bumps feel flat. Players on public transport or with sensory preferences also need a way to keep the game silent.

**Exact behaviour.**
- Settings → Game gets a "Sound" switch (default on), stored as a new preference key in the existing settings DataStore through `SettingsRepository`. No Room.
- Two short effects, exit and bump, play through `SoundPool` with `USAGE_GAME`. They follow the media volume, request no audio focus (music keeps playing), and are skipped while the ringer is in silent or vibrate mode.
- Assets: only self-made or clearly licensed sounds, each recorded as one line in a new `docs/ASSETS.md` (name, source, licence). If no clean licence is available, synthesise the tones with `AudioTrack`.
- `SoundPool` is created when the game screen starts and released in `onStop`/`DisposableEffect`.
- No network, no new permission, no new analytics event.

**Acceptance criteria.**
- The switch persists across restarts and takes effect in the game immediately.
- With Sound off, silent ringer, or reduced-motion on, behaviour matches the rules above (reduced motion changes nothing about sound).
- `SoundPool` is released on stop with no leaks.
- `./gradlew assembleDebug testDebugUnitTest lint` is green; the result summary is in the PR body.

**Tests.**
- Unit: `SettingsDefaultsTest` extended for the Sound default and setter.
- Unit: pure function `soundFor(outcome, soundEnabled, ringerSilent)` for every combination.
- Unit: a fake sound player is released exactly once on stop.
- Compose: the Settings switch toggles and shows its state.

**Do-not-touch.**
- No versionCode/versionName changes, no `.github/workflows` edits, no secrets or `google-services.json`.
- The progress DataStore, backup file format, Room schema, billing, manifest permissions.
- One PR from up-to-date `main`, body contains "Closes #N", no stacking.

---

## 2. "Erase progress on this device" in Settings

**Problem.** Players can back up and restore progress but cannot start over or remove their data without clearing app storage in system settings. A clear, safe erase control is expected for a game that stores everything locally, and it supports the "Your data is stored on your device." message.

**Exact behaviour.**
- Settings → Progress gets an "Erase progress" row with a supporting line "Removes cleared levels and the saved game from this device".
- Tapping opens a confirmation dialog (title, message naming what is removed, Cancel, and a destructive "Erase" button). The default focus is Cancel.
- On confirm, delete all `level_result` rows, the saved game, and the hint-allowance state. Keep settings (theme, haptics, sound) and the Pro entitlement cache.
- After erasing, show a snackbar ("Progress erased.") and the Levels screen shows level 1 as the current level.
- If erasing fails, record a non-fatal through `analytics.recordNonFatal(e)`, show an error snackbar, and change nothing the user can see. Rethrow `CancellationException`.
- Never offered mid-game. The row lives only in Settings.
- Does not touch Play purchases. Add a short line in the dialog: "Purchases are not affected."

**Acceptance criteria.**
- Cancel and back dismiss without changes.
- Confirm clears results, saved game and hint allowance; the Levels screen and Continue card update without a restart.
- Backup export after erase produces an empty-progress file that restores cleanly.
- `./gradlew assembleDebug testDebugUnitTest lint` is green; summary in the PR body.

**Tests.**
- Unit: a `ProgressRepository.eraseAll()` (or equivalent) on the existing in-memory test environment clears results, saved game and hint state, and leaves settings alone.
- Unit: `SettingsViewModel` emits success and failure events; a throwing fake records a non-fatal; cancellation is rethrown.
- Compose: the dialog shows, Cancel keeps data, Erase calls the view model.
- Unit: export then import after erase round-trips.

**Do-not-touch.**
- No versionCode/versionName changes, no `.github/workflows` edits, no secrets.
- Room schema (no migration), backup file format, billing code and entitlement cache.
- `ProgressRepository.recordClear` logic.
- One PR from up-to-date `main`, body contains "Closes #N", no stacking.

---

## 3. Crash-safety audit: Levels, Settings, Pro and billing paths

**Problem.** Game load/save and the app-start scope are now crash-safe, and Settings import/export already catch failures. The other screens and the billing plumbing have not been audited the same way. A failed DataStore read in a `stateIn`/`collect`, a billing connection error, or a throwing review/update call must never crash the app or leave a screen in a permanent loading state.

**Exact behaviour.**
- Audit these paths for uncaught exceptions: `LevelsViewModel` (progress and results flows), `MainViewModel`, `ProViewModel`, `BillingRepository`/`PlayBillingGateway` (connect, query, launch, restore), `InAppUpdate`, `ReviewPolicy`, `SettingsRepository` reads.
- For each unguarded path: catch non-cancellation exceptions, call `analytics.recordNonFatal(e)`, and degrade gracefully. Examples: the Levels screen falls back to level 1 with no cleared levels and a retry; the Pro screen shows the existing "Pro isn't available right now" text; a failed entitlement refresh keeps the cached value.
- `CancellationException` is always rethrown.
- No behaviour change on the success path. No new screens beyond a retry action on Levels if needed.
- List every guarded site in the PR body (file, what failed, what the user sees).

**Acceptance criteria.**
- A throwing `GameProgress`/results flow no longer crashes the Levels screen; it never stays on "Loading levels…" forever.
- A failing billing gateway leaves the cached Pro state intact and the app usable.
- `./gradlew assembleDebug testDebugUnitTest lint` is green; summary in the PR body.

**Tests.**
- Unit: throwing fakes for each guarded site assert the fallback state and that a non-fatal was recorded.
- Unit: cancellation propagates in at least the Levels and billing cases.
- Compose: Levels error/retry state renders.

**Do-not-touch.**
- No versionCode/versionName changes, no `.github/workflows` edits, no secrets.
- Billing product ids, purchase flow semantics and entitlement caching rules (guard only, no logic changes).
- Room schema, backup format, engine code, game load/save (already done).
- One PR from up-to-date `main`, body contains "Closes #N", no stacking.

---

## 4. Test coverage: view models and screens that have none

**Problem.** The engine, data layer and game screen are well covered, but there are no dedicated tests for `LevelsViewModel`, `SettingsViewModel`, `MainViewModel`, the Settings screen, or navigation back-stack behaviour. Upcoming issues (#8, #9, #10, #23) all change these files, so regression tests are needed first.

**Exact behaviour.** Tests only; no production code changes except tiny seams (for example an `internal` constructor parameter) if a class cannot be faked otherwise. Each seam is listed in the PR body.
- `LevelsViewModelTest`: current level, cleared set and saved-game level from fake progress; updates when results change; `onLevelSelected` behaviour.
- `SettingsViewModelTest`: defaults, theme, dynamic colour and haptics setters, export/import events, restore events (success and failure).
- `MainViewModelTest`: whatever state it exposes at start, including a failing store.
- `SettingsScreenTest` (Robolectric Compose): rows present, theme dialog selects and dismisses, How to play dialog, import confirmation dialog, Pro row shows "Pro active" vs "Upgrade to Pro".
- `NavShellTest` extended: Levels → Game → back returns to Levels; Levels → Settings → Pro → back order.
- Fakes are thread-safe, time is injected, and no test calls `System.currentTimeMillis()`.

**Acceptance criteria.**
- The new tests exist, pass, and fail when the behaviour they cover is broken (state one mutation you tried in the PR body).
- No assertion is weakened or deleted in existing tests.
- `./gradlew assembleDebug testDebugUnitTest lint` is green; summary in the PR body.

**Tests.** This item is the tests; list each new test class with what it proves in the PR body.

**Do-not-touch.**
- No versionCode/versionName changes, no `.github/workflows` edits, no secrets.
- Do not add `ProScreenTest` (owned by #9) or Levels tile content-description tests (owned by #23).
- No behaviour changes in production code, no lint suppressions or baselines.
- One PR from up-to-date `main`, body contains "Closes #N", no stacking.

---

## 5. Accessibility pass: font scale, headings, and screen-reader announcements

**Problem.** The game exposes dart descriptions and hint announcements, and reduced motion is respected. Several things are untested or missing: layout at 200% font scale on the main screens, heading semantics for section titles, and a spoken status when the level state changes (darts left, blocked, cleared).

**Exact behaviour.**
- Mark section headers (Settings sections, chapter headers, the cleared-card title) with `heading()` semantics. Do not change tile semantics (owned by #23).
- Game screen: the darts-left counter is a polite live region, so TalkBack announces progress after each exit; the "blocked" result is announced once per bump (existing `a11y_bump` string).
- At fontScale 2.0, no text is clipped or overlapping on Levels, Game (top bar, buttons, cleared card) and Settings. Fix with `sp` sizes, `maxLines` with ellipsis where truncation is safe, scrolling where content can grow, and `heightIn(min = …)` instead of fixed heights.
- Every interactive element is at least 48 dp. Audit the game buttons, Settings rows and dialogs. Fix any smaller ones.
- Extend the contrast check to every text and background pair added by this item, in light and dark.

**Acceptance criteria.**
- The listed screens render without clipped text at fontScale 2.0 (tests below).
- Headings are exposed; the counter live region announces changes.
- `./gradlew assembleDebug testDebugUnitTest lint` is green; summary in the PR body, with contrast ratios for anything new.

**Tests.**
- Compose (Robolectric, fontScale 2.0): Levels, Settings and cleared card show their key text and buttons are displayed and not clipped.
- Compose: heading semantics exist on the Settings section headers and the chapter header.
- Compose: touch-target size assertions (`assertHeightIsAtLeast(48.dp)`) on the game buttons and Settings switches rows.
- `ThemeContrastTest` extended for any new pairs.

**Do-not-touch.**
- No versionCode/versionName changes, no `.github/workflows` edits, no secrets.
- `LevelTile` semantics and Levels content descriptions (#23), Pro screen layout (#9), ad slots (#8).
- Engine code, board drawing geometry, animation timing.
- One PR from up-to-date `main`, body contains "Closes #N", no stacking.

---

## 6. Store readiness: listing text, data-safety notes and screenshot plan (docs only)

**Problem.** Play Console needs a listing, a Data safety form and screenshots, and none of that is prepared. Getting the data-safety answers wrong (or contradicting the app's own copy) can get the app rejected, and the app uses analytics, Crashlytics and the advertising ID.

**Exact behaviour.** Add `docs/store/` with three Markdown files, and change nothing else.
- `listing.md`: app name (from `@string/app_name`), short description (≤ 80 characters), full description (≤ 4000 characters), keywords/tags, category, content rating notes (13+), and contact email taken from `@string/support_email` in `app_config.xml`. Copy rules: describe darts, never use the words "Arrows", "Puzzle Escape" or "Arrowscape", never say or imply the app works without internet, no price or currency, and the only data message is "Your data is stored on your device."
- `data-safety.md`: draft answers for the Play Data safety form, derived from the code and manifest as they are on `main`: Firebase Analytics (GA4) usage data, Crashlytics crash logs and diagnostics, advertising ID collected (AD_ID stays on), purchases handled by Google Play, no accounts, no backend, data encrypted in transit by the SDKs, how a user can request deletion (the erase control from backlog item 2, once shipped; until then say "clear app storage"). Mark every answer that depends on issues #8 (ads SDKs, consent) as "update when #8 ships" rather than guessing.
- `screenshots.md`: the exact list of 8 screenshots (Levels, a mid-level board, a blocked bump, the cleared card, dark mode, Settings, Pro screen after #9, font-scale-large example), with device size, light/dark, which level to open, and a short caption for each. No screenshots are committed.
- Cross-check each claim against the code and note the file that proves it.

**Acceptance criteria.**
- All three files exist, are consistent with each other and with `README.md` and `CLAUDE.md`.
- `CopyRulesTest` keeps passing (it scans resources; the docs must follow the same wording rules by hand).
- `./gradlew assembleDebug testDebugUnitTest lint` is green; summary in the PR body.

**Tests.** None (docs only).

**Do-not-touch.**
- No versionCode/versionName changes, no `.github/workflows` edits, no secrets, no code or resources.
- Do not state a price, rating, install count or any claim the code does not support.
- One PR from up-to-date `main`, body contains "Closes #N", no stacking.
