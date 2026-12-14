// Bolsa con Twelve Data, plan gratis: acciones y fondos de EE. UU. y divisas.
// (No incluye el IBEX, índices europeos, acciones españolas, oro ni Brent: comprobado el 13-12-2026.)
import { getJson } from './cache.js';

const BASE = 'https://api.twelvedata.com';

/** Nombres y explicaciones en español de los valores que vienen fijados. */
export const KNOWN = {
  SPY: ['S&P 500', 'S&P 500 (fondo SPY) · Wall Street', 'Sigue a las 500 mayores empresas de Estados Unidos. Es el índice que más mira el inversor de todo el mundo.'],
  QQQ: ['Nasdaq 100', 'Nasdaq 100 (fondo QQQ) · Wall Street', 'Sigue a las 100 mayores empresas no financieras del Nasdaq, sobre todo tecnológicas.'],
  DIA: ['Dow Jones', 'Dow Jones (fondo DIA) · Wall Street', 'Sigue al índice más antiguo de Wall Street: 30 grandes empresas de Estados Unidos.'],
  'EUR/USD': ['Euro/Dólar', 'Euro frente al dólar', 'Cuántos dólares vale un euro. Si sube, lo que se compra en dólares sale más barato.'],
  AAPL: ['Apple', 'Apple · Nasdaq', 'Fabrica el iPhone, el Mac y el iPad. Una de las empresas más grandes del mundo.'],
  MSFT: ['Microsoft', 'Microsoft · Nasdaq', 'Windows, Office y la nube Azure. También invierte mucho en inteligencia artificial.'],
  NVDA: ['Nvidia', 'Nvidia · Nasdaq', 'Fabrica los chips que usan casi todos los sistemas de inteligencia artificial. Sube y baja mucho.'],
  AMZN: ['Amazon', 'Amazon · Nasdaq', 'La mayor tienda por internet del mundo y una de las mayores nubes informáticas (AWS).'],
  GOOGL: ['Alphabet (Google)', 'Alphabet · Nasdaq', 'La dueña de Google, YouTube y Android. Vive sobre todo de la publicidad.'],
  TSLA: ['Tesla', 'Tesla · Nasdaq', 'Coches eléctricos y baterías. Es una de las acciones que más se mueven.'],
};

const isFx = (s) => s.includes('/');
const n = (v) => (v == null || v === '' || Number.isNaN(+v) ? null : +v);

export function mapQuote(q) {
  if (!q || q.status === 'error' || n(q.close) == null) return null;
  const sym = q.symbol;
  const k = KNOWN[sym];
  const fx = isFx(sym);
  return {
    id: sym, symbol: sym,
    name: k ? k[0] : q.name || sym,
    full: k ? k[1] : (q.name || sym) + ' · ' + (q.exchange || ''),
    kind: fx ? 'mat' : 'us',
    price: n(q.close), prevClose: n(q.previous_close) ?? n(q.close), open: n(q.open), dayHigh: n(q.high), dayLow: n(q.low),
    yearHigh: n(q.fifty_two_week?.high), yearLow: n(q.fifty_two_week?.low),
    decimals: fx ? 4 : 2, currency: fx ? '' : '$', about: k ? k[2] : '',
    marketOpen: !!q.is_market_open, datetime: q.datetime || null,
  };
}

/** Twelve Data devuelve un objeto por símbolo si se piden varios, o el objeto suelto si es uno. */
export function mapQuotes(json, symbols) {
  const list = symbols.length === 1 ? [json] : symbols.map((s) => json?.[s]);
  return list.map(mapQuote).filter(Boolean);
}

export const PERIODS = { '1D': ['15min', 30], '1S': ['1h', 40], '1M': ['1day', 23], '1A': ['1week', 52] };

export function mapSeries(json) {
  return (json?.values || []).map((v) => n(v.close)).filter((x) => x != null).reverse();
}

/** Velas: [fecha, apertura, máximo, mínimo, cierre], de la más antigua a la más nueva. */
export function mapCandles(json) {
  return (json?.values || [])
    .map((v) => [v.datetime || '', n(v.open), n(v.high), n(v.low), n(v.close)])
    .filter((c) => c[4] != null)
    .map(([t, o, h, l, c]) => [t, o ?? c, h ?? c, l ?? c, c])
    .reverse();
}

export function mapSearch(json) {
  return (json?.data || [])
    .filter((d) => d.country === 'United States' || d.instrument_type === 'Physical Currency' || (d.symbol || '').includes('/'))
    .filter((d) => !d.mic_code || ['XNAS', 'XNYS', 'ARCX', 'BATS', 'XASE'].includes(d.mic_code) || (d.symbol || '').includes('/'))
    .slice(0, 20)
    .map((d) => ({
      id: d.symbol, symbol: d.symbol, name: KNOWN[d.symbol]?.[0] || d.instrument_name, full: (d.instrument_name || d.symbol) + ' · ' + (d.exchange || 'Divisas'),
      kind: (d.symbol || '').includes('/') ? 'mat' : 'us',
    }));
}

/** ¿Está abierta la bolsa de Nueva York? (9:30 a 16:00, de lunes a viernes, hora de Nueva York). */
export function usMarketOpen(now = new Date()) {
  const p = Object.fromEntries(new Intl.DateTimeFormat('en-US', { timeZone: 'America/New_York', weekday: 'short', hour: 'numeric', minute: 'numeric', hour12: false }).formatToParts(now).map((x) => [x.type, x.value]));
  if (p.weekday === 'Sat' || p.weekday === 'Sun') return false;
  const m = (+p.hour % 24) * 60 + +p.minute;
  return m >= 570 && m < 960;
}

/** Logotipo de la empresa (Twelve Data). Los índices de fondos y las divisas no siempre tienen. */
export const fetchLogo = (env, symbol) => getJson(BASE + '/logo?symbol=' + encodeURIComponent(symbol) + '&apikey=' + env.TWELVE_DATA_KEY)
  .then((j) => ({ symbol, url: j?.url || j?.logo_base || null }));

export const fetchQuotes = (env, symbols) => getJson(BASE + '/quote?symbol=' + encodeURIComponent(symbols.join(',')) + '&apikey=' + env.TWELVE_DATA_KEY).then((j) => mapQuotes(j, symbols));
export const fetchSeries = (env, symbol, per) => getJson(BASE + '/time_series?symbol=' + encodeURIComponent(symbol) + '&interval=' + PERIODS[per][0] + '&outputsize=' + PERIODS[per][1] + '&apikey=' + env.TWELVE_DATA_KEY)
  .then((j) => ({ values: mapSeries(j), candles: mapCandles(j) }));
export const fetchSearch = (env, q) => getJson(BASE + '/symbol_search?symbol=' + encodeURIComponent(q) + '&outputsize=30&apikey=' + env.TWELVE_DATA_KEY).then(mapSearch);
