import type { FetchFn } from "./http";
import { AiUnavailableError, type Entity, type FactWriter, type RawFacts, type SongInfo } from "./types";

const API = "https://generativelanguage.googleapis.com/v1beta/models";

export const SYSTEM_PROMPT = `You write short, surprising music trivia in English, in your own words.
Write only about the one entity you are given (a song, an album or an artist), using the numbered sources.

Return JSON with three lists:
- "short": 0 to 3 facts, each at most 140 characters, good enough to show in a phone notification.
- "deep": 0 to 6 facts, each 1 to 3 sentences, for a longer read: the story or thought behind it, how it was made, how it was received.
- "unverified": 0 to 3 interesting things you know about this entity that the sources do NOT state. Leave it empty if you are not sure.

Every "short" and "deep" fact must give:
- "sourceId": the id of the source that states it, such as "S1";
- "excerpt": an exact, contiguous quote of 5 to 25 words copied from that source that supports the fact.

Rules:
- Never invent a source, and never cite a source that doesn't state the fact.
- Never quote lyrics.
- Never copy sentences from the sources into "text"; only "excerpt" may be copied.
- Sources may be in Hindi or another language; still write every fact in English.
- If you are unsure of a fact, leave it out rather than guess.
- Skip what the listener already sees or would find obvious: who performed it, the album or song name, the release year,
  or what kind of act the artist is and where they come from. If the sources hold nothing more interesting, return empty lists.`;

const fact = {
  type: "OBJECT",
  properties: { text: { type: "STRING" }, sourceId: { type: "STRING" }, excerpt: { type: "STRING" } },
  required: ["text", "sourceId", "excerpt"],
};

export const RESPONSE_SCHEMA = {
  type: "OBJECT",
  properties: {
    short: { type: "ARRAY", items: fact },
    deep: { type: "ARRAY", items: fact },
    unverified: { type: "ARRAY", items: { type: "OBJECT", properties: { text: { type: "STRING" } }, required: ["text"] } },
  },
  required: ["short", "deep", "unverified"],
};

export function buildUserPrompt(entity: Entity, song: SongInfo): string {
  const context = [`Song: "${song.title}" by ${song.artist}`, song.album ? `Album: ${song.album}` : null]
    .filter(Boolean).join("\n");
  const sources = entity.sources.map((s) => `[${s.id}] ${s.name} — ${s.url}\n${s.text}`).join("\n\n");
  return `Write trivia about this ${entity.kind}: ${entity.label}\n\n${context}\n\nSources:\n\n${sources}`;
}

const isFactList = (x: unknown) => Array.isArray(x);
const isObj = (x: unknown): x is Record<string, unknown> => typeof x === "object" && x !== null;

/** Keeps only well-formed items: a reply with odd items still yields the good ones instead of crashing later. */
function clean(parsed: any): RawFacts {
  const facts = (list: unknown[]) => list.filter((i): i is Record<string, string> =>
    isObj(i) && typeof i.text === "string" && typeof i.sourceId === "string" && typeof i.excerpt === "string")
    .map((i) => ({ text: i.text, sourceId: i.sourceId, excerpt: i.excerpt }));
  return {
    short: facts(parsed.short),
    deep: facts(parsed.deep),
    unverified: (parsed.unverified as unknown[]).filter((i): i is { text: string } => isObj(i) && typeof i.text === "string")
      .map((i) => ({ text: i.text })),
  };
}

/** The Gemini-backed fact writer. Any failure (quota, outage, unusable reply) is AiUnavailableError. */
const DEFAULT_TIMEOUT_MS = 8_000;

/** Asks each model in turn (the next one only if the last was busy, silent past [timeoutMs], or unusable). */
export function createGeminiWriter(o: { fetch: FetchFn; apiKey: string; models: string[]; timeoutMs?: number }): FactWriter {
  const timeoutMs = o.timeoutMs ?? DEFAULT_TIMEOUT_MS;

  async function ask(model: string, body: unknown) {
    let res: Response;
    try {
      res = await o.fetch(`${API}/${encodeURIComponent(model)}:generateContent`, {
        method: "POST",
        headers: { "content-type": "application/json", "x-goog-api-key": o.apiKey },
        body: JSON.stringify(body),
        signal: AbortSignal.timeout(timeoutMs),
      });
    } catch (e) {
      throw new AiUnavailableError(`Gemini ${model} request failed: ${(e as Error).message}`);
    }
    if (!res.ok) throw new AiUnavailableError(`Gemini ${model} HTTP ${res.status}`);
    try {
      const data: any = await res.json();
      const text = data?.candidates?.[0]?.content?.parts?.[0]?.text;
      const parsed = JSON.parse(text);
      if (!isFactList(parsed?.short) || !isFactList(parsed?.deep) || !isFactList(parsed?.unverified)) throw new Error("missing lists");
      return clean(parsed);
    } catch (e) {
      throw new AiUnavailableError(`Gemini ${model} reply unusable: ${(e as Error).message}`);
    }
  }

  return {
    async write(entity, song) {
      const body = {
        systemInstruction: { parts: [{ text: SYSTEM_PROMPT }] },
        contents: [{ role: "user", parts: [{ text: buildUserPrompt(entity, song) }] }],
        generationConfig: { responseMimeType: "application/json", responseSchema: RESPONSE_SCHEMA, temperature: 0.4 },
      };
      const failures: string[] = [];
      for (const model of o.models) {
        try {
          return await ask(model, body);
        } catch (e) {
          failures.push((e as Error).message);
        }
      }
      throw new AiUnavailableError(failures.join("; ") || "no Gemini model configured");
    },
  };
}
