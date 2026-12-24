import type { Http } from "./http";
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

const same = (a: string | undefined, b: string) => a?.trim().toLowerCase() === b.trim().toLowerCase();
const year = (date?: string) => (date && /^\d{4}/.test(date) ? Number(date.slice(0, 4)) : undefined);
const search = (entity: string, query: string) =>
  `${MB}/${entity}?query=${encodeURIComponent(query)}&limit=5&fmt=json`;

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
  const reported = album ? rgs.filter((x) => same(x.rg.title, album)) : [];
  const originals = rgs.filter((x) => x.rg["primary-type"] === "Album" && !(x.rg["secondary-types"]?.length));
  const pool = reported.length ? reported : originals.length ? originals : rgs;
  return [...pool].sort((a, b) => a.date.localeCompare(b.date))[0]?.rg;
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
    async findRecording(t: NormalizedTrack): Promise<MbRecording | null> {
      const res = await http.getJson(search("recording", `recording:${luceneQuote(t.title)} AND artist:${luceneQuote(t.artist)}`));
      for (const r of res?.recordings ?? []) {
        if ((r.score ?? 0) < MIN_SCORE || !same(r.title, t.title)) continue;
        const credit = (r["artist-credit"] ?? []).find((c: any) => same(c.name, t.artist) || same(c.artist?.name, t.artist));
        if (!credit) continue;
        const rg = pickReleaseGroup(r.releases ?? [], t.album);
        return { id: r.id, title: r.title, artistId: credit.artist.id, artistName: credit.artist.name ?? credit.name,
          releaseGroupId: rg?.id };
      }
      return null;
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
        (a.score ?? 0) >= MIN_SCORE && (same(a.name, name) || (a.aliases ?? []).some((al: any) => same(al.name, name))));
      return hit ? artist(hit.id) : null;
    },

    async findReleaseGroup(album: string, artistName: string): Promise<MbReleaseGroup | null> {
      const res = await http.getJson(search("release-group", `releasegroup:${luceneQuote(album)} AND artist:${luceneQuote(artistName)}`));
      const hit = (res?.["release-groups"] ?? []).find((g: any) => (g.score ?? 0) >= MIN_SCORE && same(g.title, album));
      return hit ? releaseGroup(hit.id) : null;
    },
  };
}

export type MusicBrainz = ReturnType<typeof createMusicBrainz>;
