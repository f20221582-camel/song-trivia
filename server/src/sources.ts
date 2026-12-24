import { HttpError } from "./http";
import type { MbArtist, MbLinks, MbReleaseGroup, MusicBrainz } from "./musicbrainz";
import type { About, Entity, Gathered, NormalizedTrack, SongInfo, Source } from "./types";
import type { Wiki } from "./wiki";

const MB_SITE = "https://musicbrainz.org";
const ARTIST_SUFFIX = /\s*\((band|musician|singer|group|composer)\)$/i;
// A page counts as a music artist only if its opening says so (keeps YouTube channels etc. out).
const MUSIC_WORDS = /\b(band|singer|musician|composer|rapper|songwriter|record producer|music group|duo|vocalist|lyricist|playback)\b/i;

const same = (a: string, b: string) => a.trim().toLowerCase() === b.trim().toLowerCase();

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
function entity(kind: About, cacheKey: string, label: string, sources: Omit<Source, "id">[]): Entity {
  return { kind, cacheKey, label, sources: sources.map((s, i) => ({ ...s, id: `S${i + 1}` })) };
}

export function createGatherer(mb: MusicBrainz, wiki: Wiki) {
  /** The Wikipedia page a MusicBrainz entity links to, or null. Wikipedia failures never sink the lookup. */
  async function wikiSource(links: MbLinks, about: About): Promise<Omit<Source, "id"> | null> {
    try {
      const page = links.wikidataId ? await wiki.pageForWikidata(links.wikidataId)
        : links.wikipediaUrl ? wiki.pageFromUrl(links.wikipediaUrl) : null;
      const ext = page && (await wiki.extract(page.lang, page.title));
      return ext ? { about, name: "Wikipedia", url: ext.url, text: ext.text } : null;
    } catch {
      return null;
    }
  }

  const withWiki = async (mbSource: Omit<Source, "id">, links: MbLinks, about: About) =>
    [mbSource, await wikiSource(links, about)].filter((s): s is Omit<Source, "id"> => s !== null);

  async function albumEntity(rg: MbReleaseGroup, artistName: string): Promise<Entity> {
    const text = `${rg.title} is a release by ${artistName}${rg.firstReleaseYear ? `, first released in ${rg.firstReleaseYear}` : ""}.`;
    const mbSource = { about: "album" as const, name: "MusicBrainz" as const, url: `${MB_SITE}/release-group/${rg.id}`, text };
    return entity("album", `album:${rg.id}`, rg.title, await withWiki(mbSource, rg.links, "album"));
  }

  async function artistEntity(a: MbArtist): Promise<Entity> {
    const from = region(a.country);
    const text = `${a.name} is a ${artistKind(a.type)}${from ? ` from ${from}` : ""}${a.beginYear ? `, active since ${a.beginYear}` : ""}.`;
    const mbSource = { about: "artist" as const, name: "MusicBrainz" as const, url: `${MB_SITE}/artist/${a.id}`, text };
    return entity("artist", `artist:${a.id}`, a.name, await withWiki(mbSource, a.links, "artist"));
  }

  /** A Wikipedia page about the artist, found by search. Only pages that describe a music act count. */
  async function wikipediaArtist(t: NormalizedTrack): Promise<Entity | null> {
    const title = (await wiki.searchTitles(t.artist)).find((x) => same(x.replace(ARTIST_SUFFIX, ""), t.artist));
    const page = title ? await wiki.extract("en", title) : null;
    if (!page || !MUSIC_WORDS.test(page.text.slice(0, 600))) return null;
    return entity("artist", `artist:wp:${page.title.toLowerCase()}`, page.title,
      [{ about: "artist", name: "Wikipedia", url: page.url, text: page.text }]);
  }

  async function wikipediaSong(t: NormalizedTrack): Promise<Entity | null> {
    const title = (await wiki.searchTitles(`"${t.title}" ${t.artist}`))
      .find((x) => same(x.replace(/\s*\([^)]*\)$/, ""), t.title));
    const page = title ? await wiki.extract("en", title) : null;
    if (!page || !page.text.toLowerCase().includes(t.artist.toLowerCase())) return null;
    return entity("song", `song:wp:${page.title.toLowerCase()}`, page.title,
      [{ about: "song", name: "Wikipedia", url: page.url, text: page.text }]);
  }

  async function viaMusicBrainz(t: NormalizedTrack): Promise<Gathered> {
    const rec = await mb.findRecording(t);
    if (rec) {
      const [rg, a, work] = [rec.releaseGroupId ? await mb.releaseGroup(rec.releaseGroupId) : null,
        await mb.artist(rec.artistId), await mb.workLinks(rec.id)];
      const song: SongInfo = { title: rec.title, artist: rec.artistName, album: rg?.title ?? t.album,
        year: rg?.firstReleaseYear, mbid: rec.id };
      const songText = `"${rec.title}" is a recording by ${rec.artistName}` +
        `${rg ? ` on the album ${rg.title}` : ""}${rg?.firstReleaseYear ? ` (${rg.firstReleaseYear})` : ""}.`;
      const songSource = { about: "song" as const, name: "MusicBrainz" as const, url: `${MB_SITE}/recording/${rec.id}`, text: songText };
      const entities = [entity("song", `song:${rec.id}`, rec.title, await withWiki(songSource, work, "song"))];
      if (rg) entities.push(await albumEntity(rg, rec.artistName));
      entities.push(await artistEntity(a));
      return { match: "recording", song, entities };
    }
    const a = await mb.findArtist(t.artist);
    if (a) {
      const rg = t.album ? await mb.findReleaseGroup(t.album, t.artist) : null;
      const entities = rg ? [await albumEntity(rg, a.name)] : [];
      entities.push(await artistEntity(a));
      return { match: "artist", song: { title: t.title, artist: a.name, album: rg?.title ?? t.album, year: rg?.firstReleaseYear }, entities };
    }
    const wpArtist = await wikipediaArtist(t);
    return wpArtist ? { match: "artist", song: inputSong(t), entities: [wpArtist] } : noMatch(t);
  }

  async function viaWikipedia(t: NormalizedTrack): Promise<Gathered> {
    const [songPage, artistPage] = [await wikipediaSong(t), await wikipediaArtist(t)];
    const entities = [songPage, artistPage].filter((e): e is Entity => e !== null);
    if (songPage) return { match: "recording", song: inputSong(t), entities };
    if (artistPage) return { match: "artist", song: inputSong(t), entities };
    return noMatch(t);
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
