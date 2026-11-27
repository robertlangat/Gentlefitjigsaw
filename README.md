# GentleFit Jigsaw

A free and calm jigsaw puzzle game for Android, made for adults and seniors. You assemble real interlocking pieces at your own pace. The controls are large and readable, and the board is uncluttered. There are **no timers, scores or leaderboards**. Finishing puzzles earns coins, which unlock bonus collections. Coins can't be bought.

- **Package:** `com.gentlefit.jigsaw` (debug builds use `com.gentlefit.jigsaw.debug`)
- **Stack:** Kotlin, Jetpack Compose (Material 3), Room for puzzles, saves, coins and unlocks, DataStore for settings, and WorkManager for downloads and catalog refresh.
- **Min / target SDK:** 26 / 35

## Features

| Area | What's there |
|---|---|
| Gallery | Flowers, Nature, Animals, Art, Landmarks, Colors and Challenging Images, with category filters, thumbnails and a puzzle detail screen. The gallery is paginated from the remote catalog and shows the real catalog size. |
| Offline starter set | 21 original HD pictures, 4 mystery pictures and 7 bonus pictures ship inside the app, so they're playable in airplane mode from first launch. |
| Daily puzzle | One free puzzle per *local* calendar date comes from the catalog's daily schedule. If today's entry can't be fetched, a clearly labelled offline pick is shown instead. |
| My Puzzles | In Progress, Favorites, Downloads (with live status) and Completed. Removing a download keeps your progress. |
| Board | 36, 64, 100, 144, 196, 256 or 400 pieces, each size saved separately. Pieces interlock with matching tabs and blanks, and the cut and shuffle are fixed by a seed. You can drag from a scrollable tray, pinch or use buttons to zoom, pan, filter to edge pieces, and open a reference picture. Tap-to-pick / tap-to-place is optional. Pieces snap within a forgiving distance and then lock in place. Undo, a free offline Hint, "return board pieces to tray" and "fit board" are all available. |
| Mystery mode | Thumbnails, the detail picture and the reference picture all stay hidden until you finish. The picture appears as pieces fit together. |
| Coins | Rewards are written in the same database transaction as the completion. A unique ledger key makes them one-per-puzzle-per-size-per-mode, so reopening, replaying or retrying never pays twice. Unlocks are atomic. |
| Comfort | Light, neutral, dark, high-contrast, linen and felt backgrounds. Sound and vibration are optional. Touch targets are 48–64 dp, text is in sp and follows the system font size, there are TalkBack labels, and layouts suit phones, tablets and rotation. |
| Legal | Original Terms of Use and Privacy Policy drafts are in Settings. A script turns them into web pages for your own domain. |

## Build

Requirements: JDK 17 and the Android SDK (platform 35). Android Studio Ladybug or newer works, as does the command line:

```bash
./gradlew :app:testDebugUnitTest   # engine, catalog format, Room/coins (Robolectric)
./gradlew :app:assembleDebug       # -> app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:installDebug        # to a connected device / emulator
```

**CI:** `.github/workflows/android.yml` runs the unit tests and builds the debug APK on every push. You can download the APK from the run's *Artifacts* section (`gentlefit-jigsaw-debug-apk`).

**Catalog server (optional):** by default the app uses the built-in sample catalog, so it runs without any server or credentials. To point a build at your own hosted catalog:

```bash
./gradlew :app:assembleRelease -PgentlefitCatalogUrl=https://puzzles.example.com/catalog/
```

## Project layout

```
app/src/main/java/com/gentlefit/jigsaw/
  engine/        Pure Kotlin: piece cut (PuzzleLayout), game rules (JigsawGame), rewards
  data/db/       Room entities + DAOs (ProgressDao holds the atomic reward/redeem transactions)
  data/catalog/  Catalog wire format, asset/HTTP sources, CatalogRepository (paging, daily)
  data/images/   Image loading (asset / downloaded file / https / gen://) + on-device sample art
  data/downloads Offline downloads + periodic catalog refresh (WorkManager)
  data/settings/ DataStore settings + catalog metadata
  ui/            Compose screens: gallery, detail, game (board/tray), my puzzles, coins, settings
app/src/main/assets/
  puzzles/       Bundled pictures + manifest.json (title, category, licence, source for each)
  sample-catalog Sample remote catalog (252 items, 7 categories, paginated, daily schedule)
  legal/         Terms of Use + Privacy Policy shown in Settings
  sounds/        Snap + completion sounds (synthesised, CC0)
tools/
  generate_assets.py    Recreates bundled pictures, sounds and the sample catalog
  validate_catalog.py   Checks a catalog folder before you publish it
  build_legal_site.py   Builds web pages for Terms/Privacy
docs/            Catalog format, publishing, attribution, signing, launch checklist, verification
```

## How the board stays fast at 400 pieces

- The picture is decoded **once**, centre-cropped and capped at 2048 px. Pieces never get their own bitmaps. Each piece is drawn by clipping the shared picture with its outline path.
- Outline paths are built once per game, in fixed base units. Zoom and pan scale the canvas instead of rebuilding paths.
- Placed pieces are drawn as **one** compound clip path. It's rebuilt only when the set of placed pieces changes, so a nearly finished 400-piece board costs one image draw per frame.
- A carried piece is drawn on its own overlay layer, so dragging doesn't redraw the board. The tray is a lazy list, so only visible pieces are composed.

## Documentation

- [docs/CATALOG_FORMAT.md](docs/CATALOG_FORMAT.md): the catalog JSON format, publishing and hosting
- [docs/IMAGE_ATTRIBUTION.md](docs/IMAGE_ATTRIBUTION.md): image sourcing and licence record-keeping
- [docs/RELEASE_SIGNING.md](docs/RELEASE_SIGNING.md): creating a keystore and signing release builds
- [docs/LEGAL_PUBLISHING.md](docs/LEGAL_PUBLISHING.md): publishing the Terms and Privacy Policy on your domain
- [docs/LAUNCH_CHECKLIST.md](docs/LAUNCH_CHECKLIST.md): hosting, content and policy inputs still needed
- [docs/VERIFICATION.md](docs/VERIFICATION.md): what has been tested and what still needs a device
