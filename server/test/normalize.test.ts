import { describe, expect, it } from "vitest";
import { normalizeTrack } from "../src/normalize";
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
  it("tries the full artist first, then each name of a comma list", () => {
    expect(n("x", "Indian Ocean, Rahul Ram").artists).toEqual(["Indian Ocean, Rahul Ram", "Indian Ocean", "Rahul Ram"]);
    expect(n("x", "Indian Ocean").artists).toEqual(["Indian Ocean"]);
  });
  it("reads a YouTube video title: drops the decoration, takes the singers named after the bars", () => {
    const t = n("Jatt Don't Care (Official Video) | Karan Aujla | Rehaan Records", "Rehaan Records");
    expect(t.title).toBe("Jatt Don't Care");
    expect(t.titles).toEqual(["Jatt Don't Care"]);
    expect(t.artists).toEqual(["Karan Aujla", "Rehaan Records"]);
  });
  it("tries both sides of a dash when neither side is the channel", () => {
    const t = n("Kesariya - Brahmāstra | Ranbir Kapoor | Pritam | Arijit Singh", "Sony Music India");
    expect(t.title).toBe("Kesariya");
    expect(t.titles).toEqual(["Kesariya", "Brahmāstra"]);
    expect(t.artists).toEqual(["Ranbir Kapoor", "Pritam", "Arijit Singh", "Sony Music India"]);
  });
  it("takes the other side of a dash when one side is the artist", () => {
    expect(n("Karan Aujla - Softly (Official Video)", "Karan Aujla").titles).toEqual(["Softly"]);
    const t = n("Brown Munde - AP Dhillon | Gurinder Gill | Shinda Kahlon", "AP Dhillon");
    expect(t.titles).toEqual(["Brown Munde"]);
    expect(t.artists).toEqual(["AP Dhillon", "Gurinder Gill", "Shinda Kahlon"]);
  });
  it("drops video words written without brackets", () => {
    expect(n("Tum Hi Ho Full Video Song", "T-Series").title).toBe("Tum Hi Ho");
    expect(n("Excuses Official Audio", "AP Dhillon").title).toBe("Excuses");
    expect(n("Raataan Lambiyan - Lyrical Video", "Sony Music India").titles).toEqual(["Raataan Lambiyan"]);
    expect(n("Love Song", "A").title).toBe("Love Song");
  });
  it("drops the film credit Spotify adds after a dash", () => {
    expect(n("Kesariya - From \"Brahmastra\"", "Pritam").titles).toEqual(["Kesariya"]);
  });
  it("cleans YouTube channel names and tries record labels last", () => {
    expect(n("x", "Arijit Singh - Topic").artist).toBe("Arijit Singh");
    expect(n("x", "EdSheeranVEVO").artist).toBe("EdSheeran");
    expect(n("Tum Hi Ho | Arijit Singh", "T-Series").artists).toEqual(["Arijit Singh", "T-Series"]);
  });
  it("sameNameIgnoresCaseSpacesAndPunctuation", () => {
    expect(sameName("A.R. Rahman", "A. R. Rahman")).toBe(true);
    expect(sameName(" indian ocean ", "Indian Ocean")).toBe(true);
    expect(sameName("Indian Ocean", "Indian Ocean (band)")).toBe(false);
    expect(sameName("", "")).toBe(false);
  });
  it("sameNameAllowsDoubledLettersInHindiSpellings", () => {
    expect(sameName("Lag Jaa Gale", "Lag Ja Gale")).toBe(true);
    expect(sameName("Dil Diyaan Gallan", "Dil Diyan Galan")).toBe(true);
    expect(sameName("Tum Hi Ho", "Tum Hi Hoo")).toBe(true);
    expect(sameName("Tum Hi Ho", "Tu Hi Ho")).toBe(false);
  });
  it("mentionsNameFindsTheNameInsideText", () => {
    expect(mentionsName("Composed by A. R. Rahman for the film.", "A.R. Rahman")).toBe(true);
    expect(mentionsName("A Delhi band.", "Indian Ocean")).toBe(false);
  });
});
