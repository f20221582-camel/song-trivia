# Song Trivia, Plan B: trivia server (Cloudflare Worker + Gemini)

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A Cloudflare Worker with `POST /v1/trivia` that takes a song (title, artist, album) and returns sourced short facts, a longer deep-dive and labelled unverified facts. It identifies the song with MusicBrainz, reads Wikipedia, has Gemini write the facts, checks them against the sources (the "C" rule) and caches everything in Workers KV. Covers design build-order steps 2 and 3.

**Architecture:** Small TypeScript modules with injected dependencies (`fetch`, `sleep`, clock, KV, fact writer), so every module is tested on Node with fakes:
- `normalize` cleans the incoming song;
- `musicbrainz`, `wikidata` and `wikipedia` are thin API clients over one `http` helper;
- `sources` decides what the song is and gathers source texts per entity (song, album, artist);
- `gemini` is the only `FactWriter`;
- `verify` applies the C rule;
- `trivia` composes and caches;
- `index` is the Worker entry point (auth, validation, routing).

**Tech Stack:** TypeScript, Cloudflare Workers + Workers KV, Wrangler CLI, Vitest (Node environment), Gemini API (REST `generateContent`, free tier), MusicBrainz, Wikidata and Wikipedia APIs. No other runtime libraries.

**Spec:** `docs/2026-12-24-song-trivia-design.md` (approved 2026-12-24). Sections 3, 4, 5 and 7 ("Server side") apply. "Recent news" is Plan C.

**Plan series:** A (done: Android detection) · **B (this)** · C (connect the app, real notification, song page, History, news, README).

All paths are relative to the repo root. Server code lives in `server/`; run npm and Wrangler commands from `server/`. Work on a new branch `plan-b-server` cut from `main`. Use a git worktree if the main checkout is on another branch (Android Studio has the main checkout open).

## Prerequisites

