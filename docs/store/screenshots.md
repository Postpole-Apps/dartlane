# Store images

All images are rendered from the app's real composables, launcher-icon layers and theme with Robolectric native graphics, using demo data only (levels come from the app's own generator; nothing is read from a device). No mock-ups, no added captions.

| File | Size (px) | Shows |
| --- | --- | --- |
| `icon-512.png` | 512 × 512 | The launcher icon (adaptive-icon background and foreground layers) |
| `feature-graphic-1024x500.png` | 1024 × 500 | Icon, name, "Tap a dart. Slide it out." and a real board, in the dark theme |
| `screenshots/01-levels.png` | 1179 × 2358 | Levels: Continue card, chapter header, level tiles |
| `screenshots/02-board.png` | 1179 × 2358 | A fresh board on level 14 with Undo, Hint and Restart |
| `screenshots/03-mid-play.png` | 1179 × 2358 | The same board part-way through, with one bump |
| `screenshots/04-level-cleared.png` | 1179 × 2358 | The level-cleared card with a clean clear |
| `screenshots/05-stats.png` | 1179 × 2358 | Your stats |

Phone screenshots are 1:2 (the tallest ratio Google Play accepts), PNG, with sides between 320 and 3840 px.

## Regenerate

From the repository root:

```
./gradlew testDebugUnitTest --tests "*StoreAssetsTest" -PstoreAssets=true
```

This runs `app/src/test/kotlin/com/postpole/dartlane/store/StoreAssetsTest.kt` and overwrites the files above. Without `-PstoreAssets=true` the test is skipped, so normal test runs never change these files.
