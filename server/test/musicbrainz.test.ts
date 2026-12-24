import { describe, expect, it } from "vitest";
import { createMusicBrainz, luceneQuote } from "../src/musicbrainz";

const fakeHttp = (routes: Record<string, unknown>) => {
  const seen: string[] = [];
  return { seen, getJson: async (url: string) => {
    seen.push(url);
    const hit = Object.keys(routes).find((k) => url.includes(k));
    return hit ? routes[hit] : null;
  } };
};
const recSearch = { recordings: [{ id: "r1", score: 100, title: "Kandisa",
  "artist-credit": [{ name: "Indian Ocean", artist: { id: "a1", name: "Indian Ocean" } }],
  releases: [{ "release-group": { id: "rg1", "primary-type": "Album" } }] }] };

describe("musicbrainz", () => {
  it("escapesQuotesInLuceneQuery", () => {
    expect(luceneQuote('Say "Hello" \\ now')).toBe('"Say \\"Hello\\" \\\\ now"');
  });
  it("finds a confident recording match", async () => {
    const mb = createMusicBrainz(fakeHttp({ "/recording?": recSearch }));
    expect(await mb.findRecording({ title: "Kandisa", artist: "Indian Ocean", key: "k" }))
      .toEqual({ id: "r1", title: "Kandisa", artistId: "a1", artistName: "Indian Ocean", releaseGroupId: "rg1" });
  });
  it("rejects a recording by a different artist or a low score", async () => {
    const wrongArtist = structuredClone(recSearch); wrongArtist.recordings[0]["artist-credit"][0].name = "Someone";
    wrongArtist.recordings[0]["artist-credit"][0].artist.name = "Someone";
    expect(await createMusicBrainz(fakeHttp({ "/recording?": wrongArtist })).findRecording({ title: "Kandisa", artist: "Indian Ocean", key: "k" })).toBeNull();
    const low = structuredClone(recSearch); low.recordings[0].score = 60;
    expect(await createMusicBrainz(fakeHttp({ "/recording?": low })).findRecording({ title: "Kandisa", artist: "Indian Ocean", key: "k" })).toBeNull();
  });
  it("reads wikidata and wikipedia links and years", async () => {
    const mb = createMusicBrainz(fakeHttp({ "/artist/a1": { id: "a1", name: "Indian Ocean", type: "Group", country: "IN",
      "life-span": { begin: "1990" }, relations: [{ type: "wikidata", url: { resource: "https://www.wikidata.org/wiki/Q1667433" } }] } }));
    expect(await mb.artist("a1")).toEqual({ id: "a1", name: "Indian Ocean", type: "Group", country: "IN", beginYear: 1990,
      links: { wikidataId: "Q1667433" } });
  });
  it("finds an artist by alias", async () => {
    const mb = createMusicBrainz(fakeHttp({ "/artist?": { artists: [{ id: "a1", score: 95, name: "Indian Ocean (band)", aliases: [{ name: "Indian Ocean" }] }] },
      "/artist/a1": { id: "a1", name: "Indian Ocean", relations: [] } }));
    expect((await mb.findArtist("indian ocean"))?.id).toBe("a1");
  });
  it("finds a release group by exact title", async () => {
    const mb = createMusicBrainz(fakeHttp({ "/release-group?": { "release-groups": [{ id: "rg1", score: 100, title: "Kandisa" }] },
      "/release-group/rg1": { id: "rg1", title: "Kandisa", "first-release-date": "2000-05-01", relations: [] } }));
    expect(await mb.findReleaseGroup("Kandisa", "Indian Ocean")).toEqual({ id: "rg1", title: "Kandisa", firstReleaseYear: 2000, links: {} });
  });
  it("follows the recording's work to its links", async () => {
    const mb = createMusicBrainz(fakeHttp({
      "/recording/r1": { id: "r1", relations: [{ type: "performance", work: { id: "w1" } }] },
      "/work/w1": { id: "w1", relations: [{ type: "wikipedia", url: { resource: "https://en.wikipedia.org/wiki/Kandisa" } }] } }));
    expect(await mb.workLinks("r1")).toEqual({ wikipediaUrl: "https://en.wikipedia.org/wiki/Kandisa" });
  });
  it("prefers the original album over a compilation, and the album the phone reports", async () => {
    const withComp = structuredClone(recSearch) as any;
    withComp.recordings[0].releases = [
      { date: "2005", "release-group": { id: "rgC", title: "Best Of", "primary-type": "Album", "secondary-types": ["Compilation"] } },
      { date: "2001", "release-group": { id: "rgLater", title: "Kandisa", "primary-type": "Album" } },
      { date: "2000", "release-group": { id: "rg1", title: "Kandisa", "primary-type": "Album" } }];
    const mb = createMusicBrainz(fakeHttp({ "/recording?": withComp }));
    expect((await mb.findRecording({ title: "Kandisa", artist: "Indian Ocean", key: "k" }))?.releaseGroupId).toBe("rg1");
    expect((await mb.findRecording({ title: "Kandisa", artist: "Indian Ocean", album: "Best Of", key: "k" }))?.releaseGroupId).toBe("rgC");
  });
  it("prefers the recording that is on the phone's album, then one on an original album, over a live compilation take", async () => {
    const credit = [{ name: "Indian Ocean", artist: { id: "a1", name: "Indian Ocean" } }];
    const res = { recordings: [
      { id: "rLive", score: 100, title: "Kandisa", "artist-credit": credit,
        releases: [{ date: "2012", "release-group": { id: "rgMtv", title: "The Very Best Of MTV Unplugged", "primary-type": "Album", "secondary-types": ["Compilation", "Live"] } }] },
      { id: "rStudio", score: 100, title: "Kandisa", "artist-credit": credit,
        releases: [{ date: "2000", "release-group": { id: "rgK", title: "Kandisa", "primary-type": "Album" } }] }] };
    const mb = createMusicBrainz(fakeHttp({ "/recording?": res }));
    expect(await mb.findRecording({ title: "Kandisa", artist: "Indian Ocean", album: "Kandisa", key: "k" }))
      .toMatchObject({ id: "rStudio", releaseGroupId: "rgK" });
    expect(await mb.findRecording({ title: "Kandisa", artist: "Indian Ocean", key: "k" }))
      .toMatchObject({ id: "rStudio", releaseGroupId: "rgK" });
  });
  it("searches with the phone's album first, then widely without it", async () => {
    const credit = [{ name: "Queen", artist: { id: "q1", name: "Queen" } }];
    const studio = { recordings: [{ id: "rStudio", score: 100, title: "Bohemian Rhapsody", "artist-credit": credit,
      releases: [{ date: "1975", "release-group": { id: "rgOpera", title: "A Night at the Opera", "primary-type": "Album" } }] }] };
    const http = fakeHttp({ [encodeURIComponent('release:"A Night at the Opera"')]: studio, "/recording?": { recordings: [] } });
    const mb = createMusicBrainz(http);
    expect(await mb.findRecording({ title: "Bohemian Rhapsody", artist: "Queen", album: "A Night at the Opera", key: "k" }))
      .toMatchObject({ id: "rStudio", releaseGroupId: "rgOpera" });
    expect(http.seen).toHaveLength(1);

    const wide = fakeHttp({ [encodeURIComponent("release:")]: { recordings: [] }, "/recording?": studio });
    expect(await createMusicBrainz(wide).findRecording({ title: "Bohemian Rhapsody", artist: "Queen", album: "Some Other Album", key: "k" }))
      .toMatchObject({ id: "rStudio" });
    expect(wide.seen).toHaveLength(2);
    expect(wide.seen[1]).toContain("limit=25");
    expect(wide.seen[1]).not.toContain(encodeURIComponent("release:"));
  });
});
