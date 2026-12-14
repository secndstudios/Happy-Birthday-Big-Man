// Genera public/news.json (unos 30 KB). Lo ejecuta GitHub Actions cada 15 minutos.
import { mkdir, writeFile, readFile } from 'node:fs/promises';
import { parseFeed, toItems, ogImage } from './lib.mjs';
import { SOURCES } from './sources.mjs';

const UA = 'StudioNews/1.0 (+https://github.com) regalo personal';
const out = new URL('../../public/', import.meta.url);
await mkdir(out, { recursive: true });

let previous = [];
try { previous = JSON.parse(await readFile(new URL('news.json', out), 'utf8')).items || []; } catch {}

const items = [];
const status = {};
for (const src of SOURCES) {
  try {
    const res = await fetch(src.url, { headers: { 'User-Agent': UA, Accept: 'application/rss+xml, application/xml, text/xml' }, signal: AbortSignal.timeout(15000) });
    if (!res.ok) throw new Error('HTTP ' + res.status);
    const got = toItems(src, parseFeed(await res.text()));
    items.push(...got);
    status[src.url] = got.length;
  } catch (e) {
    // Si una fuente falla, se mantienen sus últimas noticias.
    status[src.url] = 'error: ' + e.message;
    items.push(...previous.filter((p) => p.sourceId === src.id && p.link));
  }
}
const seen = new Set();
const unique = items.filter((i) => !seen.has(i.id) && seen.add(i.id)).sort((a, b) => b.time.localeCompare(a.time));

// Noticias sin imagen válida: se coge la de vista previa del artículo (og:image). Una sola vez por noticia:
// se reutiliza la que ya había, y como mucho 25 peticiones nuevas por pasada, despacio.
const known = new Map(previous.filter((p) => p.image).map((p) => [p.id, p.image]));
let asked = 0;
for (const item of unique) {
  if (item.image) continue;
  if (known.has(item.id)) { item.image = known.get(item.id); continue; }
  if (asked >= 25) continue;
  asked++;
  try {
    const res = await fetch(item.link, { headers: { 'User-Agent': UA, Accept: 'text/html' }, signal: AbortSignal.timeout(10000) });
    if (res.ok) item.image = ogImage((await res.text()).slice(0, 200000));
  } catch {}
  await new Promise((r) => setTimeout(r, 400));
}
// Traducciones e imágenes del servidor de Cloudflare (allí está la IA que traduce).
try {
  const res = await fetch('https://studio-api.unmasked756.workers.dev/news', { headers: { 'User-Agent': UA }, signal: AbortSignal.timeout(60000) });
  if (res.ok) {
    const server = new Map(((await res.json()).items || []).map((i) => [i.id, i]));
    for (const it of unique) {
      const s = server.get(it.id);
      if (s?.translated) { it.orig = s.orig; it.title = s.title; it.translated = true; }
      if (!it.image && s?.image) it.image = s.image;
    }
  }
} catch {}
await writeFile(new URL('news.json', out), JSON.stringify({ generated: new Date().toISOString(), items: unique }));
console.log(JSON.stringify(status, null, 1), unique.length, 'noticias');
