// Fuentes comprobadas el 13-12-2026 (responden con RSS válido).
// Sin RSS encontrado: ACB, Euroliga y NBA en español. TODO(verificar) si publican uno más adelante.

const basketTag = (t) => (/euroliga|euroleague/i.test(t) ? 'Euroliga' : /\bnba\b/i.test(t) ? 'NBA' : /acb|liga endesa|copa del rey/i.test(t) ? 'Liga Endesa' : 'Baloncesto');
const econTag = (t) => (/\bbce\b|fed\b|reserva federal|banco central|tipos de inter/i.test(t) ? 'Bancos centrales' : /bolsa|ibex|wall street|mercado|acciones|dólar|euro\b|petróleo|oro\b/i.test(t) ? 'Mercados' : 'Mundo');

export const SOURCES = [
  { id: 'piratas', name: 'Piratas del Basket', url: 'https://piratasdelbasket.net/feed/', section: 'basket', tagFor: basketTag, max: 20 },
  { id: 'expansion', name: 'Expansión', url: 'https://e00-expansion.uecdn.es/rss/mercados.xml', section: 'econ', tag: 'Mercados', max: 12 },
  { id: 'expansion', name: 'Expansión', url: 'https://e00-expansion.uecdn.es/rss/economia.xml', section: 'econ', tagFor: econTag, max: 12 },
  { id: 'cincodias', name: 'Cinco Días', url: 'https://feeds.elpais.com/mrss-s/pages/ep/site/cincodias.elpais.com/portada', section: 'econ', tagFor: econTag, max: 12 },
  { id: 'bbcmundo', name: 'BBC Mundo', url: 'https://feeds.bbci.co.uk/mundo/temas/economia/rss.xml', section: 'econ', tag: 'Mundo', max: 10 },
  // Prensa de Álava: sección del Alavés de El Correo.
  { id: 'elcorreo', name: 'El Correo', url: 'https://www.elcorreo.com/rss/2.0/?section=alaves', section: 'basket', tag: 'Alavés', team: 'alaves', max: 12 },
];