- [ ] **P1 (needs the owner's OK, then the agent runs it):** `brew install node`. Check: `node --version` prints v26 or later.
- [ ] **P2 (owner, needed only by Task 10):** a free Cloudflare account at https://dash.cloudflare.com/sign-up.
- [ ] **P3 (owner, needed only by Task 10):** a Gemini API key from https://aistudio.google.com ("Get API key"). The owner pastes it into files and prompts themselves; the agent never types or reads it.

## Global Constraints

- **Endpoint:** `POST /v1/trivia`. Header `X-App-Key` must equal secret `APP_KEY`; otherwise `401`.
- **Request body:** `{ "title": string, "artist": string, "album"?: string, "durationMs"?: number }`. `title` and `artist` must be non-blank and each string ≤ 300 chars; otherwise `400`.
- **Response `status`:** one of `"ready" | "no_match" | "ai_unavailable" | "error"`.
  - `ai_unavailable` is the design's "Gemini unavailable" case: no facts, plus an optional short Wikipedia `quote` for the app only.
- **C rule:** a fact is "sourced" only if its `sourceId` is one of the inputs **and** its `excerpt` appears in that source's text (after normalizing case, punctuation and whitespace) **and** the excerpt has ≥ 4 words. Every other fact becomes `unverified`. Excerpts are never returned to the app.
- **Limits:**
  - short facts: ≤ 140 chars; ≤ 3 per entity, ≤ 5 in the composed response, in the order song → album → artist;
  - deep facts: ≤ 6 per entity;
  - unverified facts: ≤ 3 per entity.
- All fact text in English. Never lyrics. Never copied sentences: only the excerpt may be verbatim, and it is not shown.
- **Cache (KV) keys and lifetimes:**
  - `trivia:<key>`: 30 days;
  - `facts:<entityCacheKey>`: 90 days;
  - `nomatch:<key>`: 7 days;
  - `ai_unavailable` results: never cached.
- **Outbound requests:**
  - every outbound request sends `User-Agent: SongTrivia/0.1 ( <MB_CONTACT> )`;
  - MusicBrainz calls are ≥ 1 000 ms apart, and a 503 or 429 is retried once after 1 100 ms.
- **Secrets** (`GEMINI_API_KEY`, `APP_KEY`, `MB_CONTACT`) live only in Worker secrets and in `server/.dev.vars`, which is git-ignored. Nothing secret is committed.
- **One Gemini request per entity, not per song.** This is a planning call against design §7 ("one Gemini request"). The same section also asks for artist and album facts to be cached and reused across songs, and that needs a separate request per entity. A new song by an already-seen artist costs 1 request; a completely new song costs at most 3.
- **Privacy:** never log request bodies or headers. `console.error` logs only the error message and stack.
- **Gemini:** model name from var `GEMINI_MODEL` (default `gemini-flash-latest`). Before Task 7, check https://ai.google.dev/gemini-api/docs/models and the `generateContent` reference, and use the current free-tier Flash model. Ledger any API-shape difference.

## Review Focus

1. **Quotes and special characters in titles** (`Rock 'n' Roll`, `Say "Hello"`, Devanagari). Expect: the MusicBrainz query stays valid. Tested in Task 3 (`escapesQuotesInLuceneQuery`).
2. **Gemini returns junk:** non-JSON, an empty `candidates` list (safety block), HTTP 429. Expect: `AiUnavailableError`, then an `ai_unavailable` response, never a 500. Tested in Task 7 (`malformedReplyIsAiUnavailable`, `rateLimitIsAiUnavailable`) and Task 8 (`aiUnavailableIsNotCached`).
3. **Excerpt differs only in case, punctuation or spacing**, versus a paraphrased excerpt. Expect: the first is accepted, the second goes to unverified. Tested in Task 6.
4. **Wikipedia disambiguation or missing pages.** Expect: not used as a source. Tested in Task 4 (`disambiguationPageIsSkipped`, `missingPageIsNull`).
5. **Oversized or garbage request bodies.** Expect: `400`, not a crash or a huge MusicBrainz query. Tested in Task 9 (`rejectsOverlongFields`, `rejectsNonJson`).

---

### Task 1: Server project and `normalizeTrack`

**Files:**
- Create: `server/package.json`, `server/tsconfig.json`, `server/vitest.config.ts`, `server/wrangler.toml`, `server/.gitignore`
- Create: `server/src/types.ts`, `server/src/normalize.ts`
- Test: `server/test/normalize.test.ts`

**Interfaces:**
- Produces `server/src/types.ts` (every later task imports from here):
  ```ts
  export type About = "song" | "album" | "artist";
  export interface TrackQuery { title: string; artist: string; album?: string; durationMs?: number }
  export interface NormalizedTrack { title: string; artist: string; album?: string; key: string }
  export interface Source { id: string; about: About; name: "Wikipedia" | "MusicBrainz"; url: string; text: string }
  export interface SongInfo { title: string; artist: string; album?: string; year?: number; mbid?: string }
  export interface Entity { kind: About; cacheKey: string; label: string; sources: Source[] }
  export interface Gathered { match: "recording" | "artist" | "none"; song: SongInfo; entities: Entity[] }
  export interface SourcedFact { text: string; about: About; source: { name: string; url: string } }
  export interface UnverifiedFact { text: string; about: About }
  export interface EntityFacts { short: SourcedFact[]; deep: SourcedFact[]; unverified: UnverifiedFact[] }
  export interface RawFact { text: string; sourceId: string; excerpt: string }
  export interface RawFacts { short: RawFact[]; deep: RawFact[]; unverified: { text: string }[] }
  export interface FactWriter { write(entity: Entity, song: SongInfo): Promise<RawFacts> }
  export class AiUnavailableError extends Error {}
  export type TriviaResponse =
    | { status: "ready"; song: SongInfo; short: SourcedFact[]; deep: Record<About, SourcedFact[]>;
        unverified: UnverifiedFact[]; news: []; generatedAt: string }
    | { status: "ai_unavailable"; song: SongInfo; quote: { text: string; source: { name: string; url: string } } | null }
    | { status: "no_match" }
    | { status: "error"; message: string };
  ```
- Produces `normalizeTrack(q: TrackQuery): NormalizedTrack` in `normalize.ts`.
  - **Title:** drop bracketed groups `(...)`/`[...]` that contain `feat|ft.|featuring|with |remaster|live|version|edit|mix|mono|stereo|acoustic|bonus|from `. Also drop a trailing ` - <segment>` that contains `remaster|live|version|edit|mix|mono|stereo|acoustic`.
  - **Artist:** keep the part before the first `,`, `;`, ` feat.`, ` ft.` or ` featuring ` (never split on `&`).
  - Collapse whitespace and trim both. `album` is trimmed, and becomes undefined when blank.
  - `key` = `${artist.toLowerCase()}|${title.toLowerCase()}`.

- [ ] **Step 1: Scaffold.** In `server/`:
  - `npm init -y`, then `npm install -D wrangler vitest typescript @cloudflare/workers-types` (latest versions).
  - Scripts: `"test": "vitest run"`, `"typecheck": "tsc --noEmit"`, `"dev": "wrangler dev"`, `"deploy": "wrangler deploy"`.
  - `tsconfig.json`: `strict`, `module`/`moduleResolution` `"Bundler"`, `target` `"ES2022"`, `types: ["@cloudflare/workers-types"]`.
  - `vitest.config.ts`: `environment: "node"`.
  - `.gitignore`: `node_modules/`, `.dev.vars`, `.wrangler/`.
  - `wrangler.toml`: `name = "song-trivia"`, `main = "src/index.ts"`, `compatibility_date` = today, `[vars] GEMINI_MODEL = "gemini-flash-latest"`, and a `[[kv_namespaces]]` block with `binding = "TRIVIA_KV"`, `id = "REPLACE_IN_TASK_10"`.

  Check: `npx vitest run` reports "No test files found".

- [ ] **Step 2: Write the failing test**

```ts
import { describe, expect, it } from "vitest";
import { normalizeTrack } from "../src/normalize";

describe("normalizeTrack", () => {
  const n = (title: string, artist: string, album?: string) => normalizeTrack({ title, artist, album });
  it("strips remaster/live/feat decorations", () => {
    expect(n("Kandisa - Remastered 2011", "Indian Ocean").title).toBe("Kandisa");
    expect(n("Song (feat. X)", "A").title).toBe("Song");
    expect(n("Song [Live]", "A").title).toBe("Song");
  });
  it("keeps meaningful punctuation", () => {
    expect(n("Tu Hai, Pt. 01", "Indian Ocean").title).toBe("Tu Hai, Pt. 01");
  });
  it("keeps the first artist but never splits on &", () => {
    expect(n("x", "Indian Ocean, Rahul Ram").artist).toBe("Indian Ocean");
    expect(n("x", "A feat. B").artist).toBe("A");
    expect(n("x", "Vishal & Shekhar").artist).toBe("Vishal & Shekhar");
  });
  it("builds a lowercase key and drops blank album", () => {
    const t = n("  Kandisa ", " Indian  Ocean ", "  ");
    expect(t.key).toBe("indian ocean|kandisa");
    expect(t.album).toBeUndefined();
  });
});
```

- [ ] **Step 3: Run it to see it fail.** Run: `npx vitest run test/normalize.test.ts`. Expected: FAIL, cannot resolve `../src/normalize`.
- [ ] **Step 4: Write `types.ts` and implement `normalizeTrack`** per the rules above.
- [ ] **Step 5: Run the tests.** Run: same command, then `npm run typecheck`. Expected: 4 passed; typecheck exit 0.
- [ ] **Step 6: Commit.**
```bash
git add server docs/superpowers/plans/2026-12-24-server-trivia.md
git commit -m "Server scaffold, shared types, normalizeTrack"
```

---

### Task 2: `http` helper (User-Agent, retry, MusicBrainz spacing)

**Files:** Create `server/src/http.ts`. Test `server/test/http.test.ts`.

**Interfaces:**
- Produces:
  ```ts
  export type FetchFn = (url: string, init?: RequestInit) => Promise<Response>;
  export class HttpError extends Error { constructor(public status: number, url: string) }
  export interface Http { getJson(url: string): Promise<any | null> }   // 404 → null
  export function createHttp(o: { fetch: FetchFn; userAgent: string; sleep: (ms: number) => Promise<void> }): Http
  export function spaced(http: Http, o: { minGapMs: number; now: () => number; sleep: (ms: number) => Promise<void> }): Http
  ```
- `getJson` sends `User-Agent` and `Accept: application/json`.
  - On 503 or 429: `sleep(1100)`, then retry once.
  - Any other non-2xx, or a failed retry: throw `HttpError`.
- `spaced` waits until `minGapMs` has passed since the previous call started.

- [ ] **Step 1: Write the failing test**

```ts
import { describe, expect, it } from "vitest";
import { createHttp, spaced, HttpError } from "../src/http";

const json = (body: unknown, status = 200) => new Response(JSON.stringify(body), { status });

describe("http", () => {
  it("sends the User-Agent and returns JSON", async () => {
    let ua = "";
    const http = createHttp({ fetch: async (_u, init) => { ua = new Headers(init?.headers).get("user-agent")!; return json({ ok: 1 }); },
      userAgent: "SongTrivia/0.1 ( me )", sleep: async () => {} });
    expect(await http.getJson("https://x")).toEqual({ ok: 1 });
    expect(ua).toBe("SongTrivia/0.1 ( me )");
  });
  it("returns null on 404", async () => {
    const http = createHttp({ fetch: async () => json({}, 404), userAgent: "u", sleep: async () => {} });
    expect(await http.getJson("https://x")).toBeNull();
  });
  it("retries once after 1100 ms on 503", async () => {
    const replies = [json({}, 503), json({ ok: 2 })]; const slept: number[] = [];
    const http = createHttp({ fetch: async () => replies.shift()!, userAgent: "u", sleep: async (ms) => { slept.push(ms); } });
    expect(await http.getJson("https://x")).toEqual({ ok: 2 });
    expect(slept).toEqual([1100]);
  });
  it("throws HttpError when the retry also fails", async () => {
    const http = createHttp({ fetch: async () => json({}, 503), userAgent: "u", sleep: async () => {} });
    await expect(http.getJson("https://x")).rejects.toBeInstanceOf(HttpError);
  });
  it("spaces calls at least minGapMs apart", async () => {
    let t = 0; const slept: number[] = [];
    const inner = { getJson: async () => ({}) };
    const s = spaced(inner, { minGapMs: 1000, now: () => t, sleep: async (ms) => { slept.push(ms); t += ms; } });
    await s.getJson("a"); t += 300; await s.getJson("b");
    expect(slept).toEqual([700]);
  });
});
```

- [ ] **Step 2: Run it to see it fail.** `npx vitest run test/http.test.ts`. Expected: FAIL, module not found.
- [ ] **Step 3: Implement `http.ts`** per the interface.
- [ ] **Step 4: Run the tests.** Expected: 5 passed.
- [ ] **Step 5: Commit.** `git add server && git commit -m "http helper: User-Agent, one retry on 503/429, spacing"`

---

### Task 3: MusicBrainz client

**Files:** Create `server/src/musicbrainz.ts`. Test `server/test/musicbrainz.test.ts`.

**Interfaces:**
- Consumes: `Http` (Task 2), `NormalizedTrack` (Task 1).
- Produces:
  ```ts
  export const MB = "https://musicbrainz.org/ws/2";
  export function luceneQuote(s: string): string            // wraps in "…", escapes \ and "
  export interface MbRecording { id: string; title: string; artistId: string; artistName: string; releaseGroupId?: string }
  export interface MbLinks { wikidataId?: string; wikipediaUrl?: string }
  export interface MbArtist { id: string; name: string; type?: string; country?: string; beginYear?: number; links: MbLinks }
  export interface MbReleaseGroup { id: string; title: string; firstReleaseYear?: number; links: MbLinks }
  export function createMusicBrainz(http: Http): {
    findRecording(t: NormalizedTrack): Promise<MbRecording | null>;
    workLinks(recordingId: string): Promise<MbLinks>;        // recording?inc=work-rels → first work → work?inc=url-rels
    artist(id: string): Promise<MbArtist>;                   // artist/{id}?inc=url-rels
    releaseGroup(id: string): Promise<MbReleaseGroup>;       // release-group/{id}?inc=url-rels
    findArtist(name: string): Promise<MbArtist | null>;      // search, then artist(id)
    findReleaseGroup(album: string, artist: string): Promise<MbReleaseGroup | null>;
  }
  ```
- **Matching rules.** Case-insensitive comparisons throughout.
  - `findRecording` searches `recording:${luceneQuote(title)} AND artist:${luceneQuote(artist)}`, `limit=5`. It accepts the first result with `score >= 90`, a title equal to the normalized title, and an `artist-credit` name (or `artist.name`) equal to the normalized artist.
  - `releaseGroupId`: the release-group of the first release whose `release-group.primary-type` is `Album`, else of the first release.
  - `findArtist`: first result with `score >= 90` whose `name` or any `aliases[].name` equals the input.
  - `findReleaseGroup`: first result with `score >= 90` and a title equal to the input.
- **Links:** read from `relations[]`.
  - `type: "wikidata"`: the QID is the last path segment of `url.resource`;
  - `type: "wikipedia"`: `url.resource`.
- **Years** come from `life-span.begin` (artist) and `first-release-date` (release group): the first 4 digits.

- [ ] **Step 1: Write the failing test** (fake `Http` that maps URL substrings to canned JSON; fixtures inline, minimal fields)

```ts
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
});
```

- [ ] **Step 2: Run it to see it fail.** `npx vitest run test/musicbrainz.test.ts`. Expected: FAIL, module not found.
- [ ] **Step 3: Implement `musicbrainz.ts`.** Every URL ends with `fmt=json`. Search URLs use `encodeURIComponent` on the full Lucene query.
- [ ] **Step 4: Run the tests.** Expected: 6 passed.
- [ ] **Step 5: Commit.** `git add server && git commit -m "MusicBrainz client: recording/artist/release-group matching and links"`

---

### Task 4: Wikidata and Wikipedia clients

**Files:** Create `server/src/wiki.ts`. Test `server/test/wiki.test.ts`.

**Interfaces:**
- Consumes: `Http` (Task 2).
- Produces:
  ```ts
  export const WIKI_LANGS = ["en", "hi", "mr", "bn", "ta", "te", "kn", "ml", "gu", "pa", "ur", "or"] as const;
  export interface WikiPage { lang: string; title: string; url: string; text: string }
  export function createWiki(http: Http): {
    pageForWikidata(qid: string): Promise<{ lang: string; title: string } | null>;   // first WIKI_LANGS sitelink
    pageFromUrl(url: string): { lang: string; title: string } | null;              // https://xx.wikipedia.org/wiki/Title
    extract(lang: string, title: string): Promise<WikiPage | null>;                  // null if missing or disambiguation
    searchTitles(query: string): Promise<string[]>;                                  // en.wikipedia list=search, ≤5
  }
  export function firstSentence(text: string): string    // up to and including the first ". ", ≤ 300 chars
  ```
- **Endpoints:**
  - Wikidata: `https://www.wikidata.org/wiki/Special:EntityData/<QID>.json`. Read `entities[QID].sitelinks["<lang>wiki"].title`.
  - Extracts: `https://<lang>.wikipedia.org/w/api.php?action=query&prop=extracts&explaintext=1&redirects=1&format=json&formatversion=2&titles=<t>`. Read `query.pages[0]`.
- **Extract rules:**
  - Missing when `missing: true` or the extract is empty.
  - A disambiguation page is one whose extract contains `may refer to:`.
  - Cut `text` to 15 000 chars.
  - `url` = `https://<lang>.wikipedia.org/wiki/<title with spaces → _, URI-encoded>`.

- [ ] **Step 1: Write the failing test.** Cover each case with the same `fakeHttp` pattern as Task 3:
  - `picksEnglishThenIndianLanguage`: sitelinks `{hiwiki, enwiki}` → `en`; sitelinks `{hiwiki}` only → `hi`; neither → `null`;
  - `parsesWikipediaUrl`: `https://hi.wikipedia.org/wiki/%E0%A4%95` → `{ lang: "hi", title: "क" }`;
  - `extractBuildsUrlAndText`;
  - `missingPageIsNull`;
  - `disambiguationPageIsSkipped`;
  - `firstSentenceStopsAtFirstPeriod`: `"Indian Ocean is a band. They formed in 1990."` → `"Indian Ocean is a band."`.
- [ ] **Step 2: Run it to see it fail.** `npx vitest run test/wiki.test.ts`. Expected: FAIL, module not found.
- [ ] **Step 3: Implement `wiki.ts`.**
- [ ] **Step 4: Run the tests.** Expected: 6 passed.
- [ ] **Step 5: Commit.** `git add server && git commit -m "Wikidata/Wikipedia clients with language fallback"`

---

### Task 5: `gatherSources`: identify the song and collect per-entity sources

**Files:** Create `server/src/sources.ts`. Test `server/test/sources.test.ts`.

**Interfaces:**
- Consumes: the MusicBrainz client (Task 3), the wiki client (Task 4), the `HttpError` type (Task 2), and `NormalizedTrack`, `Gathered`, `Entity`, `Source` (Task 1).
- Produces: `export function createGatherer(mb, wiki): (t: NormalizedTrack) => Promise<Gathered>`.
- **Algorithm** (the spec's matching order):
  1. `rec = mb.findRecording(t)`.
     - If it is found: `match = "recording"`.
     - Song entity, `cacheKey = song:<rec.id>`:
       - a MusicBrainz source: `"<title>" is a recording by <artist>[ on the album <rg.title>][ (<year>)].`;
       - plus the Wikipedia extract of the work's link, if any.
     - Album entity, if `rec.releaseGroupId` is set (`cacheKey = album:<rgid>`):
       - a MusicBrainz source: `<title> is a release by <artist>[, first released in <year>].`;
       - plus the Wikipedia extract of its link.
     - Artist entity, `cacheKey = artist:<artistId>`:
       - a MusicBrainz source: `<name> is a <type lowercased or "music artist">[ from <country>][, active since <beginYear>].`;
       - plus the Wikipedia extract of its link.
  2. If not found: `artist = mb.findArtist(t.artist)`.
     - If it is found: `match = "artist"`, with no song entity.
     - The album comes from `mb.findReleaseGroup(t.album, t.artist)` when `t.album` is set.
     - Album and artist entities are built as above.
  3. If `mb.*` throws (an `HttpError` after the retry, or a network error), MusicBrainz is down or throttled. Use the Wikipedia fallback:
     - **Artist page:** the first `wiki.searchTitles(t.artist)` result whose title, minus a trailing ` (band|musician|singer|group|composer)`, equals the artist (case-insensitive). Use `cacheKey = artist:wp:<lowercased title>`.
     - **Song page:** the first `wiki.searchTitles("\"<title>\" <artist>")` result whose title, minus any trailing `(...)`, equals the title, and whose extract mentions the artist. Use `cacheKey = song:wp:<lowercased title>`.
     - `match` is `"recording"` if a song page was found, else `"artist"` if an artist page was found, else `"none"`.
  4. Otherwise `match = "none"` with `entities: []`.
- **Wikipedia link resolution:** prefer the `wikidataId` (via `pageForWikidata`), else `pageFromUrl(wikipediaUrl)`, else none.
- **Source ids** are `S1…Sn` within each entity.
- **MusicBrainz source URLs:**
  - `https://musicbrainz.org/recording/<id>`
  - `https://musicbrainz.org/release-group/<id>`
  - `https://musicbrainz.org/artist/<id>`
- **Entity order** in `entities`: song, album, artist.
- `song`: `SongInfo` built from the best data: the MusicBrainz title and artist when matched, else the normalized input; the album title, its year and the recording mbid.

- [ ] **Step 1: Write the failing test.** Use hand-written fake `mb`/`wiki` objects; no HTTP. Cases:
  - `recordingMatchBuildsThreeEntitiesInOrder`: kinds `["song","album","artist"]`, ids `S1…`, song MusicBrainz text contains `"Kandisa" is a recording by Indian Ocean`;
  - `wikidataLinkAddsWikipediaSource`: an entity with `wikidataId` gets a second source with `name: "Wikipedia"`;
  - `artistFallbackWithAlbum`: no recording, the artist is found and the album is given → match `"artist"`, kinds `["album","artist"]`;
  - `noMatchWhenNothingFound`: `{ match: "none", entities: [] }`;
  - `musicBrainzDownUsesWikipediaSearch`: `findRecording` throws `HttpError(503)`, and search finds `"Indian Ocean (band)"` → match `"artist"`, cacheKey `artist:wp:indian ocean (band)`.
- [ ] **Step 2: Run it to see it fail.** `npx vitest run test/sources.test.ts`. Expected: FAIL, module not found.
- [ ] **Step 3: Implement `sources.ts`.**
- [ ] **Step 4: Run the tests.** Expected: 5 passed.
- [ ] **Step 5: Commit.** `git add server && git commit -m "gatherSources: recording → artist → Wikipedia fallback, per-entity sources"`

---

### Task 6: `applyCRule`: check facts against their sources

**Files:** Create `server/src/verify.ts`. Test `server/test/verify.test.ts`.

**Interfaces:**
- Consumes: `RawFacts`, `Entity`, `EntityFacts` (Task 1).
- Produces:
  ```ts
  export function normalizeForMatch(s: string): string   // lowercase, non-letter/digit runs (Unicode \p{L}\p{N}) → one space, trim
  export function applyCRule(raw: RawFacts, entity: Entity): EntityFacts
  ```
- **Rules:** see Global Constraints (C rule, limits).
  - A failing short or deep fact becomes `{ text, about: entity.kind }` in `unverified`.
  - A short fact over 140 chars is dropped from `short`, and stays only if it also appears in `deep`.
  - Unverified text is deduped (case-insensitive) and capped at 3.

- [ ] **Step 1: Write the failing test**

```ts
import { describe, expect, it } from "vitest";
import { applyCRule } from "../src/verify";
import type { Entity } from "../src/types";

const entity: Entity = { kind: "song", cacheKey: "song:r1", label: "Kandisa", sources: [
  { id: "S1", about: "song", name: "Wikipedia", url: "https://en.wikipedia.org/wiki/Kandisa",
    text: "Kandisa is based on an old Aramaic hymn, sung by Syrian Christians in Kerala." } ] };
const fact = (text: string, sourceId: string, excerpt: string) => ({ text, sourceId, excerpt });

describe("applyCRule", () => {
  it("keeps a fact whose excerpt matches ignoring case, punctuation and spacing", () => {
    const r = applyCRule({ short: [fact("It draws on an Aramaic hymn.", "S1", "based on an OLD aramaic  hymn")], deep: [], unverified: [] }, entity);
    expect(r.short).toEqual([{ text: "It draws on an Aramaic hymn.", about: "song",
      source: { name: "Wikipedia", url: "https://en.wikipedia.org/wiki/Kandisa" } }]);
  });
  it("moves a paraphrased excerpt to unverified", () => {
    const r = applyCRule({ short: [fact("Claim", "S1", "built on an ancient Aramaic chant")], deep: [], unverified: [] }, entity);
    expect(r.short).toEqual([]);
    expect(r.unverified).toEqual([{ text: "Claim", about: "song" }]);
  });
  it("moves a fact citing an unknown source to unverified", () => {
    const r = applyCRule({ short: [], deep: [fact("Claim", "S9", "based on an old Aramaic hymn")], unverified: [] }, entity);
    expect(r.deep).toEqual([]); expect(r.unverified).toHaveLength(1);
  });
  it("rejects excerpts shorter than 4 words", () => {
    const r = applyCRule({ short: [fact("Claim", "S1", "Aramaic hymn")], deep: [], unverified: [] }, entity);
    expect(r.short).toEqual([]);
  });
  it("drops over-long short facts and caps lists", () => {
    const long = "x".repeat(141);
    const many = Array.from({ length: 5 }, (_, i) => fact(`F${i}`, "S1", "based on an old Aramaic hymn"));
    const r = applyCRule({ short: [fact(long, "S1", "based on an old Aramaic hymn"), ...many], deep: [], unverified: [] }, entity);
    expect(r.short.map((f) => f.text)).toEqual(["F0", "F1", "F2"]);
  });
  it("labels and dedupes the AI's own facts", () => {
    const r = applyCRule({ short: [], deep: [], unverified: [{ text: "A" }, { text: "a" }, { text: "B" }] }, entity);
    expect(r.unverified).toEqual([{ text: "A", about: "song" }, { text: "B", about: "song" }]);
  });
});
```

- [ ] **Step 2: Run it to see it fail.** `npx vitest run test/verify.test.ts`. Expected: FAIL, module not found.
- [ ] **Step 3: Implement `verify.ts`.**
- [ ] **Step 4: Run the tests.** Expected: 6 passed.
- [ ] **Step 5: Commit.** `git add server && git commit -m "C rule: verify excerpts against sources, label the rest unverified"`

---

### Task 7: Gemini fact writer

**Files:** Create `server/src/gemini.ts`. Test `server/test/gemini.test.ts`.

**Interfaces:**
- Consumes: `FetchFn` (Task 2); `Entity`, `SongInfo`, `RawFacts`, `FactWriter`, `AiUnavailableError` (Task 1).
- Produces:
  ```ts
  export const SYSTEM_PROMPT: string
  export function buildUserPrompt(entity: Entity, song: SongInfo): string
  export const RESPONSE_SCHEMA: object
  export function createGeminiWriter(o: { fetch: FetchFn; apiKey: string; model: string }): FactWriter
  ```
- **Request:**
  - `POST https://generativelanguage.googleapis.com/v1beta/models/<model>:generateContent`, with headers `content-type: application/json` and `x-goog-api-key: <apiKey>`.
  - Body: `{ systemInstruction: { parts: [{ text: SYSTEM_PROMPT }] }, contents: [{ role: "user", parts: [{ text: buildUserPrompt(...) }] }], generationConfig: { responseMimeType: "application/json", responseSchema: RESPONSE_SCHEMA, temperature: 0.4 } }`.
- **`RESPONSE_SCHEMA`** (Gemini OpenAPI subset): an object with required arrays `short` and `deep`, whose items are `{ text, sourceId, excerpt }` (all strings, all required), and `unverified`, whose items are `{ text }`.
- **`SYSTEM_PROMPT` must say, in substance:**
  - "You write short, surprising music trivia in English, in your own words."
  - Facts about the given entity only.
  - **short:** 0–3 facts, each ≤ 140 characters.
  - **deep:** 0–6 facts, 1–3 sentences each.
  - Every short or deep fact must cite the `sourceId` of the source that states it, plus an `excerpt`: an exact, contiguous 5–25 word quote copied from that source.
  - **unverified:** 0–3 facts you know but the sources do not state. Leave it empty if unsure.
  - Never invent sources. Never quote lyrics. Never copy sentences into `text`. Omit a fact rather than guess.
- **`buildUserPrompt`:**
  - names the entity kind and label and the song context (title, artist, album);
  - lists each source as `[<id>] <name> — <url>\n<text>`.
- **Reply:** parse `candidates[0].content.parts[0].text` as JSON. Throw `AiUnavailableError` on any of:
  - non-2xx;
  - a missing candidate or part;
  - `JSON.parse` failure;
  - missing arrays.

- [ ] **Step 1: Write the failing test.** Use a fake `fetch` that records the request and returns canned replies. Cases:
  - `sendsModelUrlKeyHeaderAndJsonMode`: the URL ends `/models/gemini-x:generateContent`, the header `x-goog-api-key` is `k`, and `generationConfig.responseMimeType` is `"application/json"`;
  - `promptListsSourcesWithIds`: `buildUserPrompt` contains `[S1] Wikipedia — https://en.wikipedia.org/wiki/Kandisa`;
  - `parsesFacts`: a reply text of `{"short":[{"text":"t","sourceId":"S1","excerpt":"e"}],"deep":[],"unverified":[]}` gives that `RawFacts`;
  - `malformedReplyIsAiUnavailable`: the reply text `"not json"` and `{ candidates: [] }` each reject with `AiUnavailableError`;
  - `rateLimitIsAiUnavailable`: HTTP 429 rejects with `AiUnavailableError`.
- [ ] **Step 2: Run it to see it fail.** `npx vitest run test/gemini.test.ts`. Expected: FAIL, module not found.
- [ ] **Step 3: Implement `gemini.ts`.** First check the request shape against the current `generateContent` reference (see Global Constraints).
- [ ] **Step 4: Run the tests.** Expected: 5 passed.
- [ ] **Step 5: Commit.** `git add server && git commit -m "Gemini fact writer with JSON schema and prompt"`

---

### Task 8: `handleTrivia`: compose, cache, fall back

**Files:** Create `server/src/kv.ts` and `server/src/trivia.ts`. Test `server/test/trivia.test.ts`.

**Interfaces:**
- Consumes: `normalizeTrack` (T1), `Gathered` (T5), `applyCRule` (T6), `FactWriter`/`AiUnavailableError` (T1), `firstSentence` (T4).
- Produces:
  ```ts
  // kv.ts
  export interface KvStore { get<T>(key: string): Promise<T | null>; put(key: string, value: unknown, ttlSeconds: number): Promise<void> }
  export function kvFromNamespace(ns: KVNamespace): KvStore          // get(key,"json"); put(JSON.stringify, { expirationTtl })
  export function memoryKv(): KvStore & { puts: { key: string; ttl: number }[] }   // for tests
  // trivia.ts
  export interface TriviaDeps { kv: KvStore; gather: (t: NormalizedTrack) => Promise<Gathered>; writer: FactWriter; now: () => Date }
  export async function handleTrivia(q: TrackQuery, d: TriviaDeps): Promise<TriviaResponse>
  ```
- **Flow:**
  1. Normalize the request.
  2. Return a cached `trivia:<key>` if one exists.
  3. Return `{ status: "no_match" }` if `nomatch:<key>` is cached.
  4. Gather. If `match === "none"`, store `nomatch:<key>` and return `no_match`.
  5. For each entity, use the cached `facts:<cacheKey>`, or `writer.write`, then `applyCRule`, then store it.
  6. If any `writer.write` throws `AiUnavailableError`, return `ai_unavailable`. Its `quote` is `firstSentence` of the most specific Wikipedia source (song, then album, then artist) as `{ text, source: { name: "Wikipedia", url } }`, or `null`. Nothing is cached for that request; entity facts already stored stay stored.
  7. Compose:
     - `short`: song, album, then artist shorts, capped at 5;
     - `deep`: `{ song, album, artist }` (missing kinds become `[]`);
     - `unverified`: all of them, concatenated;
     - `news: []`;
     - `generatedAt`: `now().toISOString()`.
  8. Store the result as `trivia:<key>` and return it.
- TTLs: see Global Constraints (in seconds: 30 d = 2 592 000, 90 d = 7 776 000, 7 d = 604 800).

- [ ] **Step 1: Write the failing test.** Use `memoryKv`, a fake gatherer and a fake writer. Cases:
  - `composesShortInSongAlbumArtistOrderCappedAtFive`;
  - `secondCallIsServedFromCache`: the gatherer and writer are called once across two calls;
  - `entityFactsAreReusedAcrossSongs`: two songs by the same artist → the writer is called once for `artist:a1`;
  - `noMatchIsCachedForSevenDays`: `puts` contains `{ key: "nomatch:x|y", ttl: 604800 }`;
  - `aiUnavailableIsNotCached`: the writer throws `AiUnavailableError` → `status: "ai_unavailable"`, the quote is the song page's first sentence, and there is no `trivia:` put;
  - `unverifiedIsKeptOutOfShort`: a raw fact with a bad excerpt ends up only in `unverified`.
- [ ] **Step 2: Run it to see it fail.** `npx vitest run test/trivia.test.ts`. Expected: FAIL, module not found.
- [ ] **Step 3: Implement `kv.ts` and `trivia.ts`.**
- [ ] **Step 4: Run the tests.** Expected: 6 passed.
- [ ] **Step 5: Commit.** `git add server && git commit -m "handleTrivia: per-entity facts, caching, ai_unavailable fallback"`

---

### Task 9: Worker entry point

**Files:** Create `server/src/index.ts`. Test `server/test/index.test.ts`.

**Interfaces:**
- Consumes: all of the above.
- Produces:
  ```ts
  export interface Env { TRIVIA_KV: KVNamespace; GEMINI_API_KEY: string; APP_KEY: string; MB_CONTACT: string; GEMINI_MODEL: string }
  export function createApp(build: (env: Env) => TriviaDeps): { fetch(req: Request, env: Env): Promise<Response> }
  export default createApp(realDeps)   // realDeps wires http/spaced(MB, 1000 ms)/musicbrainz/wiki/gatherer/gemini/kvFromNamespace
  ```
- **Routes:**
  - `POST /v1/trivia`:
    - wrong or missing `X-App-Key` → `401`, compared in constant time;
    - body not JSON, `title`/`artist` not non-blank strings, any string field over 300 chars, or `durationMs` not a number when present → `400` with `{ status: "error", message }`;
    - otherwise `200` with the `handleTrivia` result.
    - An unexpected exception → `500` with `{ status: "error", message: "internal" }`, logged with `console.error`.
  - Any other path or method → `404`.
  - All JSON responses carry `content-type: application/json`.
- **`realDeps`** uses:
  - `fetch` = global `fetch`, `sleep` = `setTimeout` promise, `now` = `Date.now`;
  - User-Agent `SongTrivia/0.1 ( ${env.MB_CONTACT} )`.
  - MusicBrainz goes through `spaced(...)`; Wikipedia and Wikidata use the unspaced http.

- [ ] **Step 1: Write the failing test.** Call `createApp(() => fakeDeps).fetch(new Request(...), env)`. Cases:
  - `rejectsMissingOrWrongKey` (401);
  - `rejectsNonJson` (400);
  - `rejectsBlankArtist` (400);
  - `rejectsOverlongFields` (a 301-char title → 400);
  - `returnsTriviaJson` (200, `status` from the fake);
  - `unknownRouteIs404`;
  - `unexpectedErrorIs500`.
- [ ] **Step 2: Run it to see it fail.** `npx vitest run test/index.test.ts`. Expected: FAIL, module not found.
- [ ] **Step 3: Implement `index.ts`.**
- [ ] **Step 4: Run all tests and the typecheck.** Run: `npm test && npm run typecheck`. Expected: all test files pass (50 tests); typecheck exit 0.
- [ ] **Step 5: Commit.** `git add server && git commit -m "Worker entry: auth, validation, routing"`

---

### Task 10: Run it for real (local, then deployed)

**Files:**
- Modify: `server/wrangler.toml` (KV id)
- Create (git-ignored, never committed): `server/.dev.vars`, plus entries in `android/local.properties`

- [ ] **Step 1: Owner signs in.** The owner runs `cd server && npx wrangler login` in their own terminal and approves in the browser. Check: `npx wrangler whoami` shows their account.
- [ ] **Step 2: Create the KV namespace.** Run: `npx wrangler kv namespace create TRIVIA_KV`. Put the printed `id` into `wrangler.toml`.
- [ ] **Step 3: Local secrets.**
  - The agent creates `server/.dev.vars` with `APP_KEY=<openssl rand -hex 24>` and `GEMINI_MODEL=<model chosen in Task 7>`.
  - The owner adds two lines to that file themselves: `GEMINI_API_KEY=<their key>` and `MB_CONTACT=<email or GitHub URL>`.
  - Check: `git status` does not list `.dev.vars`.
- [ ] **Step 4: Local smoke test.**
  - Run `npx wrangler dev` in the background, then `curl -s -X POST localhost:8787/v1/trivia -H "X-App-Key: <APP_KEY>" -H "content-type: application/json" -d '{"title":"Kandisa","artist":"Indian Ocean","album":"Kandisa"}'`.
  - Expected: `"status":"ready"`, at least one `short` fact with a Wikipedia or MusicBrainz source, and no excerpt fields. A second identical call returns in under 1 s (cache).
  - Also try `{"title":"Tu Hai, Pt. 01","artist":"Indian Ocean"}`: expect `ready`.
  - Then `{"title":"Funny cat compilation 2026","artist":"Some Channel"}`: expect `no_match`.
  - Read the facts for sense, and confirm none look copied.
- [ ] **Step 5: Deploy, only after asking the owner.**
  - Run `npx wrangler secret put APP_KEY` and `npx wrangler secret put MB_CONTACT`. The agent pipes in the APP_KEY value; the owner types MB_CONTACT.
  - The owner runs `npx wrangler secret put GEMINI_API_KEY` themselves.
  - Then run `npx wrangler deploy`. Expected: a `https://song-trivia.<subdomain>.workers.dev` URL. Repeat the Kandisa curl against it: `ready`.
- [ ] **Step 6: Hand-off values for Plan C.** Append `trivia.url=<deployed URL>` and `trivia.appKey=<APP_KEY>` to `android/local.properties` (already git-ignored).
- [ ] **Step 7: Commit.** `git add server/wrangler.toml && git commit -m "Wire KV namespace; server deployed"`
