import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { parseFeed, toItems, isSpanishPolitics } from '../news/lib.mjs';
import * as EL from '../worker/src/euroleague.js';
import { mapMatch, toLive, ALAVES_ROSTER } from '../worker/src/football.js';
import { mapQuotes, mapSeries, mapSearch, mapCandles, usMarketOpen } from '../worker/src/quotes.js';
import { parseChannelFeed } from '../worker/src/youtube.js';

const fx = (n) => readFileSync(new URL('./fixtures/' + n, import.meta.url), 'utf8');
const fj = (n) => JSON.parse(fx(n));

test('noticias: RSS con CDATA, entidades, categorías e imagen; se descarta lo que no tiene fecha', () => {
  const e = parseFeed(fx('rss.xml'));
  assert.equal(e.length, 1);
  assert.equal(e[0].title, 'El Baskonia gana en Atenas & sigue vivo');
  assert.deepEqual(e[0].categories, ['Euroliga']);
  const [item] = toItems({ id: 'piratas', name: 'Piratas del Basket', section: 'basket', tagFor: (t, c) => c[0] }, e);
  assert.equal(item.tag, 'Euroliga');
  assert.equal(item.team, 'baskonia');
  assert.equal(item.image, 'https://piratasdelbasket.net/a.jpg');
  assert.ok(!('description' in item), 'nunca se copia el texto de la noticia');
});

test('política española: palabras completas, sin falsos positivos', () => {
  assert.ok(isSpanishPolitics('El choque de Vox y CEOE'));
  assert.ok(isSpanishPolitics('Sánchez anuncia medidas'));
  assert.ok(!isSpanishPolitics('Las marcas se hacen un hueco en el mercado'));
  assert.ok(!isSpanishPolitics('El Ibex sube a la espera de los bancos centrales'));
});

test('euroliga: calendario, nombres y plantilla', () => {
  const games = EL.mapGames(fj('euro_games.json'));
  assert.ok(games.length > 30);
  assert.ok(games.every((g) => g.home === 'Baskonia' || g.away === 'Baskonia'));
  for (let i = 1; i < games.length; i++) assert.ok(Date.parse(games[i].time) >= Date.parse(games[i - 1].time));
  const players = EL.mapPlayers(fj('euro_people.json'));
  assert.ok(players.length >= 10);
  assert.ok(players.every((p) => p.id.startsWith('bk-') && p.name && !p.name.includes(',')));
  assert.equal(EL.personName('HOWARD, MARKUS'), 'Markus Howard');
  assert.equal(EL.seasonCode(new Date('2026-12-13')), 'E2026');
  assert.equal(EL.seasonCode(new Date('2027-03-01')), 'E2026');
});

test('euroliga: marcador, cuartos, estadísticas y jugadas en español', () => {
  const g = { gameCode: 5, round: 1, home: 'Baskonia', away: 'Olympiacos', homeScore: 89, awayScore: 106, played: true };
  const live = EL.mapLive(g, fj('euro_header.json'), fj('euro_boxscore.json'), fj('euro_playbyplay.json'));
  assert.equal(live.status, 'final');
  assert.equal(live.home.score, 89);
  assert.equal(live.away.score, 106);
  assert.equal(live.periods.length, 4);
  assert.equal(live.periods.reduce((s, p) => s + p[0], 0), 89);
  assert.equal(live.stats.find((s) => s.label === 'Triples').home, '16/44');
  assert.ok(live.plays.length > 0 && live.plays.length <= 15);
  assert.equal(live.plays[0].text, 'Final del partido.');
  assert.ok(live.players.some((p) => p.name === 'Markus Howard'));
  assert.equal(EL.periodLabel(3), '3.er cuarto');
  assert.equal(EL.periodLabel(2), '2.º cuarto');
});

