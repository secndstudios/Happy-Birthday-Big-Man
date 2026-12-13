// YouTube: buscador de canales con la Data API v3 (100 unidades por búsqueda, por eso va con caché de 1 día)
// y los vídeos de cada canal por su RSS público, que no gasta cuota.
import { getJson, getText } from './cache.js';

const dec = (s) => (s || '').replace(/&amp;/g, '&').replace(/&quot;/g, '"').replace(/&#39;/g, "'").replace(/&lt;/g, '<').replace(/&gt;/g, '>');
const pick = (b, re) => (b.match(re) || [])[1] || '';

export function parseChannelFeed(xml, channelId) {
  const channel = dec(pick(xml, /<title>([^<]*)<\/title>/));
  return (xml.match(/<entry>[\s\S]*?<\/entry>/g) || []).slice(0, 6).map((e) => {
    const id = pick(e, /<yt:videoId>([^<]+)<\/yt:videoId>/);
    return {
      id, channelId, channel,
      title: dec(pick(e, /<title>([^<]*)<\/title>/)),
      time: pick(e, /<published>([^<]+)<\/published>/),
      // Los Shorts llevan un enlace /shorts/ en el RSS: se ven en vertical.
      short: /youtube\.com\/shorts\//.test(e),
      thumb: id ? 'https://i.ytimg.com/vi/' + id + '/mqdefault.jpg' : null,
    };
  }).filter((v) => v.id && v.title);
}

export function mapChannelSearch(json) {
  return (json?.items || []).map((i) => ({
    id: i.snippet?.channelId || i.id?.channelId,
    name: dec(i.snippet?.channelTitle || i.snippet?.title || ''),
    sub: dec((i.snippet?.description || '').slice(0, 90)) || 'Canal de YouTube',
    thumb: i.snippet?.thumbnails?.default?.url || null,
  })).filter((c) => c.id && c.name);
}

export const fetchChannelVideos = (id) => getText('https://www.youtube.com/feeds/videos.xml?channel_id=' + encodeURIComponent(id)).then((x) => parseChannelFeed(x, id));
export const fetchChannelSearch = (env, q) => getJson('https://www.googleapis.com/youtube/v3/search?part=snippet&type=channel&maxResults=8&relevanceLanguage=es&q=' + encodeURIComponent(q) + '&key=' + env.YOUTUBE_KEY).then(mapChannelSearch);
