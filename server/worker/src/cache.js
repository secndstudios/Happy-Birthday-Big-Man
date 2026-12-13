// Caché del Worker. Si una fuente falla, se devuelve el último dato bueno con su hora.
/** Caché del sistema: caches.default en Cloudflare; en Deno Deploy, una caché con nombre. */
export async function store() {
  return globalThis.caches?.default ?? (await caches.open('studio'));
}

export async function cached(ctx, key, ttlSec, fn) {
  const cache = await store();
  const url = 'https://studio-cache.internal/' + encodeURIComponent(key);
  const hit = await cache.match(url);
  const old = hit ? await hit.json() : null;
  if (old && Date.now() - old.at < ttlSec * 1000) return old;
  try {
    const data = await fn();
    const body = { at: Date.now(), data };
    // Se guarda una semana para poder servirlo si la fuente se cae.
    ctx.waitUntil(cache.put(url, new Response(JSON.stringify(body), { headers: { 'Cache-Control': 'max-age=604800' } })));
    return body;
  } catch (e) {
    if (old) return { ...old, stale: true, error: String(e.message || e) };
    throw e;
  }
}

export async function getJson(url, init = {}) {
  const res = await fetch(url, { ...init, headers: { 'User-Agent': 'StudioApp/1.0 (regalo personal)', Accept: 'application/json', ...(init.headers || {}) } });
  if (!res.ok) throw new Error(url.split('?')[0] + ' -> HTTP ' + res.status);
  return res.json();
}

export async function getText(url) {
  const res = await fetch(url, { headers: { 'User-Agent': 'StudioApp/1.0 (regalo personal)' } });
  if (!res.ok) throw new Error(url.split('?')[0] + ' -> HTTP ' + res.status);
  return res.text();
}
