import { afterEach, describe, expect, it, vi } from "vitest";
import { createApp, geminiModels, type Env } from "../src/index";
import { memoryKv } from "../src/kv";
import type { TriviaDeps } from "../src/trivia";

const env = { APP_KEY: "secret", GEMINI_API_KEY: "g", MB_CONTACT: "c", GEMINI_MODEL: "m", TRIVIA_KV: {} } as unknown as Env;
const deps = (over: Partial<TriviaDeps> = {}): TriviaDeps => ({ kv: memoryKv(), now: () => new Date(0),
  writer: { write: async () => ({ short: [], deep: [], unverified: [] }) },
  gather: async (t) => ({ match: "none", song: { title: t.title, artist: t.artist }, entities: [] }), ...over });
const post = (body: unknown, key: string | null = "secret", path = "/v1/trivia") => new Request(`https://w.dev${path}`, {
  method: "POST", headers: { "content-type": "application/json", ...(key === null ? {} : { "X-App-Key": key }) },
  body: typeof body === "string" ? body : JSON.stringify(body) });
const ok = { title: "Kandisa", artist: "Indian Ocean" };
const app = (over: Partial<TriviaDeps> = {}) => createApp(() => deps(over));

afterEach(() => vi.restoreAllMocks());

describe("worker", () => {
  it("rejectsMissingOrWrongKey", async () => {
    expect((await app().fetch(post(ok, null), env)).status).toBe(401);
    expect((await app().fetch(post(ok, "wrong"), env)).status).toBe(401);
  });
  it("rejectsEverythingWhenAppKeyIsNotSet", async () => {
    expect((await app().fetch(post(ok, ""), { ...env, APP_KEY: "" })).status).toBe(401);
  });
  it("rejectsNonJson", async () => {
    const res = await app().fetch(post("nope"), env);
    expect(res.status).toBe(400);
    expect(await res.json()).toMatchObject({ status: "error" });
  });
  it("rejectsBlankArtist", async () => {
    expect((await app().fetch(post({ title: "x", artist: "  " }), env)).status).toBe(400);
    expect((await app().fetch(post({ title: "x", artist: "y", durationMs: "long" }), env)).status).toBe(400);
    expect((await app().fetch(post({ title: "x", artist: "y", album: 5 }), env)).status).toBe(400);
  });
  it("rejectsOverlongFields", async () => {
    expect((await app().fetch(post({ title: "x".repeat(301), artist: "y" }), env)).status).toBe(400);
  });
  it("returnsTriviaJson", async () => {
    const res = await app().fetch(post(ok), env);
    expect(res.status).toBe(200);
    expect(res.headers.get("content-type")).toContain("application/json");
    expect(await res.json()).toEqual({ status: "no_match" });
  });
  it("unknownRouteIs404", async () => {
    expect((await app().fetch(new Request("https://w.dev/v1/trivia"), env)).status).toBe(404);
    expect((await app().fetch(post(ok, "secret", "/other"), env)).status).toBe(404);
  });
  it("unexpectedErrorIs500", async () => {
    vi.spyOn(console, "error").mockImplementation(() => {});
    const res = await app({ gather: async () => { throw new Error("boom"); } }).fetch(post(ok), env);
    expect(res.status).toBe(500);
    expect(await res.json()).toEqual({ status: "error", message: "internal" });
  });
  it("geminiModelsReadsACommaListAndHasADefault", () => {
    expect(geminiModels("a, b ,")).toEqual(["a", "b"]);
    expect(geminiModels("")).toEqual(["gemini-flash-lite-latest", "gemini-flash-latest"]);
  });
});
