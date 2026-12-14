// Lectura de RSS/Atom sin dependencias. Solo se guarda titular, fuente, hora, enlace, etiqueta e imagen.

const ENTITIES = { amp: '&', lt: '<', gt: '>', quot: '"', apos: "'", nbsp: ' ' };

/** Solo direcciones https que parecen una imagen (Piratas del Basket anuncia páginas, no imágenes). */
export function isImageUrl(u) {
  return typeof u === 'string' && u.startsWith('https://') && /[.](jpe?g|png|webp|gif|avif)([?#].*)?$/i.test(u);
}

/** Imagen de vista previa de un artículo (la misma que se ve al compartir el enlace). */
export function ogImage(html) {
  const m = html.match(/<meta[^>]+property=["']og:image["'][^>]+content=["']([^"']+)["']/i) || html.match(/<meta[^>]+content=["']([^"']+)["'][^>]+property=["']og:image["']/i);
  return m && isImageUrl(m[1]) ? m[1] : null;
}

export function decode(s) {
  if (!s) return '';
  return s
    .replace(/<!\[CDATA\[([\s\S]*?)\]\]>/g, '$1')
    .replace(/<[^>]+>/g, '')
    .replace(/&#(\d+);/g, (_, n) => String.fromCodePoint(+n))
    .replace(/&#x([0-9a-f]+);/gi, (_, n) => String.fromCodePoint(parseInt(n, 16)))
    .replace(/&([a-z]+);/gi, (m, n) => ENTITIES[n.toLowerCase()] ?? m)
    .replace(/\s+/g, ' ')
    .trim();
}

function tag(block, name) {
  const m = block.match(new RegExp('<' + name + '(?:\\s[^>]*)?>([\\s\\S]*?)</' + name + '>', 'i'));
  return m ? m[1] : '';
}

function attr(block, name, at) {
  const m = block.match(new RegExp('<' + name + '\\s[^>]*' + at + '="([^"]+)"', 'i'));
  return m ? m[1] : '';
}

/** Devuelve [{title, link, time, image}] de un RSS o Atom. */
export function parseFeed(xml) {
  const blocks = xml.match(/<item[\s>][\s\S]*?<\/item>/gi) || xml.match(/<entry[\s>][\s\S]*?<\/entry>/gi) || [];
  const out = [];
  for (const b of blocks) {
    const title = decode(tag(b, 'title'));
    let link = decode(tag(b, 'link')) || attr(b, 'link', 'href');
    const date = decode(tag(b, 'pubDate') || tag(b, 'published') || tag(b, 'updated') || tag(b, 'dc:date'));
    const time = Date.parse(date);
    const categories = (b.match(/<category[^>]*>[\s\S]*?<\/category>/gi) || []).map((c) => decode(c));
    const image = attr(b, 'media:content', 'url') || attr(b, 'media:thumbnail', 'url') || attr(b, 'enclosure', 'url') || '';
    if (!title || !link || Number.isNaN(time)) continue;
    out.push({ title, link: link.trim(), time, categories, image: isImageUrl(image) ? image : null });
  }
  return out;
}

/** Política española: se marca (pol: true) para que la app la oculte si el ajuste está activo. */
const POLITICS = [
  'congreso de los diputados', 'moncloa', 'psoe', 'pp', 'partido popular', 'vox', 'sumar', 'podemos', 'junts', 'erc', 'bildu', 'pnv',
  'pedro sánchez', 'sánchez', 'feijóo', 'feijoo', 'abascal', 'ayuso', 'puigdemont', 'illa', 'yolanda díaz', 'montero',
  'gobierno de españa', 'elecciones generales', 'moción de censura', 'investidura', 'consejo de ministros', 'cortes generales',
];

// Palabra completa, sin tener en cuenta mayúsculas («erc» no debe saltar en «mercado»).
const POL_RE = new RegExp('(^|[^a-z0-9áéíóúüñç])(' + POLITICS.join('|') + ')(?=$|[^a-z0-9áéíóúüñç])', 'i');

export function isSpanishPolitics(title) {
  return POL_RE.test(title);
}

export function slugId(link) {
  let h = 0;
  for (const c of link) h = (h * 31 + c.charCodeAt(0)) >>> 0;
  return 'n' + h.toString(36);
}

/** Convierte un feed en noticias del formato de la app. */
export function toItems(src, entries) {
  return entries.slice(0, src.max || 15).map((e) => ({
    id: slugId(e.link),
    title: e.title,
    source: src.name,
    sourceId: src.id,
    time: new Date(e.time).toISOString(),
    link: e.link,
    tag: src.tagFor ? src.tagFor(e.title, e.categories || []) : src.tag,
    section: src.section,
    team: src.team || (src.section === 'basket' && /baskonia/i.test(e.title) ? 'baskonia' : null),
    image: e.image,
    lang: src.lang || 'es',
    pol: src.section === 'econ' && (src.lang || 'es') === 'es' && isSpanishPolitics(e.title),
  }));
}
