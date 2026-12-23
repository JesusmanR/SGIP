# Web instalable (PWA) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** SGIP se puede instalar como app en Windows y Android desde Chrome o Edge, con ícono propio, aviso sin conexión y botón «Instalar SGIP», sin guardar datos de negocio en el aparato.

**Architecture:** Manifiesto y service worker escritos a mano en `web/public/` (los sirve igual Vite en desarrollo y `servidor-entrega.mjs` en producción). El service worker solo atiende navegaciones fuera de `/api` y no guarda nada: el aviso sin conexión es HTML dentro de `sw.js`. El evento de instalación se captura en un módulo de `servicios/` cargado desde `main.jsx` antes de pintar.

**Tech Stack:** React 18 + Vite 8 (JavaScript), Vitest + jsdom, Playwright en Chrome. Sin dependencias nuevas.

**Spec:** `docs/superpowers/specs/2026-12-22-web-instalable-design.md`

## Global Constraints

- Sin dependencias nuevas ni descargas (`npm install` prohibido; `node_modules` es un enlace compartido).
- Colores: el manifiesto y el aviso de `sw.js` no pueden importar `tokens.css`; usan copias exactas de `--sello-fondo` `#6C54DF`, `--sobre-chrome` `#FFFFFF`, `--lienzo` `#F7F7F9` (claro) y `#14121C` (oscuro), `--tinta` `#1E1B2E` (claro) y `#ECEAF5` (oscuro), `--acento` `#6C54DF` (claro) y `#A594FF` (oscuro), `--sobre-acento` `#FFFFFF` (claro) y `#14121C` (oscuro), `--sobre-chrome` `#FFFFFF` (claro) y `#F2F0FA` (oscuro). Una prueba las compara con `tokens.css`, leyendo el bloque `:root` claro aparte del oscuro.
- Ícono = el sello del menú (`.marca-sello` de `armazon.css`): cuadrado redondeado `--sello-fondo` con tres barras `--sobre-chrome` de alto 7, 12 y 16 sobre 31, ancho 4, giradas 30°, alineadas abajo. Nunca los logos `docs/mockups/svg/Logo-*` (no se suben).
- Textos exactos: botón «Instalar SGIP»; página suelta «No se pudo conectar con SGIP.» + «Revisa tu internet y vuelve a intentarlo.» + botón «Reintentar».
- Manifiesto: `name` «SGIP · Inventario y ventas», `short_name` «SGIP», `id` «/», `scope` «/», `start_url` «/app», `display` «standalone», `lang` «es-CO», `theme_color` `#F7F7F9`, `background_color` `#F7F7F9`.
- El service worker no usa Cache Storage. Filtro de `/api` igual a `servidor-entrega.mjs` (`/api`, `/api/…`, `/api?…`).
- La franja sin conexión de la app ya existe (`AvisoConexion.jsx`) y no se toca.
- Pruebas: `*.prueba.js(x)` con Vitest; e2e solo Chrome. Interfaz con la skill `impeccable`, modo Operate.
- No arrancar Vite ni la muestra desde un implementador; el orquestador corre los e2e.

## Review Focus

1. Una descarga o un PDF abierto como navegación a `/api/...` con la red caída: no debe responder el aviso HTML ni guardarse. (Tarea 2: prueba `deja pasar una navegación a /api/`.)
2. `beforeinstallprompt` llega en «/acceso», antes de montar el menú: el botón debe aparecer igual al entrar. (Tarea 3: prueba `el evento que llegó antes de montar el botón lo muestra`.)
3. El usuario eligió tema oscuro a mano en un aparato claro: la barra de la ventana y el aviso sin conexión deben salir oscuros. (Tarea 2: `el aviso toma el tema guardado`; Tarea 3: `aplicarTema actualiza theme-color`.)
4. Una versión nueva del service worker queda esperando y la vieja sigue mandando: `skipWaiting` y `clients.claim`. (Tarea 2: `al instalarse no espera` y `al activarse toma el control`.)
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

