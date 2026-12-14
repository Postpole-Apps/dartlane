# Dartlane backlog: next 6 build issues (next-6b)

Each spec is sized for one issue, one branch `issue-<number>`, one PR to `main`. Order is by expected impact; items are independent, so any can be started once the previous PR has merged.

**Basis:** code on `main` at commit 0aeefb7, `docs/backlog/next-6a.md`, and the open issues.

**Not duplicated (open or in flight):**
- #8 (V1-07): ads, consent, Remote Config, Remove ads purchase.
- #9 (V1-08): Pro themes, Expert track, real Pro screen and Pro copy.
- #10 (V1-09): automatic Pro prompts policy.
- #23: clean-clear marks on the Levels grid and cleared card.

**Already shipped (skipped):** engine, solver, generator, intro levels, Levels screen, autosave/resume, JSON backup, game screen, hints (3 free a day), intro tips, How to play, Haptics setting, crash-safe game load/save (#22) and app-start scope (#20), in-app review policy, in-app update, billing plumbing, analytics events.

**Gaps found in code:**
- Haptics can be turned off, but the game has no sound and no sound setting.
- Pro has no practice or endless value beyond what #9 adds (themes and Expert track).
- `BillingRepository`, `InAppUpdate` and the review flow call Google Play APIs without a documented failure contract.
- There are no Compose or unit tests for the Settings screen, the Pro screen/`ProGate`, or the backup import/export UI.
- The board has no tested large-font, touch-target or reduced-motion behaviour beyond per-dart TalkBack descriptions.
- There is no store listing text, screenshot plan or Play data-safety worksheet in the repo.

**Standing rules for every item:** no versionCode/versionName changes, no `.github/workflows` edits, no secrets, no new paid services, copy never claims the app works without internet, and the only data message is "Your data is stored on your device." Every item is built as one PR from up-to-date `main`; never stack PRs. Run Gradle only as `./gradlew assembleDebug testDebugUnitTest lint` from the repo root.

---

## 1. Sound effects with a Sound setting

**Problem.** The game is silent, so a tap feels flat, and haptics are the only feedback. Players also have no way to mute in-game audio if it existed. A small, polite sound layer is a common retention and review factor.

**Exact behaviour.**
- Settings, in the existing Game section next to "Vibration on tap", gets a "Sound" switch (default on), stored in `SettingsRepository` as a new key in the settings DataStore only (no Room, no `progress` DataStore, no backup change).
- Two short sounds: exit (soft slide) and bump (low thud). Generate them in code with `AudioTrack` (short PCM tones, no bundled files, no network, no new permissions) so no third-party licence is needed.
- Play through a small `SoundPlayer` seam injected into `GameScreen`'s caller, released in `DisposableEffect`/`onStop`. Use the media stream, request no audio focus (music keeps playing), and skip playback when the ringer is silent or vibrate.
- A pure function `soundFor(outcome, soundEnabled)` returns `Exit`, `Bump` or `None`; undo, restart and hint make no sound.
- No new analytics events.

**Acceptance criteria.**
- The switch persists across restarts and takes effect immediately in the game.
- No sound when disabled; the player is released with no leaks when leaving the screen.
- `./gradlew assembleDebug testDebugUnitTest lint` is green; the result summary is pasted in the PR.

**Tests.**
- Unit: `SettingsDefaultsTest` extended for the default (on) and the setter.
- Unit: `soundFor` for every outcome and both setting values.
- Unit: fake `SoundPlayer` receives exactly one call per exit and per bump, none on undo, restart or hint.
- Compose test: the Settings switch toggles and shows its state.

**Do-not-touch.**
- versionCode/versionName, `.github/workflows`, secrets.
- Room schema, the `progress` DataStore, `BackupRepository` format, billing, analytics event names, `AndroidManifest` permissions.
- Engine code. One PR from up-to-date main, no stacking.

---

## 2. Pro value: Practice boards (unlimited generated levels)

**Problem.** Once a player finishes the shipped levels they have nothing new to play, and Pro has little that is about playing more. Level generation is already deterministic and validated, so extra boards cost nothing to ship.

**Exact behaviour.**
- A "Practice" entry on the Levels screen (a secondary row under Continue) opens a Practice screen with a size choice (Small, Medium, Large) and a Start button.
- Practice boards come from the existing generator with a seed from the clock, using only the existing validated bands. They reuse `GameScreen`, undo, restart and hints; the free hint allowance still applies.
- Practice results are never written to `LevelResult`, never affect Continue, chapters, the clean count or the review policy, and are not in backups. They autosave nothing: leaving the screen discards the board.
- Free players get 3 practice boards per day (a local counter in the settings DataStore); after that, the Start button goes through `ProGate`/`onUpgrade` to the Pro screen. Pro players are unlimited. This reads the existing Pro entitlement only.
- New analytics event `practice_start` with `size` = `small` | `medium` | `large` and `source` = `free` | `pro`. No raw seed.
- Copy comes from string resources and says nothing about connectivity.

**Acceptance criteria.**
- Practice never changes progress or backup output (verified by a test).
- The free limit and Pro bypass work; the counter resets on a new local day.
- `./gradlew assembleDebug testDebugUnitTest lint` is green; summary in the PR.

**Tests.**
- Unit: day-counter logic with an injected `Clock` at n-1, n, n+1 and across midnight.
- Unit: a practice finish leaves `results`, saved game and backup JSON unchanged.
- Unit: the same seed and size give the same valid board (uses the existing validator).
- Compose test: limit reached shows the Pro entry; Pro shows Start.

**Do-not-touch.**
- versionCode/versionName, `.github/workflows`, secrets.
- `BillingRepository`, `PlayBillingGateway`, product ids; the #9 Pro screen and themes work.
- Room schema, `SavedGameCodec`, `BackupRepository`, generator output for existing level numbers (`GOLDEN_V1` and determinism tests).
- One PR from up-to-date main, no stacking.

---

## 3. Crash-safety: Google Play API callbacks (billing, update, review)

**Problem.** Game load/save and app-start scope are now crash-safe, but the Play integrations are not covered by the same contract. A `BillingClient` disconnect mid-query, a failed `InAppUpdate` check, or a review-flow exception on a device without Play Services must not crash the app or block play.

**Exact behaviour.**
- Audit `BillingRepository`, `PlayBillingGateway`, `InAppUpdate` and the review launch in `MainActivity`/`GameScreen` for every call that can throw or return an error code.
- Each failure path catches non-cancellation exceptions, reports via `analytics.recordNonFatal(e)`, and leaves the UI in a stable state: Pro screen shows the existing `pro_unavailable` or `restore_failed` message, update and review are silently skipped.
- `CancellationException` is always rethrown. A reconnect is retried with a capped backoff (at most 3 tries per app run), never a tight loop.
- No behaviour change on the success path; no new user-facing strings unless an existing one cannot be reused.

**Acceptance criteria.**
- Fakes that throw from every gateway, update and review call do not crash and leave the screens usable.
- Entitlement cache is not cleared by a failed query (a failure never revokes Pro).
- `./gradlew assembleDebug testDebugUnitTest lint` is green; summary in the PR.

**Tests.**
- Unit in `BillingRepositoryTest`: gateway throws on connect, query, purchase launch and restore; Pro stays as cached; a non-fatal is recorded; cancellation propagates.
- Unit: retry count stops at 3.
- Unit for update and review wrappers with throwing fakes.

**Do-not-touch.**
- versionCode/versionName, `.github/workflows`, secrets.
- Product ids, entitlement caching rules, price display (must still come only from Play), `NoHardcodedPriceTest`.
- Room schema, `BackupRepository`, engine. One PR from up-to-date main, no stacking.

---

## 4. Test coverage: Settings, Pro and backup UI (Compose)

**Problem.** Settings, the Pro screen, `ProGate` and the backup import/export UI have no Compose tests. These are the screens with the most edge states (purchase pending, price loading, import invalid) and the highest cost if they break.

**Exact behaviour.** Tests only; production code changes are limited to adding `testTag`s or semantics that tests need, with no behaviour change.
- Settings: theme choice persists and shows the selected option; the dynamic-colour row is disabled below Android 12 with its explanation; Haptics switch toggles; "How to play" opens; version and privacy-policy rows are present and the privacy line equals "Your data is stored on your device."
- Pro screen: states for price loading, price shown (from a fake `formattedPrice` only), unavailable, pending, active, purchase error and restore result messages.
- `ProGate`: locked for non-Pro shows the upgrade action, unlocked for Pro shows content.
- Backup UI: export success and failure messages; import shows the confirm dialog, cancel changes nothing, confirm calls the repository once, invalid file shows the invalid message.

**Acceptance criteria.**
- New tests cover every state listed above and pass reliably (no sleeps; use idling or bounded waits).
- No production behaviour change.
- `./gradlew assembleDebug testDebugUnitTest lint` is green; summary in the PR.

**Tests.**
- `SettingsScreenTest`, `ProScreenTest`, `ProGateTest`, `BackupUiTest` (Robolectric Compose, following `GameScreenTest` and `LevelsScreenTest` patterns). Fakes live in a shared test-support file.

**Do-not-touch.**
- versionCode/versionName, `.github/workflows`, secrets.
- Any assertion in existing tests (do not weaken or delete); billing logic, backup format, Room schema.
- One PR from up-to-date main, no stacking.

---

## 5. Accessibility: font scale, touch targets and reduced motion

**Problem.** Dart descriptions exist for TalkBack, but nothing verifies that screens survive 200% font scale, that every control is at least 48 dp, or that animations respect the system "remove animations" setting. Players with low vision or motion sensitivity are likely to hit these.

**Exact behaviour.**
- At 200% font scale no text is clipped on Levels, Game, cleared card, Settings and Pro screens: use `sp`, no fixed heights around text, `maxLines` with ellipsis where needed, and make Settings, Pro and sheets scroll.
- Every clickable control (Undo, Restart, Hint, Settings, level tiles, switches, dialog buttons) has a touch target of at least 48 dp, via `minimumInteractiveComponentSize` or equivalent.
- When the system animation scale is 0 (`Settings.Global.ANIMATOR_DURATION_SCALE`), dart exit and bump animations and the cleared-card transition use zero or a very short duration (reuse `AnimationTiming`, add one pure function `animationsEnabled(scale)`), with the same end state.
- The board announces progress to TalkBack as a polite live region: "N darts left" on change. Keep existing dart descriptions.
- Colour contrast for any new text pair is computed with the existing `ThemeContrastTest` helpers (body at least 4.5:1, large text at least 3:1), light and dark.

**Acceptance criteria.**
- Screens render without clipped text at 2.0 font scale (checked in tests).
- All listed controls meet 48 dp.
- Zero animation scale gives the same final state with no motion.
- `./gradlew assembleDebug testDebugUnitTest lint` is green; summary in the PR.

**Tests.**
- Compose tests with `fontScale = 2f` for each screen: key nodes exist and are displayed.
- Compose test: touch-target size assertion for each control.
- Unit: `animationsEnabled` and `AnimationTiming` at scale 0, 0.5 and 1.
- Unit: the live-region text for 1 and several darts left (plural).

**Do-not-touch.**
- versionCode/versionName, `.github/workflows`, secrets.
- Engine rules, `SavedGameCodec`, Room schema, backup format, billing.
- Existing dart content descriptions and `HitTest` geometry. One PR from up-to-date main, no stacking.

---

## 6. Store readiness: listing copy, screenshots plan and data-safety worksheet

**Problem.** Nothing in the repo prepares the Play Console listing. Without reviewed copy, a screenshot shot list and an accurate data-safety worksheet, release is blocked and the form is likely to be filled in inconsistently with what the app actually does.

**Exact behaviour.** Docs only, in a new `docs/store/` folder; no code changes.
- `docs/store/listing.md`: app title (from `app_name`), short description (max 80 characters), full description (max 4000), category, content rating notes, and release notes for 1.0.0. Copy must not claim the app works without internet, must not mention ads or Remove ads as a promise, and the only data message is "Your data is stored on your device."
- `docs/store/screenshots.md`: a shot list of 8 phone screenshots (Levels, a mid-game board, cleared card, hint, Settings, Pro, dark theme, large font), each with the level/state to reach, device and locale to use, and the required size and format. Include steps to capture on an emulator; no new dependencies and no screenshots committed.
- `docs/store/data-safety.md`: a worksheet derived from the code. It must be honest about what the app sends and why: GA4/Firebase Analytics events (list the actual event names from `AnalyticsEvents`), Crashlytics crash reports, the Advertising ID (collection stays on; `AD_ID` permission stays), and Play Billing purchase data handled by Google. State that progress and settings are stored on the device and are not transmitted. For each Play Console data type give: collected yes/no, shared yes/no, purpose, optional/required, and the code path or dependency that justifies it.
- A short checklist at the end of `data-safety.md` for re-checking the worksheet whenever #8 (ads) merges, since it changes what is collected.

**Acceptance criteria.**
- The three files exist; character limits stated and met.
- Every analytics event in the worksheet exists in `AnalyticsEvents`.
- `CopyRulesTest` still passes; no banned words ("Arrows", "Puzzle Escape", "Arrowscape", or "arrow" as a UI word) appear in the listing text.
- `./gradlew assembleDebug testDebugUnitTest lint` is green; summary in the PR.

**Tests.**
- Optional unit test `StoreDocsTest` that reads the three files and checks the short description is at most 80 characters, the full description is at most 4000, and the listing contains none of the banned words nor offline wording.

**Do-not-touch.**
- versionCode/versionName, `.github/workflows`, secrets.
- Any code under `app/src/main`, `strings.xml`, the manifest permissions (`AD_ID` stays), and the analytics setup.
- One PR from up-to-date main, no stacking.
