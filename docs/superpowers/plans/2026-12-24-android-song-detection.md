# Song Trivia, Plan A: Android app foundation and song detection

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** An Android app that, with permission, notices the song playing in any music app on the owner's Samsung Galaxy S24 and posts one silent "Now playing: <title> · <artist>" notification, updated in place. Covers design build-order steps 0 and 1.

**Architecture:** A `NotificationListenerService` (enabled by the user in system settings) unlocks `MediaSessionManager`. A `MediaWatcher` turns media-session callbacks into snapshots. Two pure-Kotlin classes, `SessionPicker` and `TrackDebouncer`, pick the playing session and wait until a track has played for 5 s. A `TriviaNotifier` posts the notification. Compose screens handle setup (permissions, Samsung battery) and show the current track with the detection status.

**Tech Stack:** Kotlin, Jetpack Compose, Android SDK (minSdk 26), JUnit 4 unit tests, Gradle (Kotlin DSL) from the Android Studio "Empty Activity" template.

**Spec:** `docs/2026-12-24-song-trivia-design.md` (approved 2026-12-24). Sections 2, 5, 7 ("Phone side") and 8 apply to this plan.

**This is plan A of three:**
- **A (this plan):** app shell, setup, song detection, placeholder notification.
- **B:** Cloudflare Worker: `/v1/trivia`, sources, Gemini, cache. Build steps 2–3.
- **C:** connect app to server, real fact notification with "Another fact", song page, History, Room, pause switch, recent news, README. Build steps 4–6.

All paths below are relative to the repo root. The Android project lives in `android/`. Run Gradle commands from `android/`.

## Prerequisites (the owner does these by hand: design step 0, the on-ramp)

- [ ] **P1.** Install the latest stable Android Studio from https://developer.android.com/studio. Let the first-run wizard install the Android SDK. Check: Android Studio opens to its Welcome screen.
- [ ] **P2.** (Learning, optional but recommended.) Work through the Kotlin tour at https://kotlinlang.org/docs/kotlin-tour-welcome.html.
- [ ] **P3.** On the S24: Settings › About phone › Software information › tap **Build number** 7 times. Then Settings › Developer options › turn on **USB debugging** (or **Wireless debugging**). Check: when the phone is plugged in, Android Studio's device menu lists "Samsung SM-S921…".
- [ ] **P4.** Android Studio › New Project › **Empty Activity**, with:
  - Name: `Song Trivia`
  - Package name: `com.songtrivia`
  - Save location: `<repo root>/android`
  - Minimum SDK: `API 26`
  - Build configuration language: `Kotlin DSL`

  Press ▶ Run with the S24 selected. Check: the phone shows "Hello Android!".

## Global Constraints

- Package `com.songtrivia`. minSdk **26**. compileSdk/targetSdk: whatever the template sets (latest).
- Kotlin + Jetpack Compose only. No extra libraries in this plan beyond what the template brings.
- The app **never reads the text of other apps' notifications**. The listener service exists only to unlock `MediaSessionManager`.
- Notification channel id `song_trivia`, name `Song trivia`, `IMPORTANCE_LOW`. Notifications are silent, use one ID (`1001`) and update in place; they never stack.
- A track counts once it has been **playing continuously for 5 000 ms**. Never emit the same track twice in a row.
- A track needs a non-blank title **and** artist; otherwise do nothing.
- When playback pauses or stops, leave the notification as it is.
- Nothing secret is committed. `local.properties` stays git-ignored (the template already ignores it).
- Test device: Samsung Galaxy S24, One UI, Android 14 or later.

## Review Focus

1. **Metadata arriving in pieces** (Spotify often sends title first, then album/art in a second update). Expect: no reset of the 5 s timer and no second emission. Tested in Task 3 (`metadataResendDoesNotResetTimer`).
2. **Switching apps mid-song** (YouTube Music playing, then Spotify starts). Expect: the most recently started playing session wins. Tested in Task 2 (`mostRecentlyStartedPlayingSessionWins`).
3. **Same song looped or replayed** right after it finished. Expect: no new notification. Tested in Task 3 (`sameTrackNeverEmitsTwiceInARow`). But A → B → A emits A again (`returningToEarlierTrackEmitsAgain`).
4. **Video or podcast sessions with no artist** (browser video, YouTube clip). Expect: ignored. Tested in Task 1 (`blankArtistIsNotATrack`).
5. **Samsung putting the app to sleep, or the user revoking notification access** while the app runs. Expect: the status line says "not connected" and offers Reconnect / Open setup. Checked on the S24 in Task 5, step 6.

