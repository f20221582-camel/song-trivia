import { describe, expect, it } from "vitest";
import { createGatherer } from "../src/sources";
import { HttpError } from "../src/http";
import type { MusicBrainz } from "../src/musicbrainz";
import type { Wiki } from "../src/wiki";
import { normalizeTrack } from "../src/normalize";

const rec = { id: "r1", title: "Kandisa", artistId: "a1", artistName: "Indian Ocean", releaseGroupId: "rg1" };
const artist = { id: "a1", name: "Indian Ocean", type: "Group", country: "IN", beginYear: 1990, links: { wikidataId: "Q1" } };
const rg = { id: "rg1", title: "Kandisa", firstReleaseYear: 2000, links: {} };

const fakeMb = (over: Partial<MusicBrainz> = {}): MusicBrainz => ({
  findRecording: async () => rec, workLinks: async () => ({}), artist: async () => artist,
  releaseGroup: async () => rg, findArtist: async () => null, findReleaseGroup: async () => null, ...over,
});
const fakeWiki = (over: Partial<Wiki> = {}): Wiki => ({
  pageForWikidata: async (q) => (q === "Q1" ? { lang: "en", title: "Indian Ocean (band)" } : null),
  pageFromUrl: () => null,
  extract: async (lang, title) => ({ lang, title, url: `https://${lang}.wikipedia.org/wiki/${title}`,
    text: `${title} is an Indian rock band from Delhi.` }),
  searchTitles: async () => [], ...over,
});
const track = (album?: string) => normalizeTrack({ title: "Kandisa", artist: "Indian Ocean", album });
const bandSearch = async (q: string) => (q === "Indian Ocean" ? ["Indian Ocean (band)"] : []);

