# Song Trivia: Spotify-style redesign

Date: 2026-12-25. Approved by the owner in chat ("Yes, go ahead"; "remove the history tab wholly").
Builds on branch `plan-c-app-connect` (Plans A–C), on branch `ui-redesign`.

## Intent

The app works but still wears Android Studio's starter theme: wallpaper colours, plain text, no
pictures, no icons. The owner wants it to look polished and impressive, in the style of a dark music
app like Spotify. It is also a GitHub portfolio project, so screenshots are what most people will see.

## Goals

- One dark, music-app look across every screen the app draws.
- The playing song's album cover is the centre of the design: big at the top, and its colour tints
  the screen.
- Bold, confident type; trivia shown as cards, not plain lines.
- Small touches of motion: an animated "playing" bars graphic, shimmer while trivia loads, a
  cross-fade when the song changes.
- The notification card carries the album cover and its colour.
- The History tab is removed entirely (owner: "There's no use of user for the history tab").

## Non-goals

- No change to what the app knows or fetches: detection, server, cache rules and the card's
  behaviour stay as Plan C left them.
- No light mode. The app is always dark.
- No restyling of the notification beyond its picture and accent colour (Android draws the rest).

## Anti-goals

- Not a copy of Spotify: no Spotify logo, no Spotify font, not Spotify's exact green.
- No text that is hard to read on a cover's colour: every coloured surface keeps white text readable.
- Nothing that stalls the music detection: picture saving happens off the main thread.

## Constraints

- Android, Kotlin, Jetpack Compose, Material 3 (as Plans A–C); minSdk 26.
- Three additions, approved by the owner: Compose Material icons (core set,
  `androidx.compose.material:material-icons-core`), AndroidX Palette (`androidx.palette:palette-ktx`)
  to pick colours from a cover, and the Figtree font (SIL Open Font License, from the google/fonts
  repository), bundled with its licence file.
- All existing tests keep passing, except those for History, which go with it.

## Approaches considered

1. **Covers from the playing app (picked).** Media sessions already carry the cover as a picture.
   Free, instant, works offline. Some players send no picture; those songs get a coloured tile with
   the song's initials.
2. Covers from the server (Cover Art Archive via MusicBrainz). Works for every song, but needs a
   server change, a network fetch per song, and still fails for obscure songs. More work for less.
3. No covers, colour only. Cheapest, but loses the main thing that makes a music app look like one.

## The design

### Look

- Background near-black `#121212`; cards `#1E1E1E`; raised cards `#2A2A2A`; text white, secondary
  text `#B3B3B3`, hints `#8A8A8A`.
- Accent green `#4ADE80` (our own) for the playing indicator, switches and the main button.
- Figtree throughout: headings Bold/ExtraBold, body Regular.
- Rounded corners: 8dp on covers, 16dp on cards, pills fully round.

### Cover colour

From the cover, pick dark vibrant, else vibrant, else dark muted, else dominant. Darken the pick until
white text on it reaches a contrast of at least 4.5:1. Without a cover, pick one of eight fixed muted
tones from the song key, so a song always gets the same tone.

### Covers on the phone

When a song is picked as playing, its cover (album art, else art, else display icon from the session)
is kept in memory for the Now playing screen and the card. Once the song has played its 5 seconds, a
copy no larger than 512px on its longest side is saved as JPEG in the app's own storage, one file per
song key. "Read more" pages and offline replays use the saved copy.

### Now playing (the app's only main screen)

- Header: the cover (about 260dp square, centred) on a vertical wash that runs from the cover colour
  down into the background, drawn behind the status bar. Under it: a small green "Now playing" label
  with animated bars, the title (large, bold), and "artist · album" in grey. A gear button in the top
  corner opens Setup.
- Trivia:
  - Ready: a "Did you know?" hero card in the cover colour holding the first notification fact,
    with its source as a pill. Below it, a card per section (About the song, album, artist) with the
    remaining facts, each with a source pill. Unverified facts get their own card under a dimmed label
    with an info icon, in italics. A quote, when present, sits in its own card.
  - Looking up: two shimmering placeholder cards.
  - Paused, server not set up, nothing found, AI unavailable: one calm message card each.
- Nothing playing: a quiet empty state ("Play a song in any app") with still bars.
- Detection status: a small pill (green dot "Detection on", red dot "Not connected" with Reconnect
  and, after a failed try, Open setup).
- At the bottom, a card with the "Pause Song Trivia" switch.
- The song change cross-fades the header and the trivia.

### Song page (from the notification's "Read more")

Same header and cards as Now playing, with the saved cover, no playing bars, and a back arrow.

### Setup

Same dark look. Each step is a card with a numbered circle that turns into a green check when done;
step buttons are outlined pills; Continue is the one green filled pill.

### Notification card

The cover as the large picture and the cover colour as the accent; text and actions unchanged.

### History removed

The History tab, its screen, the bottom bar and the store's history query are deleted. The app opens
on Now playing. Songs are still saved on the phone, so offline cards and "Read more" keep working.

## Left to the builder

Exact spacing, animation timings, shimmer style, icon choices within the core set, and how the
header scrolls, as long as the result matches the look above and the screens are checked on the S24.
