// Service worker de SGIP (alcance «/»). Script clásico, sin import: el navegador lo carga tal cual desde
// /sw.js, en desarrollo y en el paquete de entrega. Lo registra src/servicios/registroSw.js.
//
// Hace una sola cosa: si abrir o recargar una página de SGIP falla por la red (sin internet o con el servidor
// del front apagado), responde un aviso propio en lugar de la página de error del navegador. No usa la Cache
// Storage ni guarda nada, así que una versión nueva nunca deja restos. Pruebas: src/servicios/sw.prueba.js.

// Página autosuficiente: sin hojas, fuentes ni imágenes externas (con la red caída no cargarían).
// Sus colores son copias de src/estilos/tokens.css (no puede importarlo); la prueba los compara tema por tema.
// El script de la cabecera repite la regla de tema de index.html y pone la barra del navegador de su color.
const AVISO_SIN_CONEXION = `<!doctype html>
<html lang="es">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<meta name="theme-color" content="#F7F7F9">
<title>Sin conexión · SGIP</title>
<script>
(function () {
  var t = null, r = document.documentElement;
  try { t = localStorage.getItem('sgip.tema'); } catch (e) {}
  if (t !== 'claro' && t !== 'oscuro') t = window.matchMedia && window.matchMedia('(prefers-color-scheme: dark)').matches ? 'oscuro' : 'claro';
  r.setAttribute('data-tema', t);
  var barra = document.querySelector('meta[name="theme-color"]');
  if (barra) barra.setAttribute('content', t === 'oscuro' ? '#14121C' : '#F7F7F9');
})();
</script>
<style>
:root {
  --lienzo: #F7F7F9;
  --tinta: #1E1B2E;
  --acento: #6C54DF;
  --sobre-acento: #FFFFFF;
  --sobre-chrome: #FFFFFF;
  --sello-fondo: #6C54DF;
  color-scheme: light;
}
:root[data-tema="oscuro"] {
  --lienzo: #14121C;
  --tinta: #ECEAF5;
  --acento: #A594FF;
  --sobre-acento: #14121C;
  --sobre-chrome: #F2F0FA;
  --sello-fondo: #6C54DF;
  color-scheme: dark;
}
* { box-sizing: border-box; }
html, body { margin: 0; min-height: 100%; }
body {
  min-height: 100vh; min-height: 100dvh;
  display: grid; place-items: center;
  padding: max(1.5rem, env(safe-area-inset-top)) max(1.5rem, env(safe-area-inset-right)) max(1.5rem, env(safe-area-inset-bottom)) max(1.5rem, env(safe-area-inset-left));
  background: var(--lienzo); color: var(--tinta);
  font: 400 1rem/1.5 system-ui, -apple-system, "Segoe UI", Roboto, sans-serif;
  -webkit-text-size-adjust: 100%;
}
main { width: 100%; max-width: 26rem; text-align: center; }
.sello { display: block; width: 48px; height: 48px; margin: 0 auto 1.75rem; }
.sello-fondo { fill: var(--sello-fondo); }
.sello-barras { fill: var(--sobre-chrome); }
h1 { margin: 0 0 .5rem; font-size: 1.375rem; line-height: 1.3; font-weight: 700; letter-spacing: -.01em; text-wrap: balance; }
p { margin: 0 0 1.75rem; text-wrap: pretty; }
button {
  min-height: 44px; padding: .65rem 1.4rem;
  font: inherit; font-weight: 600;
  border: 0; border-radius: 6px;
  background: var(--acento); color: var(--sobre-acento);
  cursor: pointer; -webkit-tap-highlight-color: transparent;
}
button:hover { background: color-mix(in srgb, var(--acento) 88%, var(--tinta)); }
button:active { background: color-mix(in srgb, var(--acento) 80%, var(--tinta)); }
button:focus-visible { outline: 3px solid var(--acento); outline-offset: 3px; }
::selection { background: var(--acento); color: var(--sobre-acento); }
</style>
</head>
<body>
<main>
<svg class="sello" viewBox="0 0 640 640" aria-hidden="true" focusable="false">
<defs>
  <linearGradient id="sgip-s-cara" gradientUnits="userSpaceOnUse" x1="60" y1="280" x2="400" y2="480">
    <stop offset="0" stop-color="#A996FC"/>
    <stop offset="1" stop-color="#6C54DF"/>
  </linearGradient>
  <linearGradient id="sgip-s-luz" gradientUnits="userSpaceOnUse" x1="0" y1="430" x2="0" y2="580">
    <stop offset="0" stop-color="#A996FC" stop-opacity="0"/>
    <stop offset="1" stop-color="#A996FC" stop-opacity=".4"/>
  </linearGradient>
  <linearGradient id="sgip-s-canto" gradientUnits="userSpaceOnUse" x1="130" y1="0" x2="430" y2="0">
    <stop offset="0" stop-color="#6C54DF"/>
    <stop offset="1" stop-color="#FF9D2C"/>
  </linearGradient>
  <linearGradient id="sgip-s-raya" gradientUnits="userSpaceOnUse" x1="0" y1="55" x2="0" y2="201">
    <stop offset=".61" stop-color="#FFB662"/>
    <stop offset=".61" stop-color="#FF9D2C"/>
  </linearGradient>
</defs>
<g transform="translate(48 -19)">
  <path fill="url(#sgip-s-cara)" d="M30 162V230C31 275 60 318 110 346C170 378 300 396 362 420C392 432 420 466 420 512C420 578 372 622 305 622H178V646H330C440 646 517 580 517 470C517 390 470 330 400 308C330 284 240 278 192 260C165 250 148 235 148 205V162Z"/>
  <path fill="url(#sgip-s-luz)" d="M30 162V230C31 275 60 318 110 346C170 378 300 396 362 420C392 432 420 466 420 512C420 578 372 622 305 622H178V646H330C440 646 517 580 517 470C517 390 470 330 400 308C330 284 240 278 192 260C165 250 148 235 148 205V162Z"/>
  <path fill="#6C54DF" d="M362 420C392 432 420 466 420 512C420 578 372 622 305 622H178V646H330C395 644 446 590 446 512C446 468 412 440 362 420Z"/>
  <path fill="url(#sgip-s-canto)" d="M148 162V205C148 235 165 250 192 260C240 278 330 284 400 308C470 330 517 390 517 470C517 503 510.1 532.2 497.4 557C505 520 505 480 495 450C480 410 430 385 370 367C320 354 250 343 180 320C90 290 45 250 40 200V162Z"/>
  <g fill="none" stroke="#6C54DF" stroke-width="25" stroke-linecap="round" stroke-linejoin="round">
    <path fill="#A996FC" d="M41 472L153 514L175 632L66 590Z"/>
    <path d="M41 472L160 430L269 464M153 514L183 508"/>
    <path stroke="#6C54DF" stroke-width="28" d="M226 520L266 572L348 472"/>
  </g>
  <path fill="#6C54DF" d="M125 32.5H415Q431 32.5 441 45L510 140V162A60 60 0 0 1 405 201.7A60 60 0 0 1 315 201.7A60 60 0 0 1 225 201.7A60 60 0 0 1 135 201.7A60 60 0 0 1 30 162V140L99 45Q109 32.5 125 32.5Z"/>
  <g fill="#A996FC">
    <path d="M54 144V165A36 36 0 0 0 126 165V144Z"/>
    <path d="M234 144V165A36 36 0 0 0 306 165V144Z"/>
    <path d="M414 144V165A36 36 0 0 0 486 165V144Z"/>
  </g>
  <g fill="url(#sgip-s-raya)">
    <path d="M174 55H232L216 144V165A36 36 0 0 1 144 165V144Z"/>
    <path d="M308 55H366L396 144V165A36 36 0 0 1 324 165V144Z"/>
  </g>
</g>
</svg>
<h1>No se pudo conectar con SGIP.</h1>
<p>Revisa tu internet y vuelve a intentarlo.</p>
<button type="button" id="reintentar">Reintentar</button>
</main>
<script>
document.getElementById('reintentar').addEventListener('click', function () { location.reload(); });
</script>
</body>
</html>
`

// Una versión nueva toma el mando de inmediato: no guarda nada que haya que migrar.
self.addEventListener('install', () => {
  self.skipWaiting()
})

self.addEventListener('activate', (evento) => {
  evento.waitUntil(self.clients.claim())
})

self.addEventListener('fetch', (evento) => {
  const peticion = evento.request
  // Solo abrir o recargar una página; los archivos, imágenes y llamadas a la API van directo a la red.
  if (peticion.mode !== 'navigate') return
  const url = new URL(peticion.url)
  if (url.origin !== self.location.origin) return
  // Misma regla que servidor-entrega.mjs: una navegación a /api (un PDF o un Excel) nunca recibe el aviso.
  const ruta = url.pathname + url.search
  if (ruta === '/api' || ruta.startsWith('/api/') || ruta.startsWith('/api?')) return
  evento.respondWith(
    fetch(peticion).catch(
      () => new Response(AVISO_SIN_CONEXION, { headers: { 'Content-Type': 'text/html; charset=utf-8' } }),
    ),
  )
})
