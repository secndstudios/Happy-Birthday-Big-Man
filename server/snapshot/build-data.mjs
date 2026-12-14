// Copia de los datos del Worker en GitHub Pages, por si Cloudflare está bloqueado (bloqueos de LaLiga).
// Lo ejecuta GitHub Actions cada 5 minutos. Las claves llegan como secrets de GitHub, nunca a la app.
import { mkdir, writeFile } from 'node:fs/promises';
import * as EL from '../worker/src/euroleague.js';
import { football, ALAVES_ROSTER } from '../worker/src/football.js';
import { fetchQuotes, fetchSeries, fetchLogo, usMarketOpen, KNOWN, PERIODS } from '../worker/src/quotes.js';
import { fetchChannelVideos } from '../worker/src/youtube.js';

const env = process.env;
const PAGES = env.PAGES_URL || 'https://secndstudios.github.io/Happy-Birthday-Big-Man';
const out = new URL('../../public/api/', import.meta.url);
await mkdir(out, { recursive: true });
const now = Date.now();
const iso = () => new Date().toISOString();
const save = (name, obj) => writeFile(new URL(name, out), JSON.stringify(obj));
const prev = async (name) => { try { const r = await fetch(PAGES + '/api/' + name, { signal: AbortSignal.timeout(10000) }); return r.ok ? await r.json() : null; } catch { return null; } };
const step = async (name, f) => { try { await f(); console.log('ok', name); } catch (e) { console.log('ERROR', name, e.message); } };

// Canales que vienen puestos en la app (sus vídeos van por RSS, sin cuota).
const CHANNELS = ['UCXlVmSc-fSgs7EgjRZWtr7w', 'UCrkn0dyOSygXOzTwiOKBs8Q', 'UCjZh7FzztNo3up7mD75DAiQ', 'UCGr3nR_XH9r6E5b09ZJAT9w', 'UCWJ2lWNubArHWmf3FIHbfcQ'];

const season = EL.seasonCode();
let games = [];
await step('euroliga', async () => { games = await EL.fetchGames(season); });

await step('fixtures', async () => {
  const bas = EL.toFixtures(games.filter((g) => Date.parse(g.time) > now - 5 * 86400e3).slice(0, 8));
  let ala = [];
  if (env.FOOTBALL_DATA_KEY) ala = await football(env).fixtures(env).catch(() => []);
  else ala = ((await prev('fixtures.json'))?.fixtures || []).filter((f) => f.team === 'alaves');
  await save('fixtures.json', { updated: iso(), fixtures: [...bas, ...ala].sort((a, b) => Date.parse(a.time) - Date.parse(b.time)) });
});

await step('live', async () => {
  const live = [];
  const g = games.find((x) => now > Date.parse(x.time) - 30 * 60e3 && now < Date.parse(x.time) + 3 * 3600e3);
  if (g) {
    const [h, b, p] = await Promise.all(['Header', 'Boxscore', 'PlaybyPlay'].map((w) => EL.fetchLive(season, g.gameCode, w).catch(() => null)));
    live.push(EL.mapLive(g, h, b, p));
  }
  if (env.FOOTBALL_DATA_KEY) live.push(...(await football(env).live(env).catch(() => [])));
  await save('live.json', { updated: iso(), games: live });
});

await step('players', async () => {
  await save('players-baskonia.json', { updated: iso(), teams: [{ team: 'baskonia', sport: 'basket', club: 'Baskonia', players: await EL.fetchPeople(season) }] });
  // Fotos del Alavés: TheSportsDB (base de datos abierta, clave gratuita), buscando a cada jugador por su nombre.
  // Se renuevan una vez a la semana; mientras, se reutilizan las que ya había.
  const old = await prev('players-alaves.json');
  const oldPhotos = Object.fromEntries((old?.teams?.[0]?.players || []).filter((p) => p.photo).map((p) => [p.id, p.photo]));
  const fresh = !old?.photosAt || now - Date.parse(old.photosAt) > 7 * 86400e3;
  const norm = (s) => s.normalize('NFD').replace(/[̀-ͯ]/g, '').toLowerCase();
  const players = [];
  let asked = 0;
  for (const p of ALAVES_ROSTER) {
    let photo = oldPhotos[p.id] || null;
    // Cada semana se renuevan todas; y en cada pasada se buscan otra vez las que falten (como mucho 6, despacio).
    if ((fresh || !photo) && asked < (fresh ? 19 : 6)) {
      asked++;
      try {
        // Algunos jugadores tienen otro nombre en TheSportsDB.
        const ALIAS = { 'al-jonny': 'Jonny Otto' };
        const r = await fetch('https://www.thesportsdb.com/api/v1/json/123/searchplayers.php?p=' + encodeURIComponent(ALIAS[p.id] || p.name), { headers: { 'User-Agent': 'StudioApp/1.0 (regalo personal)' } });
        if (r.ok) {
          const list = (await r.json()).player || [];
          const hit = list.find((x) => /alav/i.test(norm(x.strTeam || ''))) || null;
          photo = hit?.strCutout || hit?.strThumb || photo;
        }
      } catch {}
      await new Promise((res) => setTimeout(res, 4000)); // sin pasar de su límite de peticiones por minuto
    }
    players.push({ ...p, photo });
  }
  await save('players-alaves.json', { updated: iso(), photosAt: fresh ? iso() : old.photosAt, teams: [{ team: 'alaves', sport: 'football', club: 'Alavés', manual: true, players }] });
});

