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
  it("a request that never answers throws HttpError after timeoutMs", async () => {
    const http = createHttp({ userAgent: "u", sleep: async () => {}, timeoutMs: 20,
      fetch: (_u, init) => new Promise<Response>((_, reject) => init?.signal?.addEventListener("abort", () => reject(init.signal!.reason))) });
    await expect(http.getJson("https://x")).rejects.toBeInstanceOf(HttpError);
  });
});
