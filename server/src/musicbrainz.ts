import type { Http } from "./http";
import { sameName } from "./normalize";
import type { NormalizedTrack } from "./types";

export const MB = "https://musicbrainz.org/ws/2";
const MIN_SCORE = 90;

/** Wraps a value as a Lucene phrase, escaping backslashes and quotes. */
export function luceneQuote(s: string): string {
  return `"${s.replace(/\\/g, "\\\\").replace(/"/g, '\\"')}"`;
}

export interface MbRecording { id: string; title: string; artistId: string; artistName: string; releaseGroupId?: string }
export interface MbLinks { wikidataId?: string; wikipediaUrl?: string }
export interface MbArtist { id: string; name: string; type?: string; country?: string; beginYear?: number; links: MbLinks }
export interface MbReleaseGroup { id: string; title: string; firstReleaseYear?: number; links: MbLinks }

const year = (date?: string) => (date && /^\d{4}/.test(date) ? Number(date.slice(0, 4)) : undefined);
const search = (entity: string, query: string, limit = 5) =>
  `${MB}/${entity}?query=${encodeURIComponent(query)}&limit=${limit}&fmt=json`;
/** Popular songs have hundreds of live, karaoke and compilation recordings; look past the first few. */
const WIDE_LIMIT = 25;

function linksOf(relations: any[] | undefined): MbLinks {
  const links: MbLinks = {};
  for (const r of relations ?? []) {
    const url: string | undefined = r?.url?.resource;
    if (!url) continue;
    if (r.type === "wikidata" && !links.wikidataId) links.wikidataId = url.split("/").filter(Boolean).pop();
    if (r.type === "wikipedia" && !links.wikipediaUrl) links.wikipediaUrl = url;
  }
  return links;
}

/**
 * Which album a recording belongs to: the one the phone reports if it's among the releases,
 * else the earliest original album (no compilation/live/etc. secondary type), else the earliest release.
 */
function pickReleaseGroup(releases: any[], album?: string): any | undefined {
  const rgs = releases.map((r) => ({ rg: r?.["release-group"], date: String(r?.date || "9999") })).filter((x) => x.rg?.id);
  const reported = album ? rgs.filter((x) => sameName(x.rg.title, album)) : [];
  const originals = rgs.filter((x) => x.rg["primary-type"] === "Album" && !(x.rg["secondary-types"]?.length));
  const pool = reported.length ? reported : originals.length ? originals : rgs;
  return [...pool].sort((a, b) => a.date.localeCompare(b.date))[0]?.rg;
}

/** 0: on the album the phone reports; 1: on an original album; 2: anything else (live takes, compilations). */
function recordingRank(releases: any[], album?: string): number {
  const rgs = releases.map((r) => r?.["release-group"]).filter((g) => g?.id);
  if (album && rgs.some((g) => sameName(g.title, album))) return 0;
  if (rgs.some((g) => g["primary-type"] === "Album" && !(g["secondary-types"]?.length))) return 1;
  return 2;
}

export function createMusicBrainz(http: Http) {
  const artist = async (id: string): Promise<MbArtist> => {
    const a = await http.getJson(`${MB}/artist/${id}?inc=url-rels&fmt=json`);
    return { id: a.id, name: a.name, type: a.type ?? undefined, country: a.country ?? undefined,
      beginYear: year(a["life-span"]?.begin), links: linksOf(a.relations) };
  };
  const releaseGroup = async (id: string): Promise<MbReleaseGroup> => {
    const rg = await http.getJson(`${MB}/release-group/${id}?inc=url-rels&fmt=json`);
    return { id: rg.id, title: rg.title, firstReleaseYear: year(rg["first-release-date"]), links: linksOf(rg.relations) };
  };

  return {
    async findRecording(t: Pick<NormalizedTrack, "title" | "artist" | "album">): Promise<MbRecording | null> {
      const base = `recording:${luceneQuote(t.title)} AND artist:${luceneQuote(t.artist)}`;
      // The phone's album narrows hundreds of takes to the right one; search widely only if that finds nothing.
      const queries = t.album ? [search("recording", `${base} AND release:${luceneQuote(t.album)}`, 10), search("recording", base, WIDE_LIMIT)]
        : [search("recording", base, WIDE_LIMIT)];
      const candidates: { r: any; credit: any; rank: number }[] = [];
      for (const url of queries) {
        const res = await http.getJson(url);
        for (const r of res?.recordings ?? []) {
          if ((r.score ?? 0) < MIN_SCORE || !sameName(r.title, t.title)) continue;
          const credit = (r["artist-credit"] ?? []).find((c: any) => sameName(c.name, t.artist) || sameName(c.artist?.name, t.artist));
          if (!credit) continue;
          candidates.push({ r, credit, rank: recordingRank(r.releases ?? [], t.album) });
        }
        if (candidates.length) break;
      }
      // Stable sort: search order breaks ties.
      const best = candidates.sort((a, b) => a.rank - b.rank)[0];
      if (!best) return null;
      const { r, credit } = best;
      const rg = pickReleaseGroup(r.releases ?? [], t.album);
      return { id: r.id, title: r.title, artistId: credit.artist.id, artistName: credit.artist.name ?? credit.name,
        releaseGroupId: rg?.id };
    },

    async workLinks(recordingId: string): Promise<MbLinks> {
      const rec = await http.getJson(`${MB}/recording/${recordingId}?inc=work-rels&fmt=json`);
      const workId = (rec?.relations ?? []).find((r: any) => r.work?.id)?.work.id;
      if (!workId) return {};
      const work = await http.getJson(`${MB}/work/${workId}?inc=url-rels&fmt=json`);
      return linksOf(work?.relations);
    },

    artist,
    releaseGroup,

    async findArtist(name: string): Promise<MbArtist | null> {
      const res = await http.getJson(search("artist", `artist:${luceneQuote(name)}`));
      const hit = (res?.artists ?? []).find((a: any) =>
        (a.score ?? 0) >= MIN_SCORE && (sameName(a.name, name) || (a.aliases ?? []).some((al: any) => sameName(al.name, name))));
      return hit ? artist(hit.id) : null;
    },

    async findReleaseGroup(album: string, artistName: string): Promise<MbReleaseGroup | null> {
      const res = await http.getJson(search("release-group", `releasegroup:${luceneQuote(album)} AND artist:${luceneQuote(artistName)}`));
      const hit = (res?.["release-groups"] ?? []).find((g: any) => (g.score ?? 0) >= MIN_SCORE && sameName(g.title, album));
      return hit ? releaseGroup(hit.id) : null;
    },
  };
}

export type MusicBrainz = ReturnType<typeof createMusicBrainz>;
