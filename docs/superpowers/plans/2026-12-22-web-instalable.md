# Web instalable (PWA) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** SGIP se puede instalar como app en Windows y Android desde Chrome o Edge, con ícono propio, aviso sin conexión y botón «Instalar SGIP», sin guardar datos de negocio en el aparato.

**Architecture:** Manifiesto y service worker escritos a mano en `web/public/` (los sirve igual Vite en desarrollo y `servidor-entrega.mjs` en producción). El service worker solo atiende navegaciones fuera de `/api/` y solo guarda `/sin-conexion.html`. El evento de instalación se captura en un módulo de `servicios/` cargado desde `main.jsx` antes de pintar.

**Tech Stack:** React 18 + Vite 8 (JavaScript), Vitest + jsdom, Playwright en Chrome. Sin dependencias nuevas.

**Spec:** `docs/superpowers/specs/2026-12-22-web-instalable-design.md`

## Global Constraints

- Sin dependencias nuevas ni descargas (`npm install` prohibido; `node_modules` es un enlace compartido).
- Colores: el manifiesto y `sin-conexion.html` no pueden importar `tokens.css`; usan copias exactas de `--sello-fondo` `#6C54DF`, `--sobre-chrome` `#FFFFFF`, `--lienzo` `#F7F7F9` (claro) y `#14121C` (oscuro), `--tinta` `#1E1B2E` (claro) y `#ECEAF5` (oscuro), `--acento` `#6C54DF` (claro) y `#A594FF` (oscuro). Una prueba las compara con `tokens.css`.
- Ícono = el sello del menú (`.marca-sello` de `armazon.css`): cuadrado redondeado `--sello-fondo` con tres barras `--sobre-chrome` de alto 7, 12 y 16 sobre 31, ancho 4, giradas 30°, alineadas abajo. Nunca los logos `docs/mockups/svg/Logo-*` (no se suben).
- Textos exactos: botón «Instalar SGIP»; página suelta «No se pudo conectar con SGIP.» + «Revisa tu internet y vuelve a intentarlo.» + botón «Reintentar»; franja «Sin conexión. No se puede guardar nada por ahora; repítelo cuando vuelva.»
- Manifiesto: `name` «SGIP · Inventario y ventas», `short_name` «SGIP», `id` «/», `scope` «/», `start_url` «/app», `display` «standalone», `lang` «es-CO», `theme_color` `#6C54DF`, `background_color` `#F7F7F9`.
- El service worker nunca guarda nada de `/api/`, ni páginas de la app, ni `/assets`. Caché con nombre `sgip-sin-conexion-v1`.
- Pruebas: `*.prueba.js(x)` con Vitest; e2e solo Chrome. Interfaz con la skill `impeccable`, modo Operate.
- No arrancar Vite ni la muestra desde un implementador; el orquestador corre los e2e.

## Review Focus

1. Una descarga o un PDF abierto como navegación a `/api/...` con la red caída: no debe responder el aviso HTML ni guardarse. (Tarea 2: prueba `deja pasar una navegación a /api/`.)
2. `beforeinstallprompt` llega en «/acceso», antes de montar el menú: el botón debe aparecer igual al entrar. (Tarea 3: prueba `el evento que llegó antes de montar el botón lo muestra`.)
3. Wifi caído con la muestra en 127.0.0.1: el navegador dice «sin red» pero SGIP responde; no debe salir la franja. (Tarea 3: prueba `no muestra la franja si la comprobación responde`.)
4. Una versión nueva del service worker deja la caché vieja: debe borrarla al activarse. (Tarea 2: prueba `al activarse borra las cachés de otras versiones`.)
5. Los specs e2e existentes con `page.route` no deben cambiar de resultado por el service worker. (Tarea 4: `serviceWorkers: 'block'` por omisión; corrida completa.)

---

### Task 1: Ícono, manifiesto, `index.html` y ruta `/app`

