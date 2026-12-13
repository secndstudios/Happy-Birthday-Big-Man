// Copia de los datos del Worker en GitHub Pages, por si Cloudflare está bloqueado (bloqueos de LaLiga).
// Lo ejecuta GitHub Actions cada 5 minutos. Las claves llegan como secrets de GitHub, nunca a la app.
import { mkdir, writeFile } from 'node:fs/promises';
import * as EL from '../worker/src/euroleague.js';
import { football, ALAVES_ROSTER } from '../worker/src/football.js';
import { fetchQuotes, usMarketOpen, KNOWN } from '../worker/src/quotes.js';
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
const CHANNELS = ['UCXlVmSc-fSgs7EgjRZWtr7w', 'UCp-TRpwgCqVCvAnZp1D_YXg', 'UCjZh7FzztNo3up7mD75DAiQ', 'UCGr3nR_XH9r6E5b09ZJAT9w', 'UCWJ2lWNubArHWmf3FIHbfcQ'];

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
  await save('players-alaves.json', { updated: iso(), teams: [{ team: 'alaves', sport: 'football', club: 'Alavés', manual: true, players: ALAVES_ROSTER }] });
});

// Medias de la temporada: solo se recalculan cuando hay un partido jugado más.
await step('seasons', async () => {
  const played = games.filter((g) => g.played).slice(-40);
  const old = await prev('seasons.json');
  if (old && old.played === played.length) return save('seasons.json', old);
  const boxes = [];
  for (const g of played) {
    const box = await EL.fetchLive(season, g.gameCode, 'Boxscore').catch(() => null);
    if (box) boxes.push({ game: g, box });
  }
  await save('seasons.json', { updated: iso(), played: played.length, players: EL.seasonFromBoxes(boxes) });
});

// Bolsa: cada valor se renueva cada 30 min con la bolsa de Nueva York abierta y cada 3 h con ella cerrada.
// Como mucho 7 por pasada (el plan gratis permite 8 consultas por minuto y 800 al día).
await step('quotes', async () => {
  const old = (await prev('quotes.json')) || { quotes: [], fetched: {} };
  const fetched = old.fetched || {};
  const bySym = Object.fromEntries((old.quotes || []).map((x) => [x.id, x]));
  const every = (usMarketOpen() ? 30 : 180) * 60e3;
  const due = Object.keys(KNOWN).filter((s) => !fetched[s] || now - Date.parse(fetched[s]) > every)
    .sort((x, y) => (Date.parse(fetched[x] || 0) || 0) - (Date.parse(fetched[y] || 0) || 0)).slice(0, 7);
  if (env.TWELVE_DATA_KEY && due.length) {
    for (const quote of await fetchQuotes(env, due)) { bySym[quote.id] = quote; fetched[quote.id] = iso(); }
  }
  const quotes = Object.keys(KNOWN).map((s) => bySym[s]).filter(Boolean);
  if (!quotes.length) return;
  const oldest = Object.values(fetched).sort()[0] || iso();
  await save('quotes.json', { updated: oldest, delayed: true, fetched, quotes });
});

await step('videos', async () => {
  const lists = await Promise.all(CHANNELS.map((id) => fetchChannelVideos(id).catch(() => [])));
  await save('videos.json', { updated: iso(), videos: lists.flat().sort((a, b) => b.time.localeCompare(a.time)) });
});
