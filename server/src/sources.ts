import { HttpError } from "./http";
import type { MbArtist, MbLinks, MbReleaseGroup, MusicBrainz } from "./musicbrainz";
import { artistCandidates, mentionsName, sameName } from "./normalize";
import type { About, Entity, Gathered, NormalizedTrack, SongInfo, Source } from "./types";
import type { Wiki } from "./wiki";

const MB_SITE = "https://musicbrainz.org";
const ARTIST_SUFFIX = /\s*\((band|musician|singer|group|composer)\)$/i;
// A page counts as a music artist only if its opening says so (keeps YouTube channels etc. out).
const MUSIC_WORDS = /\b(band|singer|musician|composer|rapper|songwriter|record producer|music group|duo|vocalist|lyricist|playback)\b/i;

type Draft = Omit<Source, "id">;

function region(code?: string): string | undefined {
  if (!code) return undefined;
  try { return new Intl.DisplayNames(["en"], { type: "region" }).of(code) ?? code; } catch { return code; }
}

function artistKind(type?: string): string {
  if (type === "Group") return "music group";
  if (type === "Person") return "musician";
  return type ? type.toLowerCase() : "music artist";
}

/** Numbers sources S1…Sn and builds the entity. */
function entity(kind: About, cacheKey: string, label: string, sources: Draft[], degraded = false): Entity {
  return { kind, cacheKey, label, sources: sources.map((s, i) => ({ ...s, id: `S${i + 1}` })), ...(degraded ? { degraded } : {}) };
}

/** First non-null result of trying each value in order. */
async function firstOf<T, R>(values: T[], f: (v: T) => Promise<R | null>): Promise<R | null> {
  for (const v of values) {
    const r = await f(v);
    if (r) return r;
  }
  return null;
}

