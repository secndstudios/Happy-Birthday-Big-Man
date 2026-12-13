# Studio · Happy Birthday Big Man

Regalo de cumpleaños: app Android (Kotlin + vistas clásicas, minSdk 26, APK de menos de 1 MB) con noticias, vídeos, bolsa,
marcadores del Baskonia y del Alavés, jugadores y avisos. Hecha por Imanol.

- `app/`: la app. `gradlew assembleRelease` genera la APK firmada (la clave vive fuera del repositorio).
- `server/news/`: genera `news.json` desde RSS. Lo ejecuta GitHub Actions cada 15 min y lo publica en GitHub Pages.
- `server/worker/`: Cloudflare Worker con caché (`/live`, `/fixtures`, `/players`, `/player`, `/quotes`, `/series`, `/symbols`, `/yt/search`, `/yt/videos`).
- `server/test/`: tests de los parsers del servidor (`node --test server/test/server.test.mjs`).
- `docs/CLAVES.md`: cómo sacar las claves gratis. `docs/INSTALAR.md`: cómo instalarla en el móvil.

Fuentes, con lo comprobado el 13-12-2026:
- Noticias por RSS: Piratas del Basket, Expansión, Cinco Días, BBC Mundo y El Correo (Alavés). ACB, Euroliga y NBA en español no tienen RSS.
- Euroliga: API pública de su web, sin clave. La ACB no permite reutilizar los datos de acb.com, así que no se leen.
- Alavés: football-data.org, plan gratis (resultados con retraso y calendario; sin plantillas ni estadísticas por jugador).
- Bolsa: Twelve Data, plan gratis (EE. UU. y divisas).
- Vídeos: RSS de cada canal (sin cuota). Buscador de canales: YouTube Data API v3.
