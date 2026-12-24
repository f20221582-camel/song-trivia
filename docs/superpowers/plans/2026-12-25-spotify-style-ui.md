# Song Trivia: Spotify-style redesign Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Give the app a dark, music-app look built around the playing song's album cover, put the cover on the notification card, remove the History tab entirely, and fix the leftover issues from Plans B and C (spec, "Fixes requested with the redesign").

**Architecture:** Logic stays in small pure functions tested on the JVM:
- `coverColor` picks a readable colour from a cover.
- `scaledSize`, `initials` and `nowPlayingContent` decide sizes, tile letters and which state Now playing shows.
- `songPageModel` gains a hero fact.

Android pieces stay thin:
- `MediaWatcher` reads the cover into `ListenerStatus`.
- `ArtStore` saves a small JPEG per song.
- `CoverSource` serves the live or saved cover.
- `TriviaNotifier` adds the cover to the card.
- The Compose screens are rebuilt from shared pieces in `ui/components`.

The fixes are small, test-first changes to existing phone and server code.

Visual results are checked on the S24, not in unit tests.

**Tech Stack:** Kotlin, Jetpack Compose with Material 3 (BOM 2026.02.01), plus:
- `androidx.compose.material:material-icons-core` (version from the BOM, 1.7.8);
- `androidx.palette:palette-ktx` 1.1.0;
- Figtree variable font (OFL);
- JUnit 4 and Robolectric 4.18.1 (`Config(sdk = [35])`);
- server: TypeScript on Cloudflare Workers, Vitest (`npm test`), `npm run typecheck`, and Wrangler (`npm run deploy`).

**Spec:** `docs/superpowers/specs/2026-12-25-spotify-style-ui-design.md`

Paths are relative to the repo root. Run Gradle from `android/` as `JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" ./gradlew <tasks>` (written **G** below). Unit tests are `G :app:testDebugUnitTest --tests '<pattern>'`; the full suite is `/private/tmp/claude-501/s/683516734241/scratchpad/atest.sh`. Branch: `ui-redesign`.

## Global Constraints

- Always dark. Tokens:
  - Background `#121212`, card `#1E1E1E`, raised `#2A2A2A`.
  - Text `#FFFFFF`, secondary `#B3B3B3`, hint `#8A8A8A`.
  - Accent `#4ADE80`; text on the accent `#0B2E17`.
- No Spotify logo, no Spotify font, not Spotify's greens (`#1DB954`, `#1ED760`).
- White text on any cover colour: contrast ≥ 4.5:1.
- Covers are saved at most 512px on the longest side, as JPEG quality 85, in `filesDir/art/`, one file per song key. Saving never runs on the main thread.
- The History tab, its screen, its route and the store's history query are removed. The app opens on Now playing.
- Detection, cache rules and card behaviour change only where a listed fix says so. All existing tests pass except those a task rewrites for that fix or for History.
- Figtree ships with its licence at `android/third_party/figtree/OFL.txt`.
- Commit messages end with `Co-Authored-By: Claude Opus 5.5 <noreplyanthropic.com>`. Never push. Deploy the server only after the owner says yes.
- Never print or commit secrets: `android/local.properties` and `server/.dev.vars` stay unread except inside a command that uses them.

## Review Focus

1. **A player that sends no cover** (some podcast or radio apps). Expect: the initials tile, a fixed colour from the song key, and a notification card with no large picture. No crash.
2. **A huge cover** (a 3000px bitmap from the player). Expect: it is saved at 512px or less, and colour picking runs off the main thread, so scrolling doesn't stutter.
3. **A white or very light cover.** Expect: the cover colour is darkened until white text on it stays readable.
4. **A song changes while its cover is being saved.** Expect: each cover is stored under its own song's key, never the next song's.
5. **A long title or artist name** (e.g. a 60-character classical title). Expect: at most 2 lines, then an ellipsis. Nothing pushes the cover off-screen.

---

### Task 1: Remove History

**Files:**
- Delete: `android/app/src/main/java/com/songtrivia/history/HistoryScreen.kt`
- Modify: `android/app/src/main/java/com/songtrivia/Navigation.kt`, `MainActivity.kt`, `data/SongStore.kt`, `data/db/TriviaDatabase.kt`
- Test: `android/app/src/test/java/com/songtrivia/NavigationTest.kt`, `data/SongStoreTest.kt`, `data/TriviaRepositoryTest.kt`

**Interfaces:**
- Produces: `Screen` has only `NowPlaying` and `Song(key)`. `screenFromRoute("history") == Screen.NowPlaying`, so an old saved route lands safely.

- [ ] **Step 1: Write the failing test.** In `NavigationTest`, add `Test fun oldHistoryRouteOpensNowPlaying() = assertEquals(Screen.NowPlaying, screenFromRoute("history"))`. Remove `Screen.History` from `screensSurviveRotation`'s list.
- [ ] **Step 2: Run it.** Run `G :app:testDebugUnitTest --tests 'com.songtrivia.NavigationTest'`. Expected: FAIL, because `oldHistoryRouteOpensNowPlaying` gets `History`.
- [ ] **Step 3: Remove History.**
  - Drop `Screen.History` and its route lines. Update the `Screen` KDoc.
  - Delete `HistoryScreen.kt`.
  - In `MainActivity`, remove the bottom bar and the History branch. Keep `Scaffold` without `bottomBar`; it is rebuilt in Task 12.
  - Delete `SongStore.history()` and `TriviaDao.history()`, and update the `SongStore` KDoc to "Serves offline plays and song pages".
  - Delete `SongStoreTest.historyIsNewestFirstAndSkipsNoMatch`.
  - In `TriviaRepositoryTest.staleReadyIsKeptWhenServerSaysNoMatch`, replace the history line with `assertTrue(store.cached(key)!!.result is TriviaResult.Ready)`.
