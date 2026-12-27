import type { KvStore } from "./kv";
import { normalizeTrack } from "./normalize";
import { applyCRule } from "./verify";
import { firstSentence } from "./wiki";
import {
  AiUnavailableError, type About, type Entity, type EntityFacts, type FactWriter, type Gathered, type NormalizedTrack,
  type SourcedFact, type TrackQuery, type TriviaResponse,
} from "./types";

const HOUR = 60 * 60;
const DAY = 24 * HOUR;
const TRIVIA_TTL = 30 * DAY;
const FACTS_TTL = 90 * DAY;
const NOMATCH_TTL = 7 * DAY;
const DEGRADED_TTL = HOUR; // a source was down: try again soon instead of keeping a thin answer
const SHORT_TOTAL = 5;
const ORDER: About[] = ["song", "album", "artist"];
// Bumped when the search improves, so songs it used to miss are looked up again.
const TRIVIA = "trivia2:";
const NOMATCH = "nomatch2:";

export interface TriviaDeps {
  kv: KvStore;
  gather: (t: NormalizedTrack) => Promise<Gathered>;
  writer: FactWriter;
  now: () => Date;
}

/** POST /v1/trivia: identify the song, get (cached) facts per entity, compose and cache the answer. */
export async function handleTrivia(q: TrackQuery, d: TriviaDeps): Promise<TriviaResponse> {
  const t = normalizeTrack(q);
  const cached = await d.kv.get<TriviaResponse>(`${TRIVIA}${t.key}`);
  if (cached) return cached;
  if (await d.kv.get(`${NOMATCH}${t.key}`)) return { status: "no_match" };

  const g = await d.gather(t);
  if (g.match === "none" || g.entities.length === 0) {
    if (!g.degraded) await d.kv.put(`${NOMATCH}${t.key}`, true, NOMATCH_TTL);
    return { status: "no_match" };
  }

  const factsFor = async (e: Entity): Promise<[About, EntityFacts]> => {
    const key = `facts:${e.cacheKey}`;
    let f = await d.kv.get<EntityFacts>(key);
    if (!f) {
      f = applyCRule(await d.writer.write(e, g.song), e);
      await d.kv.put(key, f, e.degraded || g.degraded ? DEGRADED_TTL : FACTS_TTL);
    }
    return [e.kind, f];
  };

  let facts: Map<About, EntityFacts>;
  try {
    facts = new Map(await Promise.all(g.entities.map(factsFor))); // in parallel: up to 3 Gemini calls
  } catch (err) {
    if (!(err instanceof AiUnavailableError)) throw err;
    console.warn(`AI unavailable: ${err.message}`);
    // No AI right now: the app shows a short, credited Wikipedia quote. Nothing final is cached.
    const wiki = ORDER.flatMap((k) => g.entities.filter((e) => e.kind === k))
      .flatMap((e) => e.sources).find((s) => s.name === "Wikipedia");
    return { status: "ai_unavailable", song: g.song,
      quote: wiki ? { text: firstSentence(wiki.text), source: { name: "Wikipedia", url: wiki.url } } : null };
  }

  const pick = (k: About) => facts.get(k);
  const result: TriviaResponse = {
    status: "ready",
    song: g.song,
    short: ORDER.flatMap((k) => pick(k)?.short ?? []).slice(0, SHORT_TOTAL),
    deep: Object.fromEntries(ORDER.map((k) => [k, pick(k)?.deep ?? []])) as Record<About, SourcedFact[]>,
    unverified: ORDER.flatMap((k) => pick(k)?.unverified ?? []),
    news: [],
    generatedAt: d.now().toISOString(),
  };
  const degraded = g.degraded || g.entities.some((e) => e.degraded);
  if (result.short.length === 0 && result.unverified.length === 0 && ORDER.every((k) => result.deep[k].length === 0)) {
    // The pages had nothing usable about this song.
    if (!degraded) await d.kv.put(`${NOMATCH}${t.key}`, true, NOMATCH_TTL);
    return { status: "no_match" };
  }
  await d.kv.put(`${TRIVIA}${t.key}`, result, degraded ? DEGRADED_TTL : TRIVIA_TTL);
  return result;
}