---

### Task 1: Repo setup and `TrackInfo`

**Files:**
- Create: `.gitignore` (repo root)
- Create: `android/app/src/main/java/com/songtrivia/detect/TrackInfo.kt`
- Test: `android/app/src/test/java/com/songtrivia/detect/TrackInfoTest.kt`
- Delete: `android/app/src/test/java/com/songtrivia/ExampleUnitTest.kt` and `android/app/src/androidTest/java/com/songtrivia/ExampleInstrumentedTest.kt` (template samples)

**Interfaces:**
- Produces:
  ```kotlin
  data class TrackInfo(
      val title: String, val artist: String, val album: String?,
      val durationMs: Long?, val sourcePackage: String,
  ) {
      val key: String  // "<artist lowercased>|<title lowercased>", both trimmed
      companion object {
          fun from(title: String?, artist: String?, album: String?,
                   durationMs: Long?, sourcePackage: String): TrackInfo?
      }
  }
  ```

- [ ] **Step 1: Initialise git at the repo root**

Run: `git init && git status`
Expected: `android/` and `docs/` are listed as untracked. Create root `.gitignore` containing `.DS_Store`, `.idea/` and `local.properties`. The template's `android/.gitignore` covers Gradle/build output.

- [ ] **Step 2: Write the failing test**

```kotlin
package com.songtrivia.detect

import org.junit.Assert.*
import org.junit.Test

class TrackInfoTest {
    @Test fun trimsFieldsAndBuildsLowercaseKey() {
        val t = TrackInfo.from(" Kandisa ", "Indian Ocean ", " Kandisa", 412_000, "com.spotify.music")!!
        assertEquals("Kandisa", t.title)
        assertEquals("Indian Ocean", t.artist)
        assertEquals("Kandisa", t.album)
        assertEquals("indian ocean|kandisa", t.key)
    }
    @Test fun blankArtistIsNotATrack() {
        assertNull(TrackInfo.from("Some video", "  ", null, null, "com.google.android.youtube"))
        assertNull(TrackInfo.from("Some video", null, null, null, "com.google.android.youtube"))
    }
    @Test fun blankTitleIsNotATrack() {
        assertNull(TrackInfo.from(null, "Indian Ocean", null, null, "x"))
    }
    @Test fun blankAlbumAndNonPositiveDurationBecomeNull() {
        val t = TrackInfo.from("Jhini", "Indian Ocean", "  ", 0, "x")!!
        assertNull(t.album)
        assertNull(t.durationMs)
    }
}
```

- [ ] **Step 3: Run it to see it fail**

Run: `./gradlew :app:testDebugUnitTest --tests "com.songtrivia.detect.TrackInfoTest"`
Expected: FAIL, compilation error `Unresolved reference: TrackInfo`.

- [ ] **Step 4: Implement `TrackInfo` and `TrackInfo.from(...)`** in `detect/TrackInfo.kt`, per the interface above.

- [ ] **Step 5: Run the tests**

Run: `./gradlew :app:testDebugUnitTest --tests "com.songtrivia.detect.TrackInfoTest"`
Expected: PASS (4 tests).

- [ ] **Step 6: Commit**

```bash
git add .gitignore android docs
git commit -m "Android project from template, TrackInfo model"
```

---

### Task 2: `SessionPicker`

**Files:**
- Create: `android/app/src/main/java/com/songtrivia/detect/SessionPicker.kt`
- Test: `android/app/src/test/java/com/songtrivia/detect/SessionPickerTest.kt`

**Interfaces:**
- Consumes: `TrackInfo` (Task 1).
- Produces:
  ```kotlin
  data class SessionSnapshot(val track: TrackInfo?, val isPlaying: Boolean, val playingSinceMs: Long?)
  object SessionPicker { fun pick(sessions: List<SessionSnapshot>): SessionSnapshot? }
  ```
  Rule: among sessions with `isPlaying == true` and `track != null`, return the one with the largest `playingSinceMs` (a null value counts as oldest). Return null if there are none.

