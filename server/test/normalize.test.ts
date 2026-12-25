import { describe, expect, it } from "vitest";
import { artistCandidates, normalizeTrack } from "../src/normalize";
import { mentionsName, sameName } from "../src/normalize";

describe("normalizeTrack", () => {
  const n = (title: string, artist: string, album?: string) => normalizeTrack({ title, artist, album });
  it("strips remaster/live/feat decorations", () => {
    expect(n("Kandisa - Remastered 2011", "Indian Ocean").title).toBe("Kandisa");
    expect(n("Song (feat. X)", "A").title).toBe("Song");
    expect(n("Song [Live]", "A").title).toBe("Song");
  });
  it("drops a featured artist written without brackets", () => {
    expect(n("Guess featuring billie eilish", "Charli xcx, Billie Eilish").title).toBe("Guess");
    expect(n("Song feat. X", "A").title).toBe("Song");
    expect(n("Song ft. X & Y", "A").title).toBe("Song");
    expect(n("Song Feat X", "A").title).toBe("Song");
  });
  it("leaves words that only look like a feature alone", () => {
    expect(n("Featuring", "A").title).toBe("Featuring");
    expect(n("Feather", "A").title).toBe("Feather");
    expect(n("Dancing with Myself", "A").title).toBe("Dancing with Myself");
  });
  it("keeps meaningful punctuation", () => {
    expect(n("Tu Hai, Pt. 01", "Indian Ocean").title).toBe("Tu Hai, Pt. 01");
  });
  it("keeps the full artist (commas can be part of a name) but drops featured artists", () => {
    expect(n("x", "Earth, Wind & Fire").artist).toBe("Earth, Wind & Fire");
    expect(n("x", "Indian Ocean, Rahul Ram").artist).toBe("Indian Ocean, Rahul Ram");
    expect(n("x", "A feat. B").artist).toBe("A");
    expect(n("x", "Vishal & Shekhar").artist).toBe("Vishal & Shekhar");
  });
  it("builds a lowercase key and drops blank album", () => {
    const t = n("  Kandisa ", " Indian  Ocean ", "  ");
    expect(t.key).toBe("indian ocean|kandisa");
    expect(t.album).toBeUndefined();
  });
  it("tries the full artist first, then the first of a comma list", () => {
    expect(artistCandidates("Indian Ocean, Rahul Ram")).toEqual(["Indian Ocean, Rahul Ram", "Indian Ocean"]);
    expect(artistCandidates("Indian Ocean")).toEqual(["Indian Ocean"]);
  });
  it("sameNameIgnoresCaseSpacesAndPunctuation", () => {
    expect(sameName("A.R. Rahman", "A. R. Rahman")).toBe(true);
    expect(sameName(" indian ocean ", "Indian Ocean")).toBe(true);
    expect(sameName("Indian Ocean", "Indian Ocean (band)")).toBe(false);
    expect(sameName("", "")).toBe(false);
  });
  it("mentionsNameFindsTheNameInsideText", () => {
    expect(mentionsName("Composed by A. R. Rahman for the film.", "A.R. Rahman")).toBe(true);
    expect(mentionsName("A Delhi band.", "Indian Ocean")).toBe(false);
  });
});
