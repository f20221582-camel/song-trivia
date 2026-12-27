export type About = "song" | "album" | "artist";

export interface TrackQuery { title: string; artist: string; album?: string; durationMs?: number }
/** [titles] and [artists]: the readings of a messy title or credit to try, best first ([title] and [artist] lead). */
export interface NormalizedTrack { title: string; artist: string; album?: string; key: string; titles: string[]; artists: string[] }

export interface Source { id: string; about: About; name: "Wikipedia" | "MusicBrainz"; url: string; text: string }
export interface SongInfo { title: string; artist: string; album?: string; year?: number; mbid?: string }
/** degraded: a source lookup failed, so these facts are cached only briefly. */
export interface Entity { kind: About; cacheKey: string; label: string; sources: Source[]; degraded?: boolean }
/** degraded: MusicBrainz was unreachable, so this result (even no_match) must not be cached long. */
export interface Gathered { match: "recording" | "artist" | "none"; song: SongInfo; entities: Entity[]; degraded?: boolean }

export interface SourcedFact { text: string; about: About; source: { name: string; url: string } }
export interface UnverifiedFact { text: string; about: About }
export interface EntityFacts { short: SourcedFact[]; deep: SourcedFact[]; unverified: UnverifiedFact[] }

export interface RawFact { text: string; sourceId: string; excerpt: string }
export interface RawFacts { short: RawFact[]; deep: RawFact[]; unverified: { text: string }[] }

/** Turns an entity's sources into facts. Gemini is the only implementation; tests use fakes. */
export interface FactWriter { write(entity: Entity, song: SongInfo): Promise<RawFacts> }

/** The AI step can't run right now (quota, outage, unusable reply). Never cached. */
export class AiUnavailableError extends Error {
  constructor(message = "AI unavailable") {
    super(message);
    this.name = "AiUnavailableError";
  }
}

export type TriviaResponse =
  | { status: "ready"; song: SongInfo; short: SourcedFact[]; deep: Record<About, SourcedFact[]>;
      unverified: UnverifiedFact[]; news: []; generatedAt: string }
  | { status: "ai_unavailable"; song: SongInfo; quote: { text: string; source: { name: string; url: string } } | null }
  | { status: "no_match" }
  | { status: "error"; message: string };
