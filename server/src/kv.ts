export interface KvStore {
  get<T>(key: string): Promise<T | null>;
  put(key: string, value: unknown, ttlSeconds: number): Promise<void>;
}

export function kvFromNamespace(ns: KVNamespace): KvStore {
  return {
    get: <T>(key: string) => ns.get<T>(key, "json"),
    put: (key, value, ttlSeconds) => ns.put(key, JSON.stringify(value), { expirationTtl: ttlSeconds }),
  };
}

/** In-memory store for tests; records every put with its lifetime. */
export function memoryKv(): KvStore & { puts: { key: string; ttl: number }[] } {
  const data = new Map<string, string>();
  const puts: { key: string; ttl: number }[] = [];
  return {
    puts,
    async get<T>(key: string) { const v = data.get(key); return v === undefined ? null : (JSON.parse(v) as T); },
    async put(key, value, ttl) { data.set(key, JSON.stringify(value)); puts.push({ key, ttl }); },
  };
}
