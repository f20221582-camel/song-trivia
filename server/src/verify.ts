import type { Entity, EntityFacts, RawFact, RawFacts, SourcedFact, UnverifiedFact } from "./types";

const SHORT_MAX_CHARS = 140;
const SHORT_MAX = 3;
const DEEP_MAX = 6;
const UNVERIFIED_MAX = 3;
const MIN_EXCERPT_WORDS = 4;

/** NFC, lowercase; every run of characters that aren't letters, combining marks or digits becomes one space.
 * Marks (\p{M}) matter: Devanagari vowel signs are marks, and splitting on them would chop one word into several. */
export function normalizeForMatch(s: string): string {
  return s.normalize("NFC").toLowerCase().replace(/[^\p{L}\p{M}\p{N}]+/gu, " ").trim();
}

/**
 * The "C rule": a fact keeps its source only if the cited source exists and contains the fact's
 * excerpt (whole words, ignoring case, punctuation and spacing). Everything else is unverified.
 */
export function applyCRule(raw: RawFacts, entity: Entity): EntityFacts {
  const about = entity.kind;
  const texts = new Map(entity.sources.map((s) => [s.id, ` ${normalizeForMatch(s.text)} `]));
  const failed: UnverifiedFact[] = [];

  const check = (f: RawFact): SourcedFact | null => {
    const source = entity.sources.find((s) => s.id === f.sourceId);
    const excerpt = normalizeForMatch(f.excerpt ?? "");
    const ok = source && excerpt.split(" ").length >= MIN_EXCERPT_WORDS && texts.get(source.id)!.includes(` ${excerpt} `);
    if (ok) return { text: f.text.trim(), about, source: { name: source.name, url: source.url } };
    failed.push({ text: f.text.trim(), about });
    return null;
  };
  const sourced = (facts: RawFact[], max: number) =>
    facts.filter((f) => f.text?.trim()).map(check).filter((f): f is SourcedFact => f !== null).slice(0, max);

  const short = sourced(raw.short.filter((f) => (f.text ?? "").trim().length <= SHORT_MAX_CHARS), SHORT_MAX);
  const deep = sourced(raw.deep, DEEP_MAX);

  const seen = new Set<string>();
  const unverified = [...raw.unverified.map((u) => ({ text: (u.text ?? "").trim(), about })), ...failed]
    .filter((u) => u.text && !seen.has(u.text.toLowerCase()) && seen.add(u.text.toLowerCase()))
    .slice(0, UNVERIFIED_MAX);

  return { short, deep, unverified };
}