- [ ] **Step 4: Run the suite.** Run `atest.sh`. Expected: everything passes, 87 tests (one History test removed, one route test added).
- [ ] **Step 5: Commit.** Message: "Remove the History tab".

### Task 2: Pause fixes

**Files:**
- Create: `android/app/src/main/java/com/songtrivia/PauseControl.kt`
- Modify: `notify/TriviaCoordinator.kt`, `detect/TriviaListenerService.kt`, `TriviaApp.kt`, `MainActivity.kt`
- Test: `notify/TriviaCoordinatorTest.kt`, `android/app/src/test/java/com/songtrivia/PauseControlTest.kt`

**Interfaces:**
- Produces:
  - `TriviaCoordinator.onUnpaused(current: TrackInfo?)`: when `current` is non-null, it runs the same path as `onTrackReady(current)`. With null, it does nothing.
  - `class PauseControl(private val settings: AppSettings, private val card: Card)` with `fun setPaused(value: Boolean)`: saves the setting, and when `value` is true calls `card.clear()` directly, so it works with no listener running.
  - `AppGraph.pause: PauseControl`, using a `TriviaNotifier`. Note: Task 10 changes the notifier constructor; wire it there.

- [ ] **Step 1: Write the failing tests:**
  - `unpausingShowsTheCardForTheSongPlaying`: fake lookup Ready, then `onUnpaused(track)` gives one `show`.
  - `unpausingWithNothingPlayingDoesNothing`.
  - `PauseControlTest.pausingClearsTheCardWithoutTheListener`: Robolectric `AppSettings` and a fake `Card`; `setPaused(true)` gives `clear` called and `paused.value == true`.
  - `PauseControlTest.unpausingDoesNotClear`.
- [ ] **Step 2: Run them.** Run `--tests 'com.songtrivia.notify.TriviaCoordinatorTest' --tests 'com.songtrivia.PauseControlTest'`. Expected: FAIL to compile.
- [ ] **Step 3: Implement.**
  - In the listener service, the pause collector becomes `graph.settings.paused.drop(1).collect { if (it) coordinator.onPlaybackStopped() else coordinator.onUnpaused(ListenerStatus.nowPlaying.value) }`. The `drop(1)` skips the starting value, so connecting never posts twice.
  - `onListenerDisconnected` also calls `notifier.clear()`, so a disconnect leaves no stale card.
  - `MainActivity`'s switch calls `graph.pause.setPaused`.
- [ ] **Step 4: Run the tests, then the suite.** Expected: PASS, and all green.
- [ ] **Step 5: Commit.** Message: "Unpausing restores the card; pausing clears it even when disconnected".

### Task 3: "Another fact" fixes and shown-only-when-posted

**Files:**
- Modify: `notify/TriviaCoordinator.kt` (the `Card` interface), `notify/TriviaNotifier.kt`, `notify/AnotherFactReceiver.kt`
- Test: `notify/AnotherFactTest.kt`, `notify/TriviaCoordinatorTest.kt`

**Interfaces:**
- Produces:
  - `Card.show(...)` returns `Boolean`: true only if a notification was posted (false when notifications are blocked or there are no facts). `TriviaNotifier.showFact` returns the same.
  - `suspend fun nextCard(store: SongStore, songKey: String, factIds: List<String>): Pair<SongMeta, List<Fact>>?`: the `index` parameter is removed.
  - `suspend fun anotherFact(songKey: String, factIds: List<String>, index: Int, currentKey: String?, load: suspend (String, List<String>) -> Pair<SongMeta, List<Fact>>?, show: (SongMeta, List<Fact>, Int) -> Boolean, markShown: suspend (String) -> Unit): Boolean`. It does nothing and returns false when `currentKey != null && currentKey != songKey`. It catches any `Exception` from `load`, `show` or `markShown`, logs only the exception's type under tag "SongTrivia", and returns false. It marks shown only when `show` returned true. The receiver calls it with `ListenerStatus.nowPlaying.value?.key`.

- [ ] **Step 1: Write the failing tests:**
  - `TriviaCoordinatorTest.blockedNotificationsMarkNothingShown`: the fake card's `show` returns false, so `markShown` is never called.
  - `AnotherFactTest.storageErrorDoesNotCrash`: `load` throws `IllegalStateException`, and the result is false with no throw.
  - `AnotherFactTest.otherSongPlayingSkipsRepost`: `currentKey = "x|y"` gives no `show`.
  - `AnotherFactTest.nothingPlayingStillReposts`: `currentKey = null` gives `show`, as after the app was killed.
  - `AnotherFactTest.blockedRepostMarksNothing`.
  - Update existing `nextCard` calls to drop `index`.
- [ ] **Step 2: Run them.** Expected: FAIL to compile.
- [ ] **Step 3: Implement** per the Interfaces. Update every `Card` fake in the tests to return true.
- [ ] **Step 4: Run the tests, then the suite.** Expected: PASS, and all green.
- [ ] **Step 5: Commit.** Message: "Another fact: no crash, no stale repost; count a fact only when posted".

### Task 4: "Couldn't reach the trivia server"

**Files:**
- Modify: `data/TriviaRepository.kt`, `detect/ListenerStatus.kt`, `TriviaApp.kt`
- Test: `data/TriviaRepositoryTest.kt`

**Interfaces:**
- Produces:
  - `TriviaRepository(store, api, now, onUnreachable: (String?) -> Unit = {})`. On each server attempt it calls `onUnreachable(key)` when the attempt failed (IOException or `TriviaResult.Error`) and the phone has nothing to fall back on. It calls `onUnreachable(null)` when a reply was saved, or a fallback was used.
  - `ListenerStatus.unreachableKey: StateFlow<String?>` with `setUnreachable(key: String?)`.
  - `AppGraph` wires `onUnreachable = ListenerStatus::setUnreachable`.