- [ ] **Step 1: Write the failing test**

```kotlin
class SessionPickerTest {
    private fun t(title: String) = TrackInfo.from(title, "Artist", null, null, "pkg")!!

    @Test fun nothingPlayingGivesNull() {
        assertNull(SessionPicker.pick(listOf(SessionSnapshot(t("A"), false, 100))))
        assertNull(SessionPicker.pick(emptyList()))
    }
    @Test fun singlePlayingSessionIsPicked() {
        val s = SessionSnapshot(t("A"), true, 100)
        assertEquals(s, SessionPicker.pick(listOf(s)))
    }
    @Test fun mostRecentlyStartedPlayingSessionWins() {
        val older = SessionSnapshot(t("A"), true, 100)
        val newer = SessionSnapshot(t("B"), true, 200)
        assertEquals(newer, SessionPicker.pick(listOf(older, newer)))
        assertEquals(newer, SessionPicker.pick(listOf(newer, older)))
    }
    @Test fun playingSessionWithoutTrackIsIgnored() {
        val noTrack = SessionSnapshot(null, true, 300)
        val music = SessionSnapshot(t("A"), true, 100)
        assertEquals(music, SessionPicker.pick(listOf(noTrack, music)))
    }
}
```

- [ ] **Step 2: Run it to see it fail**

Run: `./gradlew :app:testDebugUnitTest --tests "com.songtrivia.detect.SessionPickerTest"`
Expected: FAIL, `Unresolved reference: SessionSnapshot`.

- [ ] **Step 3: Implement `SessionSnapshot` and `SessionPicker.pick`** in `detect/SessionPicker.kt`, per the rule above.

- [ ] **Step 4: Run the tests**

Run: same command. Expected: PASS (4 tests).

- [ ] **Step 5: Commit**

```bash
git add android/app/src
git commit -m "SessionPicker: choose the most recently started playing session"
```

---

### Task 3: `TrackDebouncer`

**Files:**
- Create: `android/app/src/main/java/com/songtrivia/detect/TrackDebouncer.kt`
- Test: `android/app/src/test/java/com/songtrivia/detect/TrackDebouncerTest.kt`

**Interfaces:**
- Consumes: `TrackInfo.key` (Task 1).
- Produces:
  ```kotlin
  class TrackDebouncer(private val thresholdMs: Long = 5_000) {
      fun onState(track: TrackInfo?, isPlaying: Boolean, nowMs: Long)
      fun due(nowMs: Long): TrackInfo?   // returns the track once, when it has played ≥ thresholdMs
  }
  ```
  Rules:
  - A track's timer starts when it begins playing.
  - The timer resets when a different key arrives, or when playback pauses or stops and then resumes.
  - Re-sending the same key while it plays does **not** reset the timer.
  - `due` returns the latest `TrackInfo` object for that key, and marks the key as emitted.
  - A key equal to the last emitted key is never returned again until a different key has been emitted.

- [ ] **Step 1: Write the failing test**

```kotlin
class TrackDebouncerTest {
    private val a = TrackInfo.from("A", "Artist", null, null, "pkg")!!
    private val b = TrackInfo.from("B", "Artist", null, null, "pkg")!!

    @Test fun emitsAfterFiveSecondsOfPlay() {
        val d = TrackDebouncer()
        d.onState(a, true, 0)
        assertNull(d.due(4_999))
        assertEquals(a, d.due(5_000))
    }
    @Test fun sameTrackNeverEmitsTwiceInARow() {
        val d = TrackDebouncer()
        d.onState(a, true, 0); d.due(5_000)
        assertNull(d.due(10_000))
        d.onState(a, false, 300_000); d.onState(a, true, 301_000)   // looped / replayed
        assertNull(d.due(400_000))
    }
    @Test fun skippedTrackIsNeverEmitted() {
        val d = TrackDebouncer()
        d.onState(a, true, 0)
        d.onState(b, true, 3_000)
        assertNull(d.due(5_000))
        assertEquals(b, d.due(8_000))
    }
    @Test fun pauseRestartsTheTimer() {
        val d = TrackDebouncer()
        d.onState(a, true, 0)
        d.onState(a, false, 3_000)
        d.onState(a, true, 4_000)
        assertNull(d.due(8_999))
        assertEquals(a, d.due(9_000))
    }
    @Test fun metadataResendDoesNotResetTimer() {
        val d = TrackDebouncer()
        d.onState(a, true, 0)
        val withAlbum = a.copy(album = "Kandisa")
        d.onState(withAlbum, true, 2_000)
        assertEquals(withAlbum, d.due(5_000))
    }
    @Test fun returningToEarlierTrackEmitsAgain() {
        val d = TrackDebouncer()
        d.onState(a, true, 0);      assertEquals(a, d.due(5_000))
        d.onState(b, true, 6_000);  assertEquals(b, d.due(11_000))
        d.onState(a, true, 12_000); assertEquals(a, d.due(17_000))
    }
    @Test fun nullTrackEmitsNothing() {
        val d = TrackDebouncer()
        d.onState(null, true, 0)
        assertNull(d.due(10_000))
    }
}
```

