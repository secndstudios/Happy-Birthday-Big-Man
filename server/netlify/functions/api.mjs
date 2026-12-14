// Segundo servidor: el mismo código del Worker, como función de Netlify (plan gratis, con límite fijo).
// Si las operadoras bloquean Cloudflare durante los partidos de LaLiga, la app usa este.
// Variables (en el panel de Netlify): TWELVE_DATA_KEY, FOOTBALL_DATA_KEY, YOUTUBE_KEY.
import worker from '../../worker/src/index.js';

const env = {
  FOOTBALL_PROVIDER: process.env.FOOTBALL_PROVIDER || 'football-data',
  PAGES_URL: process.env.PAGES_URL || 'https://secndstudios.github.io/Happy-Birthday-Big-Man',
  TWELVE_DATA_KEY: process.env.TWELVE_DATA_KEY,
  FOOTBALL_DATA_KEY: process.env.FOOTBALL_DATA_KEY,
  YOUTUBE_KEY: process.env.YOUTUBE_KEY,
  // Para las noticias traducidas (la traducción la hace el servidor de Cloudflare).
  PRIMARY_URL: process.env.PRIMARY_URL || 'https://studio-api.unmasked756.workers.dev',
};

const ctx = { waitUntil: (p) => p.catch(() => {}) };

export default async (request) => {
  const res = await worker.fetch(request, env, ctx);
  // La CDN de Netlify guarda la respuesta el mismo tiempo que indica el Worker (y la sirve vieja si hace falta),
  // así se llama muy poco a la función y a las APIs con clave.
  const age = /max-age=(\d+)/.exec(res.headers.get('Cache-Control') || '')?.[1];
  const headers = new Headers(res.headers);
  if (res.ok && age && +age > 0) headers.set('Netlify-CDN-Cache-Control', 'public, durable, s-maxage=' + age + ', stale-while-revalidate=86400');
  return new Response(res.body, { status: res.status, headers });
};

export const config = { path: '/*' };