- [ ] **Step 1: Write the failing tests:**
  - `unreachableWithNothingSavedIsReported`: the api throws `IOException`, giving `onUnreachable("k")`.
  - `serverErrorWithNothingSavedIsReported`: the api returns `Error("HTTP 401")`, giving `onUnreachable("k")`.
  - `fallbackClearsTheReport`: Ready cached and the api throws, giving `onUnreachable(null)`.
  - `freshReplyClearsTheReport`.
- [ ] **Step 2: Run them.** Expected: FAIL to compile.
- [ ] **Step 3: Implement** per the Interfaces.
- [ ] **Step 4: Run the tests, then the suite.** Expected: PASS, and all green.
- [ ] **Step 5: Commit.** Message: "Report when the trivia server can't be reached".

### Task 5: Storage: one read, saved layout

**Files:**
- Modify: `data/db/TriviaDatabase.kt`, `data/SongStore.kt`, `android/app/build.gradle.kts`
- Create: `android/app/schemas/com.songtrivia.data.db.TriviaDatabase/1.json` (generated by the build)
- Test: `data/SongStoreTest.kt`

**Interfaces:**
- Produces:
  - `data class SongWithFacts(Embedded val song: SongRow, Relation(parentColumn = "key", entityColumn = "songKey") val facts: List<FactRow>)`.
  - `Transaction Query("SELECT * FROM songs WHERE key = :key") suspend fun songWithFacts(key: String): SongWithFacts?` and a `Flow<SongWithFacts?>` twin.
  - `SongStore.cached` and `SongStore.song` read only through these.
  - `exportSchema = true`, with `ksp { arg("room.schemaLocation", "$projectDir/schemas") }`. The database stays at version 1; its layout doesn't change.
  - Remove the now-unused `songFlow`, `factsFlow` and `facts` DAO queries if nothing else uses them.

- [ ] **Step 1: Write the failing test.** `songFlowNeverShowsAHalfUpdatedSong`:
  1. Save v1 (2 facts) and collect `song(key)` into a list.
  2. Save v2 (3 different facts), then wait until the collected value equals v2.
  3. Assert that every collected value equals v1 or v2.

  Note: the race may not show up on every run. If this passes before the fix, record a ruling and rely on the structural change: one `Transaction` read.
- [ ] **Step 2: Run it.** Expected: FAIL (a mixed emission), or the ruling above.
- [ ] **Step 3: Implement** per the Interfaces.
- [ ] **Step 4: Build, then run the tests.** Run `G :app:assembleDebug`; expected: `android/app/schemas/com.songtrivia.data.db.TriviaDatabase/1.json` exists. Then the suite; expected all green.
- [ ] **Step 5: Commit.** Include the schema file. Message: "Read a song and its facts together; export the database layout".

### Task 6: Safe links, fuller fact order, Plan C note

**Files:**
- Create: `android/app/src/main/java/com/songtrivia/Links.kt`
- Modify: `MainActivity.kt`, `notify/FactPicker.kt`, `docs/superpowers/plans/2026-12-24-app-connect.md` (check 10 wording)
- Test: `android/app/src/test/java/com/songtrivia/LinksTest.kt`, `notify/FactPickerTest.kt`

**Interfaces:**
- Produces:
  - `fun isWebLink(url: String): Boolean`: true only for `http` or `https` (case-insensitive) with a non-empty host. `openLink` does nothing otherwise.
  - `FactPicker.order(short, lastShown, nowMs)` returns all facts:
    1. song facts (in order);
    2. album and artist facts not shown in the last 7 days (album before artist);
    3. the recently shown album and artist facts, least recently shown first.

    `REPEAT_WINDOW_MS` stays 7 days.

- [ ] **Step 1: Write the failing tests:**
  - `LinksTest`:
    - `https://en.wikipedia.org/wiki/X` is true;
    - `HTTP://a.b` is true;
    - `javascript:alert(1)`, `intent://x`, `file:///sdcard/a` and `https://` are false;
    - `content://x` is false.
  - `FactPickerTest.recentAlbumAndArtistFactsGoLastInsteadOfAway`: an artist fact shown 1 day ago plus a fresh album fact gives [album, artist].
  - `FactPickerTest.recentOnesAreLeastRecentFirst`.
  - Rewrite the existing tests that expected dropping (keep their names where the meaning holds, and rename the others) so they expect "last" instead of "gone".
- [ ] **Step 2: Run them.** Expected: FAIL.
- [ ] **Step 3: Implement.**
  - `isWebLink` per the Interfaces.
  - The new `order`.
  - In the Plan C doc's check 10, replace the kill command with ``P=$(adb shell pidof com.songtrivia); adb shell run-as com.songtrivia kill $P``.
- [ ] **Step 4: Run the tests, then the suite.** Expected: PASS, and all green.
- [ ] **Step 5: Commit.** Message: "Open only web links; keep every fact cyclable".

### Task 7: Look: font, icons, colours, type

**Files:**
- Create: `android/app/src/main/res/font/figtree.ttf`, `android/app/src/main/res/font/figtree_italic.ttf`, `android/third_party/figtree/OFL.txt`, `android/app/src/main/java/com/songtrivia/ui/theme/Contrast.kt`
- Modify: `android/gradle/libs.versions.toml`, `android/app/build.gradle.kts`, `ui/theme/Color.kt`, `ui/theme/Theme.kt`, `ui/theme/Type.kt`
- Test: `android/app/src/test/java/com/songtrivia/ui/theme/ContrastTest.kt`