**Files:**
- Create: `web/public/icono.svg` (fuente del sello, 512×512)
- Create: `web/scripts/generar-iconos.mjs` (Playwright `chromium.launch({ channel: 'chrome' })`, pinta el SVG y guarda PNG)
- Create: `web/public/iconos/icono-192.png`, `icono-512.png`, `icono-maskable-512.png` (sello al 80 % centrado sobre fondo `#6C54DF` a sangre), `apple-touch-icon.png` (180), `web/public/favicon.png` (32)
- Create: `web/public/manifest.webmanifest`
- Modify: `web/index.html` (manifest, `theme-color` con `media="(prefers-color-scheme: light)"` `#F7F7F9` y `dark` `#14121C`, `apple-touch-icon`, `icon`, `apple-mobile-web-app-title` «SGIP», `meta name="description"`)
- Modify: `web/src/App.jsx` (ruta `/app` → `<IrAlInicio />`)
- Test: `web/src/servicios/instalable.prueba.js` (manifiesto, colores contra tokens, `index.html`), `web/src/App.prueba.jsx` o la prueba de rutas existente, `web/servidor-entrega.prueba.js`

**Interfaces:**
- Produces: `/manifest.webmanifest`, `/iconos/*.png`, `/favicon.png`, ruta `/app`.

- [ ] **Step 1: Pruebas rojas.**
  - `el manifiesto tiene los campos de instalación`: lee `public/manifest.webmanifest` con `fs`, `JSON.parse`, y exige los valores exactos de Global Constraints, íconos 192 y 512 `image/png` `purpose: "any"` y uno 512 `purpose: "maskable"`, y que cada archivo de ícono exista en `public/`.
  - `los colores copiados coinciden con tokens.css`: extrae de `src/estilos/tokens.css` `--sello-fondo` y `--lienzo` del bloque `:root` claro y compara con `theme_color` y `background_color`.
  - `index.html enlaza el manifiesto y los íconos`: contiene `rel="manifest" href="/manifest.webmanifest"`, los dos `theme-color` con su `media`, `apple-touch-icon` y `icon`.
  - `/app sin sesión lleva a /acceso` y `/app con sesión de administrador lleva a su inicio` (render con `MemoryRouter initialEntries={['/app']}`, como las pruebas de rutas existentes).
  - En `servidor-entrega.prueba.js`: `sirve el manifiesto como application/manifest+json sin caché larga` y `sirve un archivo .js de la raíz con no-cache` (crea `sw.js` en el `dist` de la prueba).
- [ ] **Step 2:** `npx vitest run src/servicios/instalable.prueba.js servidor-entrega.prueba.js <prueba de rutas>` → FALLA por archivos y ruta inexistentes (las del servidor pueden pasar ya: si pasan, quedan como protección y se dice en el informe).
- [ ] **Step 3:** Escribir `icono.svg`, `generar-iconos.mjs` (documentar en su cabecera cómo correrlo: `node scripts/generar-iconos.mjs`), generar los PNG, el manifiesto, el `index.html` y la ruta.
- [ ] **Step 4:** Las mismas pruebas → PASAN. Abrir un PNG con la herramienta de lectura de imágenes y comprobar a ojo que es el sello.
- [ ] **Step 5: Commit** `test:` y `feat: SGIP tiene ícono, manifiesto y ruta /app para instalarse`.

### Task 2: Service worker y aviso sin conexión

**Files:**
- Create: `web/public/sw.js` (script clásico, sin `import`)
- Create: `web/public/sin-conexion.html` (autosuficiente: CSS y sello en línea; `prefers-color-scheme` para claro/oscuro; botón «Reintentar» que hace `location.reload()`)
- Create: `web/src/servicios/registroSw.js` — `registrarServiceWorker(nav = navigator): Promise<void>`; registra `/sw.js` con `{ scope: '/' }` si `'serviceWorker' in nav`; nunca lanza (captura y `console.warn`).
- Modify: `web/src/main.jsx` (llama `registrarServiceWorker()` tras `window` `load`)
- Test: `web/src/servicios/sw.prueba.js`, `web/src/servicios/registroSw.prueba.js`, y en `instalable.prueba.js` los colores de `sin-conexion.html`

**Interfaces:**
- Consumes: nada de la Tarea 1 salvo que coexisten en `public/`.
- Produces: `/sw.js` con `CACHE = 'sgip-sin-conexion-v1'`, `PAGINA_SIN_CONEXION = '/sin-conexion.html'`; `registrarServiceWorker`.

`sw.js` se prueba cargándolo con `fs.readFileSync` y `new Function('self', 'caches', 'fetch', 'Response', codigo)` con dobles: `self.addEventListener` guarda los manejadores; `caches` es un mapa en memoria (`open`, `keys`, `delete`, `match`); `fetch` es un `vi.fn`.

