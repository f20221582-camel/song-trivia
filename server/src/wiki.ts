import type { Http } from "./http";

/** English first, then Indian languages. */
export const WIKI_LANGS = ["en", "hi", "mr", "bn", "ta", "te", "kn", "ml", "gu", "pa", "ur", "or"] as const;
const MAX_TEXT = 15_000;
const MAX_SENTENCE = 300;

export interface WikiPage { lang: string; title: string; url: string; text: string }

const api = (lang: string) => `https://${lang}.wikipedia.org/w/api.php`;
const pageUrl = (lang: string, title: string) =>
  `https://${lang}.wikipedia.org/wiki/${encodeURIComponent(title.replace(/ /g, "_"))}`;

export function createWiki(http: Http) {
  return {
    async pageForWikidata(qid: string): Promise<{ lang: string; title: string } | null> {
      // Only the sitelinks we can use: the full entity can be megabytes (CPU limit on the free tier).
      const sites = encodeURIComponent(WIKI_LANGS.map((l) => `${l}wiki`).join("|"));
      const data = await http.getJson(
        `https://www.wikidata.org/w/api.php?action=wbgetentities&ids=${encodeURIComponent(qid)}&props=sitelinks&sitefilter=${sites}&format=json`);
      const sitelinks = data?.entities?.[qid]?.sitelinks ?? {};
      for (const lang of WIKI_LANGS) {
        const title = sitelinks[`${lang}wiki`]?.title;
        if (title) return { lang, title };
      }
      return null;
    },

    pageFromUrl(url: string): { lang: string; title: string } | null {
      const m = /^https?:\/\/([a-z-]+)\.wikipedia\.org\/wiki\/([^?#]+)/.exec(url);
      return m ? { lang: m[1], title: decodeURIComponent(m[2]).replace(/_/g, " ") } : null;
    },

    /** Plain-text extract of a page; null if it's missing, empty or a disambiguation page. */
    async extract(lang: string, title: string): Promise<WikiPage | null> {
      const q = `action=query&prop=extracts&explaintext=1&redirects=1&format=json&formatversion=2&titles=${encodeURIComponent(title)}`;
      const page = (await http.getJson(`${api(lang)}?${q}`))?.query?.pages?.[0];
      const text: string = page?.extract?.trim() ?? "";
      if (!page || page.missing || !text || text.includes("may refer to:")) return null;
      return { lang, title: page.title, url: pageUrl(lang, page.title), text: text.slice(0, MAX_TEXT) };
    },

    async searchTitles(query: string): Promise<string[]> {
      const q = `action=query&list=search&srlimit=5&format=json&formatversion=2&srsearch=${encodeURIComponent(query)}`;
      const res = await http.getJson(`${api("en")}?${q}`);
      return (res?.query?.search ?? []).map((r: any) => r.title as string);
    },
  };
}

export type Wiki = ReturnType<typeof createWiki>;

/** The first sentence (up to and including the first ". "), at most 300 characters. */
export function firstSentence(text: string): string {
  const t = text.trim();
  const end = t.indexOf(". ");
  const s = end >= 0 ? t.slice(0, end + 1) : t;
  return s.length > MAX_SENTENCE ? `${s.slice(0, MAX_SENTENCE - 1).trimEnd()}…` : s;
}
