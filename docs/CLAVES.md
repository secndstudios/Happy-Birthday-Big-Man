# Las tres claves (gratis) y dónde van

Las claves **nunca** van en la app ni en GitHub: se guardan como *secrets* del Worker de Cloudflare.

## 1. Twelve Data (bolsa)

1. Entra en https://twelvedata.com y pulsa **Sign up**. Elige el plan **Basic (gratis)**.
2. Confirma el correo y entra en **Dashboard > API Keys**.
3. Copia la clave.
4. En la carpeta del proyecto: `cd server/worker` y `npx wrangler@4 secret put TWELVE_DATA_KEY`. Pega la clave y pulsa Intro.

Límite gratis: 8 consultas por minuto y 800 al día. El Worker guarda las cotizaciones 15 minutos con la bolsa abierta y 2 horas con la bolsa cerrada, así que una sola persona gasta muy pocas.
El plan gratis solo da EE. UU. y divisas (por eso los índices van con sus fondos: SPY, QQQ y DIA).

## 2. football-data.org (Alavés)

1. Entra en https://www.football-data.org/client/register y regístrate con el plan **Free**.
2. Te llega la clave (*API token*) por correo.
3. `npx wrangler@4 secret put FOOTBALL_DATA_KEY` y pégala.

El plan gratis da resultados (con retraso), calendario y clasificación. No da plantillas ni estadísticas por jugador.

## 3. YouTube Data API v3 (buscador de canales)

1. Entra en https://console.cloud.google.com con tu cuenta de Google y crea un proyecto (por ejemplo, «Studio»).
2. Menú > **APIs y servicios > Biblioteca** > busca **YouTube Data API v3** > **Habilitar**.
3. **APIs y servicios > Credenciales > Crear credenciales > Clave de API**.
4. Recomendado: en la clave, **Restringir clave > Restricciones de API > YouTube Data API v3**.
5. `npx wrangler@4 secret put YOUTUBE_KEY` y pégala.

Cuota gratis: 10.000 unidades al día; cada búsqueda gasta 100 y se guarda un día. Los vídeos de los canales van por su RSS, que no gasta cuota.

## Comprobar

Abre `https://studio-api.<tu-subdominio>.workers.dev/health`: tiene que decir `"keys": {"twelveData": true, "footballData": true, "youtube": true}`.
