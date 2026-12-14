// Studio API (Cloudflare Worker, plan gratis). Las claves viven como secrets del Worker, nunca en la app.
import { cached, store } from './cache.js';
import * as EL from './euroleague.js';
import { football, ALAVES_ROSTER } from './football.js';
import { fetchQuotes, fetchSeries, fetchSearch, fetchLogo, usMarketOpen, PERIODS } from './quotes.js';
import { fetchChannelVideos, fetchChannelSearch } from './youtube.js';
import { parseFeed, toItems, ogImage } from '../../news/lib.mjs';
import { SOURCES } from '../../news/sources.mjs';

const NEWS_UA = 'StudioNews/1.0 (regalo personal)';

/** Noticias generadas en el servidor (las tareas programadas de GitHub no son fiables). */
/** Almacén KV de Cloudflare: el mismo en todo el mundo (la caché es de cada centro de datos). */
async function kvGet(env, key) {
  try { return (await env.STUDIO_KV?.get(key, 'json')) || {}; } catch { return {}; }
}
function kvPut(env, ctx, key, value) {
  if (env.STUDIO_KV) ctx.waitUntil(env.STUDIO_KV.put(key, JSON.stringify(value)).catch(() => {}));
}

const NL = String.fromCharCode(10);

/**
 * Titulares en otros idiomas, traducidos al español con la IA de Cloudflare (Workers AI, parte gratuita).
 * Se traducen por tandas de 20 en una sola petición (lista numerada) y cada titular solo una vez:
 * las traducciones se guardan en KV. En Netlify no hay Workers AI: allí se piden ya traducidas.
 */