- [ ] **Step 1: Pruebas rojas** (`sw.prueba.js`):
  - `al instalarse guarda solo la página sin conexión` → tras el `install` (con `waitUntil` resuelto) la caché `sgip-sin-conexion-v1` tiene exactamente `/sin-conexion.html`; se llamó `self.skipWaiting()`.
  - `al activarse borra las cachés de otras versiones` → con `sgip-sin-conexion-v0` y `otra` presentes, tras `activate` solo queda `sgip-sin-conexion-v1` y se llamó `self.clients.claim()`; una caché ajena que no empieza por `sgip-` no se toca.
  - `una navegación con red responde la red y no guarda nada` → `respondWith` recibe la respuesta de `fetch`; la caché no cambia.
  - `una navegación sin red responde la página sin conexión` → `fetch` rechaza; la respuesta es la guardada.
  - `deja pasar una navegación a /api/` → `request.mode === 'navigate'`, URL `/api/v1/ventas/7/pdf`: no se llama `respondWith`.
  - `no atiende lo que no es navegación` → `/assets/x.js` y `/api/v1/productos` con `mode: 'cors'`: no se llama `respondWith`.
  - `no atiende otro origen` → navegación a `https://otro.ejemplo/`: no se llama `respondWith`.
  - `registroSw.prueba.js`: `registra /sw.js con alcance /`, `no hace nada sin serviceWorker`, `un fallo al registrar no lanza`.
  - `instalable.prueba.js`: `la página sin conexión trae los textos y colores` (textos exactos de Global Constraints; contiene `#F7F7F9`, `#14121C`, `#6C54DF`; no enlaza archivos externos: ni `<link rel="stylesheet"`, ni `<script src`, ni `<img src`).
- [ ] **Step 2:** `npx vitest run src/servicios/sw.prueba.js src/servicios/registroSw.prueba.js src/servicios/instalable.prueba.js` → FALLA.
- [ ] **Step 3:** Implementar `sw.js`, `sin-conexion.html`, `registroSw.js` y la llamada en `main.jsx`.
- [ ] **Step 4:** Las mismas pruebas → PASAN; suite completa de Vitest en verde.
- [ ] **Step 5: Commit** `test:` y `feat: sin conexión, SGIP muestra un aviso en lugar de la página de error`.

### Task 3: Botón «Instalar SGIP» y franja sin conexión

**Files:**
- Create: `web/src/servicios/instalacion.js`:
  - `capturarInstalacion(win = window): void` — escucha `beforeinstallprompt` (con `preventDefault()`, guarda el evento) y `appinstalled` (descarta el evento); idempotente.
  - `puedeInstalar(win = window): boolean` — hay evento guardado y no `matchMedia('(display-mode: standalone)').matches`.
  - `instalar(): Promise<'accepted' | 'dismissed' | null>` — `prompt()`, espera `userChoice`, descarta el evento siempre.
  - `suscribirInstalacion(fn): () => void` — avisa cada cambio.
- Create: `web/src/servicios/useInstalacion.js` — `useInstalacion(): { puede: boolean, instalar: () => Promise<...> }` con `useSyncExternalStore`.
- Create: `web/src/servicios/conexion.js` — `comprobarConexion(fetchImpl = fetch): Promise<boolean>` hace `GET /manifest.webmanifest?comprobar=<Date.now()>` con `cache: 'no-store'`; `true` si responde (cualquier estado HTTP), `false` si rechaza.
- Create: `web/src/componentes/AvisoSinConexion.jsx` (+ estilos en `comun.css` con tokens) — al evento `offline` comprueba; si falla, muestra la franja `role="status"` y repite la comprobación cada 10 s y en `online`; la oculta cuando responde.
- Modify: `web/src/main.jsx` (`capturarInstalacion()` antes de `createRoot`), `web/src/App.jsx` (monta `<AvisoSinConexion />` una vez, sobre las rutas), `web/src/componentes/MenuLateral.jsx` (botón «Instalar SGIP» en `menu-perfil`, antes de «Salir», con ícono; plegado: solo ícono con `aria-label` y `title`), `armazon.css`.
- Test: `instalacion.prueba.js`, `conexion.prueba.js`, `AvisoSinConexion.prueba.jsx`, `MenuLateral.prueba.jsx`

**Interfaces:**
- Consumes: `/manifest.webmanifest` de la Tarea 1 como recurso de comprobación.
- Produces: las funciones de arriba.

