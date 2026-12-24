# Song Trivia, Plan C: connect the app to the server

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** When a song has played for 5 s, the app asks the live server for trivia, keeps the answer on the phone, and posts the real fact notification with "Another fact" and "Read more". Opening the app shows the song page for the current song, and a History of past songs that works offline. A switch pauses the app. Covers design build-order step 4.

**Architecture:** Pure Kotlin pieces carry the logic and are unit-tested on the JVM:
- `TriviaJson` turns server replies into a `TriviaResult`.
- `FactPicker` applies the 7-day repeat rule.
- `TriviaCoordinator` decides when to post and when to clear.
- `cardContent` and `songPageModel` shape what the screens show.

Android pieces stay thin:
- `HttpTriviaApi` makes the request with `HttpURLConnection`.
- A Room database stores the answers, behind `SongStore`.
- `TriviaNotifier` posts the card, and `AnotherFactReceiver` cycles to the next fact.
- Compose screens show the song page and History.

`TriviaApp` builds each piece once (a hand-written graph, no DI library).

**Tech Stack:** Kotlin, Jetpack Compose, Room 2.8.5 with KSP 2.3.16, `org.json` (built into Android; `org.json:json` for JVM tests), kotlinx-coroutines 1.10.2, JUnit 4, Robolectric 4.18.1 for Room tests, the JDK's built-in `com.sun.net.httpserver` for HTTP tests.

**Spec:** `docs/2026-12-24-song-trivia-design.md` (approved 2026-12-24). Sections 2, 3, 4, 7 ("Phone side") and 8 apply. The server contract is the live code in `server/src/types.ts` (`TriviaResponse`).