async function translateTitles(env, ctx, items) {
  const done = await kvGet(env, 'translations');
  const todo = items.filter((i) => i.lang && i.lang !== 'es' && !done[i.id]).slice(0, 60);
  let changed = false;
  for (let k = 0; env.AI && k < todo.length; k += 20) {
    const batch = todo.slice(k, k + 20);
    try {
      const out = await env.AI.run('@cf/meta/llama-3.3-70b-instruct-fp8-fast', {
        messages: [
          { role: 'system', content: 'Eres traductor de un periódico económico de España. Traduce al español de España cada titular de la lista numerada, con naturalidad. Devuelve la misma lista numerada, un titular por línea, sin añadir nada más.' },
          { role: 'user', content: batch.map((it, j) => (j + 1) + '. ' + it.title).join(NL) },
        ],
        max_tokens: 2000,
      });
      const text = out?.response || out?.choices?.[0]?.message?.content || '';
      for (const line of text.split(NL)) {
        const m = line.match(/^\s*(\d+)[.)]\s*(.+)$/);
        const it = m && batch[Number(m[1]) - 1];
        const t = m && m[2].trim().replace(/^["«“']+|["»”']+$/g, '').trim();
        if (it && t && t.length < 300) { done[it.id] = t; changed = true; }
      }
    } catch {}
  }
  for (const it of items) if (done[it.id] && it.lang !== 'es') { it.orig = it.title; it.title = done[it.id]; it.translated = true; }
  if (changed) {
    // Solo las de las noticias que siguen en portada, para que no crezca sin fin.
    kvPut(env, ctx, 'translations', Object.fromEntries(items.filter((i) => done[i.id]).map((i) => [i.id, done[i.id]])));
  }
}

async function buildNews(ctx, env) {
  // En Netlify (sin Workers AI) se usan las noticias del servidor de Cloudflare, que ya vienen traducidas.
  if (!env.AI && env.PRIMARY_URL) {
    try {
      const r = await fetch(env.PRIMARY_URL + '/news', { headers: { 'User-Agent': NEWS_UA } });
      if (r.ok) { const j = await r.json(); if (j.items?.length) return { items: j.items }; }
    } catch {}
  }
  const items = [];
  const lists = await Promise.all(SOURCES.map(async (src) => {
    try {
      const res = await fetch(src.url, { headers: { 'User-Agent': NEWS_UA, Accept: 'application/rss+xml, application/xml, text/xml' } });
      return res.ok ? toItems(src, parseFeed(await res.text())) : [];
    } catch { return []; }
  }));
  lists.forEach((l) => items.push(...l));
  const seen = new Set();
  const unique = items.filter((i) => !seen.has(i.id) && seen.add(i.id)).sort((a, b) => b.time.localeCompare(a.time));
  if (!unique.length) throw new Error('Ninguna fuente de noticias responde');
  // Imágenes de vista previa ya conocidas (se guardan una semana) y como mucho 15 nuevas por pasada.
  const imgs = await kvGet(env, 'news-images');
  let asked = 0;
  let newImages = false;
  for (const it of unique) {
    if (it.image) continue;
    if (imgs[it.id]) { it.image = imgs[it.id]; continue; }
    if (asked >= 10) continue;
    asked++;
    try {
      const res = await fetch(it.link, { headers: { 'User-Agent': NEWS_UA, Accept: 'text/html' } });
      if (res.ok) { it.image = ogImage((await res.text()).slice(0, 200000)); if (it.image) { imgs[it.id] = it.image; newImages = true; } }
    } catch {}
  }
  await translateTitles(env, ctx, unique);
  if (newImages) kvPut(env, ctx, 'news-images', Object.fromEntries(unique.filter((i) => imgs[i.id]).map((i) => [i.id, imgs[i.id]])));
  return { items: unique };
}

const json = (body, status = 200, maxAge = 30) =>
  new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json; charset=utf-8', 'Cache-Control': 'public, max-age=' + maxAge } });

const out = (r, extra = {}) => ({ updated: new Date(r.at).toISOString(), ...(r.stale ? { stale: true } : {}), ...extra, ...r.data });

async function euroGames(ctx) {
  const season = EL.seasonCode();
  return { season, ...(await cached(ctx, 'el-games-' + season, 600, () => EL.fetchGames(season).then((games) => ({ games })))) };
}

/** Partido del Baskonia que se juega ahora (de 30 min antes a 3 h después de la hora). */
async function euroLive(ctx) {
  const { season, data } = await euroGames(ctx);
  const now = Date.now();
  const g = data.games.find((x) => now > Date.parse(x.time) - 30 * 60e3 && now < Date.parse(x.time) + 3 * 3600e3);
  if (!g) return [];
  const r = await cached(ctx, 'el-live-' + season + '-' + g.gameCode, 30, async () => {
    const [header, box, pbp] = await Promise.all(['Header', 'Boxscore', 'PlaybyPlay'].map((w) => EL.fetchLive(season, g.gameCode, w).catch(() => null)));
    return { game: EL.mapLive(g, header, box, pbp) };
  });
  return [r.data.game];
}

async function footballLive(ctx, env) {
  if (!env.FOOTBALL_DATA_KEY) return [];
  const r = await cached(ctx, 'fb-live', 60, () => football(env).live(env).then((games) => ({ games })));
  return r.data.games;
}

async function route(url, env, ctx) {
  const p = url.pathname.replace(/\/+$/, '') || '/';
  const q = url.searchParams;

  if (p === '/' || p === '/health') return json({ ok: true, name: 'Studio API', keys: { twelveData: !!env.TWELVE_DATA_KEY, footballData: !!env.FOOTBALL_DATA_KEY, youtube: !!env.YOUTUBE_KEY } }, 200, 0);

  if (p === '/news') {
    const r = await cached(ctx, 'news5', 900, () => buildNews(ctx, env));
    return json({ generated: new Date(r.at).toISOString(), ...(r.stale ? { stale: true } : {}), items: r.data.items }, 200, 300);
  }

  if (p === '/live') {
    const [b, f] = await Promise.all([euroLive(ctx).catch(() => []), footballLive(ctx, env).catch(() => [])]);
    return json({ updated: new Date().toISOString(), games: [...b, ...f] }, 200, 20);
  }

  if (p === '/fixtures') {
    const { data } = await euroGames(ctx);
    const now = Date.now();
    const bas = EL.toFixtures(data.games.filter((g) => Date.parse(g.time) > now - 5 * 86400e3).slice(0, 8));
    let ala = [];
    if (env.FOOTBALL_DATA_KEY) {
      ala = (await cached(ctx, 'fb-fixtures', 3600, () => football(env).fixtures(env).then((list) => ({ list }))).catch(() => ({ data: { list: [] } }))).data.list;
    }
    return json({ updated: new Date().toISOString(), fixtures: [...bas, ...ala].sort((a, b) => Date.parse(a.time) - Date.parse(b.time)) }, 200, 300);
  }

  if (p === '/players') {
    const team = q.get('team') || 'baskonia';
    if (team === 'alaves') {
      // Con las fotos que busca GitHub Actions cada semana; si no hay copia, la plantilla sin fotos.
      const r = await cached(ctx, 'alaves-copy', 3600, () => fetch(env.PAGES_URL + '/api/players-alaves.json').then((x) => { if (!x.ok) throw new Error('HTTP ' + x.status); return x.json(); }))
        .catch(() => ({ data: { teams: [{ team: 'alaves', sport: 'football', club: 'Alavés', manual: true, players: ALAVES_ROSTER }] } }));
      return json({ teams: r.data.teams }, 200, 3600);
    }
    const season = EL.seasonCode();
    const r = await cached(ctx, 'el-people-' + season, 86400, () => EL.fetchPeople(season).then((players) => ({ players })));
    return json({ updated: new Date(r.at).toISOString(), teams: [{ team: 'baskonia', sport: 'basket', club: 'Baskonia', players: r.data.players }] }, 200, 3600);
  }

  if (p === '/player') {
    const id = q.get('id') || '';
    if (id.startsWith('al-')) return json({ error: 'Sin estadísticas en la versión gratuita de football-data.org' }, 404, 3600);
    // Las medias las calcula GitHub Actions con todos los partidos (sin el límite de 50 peticiones del Worker).
    const r = await cached(ctx, 'seasons-copy', 600, () => fetch(env.PAGES_URL + '/api/seasons.json').then((x) => { if (!x.ok) throw new Error('HTTP ' + x.status); return x.json(); }));
    const s = r.data.players?.[id];
    return s ? json({ updated: r.data.updated, ...s }, 200, 600) : json({ error: 'Sin partidos esta temporada' }, 404, 600);
  }

  if (p === '/quotes') {
    if (!env.TWELVE_DATA_KEY) return json({ error: 'Falta la clave de Twelve Data' }, 503, 0);
    const symbols = (q.get('symbols') || '').split(',').map((s) => s.trim().toUpperCase()).filter(Boolean).slice(0, 20);
    if (!symbols.length) return json({ quotes: [] });
    // Cada valor se guarda por separado. El plan gratis permite 8 consultas por minuto, así que en cada
    // petición se renuevan como mucho 7 (los más viejos) y el resto se sirve de la caché.
    const ttl = (usMarketOpen() ? 900 : 7200) * 1000;
    const cache = await store();
    const keyOf = (s) => 'https://studio-cache.internal/q1-' + encodeURIComponent(s);
    const now = Date.now();
    const entries = await Promise.all(symbols.map(async (s) => { const r = await cache.match(keyOf(s)); return r ? r.json() : null; }));
    const stale = symbols.map((s, i) => [s, entries[i]?.at || 0]).filter(([, at]) => now - at > ttl).sort((a, b) => a[1] - b[1]).slice(0, 7).map(([s]) => s);
    if (stale.length) {
      try {
        for (const quote of await fetchQuotes(env, stale)) {
          const i = symbols.indexOf(quote.id);
          if (i < 0) continue;
          entries[i] = { at: now, quote };
          ctx.waitUntil(cache.put(keyOf(quote.id), new Response(JSON.stringify(entries[i]), { headers: { 'Cache-Control': 'max-age=604800' } })));
        }
      } catch (e) { /* se sirve lo último que haya */ }
    }
    const got = entries.filter(Boolean);
    const at = got.length ? Math.min(...got.map((e) => e.at)) : now;
    return json({ updated: new Date(at).toISOString(), delayed: true, quotes: got.map((e) => e.quote) }, 200, 60);
  }

  if (p === '/series') {
    if (!env.TWELVE_DATA_KEY) return json({ error: 'Falta la clave de Twelve Data' }, 503, 0);
    const symbol = (q.get('symbol') || '').toUpperCase();
    const per = PERIODS[q.get('per')] ? q.get('per') : '1D';
    const ttl = per === '1D' ? (usMarketOpen() ? 900 : 7200) : per === '1S' ? 3600 : 43200;
    const r = await cached(ctx, 's2-' + symbol + '-' + per, ttl, () => fetchSeries(env, symbol, per).then((s) => ({ symbol, per, ...s })));
    return json(out(r), 200, 300);
  }

  if (p === '/logo') {
    if (!env.TWELVE_DATA_KEY) return json({ error: 'Falta la clave de Twelve Data' }, 503, 0);
    const symbol = (q.get('symbol') || '').toUpperCase().slice(0, 20);
    if (!symbol || symbol.includes('/')) return json({ symbol, url: null }, 200, 86400);
    const r = await cached(ctx, 'logo-' + symbol, 30 * 86400, () => fetchLogo(env, symbol));
    return json(r.data, 200, 86400);
  }

  if (p === '/symbols') {
    if (!env.TWELVE_DATA_KEY) return json({ error: 'Falta la clave de Twelve Data' }, 503, 0);
    const term = (q.get('q') || '').trim().slice(0, 40);
    if (term.length < 2) return json({ results: [] });
    const r = await cached(ctx, 'sym-' + term.toLowerCase(), 86400, () => fetchSearch(env, term).then((results) => ({ results })));
    return json(out(r), 200, 3600);
  }

  if (p === '/yt/search') {
    if (!env.YOUTUBE_KEY) return json({ error: 'Falta la clave de YouTube' }, 503, 0);
    const term = (q.get('q') || '').trim().slice(0, 60);
    if (term.length < 2) return json({ channels: [] });
    const r = await cached(ctx, 'yt-s-' + term.toLowerCase(), 86400, () => fetchChannelSearch(env, term).then((channels) => ({ channels })));
    return json(out(r), 200, 3600);
  }

  if (p === '/yt/videos') {
    const ids = (q.get('channels') || '').split(',').filter((x) => /^UC[A-Za-z0-9_-]{22}$/.test(x)).slice(0, 15);
    const lists = await Promise.all(ids.map((id) => cached(ctx, 'yt-v2-' + id, 1800, () => fetchChannelVideos(id).then((videos) => ({ videos }))).then((r) => r.data.videos).catch(() => [])));
    const videos = lists.flat().sort((a, b) => b.time.localeCompare(a.time));
    return json({ updated: new Date().toISOString(), videos }, 200, 600);
  }

  return json({ error: 'No existe' }, 404, 3600);
}

/**
 * Despertador de Cloudflare (cada 10 min): pide a GitHub que ejecute la tarea de la copia de datos,
 * porque las tareas programadas de GitHub en cuentas gratuitas se retrasan horas o no se ejecutan.
 * El token solo puede lanzar y leer las tareas de este repositorio.
 */
async function dispatchCopy(env) {
  if (!env.GITHUB_TOKEN) return;
  const res = await fetch('https://api.github.com/repos/secndstudios/Happy-Birthday-Big-Man/actions/workflows/news.yml/dispatches', {
    method: 'POST',
    headers: { Authorization: 'Bearer ' + env.GITHUB_TOKEN, Accept: 'application/vnd.github+json', 'User-Agent': 'studio-cron', 'X-GitHub-Api-Version': '2022-11-28' },
    body: JSON.stringify({ ref: 'main' }),
  });
  if (!res.ok) console.log('GitHub respondió', res.status, await res.text());
}

export default {
  async scheduled(event, env, ctx) {
    ctx.waitUntil(dispatchCopy(env));
  },

  async fetch(request, env, ctx) {
    if (request.method !== 'GET') return json({ error: 'Solo GET' }, 405, 0);
    try {
      return await route(new URL(request.url), env, ctx);
    } catch (e) {
      return json({ error: 'La fuente no responde', detail: String(e.message || e) }, 502, 0);
    }
  },
};
