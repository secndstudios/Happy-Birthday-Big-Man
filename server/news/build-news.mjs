// Genera public/news.json (unos 30 KB). Lo ejecuta GitHub Actions cada 15 minutos.
import { mkdir, writeFile, readFile } from 'node:fs/promises';
import { parseFeed, toItems } from './lib.mjs';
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
await writeFile(new URL('news.json', out), JSON.stringify({ generated: new Date().toISOString(), items: unique }));
console.log(JSON.stringify(status, null, 1), unique.length, 'noticias');