- [ ] **Step 1: Pruebas rojas.**
  - `instalacion.prueba.js`: `guarda el evento y evita el aviso del navegador` (se llamó `preventDefault`, `puedeInstalar()` true); `instalar usa el evento una sola vez` (tras `instalar()` → `puedeInstalar()` false y un segundo `instalar()` devuelve null sin llamar `prompt`); `al instalarse descarta el evento` (`appinstalled`); `dentro de la app instalada no se ofrece` (`display-mode: standalone` → false); `avisa a los suscriptores`.
  - `conexion.prueba.js`: `responde true si el servidor contesta aunque sea un error HTTP`, `false si la petición falla`, `pide sin caché y con marca de tiempo`.
  - `AvisoSinConexion.prueba.jsx` (temporizadores falsos): `no muestra la franja si la comprobación responde`; `muestra la franja si la comprobación falla` (texto exacto, `role="status"`); `la quita cuando vuelve la conexión`; `limpia el intervalo al desmontarse`.
  - `MenuLateral.prueba.jsx`: `el evento que llegó antes de montar el botón lo muestra` (dispara `beforeinstallprompt` tras `capturarInstalacion()` y antes de renderizar → botón «Instalar SGIP» visible); `sin evento no hay botón`; `al pulsarlo abre el diálogo del navegador y desaparece`.
- [ ] **Step 2:** Correr esas pruebas → FALLAN.
- [ ] **Step 3:** Implementar (con `impeccable`, modo Operate; la franja no tapa la barra superior ni el botón «Cobrar»; contraste AA en los dos temas).
- [ ] **Step 4:** Pruebas → PASAN; Vitest completo, ESLint (`src e2e`) y `npm run build` limpios.
- [ ] **Step 5: Commit** `test:` y `feat: botón «Instalar SGIP» en el menú y aviso cuando SGIP no responde`.

### Task 4: e2e en Chrome y documentos

**Files:**
- Modify: `web/e2e/playwright.config.js` (`serviceWorkers: 'block'` en `use`)
- Create: `web/e2e/15-instalable.spec.js` (`test.use({ serviceWorkers: 'allow' })`)
- Create: `docs/decisiones/ADR-0040-la-app-del-celular-y-del-escritorio-es-la-web-instalable.md`
- Modify: `docs/decisiones/ADR-0010-stack-del-front.md` y `ADR-0012-operacion-sin-conexion.md` (nota posterior fechada 2026-12-22), `docs/decisiones/README.md`, `docs/manual-tecnico.md` (sección PWA, tabla de ADR, conteos de pruebas y specs), `docs/manual-de-usuario/04-preguntas-frecuentes.md` (o el archivo que corresponda: cómo instalar en Windows con Chrome/Edge, Android con Chrome, iPhone con Safari «Compartir → Agregar a inicio»; que la app instalada pide iniciar sesión cada vez y necesita internet), `README.md` raíz, y toda mención vigente de «React Native» en `docs/` y el README (salvo las históricas, que se marcan como reemplazadas).

- [ ] **Step 1: e2e** `15-instalable.spec.js`:
  - `el manifiesto es válido y sus íconos cargan` (`request.get` del manifiesto: 200, tipo `application/manifest+json`, cada ícono 200 `image/png`).
  - `el service worker toma el control` (`page.goto('/acceso')`, espera `navigator.serviceWorker.ready` y `navigator.serviceWorker.controller` no nulo tras recargar).
  - `sin red, recargar muestra el aviso` (`context.setOffline(true)`, `page.reload()`, se ve «No se pudo conectar con SGIP.»; con `setOffline(false)` y «Reintentar» vuelve «/acceso»). Si `setOffline` no afecta al service worker en esta versión de Playwright, documentarlo en el informe y usar `context.route('**/acceso', r => r.abort())` como corte.
  - `nada de /api queda guardado` (tras iniciar sesión con la cuenta de prueba de la muestra y navegar, `caches.keys()` + `cache.keys()` solo contienen `/sin-conexion.html`).
- [ ] **Step 2:** ESLint de `e2e`. El orquestador corre el spec y la suite completa en la pila aislada.
- [ ] **Step 3: Documentos** con los puntos del spec §5 «Documentos».
- [ ] **Step 4: Commit** `test: recorrido de la web instalable en Chrome` y `docs: la app del celular y del escritorio es la web instalable (ADR-0040)`.