export function createGatherer(mb: MusicBrainz, wiki: Wiki) {
  /** The Wikipedia page a MusicBrainz entity links to. A failed lookup is reported, not thrown. */
  async function wikiSource(links: MbLinks, about: About): Promise<{ source: Draft | null; failed: boolean }> {
    try {
      const page = links.wikidataId ? await wiki.pageForWikidata(links.wikidataId)
        : links.wikipediaUrl ? wiki.pageFromUrl(links.wikipediaUrl) : null;
      const ext = page && (await wiki.extract(page.lang, page.title));
      return { source: ext ? { about, name: "Wikipedia", url: ext.url, text: ext.text } : null, failed: false };
    } catch {
      return { source: null, failed: true };
    }
  }

  async function mbEntity(kind: About, cacheKey: string, label: string, mbSource: Draft, links: MbLinks): Promise<Entity> {
    const { source, failed } = await wikiSource(links, kind);
    return entity(kind, cacheKey, label, source ? [mbSource, source] : [mbSource], failed);
  }

  function albumEntity(rg: MbReleaseGroup, artistName: string): Promise<Entity> {
    const text = `${rg.title} is a release by ${artistName}${rg.firstReleaseYear ? `, first released in ${rg.firstReleaseYear}` : ""}.`;
    return mbEntity("album", `album:${rg.id}`, rg.title,
      { about: "album", name: "MusicBrainz", url: `${MB_SITE}/release-group/${rg.id}`, text }, rg.links);
  }

  function artistEntity(a: MbArtist): Promise<Entity> {
    const from = region(a.country);
    const text = `${a.name} is a ${artistKind(a.type)}${from ? ` from ${from}` : ""}${a.beginYear ? `, active since ${a.beginYear}` : ""}.`;
    return mbEntity("artist", `artist:${a.id}`, a.name,
      { about: "artist", name: "MusicBrainz", url: `${MB_SITE}/artist/${a.id}`, text }, a.links);
  }

  /** A Wikipedia page about the artist, found by search. Only pages that describe a music act count;
   *  titles like "X (band)" are tried before a plain "X", which is often a place or a thing. */
  async function wikipediaArtist(name: string): Promise<Entity | null> {
    const titles = (await wiki.searchTitles(name)).filter((x) => sameName(x.replace(ARTIST_SUFFIX, ""), name));
    const ordered = [...titles.filter((x) => ARTIST_SUFFIX.test(x)), ...titles.filter((x) => !ARTIST_SUFFIX.test(x))];
    for (const title of ordered.slice(0, 2)) {
      const page = await wiki.extract("en", title);
      if (page && MUSIC_WORDS.test(page.text.slice(0, 600))) {
        return entity("artist", `artist:wp:${page.title.toLowerCase()}`, page.title,
          [{ about: "artist", name: "Wikipedia", url: page.url, text: page.text }]);
      }
    }
    return null;
  }

  async function wikipediaSong(t: NormalizedTrack, artist: string): Promise<Entity | null> {
    const title = (await wiki.searchTitles(`"${t.title}" ${artist}`))
      .find((x) => sameName(x.replace(/\s*\([^)]*\)$/, ""), t.title));
    const page = title ? await wiki.extract("en", title) : null;
    if (!page || !mentionsName(page.text, artist)) return null;
    return entity("song", `song:wp:${page.title.toLowerCase()}`, page.title,
      [{ about: "song", name: "Wikipedia", url: page.url, text: page.text }]);
  }

  async function viaMusicBrainz(t: NormalizedTrack): Promise<Gathered> {
    const names = artistCandidates(t.artist);
    const rec = await firstOf(names, (artist) => mb.findRecording({ ...t, artist }));
    if (rec) {
      const rg = rec.releaseGroupId ? await mb.releaseGroup(rec.releaseGroupId) : null;
      const a = await mb.artist(rec.artistId);
      const work = await mb.workLinks(rec.id);
      const song: SongInfo = { title: rec.title, artist: rec.artistName, album: rg?.title ?? t.album,
        year: rg?.firstReleaseYear, mbid: rec.id };
      const songText = `"${rec.title}" is a recording by ${rec.artistName}` +
        `${rg ? ` on the album ${rg.title}` : ""}${rg?.firstReleaseYear ? ` (${rg.firstReleaseYear})` : ""}.`;
      // Wikipedia lookups for the three entities run in parallel.
      const entities = await Promise.all([
        mbEntity("song", `song:${rec.id}`, rec.title,
          { about: "song", name: "MusicBrainz", url: `${MB_SITE}/recording/${rec.id}`, text: songText }, work),
        ...(rg ? [albumEntity(rg, rec.artistName)] : []),
        artistEntity(a),
      ]);
      return { match: "recording", song, entities };
    }
    const a = await firstOf(names, (name) => mb.findArtist(name));
    if (a) {
      const rg = t.album ? await mb.findReleaseGroup(t.album, a.name) : null;
      const entities = await Promise.all([...(rg ? [albumEntity(rg, a.name)] : []), artistEntity(a)]);
      return { match: "artist", song: { title: t.title, artist: a.name, album: rg?.title ?? t.album, year: rg?.firstReleaseYear }, entities };
    }
    const wpArtist = await firstOf(names, wikipediaArtist);
    return wpArtist ? { match: "artist", song: inputSong(t), entities: [wpArtist] } : noMatch(t);
  }

  async function viaWikipedia(t: NormalizedTrack): Promise<Gathered> {
    const names = artistCandidates(t.artist);
    const [songPage, artistPage] = await Promise.all([
      firstOf(names, (artist) => wikipediaSong(t, artist)), firstOf(names, wikipediaArtist)]);
    const entities = [songPage, artistPage].filter((e): e is Entity => e !== null);
    const match = songPage ? "recording" : artistPage ? "artist" : "none";
    return { match, song: inputSong(t), entities, degraded: true };
  }

  return async function gather(t: NormalizedTrack): Promise<Gathered> {
    try {
      return await viaMusicBrainz(t);
    } catch (e) {
      // MusicBrainz down or throttled (after the one retry), or the network failed.
      if (e instanceof HttpError || e instanceof TypeError) return viaWikipedia(t);
      throw e;
    }
  };
}

const inputSong = (t: NormalizedTrack): SongInfo => ({ title: t.title, artist: t.artist, album: t.album });
const noMatch = (t: NormalizedTrack): Gathered => ({ match: "none", song: inputSong(t), entities: [] });
