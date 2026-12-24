# Song Trivia: design

Date: 2026-12-24
Status: approved 2026-12-24

## 1. What this is, and why

An Android app that notices whatever song is playing on the phone, in any music app (Spotify, YouTube Music, JioSaavn, a local player), and posts a short, interesting fact about it in the notification shade. When you open the app while the song plays, you get a longer write-up: the story or thought behind the song, its album, the artist, and recent news about the artist.

Why the owner wants it:
- **To use it.** Especially for artists like Indian Ocean, where Spotify's own "About the Song" cards (launched Feb 2026) are likely thin or missing.
- **As a portfolio project** on GitHub. It's their first Android app. It touches system-level Android pieces (notification listener, media sessions), a small cloud server, outside data sources and an AI step, which reads as more interesting than a typical CRUD app.

Prior art: Spotify's "About the Song" (Spotify only, inside the player), and the iOS app "NowPlaying: Music Trivia" (widgets). Nothing found that puts a fact in the Android notification shade for any player.

## 2. What the user sees

### The notification (the main feature)

A quiet notification (no sound or vibration), one per song. It is replaced when the track changes, so cards never pile up.

```
♪ Song Trivia                                   now
Kandisa · Indian Ocean
<one or two line fact about the song, album or artist>
                         [ Another fact ]  [ Read more ]
```

- "Another fact" cycles through the 3 to 5 short facts the server returned for that song, in place.
- "Read more", or tapping the card, opens the app on that song.
- Facts are ordered most specific first: about the song, then the album, then the artist.
- **Only facts backed by a looked-up source go in the notification.** If a song has no sourced facts, no notification is posted (see 4, anti-goals).
- **Avoiding repeats.** For niche artists most sourced facts will be about the artist or album, shared by every song. The phone remembers which facts it has shown. For each song it leads with song facts, then album and artist facts not shown in the last 7 days. If every available fact was shown in the last 7 days, it still posts one, the least recently shown. *(Reviewer-round call.)*
- Our card is separate from the music app's own player card and sits next to it. Android does not let one app add text to another app's notification.

### The app

Three screens, built with Jetpack Compose:

1. **Setup** (first launch, and whenever a permission is missing). Explains what the app does, then walks through:
   - turning on "Notification access" for the app (a system settings page; required to see what's playing);
   - allowing notifications (asked at runtime on Android 13+);
   - setting the app's battery use to **Unrestricted** and keeping it off Samsung's "Sleeping apps" / "Deep sleeping apps" lists. The owner's phone is a Samsung Galaxy S24, and One UI can put background apps to sleep, which would quietly stop song detection.

   Setup (and a small status line on the Now playing screen) shows whether song detection is currently connected. If the system has disconnected the listener, the app asks it to reconnect (`NotificationListenerService.requestRebind`) and points the user back to Setup if that fails.
2. **Now playing / song page.** For the current song (or one picked from History):
   ```
   Kandisa
   Indian Ocean · Kandisa (2000)

   About the song
   • fact ...                                   [Wikipedia]
   • fact ...                                   [MusicBrainz]
   About the album
   • ...
   About the artist
   • ...
   Recent news
   • headline ......................... source · date  ↗
   From the AI's own knowledge (unverified)
   • ...
   ```
   Each sourced fact shows a small source tag that links to the page it came from.
3. **History.** Songs you've played and their facts, newest first, kept on the phone. Works offline.

Settings stay minimal in v1: a switch to pause the app, and a link back to Setup.

## 3. How a fact is made (the "C" rule)

The owner chose option C for where facts may come from:
- **Sourced facts.** The AI only restates what a looked-up page says. Each one is stored with its source name and link. These can appear in the notification and the app.
- **Unverified facts.** The AI may add things it knows that no fetched page says. These are stored apart, labelled "unverified", and shown **only** in the app's "From the AI's own knowledge" section. **Never in the notification.**

For each sourced fact, the AI must return the source id **and a short supporting excerpt** copied from that source. The server checks both:
- the source id was one of the inputs;
- the excerpt actually appears in that source's text, after normalizing whitespace, case and punctuation.

A fact that fails either check is moved to unverified. The excerpt is used only for this check and is never shown. This stops a made-up claim from riding on a real source, without spending a second AI call. *(Reviewer-round call.)*

All facts are rewritten in the AI's own words, never copied passages (copyright). No lyrics, ever.

## 4. Goals, non-goals, anti-goals

**Goals (v1)**
- Works with any Android music app that reports what's playing.
- A fact appears within about 15 seconds of a new song starting, the first time that song is ever played (5 s debounce + lookups + AI). Instant on repeat plays. No "looking up…" placeholder notification. *(Reviewer-round call.)*
- Costs nothing to run for personal use: Gemini API free tier, Cloudflare Workers free tier, free data sources.
- Clean, readable code and a good README, since it's a portfolio piece.

**Non-goals (v1)**
- iOS.
- User accounts, sign-in, syncing history between devices.
- Publishing on the Play Store. Run it from Android Studio or as an installed APK. Kept in mind, not worked toward.
- Other people using the owner's server. **v1 is for the owner only.** Others who want it deploy their own free Worker by following the README.
- Lyrics.
- Hand-written or curated facts.

**Anti-goals (a failure even if it technically works)**
- A wrong fact stated confidently in the notification. A missing fact is better than a made-up one.
- Copying text from sources or from Google's search page.
- Breaking any service's terms. Specifically, no scraping of Google Search or its AI Overviews (ruled out: no official API, against Google's terms, blocked by bot checks).
- Noisy behaviour: sounds, buzzing, stacks of notifications, or a lookup on every skipped track.
- An AI key that ships inside the app.

