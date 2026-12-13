// Fútbol detrás de una interfaz: { name, fixtures(env), live(env), players(env) }.
// Para cambiar de proveedor (por ejemplo API-Football Pro) basta con añadir otro aquí
// y poner FOOTBALL_PROVIDER en wrangler.toml.
import { getJson } from './cache.js';

const COMP = { PD: 'LaLiga', CDR: 'Copa del Rey', CL: 'Champions League', EL: 'Europa League', ECL: 'Conference League' };
const shortName = (t) => (t?.shortName || t?.name || '?').replace(/^Deportivo /, '');

export function mapMatch(m) {
  return {
    team: 'alaves',
    comp: COMP[m?.competition?.code] || m?.competition?.name || '',
    home: shortName(m.homeTeam),
    away: shortName(m.awayTeam),
    time: m.utcDate,
    status: m.status,
    homeScore: m.score?.fullTime?.home ?? null,
    awayScore: m.score?.fullTime?.away ?? null,
    halfHome: m.score?.halfTime?.home ?? null,
    halfAway: m.score?.halfTime?.away ?? null,
    homeCrest: m.homeTeam?.crest || null,
    awayCrest: m.awayTeam?.crest || null,
  };
}

/** Partido de hoy en el formato de marcador de la app. El plan gratis da el resultado con retraso. */
export function toLive(m) {
  const live = m.status === 'IN_PLAY' || m.status === 'PAUSED';
  const second = m.homeScore != null && m.halfHome != null && m.status !== 'PAUSED';
  const periods = [];
  if (m.halfHome != null) periods.push([m.halfHome, m.halfAway]);
  if (second && m.homeScore != null) periods.push([m.homeScore - m.halfHome, m.awayScore - m.halfAway]);
  return {
    id: 'fd-' + Date.parse(m.time), team: 'alaves', sport: 'football', comp: m.comp, round: '',
    status: live ? 'live' : m.status === 'FINISHED' ? 'final' : 'scheduled',
    clock: '', period: m.status === 'PAUSED' ? 1 : second ? 2 : 1,
    periodLabel: m.status === 'PAUSED' ? 'Descanso' : live ? (second ? '2.ª parte' : '1.ª parte') : '',
    home: { name: m.home, short: m.home, score: m.homeScore, crest: m.homeCrest },
    away: { name: m.away, short: m.away, score: m.awayScore, crest: m.awayCrest },
    periods, stats: [], plays: [], players: [],
  };
}

const footballData = {
  name: 'football-data',
  base: 'https://api.football-data.org/v4',
  async teamId(env) {
    if (env.ALAVES_TEAM_ID) return env.ALAVES_TEAM_ID;
    const j = await getJson(this.base + '/competitions/PD/teams', { headers: { 'X-Auth-Token': env.FOOTBALL_DATA_KEY } });
    const t = (j.teams || []).find((x) => /alav/i.test(x.name || '') || /alav/i.test(x.shortName || ''));
    if (!t) throw new Error('Alavés no encontrado en LaLiga');
    return t.id;
  },
  async matches(env, query) {
    const id = await this.teamId(env);
    const j = await getJson(this.base + '/teams/' + id + '/matches?' + query, { headers: { 'X-Auth-Token': env.FOOTBALL_DATA_KEY } });
    return (j.matches || []).map(mapMatch);
  },
  async fixtures(env) {
    // Próximos 60 días (con «limit» la API devuelve los más lejanos) y los 3 últimos resultados.
    const day = (d) => new Date(Date.now() + d * 86400e3).toISOString().slice(0, 10);
    const [next, last] = await Promise.all([this.matches(env, 'dateFrom=' + day(0) + '&dateTo=' + day(60)), this.matches(env, 'status=FINISHED&limit=3')]);
    return [...last, ...next.filter((m) => m.status !== 'FINISHED').slice(0, 5)];
  },
  async live(env) {
    const today = new Date().toISOString().slice(0, 10);
    return (await this.matches(env, 'dateFrom=' + today + '&dateTo=' + today)).map(toLive);
  },
};

export const PROVIDERS = { 'football-data': footballData };

export function football(env) {
  const p = PROVIDERS[env.FOOTBALL_PROVIDER || 'football-data'];
  if (!p) throw new Error('Proveedor de fútbol desconocido');
  return p;
}

/**
 * Plantilla del Alavés a mano: el plan gratis de football-data.org no da plantillas.
 * TODO(verificar): revisarla al abrir el mercado de fichajes (nombres del prototipo).
 */
export const ALAVES_ROSTER = [
  ['Antonio Sivera', 'Portero'], ['Adrián Rodríguez', 'Portero'], ['Nahuel Tenaglia', 'Defensa'], ['Ville Koski', 'Defensa'],
  ['Jonny', 'Defensa'], ['Facundo Garcés', 'Defensa'], ['Youssef Enríquez', 'Defensa'], ['Hugo Novoa', 'Defensa'],
  ['Antonio Blanco', 'Centrocampista'], ['Denis Suárez', 'Centrocampista'], ['Carlos Benavidez', 'Centrocampista'],
  ['Ander Guevara', 'Centrocampista'], ['Carles Aleñá', 'Centrocampista'], ['Ángel Pérez', 'Centrocampista'],
  ['Pablo Ibáñez', 'Centrocampista'], ['Abde Rebbach', 'Centrocampista'], ['Lucas Boyé', 'Delantero'],
  ['Toni Martínez', 'Delantero'], ['Mariano Díaz', 'Delantero'],
].map(([name, pos]) => ({ id: 'al-' + name.normalize('NFD').replace(/[̀-ͯ]/g, '').toLowerCase().replace(/[^a-z0-9]+/g, '-').replace(/^-|-$/g, ''), name, pos, photo: null }));