- [ ] **Step 2: Run it to see it fail**

Run: `./gradlew :app:testDebugUnitTest --tests "com.songtrivia.detect.TrackDebouncerTest"`
Expected: FAIL, `Unresolved reference: TrackDebouncer`.

- [ ] **Step 3: Implement `TrackDebouncer`** in `detect/TrackDebouncer.kt`, per the rules above. Keep three fields: the pending track, the time it started playing (null while paused), and the last emitted key.

- [ ] **Step 4: Run the tests**

Run: same command. Expected: PASS (7 tests).

- [ ] **Step 5: Commit**

```bash
git add android/app/src
git commit -m "TrackDebouncer: emit a track after 5 s of continuous play, once"
```

---

### Task 4: Listener service, media watcher and "Now playing" notification

**Files:**
- Create: `android/app/src/main/java/com/songtrivia/detect/ListenerStatus.kt`
- Create: `android/app/src/main/java/com/songtrivia/detect/MediaWatcher.kt`
- Create: `android/app/src/main/java/com/songtrivia/detect/TriviaListenerService.kt`
- Create: `android/app/src/main/java/com/songtrivia/notify/TriviaNotifier.kt`
- Modify: `android/app/src/main/AndroidManifest.xml`
- Modify: `android/app/src/main/res/values/strings.xml`

**Interfaces:**
- Consumes: `TrackInfo.from`, `SessionSnapshot`, `SessionPicker.pick`, `TrackDebouncer` (Tasks 1–3).
- Produces:
  ```kotlin
  object ListenerStatus {
      val connected: StateFlow<Boolean>          // true between onListenerConnected and onListenerDisconnected
      val nowPlaying: StateFlow<TrackInfo?>      // picked track, updated immediately (no debounce)
      fun setConnected(value: Boolean)
      fun setNowPlaying(track: TrackInfo?)
  }
  class MediaWatcher(
      context: Context, listenerComponent: ComponentName,
      onTrackReady: (TrackInfo) -> Unit,
      clock: () -> Long = SystemClock::elapsedRealtime,
  ) { fun start(); fun stop() }
  class TriviaListenerService : NotificationListenerService()
  class TriviaNotifier(context: Context) {
      fun ensureChannel()
      fun showNowPlaying(track: TrackInfo)   // no-op if POST_NOTIFICATIONS isn't granted
      companion object { const val CHANNEL_ID = "song_trivia"; const val NOTIFICATION_ID = 1001 }
  }
  ```

- [ ] **Step 1: Manifest and strings**

Add `<uses-permission android:name="android.permission.POST_NOTIFICATIONS"/>`. Declare the service:

```xml
<service
    android:name=".detect.TriviaListenerService"
    android:label="@string/listener_label"
    android:permission="android.permission.BIND_NOTIFICATION_LISTENER_SERVICE"
    android:exported="false">
    <intent-filter>
        <action android:name="android.service.notification.NotificationListenerService" />
    </intent-filter>
</service>
```

Strings: `listener_label` = "Song Trivia: song detection", `channel_name` = "Song trivia".

- [ ] **Step 2: Implement `TriviaNotifier`**

- Channel: `CHANNEL_ID`, name `@string/channel_name`, `IMPORTANCE_LOW`.
- Notification:
  - title = `"${track.title} · ${track.artist}"`, text = `"Now playing"`;
  - `setSilent(true)`, `setOnlyAlertOnce(true)`, the template's launcher icon as small icon;
  - content intent opens `MainActivity` (`PendingIntent.FLAG_IMMUTABLE`).
