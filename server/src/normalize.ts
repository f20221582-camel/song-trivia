import type { NormalizedTrack, TrackQuery } from "./types";

const BRACKET_NOISE = /feat|ft\.|featuring|with |remaster|live|version|edit|mix|mono|stereo|acoustic|bonus|from /i;
const DASH_NOISE = /remaster|live|version|edit|mix|mono|stereo|acoustic/i;
const ARTIST_SPLIT = /,|;| feat\. | ft\. | featuring /i;

const tidy = (s: string) => s.replace(/\s+/g, " ").trim();

function cleanTitle(raw: string): string {
  let t = raw.replace(/\s*[([][^)\]]*[)\]]/g, (group) => (BRACKET_NOISE.test(group) ? "" : group));
  const dash = t.lastIndexOf(" - ");
  if (dash > 0 && DASH_NOISE.test(t.slice(dash + 3))) t = t.slice(0, dash);
  return tidy(t);
}

function cleanArtist(raw: string): string {
  return tidy(tidy(raw).split(ARTIST_SPLIT)[0]);
}

/** Cleans the song as a music app reports it, for lookups and the cache key. */
export function normalizeTrack(q: TrackQuery): NormalizedTrack {
  const title = cleanTitle(q.title);
  const artist = cleanArtist(q.artist);
  const album = q.album?.trim() || undefined;
  return { title, artist, album, key: `${artist.toLowerCase()}|${title.toLowerCase()}` };
}