**Interfaces:**
- Produces:
  - `fun contrastRatio(a: Int, b: Int): Double`: WCAG ratio between two opaque ARGB ints.
  - Colour tokens as `Color` vals in `Color.kt`: `Background`, `Card`, `Raised`, `TextPrimary`, `TextSecondary`, `TextHint`, `Accent`, `OnAccent`.
  - `FigtreeFamily: FontFamily`.
  - `SongTriviaTheme(content)`, with no `darkTheme`/`dynamicColor` parameters.

- [ ] **Step 1: Write the failing tests** (`ContrastTest`):
  - `blackOnWhiteIs21`: ratio of `0xFF000000.toInt()` against `0xFFFFFFFF.toInt()` is 21.0, within 0.01.
  - `sameColourIs1`.
  - `tokensAreReadable`:
    - `TextPrimary` on `Background` ≥ 7.
    - `TextSecondary` on `Card` ≥ 4.5.
    - `TextHint` on `Background` ≥ 4.5.
    - `OnAccent` on `Accent` ≥ 4.5.

  Use `.toArgb()` on the tokens.
- [ ] **Step 2: Run it.** Run `G :app:testDebugUnitTest --tests 'com.songtrivia.ui.theme.ContrastTest'`. Expected: FAIL to compile (`contrastRatio` and the tokens are missing).
- [ ] **Step 3: Add the look.**
  - Write `contrastRatio` (sRGB relative luminance, WCAG formula).
  - Replace the template colours with the tokens.
  - Write `Theme.kt` as `darkColorScheme`, mapping:
    - `primary = Accent`, `onPrimary = OnAccent`;
    - `background` and `surface` to `Background`, `surfaceVariant = Card`, `surfaceContainer = Card`, `surfaceContainerHigh = Raised`;
    - `onBackground` and `onSurface` to `TextPrimary`, `onSurfaceVariant = TextSecondary`, `outline = TextHint`.
  - Write `Type.kt`. Figtree is one variable file per style: `Font(R.font.figtree, weight = W, variationSettings = FontVariation.Settings(FontVariation.weight(W)))` for 400, 500, 700 and 800, and the same for italic 400. Typography:
    - `displaySmall` 34sp ExtraBold;
    - `headlineMedium` 28sp Bold;
    - `titleLarge` 20sp Bold;
    - `titleMedium` 16sp Bold;
    - `bodyLarge` 16sp/24sp Regular;
    - `bodyMedium` 14sp/20sp;
    - `labelLarge` 14sp Bold;
    - `labelSmall` 12sp Medium.
  - Add to the version catalog and app dependencies:
    - `androidx-compose-material-icons-core` (group `androidx.compose.material`, no version: the BOM pins it);
    - `androidx-palette-ktx` (`androidx.palette:palette-ktx`, version `palette = "1.1.0"`).
  - Download the font files (approved by the owner) into a new empty folder in the scratchpad first:
    - `https://raw.githubusercontent.com/google/fonts/main/ofl/figtree/Figtree%5Bwght%5D.ttf`;
    - `…/Figtree-Italic%5Bwght%5D.ttf`;
    - `…/OFL.txt`.

    Check with `file` that each is a TrueType font or text, then copy them to the paths above.
- [ ] **Step 4: Run the tests, then build.** Run `ContrastTest`, then `G :app:assembleDebug`. Expected: PASS, then BUILD SUCCESSFUL.
- [ ] **Step 5: Commit.** Message: "Dark look: Figtree, colour tokens, icons and Palette".

### Task 8: Cover colour

**Files:**
- Create: `android/app/src/main/java/com/songtrivia/ui/cover/CoverColor.kt`
- Test: `android/app/src/test/java/com/songtrivia/ui/cover/CoverColorTest.kt`

**Interfaces:**
- Consumes: `contrastRatio` (Task 7).
- Produces:
  - `data class CoverSwatches(val darkVibrant: Int?, val vibrant: Int?, val darkMuted: Int?, val dominant: Int?)`. All colours in this task are opaque ARGB `Int`s.
  - `fun coverColor(swatches: CoverSwatches?, key: String): Int`: the first non-null of darkVibrant, vibrant, darkMuted, dominant, passed through `readableUnderWhite`. With `null` or no swatches, `fallbackColor(key)`.
  - `fun readableUnderWhite(color: Int): Int`: multiplies RGB by 0.9 per step until `contrastRatio(white, c) >= 4.5`.
  - `fun fallbackColor(key: String): Int`: `FALLBACK_TONES[Math.floorMod(key.hashCode(), 8)]`.
  - `val FALLBACK_TONES: List<Int>`: eight muted tones, each already ≥ 4.5 under white: `#7A3E1D #1F4E79 #2F6B4F #6B2D5C #5A4A1E #3B3F8C #7A2E2E #2E5E66`.
  - `fun swatchesOf(bitmap: Bitmap): CoverSwatches`: Palette glue, not unit-tested.

- [ ] **Step 1: Write the failing tests:**
  - `prefersDarkVibrant`: all four set gives darkVibrant (already dark, unchanged).
  - `fallsBackInOrder`: only `dominant` set gives a colour derived from dominant.
  - `lightCoverIsDarkenedUntilReadable`: `vibrant = 0xFFFFFF00` (yellow) gives a result with contrast ≥ 4.5 under white, and the result is not equal to yellow.
  - `noCoverUsesAToneFromTheKey`: `coverColor(null, "a|b") == coverColor(null, "a|b")`, the result is in `FALLBACK_TONES`, and empty swatches give the same.
  - `everyFallbackToneIsReadable`.
- [ ] **Step 2: Run it.** Run `--tests 'com.songtrivia.ui.cover.CoverColorTest'`. Expected: FAIL to compile.
- [ ] **Step 3: Implement** `CoverColor.kt` per the Interfaces. `swatchesOf` uses `Palette.from(bitmap).generate()` and `swatch?.rgb`.
- [ ] **Step 4: Run it.** Expected: PASS.
- [ ] **Step 5: Commit.** Message: "Pick a readable colour from the album cover".