**Plans so far:** A (song detection) and B (server) are merged and live. **C (this plan):** build step 4. **D (next):** recent news (a news source on the server plus the app's "Recent news" section) and the portfolio README, build steps 5–6. News is split out because it needs a source whose terms allow this use, checked first.

All paths are relative to the repo root. Run Gradle from `android/` as
`JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" ./gradlew <tasks>` (written **G** below).

## Global Constraints

- Package `com.songtrivia`, minSdk **26**, existing compile/target SDK. Kotlin + Compose. AGP 9 built-in Kotlin: **do not** add `org.jetbrains.kotlin.android`, and never use kapt.
- The server URL and app key come from `android/local.properties` (`trivia.url`, `trivia.appKey`, already filled in), exposed as `BuildConfig.TRIVIA_URL` / `BuildConfig.TRIVIA_APP_KEY`. Nothing secret is committed. If either is blank the app builds and runs with lookups turned off.
- Request: `POST {trivia.url}/v1/trivia`, header `X-App-Key`, JSON `{title, artist, album?, durationMs?}`. Reply statuses: `ready`, `ai_unavailable`, `no_match`, `error` (shapes in `server/src/types.ts`).
- **Only sourced facts (`short`) ever go in the notification.** Unverified facts appear only in the app, under "From the AI's own knowledge (unverified)". If a song has no sourced short facts, no notification is posted.
- **No placeholder notification.** A card only appears once facts are ready. When a new track becomes due, the previous song's card is removed first.
- Notification channel `song_trivia`, `IMPORTANCE_LOW`, silent, single ID `1001`, updated in place. Actions: "Another fact" and "Read more". Tapping the card also opens the song page.
- Facts are ordered song, then album, then artist. The repeat rule (spec §2) works like this:
  - Lead with the song's facts.
  - Then add album and artist facts not shown in the last 7 days.
  - If that leaves nothing, show the single least recently shown fact.
  - Shown times persist in Room.
- Phone cache lifetimes:
  - `ready` counts as fresh for 7 days, `no_match` for 1 day (changed after the final review: the server sends no signal when an answer is degraded, so the phone asks again soon).
  - A weaker reply (`ai_unavailable` or `no_match`) never replaces a stored `ready`: keep it, still stale.
  - `ai_unavailable` is never fresh: ask the server again on the next play.
  - When the server can't be reached, use whatever is cached, even if stale. With nothing cached, skip silently.
- On the song page, an `ai_unavailable` reply shows the Wikipedia sentence **in quotation marks**, credited "Wikipedia" and linked.
- History lists songs with a `ready` or `ai_unavailable` answer, newest play first, read from Room, offline.
- "Recent news" is not shown in this plan (the server sends an empty list until Plan D).
- Pause switch: while paused, no lookups and no cards, and switching it on removes the current card.
- `android.permission.INTERNET` is required (Plan A didn't need it).
- Robolectric tests use `@Config(sdk = [35])`.

## Review Focus

1. **The track changes, or playback stops, while a lookup is in flight.** The old song's facts must not be posted over the new one. *(Test: `TriviaCoordinatorTest.staleLookupIsNotPosted`, Task 8.)*
2. **The server says `ready` but every fact is unverified (`short` is empty).** No notification, and the song page still shows the unverified section. *(Tests: `TriviaCoordinatorTest.readyWithNoSourcedFactsPostsNothing`, Task 8; `SongPageModelTest.unverifiedOnlySongStillHasAPage`, Task 9.)*
3. **No network on the first play of a song.** No crash, no card, nothing cached, and the next play retries. *(Test: `TriviaRepositoryTest.offlineWithNoCacheReturnsNullAndStoresNothing`, Task 6.)*
4. **"Another fact" tapped after Android has killed the app's process.** The receiver must rebuild the list from Room and the intent, not from memory. *(Test: `AnotherFactTest.nextCardComesFromStoreAndIntentIds`, Task 7.)*
5. **`local.properties` without the trivia values,** for example someone cloning the repo. It must build and run with lookups off, not crash. *(Test: `TriviaConfigTest.blankValuesMeanNotConfigured`, Task 1; `TriviaRepositoryTest.notConfiguredUsesCacheOnly`, Task 6.)*

---

### Task 1: Build setup, config and Internet permission

**Files:**
- Modify: `android/gradle/libs.versions.toml`, `android/build.gradle.kts`, `android/app/build.gradle.kts`, `android/app/src/main/AndroidManifest.xml`
- Create: `android/app/src/main/java/com/songtrivia/data/TriviaConfig.kt`
- Test: `android/app/src/test/java/com/songtrivia/data/TriviaConfigTest.kt`

**Interfaces:**
- Produces: `data class TriviaConfig(val url: String, val appKey: String) { val isConfigured: Boolean; companion object { fun fromBuild(): TriviaConfig } }`

- [ ] **Step 1: Add the libraries.** In `libs.versions.toml`, add these versions:

  | Key | Version |
  |---|---|
  | `ksp` | `2.3.16` |
  | `room` | `2.8.5` |
  | `coroutines` | `1.10.2` |
  | `robolectric` | `4.18.1` |
  | `orgJson` | `20261213` |
  | `androidxTestCore` | `1.7.0` |

  Then add library entries `androidx-room-runtime`, `androidx-room-ktx`, `androidx-room-compiler`, `kotlinx-coroutines-android`, `kotlinx-coroutines-test`, `robolectric`, `org-json`, `androidx-test-core`, and plugin `ksp = { id = "com.google.devtools.ksp", version.ref = "ksp" }`.

  Root `build.gradle.kts`: `alias(libs.plugins.ksp) apply false`. App `build.gradle.kts`:
  - Apply `alias(libs.plugins.ksp)`.
  - Dependencies:
    - `implementation`: room-runtime, room-ktx, coroutines-android
    - `ksp`: room-compiler
    - `testImplementation`: coroutines-test, robolectric, org-json, androidx-test-core
  - `testOptions { unitTests.isIncludeAndroidResources = true }`
  - `buildFeatures { buildConfig = true }`

- [ ] **Step 2: Expose the config.** In `android/app/build.gradle.kts`, read `rootProject.file("local.properties")` with `java.util.Properties` (missing file → empty). Add `buildConfigField("String", "TRIVIA_URL", "\"<trivia.url or empty>\"")` and the same for `TRIVIA_APP_KEY` from `trivia.appKey`, inside `defaultConfig`.

- [ ] **Step 3: Manifest.** Add `<uses-permission android:name="android.permission.INTERNET" />`.

- [ ] **Step 4: Write the failing test**

```kotlin
class TriviaConfigTest {
    @Test fun blankValuesMeanNotConfigured() {
        assertFalse(TriviaConfig("", "k").isConfigured)
        assertFalse(TriviaConfig("https://x", " ").isConfigured)
        assertTrue(TriviaConfig("https://x", "k").isConfigured)
    }
    @Test fun trailingSlashIsDropped() {
        assertEquals("https://x", TriviaConfig("https://x/", "k").url)
    }
}
```

- [ ] **Step 5: Run it.** `G testDebugUnitTest --tests '*TriviaConfigTest*'`. Expected: compilation FAILS (`TriviaConfig` unresolved). If it fails earlier, during Gradle sync or KSP setup, stop and read the error. Do not switch to kapt or add the kotlin-android plugin. Record a ruling.

- [ ] **Step 6: Implement `TriviaConfig`** in `data/TriviaConfig.kt`. The constructor trims both values and drops one trailing `/` from `url`. `fromBuild()` reads `BuildConfig`.

- [ ] **Step 7: Verify.** `G testDebugUnitTest assembleDebug`. Expected: BUILD SUCCESSFUL, all tests pass (25 old + 2 new). `grep -c TRIVIA_APP_KEY app/build/generated/source/buildConfig/debug/com/songtrivia/BuildConfig.java` prints `1`. Do not print the file.

- [ ] **Step 8: Commit.** `git add android/gradle/libs.versions.toml android/build.gradle.kts android/app/build.gradle.kts android/app/src/main/AndroidManifest.xml android/app/src/main/java/com/songtrivia/data/TriviaConfig.kt android/app/src/test/java/com/songtrivia/data/TriviaConfigTest.kt && git commit -m "Add Room, test libraries, Internet permission and server config"`. Check `git status` shows no `local.properties`.

### Task 2: Server reply model and JSON

**Files:**
- Create: `android/app/src/main/java/com/songtrivia/data/TriviaModels.kt`, `android/app/src/main/java/com/songtrivia/data/TriviaJson.kt`
- Test: `android/app/src/test/java/com/songtrivia/data/TriviaJsonTest.kt`

**Interfaces:**
- Consumes: `TrackInfo` (Plan A).
- Produces:
  ```kotlin
  enum class About { SONG, ALBUM, ARTIST }              // wire: "song" | "album" | "artist"
  data class SourceRef(val name: String, val url: String)
  data class Fact(val text: String, val about: About, val source: SourceRef?)   // source == null → unverified
  data class Quote(val text: String, val source: SourceRef)
  data class SongMeta(val title: String, val artist: String, val album: String?, val year: Int?)
  sealed interface TriviaResult {
      data class Ready(val song: SongMeta, val short: List<Fact>, val deep: List<Fact>, val unverified: List<Fact>) : TriviaResult
      data class AiUnavailable(val song: SongMeta, val quote: Quote?) : TriviaResult
      data object NoMatch : TriviaResult
      data class Error(val message: String) : TriviaResult
  }
  object TriviaJson {
      fun requestBody(track: TrackInfo): String
      fun parse(body: String): TriviaResult
  }
  ```
  `deep` is flattened in song, album, artist order. Each fact keeps its `about`.

- [ ] **Step 1: Write the failing tests** (`TriviaJsonTest`, JVM, using `org.json:json`):

```kotlin
private val ready = """{"status":"ready","song":{"title":"Kandisa","artist":"Indian Ocean","album":"Kandisa","year":2000,"mbid":"x"},
  "short":[{"text":"S1","about":"song","source":{"name":"Wikipedia","url":"https://w/1"}}],
  "deep":{"song":[{"text":"D1","about":"song","source":{"name":"Wikipedia","url":"https://w/1"}}],"album":[],
          "artist":[{"text":"D2","about":"artist","source":{"name":"MusicBrainz","url":"https://m/2"}}]},
  "unverified":[{"text":"U1","about":"album"}],"news":[],"generatedAt":"2026-12-24T22:00:00Z"}"""

@Test fun parsesReady() {
    val r = TriviaJson.parse(ready) as TriviaResult.Ready
    assertEquals(SongMeta("Kandisa", "Indian Ocean", "Kandisa", 2000), r.song)
    assertEquals(listOf(Fact("S1", About.SONG, SourceRef("Wikipedia", "https://w/1"))), r.short)
    assertEquals(listOf("D1", "D2"), r.deep.map { it.text })
    assertEquals(About.ARTIST, r.deep[1].about)
    assertEquals(listOf(Fact("U1", About.ALBUM, null)), r.unverified)
}
@Test fun parsesAiUnavailableWithAndWithoutQuote() {
    val a = TriviaJson.parse("""{"status":"ai_unavailable","song":{"title":"T","artist":"A"},
        "quote":{"text":"Q.","source":{"name":"Wikipedia","url":"https://w"}}}""") as TriviaResult.AiUnavailable
    assertEquals(Quote("Q.", SourceRef("Wikipedia", "https://w")), a.quote)
    assertEquals(SongMeta("T", "A", null, null), a.song)
    assertNull((TriviaJson.parse("""{"status":"ai_unavailable","song":{"title":"T","artist":"A"},"quote":null}""")
        as TriviaResult.AiUnavailable).quote)
}
@Test fun parsesNoMatchAndError() {
    assertEquals(TriviaResult.NoMatch, TriviaJson.parse("""{"status":"no_match"}"""))
    assertEquals(TriviaResult.Error("internal"), TriviaJson.parse("""{"status":"error","message":"internal"}"""))
}
@Test fun junkIsAnErrorNotACrash() {
    assertTrue(TriviaJson.parse("<html>") is TriviaResult.Error)
    assertTrue(TriviaJson.parse("""{"status":"later"}""") is TriviaResult.Error)
    // A malformed fact is skipped; the rest survive.
    val r = TriviaJson.parse(ready.replace("""[{"text":"S1"""", """[{"about":"song"},{"text":"S1"""")) as TriviaResult.Ready
    assertEquals(1, r.short.size)
}
@Test fun requestBodyOmitsMissingFields() {
    val t = TrackInfo.from("Kandisa", "Indian Ocean", null, null, "pkg")!!
    val o = JSONObject(TriviaJson.requestBody(t))
    assertEquals("Kandisa", o.getString("title")); assertEquals("Indian Ocean", o.getString("artist"))
    assertFalse(o.has("album")); assertFalse(o.has("durationMs"))
    val full = JSONObject(TriviaJson.requestBody(TrackInfo.from("K", "I", "Alb", 412_000, "pkg")!!))
    assertEquals("Alb", full.getString("album")); assertEquals(412_000L, full.getLong("durationMs"))
}
```

- [ ] **Step 2: Run it.** `G testDebugUnitTest --tests '*TriviaJsonTest*'`. Expected: FAIL (unresolved references).
- [ ] **Step 3: Implement** with `org.json.JSONObject`/`JSONArray`. Use `optString`/`optJSONObject` so that a missing optional field becomes null. Any `JSONException` → `Error("bad reply")`. An unknown status → `Error("unknown status <s>")`. A fact with no `text` or an unknown `about` is skipped.
- [ ] **Step 4: Run it.** Same command. Expected: PASS (5 tests).
- [ ] **Step 5: Commit.** `git commit -m "Parse server replies into TriviaResult"` (both main files and the test).

### Task 3: HTTP client

**Files:**
- Create: `android/app/src/main/java/com/songtrivia/data/TriviaApi.kt`
- Test: `android/app/src/test/java/com/songtrivia/data/HttpTriviaApiTest.kt`

**Interfaces:**
- Consumes: `TriviaJson`, `TriviaConfig`.
- Produces:
  ```kotlin
  fun interface TriviaApi { suspend fun fetch(track: TrackInfo): TriviaResult }   // throws java.io.IOException when the server can't be reached
  class HttpTriviaApi(private val config: TriviaConfig, private val timeoutMs: Int = 30_000) : TriviaApi
  ```

- [ ] **Step 1: Write the failing tests.** Start a `com.sun.net.httpserver.HttpServer` on port 0 in `@Before`, stop it in `@After`. A handler records the method, path, `X-App-Key` and body, and answers with a status and body set per test.

```kotlin
@Test fun postsJsonWithKeyAndParsesReply() = runTest {
    reply(200, """{"status":"no_match"}""")
    val r = HttpTriviaApi(TriviaConfig(base, "secret")).fetch(track)
    assertEquals(TriviaResult.NoMatch, r)
    assertEquals("POST", seen.method); assertEquals("/v1/trivia", seen.path); assertEquals("secret", seen.key)
    assertEquals("Kandisa", JSONObject(seen.body).getString("title"))
}
@Test fun unauthorizedIsAnError() = runTest {
    reply(401, """{"status":"error","message":"unauthorized"}""")
    assertEquals(TriviaResult.Error("unauthorized"), HttpTriviaApi(TriviaConfig(base, "bad")).fetch(track))
}
@Test fun nonJsonServerErrorIsAnError() = runTest {
    reply(502, "Bad gateway")
    assertTrue(HttpTriviaApi(TriviaConfig(base, "k")).fetch(track) is TriviaResult.Error)
}
@Test(expected = IOException::class) fun unreachableServerThrowsIOException() = runTest {
    server.stop(0)
    HttpTriviaApi(TriviaConfig(base, "k"), timeoutMs = 2_000).fetch(track)
}
```

- [ ] **Step 2: Run it.** `G testDebugUnitTest --tests '*HttpTriviaApiTest*'`. Expected: FAIL (unresolved).
- [ ] **Step 3: Implement.**
  - Request: `withContext(Dispatchers.IO)`, `HttpURLConnection`, POST, `Content-Type: application/json`, `X-App-Key`, with connect and read timeouts set to `timeoutMs`.
  - Read the body from `inputStream`, or from `errorStream` when the status is 400 or above. Pass it to `TriviaJson.parse`.
  - A body that isn't JSON → `Error("HTTP <code>")`.
  - Never log the key or the URL.
- [ ] **Step 4: Run it.** Same command. Expected: PASS (4 tests).
- [ ] **Step 5: Commit.** `git commit -m "Call the trivia server over HTTPS"`.

### Task 4: Room store

**Files:**
- Create: `android/app/src/main/java/com/songtrivia/data/db/TriviaDatabase.kt` (entities, DAO, database), `android/app/src/main/java/com/songtrivia/data/SongStore.kt`
- Test: `android/app/src/test/java/com/songtrivia/data/SongStoreTest.kt` (Robolectric)

**Interfaces:**
- Consumes: Task 2 models.
- Produces:
  ```kotlin
  @Entity(tableName = "songs") data class SongRow(@PrimaryKey val key: String, val title: String, val artist: String,
      val album: String?, val year: Int?, val status: String /* ready | ai_unavailable | no_match */,
      val quoteText: String?, val quoteName: String?, val quoteUrl: String?, val fetchedAt: Long, val lastPlayedAt: Long)
  @Entity(tableName = "facts", indices = [Index("songKey")]) data class FactRow(@PrimaryKey(autoGenerate = true) val id: Long = 0,
      val songKey: String, val kind: String /* short | deep | unverified */, val about: String, val text: String,
      val sourceName: String?, val sourceUrl: String?, val position: Int)
  @Entity(tableName = "shown") data class ShownRow(@PrimaryKey val factId: String, val lastShownAt: Long)
  @Database(entities = [SongRow::class, FactRow::class, ShownRow::class], version = 1, exportSchema = false)
  abstract class TriviaDatabase : RoomDatabase() { abstract fun dao(): TriviaDao
      companion object { fun open(context: Context): TriviaDatabase /* file "trivia.db", single instance */ } }

  data class CachedSong(val key: String, val result: TriviaResult, val fetchedAt: Long, val lastPlayedAt: Long)
  class SongStore(private val dao: TriviaDao) {
      suspend fun save(key: String, result: TriviaResult, nowMs: Long)   // Ready / AiUnavailable / NoMatch; Error is ignored
      suspend fun cached(key: String): CachedSong?
      suspend fun touch(key: String, nowMs: Long)                       // lastPlayedAt = now
      fun song(key: String): Flow<CachedSong?>
      fun history(): Flow<List<SongRow>>                                // ready + ai_unavailable, newest lastPlayedAt first
      suspend fun lastShown(factIds: List<String>): Map<String, Long>
      suspend fun markShown(factId: String, nowMs: Long)
  }
  ```
  `save` replaces the song's row and **all** its fact rows in one `@Transaction`, with `fetchedAt = lastPlayedAt = nowMs`. A `NoMatch` row has an empty title and artist (it only remembers "nothing found"; History leaves it out).

- [ ] **Step 1: Write the failing tests** (`@RunWith(RobolectricTestRunner::class) @Config(sdk = [35])`, with an in-memory database via `Room.inMemoryDatabaseBuilder(...).allowMainThreadQueries()`):

```kotlin
@Test fun savesAndRebuildsReady() = runTest {
    store.save("io|kandisa", readyResult, nowMs = 1_000)
    val c = store.cached("io|kandisa")!!
    assertEquals(readyResult, c.result)          // same facts, same order, sources kept, unverified kept
    assertEquals(1_000, c.fetchedAt)
}
@Test fun resavingReplacesOldFacts() = runTest {
    store.save("k", readyResult, 1); store.save("k", readyResult.copy(short = emptyList()), 2)
    assertEquals(emptyList<Fact>(), (store.cached("k")!!.result as TriviaResult.Ready).short)
}
@Test fun aiUnavailableKeepsTheQuote() = runTest {
    val a = TriviaResult.AiUnavailable(SongMeta("T", "A", null, null), Quote("Q.", SourceRef("Wikipedia", "https://w")))
    store.save("k", a, 5); assertEquals(a, store.cached("k")!!.result)
}
@Test fun errorIsNotStored() = runTest {
    store.save("k", TriviaResult.Error("x"), 5); assertNull(store.cached("k"))
}
@Test fun historyIsNewestFirstAndSkipsNoMatch() = runTest {
    store.save("old", readyResult, 1); store.save("new", readyResult, 2); store.save("pod", TriviaResult.NoMatch, 3)
    store.touch("old", 9)
    assertEquals(listOf("old", "new"), store.history().first().map { it.key })
}
@Test fun shownTimesPersist() = runTest {
    store.markShown("artist|x", 10); store.markShown("artist|x", 20)
    assertEquals(mapOf("artist|x" to 20L), store.lastShown(listOf("artist|x", "song|y")))
}
```
(`readyResult` is a `Ready` with two short facts, one deep fact per kind, and one unverified fact.)

- [ ] **Step 2: Run it.** `G testDebugUnitTest --tests '*SongStoreTest*'`. Expected: FAIL (unresolved).
- [ ] **Step 3: Implement** the entities, a `TriviaDao` (with `@Upsert` or `@Insert(onConflict = REPLACE)`, `@Query` for each read, `Flow` returns for `song`/`history`) and `SongStore` (mapping rows ↔ models, `position` keeping the order).
- [ ] **Step 4: Run it.** Same command. Expected: PASS (6 tests). Then `G testDebugUnitTest` → all green.
- [ ] **Step 5: Commit.** `git commit -m "Store songs, facts and shown times in Room"`.

### Task 5: Repeat rule (FactPicker)

**Files:**
- Create: `android/app/src/main/java/com/songtrivia/notify/FactPicker.kt`
- Test: `android/app/src/test/java/com/songtrivia/notify/FactPickerTest.kt`

**Interfaces:**
- Produces:
  ```kotlin
  object FactPicker {
      const val REPEAT_WINDOW_MS = 7L * 24 * 60 * 60 * 1000
      fun factId(f: Fact): String                    // "${about.name.lowercase()}|${text}"
      fun order(short: List<Fact>, lastShown: Map<String, Long>, nowMs: Long): List<Fact>
  }
  ```

- [ ] **Step 1: Write the failing tests:**

```kotlin
private val day = 24 * 60 * 60 * 1000L
private val s1 = Fact("s1", About.SONG, src); private val al = Fact("al", About.ALBUM, src); private val ar = Fact("ar", About.ARTIST, src)
private val now = 100 * day

@Test fun songFactsLeadThenUnseenAlbumAndArtistFacts() =
    assertEquals(listOf(s1, al, ar), FactPicker.order(listOf(s1, al, ar), emptyMap(), now))
@Test fun songFactsStayEvenIfShownRecently() =
    assertEquals(listOf(s1), FactPicker.order(listOf(s1, al), mapOf("song|s1" to now - day, "album|al" to now - day), now))
@Test fun albumAndArtistFactsShownInTheLast7DaysAreSkipped() =
    assertEquals(listOf(ar), FactPicker.order(listOf(al, ar), mapOf("album|al" to now - 6 * day, "artist|ar" to now - 8 * day), now))
@Test fun allRecentlyShownFallsBackToTheLeastRecentlyShownOne() =
    assertEquals(listOf(al), FactPicker.order(listOf(al, ar), mapOf("album|al" to now - 5 * day, "artist|ar" to now - day), now))
@Test fun noFactsMeansNothing() = assertEquals(emptyList<Fact>(), FactPicker.order(emptyList(), emptyMap(), now))
```

- [ ] **Step 2: Run it.** `G testDebugUnitTest --tests '*FactPickerTest*'`. Expected: FAIL.
- [ ] **Step 3: Implement** `order` exactly as the spec rule above. A fact never shown counts as "not shown in 7 days".
- [ ] **Step 4: Run it.** Expected: PASS (5 tests).
- [ ] **Step 5: Commit.** `git commit -m "Pick which facts to show, skipping recent repeats"`.

### Task 6: Repository (cache rules)

**Files:**
- Create: `android/app/src/main/java/com/songtrivia/data/TriviaRepository.kt`
- Test: `android/app/src/test/java/com/songtrivia/data/TriviaRepositoryTest.kt` (Robolectric, real in-memory store, fake `TriviaApi`)

**Interfaces:**
- Consumes: `SongStore`, `TriviaApi`, `TrackInfo.key`.
- Produces: `class TriviaRepository(private val store: SongStore, private val api: TriviaApi?, private val now: () -> Long) { suspend fun lookup(track: TrackInfo): TriviaResult? }`. `api == null` means not configured. `null` means there is nothing to show.

Rules, in order:
1. A fresh cached `ready` (under 7 days) → `touch`, return it without calling the server.
2. A fresh cached `no_match` (under 1 day) → return `NoMatch`.
3. If `api` is null → return the cached result if there is one, else null.
4. Call the server:
   - `Ready`, `AiUnavailable` or `NoMatch` → `save` and return it.
   - `Error`, or an `IOException` → return the cached `Ready`/`AiUnavailable` if there is one (and `touch` it), else null. Store nothing.

- [ ] **Step 1: Write the failing tests:**

```kotlin
@Test fun freshReadyComesFromThePhoneWithoutCallingTheServer()       // api call count 0; lastPlayedAt updated
@Test fun staleReadyIsRefreshedFromTheServer()                       // fetchedAt 31 days ago → api called, new result saved
@Test fun aiUnavailableIsAlwaysRetried()                             // cached ai_unavailable 1 min old → api called
@Test fun freshNoMatchSkipsTheServer()                               // 6 days → NoMatch, 0 calls; 8 days → 1 call
@Test fun offlineWithNoCacheReturnsNullAndStoresNothing()            // api throws IOException → null; store.cached == null
@Test fun offlineWithCacheReturnsTheCachedAnswer()                   // stale ready + IOException → that ready
@Test fun serverErrorDoesNotOverwriteAGoodAnswer()                   // stale ready + Error → returns ready; row unchanged
@Test fun notConfiguredUsesCacheOnly()                               // api = null: cached ready → it; nothing cached → null
```
Write each with real assertions, using a counting fake: `var calls = 0; val api = TriviaApi { calls++; next() }`, where `next()` returns the value or throws the exception the test sets. Each test's comment gives its exact setup and expected values.

- [ ] **Step 2: Run it.** `G testDebugUnitTest --tests '*TriviaRepositoryTest*'`. Expected: FAIL.
- [ ] **Step 3: Implement** the rules above. Constants: `READY_FRESH_MS = 7 days`, `NO_MATCH_FRESH_MS = 1 day`.
- [ ] **Step 4: Run it.** Expected: PASS (8 tests).
- [ ] **Step 5: Commit.** `git commit -m "Look up trivia: phone cache first, then the server"`.

### Task 7: The fact notification and "Another fact"

**Files:**
- Create: `android/app/src/main/java/com/songtrivia/notify/CardContent.kt`, `android/app/src/main/java/com/songtrivia/notify/AnotherFactReceiver.kt`, `android/app/src/main/java/com/songtrivia/TriviaApp.kt`
- Modify: `android/app/src/main/java/com/songtrivia/notify/TriviaNotifier.kt`, `android/app/src/main/AndroidManifest.xml` (receiver, and `android:name=".TriviaApp"` on `<application>`), `android/app/src/main/res/values/strings.xml`
- Test: `android/app/src/test/java/com/songtrivia/notify/CardContentTest.kt`, `android/app/src/test/java/com/songtrivia/notify/AnotherFactTest.kt` (Robolectric)

**Interfaces:**
- Consumes: `FactPicker.factId`, `SongStore`.
- Produces:
  ```kotlin
  data class CardContent(val title: String, val text: String, val showAnother: Boolean, val index: Int, val nextIndex: Int)
  fun cardContent(song: SongMeta, facts: List<Fact>, index: Int): CardContent     // title "Title · Artist"; index wraps; showAnother = facts.size > 1
  // TriviaNotifier gains:
  fun showFact(songKey: String, song: SongMeta, factIds: List<String>, facts: List<Fact>, index: Int)
  // AnotherFactReceiver: extras EXTRA_SONG_KEY (String), EXTRA_FACT_IDS (ArrayList<String>), EXTRA_INDEX (Int)
  suspend fun nextCard(store: SongStore, songKey: String, factIds: List<String>, index: Int): Pair<SongMeta, List<Fact>>?   // top-level, in AnotherFactReceiver.kt
  class AppGraph(context: Context) { val store: SongStore }            // Task 8 adds config, repository, settings
  class TriviaApp : Application() { lateinit var graph: AppGraph }     // graph built in onCreate; receiver reads (context.applicationContext as TriviaApp).graph
  ```
  `MainActivity.EXTRA_SONG_KEY` is the extra that opens a song page. Its constant lives in `MainActivity`'s companion, added here.

- [ ] **Step 1: Write the failing tests.**

```kotlin
// CardContentTest
@Test fun titleAndFirstFact() {
    val c = cardContent(SongMeta("Kandisa", "Indian Ocean", null, null), listOf(f1, f2), 0)
    assertEquals("Kandisa · Indian Ocean", c.title); assertEquals(f1.text, c.text); assertTrue(c.showAnother); assertEquals(1, c.nextIndex)
}
@Test fun indexWraps() = assertEquals(f1.text, cardContent(song, listOf(f1, f2), 2).text)
@Test fun oneFactHasNoAnotherButton() = assertFalse(cardContent(song, listOf(f1), 0).showAnother)

// AnotherFactTest (Robolectric): the process may have died, so everything comes from Room + intent ids
@Test fun nextCardComesFromStoreAndIntentIds() = runTest {
    store.save("k", readyWith(short = listOf(f1, f2, f3)), 1)
    val (song, facts) = nextCard(store, "k", listOf(FactPicker.factId(f3), FactPicker.factId(f1)), 1)!!
    assertEquals("Kandisa", song.title); assertEquals(listOf(f3, f1), facts)
}
@Test fun unknownSongGivesNull() = runTest { assertNull(nextCard(store, "missing", listOf("song|x"), 0)) }
```

- [ ] **Step 2: Run it.** `G testDebugUnitTest --tests '*CardContentTest*' --tests '*AnotherFactTest*'`. Expected: FAIL.
- [ ] **Step 3: Implement.**
  - **`cardContent`.** Implement as specified above.
  - **`nextCard`.** Read `store.cached(songKey)` and require `Ready`. Map the ids to its `short` facts, in id order, dropping ids it no longer has. Return null if none are left.
  - **`TriviaNotifier.showFact`.**
    - Style: `BigTextStyle` with the fact, silent, `setOnlyAlertOnce(true)`, ID 1001.
    - Opening the app: the content intent and the "Read more" action both open `MainActivity` with `EXTRA_SONG_KEY`. Use `PendingIntent.FLAG_IMMUTABLE`, and request code `songKey.hashCode()` so the extras update.
    - "Another fact" action (only when `showAnother`): a broadcast `PendingIntent` to `AnotherFactReceiver` carrying `songKey`, `factIds` and `nextIndex`.
  - **`AnotherFactReceiver.onReceive`.** Call `goAsync()`. On `Dispatchers.IO`:
    1. Call `nextCard`.
    2. If it returns a card, `showFact` at the requested index and `markShown` that fact.
    3. Call `finish()`.

    Register it in the manifest with `android:exported="false"`.
  - **Old code.** Remove `showNowPlaying` (spec: no placeholder card). Add the strings `another_fact` = "Another fact" and `read_more` = "Read more".
- [ ] **Step 4: Run it.** Expected: PASS (5 tests). Then run `G testDebugUnitTest assembleDebug`. `TriviaListenerService` still references `showNowPlaying`. Point it at a no-op for now: `onTrackReady = { }`. Task 8 wires the real thing. Expected: green.
- [ ] **Step 5: Commit.** `git commit -m "Post the fact card with Another fact and Read more"`.

### Task 8: Coordinator, pause switch and wiring

**Files:**
- Create: `android/app/src/main/java/com/songtrivia/AppSettings.kt`, `android/app/src/main/java/com/songtrivia/notify/TriviaCoordinator.kt`
- Modify: `android/app/src/main/java/com/songtrivia/TriviaApp.kt` (from Task 7), `android/app/src/main/java/com/songtrivia/detect/TriviaListenerService.kt`
- Test: `android/app/src/test/java/com/songtrivia/notify/TriviaCoordinatorTest.kt`

**Interfaces:**
- Consumes: `TriviaRepository.lookup`, `SongStore.lastShown/markShown`, `FactPicker`, `TriviaNotifier.showFact/clear`.
- Produces:
  ```kotlin
  interface Card { fun show(songKey: String, song: SongMeta, factIds: List<String>, facts: List<Fact>, index: Int); fun clear() }
  class TriviaCoordinator(
      private val lookup: suspend (TrackInfo) -> TriviaResult?,
      private val lastShown: suspend (List<String>) -> Map<String, Long>,
      private val markShown: suspend (String) -> Unit,
      private val card: Card,
      private val isPaused: () -> Boolean,
      private val now: () -> Long,
  ) {
      suspend fun onTrackReady(track: TrackInfo)
      fun onPlaybackStopped()
  }
  class AppSettings(context: Context) { val paused: StateFlow<Boolean>; fun setPaused(value: Boolean) }   // SharedPreferences "settings", key "paused"
  // AppGraph (Task 7) gains: val config: TriviaConfig; val repository: TriviaRepository; val settings: AppSettings
  ```
  `onTrackReady`:
  1. If paused, stop here.
  2. Bump a generation counter and clear the card (the old song's card).
  3. Call `lookup`.
  4. If the generation changed meanwhile, stop.
  5. If the result is `Ready` with any `short` facts, `order` them, `show` index 0, and `markShown` the first fact.

  `onPlaybackStopped`: bump the generation and clear the card.

- [ ] **Step 1: Write the failing tests** (`runTest`, fakes recording calls):

```kotlin
@Test fun readyPostsOrderedFactsAndMarksTheFirstShown()      // shows [s1, al]; markShown("song|s1")
@Test fun readyWithNoSourcedFactsPostsNothing()               // Ready(short = []) → no show; clear was called
@Test fun noMatchAiUnavailableAndNullPostNothing()            // three results → show never called
@Test fun newTrackClearsTheOldCardFirst()                     // clear() happens before lookup starts
@Test fun staleLookupIsNotPosted() = runTest {
    val gate = CompletableDeferred<TriviaResult?>()
    val c = coordinator(lookup = { gate.await() })
    val job = launch { c.onTrackReady(trackA) }
    runCurrent(); c.onPlaybackStopped()            // stopped while the server was still answering
    gate.complete(readyA); job.join()
    assertTrue(card.shown.isEmpty())
}
@Test fun pausedDoesNothing()                                  // isPaused = true → lookup never called, nothing shown
```
Give each one-liner test its real setup and assertions, as its comment says.

- [ ] **Step 2: Run it.** `G testDebugUnitTest --tests '*TriviaCoordinatorTest*'`. Expected: FAIL.
- [ ] **Step 3: Implement** `TriviaCoordinator` and `AppSettings`, and extend `AppGraph`.
  - **`AppGraph`.** Build `HttpTriviaApi` only when `config.isConfigured`, else pass `null`.
  - **`TriviaListenerService`.** Hold a `CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)`, cancelled in `onListenerDisconnected`. `onTrackReady` launches `coordinator.onTrackReady(track)`. `onPlaybackStopped = coordinator::onPlaybackStopped`.
  - **The notifier.** Adapt `TriviaNotifier` to `Card`.
  - **The pause switch.** When `settings.paused` turns on, call `card.clear()`. Collect the flow in the service scope.
- [ ] **Step 4: Run it.** Expected: PASS (6 tests). `G testDebugUnitTest assembleDebug` → green.
- [ ] **Step 5: Commit.** `git commit -m "Look up trivia when a song is ready and post the card"`.

### Task 9: Song page

**Files:**
- Create: `android/app/src/main/java/com/songtrivia/songpage/SongPageModel.kt`, `android/app/src/main/java/com/songtrivia/songpage/SongPage.kt`
- Modify: `android/app/src/main/java/com/songtrivia/nowplaying/NowPlayingScreen.kt`
- Test: `android/app/src/test/java/com/songtrivia/songpage/SongPageModelTest.kt`

**Interfaces:**
- Consumes: `CachedSong`, `SongStore.song(key)`, `ListenerStatus.nowPlaying`.
- Produces:
  ```kotlin
  data class Section(val title: String, val facts: List<Fact>)
  data class SongPageModel(val heading: String, val subtitle: String, val sections: List<Section>,
      val unverified: List<Fact>, val quote: Quote?, val notice: String?)
  fun songPageModel(cached: CachedSong): SongPageModel
  @Composable fun SongPage(model: SongPageModel, onOpenLink: (String) -> Unit)
  ```
  Rules:
  - **Heading and subtitle.** `heading` = song title. `subtitle` = "Artist · Album (Year)", leaving out any missing part.
  - **Sections.** "About the song", "About the album" and "About the artist", in that order. Each section holds that kind's `short` facts, then its `deep` facts, with duplicate texts removed. Sections with no facts are left out.
  - **Unverified.** `unverified` is listed under the heading "From the AI's own knowledge (unverified)".
  - **`AiUnavailable`.** `quote` is set, with no sections. `notice` = "Trivia will be written the next time this song plays."
  - **`NoMatch`.** `notice` = "No trivia found for this song."
  - **`SongPage` drawing.**
    - Each sourced fact gets a small source label that calls `onOpenLink(url)`.
    - The quote is drawn as `“text”` followed by "— Wikipedia", which is the link.
    - No "Recent news" section.

- [ ] **Step 1: Write the failing tests:**

```kotlin
@Test fun groupsFactsSongAlbumArtistAndDedupes()   // short s1 (song) + deep s1 (song, same text) + deep d2 (artist) → sections "About the song"[s1], "About the artist"[d2]
@Test fun subtitleSkipsMissingParts() { assertEquals("Indian Ocean · Kandisa (2000)", ...); assertEquals("Indian Ocean", ...) }
@Test fun unverifiedOnlySongStillHasAPage()        // Ready(short=[], deep=[], unverified=[u]) → sections empty, unverified [u], notice null
@Test fun aiUnavailableShowsTheQuote()             // quote kept, notice "Trivia will be written the next time this song plays."
@Test fun noMatchSaysSo()                          // notice "No trivia found for this song."
```
Give each test its real setup and assertions, as its comment says.

- [ ] **Step 2: Run it.** `G testDebugUnitTest --tests '*SongPageModelTest*'`. Expected: FAIL.
- [ ] **Step 3: Implement** `songPageModel` and the `SongPage` composable (Material 3, a scrollable `Column`; links open through `Intent.ACTION_VIEW`). On `NowPlayingScreen`, add a `cached: CachedSong?` parameter:
  - When it's non-null, show `SongPage` under the status line.
  - When the track is playing but nothing is cached, show "Looking up trivia…".
  - When `BuildConfig` isn't configured, show "Server not set up: see README". It's text only, and never a notification.

  `MainActivity` gets the `cached` value from `graph.store.song(track.key)`, inside a `collectAsState` keyed on the track.
- [ ] **Step 4: Run it.** Expected: PASS (5 tests). `G testDebugUnitTest assembleDebug` → green.
- [ ] **Step 5: Commit.** `git commit -m "Show the song page for the current song"`.

### Task 10: History, navigation and settings

**Files:**
- Create: `android/app/src/main/java/com/songtrivia/history/HistoryScreen.kt`, `android/app/src/main/java/com/songtrivia/Navigation.kt`
- Modify: `android/app/src/main/java/com/songtrivia/MainActivity.kt`, `android/app/src/main/java/com/songtrivia/nowplaying/NowPlayingScreen.kt`
- Test: `android/app/src/test/java/com/songtrivia/NavigationTest.kt`

**Interfaces:**
- Produces:
  ```kotlin
  sealed interface Screen { data object NowPlaying : Screen; data object History : Screen; data class Song(val key: String) : Screen }
  fun screenForIntent(songKey: String?): Screen        // blank or null → NowPlaying
  @Composable fun HistoryScreen(rows: List<SongRow>, onOpen: (String) -> Unit)
  ```
  The `MainActivity` changes:
  - **Navigation.** Hold `screen` in `rememberSaveable` state. Set it from `intent` in `onCreate`, and again in `onNewIntent` (call `setIntent`). Add a bottom bar with "Now playing" and "History".
  - **Song screen.** `Screen.Song(key)` shows `SongPage` from `store.song(key)`. `BackHandler` returns to the previous tab.
  - **History.** Rows show title · artist and the play date, newest first. When there are none, show "Songs you play will appear here."
  - **Settings, at the bottom of Now playing.** Add a "Pause Song Trivia" switch bound to `settings.paused`. Keep the existing setup link as "Setup", always visible.

- [ ] **Step 1: Write the failing test:**

```kotlin
@Test fun notificationSongKeyOpensThatSong() = assertEquals(Screen.Song("io|kandisa"), screenForIntent("io|kandisa"))
@Test fun noKeyOpensNowPlaying() { assertEquals(Screen.NowPlaying, screenForIntent(null)); assertEquals(Screen.NowPlaying, screenForIntent(" ")) }
```

- [ ] **Step 2: Run it.** `G testDebugUnitTest --tests '*NavigationTest*'`. Expected: FAIL.
- [ ] **Step 3: Implement** `Navigation.kt`, `HistoryScreen` and the `MainActivity` changes.
- [ ] **Step 4: Run it.** Expected: PASS. `G testDebugUnitTest assembleDebug` → green (count every test: 25 from Plan A + every test added here).
- [ ] **Step 5: Commit.** `git commit -m "Add History, song links from the notification and the pause switch"`.

### Task 11: Real run on the S24

No new code unless a check fails. A check that fails is a bug: use superpowers:systematic-debugging, write a test that reproduces it, then fix it.

- [ ] **Step 1: Install.** The owner plugs in the phone and confirms. Run `~/Library/Android/sdk/platform-tools/adb devices`; it shows one device. Run `G installDebug`. Expected: BUILD SUCCESSFUL. Open the app once, and check Setup is complete.
- [ ] **Step 2: Each check.** Ask the owner before starting music. The owner plays songs, and the agent reads state with `adb shell dumpsys notification --noredact | grep -A12 song_trivia` (our card only) and screenshots (`adb exec-out screencap -p`).

  | # | Do | Expected |
  |---|---|---|
  | 1 | Play "Kandisa" (Indian Ocean) for 15 s | One silent card: "Kandisa · Indian Ocean" + a fact; "Another fact" and "Read more" |
  | 2 | Tap "Another fact" twice | The text changes in place; no new card |
  | 3 | Tap "Read more" | App opens on Kandisa's song page with sections and source labels; a label opens the source page |
  | 4 | Pause the music | Card gone within ~2 s |
  | 5 | Skip through 3 songs quickly (< 5 s each) | The previous card goes as soon as the track changes; no card for any skipped song |
  | 6 | Play a podcast or YouTube video | No card |
  | 7 | Airplane mode, play Kandisa again | Card appears from the phone's cache |
  | 8 | Open History | Songs played above, newest first, open offline |
  | 9 | Turn on "Pause Song Trivia", play a song | No card; turn it off again |
  | 10 | While a card is up, kill only the app's process (`adb shell run-as com.songtrivia sh -c 'kill $(pidof com.songtrivia)'` on the debug build, or Android Studio's "Terminate application"; **not** Settings → Force stop, which also removes the card), then tap "Another fact" | The next fact appears (rebuilt from Room) |
- [ ] **Step 3: Record.** Write each check's result in the ledger, one line per check.

---

## Carried over (not in this plan)

These came out of Plan B's final review and real run. They stay open until a later plan picks them up.
- The source check can let a reworded fact go beyond its excerpt (seen live: "The President of India was among the very first to hear…"). It's the spec's chosen design (§3), and it was raised with the owner.
- The Wikipedia disambiguation check is English-only ("may refer to:").
- The music-words guard lets in comedy duos and singing YouTubers. The MusicBrainz artist path has no guard.
- Title cleaning matches substrings: "(Alive)" is stripped, and a title of only "(Live)" becomes empty.
- The server treats any `TypeError` as "MusicBrainz down", which can hide programming errors.
- The server has no request body size limit (it's behind the app key).
- If MusicBrainz and Wikipedia are both down, the server returns a generic 500.
- The server's first-sentence cut ignores the Hindi full stop "।".
- MusicBrainz is sometimes overloaded (503s). When it is, the server falls back to Wikipedia, and those results are cached for only 1 hour.
