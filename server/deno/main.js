// Segundo servidor: el mismo código del Worker, en Deno Deploy (gratis).
// Si las operadoras bloquean Cloudflare durante los partidos de LaLiga, la app usa este.
// Variables (en el panel de Deno Deploy): TWELVE_DATA_KEY, FOOTBALL_DATA_KEY, YOUTUBE_KEY.
import worker from '../worker/src/index.js';

const env = {
  FOOTBALL_PROVIDER: Deno.env.get('FOOTBALL_PROVIDER') ?? 'football-data',
  PAGES_URL: Deno.env.get('PAGES_URL') ?? 'https://secndstudios.github.io/Happy-Birthday-Big-Man',
  TWELVE_DATA_KEY: Deno.env.get('TWELVE_DATA_KEY'),
  FOOTBALL_DATA_KEY: Deno.env.get('FOOTBALL_DATA_KEY'),
  YOUTUBE_KEY: Deno.env.get('YOUTUBE_KEY'),
};

// En Deno no hay ctx.waitUntil: las escrituras en caché se lanzan sin esperar.
const ctx = { waitUntil: (p) => p.catch(() => {}) };

Deno.serve((request) => worker.fetch(request, env, ctx));