### Task 2: Service worker con el aviso sin conexión

**Files:**
- Create: `web/public/sw.js` (script clásico, sin `import`; constante `AVISO_SIN_CONEXION` con el HTML autosuficiente: CSS y sello en línea, script mínimo que toma `localStorage['sgip.tema']` o `prefers-color-scheme` como `index.html`, botón «Reintentar» con `location.reload()`, texto `--sobre-acento` sobre `--acento` de cada tema, barras del sello `--sobre-chrome` de cada tema; `<meta name="theme-color">` que el script pone en `#F7F7F9` o `#14121C` según el tema)
- Create: `web/src/servicios/registroSw.js` — `registrarServiceWorker(nav = navigator): Promise<void>`; registra `/sw.js` con `{ scope: '/' }` si `'serviceWorker' in nav`; nunca lanza (captura y `console.warn`).
- Modify: `web/src/main.jsx` (llama `registrarServiceWorker()` tras el `load` de `window`), `web/package.json` (`lint`: `eslint src public/sw.js`), `web/eslint.config.js` (`{ files: ['public/sw.js'], languageOptions: { sourceType: 'script', globals: { ...globals.serviceworker } } }`)
- Test: `web/src/servicios/sw.prueba.js`, `web/src/servicios/registroSw.prueba.js`

**Interfaces:**
- Produces: `/sw.js`; `registrarServiceWorker`.

`sw.prueba.js` empieza con `// @vitest-environment node` (como `servidor-entrega.prueba.js`), usa URLs absolutas en las peticiones simuladas, lee `public/sw.js` con `fs` y lo ejecuta con `node:vm` en un contexto con `self` simulado (`addEventListener` guarda los manejadores, `skipWaiting`, `clients.claim`, `location.origin`), `fetch` como `vi.fn`, `Response` y `URL` reales de Node, y `caches` como espía que falla si se usa.

- [ ] **Step 1: Pruebas rojas** (`sw.prueba.js`):
  - `al instalarse no espera` → `install` llama `self.skipWaiting()`.
  - `al activarse toma el control` → `activate` hace `waitUntil(self.clients.claim())`.
  - `una navegación con red responde la red` → `respondWith` recibe la respuesta de `fetch`.
  - `una navegación sin red responde el aviso` → `fetch` rechaza; respuesta 200 `text/html; charset=utf-8` cuyo cuerpo trae «No se pudo conectar con SGIP.», «Revisa tu internet y vuelve a intentarlo.» y el botón «Reintentar».
  - `deja pasar las navegaciones a /api` → `mode: 'navigate'` con `/api`, `/api/v1/ventas/7/pdf` y `/api?x=1`: no se llama `respondWith`. `/apis-externas` sí se atiende.
  - `no atiende lo que no es navegación` → `/assets/x.js` y `/api/v1/productos` con `mode: 'cors'`: no se llama `respondWith`.
  - `no atiende otro origen` → navegación a `https://otro.ejemplo/`: no se llama `respondWith`.
  - `nunca usa la Cache Storage` → en todos los casos anteriores el espía `caches` no se tocó.
  - `el aviso no enlaza archivos externos` → el HTML no contiene `<link rel="stylesheet"`, `<script src` ni `<img src`.
  - `el aviso toma el tema guardado` → el HTML lee `sgip.tema` y usa `prefers-color-scheme`; contiene `#F7F7F9`, `#14121C`, `#6C54DF`, `#A594FF`, `#1E1B2E`, `#ECEAF5`, `#FFFFFF` y `#F2F0FA`, y una prueba compara esos valores con `tokens.css`.
  - `el aviso pone la barra del color de su tema` → el HTML trae `meta name="theme-color"` y su script le asigna `#14121C` con tema oscuro y `#F7F7F9` con claro.
  - `registroSw.prueba.js`: `registra /sw.js con alcance /`, `no hace nada sin serviceWorker`, `un fallo al registrar no lanza`.
