# Verification status

Last updated: 27 November 2026, initial build.

## Automated tests (`./gradlew :app:testDebugUnitTest`)

| Test | Covers | Status |
|---|---|---|
| `engine/PieceGenerationTest` | 36-, 400- and all-size cuts: flat borders, every tab meets a blank, shared edges are geometrically identical, outlines are closed and bounded, same seed gives the same cut and shuffle | **Passed** (run locally with the Kotlin 2.0.21 compiler and JUnit 4.13.2) |
| `engine/GamePlayTest` | Completion at 36 and 400 by dragging, valid and invalid drops, snap tolerance edge, locked pieces, tap-to-place, undo (tray and board origins), hint (neighbour preference, held piece, finishes puzzle), edge filter, off-board clamping and recovery, hit testing | **Passed** (local) |
| `engine/SaveRestoreTest` | Exact board, tray and loose-piece restore at 36 and 400, original shuffle preserved, damaged saves never lose pieces, separate saves per size, stable reward keys | **Passed** (local) |
| `data/ProgressDaoTest` (Robolectric + Room) | Reward granted once per puzzle, size and mode across replays and retries; separate sizes and mystery mode; redemption is atomic, persistent and never double-charges; bonus locking; save round-trip through Room | **Pending CI.** Written, but not run here because the Android and Google Maven repositories are unreachable from this environment |
| `data/CatalogFormatTest` | Bundled manifest: every category has offline starters, every picture exists and is licensed. Sample catalog: counts match, ids are unique, daily ids resolve | **Pending CI.** The same checks pass with `tools/validate_catalog.py` (252 items, 0 errors) |

The `Android CI` workflow runs all of the above, then builds the debug APK and uploads it as the `gentlefit-jigsaw-debug-apk` artifact.

## Build status

The Android build (Compose UI, Room/KSP, WorkManager) **has not been compiled yet**. This development environment has no Android SDK and no access to Google's Maven repository. The pure-Kotlin engine compiles and passes its tests. The UI and data code were checked for syntax only. **The first CI run is the first full compile**, so look out for small API-level fixes in that first run.

## Device checks still pending

Run these on a real mid-range phone (for example, a 2021–2022 device with 4–6 GB RAM) and on a tablet.

| # | Check | How |
|---|---|---|
| 1 | Resume after termination | Start a 100-piece game, place about 10 pieces and leave a few loose on the board. Swipe the app away (or run `adb shell am kill com.gentlefit.jigsaw.debug`). Reopen it and confirm the board, tray order and loose positions are identical. |
| 2 | Airplane mode | With airplane mode on from a fresh install, open and finish a built-in puzzle and a mystery puzzle. Download a gallery puzzle while online, switch to airplane mode, and open it. |
| 3 | Mystery stays hidden | Mystery cards, the detail page, My Puzzles and the daily card show no picture, and there's no Picture button in game. After completion the picture shows everywhere. |
| 4 | Coins not duplicated | Finish a 36-piece puzzle (+10). Replay it and finish again (no coins). Kill the app on the completion screen and reopen it (balance unchanged). |
| 5 | Unlock persists | Earn 60 coins, unlock Lantern Glow, force-stop the app and reopen it: the collection is still unlocked and the balance is correct. |
| 6 | Download keeps progress | Start a downloaded puzzle, remove the download, download it again and continue: progress is intact. |
| 7 | Rotation | Rotate mid-drag and mid-zoom. The game state is kept, and the tray moves to the side in landscape. |
| 8 | 400-piece performance | Drag, pinch-zoom and scroll the tray with Profile GPU rendering on. The target is ≥ 55 fps while panning. Check memory in Android Studio's profiler; it should be roughly 16 MB for the picture plus the app baseline. |
| 9 | Accessibility | TalkBack reads the action bar, tray pieces, the board summary and messages. Check at 200% font size and with "Display size: Largest". Every touch target is ≥ 48 dp. |
| 10 | Daily rollover | Change the device date or time zone: the daily card follows the local date, and the "not available" banner appears outside the sample schedule (after 31 January 2027). |
| 11 | Tap-to-place | Turn it on in Settings, then finish a puzzle using taps only. |

## Known limitations

- The online catalog is the bundled **sample** (252 generated pictures) until a real host is configured. The 30,000+ figure is a capacity goal, and the app shows the real counts.
- Drag and drop between tray and board is custom gesture code. It needs hands-on tuning on real devices, especially the touch-slop direction for pulling pieces out of the tray.
- TalkBack users can select pieces and use Hint, but solving a puzzle non-visually is not supported.