### Task 9: Capture and save covers

**Files:**
- Create: `android/app/src/main/java/com/songtrivia/ui/cover/ArtStore.kt`, `android/app/src/main/java/com/songtrivia/detect/CoverArt.kt`
- Modify: `detect/ListenerStatus.kt`, `detect/MediaWatcher.kt`, `detect/TriviaListenerService.kt`, `TriviaApp.kt`
- Test: `android/app/src/test/java/com/songtrivia/ui/cover/ArtStoreTest.kt`, `android/app/src/test/java/com/songtrivia/detect/CoverArtTest.kt`

**Interfaces:**
- Produces:
  - `fun scaledSize(width: Int, height: Int, max: Int = 512): Pair<Int, Int>`: keeps the aspect ratio, caps the longest side, never upscales, and returns at least 1×1.
  - `class ArtStore(dir: File)` with:
    - `fun fileFor(key: String): File`: `dir/<sha-1 hex of key>.jpg`;
    - `fun save(key: String, bitmap: Bitmap)`: scales, then writes JPEG 85 to a temp file and renames it into place;
    - `fun load(key: String): Bitmap?`: null when the file is missing or unreadable.
  - `fun coverOf(metadata: MediaMetadata): Bitmap?`: `METADATA_KEY_ALBUM_ART`, else `METADATA_KEY_ART`, else `METADATA_KEY_DISPLAY_ICON`.
  - `ListenerStatus.art: StateFlow<Bitmap?>`: the picked session's cover, set together with `nowPlaying`. The setter becomes `setNowPlaying(track: TrackInfo?, art: Bitmap?)`.
  - `AppGraph.artStore: ArtStore`, on `File(context.filesDir, "art")`.

- [ ] **Step 1: Write the failing tests.** Both test classes use Robolectric with `Config(sdk = [35])` and `GraphicsMode(GraphicsMode.Mode.NATIVE)`.
  - `scaledSizeCapsLongestSide`: `scaledSize(3000, 1500) == 512 to 256`.
  - `scaledSizeNeverUpscales`: `scaledSize(300, 300) == 300 to 300`.
  - `fileNameIsStableAndHidesTheKey`: the same key gives the same file, the name matches `[0-9a-f]{40}\.jpg`, and different keys give different files.
  - `saveThenLoadRoundTrips`: save a 2000×1000 bitmap, load it back, and the size is 512×256.
  - `missingOrCorruptLoadsNull`: no file gives null; a file holding `"junk"` gives null.
  - `CoverArtTest.prefersAlbumArtThenArtThenDisplayIcon`: build `MediaMetadata.Builder().putBitmap(...)` with each combination.
  - `CoverArtTest.noPictureIsNull`.
- [ ] **Step 2: Run it.** Run `--tests 'com.songtrivia.ui.cover.ArtStoreTest' --tests 'com.songtrivia.detect.CoverArtTest'`. Expected: FAIL to compile.
- [ ] **Step 3: Implement.**
  - `ArtStore` and `coverOf` per the Interfaces.
  - In `MediaWatcher.evaluate`, build snapshots in the same order as `watched` and keep each controller's metadata alongside. After `SessionPicker.pick`, find the picked snapshot's metadata by identity and call `ListenerStatus.setNowPlaying(picked?.track, metadata?.let(::coverOf))`.
  - In `TriviaListenerService`, change `onTrackReady` to `{ track -> val art = ListenerStatus.art.value; if (art != null) newScope.launch(Dispatchers.IO) { graph.artStore.save(track.key, art) }; newScope.launch { coordinator.onTrackReady(track) } }`. The art is read when the debouncer emits; at that moment the picked track is the one emitted, which covers Review Focus 4.
  - Add `artStore` to `AppGraph`.
- [ ] **Step 4: Run it, then the suite.** Expected: PASS, and `atest.sh` all green.
- [ ] **Step 5: Commit.** Message: "Keep the playing song's album cover and save a small copy".

### Task 10: Cover on the notification card

**Files:**
- Create: `android/app/src/main/java/com/songtrivia/ui/cover/CoverSource.kt`
- Modify: `notify/TriviaNotifier.kt`, `notify/AnotherFactReceiver.kt`, `detect/TriviaListenerService.kt`, `TriviaApp.kt`
- Test: `android/app/src/test/java/com/songtrivia/ui/cover/CoverSourceTest.kt`, `android/app/src/test/java/com/songtrivia/notify/TriviaNotifierTest.kt`

**Interfaces:**
- Consumes: `ArtStore`, `ListenerStatus.art`/`nowPlaying` (Task 9), `coverColor`/`swatchesOf` (Task 8).
- Produces:
  - `class CoverSource(private val live: () -> Pair<String?, Bitmap?>, private val saved: (String) -> Bitmap?)` with `fun cover(key: String): Bitmap?`. It returns the live bitmap when the live key equals `key` and the bitmap is non-null; otherwise `saved(key)`.
  - `AppGraph.covers: CoverSource`, wired to `ListenerStatus` and `artStore::load`.
  - `TriviaNotifier(context, covers: CoverSource)`; `showFact` still returns Boolean (Task 3).

- [ ] **Step 1: Write the failing tests:**
  - `CoverSourceTest.liveWinsForTheSameSong`.
  - `CoverSourceTest.otherSongUsesSaved`.
  - `CoverSourceTest.noLivePictureUsesSaved`.
  - `TriviaNotifierTest` (Robolectric, sdk 35, `GraphicsMode(NATIVE)`, `POST_NOTIFICATIONS` granted through `shadowOf(app).grantPermissions`):
    - `cardCarriesCoverAndColour`: `showFact` with a cover available posts notification 1001 whose `getLargeIcon()` is non-null and whose `color == coverColor(swatchesOf(cover), key)`.
    - `noCoverMeansNoLargeIcon`: `getLargeIcon()` is null and `color == fallbackColor(key)`.