- [ ] **Step 2:** `npx vitest run src/servicios/sw.prueba.js src/servicios/registroSw.prueba.js` → FALLA.
- [ ] **Step 3:** Implementar `sw.js`, `registroSw.js`, la llamada en `main.jsx` y el lint.
- [ ] **Step 4:** Las mismas pruebas → PASAN; Vitest completo y `npm run lint` en verde.
- [ ] **Step 5: Commit** `test:` y `feat: sin conexión, SGIP muestra un aviso en lugar de la página de error`.

### Task 3: Botón «Instalar SGIP» y color de la barra

**Files:**
- Create: `web/src/servicios/instalacion.js`:
  - `capturarInstalacion(win = window): void` — escucha `beforeinstallprompt` (con `preventDefault()`, guarda el evento) y `appinstalled` (descarta el evento); idempotente.
  - Un solo estado de módulo; la idempotencia es por `win` (`WeakSet`). Las pruebas lo reinician en `beforeEach` con `window.dispatchEvent(new Event('appinstalled'))`.
  - `puedeInstalar(win = window): boolean` — hay evento guardado y no está instalada: `!(typeof win.matchMedia === 'function' && win.matchMedia('(display-mode: standalone)').matches)` (sin `matchMedia` = no instalada; jsdom no lo trae).
  - `instalar(): Promise<'accepted' | 'dismissed' | null>` — descarta el evento antes del primer `await` (un doble clic no llama dos veces a `prompt()`), llama `prompt()` y devuelve `(await evento.userChoice).outcome`; `null` si no había evento o si `prompt()` rechaza.
  - `suscribirInstalacion(fn): () => void` — avisa cada cambio.
- Create: `web/src/servicios/useInstalacion.js` — `useInstalacion(): { puede: boolean, instalar: () => Promise<...> }` con `useSyncExternalStore`.
- Modify: `web/src/main.jsx` (`capturarInstalacion()` antes de `createRoot`), `web/src/componentes/MenuLateral.jsx` (botón «Instalar SGIP» en una fila propia justo antes de `.menu-perfil`, `min-height: var(--toque-minimo)`, ícono `download` de `Icono.jsx`, texto en `<span className="menu-rotulo">`; plegado: solo ícono con `aria-label` y `title`), `armazon.css` (las reglas del plegado van dentro de la `@media` de escritorio, como exige `menu-plegable.prueba.js`), `web/src/servicios/tema.js` (`aplicarTema` deja los dos `meta[name="theme-color"]` con el `--lienzo` del tema elegido: `#F7F7F9` claro, `#14121C` oscuro).
- Test: `instalacion.prueba.js`, `MenuLateral.prueba.jsx`, `tema.prueba.js`

- [ ] **Step 1: Pruebas rojas.**
  - `instalacion.prueba.js`: `guarda el evento y evita el aviso del navegador` (se llamó `preventDefault`, `puedeInstalar()` true); `instalar usa el evento una sola vez` (tras `instalar()` → `puedeInstalar()` false y un segundo `instalar()` devuelve null sin llamar `prompt`); `al instalarse descarta el evento` (`appinstalled`); `dentro de la app instalada no se ofrece` (`display-mode: standalone` → false); `avisa a los suscriptores`.
  - `MenuLateral.prueba.jsx`: `el evento que llegó antes de montar el botón lo muestra` (dispara `beforeinstallprompt` tras `capturarInstalacion()` y antes de renderizar → botón «Instalar SGIP» visible); `sin evento no hay botón`; `al pulsarlo abre el diálogo del navegador y desaparece`; `plegado muestra solo el ícono con nombre accesible` (comprueba `aria-label`, `title` y que el texto va en `.menu-rotulo`; jsdom no aplica CSS).
  - `tema.prueba.js`: `aplicarTema actualiza theme-color` (con los dos meta en el documento, `aplicarTema('oscuro')` los deja en `#14121C` y `aplicarTema('claro')` en `#F7F7F9`; sin meta no falla).
