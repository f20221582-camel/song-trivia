import { createGeminiWriter } from "./gemini";
import { createHttp, spaced } from "./http";
import { kvFromNamespace } from "./kv";
import { createMusicBrainz } from "./musicbrainz";
import { createGatherer } from "./sources";
import { handleTrivia, type TriviaDeps } from "./trivia";
import type { TrackQuery } from "./types";
import { createWiki } from "./wiki";

export interface Env {
  TRIVIA_KV: KVNamespace;
  GEMINI_API_KEY: string;
  APP_KEY: string;
  MB_CONTACT: string;
  GEMINI_MODEL: string;
}

const MAX_FIELD = 300;
const MB_GAP_MS = 1000;

const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: { "content-type": "application/json; charset=utf-8" } });
const badRequest = (message: string) => json({ status: "error", message }, 400);

/** Compares without stopping at the first difference, so timing doesn't leak the key. */
function sameKey(given: string, expected: string): boolean {
  const a = new TextEncoder().encode(given);
  const b = new TextEncoder().encode(expected);
  let diff = a.length ^ b.length;
  for (let i = 0; i < Math.max(a.length, b.length); i++) diff |= (a[i] ?? 0) ^ (b[i] ?? 0);
  return diff === 0 && expected.length > 0;
}

function parseQuery(body: any): TrackQuery | string {
  if (typeof body !== "object" || body === null) return "body must be a JSON object";
  const { title, artist, album, durationMs } = body;
  for (const [name, v] of [["title", title], ["artist", artist]] as const) {
    if (typeof v !== "string" || !v.trim()) return `${name} is required`;
  }
  if (album !== undefined && album !== null && typeof album !== "string") return "album must be a string";
  if (durationMs !== undefined && durationMs !== null && (typeof durationMs !== "number" || !Number.isFinite(durationMs)))
    return "durationMs must be a number";
  if ([title, artist, album].some((v) => typeof v === "string" && v.length > MAX_FIELD)) return "field too long";
  return { title, artist, album: album ?? undefined, durationMs: durationMs ?? undefined };
}

export function createApp(build: (env: Env) => TriviaDeps) {
  return {
    async fetch(req: Request, env: Env): Promise<Response> {
      const url = new URL(req.url);
      if (req.method !== "POST" || url.pathname !== "/v1/trivia") return json({ status: "error", message: "not found" }, 404);
      if (!sameKey(req.headers.get("X-App-Key") ?? "", env.APP_KEY ?? "")) return json({ status: "error", message: "unauthorized" }, 401);

      let body: unknown;
      try { body = await req.json(); } catch { return badRequest("body must be JSON"); }
      const q = parseQuery(body);
      if (typeof q === "string") return badRequest(q);

      try {
        return json(await handleTrivia(q, build(env)));
      } catch (e) {
        // Never log the request itself (privacy): only what went wrong.
        console.error("trivia failed:", e instanceof Error ? e.stack ?? e.message : String(e));
        return json({ status: "error", message: "internal" }, 500);
      }
    },
  };
}

/** GEMINI_MODEL is a comma-separated list, tried in order. */
export function geminiModels(setting: string | undefined): string[] {
  const list = (setting ?? "").split(",").map((m) => m.trim()).filter(Boolean);
  return list.length ? list : ["gemini-flash-lite-latest", "gemini-flash-latest"];
}

function realDeps(env: Env): TriviaDeps {
  const sleep = (ms: number) => new Promise<void>((r) => setTimeout(r, ms));
  const http = createHttp({ fetch: (u, i) => fetch(u, i), userAgent: `SongTrivia/0.1 ( ${env.MB_CONTACT} )`, sleep });
  const mb = createMusicBrainz(spaced(http, { minGapMs: MB_GAP_MS, now: Date.now, sleep }));
  return {
    kv: kvFromNamespace(env.TRIVIA_KV),
    gather: createGatherer(mb, createWiki(http)),
    writer: createGeminiWriter({ fetch: (u, i) => fetch(u, i), apiKey: env.GEMINI_API_KEY, models: geminiModels(env.GEMINI_MODEL) }),
    now: () => new Date(),
  };
}

export default createApp(realDeps);
