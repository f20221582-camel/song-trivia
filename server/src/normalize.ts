import type { NormalizedTrack, TrackQuery } from "./types";

const BRACKET_NOISE = /feat|ft\.|featuring|with |remaster|live|version|edit|mix|mono|stereo|acoustic|bonus|from /i;
const DASH_NOISE = /remaster|live|version|edit|mix|mono|stereo|acoustic/i;
// Featured artists are dropped. Commas are NOT split here: they can be part of a name ("Earth, Wind & Fire").
const ARTIST_SPLIT = /;| feat\. | ft\. | featuring /i;

const tidy = (s: string) => s.replace(/\s+/g, " ").trim();
// A featured artist written straight into the title, with no brackets: "Guess featuring billie eilish".
// Needs a word before it and a name after it, so a song called "Featuring" or "Feather" is left alone.
const BARE_FEATURE = /\s+(?:feat\.?|ft\.|featuring)\s+\S.*$/i;

function cleanTitle(raw: string): string {
  let t = raw.replace(/\s*[([][^)\]]*[)\]]/g, (group) => (BRACKET_NOISE.test(group) ? "" : group));
  const dash = t.lastIndexOf(" - ");
  if (dash > 0 && DASH_NOISE.test(t.slice(dash + 3))) t = t.slice(0, dash);
  t = t.replace(BARE_FEATURE, "");
  return tidy(t);
}

function cleanArtist(raw: string): string {
  return tidy(tidy(raw).split(ARTIST_SPLIT)[0]);
}

/** Artist names to try, in order: the full credit, then the first name of a comma list ("A, B" → "A"). */
export function artistCandidates(artist: string): string[] {
  const first = tidy(artist.split(",")[0]);
  return first && first !== artist ? [artist, first] : [artist];
}

/** Cleans the song as a music app reports it, for lookups and the cache key. */
export function normalizeTrack(q: TrackQuery): NormalizedTrack {
  const title = cleanTitle(q.title);
  const artist = cleanArtist(q.artist);
  const album = q.album?.trim() || undefined;
  return { title, artist, album, key: `${artist.toLowerCase()}|${title.toLowerCase()}` };
}

/** Lowercase, NFC, with everything but letters, marks and digits removed: "A. R. Rahman" → "arrahman". */
const compact = (s: string) => s.normalize("NFC").toLowerCase().replace(/[^\p{L}\p{M}\p{N}]+/gu, "");

/** True when two names differ only in case, spacing or punctuation. */
export function sameName(a: string | undefined, b: string): boolean {
  const x = compact(a ?? "");
  return x !== "" && x === compact(b);
}

/** True when [text] mentions [name], ignoring case, spacing and punctuation. */
export function mentionsName(text: string, name: string): boolean {
  const n = compact(name);
  return n !== "" && compact(text).includes(n);
}