- [ ] **Step 2: Run it.** Expected: FAIL to compile.
- [ ] **Step 3: Implement.** In `showFact`, `val cover = covers.cover(songKey)`. Then `setColor(coverColor(cover?.let(::swatchesOf), songKey))`, and `setLargeIcon(cover)` when non-null. `AnotherFactReceiver`, the listener service and `AppGraph.pause` (Task 2) build the notifier with `app.graph.covers`.
- [ ] **Step 4: Run it, then the suite.** Expected: PASS, and all green.
- [ ] **Step 5: Commit.** Message: "Show the album cover on the trivia card".

### Task 11: Screen logic: hero fact, initials, Now playing states

**Files:**
- Create: `android/app/src/main/java/com/songtrivia/nowplaying/NowPlayingContent.kt`, `android/app/src/main/java/com/songtrivia/ui/cover/Initials.kt`
- Modify: `songpage/SongPageModel.kt`
- Test: `songpage/SongPageModelTest.kt`, `android/app/src/test/java/com/songtrivia/nowplaying/NowPlayingContentTest.kt`, `android/app/src/test/java/com/songtrivia/ui/cover/InitialsTest.kt`

**Interfaces:**
- Produces:
  - `SongPageModel.hero: Fact?`: for `Ready`, `short.firstOrNull()`. The sections then leave out any fact whose text equals the hero's, and drop a section left empty. In every other case it is `null`.
  - `fun initials(title: String): String`: the first letter or digit of each of the first two words that have one, uppercased. A title with none gives `"♪"`.
  - `sealed interface NowPlayingContent { Nothing; Paused; NotConfigured; Unreachable; Looking; data class Page(val model: SongPageModel) }`.
  - `fun nowPlayingContent(track: TrackInfo?, cached: CachedSong?, configured: Boolean, paused: Boolean, unreachableKey: String?): NowPlayingContent`, in this order: cached → Page, then no track → Nothing, then paused → Paused, then not configured → NotConfigured, then `unreachableKey == track.key` → Unreachable, else Looking.

- [ ] **Step 1: Write the failing tests:**
  - `heroIsFirstShortFactAndLeavesTheSections`: with `short = [s1]` and `deep = [d2]`, `hero == s1` and the sections equal `[Section("About the artist", [d2])]`.
  - `noShortFactsNoHero`: with unverified only, `hero == null`.
  - Update `groupsFactsSongAlbumArtistAndDedupes` to expect `hero = s1` and only the artist section.
  - `initials`:
    - `"Vaishnav Jan"` gives `"VJ"`;
    - `"Kandisa"` gives `"K"`;
    - `"  (Live) 99 Luftballons"` gives `"L9"`;
    - `"!!!"` gives `"♪"`.
  - `NowPlayingContentTest`, one test per branch, including "cached wins over paused", "no track, not paused → Nothing" and "unreachable for another song → Looking".
- [ ] **Step 2: Run it.** Expected: FAIL.
- [ ] **Step 3: Implement** per the Interfaces.
- [ ] **Step 4: Run it, then the suite.** Expected: PASS, and all green.
- [ ] **Step 5: Commit.** Message: "Hero fact, cover initials and Now playing states".

### Task 12: Rebuild the screens

**Files:**
- Create in `android/app/src/main/java/com/songtrivia/ui/components/`: `CoverImage.kt`, `CoverHeader.kt`, `PlayingBars.kt`, `Cards.kt` (HeroCard, SectionCard, MessageCard, SourcePill, ShimmerCard), `StatusPill.kt`
- Modify: `nowplaying/NowPlayingScreen.kt`, `songpage/SongPage.kt`, `setup/SetupScreen.kt`, `MainActivity.kt`

**Interfaces:**
- Consumes:
  - Tasks 7–11: tokens, `FigtreeFamily`, `coverColor`, `swatchesOf`, `initials`, `nowPlayingContent`, `SongPageModel.hero`.
  - `ListenerStatus.art`, `AppGraph.covers`.
- Produces:
  - `CoverHeader(cover: Bitmap?, key: String, title: String, subtitle: String, playing: Boolean, onBack: (() -> Unit)?, onSettings: (() -> Unit)?)`.
  - `SongPage(model, colour: Color, onOpenLink)`.
  - `NowPlayingScreen(track, art, connected, content: NowPlayingContent, paused, onPausedChange, onOpenLink, onReconnect, onOpenSetup)`.

Steps:

- [ ] **Step 1: Shared components.** All are composables, with no logic beyond Task 11.
  - `CoverImage` shows the bitmap (`asImageBitmap`, `ContentScale.Crop`, 8dp corners). With no bitmap, it shows a tile in `fallbackColor(key)` with `initials(title)` in `headlineMedium`.
  - `CoverHeader` draws a `Brush.verticalGradient(cover colour → Background)` behind the status bar (`WindowInsets.statusBars` padding inside). It holds:
    - a 260dp `CoverImage`, centred;
    - `PlayingBars` and a green "Now playing" `labelSmall` row when `playing`;
    - the title in `headlineMedium`, `maxLines = 2`, ellipsis;
    - the subtitle in `TextSecondary`, `maxLines = 1`;
    - a back arrow (`Icons.AutoMirrored.Filled.ArrowBack`) top-left and a gear (`Icons.Outlined.Settings`) top-right when given.

    The cover colour comes from `produceState(fallbackColor(key), cover) { value = withContext(Dispatchers.Default) { coverColor(cover?.let(::swatchesOf), key) } }`.
  - `PlayingBars`: three 3dp-wide accent bars, height animated with `rememberInfiniteTransition` (offset phases, 500–700ms). Static when `playing = false`.
  - `Cards`:
    - `HeroCard(fact, colour)`: "Did you know?", then the fact text, then a `SourcePill` on a black 25% pill.
    - `SectionCard(title, facts, italic)`: a `Card` container, a `titleMedium` title, and each fact with a `SourcePill`.
    - `MessageCard(text, icon?)`.
    - `ShimmerCard`: animated gradient placeholder bars.
    - `SourcePill(name, onClick)`: a rounded `Raised` pill with a trailing `Icons.AutoMirrored.Filled.KeyboardArrowRight` (the core set has no open-in-new icon).
  - `StatusPill(connected)`: a green or red dot with "Detection on" or "Not connected".
