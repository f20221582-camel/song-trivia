import { afterEach, describe, expect, it, vi } from "vitest";
import { memoryKv } from "../src/kv";
import { handleTrivia, type TriviaDeps } from "../src/trivia";
import { AiUnavailableError, type About, type Entity, type FactWriter, type Gathered } from "../src/types";

const src = (about: About) => ({ id: "S1", about, name: "Wikipedia" as const, url: `https://en.wikipedia.org/wiki/${about}`,
  text: `The ${about} is based on an old Aramaic hymn from Kerala. More text follows here.` });
const ent = (kind: About, cacheKey: string): Entity => ({ kind, cacheKey, label: kind, sources: [src(kind)] });
const found = (...entities: Entity[]): Gathered => ({ match: "recording", song: { title: "Kandisa", artist: "Indian Ocean" }, entities });
const good = (prefix: string, n: number) =>
  Array.from({ length: n }, (_, i) => ({ text: `${prefix}${i}`, sourceId: "S1", excerpt: "based on an old Aramaic hymn" }));

function fakeWriter(): FactWriter & { calls: string[] } {
  const calls: string[] = [];
  return { calls, write: async (e) => { calls.push(e.cacheKey); return { short: good(e.kind, 3), deep: good(`${e.kind}-d`, 1), unverified: [] }; } };
}
function deps(gather: (key: string) => Gathered, writer: FactWriter = fakeWriter()) {
  const kv = memoryKv(); let gathers = 0;
  const d: TriviaDeps = { kv, writer, now: () => new Date("2026-12-24T22:00:00Z"),
    gather: async (t) => { gathers++; return gather(t.key); } };
  return { d, kv, gathers: () => gathers };
}
const q = { title: "Kandisa", artist: "Indian Ocean" };
const all3 = () => found(ent("song", "song:r1"), ent("album", "album:rg1"), ent("artist", "artist:a1"));

afterEach(() => vi.restoreAllMocks());