// Medias de la temporada: solo se recalculan cuando hay un partido jugado más.
await step('seasons', async () => {
  const played = games.filter((g) => g.played);
  const old = await prev('seasons.json');
  if (old && old.played === played.length) return save('seasons.json', old);
  const boxes = [];
  for (const g of played) {
    const box = await EL.fetchLive(season, g.gameCode, 'Boxscore').catch(() => null);
    if (box) boxes.push({ game: g, box });
  }
  await save('seasons.json', { updated: iso(), played: played.length, players: EL.seasonFromBoxes(boxes) });
});

let budget = 7; // consultas a Twelve Data por pasada (el plan gratis permite 8 por minuto)

// Bolsa: cada valor se renueva cada 30 min con la bolsa de Nueva York abierta y cada 3 h con ella cerrada.
// Como mucho 7 por pasada (el plan gratis permite 8 consultas por minuto y 800 al día).
await step('quotes', async () => {
  const old = (await prev('quotes.json')) || { quotes: [], fetched: {} };
  const fetched = old.fetched || {};
  const bySym = Object.fromEntries((old.quotes || []).map((x) => [x.id, x]));
  const every = (usMarketOpen() ? 30 : 180) * 60e3;
  const due = Object.keys(KNOWN).filter((s) => !fetched[s] || now - Date.parse(fetched[s]) > every)
    .sort((x, y) => (Date.parse(fetched[x] || 0) || 0) - (Date.parse(fetched[y] || 0) || 0)).slice(0, 7);
  budget -= due.length;
  if (env.TWELVE_DATA_KEY && due.length) {
    for (const quote of await fetchQuotes(env, due)) { bySym[quote.id] = quote; fetched[quote.id] = iso(); }
  }
  const quotes = Object.keys(KNOWN).map((s) => bySym[s]).filter(Boolean);
  if (!quotes.length) return;
  const oldest = Object.values(fetched).sort()[0] || iso();
  await save('quotes.json', { updated: oldest, delayed: true, fetched, quotes });
});

// Gráficas de los valores que vienen fijados: día cada hora con la bolsa abierta; semana, mes y año cada día.
await step('series', async () => {
  const old = (await prev('series.json')) || { series: {}, fetched: {} };
  const { series, fetched } = old;
  const candles = old.candles || {};
  const open = usMarketOpen();
  const jobs = [];
  for (const sym of Object.keys(KNOWN)) for (const per of Object.keys(PERIODS)) {
    const k = sym + '|' + per;
    const every = per === '1D' ? (open ? 60 : 360) * 60e3 : 24 * 3600e3;
    // Las que aún no tienen velas se piden otra vez.
    if (!fetched[k] || now - Date.parse(fetched[k]) > every || !old.candles?.[sym]?.[per]) jobs.push(k);
  }
  jobs.sort((a, b) => (Date.parse(fetched[a] || 0) || 0) - (Date.parse(fetched[b] || 0) || 0));
  if (env.TWELVE_DATA_KEY) for (const k of jobs.slice(0, Math.max(0, budget))) {
    const [sym, per] = k.split('|');
    const r = await fetchSeries(env, sym, per).catch(() => null);
    if (r && r.values.length) { (series[sym] ||= {})[per] = r.values; (candles[sym] ||= {})[per] = r.candles; fetched[k] = iso(); }
  }
  await save('series.json', { updated: iso(), series, candles, fetched });
});

// Logotipos de los valores que vienen fijados (no cambian: se piden una vez y se guardan).
await step('logos', async () => {
  const old = (await prev('logos.json')) || { logos: {} };
  const logos = old.logos || {};
  const missing = Object.keys(KNOWN).filter((s) => !(s in logos) && !s.includes('/'));
  if (env.TWELVE_DATA_KEY) for (const s of missing.slice(0, Math.max(0, budget))) {
    const r = await fetchLogo(env, s).catch(() => null);
    if (r) { logos[s] = r.url; budget--; }
  }
  await save('logos.json', { updated: iso(), logos });
});

// Lista de empresas y fondos de EE. UU. para el buscador de la app (se busca dentro del móvil).
// Twelve Data la da sin clave. Se renueva una vez a la semana.
await step('catalog', async () => {
  const old = await prev('catalog.json');
  if (old && now - Date.parse(old.updated) < 7 * 86400e3) return save('catalog.json', old);
  const MICS = new Set(['XNYS', 'XNAS', 'ARCX', 'BATS', 'XASE']);
  const get = async (path) => (await (await fetch('https://api.twelvedata.com/' + path, { signal: AbortSignal.timeout(60000) })).json()).data || [];
  const seen = new Set();
  const items = [];
  for (const [path, kind] of [['stocks?country=United%20States', 'us'], ['etfs?country=United%20States', 'us']]) {
    for (const d of await get(path)) {
      if (!MICS.has(d.mic_code) || seen.has(d.symbol) || !/^[A-Z.]{1,6}$/.test(d.symbol)) continue;
      seen.add(d.symbol);
      items.push([d.symbol, d.name]);
    }
  }
  for (const [sym, name] of [['EUR/USD', 'Euro frente al dólar'], ['GBP/USD', 'Libra frente al dólar'], ['USD/JPY', 'Dólar frente al yen'], ['EUR/GBP', 'Euro frente a la libra'], ['USD/CHF', 'Dólar frente al franco suizo'], ['EUR/JPY', 'Euro frente al yen']]) items.push([sym, name, 'mat', 'Divisas']);
  if (items.length > 1000) await save('catalog.json', { updated: iso(), items });
  else if (old) await save('catalog.json', old);
});

await step('videos', async () => {
  const lists = await Promise.all(CHANNELS.map((id) => fetchChannelVideos(id).catch(() => [])));
  await save('videos.json', { updated: iso(), videos: lists.flat().sort((a, b) => b.time.localeCompare(a.time)) });
});
