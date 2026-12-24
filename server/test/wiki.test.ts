import { describe, expect, it } from "vitest";
import { createWiki, firstSentence } from "../src/wiki";

const fakeHttp = (routes: Record<string, unknown>) => ({
  getJson: async (url: string) => {
    const hit = Object.keys(routes).find((k) => url.includes(k));
    return hit ? routes[hit] : null;
  },
});
const entity = (qid: string, sitelinks: Record<string, { title: string }>) =>
  ({ [`wbgetentities&ids=${qid}&props=sitelinks`]: { entities: { [qid]: { sitelinks } } } });

describe("wiki", () => {
  it("picksEnglishThenIndianLanguage", async () => {
    const wiki = createWiki(fakeHttp({
      ...entity("Q1", { hiwiki: { title: "इंडियन ओशन" }, enwiki: { title: "Indian Ocean (band)" } }),
      ...entity("Q2", { hiwiki: { title: "इंडियन ओशन" }, dewiki: { title: "X" } }),
      ...entity("Q3", { dewiki: { title: "X" } }),
    }));
    expect(await wiki.pageForWikidata("Q1")).toEqual({ lang: "en", title: "Indian Ocean (band)" });
    expect(await wiki.pageForWikidata("Q2")).toEqual({ lang: "hi", title: "इंडियन ओशन" });
    expect(await wiki.pageForWikidata("Q3")).toBeNull();
  });
  it("parsesWikipediaUrl", () => {
    const wiki = createWiki(fakeHttp({}));
    expect(wiki.pageFromUrl("https://hi.wikipedia.org/wiki/%E0%A4%95")).toEqual({ lang: "hi", title: "क" });
    expect(wiki.pageFromUrl("https://example.com/wiki/X")).toBeNull();
  });
  it("extractBuildsUrlAndText", async () => {
    const wiki = createWiki(fakeHttp({ "prop=extracts": { query: { pages: [
      { title: "Indian Ocean (band)", extract: "Indian Ocean is a band. They formed in 1990." }] } } }));
    expect(await wiki.extract("en", "Indian Ocean (band)")).toEqual({ lang: "en", title: "Indian Ocean (band)",
      url: "https://en.wikipedia.org/wiki/Indian_Ocean_(band)", text: "Indian Ocean is a band. They formed in 1990." });
  });
  it("missingPageIsNull", async () => {
    const wiki = createWiki(fakeHttp({ "prop=extracts": { query: { pages: [{ title: "Nope", missing: true }] } } }));
    expect(await wiki.extract("en", "Nope")).toBeNull();
  });
  it("disambiguationPageIsSkipped", async () => {
    const wiki = createWiki(fakeHttp({ "prop=extracts": { query: { pages: [
      { title: "Kandisa", extract: "Kandisa may refer to:\nKandisa (song)\nKandisa (album)" }] } } }));
    expect(await wiki.extract("en", "Kandisa")).toBeNull();
  });
  it("searchReturnsTitles", async () => {
    const wiki = createWiki(fakeHttp({ "list=search": { query: { search: [{ title: "Indian Ocean (band)" }, { title: "Indian Ocean" }] } } }));
    expect(await wiki.searchTitles("Indian Ocean")).toEqual(["Indian Ocean (band)", "Indian Ocean"]);
  });
  it("firstSentenceStopsAtFirstPeriod", () => {
    expect(firstSentence("Indian Ocean is a band. They formed in 1990.")).toBe("Indian Ocean is a band.");
  });
});