- [ ] **Step 2: Song page and Now playing.**
  - `SongPage` lays out the hero, the section cards, the unverified card (title `UNVERIFIED_TITLE` in `TextHint`, an info icon, italics), the quote card, and the notice as a `MessageCard`.
  - `NowPlayingScreen` is a scrolling column: the header (or, with no track, a centred empty state: still bars and "Play a song in any app"), then `StatusPill` plus the Reconnect/Open setup buttons as today, then the `content` (`Looking` shows two `ShimmerCard`s; `Unreachable` shows a `MessageCard` "Couldn't reach the trivia server. It will try again the next time this song plays."), then a `Card` holding the "Pause Song Trivia" switch with accent colours.
  - Wrap the header and content in `AnimatedContent(targetState = track?.key)` with a fade.
  - Card padding is 16dp, and the screen's side padding is 16dp.
- [ ] **Step 3: Setup.** Each step is a card with a 28dp numbered circle (`Raised`), which becomes an accent circle with `Icons.Filled.Check` when done. Step buttons are `OutlinedButton`s with pill shape. Continue is a filled accent pill, full width.
- [ ] **Step 4: Wire MainActivity.**
  - Remove the `Scaffold` padding from the top so the header draws under the status bar; keep the bottom inset.
  - Collect `ListenerStatus.art` and `ListenerStatus.unreachableKey`, and pass the latter to `nowPlayingContent`.
  - Song screen: `CoverHeader(graph.covers.cover(key) read via produceState on Dispatchers.IO, …, playing = false, onBack = { route = backRoute })` plus `SongPage`.
  - The gear sets `forceSetup = true`. `backRoute` stays for the song page only.
- [ ] **Step 5: Build and run the suite.** Run `G :app:assembleDebug` and `atest.sh`. Expected: BUILD SUCCESSFUL and all green.
- [ ] **Step 6: Commit.** Message: "Spotify-style screens: cover header, fact cards, setup".

### Task 13: Server: honest errors and a size limit

All server tasks run from `server/`: `npm test` (Vitest) and `npm run typecheck`.

**Files:**
- Modify: `server/src/http.ts`, `server/src/sources.ts`, `server/src/index.ts`
- Test: `server/test/http.test.ts`, `server/test/sources.test.ts`, `server/test/index.test.ts`

**Interfaces:**
- Produces:
  - `createHttp`'s `send` turns a rejected `fetch` of any kind into `HttpError(0, url)`, so network failures are always `HttpError`.
  - `gather` falls back to Wikipedia only on `HttpError`; a `TypeError` from our own code propagates.
  - `createApp` refuses a body over `MAX_BODY_BYTES = 8192` with 413 `{status:"error", message:"body too large"}`. It checks `content-length` when present, and the read text's byte length either way: read with `req.text()`, then `JSON.parse`.
  - `createApp` answers an `HttpError` from `handleTrivia` (both sources down) with 503 `{status:"error", message:"sources unavailable"}`. Anything else stays 500 "internal".

- [ ] **Step 1: Write the failing tests:**
  - `http`: a fetch that rejects with `TypeError("network")` gives `HttpError` with status 0.
  - `sources`: when `mb.findRecording` throws a plain `TypeError`, `gather` rejects with it and the Wikipedia fakes are never called.
  - `index`: a 9000-byte body gives 413; a gatherer that throws `HttpError` gives 503 "sources unavailable".
- [ ] **Step 2: Run them.** Run `npm test`. Expected: those tests FAIL.
- [ ] **Step 3: Implement** per the Interfaces.
- [ ] **Step 4: Run.** Run `npm test && npm run typecheck`. Expected: all pass, with no type errors.
- [ ] **Step 5: Commit.** Message: "Server: network errors only count as source outages; 413 and 503 replies".

### Task 14: Server: text handling

**Files:**
- Modify: `server/src/wiki.ts`, `server/src/normalize.ts`
- Test: `server/test/wiki.test.ts`, `server/test/normalize.test.ts`

**Interfaces:**
- Produces:
  - `firstSentence` ends at the first ". " or "।" (Hindi full stop, whether or not a space follows), whichever comes first.
  - `cleanTitle` noise words match as whole words: `\b(feat|ft|featuring|with|remaster(ed)?|remix(ed)?|live|version|edit|mix(ed)?|mono|stereo|acoustic|bonus|from)\b` in brackets, and the dash variant likewise. If cleaning leaves an empty title, the original trimmed title is kept.
  - `extract` asks `prop=extracts|pageprops&ppprop=disambiguation`, and returns null when `page.pageprops?.disambiguation !== undefined`. The "may refer to:" check stays as a backup.