- Post with `NotificationManagerCompat.notify(NOTIFICATION_ID, …)` only after checking the permission with `ContextCompat.checkSelfPermission` (API 33+).

- [ ] **Step 3: Implement `ListenerStatus`** as a singleton backed by `MutableStateFlow`s.

- [ ] **Step 4: Implement `MediaWatcher`**

- `start()`:
  - get `MediaSessionManager`;
  - register `addOnActiveSessionsChangedListener(listener, listenerComponent)`;
  - process `getActiveSessions(listenerComponent)`;
  - for each controller, register a `MediaController.Callback` (`onMetadataChanged`, `onPlaybackStateChanged`, `onSessionDestroyed`).
- Keep `playingSinceMs` per session token: set it to `clock()` when the state becomes `STATE_PLAYING` from any other state, and clear it otherwise.
- On every change:
  - build one `SessionSnapshot` per controller, with the track from `TrackInfo.from(METADATA_KEY_TITLE, METADATA_KEY_ARTIST, METADATA_KEY_ALBUM, METADATA_KEY_DURATION, controller.packageName)`;
  - `picked = SessionPicker.pick(...)`;
  - `ListenerStatus.setNowPlaying(picked?.track)`;
  - `debouncer.onState(picked?.track, picked != null, clock())`;
  - then post a main-thread check after `5_000 + 50` ms that calls `debouncer.due(clock())?.let(onTrackReady)`.
- Replacing a pending check is fine; cancel the old one first.
- `stop()` unregisters every callback and the sessions listener, and removes pending checks.

- [ ] **Step 5: Implement `TriviaListenerService`**

- `onListenerConnected`: `ListenerStatus.setConnected(true)`, `notifier.ensureChannel()`, create and `start()` a `MediaWatcher` whose `onTrackReady` calls `notifier.showNowPlaying`.
- `onListenerDisconnected`: `setConnected(false)` and `watcher.stop()`.
- Do **not** override `onNotificationPosted`.

- [ ] **Step 6: Build and run the unit tests**

Run: `./gradlew :app:assembleDebug :app:testDebugUnitTest`
Expected: BUILD SUCCESSFUL. All 15 earlier tests pass.

- [ ] **Step 7: Check on the S24** (Setup screen comes in Task 5, so grant access by hand)

Run: `./gradlew :app:installDebug`. On the phone, grant access by hand:
- Settings › Notifications › Advanced settings › **Notification access** › turn on Song Trivia;
- Settings › Apps › Song Trivia › Notifications › allow.

Then check each:
- Play a song in Spotify. After about 5 s, a silent "<title> · <artist> / Now playing" notification appears.
- Skip twice quickly: no notification for the skipped tracks.
- Let the same song repeat: no new alert, still one card.
- Pause: the card stays.
- Switch to YouTube Music and play: the card updates to that track after about 5 s.

- [ ] **Step 8: Commit**

```bash
git add android/app/src
git commit -m "Detect playing track via media sessions; post silent Now playing notification"
```

---

### Task 5: Setup screen, Now playing screen, reconnect

**Files:**
- Create: `android/app/src/main/java/com/songtrivia/setup/PermissionState.kt`
- Create: `android/app/src/main/java/com/songtrivia/setup/SetupState.kt`
- Create: `android/app/src/main/java/com/songtrivia/setup/SetupScreen.kt`
- Create: `android/app/src/main/java/com/songtrivia/nowplaying/NowPlayingScreen.kt`
- Modify: `android/app/src/main/java/com/songtrivia/MainActivity.kt`
- Test: `android/app/src/test/java/com/songtrivia/setup/SetupStateTest.kt`

