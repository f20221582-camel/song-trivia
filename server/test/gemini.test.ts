import { describe, expect, it } from "vitest";
import { buildUserPrompt, createGeminiWriter } from "../src/gemini";
import { AiUnavailableError, type Entity, type SongInfo } from "../src/types";

const entity: Entity = { kind: "song", cacheKey: "song:r1", label: "Kandisa", sources: [
  { id: "S1", about: "song", name: "Wikipedia", url: "https://en.wikipedia.org/wiki/Kandisa", text: "Kandisa is based on an old Aramaic hymn." }] };
const song: SongInfo = { title: "Kandisa", artist: "Indian Ocean", album: "Kandisa" };
const reply = (text: string) => new Response(JSON.stringify({ candidates: [{ content: { parts: [{ text }] } }] }));

function writerWith(res: Response | (() => Response)) {
  const calls: { url: string; init?: RequestInit }[] = [];
  const writer = createGeminiWriter({ apiKey: "k", models: ["gemini-x"],
    fetch: async (url, init) => { calls.push({ url, init }); return typeof res === "function" ? res() : res; } });
  return { writer, calls };
}

describe("gemini writer", () => {
  it("sendsModelUrlKeyHeaderAndJsonMode", async () => {
    const { writer, calls } = writerWith(reply('{"short":[],"deep":[],"unverified":[]}'));
    await writer.write(entity, song);
    expect(calls[0].url).toMatch(/\/models\/gemini-x:generateContent$/);
    expect(new Headers(calls[0].init?.headers).get("x-goog-api-key")).toBe("k");
    const body = JSON.parse(String(calls[0].init?.body));
    expect(body.generationConfig.responseMimeType).toBe("application/json");
    expect(body.systemInstruction.parts[0].text).toContain("in your own words");
    expect(body.systemInstruction.parts[0].text).toContain("Skip what the listener already sees");
  });
  it("promptListsSourcesWithIds", () => {
    const p = buildUserPrompt(entity, song);
    expect(p).toContain("[S1] Wikipedia — https://en.wikipedia.org/wiki/Kandisa");
    expect(p).toContain("Kandisa is based on an old Aramaic hymn.");
    expect(p).toContain("Indian Ocean");
  });
  it("parsesFacts", async () => {
    const { writer } = writerWith(reply('{"short":[{"text":"t","sourceId":"S1","excerpt":"e"}],"deep":[],"unverified":[]}'));
    expect(await writer.write(entity, song)).toEqual({ short: [{ text: "t", sourceId: "S1", excerpt: "e" }], deep: [], unverified: [] });
  });
  it("malformedReplyIsAiUnavailable", async () => {
    await expect(writerWith(reply("not json")).writer.write(entity, song)).rejects.toBeInstanceOf(AiUnavailableError);
    await expect(writerWith(new Response(JSON.stringify({ candidates: [] }))).writer.write(entity, song)).rejects.toBeInstanceOf(AiUnavailableError);
    await expect(writerWith(reply('{"short":[]}')).writer.write(entity, song)).rejects.toBeInstanceOf(AiUnavailableError);
  });
  it("rateLimitIsAiUnavailable", async () => {
    await expect(writerWith(new Response("{}", { status: 429 })).writer.write(entity, song)).rejects.toBeInstanceOf(AiUnavailableError);
  });
  it("networkFailureIsAiUnavailable", async () => {
    const writer = createGeminiWriter({ apiKey: "k", models: ["m"], fetch: async () => { throw new TypeError("fetch failed"); } });
    await expect(writer.write(entity, song)).rejects.toBeInstanceOf(AiUnavailableError);
  });
  it("junkItemsAreDroppedInsteadOfCrashing", async () => {
    const { writer } = writerWith(reply('{"short":[null,{"text":5},{"text":"ok","sourceId":"S1","excerpt":"e"}],"deep":[7],"unverified":[null,{"text":"u"}]}'));
    expect(await writer.write(entity, song)).toEqual({ short: [{ text: "ok", sourceId: "S1", excerpt: "e" }], deep: [], unverified: [{ text: "u" }] });
  });
  it("busyModelFallsBackToTheNextModel", async () => {
    const urls: string[] = [];
    const writer = createGeminiWriter({ apiKey: "k", models: ["lite", "flash"], fetch: async (url) => {
      urls.push(url); return url.includes("/lite:") ? new Response("{}", { status: 503 }) : reply('{"short":[],"deep":[],"unverified":[]}'); } });
    expect(await writer.write(entity, song)).toEqual({ short: [], deep: [], unverified: [] });
    expect(urls.map((u) => u.split("/models/")[1])).toEqual(["lite:generateContent", "flash:generateContent"]);
  });
  it("silentModelTimesOutThenNextModelAnswers", async () => {
    const neverAnswers = (init?: RequestInit) => new Promise<Response>((_, reject) =>
      init?.signal?.addEventListener("abort", () => reject(init.signal!.reason)));
    const writer = createGeminiWriter({ apiKey: "k", models: ["slow", "fast"], timeoutMs: 20, fetch: async (url, init) =>
      url.includes("/slow:") ? neverAnswers(init) : reply('{"short":[],"deep":[],"unverified":[]}') });
    expect(await writer.write(entity, song)).toEqual({ short: [], deep: [], unverified: [] });
  });
  it("everyModelFailingIsAiUnavailable", async () => {
    const neverAnswers = (init?: RequestInit) => new Promise<Response>((_, reject) =>
      init?.signal?.addEventListener("abort", () => reject(init.signal!.reason)));
    const writer = createGeminiWriter({ apiKey: "k", models: ["a", "b"], timeoutMs: 20, fetch: async (url, init) =>
      url.includes("/a:") ? new Response("{}", { status: 503 }) : neverAnswers(init) });
    await expect(writer.write(entity, song)).rejects.toBeInstanceOf(AiUnavailableError);
  });
});
