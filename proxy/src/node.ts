import { createServer } from "node:http";
import { isIP } from "node:net";
import { createHandler } from "./service.ts";

const port = Number(process.env.PORT ?? "8787");
const host = process.env.PLATFORM_PROXY_HOST ?? "127.0.0.1";
const buckets = new Map<string, { resetsAt: number; used: number }>();
const maxBuckets = 4096;
const useRailwayIngress = Boolean(process.env.RAILWAY_ENVIRONMENT_ID);
const handler = createHandler(process.env, undefined, async (address, endpoint) => {
  const now = Date.now();
  const key = `${endpoint}:${address}`;
  let bucket = buckets.get(key);
  if (!bucket || now >= bucket.resetsAt) {
    if (!bucket && buckets.size >= maxBuckets) return false;
    bucket = { resetsAt: now + 60_000, used: 0 };
    buckets.set(key, bucket);
  }
  bucket.used++;
  return bucket.used <= (endpoint === "city" ? 30 : 20);
});

const cleanup = setInterval(() => {
  const now = Date.now();
  for (const [key, bucket] of buckets) {
    if (now >= bucket.resetsAt) buckets.delete(key);
  }
}, 60_000);
cleanup.unref();

createServer({ headersTimeout: 10_000, requestTimeout: 15_000 }, async (incoming, outgoing) => {
  try {
    const path = incoming.url ?? "/";
    const forwarded = useRailwayIngress ? incoming.headers["x-real-ip"] : undefined;
    const address = typeof forwarded === "string" && isIP(forwarded)
      ? forwarded
      : incoming.socket.remoteAddress ?? "unknown";
    const request = new Request(`http://localhost:${port}${path.startsWith("/") ? path : "/"}`, { method: incoming.method });
    const response = await handler(request, address);
    outgoing.writeHead(response.status, Object.fromEntries(response.headers));
    outgoing.end(response.body ? Buffer.from(await response.arrayBuffer()) : undefined);
  } catch {
    if (!outgoing.headersSent) outgoing.writeHead(503, { "Content-Type": "application/json", "Cache-Control": "no-store" });
    outgoing.end(JSON.stringify({ error: "Market data is temporarily unavailable." }));
  }
}).listen(port, host, () => process.stdout.write(`Platform proxy listening on ${port}\n`));