**Interfaces:**
- Consumes: `ListenerStatus.connected`, `ListenerStatus.nowPlaying`, `TriviaListenerService` (Task 4).
- Produces:
  ```kotlin
  object PermissionState {
      fun hasNotificationAccess(context: Context): Boolean   // NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
      fun canPostNotifications(context: Context): Boolean    // true below API 33
      fun isBatteryUnrestricted(context: Context): Boolean   // PowerManager.isIgnoringBatteryOptimizations(packageName)
  }
  data class SetupState(val hasNotificationAccess: Boolean, val canPostNotifications: Boolean, val isBatteryUnrestricted: Boolean) {
      val canContinue: Boolean   // first two true
      val allDone: Boolean       // all three true
  }
  @Composable fun SetupScreen(state: SetupState, onOpenNotificationAccess: () -> Unit,
      onRequestPostNotifications: () -> Unit, onOpenBatterySettings: () -> Unit, onContinue: () -> Unit)
  @Composable fun NowPlayingScreen(track: TrackInfo?, connected: Boolean,
      onReconnect: () -> Unit, onOpenSetup: () -> Unit)
  ```

- [ ] **Step 1: Write the failing test**

```kotlin
class SetupStateTest {
    @Test fun continueNeedsAccessAndNotificationsButNotBattery() {
        assertTrue(SetupState(true, true, false).canContinue)
        assertFalse(SetupState(true, true, false).allDone)
        assertFalse(SetupState(false, true, true).canContinue)
        assertFalse(SetupState(true, false, true).canContinue)
        assertTrue(SetupState(true, true, true).allDone)
    }
}
```

- [ ] **Step 2: Run it to see it fail**

Run: `./gradlew :app:testDebugUnitTest --tests "com.songtrivia.setup.SetupStateTest"`
Expected: FAIL, `Unresolved reference: SetupState`.

- [ ] **Step 3: Implement `SetupState` and `PermissionState`** per the interface. Run the same command. Expected: PASS.

- [ ] **Step 4: Implement `SetupScreen`**

A short intro line, then three steps. Each step shows ✓ when done, or a button when not. Exact copy:
- Intro: "Song Trivia shows a fact about the song you're playing, in any music app. It needs three things:"
- 1 "Let Song Trivia see what's playing", button **Open notification access**. Opens `Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS`. The app never reads your notifications' contents.
- 2 "Allow Song Trivia's notifications", button **Allow**. Uses `rememberLauncherForActivityResult(RequestPermission())` with `POST_NOTIFICATIONS`.
- 3 "Keep it running on Samsung", button **Open battery settings**. Opens `Settings.ACTION_APPLICATION_DETAILS_SETTINGS` for this package. Helper text: "Set Battery to Unrestricted. Then check Settings › Battery › Background usage limits: Song Trivia must not be in Sleeping apps or Deep sleeping apps."
- A **Continue** button, enabled when `state.canContinue`.

- [ ] **Step 5: Implement `NowPlayingScreen` and routing in `MainActivity`**

- **`NowPlayingScreen`:**
  - the track's title (large), then "artist · album", or "Nothing playing" when `track == null`;
  - a status line: "Song detection: connected" or "Song detection: not connected", plus a **Reconnect** button.
  - Reconnect calls `onReconnect`. If `connected` is still false 3 s after tapping, show **Open setup**.
- **`MainActivity`:**
  - Re-read a `SetupState` on every `ON_RESUME`, by observing the lifecycle.
  - Show `SetupScreen` until the user taps Continue with `canContinue` true. After that, show `NowPlayingScreen`, and fall back to Setup if `hasNotificationAccess` becomes false.
  - Collect `ListenerStatus` flows with `collectAsState()`.
  - `onReconnect` calls `NotificationListenerService.requestRebind(ComponentName(this, TriviaListenerService::class.java))`.

- [ ] **Step 6: Check on the S24** (fresh install so permissions reset)

Run: `adb uninstall com.songtrivia; ./gradlew :app:installDebug`, then open the app. Check:
- Setup shows three steps with buttons. Each button lands on the right settings page. Each step turns ✓ on returning.
- Continue is greyed out until steps 1–2 are done.
- After Continue, play a song: Now playing shows title/artist within about 1 s. The notification follows after about 5 s.
- In settings, turn off Notification access for Song Trivia, then return to the app: it shows Setup again.
- Turn access back on, then force-stop the app (Settings › Apps › Song Trivia › Force stop) and reopen it:
  - if the status says "not connected", Reconnect brings it back;
  - if it doesn't within 3 s, Open setup appears.

- [ ] **Step 7: Run all unit tests and commit**

Run: `./gradlew :app:testDebugUnitTest`
Expected: PASS (16 tests).

```bash
git add android/app/src
git commit -m "Setup flow with Samsung battery step; Now playing screen with reconnect"
```