## 5. Constraints

- **Android only.** iOS doesn't let apps see what other apps are playing.
- **Test device:** Samsung Galaxy S24 (One UI, Android 14 or later). Background-app sleeping on Samsung is handled in Setup (section 2).
- The owner is new to Android and Kotlin. The build order (section 9) starts with a short on-ramp.
- **Gemini free tier:** has daily limits (check the current numbers at build time), and Google may use free-tier inputs to improve its products. Inputs here are only public song info, so that's acceptable. Grounding with Google Search is probably not free on newer models, and isn't needed: the server fetches its own sources.
- **MusicBrainz:** at most about 1 request per second, and it needs a real User-Agent naming the app and a contact. Wikipedia/Wikimedia APIs also want a descriptive User-Agent.
- **Cloudflare Workers free tier:** daily request and KV-write limits. Far above personal use.

## 6. Approaches considered

| Decision | Options considered | Picked | Why |
|---|---|---|---|
| Platform | Android-native (notification listener) / cross-platform via Spotify's API | Android-native, Kotlin + Jetpack Compose | Works with any player. It's the part nobody has built. Better portfolio signal. |
| Coverage | Broad (any song) / deep on a few hand-curated artists | Broad | Owner's choice |
| Content pipeline | (1) app looks up Wikipedia/MusicBrainz itself, no server; (2) small server that looks up sources and has an AI condense them, cached per song; (3) hand-curated | (2), from the start | Reads like trivia instead of an encyclopedia dump. Keeps the AI key off the phone. Cache means each song is processed once. |
| Fact sourcing | A: sources only / B: sources + AI's own knowledge, mixed / C: both, with AI-only facts labelled and kept out of the notification | C | More song-level facts for niche artists, without risking wrong facts in the notification |
| AI | Claude Haiku 5.5 (about $0.0005 per song) / Gemini API free tier / scraping Google AI Overviews | Gemini API free tier | Free. Scraping ruled out (see anti-goals). The AI step sits behind one small interface, so switching providers later means changing one file. |
| Server host | Cloudflare Workers (TypeScript) / Firebase Functions / a Kotlin server | Cloudflare Workers + Workers KV | Generous free tier with no card, built-in storage for the cache, tiny deploys. Firebase Functions need a billing plan. A Kotlin server needs a host to pay for. |

## 7. How it works