test('euroliga: medias de la temporada sumando partidos', () => {
  const g = { gameCode: 5, round: 1, home: 'Baskonia', away: 'Olympiacos', homeScore: 89, awayScore: 106, played: true, time: '2026-09-24T18:30:00Z' };
  const s = EL.seasonFromBoxes([{ game: g, box: fj('euro_boxscore.json') }, { game: { ...g, time: '2026-10-01T18:30:00Z' }, box: fj('euro_boxscore.json') }]);
  const howard = s['bk-011948'];
  assert.equal(howard.games, 2);
  assert.equal(howard.pts, 9);
  assert.equal(howard.ptsTotal, 18);
  assert.equal(howard.t3, 60);
  assert.equal(howard.t2, 0);
  assert.equal(howard.ft, undefined, 'sin tiros libres intentados no hay porcentaje');
  assert.equal(howard.last[0].date, '2026-10-01');
  assert.equal(howard.last[0].rival, 'Olympiacos');
});

test('fútbol (football-data.org): partidos y marcador; plantilla a mano', () => {
  const m = fj('fd_matches.json').matches.map(mapMatch);
  assert.equal(m[0].comp, 'LaLiga');
  assert.equal(m[1].comp, 'Copa del Rey');
  assert.equal(m[1].home, 'Girona');
  const live = toLive(m[0]);
  assert.equal(live.status, 'live');
  assert.equal(live.periodLabel, '2.ª parte');
  assert.deepEqual(live.periods, [[1, 0], [0, 0]]);
  assert.equal(toLive(m[1]).home.score, null);
  assert.ok(ALAVES_ROSTER.some((p) => p.id === 'al-lucas-boye' && p.pos === 'Delantero'));
});

test('bolsa (Twelve Data): cotizaciones, gráfica y buscador', () => {
  const q = mapQuotes(fj('td_quote.json'), ['SPY', 'EUR/USD', 'ROTO']);
  assert.equal(q.length, 2);
  assert.equal(q[0].name, 'S&P 500');
  assert.equal(q[0].price, 603.45);
  assert.equal(q[0].yearHigh, 610);
  assert.equal(q[1].kind, 'mat');
  assert.equal(q[1].decimals, 4);
  assert.deepEqual(mapSeries(fj('td_series.json')), [598.5, 600, 603.45]);
  // Sin apertura/máximo/mínimo en el ejemplo: la vela se queda plana en el cierre.
  assert.deepEqual(mapCandles(fj('td_series.json'))[2], ['2026-12-11', 603.45, 603.45, 603.45, 603.45]);
  assert.deepEqual(mapCandles({ values: [{ datetime: 'x', open: '1', high: '3', low: '0.5', close: '2' }] }), [['x', 1, 3, 0.5, 2]]);
  const s = mapSearch(fj('td_search.json'));
  assert.deepEqual(s.map((x) => x.symbol), ['AAPL', 'EUR/USD']);
  assert.equal(usMarketOpen(new Date('2026-12-14T15:00:00Z')), true);
  assert.equal(usMarketOpen(new Date('2026-12-13T15:00:00Z')), false);
});

test('youtube: vídeos de un canal por RSS', () => {
  const v = parseChannelFeed(fx('yt_feed.xml'), 'UCXlVmSc-fSgs7EgjRZWtr7w');
  assert.equal(v.length, 1);
  assert.equal(v[0].title, '¿Fichará el Baskonia a un pívot? & más');
  assert.equal(v[0].thumb, 'https://i.ytimg.com/vi/abc123DEF45/mqdefault.jpg');
  assert.equal(v[0].channel, 'SergioBasket_vlogs');
  assert.equal(v[0].short, true);
});

test('noticias: solo imágenes de verdad y la de vista previa del artículo', async () => {
  const { isImageUrl, ogImage } = await import('../news/lib.mjs');
  assert.equal(isImageUrl('https://piratasdelbasket.net/154150'), false);
  assert.equal(isImageUrl('https://piratasdelbasket.net/public/storage/2026/1212/a.jpg'), true);
  assert.equal(isImageUrl('http://inseguro.com/a.jpg'), false);
  assert.equal(ogImage('<meta property="og:image" content="https://x.net/foto.webp">'), 'https://x.net/foto.webp');
  assert.equal(ogImage('<meta content="https://x.net/foto.png" property="og:image" />'), 'https://x.net/foto.png');
  assert.equal(ogImage('<p>nada</p>'), null);
});