describe("gatherSources", () => {
  it("recordingMatchBuildsThreeEntitiesInOrder", async () => {
    const g = await createGatherer(fakeMb(), fakeWiki())(track());
    expect(g.match).toBe("recording");
    expect(g.entities.map((e) => e.kind)).toEqual(["song", "album", "artist"]);
    expect(g.entities.map((e) => e.sources[0].id)).toEqual(["S1", "S1", "S1"]);
    expect(g.entities[0].sources[0].text).toContain('"Kandisa" is a recording by Indian Ocean');
    expect(g.song).toEqual({ title: "Kandisa", artist: "Indian Ocean", album: "Kandisa", year: 2000, mbid: "r1" });
  });
  it("wikidataLinkAddsWikipediaSource", async () => {
    const g = await createGatherer(fakeMb(), fakeWiki())(track());
    const artistEntity = g.entities[2];
    expect(artistEntity.cacheKey).toBe("artist:a1");
    expect(artistEntity.sources[1]).toMatchObject({ id: "S2", name: "Wikipedia", about: "artist" });
    expect(g.entities[1].sources).toHaveLength(1);
  });
  it("artistFallbackWithAlbum", async () => {
    const g = await createGatherer(fakeMb({ findRecording: async () => null, findArtist: async () => artist,
      findReleaseGroup: async () => rg }), fakeWiki())(track("Kandisa"));
    expect(g.match).toBe("artist");
    expect(g.entities.map((e) => e.kind)).toEqual(["album", "artist"]);
  });
  it("noMatchWhenNothingFound", async () => {
    const g = await createGatherer(fakeMb({ findRecording: async () => null }), fakeWiki())(track());
    expect(g).toMatchObject({ match: "none", entities: [] });
  });
  it("musicBrainzDownUsesWikipediaSearch", async () => {
    const down = async () => { throw new HttpError(503, "https://musicbrainz.org/ws/2/recording"); };
    const g = await createGatherer(fakeMb({ findRecording: down }), fakeWiki({ searchTitles: bandSearch }))(track());
    expect(g.match).toBe("artist");
    expect(g.entities.map((e) => e.cacheKey)).toEqual(["artist:wp:indian ocean (band)"]);
  });
  it("wikipediaArtistWhenMusicBrainzHasNone", async () => {
    const g = await createGatherer(fakeMb({ findRecording: async () => null }), fakeWiki({ searchTitles: bandSearch }))(track());
    expect(g.match).toBe("artist");
  });
  it("nonMusicPageIsNotAnArtist", async () => {
    const g = await createGatherer(fakeMb({ findRecording: async () => null }), fakeWiki({
      searchTitles: async () => ["Some Channel"],
      extract: async (lang, title) => ({ lang, title, url: "u", text: "Some Channel is a YouTube channel about pranks." }),
    }))(normalizeTrack({ title: "Funny cats", artist: "Some Channel" }));
    expect(g.match).toBe("none");
  });
  it("wikipediaFailureDoesNotBreakMusicBrainzPath", async () => {
    const g = await createGatherer(fakeMb(), fakeWiki({ extract: async () => { throw new HttpError(500, "https://en.wikipedia.org/w"); } }))(track());
    expect(g.match).toBe("recording");
    expect(g.entities[2].sources).toHaveLength(1);
  });
  it("looksUpTheFullArtistBeforeSplittingOnCommas", async () => {
    const asked: string[] = [];
    const g = await createGatherer(fakeMb({ findRecording: async () => null,
      findArtist: async (name) => { asked.push(name); return name === "Earth, Wind & Fire" ? { ...artist, name } : null; } }),
      fakeWiki())(normalizeTrack({ title: "September", artist: "Earth, Wind & Fire" }));
    expect(g.match).toBe("artist");
    expect(asked).toEqual(["Earth, Wind & Fire"]);
  });
  it("fallsBackToTheFirstOfSeveralArtists", async () => {
    const g = await createGatherer(fakeMb({ findRecording: async (t) => (t.artist === "Indian Ocean" ? rec : null) }), fakeWiki())(
      normalizeTrack({ title: "Kandisa", artist: "Indian Ocean, Rahul Ram" }));
    expect(g.match).toBe("recording");
  });
  it("marksResultsDegradedWhenASourceFailed", async () => {
    const wikiDown = await createGatherer(fakeMb(), fakeWiki({ extract: async () => { throw new HttpError(500, "https://en.wikipedia.org/w"); } }))(track());
    expect(wikiDown.entities[2].degraded).toBe(true);
    expect(wikiDown.degraded).toBeFalsy();
    const down = async () => { throw new HttpError(503, "https://musicbrainz.org/ws/2/recording"); };
    expect((await createGatherer(fakeMb({ findRecording: down }), fakeWiki())(track())).degraded).toBe(true);
    expect((await createGatherer(fakeMb(), fakeWiki())(track())).entities.some((e) => e.degraded)).toBe(false);
  });
  it("skipsANonMusicPageWithTheSameNameAndUsesTheBandPage", async () => {
    const extracted: string[] = [];
    const wiki = fakeWiki({
      searchTitles: async (q) => (q === "Indian Ocean" ? ["Indian Ocean", "Indian Ocean (band)", "Indian Ocean Dipole"] : []),
      extract: async (lang, title) => { extracted.push(title); return { lang, title, url: `https://${lang}.wikipedia.org/wiki/${title}`,
        text: title === "Indian Ocean" ? "The Indian Ocean is the third-largest ocean." : `${title} is an Indian rock band from Delhi.` }; } });
    const g = await createGatherer(fakeMb({ findRecording: async () => { throw new HttpError(503, "https://musicbrainz.org/x"); } }), wiki)(track());
    expect(g.entities.map((e) => e.label)).toEqual(["Indian Ocean (band)"]);
    expect(extracted).toEqual(["Indian Ocean (band)"]);
  });
  it("matchesAnArtistWrittenWithDifferentSpacing", async () => {
    const wiki = fakeWiki({ searchTitles: async (q) => (q === "A.R. Rahman" ? ["A. R. Rahman"] : []),
      extract: async (lang, title) => ({ lang, title, url: `https://${lang}.wikipedia.org/wiki/${title}`, text: `${title} is an Indian composer.` }) });
    const t = normalizeTrack({ title: "Kun Faya Kun", artist: "A.R. Rahman, Javed Ali" });
    const g = await createGatherer(fakeMb({ findRecording: async () => { throw new HttpError(503, "https://musicbrainz.org/x"); } }), wiki)(t);
    expect(g.entities.map((e) => e.label)).toEqual(["A. R. Rahman"]);
  });
  const mbDown = async () => { throw new HttpError(503, "https://musicbrainz.org/x"); };
  const songPage = (title: string, mentions: string) => fakeWiki({
    searchTitles: async (q) => (q.startsWith('"') ? [title] : []),
    extract: async (lang, t) => ({ lang, title: t, url: `https://${lang}.wikipedia.org/wiki/${t}`, text: `${t} is a song by ${mentions}.` }) });
  it("findsTheSongFromAYouTubeVideoTitle", async () => {
    const asked: string[] = [];
    const wiki = songPage("Jatt Don't Care", "Karan Aujla");
    const search = wiki.searchTitles;
    wiki.searchTitles = async (q) => { asked.push(q); return search(q); };
    const g = await createGatherer(fakeMb({ findRecording: mbDown }), wiki)(
      normalizeTrack({ title: "Jatt Don't Care (Official Video) | Karan Aujla | Rehaan Records", artist: "Rehaan Records" }));
    expect(g.entities.map((e) => `${e.kind}:${e.label}`)).toContain("song:Jatt Don't Care");
    expect(asked[0]).toBe('"Jatt Don\'t Care" Karan Aujla');
  });
  it("findsASongPageSpelledDifferently", async () => {
    const g = await createGatherer(fakeMb({ findRecording: mbDown }), songPage("Lag Jaa Gale", "Lata Mangeshkar"))(
      normalizeTrack({ title: "Lag Ja Gale", artist: "Lata Mangeshkar" }));
    expect(g.entities[0]).toMatchObject({ kind: "song", label: "Lag Jaa Gale" });
  });
  it("triesTheOtherSideOfADash", async () => {
    const mb = fakeMb({ findRecording: async (t) => (t.title === "Softly" && t.artist === "Karan Aujla" ? rec : null) });
    const g = await createGatherer(mb, fakeWiki())(normalizeTrack({ title: "Karan Aujla - Softly", artist: "Rehaan Records" }));
    expect(g.match).toBe("recording");
  });
  it("triesAtMostFourSongSearchesOnMusicBrainz", async () => {
    let calls = 0;
    const mb = fakeMb({ findRecording: async () => { calls++; return null; } });
    await createGatherer(mb, fakeWiki())(normalizeTrack({ title: "A - B | C | D | E | F", artist: "G" }));
    expect(calls).toBe(4);
  });
  it("aSlowWikipediaDuringTheBackupSearchIsNotAnError", async () => {
    const slow = async () => { throw new HttpError(0, "https://en.wikipedia.org/w/api.php"); };
    const g = await createGatherer(fakeMb({ findRecording: mbDown }), fakeWiki({ searchTitles: slow }))(track());
    expect(g).toMatchObject({ match: "none", entities: [], degraded: true });
  });
});