```
Phone (Kotlin)                                Server (Cloudflare Worker, TypeScript)
──────────────                                ──────────────────────────────────────
NotificationListenerService
  └ MediaSessionManager: active sessions
     └ MediaController.Callback
        onMetadataChanged / onPlaybackStateChanged
            │ title, artist, album, duration
            ▼
  debounce: same track playing ≥ 5 s?
  local cache (Room) hit? ──yes──▶ post notification
            │ no
            ▼
  POST /v1/trivia  ─────────────────────────▶  normalize → cache key
                                               KV hit? ──yes──▶ return it
                                                │ no
                                                ▼
                                               MusicBrainz: find recording, release,
                                                 artist, links (Wikidata/Wikipedia)
                                               Wikipedia: song / album / artist pages
                                               (news source, milestone 5)
                                                ▼
                                               Gemini: structured JSON
                                                 (facts with source ids)
                                                ▼
                                               validate (C rule) → save to KV
  ◀──────────────── JSON ───────────────────────┘
  save to Room → post / update notification
```

### Phone side

- **Song detection.** A `NotificationListenerService` the user enables in system settings. Being enabled is what lets the app call `MediaSessionManager.getActiveSessions(...)` and listen for session changes. Attach a `MediaController.Callback` to the active session and read `MediaMetadata` (title, artist, album, duration). The app never reads the text of other apps' notifications.
- **Which session.** Use the one that is currently playing. If several are, use the most recently started.
- **Debounce.** Request facts only after the same track has been playing for about 5 seconds, so skipping through a playlist doesn't fire lookups. Never request the same track twice in a row.
- **Local store.** Room database: songs played and their returned facts. It serves History, and repeat plays without network.
- **Notification.** Its own channel ("Song trivia") at low importance (silent). A single notification ID, updated in place. An "Another fact" action that cycles through the stored facts. A content intent that opens the song page.
- **minSdk 26** (Android 8, needed for notification channels). Target the latest SDK.

### Server side

`POST /v1/trivia`

Request:
```json
{ "title": "Kandisa", "artist": "Indian Ocean", "album": "Kandisa", "durationMs": 412000 }
```

