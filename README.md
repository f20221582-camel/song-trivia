# Song Trivia

**An Android app that puts a fact about the song you're playing into your notification shade, from any music app.**

Play a song in Spotify, YouTube Music, JioSaavn, Gaana or anything else. About five seconds in, a quiet card appears with the album cover and one fact about the song, its album or its artist. Tap *Another fact* for the next one, or *Read more* to open a full page about the song.

Spotify's own version of this ("About the Song") only works inside Spotify, for Premium users, in a few countries. Song Trivia works over whatever player you use, including Indian music on YouTube.

<!-- Screenshots / demo GIF go here: docs/media/notification.png, docs/media/song-page.png -->

## What makes it different

- **Works with every player.** It reads the system's media sessions, the same thing the lock-screen player uses, so it doesn't depend on any one app's API.
- **Facts with sources, and honesty about the rest.** Every fact in the notification is backed by a page the server actually fetched (Wikipedia or MusicBrainz), and links to it. The AI may add things it knows but no page says; those are labelled *unverified* and stay inside the app, never in the notification.
- **The AI can't fake a source.** For each sourced fact, the model must quote the passage it came from. The server checks that the quote really appears in that page; if it doesn't, the fact is moved to *unverified*.
- **Built for Indian music.** It reads YouTube-style titles ("Kesariya - Brahmāstra | Pritam | Arijit Singh" from the channel "Sony Music India"), treats record labels as uploaders rather than artists, allows Hindi spelling variants ("Lag Jaa Gale" = "Lag Ja Gale"), and reads Hindi, Punjabi, Tamil and other Indian-language Wikipedias.

## How it works

```mermaid
flowchart LR
  P[Any music app] -- media session --> D[Song Trivia\non the phone]
  D -- title, artist, album --> S[Trivia server\nCloudflare Worker]
  S -- find the song --> MB[(MusicBrainz)]
  S -- read pages --> W[(Wikipedia)]
  S -- pages --> G[Gemini]
  G -- facts + quotes --> S
  S -- checked facts --> D
  D --> N[Notification card]
  D --> A[Song page in the app]
```

1. **Detect.** A `NotificationListenerService` watches the phone's active media sessions and picks the one that most recently started playing. A song counts once it has played for 5 seconds, so skipping through a playlist doesn't fire lookups.
2. **Look up.** The phone checks its own Room database first (answers are kept 7 days), then asks the server. Only the title, artist and album are sent.
3. **Research.** The server finds the recording, album and artist on MusicBrainz, follows their links to Wikipedia (English first, then Indian languages), and falls back to Wikipedia search when MusicBrainz is busy.
4. **Write.** Gemini turns each page into short and long facts, in its own words, each with a source id and a supporting quote. The server checks every quote, then caches the facts per song, album and artist (so a second song by the same artist costs less).
5. **Show.** The phone picks a fact it hasn't shown recently, posts the card, and builds the song page with a header tinted from the album cover.

## Tech

| Part | Built with |
| --- | --- |
| Android app | Kotlin, Jetpack Compose (Material 3), Room, `MediaSessionManager`, `NotificationListenerService`, Palette for cover colours. minSdk 26, targetSdk 37. |
| Server | TypeScript on Cloudflare Workers, Workers KV for caching |
| Data | MusicBrainz, Wikidata, Wikipedia (12 languages) |
| AI | Google Gemini (Flash-Lite, falling back to Flash), JSON-schema output |
| Tests | Android: JUnit and Robolectric (146 tests). Server: Vitest (90+ tests). |

## Project layout

```
android/   the app
  app/src/main/java/com/songtrivia/
    detect/      media sessions, the listener service, track debouncing, album covers
    data/        server client, JSON parsing, Room cache, repository
    notify/      fact picking, the notification card and its buttons
    nowplaying/  the home screen        songpage/  the song page
    setup/       permissions and battery setup
    ui/          theme, colours from covers, shared components
server/    the Cloudflare Worker
  src/
    normalize.ts    cleans messy titles and credits into readings to try
    sources.ts      MusicBrainz → Wikipedia research, with fallbacks
    gemini.ts       the fact-writing prompt and schema
    verify.ts       checks each fact's quote against its source
    trivia.ts       caching and the response
docs/      the design, specs and step-by-step plans the app was built from
```

## Running it yourself

You need a free Cloudflare account, a Gemini API key from Google AI Studio, Android Studio, and an Android phone (8.0 or newer).

**Server**

```bash
cd server
npm install
npx wrangler kv namespace create TRIVIA_KV   # put the id it prints into wrangler.toml
npx wrangler secret put GEMINI_API_KEY
npx wrangler secret put APP_KEY              # any long random string; the app sends it
npx wrangler secret put MB_CONTACT           # an email or URL, sent to MusicBrainz as required
npm test
npm run deploy
```

**App**

Add the server's address and the same app key to `android/local.properties` (this file is git-ignored):

```
trivia.url=https://song-trivia.<your-subdomain>.workers.dev
trivia.appKey=<the APP_KEY you set>
```

Then open `android/` in Android Studio and run it on your phone. On first launch the app walks you through notification access, notifications, and (on Samsung phones) keeping it out of battery sleep.

## Privacy

- The phone sends only the song's title, artist and album. No account, no device id, no listening history.
- The server never logs requests. It keeps answers per song in a cache, not per person.
- Everything else (your history, the facts you've seen) stays in the app's database on your phone.

## Limits

- Facts are only as good as the pages behind them. A little-known song with no Wikipedia page gets facts about its artist, or none.
- The server uses Gemini's free tier, so heavy use would need a paid key.
- Detection depends on the music app publishing a media session, which almost all do.

## How it was built

This was built step by step from written designs and plans, test first. The design, the specs and every plan are in [`docs/`](docs/).
