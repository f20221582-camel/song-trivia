export type FetchFn = (url: string, init?: RequestInit) => Promise<Response>;

export class HttpError extends Error {
  constructor(public status: number, url: string) {
    super(`HTTP ${status} from ${new URL(url).host}`);
    this.name = "HttpError";
  }
}

export interface Http { getJson(url: string): Promise<any | null> }

const RETRY_STATUSES = new Set([429, 503]);
const RETRY_AFTER_MS = 1100;

/** GETs JSON with our User-Agent. 404 → null; one retry on 503/429; any other failure throws HttpError. */
export function createHttp(o: { fetch: FetchFn; userAgent: string; sleep: (ms: number) => Promise<void> }): Http {
  const get = () => ({ headers: { "User-Agent": o.userAgent, Accept: "application/json" } });
  return {
    async getJson(url) {
      let res = await o.fetch(url, get());
      if (RETRY_STATUSES.has(res.status)) {
        await o.sleep(RETRY_AFTER_MS);
        res = await o.fetch(url, get());
      }
      if (res.status === 404) return null;
      if (!res.ok) throw new HttpError(res.status, url);
      return res.json();
    },
  };
}

/** Wraps [http] so calls start at least [minGapMs] apart (MusicBrainz allows about 1 per second). */
export function spaced(http: Http, o: { minGapMs: number; now: () => number; sleep: (ms: number) => Promise<void> }): Http {
  let lastStart: number | undefined;
  let queue: Promise<unknown> = Promise.resolve();
  return {
    getJson(url) {
      const run = queue.then(async () => {
        if (lastStart !== undefined) {
          const wait = o.minGapMs - (o.now() - lastStart);
          if (wait > 0) await o.sleep(wait);
        }
        lastStart = o.now();
        return http.getJson(url);
      });
      queue = run.catch(() => undefined);
      return run;
    },
  };
}