Response (shape; exact field names are the builder's call):
```json
{
  "status": "ready",              // or "no_match" (couldn't identify a song) or "error"
  "song":   { "title": "...", "artist": "...", "album": "...", "year": 2000, "mbid": "..." },
  "short":  [ { "text": "...", "about": "song|album|artist", "source": { "name": "Wikipedia", "url": "..." } } ],
  "deep":   { "song": [...], "album": [...], "artist": [...] },     // sourced facts, same shape
  "unverified": [ { "text": "...", "about": "song" } ],
  "news":   [ { "headline": "...", "source": "...", "date": "...", "url": "..." } ],
  "generatedAt": "2026-12-24T22:00:00Z"
}
```

- **Normalizing.** Clean up the incoming title and artist before lookup and caching: strip "- Remastered 2011", "(Live)", "feat. X"; split "A, B" artists; lowercase and trim. The cache key is the normalized artist + title. Store the MusicBrainz ID with the result.
- **Matching**, in this order:
  1. Search MusicBrainz for the recording (title + artist).
  2. If there's no confident recording match, fall back to the **artist**: a MusicBrainz artist whose name matches the normalized artist exactly (or an alias does), or a Wikipedia page about that artist found via Wikidata. Then build album/artist facts only. Indian music is patchy in MusicBrainz, so this fallback matters for the artists the app is mostly for. *(Reviewer-round call.)*
  3. Otherwise return `no_match`, and the app shows nothing. This covers YouTube videos, podcasts, and anything with no identifiable music artist.
- **Fewer lookups.** Use MusicBrainz's `inc=` parameters to fetch recording, release, artist and relationships in as few calls as possible. Cloudflare Workers make outbound requests from shared IPs, so MusicBrainz may throttle (503). Retry with backoff once. If it still fails, go straight to Wikipedia/Wikidata search by artist and title.
- **Sources for v1.** MusicBrainz, then Wikipedia page extracts for the song, album and artist, whichever exist. Find pages through Wikidata links. Use English Wikipedia first. If there's no English page, use the Hindi (or other Indian-language) Wikipedia page that Wikidata links to. *(Reviewer-round call.)*
- **Output language.** All facts are written in English, whatever the source language. *(Reviewer-round call.)*
- **Caching shared facts.** Artist and album facts are cached under their own keys (artist MBID / release-group MBID, or the normalized name), separately from song results. They're reused across songs instead of being regenerated for each track, which saves Gemini quota. *(Reviewer-round call.)*
- **AI call.** One Gemini request with the fetched texts, each tagged with a source id, asking for JSON output with:
  - 3–5 short facts (under ~140 characters each) for the notification;
  - a longer set grouped by song/album/artist;
  - an "unverified" list for things not in the sources.
  Each sourced fact names its source id. Then apply the C rule (section 3).
- **Cache.** Workers KV, keyed by normalized artist + title. Cache `no_match` results too, for a shorter time. Refresh `news` on its own, shorter schedule; refreshing it must not re-run the whole pipeline.
- **When Gemini is unavailable** (quota used up, error): no notification for that song. The app's song page shows a short **quoted** extract from the Wikipedia summary, in quotation marks with "Wikipedia" credited and linked. Wikipedia's CC BY-SA licence allows this. Don't cache it as final; retry the AI the next time that song plays. *(Reviewer-round call.)*
- **Secrets.** The Gemini key is stored as a Worker secret, never in the repo or the app.
- **Owner-only access.** The server URL and a shared app key are read at build time from `local.properties`, which is not committed. The Worker rejects requests without the key. The public repo contains neither. The README explains how anyone can deploy their own Worker and set their own values. No per-user rate limiting in v1.
- **Privacy.** The server receives title/artist/album only. No user ID, no listening history kept server-side beyond the per-song cache, no request logging of who asked.

## 8. Edge cases to handle

- Nothing playing, or the session has no title or artist: do nothing.
- Same song looping: no new request; keep the notification.
- Playback paused or stopped, or the music app closed: remove the notification after about 2 seconds (the grace period rides out buffering). Resuming the same song shows it again after the usual 5 seconds of play. *(Owner's change, 2026-12-24; replaces "leave the notification".)*
- Network down: use the local cache if there's a hit. Otherwise retry once when the network comes back, or skip.
- A non-English or transliterated title (e.g. Hindi in Latin script vs Devanagari): try the title as given first. A second, looser MusicBrainz search is the builder's call.
- Many plays from many users at once: not a v1 concern.

## 9. Build order

Each step ends with something working on a real phone.

0. **On-ramp.** Install Android Studio. Kotlin basics (the official Kotlin tour is enough). A one-screen Compose app running on the owner's phone.
1. **Detect the song.** Setup screen plus notification listener. Post a silent notification that just says "Now playing: <title> · <artist>". No server yet. Proves the hardest Android part.
2. **Server, sources only.** Cloudflare Worker with `/v1/trivia`: normalizing, MusicBrainz, Wikipedia, KV cache. Returns sourced text with no AI. Tested on its own (unit tests with saved sample responses).
3. **AI step.** Add the Gemini call, the JSON format, and the C-rule check behind a small "fact writer" interface. Tests use a fake writer.
4. **Connect.** The app calls the server, debounces, stores results in Room, and posts the real fact notification with "Another fact". Add the song page and History.
5. **Recent news.** Add a news source for the artist. It must be an official API or feed whose terms allow this use. Show headline + source + date + link only, no article text.
6. **Polish for the portfolio.** README with screenshots/GIF, an architecture diagram, a short "how it works" write-up, and "deploy your own server" steps (Cloudflare account, Gemini key from Google AI Studio, `local.properties` values).

## 10. Left to the builder

- Libraries (HTTP client, JSON, dependency injection or none), module layout, and code style.
- Exact JSON field names, cache lifetimes, retry timings.
- Exact Gemini model, within the free tier, and the prompt wording.
- Repo layout. Suggested: one repo with `android/`, `server/`, `docs/`.
- Visual design of the screens, within the layouts sketched above.
