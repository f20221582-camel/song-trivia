import { describe, expect, it } from "vitest";
import { normalizeTrack } from "../src/normalize";

describe("normalizeTrack", () => {
  const n = (title: string, artist: string, album?: string) => normalizeTrack({ title, artist, album });
  it("strips remaster/live/feat decorations", () => {
    expect(n("Kandisa - Remastered 2011", "Indian Ocean").title).toBe("Kandisa");
    expect(n("Song (feat. X)", "A").title).toBe("Song");
    expect(n("Song [Live]", "A").title).toBe("Song");
  });
  it("keeps meaningful punctuation", () => {
    expect(n("Tu Hai, Pt. 01", "Indian Ocean").title).toBe("Tu Hai, Pt. 01");
  });
  it("keeps the first artist but never splits on &", () => {
    expect(n("x", "Indian Ocean, Rahul Ram").artist).toBe("Indian Ocean");
    expect(n("x", "A feat. B").artist).toBe("A");
    expect(n("x", "Vishal & Shekhar").artist).toBe("Vishal & Shekhar");
  });
  it("builds a lowercase key and drops blank album", () => {
    const t = n("  Kandisa ", " Indian  Ocean ", "  ");
    expect(t.key).toBe("indian ocean|kandisa");
    expect(t.album).toBeUndefined();
  });
});
