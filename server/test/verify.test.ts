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
  it("does not match an excerpt that only lines up across word boundaries", () => {
    const r = applyCRule({ short: [fact("Claim", "S1", "an old Aramaic hym")], deep: [], unverified: [] }, entity);
    expect(r.short).toEqual([]);
  });
  it("treats Devanagari words as whole words", () => {
    const hindi: Entity = { kind: "song", cacheKey: "song:r1", label: "x", sources: [{ id: "S1", about: "song", name: "Wikipedia",
      url: "https://hi.wikipedia.org/wiki/x", text: "यह गीत एक पुराने अरामी भजन पर आधारित है।" }] };
    expect(applyCRule({ short: [fact("Based on a hymn", "S1", "एक पुराने अरामी भजन पर")], deep: [], unverified: [] }, hindi).short).toHaveLength(1);
    expect(applyCRule({ short: [fact("Claim", "S1", "आधारित है")], deep: [], unverified: [] }, hindi).short).toEqual([]);
  });
});
