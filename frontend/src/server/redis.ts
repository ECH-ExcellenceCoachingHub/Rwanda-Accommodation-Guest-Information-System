import "server-only";
import { createClient } from "redis";
import { config } from "./config";

function connect() {
  const client = createClient({ url: config().REDIS_URL });
  client.on("error", (err: Error) => console.error("redis error:", err.message));
  return client.connect().then(() => client);
}

type RedisClient = Awaited<ReturnType<typeof connect>>;

const globalForRedis = globalThis as unknown as { ragisRedis?: Promise<RedisClient> };

/** One shared connection per server process (survives dev hot reloads). */
export function redis(): Promise<RedisClient> {
  globalForRedis.ragisRedis ??= connect();
  return globalForRedis.ragisRedis;
}