- [ ] **Step 2:** Correr esas pruebas → FALLAN.
- [ ] **Step 3:** Implementar (con `impeccable`, modo Operate; contraste AA en los dos temas).
- [ ] **Step 4:** Pruebas → PASAN; Vitest completo, ESLint (`src e2e public/sw.js`) y `npm run build` limpios.
- [ ] **Step 5: Commit** `test:` y `feat: botón «Instalar SGIP» en el menú`.

### Task 4: e2e en Chrome y documentos

**Files:**
- Modify: `web/e2e/playwright.config.js` (`serviceWorkers: 'block'` en `use`)
- Create: `web/e2e/15-instalable.spec.js` (`test.use({ serviceWorkers: 'allow' })`)
- Create: `docs/decisiones/ADR-0040-la-app-del-celular-y-del-escritorio-es-la-web-instalable.md`
- Modify: `docs/decisiones/ADR-0010-stack-del-front.md` y `ADR-0012-operacion-sin-conexion.md` (nota posterior fechada 2026-12-22), `docs/decisiones/README.md`, `docs/manual-tecnico.md` (sección PWA, tabla de ADR, conteos de pruebas y specs), `docs/manual-de-usuario/04-preguntas-frecuentes.md` (o el archivo que corresponda: cómo instalar en Windows con Chrome/Edge, Android con Chrome, iPhone con Safari «Compartir → Agregar a inicio»; que la app instalada pide iniciar sesión cada vez y necesita internet), `README.md` raíz (líneas 59-60 y 173-174), `docs/manual-tecnico.md` (353, 372, 465), `ADR-0001` (43), `ADR-0018` (8, 34), `docs/decisiones/README.md` (28), `web/README.md` (una línea sobre la PWA), `movil/README.md` y `escritorio/README.md` (quedan como un README que remite a ADR-0040), y toda mención vigente de «React Native» en `docs/` (las históricas se marcan como reemplazadas; ADR-0010 líneas 76-79 incluidas). El manual dice también que una app abierta en segundo plano conserva la sesión: usar «Salir» y el bloqueo del aparato, y que las fotos de productos pueden quedar en la caché del navegador como en la web.

- [ ] **Step 1: e2e** `15-instalable.spec.js` (iniciar sesión con `entrar`/`api` de `e2e/soporte/fixtures.js`):
  - `el manifiesto es válido y sus íconos cargan` (`request.get` del manifiesto: 200, tipo `application/manifest+json`, cada ícono 200 `image/png`).
  - `el service worker toma el control` (`page.goto('/acceso')`, espera `navigator.serviceWorker.ready` y `navigator.serviceWorker.controller` no nulo tras recargar).
  - `sin red, recargar muestra el aviso` (`context.setOffline(true)`, `page.reload()`, se ve «No se pudo conectar con SGIP.»; con `setOffline(false)` y «Reintentar» vuelve «/acceso»). Escribir la prueba con `setOffline`. El orquestador la corre; si `setOffline` no corta el `fetch` del service worker, el orquestador decide el plan B: `npm run build`, `iniciarServidorEntrega({ dist, api: SGIP_E2E_URL, puerto: 0 })` y navegar a esa URL, `closeAllConnections()` y `close()` antes de recargar, y relevantarlo en el mismo puerto antes de «Reintentar».
  - `nada de /api queda guardado` (tras iniciar sesión con la cuenta de prueba de la muestra y navegar, `caches.keys()` está vacío).
- [ ] **Step 2:** ESLint de `e2e`. El orquestador corre el spec y la suite completa en la pila aislada.
- [ ] **Step 3: Documentos** con los puntos del spec §5 «Documentos».
- [ ] **Step 4: Commit** `test: recorrido de la web instalable en Chrome` y `docs: la app del celular y del escritorio es la web instalable (ADR-0040)`.
