export type FetchFn = (url: string, init?: RequestInit) => Promise<Response>;

export class HttpError extends Error {
  /** [status] 0 means the site never answered within the time limit. */
  constructor(public status: number, url: string) {
    super(status === 0 ? `no answer from ${new URL(url).host}` : `HTTP ${status} from ${new URL(url).host}`);
    this.name = "HttpError";
  }
}

export interface Http { getJson(url: string): Promise<any | null> }

const RETRY_STATUSES = new Set([429, 503]);
const RETRY_AFTER_MS = 1100;
const DEFAULT_TIMEOUT_MS = 8_000;

/** GETs JSON with our User-Agent. 404 → null; one retry on 503/429; no answer within [timeoutMs] or any other failure throws HttpError. */
export function createHttp(o: { fetch: FetchFn; userAgent: string; sleep: (ms: number) => Promise<void>; timeoutMs?: number }): Http {
  const timeoutMs = o.timeoutMs ?? DEFAULT_TIMEOUT_MS;
  const send = async (url: string) => {
    try {
      return await o.fetch(url, { headers: { "User-Agent": o.userAgent, Accept: "application/json" }, signal: AbortSignal.timeout(timeoutMs) });
    } catch (e) {
      const name = (e as Error)?.name;
      if (name === "TimeoutError" || name === "AbortError") throw new HttpError(0, url);
      throw e;
    }
  };
  return {
    async getJson(url) {
      let res = await send(url);
      if (RETRY_STATUSES.has(res.status)) {
        await o.sleep(RETRY_AFTER_MS);
        res = await send(url);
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
