import type { NormalizedTrack, TrackQuery } from "./types";

const BRACKET_NOISE = /feat|ft\.|featuring|with |remaster|live|version|edit|mix|mono|stereo|acoustic|bonus|from |official|video|lyric|audio|visuali[sz]er|full song/i;
const DASH_NOISE = /remaster|live|version|edit|mix|mono|stereo|acoustic|^from |lyric|official|video|audio/i;
// Featured artists are dropped. Commas are NOT split here: they can be part of a name ("Earth, Wind & Fire").
const ARTIST_SPLIT = /;| feat\. | ft\. | featuring /i;
// YouTube puts the song first and singers, actors or the label after bars: "Song - Film | Singer | Label".
const BARS = /\s+(?:\||\/\/)\s+/;
// Video words written without brackets: "Tum Hi Ho Full Video Song", "Excuses Official Audio".
const TRAILING_NOISE = /\s+(?:official|full|lyric(?:al)?)(?:\s+(?:music|lyric(?:al)?|video))?\s+(?:video|song|audio)\s*$/i;
// Channel decorations: "Arijit Singh - Topic", "EdSheeranVEVO".
const CHANNEL_NOISE = /\s*-\s*topic$|vevo$/i;
// Record labels and film companies upload most Indian music videos; they are the uploader, not the artist.
const LABEL = /\b(?:records|recordz|music|films?|studios?|entertainment|productions?|series|label|official)\b/i;

const tidy = (s: string) => s.replace(/\s+/g, " ").trim();
// A featured artist written straight into the title, with no brackets: "Guess featuring billie eilish".
// Needs a word before it and a name after it, so a song called "Featuring" or "Feather" is left alone.
const BARE_FEATURE = /\s+(?:feat\.?|ft\.|featuring)\s+\S.*$/i;

function cleanPart(raw: string): string {
  let t = raw.replace(/\s*[([][^)\]]*[)\]]/g, (group) => (BRACKET_NOISE.test(group) ? "" : group));
  t = t.replace(BARE_FEATURE, "").replace(TRAILING_NOISE, "");
  return tidy(t).replace(/\s*[-–|:]$/, ""); // "Song - Lyrical Video" leaves a stray dash
}

function cleanArtist(raw: string): string {
  return tidy(tidy(raw).split(ARTIST_SPLIT)[0].replace(CHANNEL_NOISE, ""));
}

/** Adds each name once, comparing loosely. */
function addNames(list: string[], names: string[]): string[] {
  for (const n of names) if (n && !list.some((x) => sameName(x, n))) list.push(n);
  return list;
}

/**
 * Cleans the song as a music app reports it, for lookups and the cache key.
 * [titles] and [artists] are the readings to try, best first; [title] and [artist] are the first of each.
 */
export function normalizeTrack(q: TrackQuery): NormalizedTrack {
  const artist = cleanArtist(q.artist);
  const [main, ...rest] = q.title.split(BARS);
  const named = rest.map(cleanPart).filter((s) => s && s.length <= 40 && !BRACKET_NOISE.test(s));

  // "A - B": drop a decoration ("- Remastered"); otherwise one side may be the artist, or B may be a film.
  let titles = [cleanPart(main)];
  const dashed = cleanPart(main);
  const dash = dashed.indexOf(" - ");
  const hints: string[] = [];
  if (dash > 0) {
    const left = tidy(dashed.slice(0, dash)), right = tidy(dashed.slice(dash + 3));
    const isArtist = (s: string) => sameName(s, artist) || named.some((x) => sameName(x, s));
    if (DASH_NOISE.test(right)) titles = [left];
    else if (isArtist(right)) titles = [left];
    else if (isArtist(left)) titles = [right];
    else {
      titles = [left, right];
      if (named.length === 0) hints.push(left, right); // "Karan Aujla - Softly" from a label's channel
    }
  }
  titles = titles.filter(Boolean);
  if (titles.length === 0) titles = [tidy(q.title)];

  const credits = [artist, ...artist.split(",").map(tidy)];
  const all = addNames([], [...(LABEL.test(artist) && named.length ? [] : credits), ...named, ...hints, ...credits]);
  const artists = [...all.filter((a) => !LABEL.test(a)), ...all.filter((a) => LABEL.test(a))];

  const album = q.album?.trim() || undefined;
  return { title: titles[0], artist, album, titles, artists, key: `${artist.toLowerCase()}|${titles[0].toLowerCase()}` };
}

/** Lowercase, NFC, with everything but letters, marks and digits removed: "A. R. Rahman" → "arrahman". */
const compact = (s: string) => s.normalize("NFC").toLowerCase().replace(/[^\p{L}\p{M}\p{N}]+/gu, "");
/** Hindi and Punjabi words are spelled many ways in English letters: "Jaa"/"Ja", "Diyaan"/"Diyan". */
const loose = (s: string) => compact(s).replace(/(\p{L})\1+/gu, "$1");

/** True when two names differ only in case, spacing, punctuation or doubled letters. */
export function sameName(a: string | undefined, b: string): boolean {
  const x = loose(a ?? "");
  return x !== "" && x === loose(b);
}

/** True when [text] mentions [name], ignoring case, spacing and punctuation. */
export function mentionsName(text: string, name: string): boolean {
  const n = compact(name);
  return n !== "" && compact(text).includes(n);
}
