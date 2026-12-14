// Fuentes comprobadas el 13-12-2026 (responden con RSS válido).
// Sin RSS encontrado: ACB, Euroliga y NBA en español. TODO(verificar) si publican uno más adelante.

const basketTag = (t) => (/euroliga|euroleague/i.test(t) ? 'Euroliga' : /\bnba\b/i.test(t) ? 'NBA' : /acb|liga endesa|copa del rey/i.test(t) ? 'Liga Endesa' : 'Baloncesto');
const econTag = (t) => (/\bbce\b|fed\b|reserva federal|banco central|tipos de inter/i.test(t) ? 'Bancos centrales' : /bolsa|ibex|wall street|mercado|acciones|dólar|euro\b|petróleo|oro\b/i.test(t) ? 'Mercados' : 'Mundo');

export const SOURCES = [
  { id: 'piratas', name: 'Piratas del Basket', url: 'https://piratasdelbasket.net/feed/', section: 'basket', tagFor: basketTag, max: 20 },
  // Economía: catálogo de fuentes fiables (comprobadas el 14-12-2026). El padre elige cuáles ver en la app;
  // por defecto, Expansión y Cinco Días. Las que no están en español se traducen al español.
  { id: 'expansion', name: 'Expansión', lang: 'es', url: 'https://e00-expansion.uecdn.es/rss/mercados.xml', section: 'econ', tag: 'Mercados', max: 12 },
  { id: 'expansion', name: 'Expansión', lang: 'es', url: 'https://e00-expansion.uecdn.es/rss/economia.xml', section: 'econ', tagFor: econTag, max: 12 },
  { id: 'cincodias', name: 'Cinco Días', lang: 'es', url: 'https://feeds.elpais.com/mrss-s/pages/ep/site/cincodias.elpais.com/portada', section: 'econ', tagFor: econTag, max: 12 },
  { id: 'elpais', name: 'El País Economía', lang: 'es', url: 'https://feeds.elpais.com/mrss-s/pages/ep/site/elpais.com/section/economia/portada', section: 'econ', tagFor: econTag, max: 10 },
  { id: 'bloomberg', name: 'Bloomberg', lang: 'en', url: 'https://feeds.bloomberg.com/markets/news.rss', section: 'econ', tag: 'Mercados', max: 10 },
  { id: 'ft', name: 'Financial Times', lang: 'en', url: 'https://www.ft.com/markets?format=rss', section: 'econ', tag: 'Mercados', max: 10 },
  { id: 'economist', name: 'The Economist', lang: 'en', url: 'https://www.economist.com/finance-and-economics/rss.xml', section: 'econ', tag: 'Mundo', max: 8 },
  { id: 'wsj', name: 'The Wall Street Journal', lang: 'en', url: 'https://feeds.content.dowjones.io/public/rss/RSSMarketsMain', section: 'econ', tag: 'Mercados', max: 10 },
  { id: 'nikkei', name: 'Nikkei Asia', lang: 'en', url: 'https://asia.nikkei.com/rss/feed/nar', section: 'econ', tag: 'Mundo', max: 8 },
  { id: 'handelsblatt', name: 'Handelsblatt', lang: 'de', url: 'https://www.handelsblatt.com/contentexport/feed/finanzen', section: 'econ', tag: 'Mercados', max: 8 },
  { id: 'lemonde', name: 'Le Monde Économie', lang: 'fr', url: 'https://www.lemonde.fr/economie/rss_full.xml', section: 'econ', tag: 'Mundo', max: 8 },
  // Prensa de Álava: sección del Alavés de El Correo.
  { id: 'elcorreo', name: 'El Correo', url: 'https://www.elcorreo.com/rss/2.0/?section=alaves', section: 'basket', tag: 'Alavés', team: 'alaves', max: 12 },
];
