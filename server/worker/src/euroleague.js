// Euroliga: API pública que usa su web (api-live.euroleague.net). Sin clave. No es oficial para
// terceros y puede cambiar: todo el mapeo tolera campos que falten.
import { getJson } from './cache.js';

export const TEAM = 'BAS';
const V2 = 'https://api-live.euroleague.net/v2/competitions/E/seasons/';
const LIVE = 'https://live.euroleague.net/api/';

export function seasonCode(now = new Date()) {
  const y = now.getUTCMonth() >= 6 ? now.getUTCFullYear() : now.getUTCFullYear() - 1;
  return 'E' + y;
}

const titleCase = (s) => (s || '').toLowerCase().replace(/(^|[\s'.-])([a-záéíóúüñçšžčćđ])/g, (m, a, b) => a + b.toUpperCase());

/** «HOWARD, MARKUS» → «Markus Howard». */
export function personName(raw) {
  const [last, first] = (raw || '').split(',').map((x) => x.trim());
  return titleCase(first ? first + ' ' + last : last);
}

const clubName = (c) => (c?.code === TEAM ? 'Baskonia' : c?.editorialName || c?.abbreviatedName || c?.name || '?');

// Euroliga solo da tres puestos; se agrupan así.
const POS = { Guard: 'Base/escolta', Forward: 'Alero/ala-pívot', Center: 'Pívot' };

export function mapGames(json) {
  return (json?.data || [])
    .filter((g) => g?.local?.club && g?.road?.club)
    .map((g) => ({
      gameCode: g.gameCode,
      played: !!g.played,
      time: g.utcDate || (g.date ? g.date + 'Z' : null),
      round: g.round,
      home: clubName(g.local.club),
      away: clubName(g.road.club),
      homeIsUs: g.local.club.code === TEAM,
      homeScore: g.local.score,
      awayScore: g.road.score,
      homeCrest: g.local.club.images?.crest || null,
      awayCrest: g.road.club.images?.crest || null,
    }))
    .sort((a, b) => Date.parse(a.time) - Date.parse(b.time));
}

export function toFixtures(games) {
  return games.map((g) => ({
    team: 'baskonia', comp: 'Euroliga', home: g.home, away: g.away, time: g.time, code: g.gameCode,
    homeCrest: g.homeCrest || null, awayCrest: g.awayCrest || null,
    ...(g.played ? { homeScore: g.homeScore, awayScore: g.awayScore } : {}),
  }));
}

export function mapPlayers(people) {
  return (Array.isArray(people) ? people : [])
    .filter((p) => p.type === 'J' && p.active !== false && p.person)
    .map((p) => ({
      id: 'bk-' + p.person.code,
      name: personName(p.person.name),
      pos: POS[p.positionName] || 'Base/escolta',
      number: p.dorsal || null,
      photo: p.images?.headshot || p.person.images?.headshot || null,
    }));
}

const ordinal = (n) => (n === 1 || n === 3 ? n + '.er' : n + '.º');
export const periodLabel = (n) => (n > 4 ? 'Prórroga' : n > 0 ? ordinal(n) + ' cuarto' : '');

const PLAY = {
  '2FGM': 'Canasta de 2 de %', '2FGA': 'Fallo de 2 de %', '3FGM': 'Triple de %', '3FGA': 'Fallo en el triple de %',
  FTM: 'Tiro libre anotado por %', FTA: 'Tiro libre fallado por %', D: 'Rebote defensivo de %', O: 'Rebote ofensivo de %',
  AS: 'Asistencia de %', ST: 'Robo de %', TO: 'Pérdida de %', FV: 'Tapón de %', CM: 'Falta de %', RV: 'Falta recibida por %',
  TOUT: 'Tiempo muerto de %', BP: 'Empieza el cuarto', EP: 'Fin del cuarto', EG: 'Final del partido',
};

export function mapPlays(pbp, max = 15) {
  const all = ['FirstQuarter', 'SecondQuarter', 'ThirdQuarter', 'ForthQuarter', 'ExtraTime'].flatMap((q) => pbp?.[q] || []);
  return all
    .filter((p) => PLAY[(p.PLAYTYPE || '').trim()])
    .slice(-max)
    .reverse()
    .map((p) => {
      const who = p.PLAYER ? personName(p.PLAYER) : titleCase(p.TEAM || '');
      let text = PLAY[p.PLAYTYPE.trim()].replace('%', who || 'un jugador');
      if (p.POINTS_A != null && p.POINTS_B != null) text += ' ' + p.POINTS_A + '-' + p.POINTS_B + '.';
      else text += '.';
      return { t: (p.MARKERTIME || '').replace(/^0/, ''), text };
    });
}

const ma = (t, m, a) => (t ? (t[m] ?? 0) + '/' + (t[a] ?? 0) : '–');

export function mapLive(game, header, box, pbp) {
  const live = !!header?.Live;
  const q = parseInt(header?.Quarter || pbp?.ActualQuarter || 0, 10) || 0;
  const [h, a] = box?.Stats || [];
  const quarters = box?.ByQuarter || [];
  const periods = [1, 2, 3, 4].map((n) => [quarters[0]?.['Quarter' + n] ?? null, quarters[1]?.['Quarter' + n] ?? null]).filter((p, i) => i < Math.max(q, 4) && (p[0] != null || p[1] != null));
  const stats = h && a ? [
    ['Tiros de 2', 'FieldGoalsMade2', 'FieldGoalsAttempted2'], ['Triples', 'FieldGoalsMade3', 'FieldGoalsAttempted3'],
    ['Tiros libres', 'FreeThrowsMade', 'FreeThrowsAttempted'],
  ].map(([label, m, at]) => ({ label, home: ma(h.totr, m, at), away: ma(a.totr, m, at) })).concat(
    [['Rebotes', 'TotalRebounds'], ['Asistencias', 'Assistances'], ['Pérdidas', 'Turnovers'], ['Robos', 'Steals'], ['Tapones', 'BlocksFavour']]
      .map(([label, k]) => ({ label, home: String(h.totr?.[k] ?? '–'), away: String(a.totr?.[k] ?? '–') })),
  ) : [];
  // Estadística de cada jugador de los dos equipos (pestaña «Jugadores» del marcador).
  const lines = [[h, 'home'], [a, 'away']].flatMap(([side, name]) => (side?.PlayersStats || []).map((p) => ({
    id: 'bk-' + (p.Player_ID || '').trim().replace(/^P/, ''), name: personName(p.Player), side: name,
    pts: p.Points ?? 0, reb: p.TotalRebounds ?? 0, ast: p.Assistances ?? 0, min: Math.round(minutes(p.Minutes)), val: p.Valuation ?? 0,
  }))).filter((p) => p.min > 0 || p.pts > 0);
  return {
    id: 'euro-' + game.gameCode, team: 'baskonia', sport: 'basket', comp: 'Euroliga', round: 'Jornada ' + game.round,
    status: live ? 'live' : game.played || header?.GameTime === '40:00' ? 'final' : 'scheduled',
    clock: (header?.RemainingPartialTime || '').replace(/^0(?=\d:)/, ''),
    period: q, periodLabel: live ? periodLabel(q) : '',
    home: { name: game.home, short: game.home, score: num(header?.ScoreA ?? game.homeScore), crest: game.homeCrest || null },
    away: { name: game.away, short: game.away, score: num(header?.ScoreB ?? game.awayScore), crest: game.awayCrest || null },
    periods, stats, plays: mapPlays(pbp), players: lines,
  };
}

const num = (v) => (v === '' || v == null || Number.isNaN(+v) ? null : +v);

export function minutes(s) {
  if (typeof s !== 'string' || !s.includes(':')) return 0;
  const [m, sec] = s.split(':').map((x) => parseInt(x, 10) || 0);
  return m + sec / 60;
}

/** Medias de la temporada de cada jugador, sumando sus partidos. */
export function seasonFromBoxes(boxes) {
  const acc = {};
  for (const { game, box } of boxes) {
    const sides = box?.Stats || [];
    const usIdx = sides.findIndex((s) => (s.PlayersStats || []).some((p) => (p.Team || '').trim() === TEAM));
    if (usIdx < 0) continue;
    const homeIsUs = usIdx === 0;
    for (const p of sides[usIdx].PlayersStats || []) {
      const mins = minutes(p.Minutes);
      if (mins <= 0) continue;
      const id = 'bk-' + (p.Player_ID || '').trim().replace(/^P/, '');
      const a = (acc[id] ||= { games: 0, min: 0, pts: 0, reb: 0, ast: 0, val: 0, stl: 0, blk: 0, tov: 0, m2: 0, a2: 0, m3: 0, a3: 0, mf: 0, af: 0, last: [] });
      a.games++; a.min += mins; a.pts += p.Points || 0; a.reb += p.TotalRebounds || 0; a.ast += p.Assistances || 0;
      a.val += p.Valuation || 0; a.stl += p.Steals || 0; a.blk += p.BlocksFavour || 0; a.tov += p.Turnovers || 0;
      a.m2 += p.FieldGoalsMade2 || 0; a.a2 += p.FieldGoalsAttempted2 || 0; a.m3 += p.FieldGoalsMade3 || 0;
      a.a3 += p.FieldGoalsAttempted3 || 0; a.mf += p.FreeThrowsMade || 0; a.af += p.FreeThrowsAttempted || 0;
      a.last.push({
        rival: homeIsUs ? game.away : game.home, home: homeIsUs, date: (game.time || '').slice(0, 10),
        us: homeIsUs ? game.homeScore : game.awayScore, them: homeIsUs ? game.awayScore : game.homeScore,
        line: { pts: p.Points || 0, reb: p.TotalRebounds || 0, ast: p.Assistances || 0, min: Math.round(mins), val: p.Valuation || 0 },
      });
    }
  }
  const r1 = (x) => Math.round(x * 10) / 10;
  const pct = (m, a) => (a > 0 ? r1((100 * m) / a) : undefined);
  const out = {};
  for (const [id, a] of Object.entries(acc)) {
    const g = a.games;
    out[id] = {
      sport: 'basket', comp: 'euro', games: g, min: r1(a.min / g), pts: r1(a.pts / g), reb: r1(a.reb / g), ast: r1(a.ast / g),
      val: r1(a.val / g), stl: r1(a.stl / g), blk: r1(a.blk / g), tov: r1(a.tov / g),
      t2: pct(a.m2, a.a2), t3: pct(a.m3, a.a3), ft: pct(a.mf, a.af), ptsTotal: a.pts,
      last: a.last.sort((x, y) => y.date.localeCompare(x.date)).slice(0, 5),
    };
  }
  return out;
}

// ---------- Llamadas ----------
export const fetchGames = (season) => getJson(V2 + season + '/games?teamCode=' + TEAM).then(mapGames);
export const fetchPeople = (season) => getJson(V2 + season + '/clubs/' + TEAM + '/people').then(mapPlayers);
export const fetchLive = (season, code, what) => getJson(LIVE + what + '?gamecode=' + code + '&seasoncode=' + season);
