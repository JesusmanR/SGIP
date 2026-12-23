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
<svg class="sello" viewBox="0 0 31 31" aria-hidden="true" focusable="false">
<rect class="sello-fondo" width="31" height="31" rx="9"/>
<g class="sello-barras">
<rect x="7.5" y="16" width="4" height="7" rx="2" transform="rotate(30 9.5 19.5)"/>
<rect x="13.5" y="11" width="4" height="12" rx="2" transform="rotate(30 15.5 17)"/>
<rect x="19.5" y="7" width="4" height="16" rx="2" transform="rotate(30 21.5 15)"/>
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