- [ ] **Step 1: Write the failing tests:**
  - `firstSentence("गाना एक है। दूसरा वाक्य।") === "गाना एक है।"`.
  - `normalizeTrack` keeps "Alive (Alive)" unchanged; "(Live)" stays "(Live)"; "Song (Live at Wembley)" gives "Song"; "Song - 2011 Remastered" gives "Song"; "Song (Remix)" gives "Song".
  - A Hindi page whose fake API reply has `pageprops: { disambiguation: "" }` gives null.
- [ ] **Step 2: Run them.** Expected: FAIL.
- [ ] **Step 3: Implement.** Keep every existing normalize/wiki test passing.
- [ ] **Step 4: Run.** Run `npm test && npm run typecheck`. Expected: all pass.
- [ ] **Step 5: Commit.** Message: "Server: Hindi sentence ends, whole-word title cleaning, any-language disambiguation".

### Task 15: Server: keep comedians and YouTubers out

**Files:**
- Modify: `server/src/sources.ts`, `server/src/musicbrainz.ts`
- Test: `server/test/sources.test.ts`, `server/test/musicbrainz.test.ts`

**Interfaces:**
- Produces:
  - `MbArtist.disambiguation?: string`, parsed from the MusicBrainz artist JSON.
  - `NOT_MUSIC = /\b(comedy|comedian|stand-up|youtuber|vlogger|podcaster)\b/i`.
  - `isMusicAct(opening: string): boolean`: true when a strong music word matches (`band|singer|musician|composer|rapper|songwriter|record producer|music group|musical duo|vocalist|lyricist|playback`). With only "duo", it is true unless `NOT_MUSIC` matches.
  - `wikipediaArtist` uses `isMusicAct`. On the artist-only MusicBrainz path, an artist whose `disambiguation` matches `NOT_MUSIC` is skipped.

- [ ] **Step 1: Write the failing tests:**
  - `isMusicAct("X is an Indian comedy duo") === false`.
  - `isMusicAct("X is a comedy rock band") === true`.
  - `isMusicAct("X is a musical duo") === true`.
  - `musicbrainz` parses `disambiguation`.
  - `sources`: the artist-only path with `disambiguation: "stand-up comedian"` and no Wikipedia match gives `match: "none"`.
- [ ] **Step 2: Run them.** Expected: FAIL.
- [ ] **Step 3: Implement** per the Interfaces.
- [ ] **Step 4: Run.** Run `npm test && npm run typecheck`. Expected: all pass.
- [ ] **Step 5: Commit.** Message: "Server: don't treat comedians and YouTubers as music acts".

### Task 16: Server: numbers must be in the excerpt

**Files:**
- Modify: `server/src/verify.ts`, `server/src/trivia.ts`
- Test: `server/test/verify.test.ts`, `server/test/trivia.test.ts`

**Interfaces:**
- Produces:
  - `numbersIn(s: string): string[]`: digit runs (`\d+`, with thousands separators removed) plus number words. The words are zero to twenty, thirty to ninety, hundred, thousand, million, billion, first to tenth, once, twice, dozen; all lowercase after `normalizeForMatch`.
  - In `applyCRule`, a fact passes only if, in addition to today's check, every entry of `numbersIn(fact.text)` appears in `numbersIn(excerpt)`. A failed fact goes to unverified, as today.
  - Cache keys get a version: `facts:v2:`, `trivia:v2:` and `nomatch:v2:`, so answers written under the old rule are not served.

- [ ] **Step 1: Write the failing tests:**
  - A fact "The band sold a guitar to fund a 45-minute demo" with an excerpt lacking 45 becomes unverified.
  - "It took three years" with an excerpt containing "three years" stays sourced.
  - "nearly two hundred overdubs" with an excerpt without "hundred" becomes unverified.
  - A fact with no numbers behaves as before.
  - `trivia.test`: the cache read and write use the `trivia:v2:` key.
- [ ] **Step 2: Run them.** Expected: FAIL.
- [ ] **Step 3: Implement** per the Interfaces.
- [ ] **Step 4: Run.** Run `npm test && npm run typecheck`. Expected: all pass.
- [ ] **Step 5: Commit.** Message: "Server: a sourced fact's numbers must appear in its excerpt".

### Task 17: Check on the S24

The owner plays the music; ask before starting any.

- [ ] **Step 0: Deploy the server, only after the owner says yes.** Ask: "Deploy the fixed server now?" On yes, run `npm run deploy` from `server/`. Then send one request with the owner's app key and check for HTTP 200. The key is read from `android/local.properties` inside the command only; never print it.
- [ ] **Step 1: Install.** Run `G :app:installDebug`. Expected: Installed on 1 device.
- [ ] **Step 2: Walk through and screenshot each screen** (`adb exec-out screencap -p`). Describe each screen to the owner and don't share the screenshots (they show personal notifications).
  1. Nothing playing: the empty state, the status pill and the pause card.
  2. Kandisa playing: cover header with colour wash, moving bars, hero card, section cards, source pills. A source pill opens Wikipedia.
  3. A song never played before: shimmer cards while looking up, then the page.
  4. Notification card: the Kandisa cover as its picture and the accent colour.
  5. Read more: the song page with saved cover and back arrow; back returns to Now playing.
  6. Gear: Setup in the new look; Continue returns.
  7. A player without a cover (for example a YouTube video, or any podcast app): the initials tile, no crash.
  8. Pause switch: the switch in accent colours; the card clears as before.
  9. Turn pause off while a song plays: its card comes back within seconds.
  10. With Airplane mode on, play a song never played before: after the lookup fails, the screen shows "Couldn't reach the trivia server".
  11. After three songs by one artist, the card still offers "Another fact" when the song has more than one fact.
  12. A fact with a number (for example Bohemian Rhapsody's "two hundred overdubs") now shows under "From the AI's own knowledge" if its excerpt lacks that number.
- [ ] **Step 3: Record each result** in the ledger. Any failure gets systematic debugging and a reproducing test before a fix.