describe("handleTrivia", () => {
  it("composesShortInSongAlbumArtistOrderCappedAtFive", async () => {
    const r = await handleTrivia(q, deps(all3).d);
    if (r.status !== "ready") throw new Error(r.status);
    expect(r.short.map((f) => f.text)).toEqual(["song0", "song1", "song2", "album0", "album1"]);
    expect(r.deep.song.map((f) => f.text)).toEqual(["song-d0"]);
    expect(r.deep.artist).toHaveLength(1);
    expect(r.news).toEqual([]);
    expect(r.generatedAt).toBe("2026-12-24T22:00:00.000Z");
  });
  it("secondCallIsServedFromCache", async () => {
    const writer = fakeWriter(); const { d, gathers } = deps(all3, writer);
    const first = await handleTrivia(q, d); const second = await handleTrivia(q, d);
    expect(second).toEqual(first);
    expect(gathers()).toBe(1);
    expect(writer.calls).toHaveLength(3);
  });
  it("entityFactsAreReusedAcrossSongs", async () => {
    const writer = fakeWriter();
    const { d } = deps((key) => key.endsWith("kandisa")
      ? found(ent("song", "song:r1"), ent("artist", "artist:a1"))
      : found(ent("song", "song:r2"), ent("artist", "artist:a1")), writer);
    await handleTrivia(q, d);
    await handleTrivia({ title: "Bandeh", artist: "Indian Ocean" }, d);
    expect(writer.calls).toEqual(["song:r1", "artist:a1", "song:r2"]);
  });
  it("answersSavedBeforeTheSearchImprovedAreIgnored", async () => {
    const { d, kv, gathers } = deps(all3);
    await kv.put("nomatch:indian ocean|kandisa", true, 60);
    await kv.put("trivia:indian ocean|kandisa", { status: "no_match" }, 60);
    expect((await handleTrivia(q, d)).status).toBe("ready");
    expect(gathers()).toBe(1);
  });
  it("aSongWithNoUsableFactsIsNoMatch", async () => {
    const empty: FactWriter = { write: async () => ({ short: [], deep: [], unverified: [] }) };
    const { d, kv } = deps(all3, empty);
    expect(await handleTrivia(q, d)).toEqual({ status: "no_match" });
    expect(kv.puts.some((p) => p.key.startsWith("trivia2:"))).toBe(false);
  });
  it("noMatchIsCachedForSevenDays", async () => {
    const { d, kv, gathers } = deps(() => ({ match: "none", song: { title: "y", artist: "x" }, entities: [] }));
    expect(await handleTrivia({ title: "y", artist: "x" }, d)).toEqual({ status: "no_match" });
    expect(kv.puts).toContainEqual({ key: "nomatch2:x|y", ttl: 604800 });
    await handleTrivia({ title: "y", artist: "x" }, d);
    expect(gathers()).toBe(1);
  });
  it("aiUnavailableIsNotCached", async () => {
    const failing: FactWriter = { write: async () => { throw new AiUnavailableError(); } };
    const { d, kv } = deps(all3, failing);
    const r = await handleTrivia(q, d);
    expect(r).toEqual({ status: "ai_unavailable", song: { title: "Kandisa", artist: "Indian Ocean" },
      quote: { text: "The song is based on an old Aramaic hymn from Kerala.", source: { name: "Wikipedia", url: "https://en.wikipedia.org/wiki/song" } } });
    expect(kv.puts.some((p) => p.key.startsWith("trivia2:"))).toBe(false);
  });
  it("unverifiedIsKeptOutOfShort", async () => {
    const writer: FactWriter = { write: async () => ({ short: [{ text: "made up", sourceId: "S1", excerpt: "a claim not in the source" }], deep: [], unverified: [] }) };
    const r = await handleTrivia(q, deps(() => found(ent("song", "song:r1")), writer).d);
    if (r.status !== "ready") throw new Error(r.status);
    expect(r.short).toEqual([]);
    expect(r.unverified).toEqual([{ text: "made up", about: "song" }]);
  });
  it("degradedNoMatchIsNotCached", async () => {
    const { d, kv } = deps(() => ({ match: "none", degraded: true, song: { title: "y", artist: "x" }, entities: [] }));
    expect(await handleTrivia({ title: "y", artist: "x" }, d)).toEqual({ status: "no_match" });
    expect(kv.puts).toEqual([]);
  });
  it("degradedResultsAreCachedForOneHourOnly", async () => {
    const degradedArtist = { ...ent("artist", "artist:a1"), degraded: true };
    const { d, kv } = deps(() => found(ent("song", "song:r1"), degradedArtist));
    await handleTrivia(q, d);
    expect(kv.puts).toContainEqual({ key: "facts:artist:a1", ttl: 3600 });
    expect(kv.puts).toContainEqual({ key: "facts:song:r1", ttl: 7776000 });
    expect(kv.puts).toContainEqual({ key: "trivia2:indian ocean|kandisa", ttl: 3600 });
  });
  it("writesEntitiesConcurrently", async () => {
    let started = 0; let release!: () => void; const allStarted = new Promise<void>((r) => { release = r; });
    const writer: FactWriter = { write: async () => { if (++started === 3) release(); await allStarted; return { short: good("x", 1), deep: [], unverified: [] }; } };
    const r = await handleTrivia(q, deps(all3, writer).d);
    expect(r.status).toBe("ready");
  }, 2000);
  it("logsWhyTheAiWasUnavailable", async () => {
    const warn = vi.spyOn(console, "warn").mockImplementation(() => {});
    const failing: FactWriter = { write: async () => { throw new AiUnavailableError("Gemini HTTP 400"); } };
    await handleTrivia(q, deps(all3, failing).d);
    expect(warn).toHaveBeenCalledWith(expect.stringContaining("Gemini HTTP 400"));
  });
});
