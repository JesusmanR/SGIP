# ADR-0040 · La app del celular y del escritorio es la web instalable

Estado: aceptada · 2026-12-22 · reemplaza la parte de React Native de la ADR-0010

## Contexto

La ADR-0010 decidió que los clientes de escritorio y móvil se harían en
React Native. Nunca se construyeron: `escritorio/` y `movil/` solo tenían un
README. El motivo de fondo de esos clientes era la ADR-0012: tener caja
cuando se cae el internet.

El 2026-12-21 el usuario pidió SGIP en la web, en el celular y en el
computador. Entre hacer apps aparte o instalar la misma web eligió la
segunda: «sí, web instalable está bien». Lo que busca es abrir SGIP desde su
propio ícono, en su ventana, sin la barra del navegador; no publicar en
tiendas ni mantener otra app.

El diseño completo está en
`docs/superpowers/specs/2026-12-22-web-instalable-design.md`.

## Decisión

**La app del celular y la del computador son el front web, instalable** (una
PWA). Es el mismo código y la misma versión que la web: no hay una segunda
app que mantener ni que publicar.

**Manifiesto y service worker escritos a mano**, sin dependencias nuevas.

- `web/public/manifest.webmanifest`: nombre «SGIP · Inventario y ventas»,
  nombre corto «SGIP», `id` y `scope` «/», `start_url` «/app», ventana propia
  (`standalone`), `lang` «es-CO» y los íconos. Sus colores son copias de
  `tokens.css`, y una prueba las compara.
- El ícono es el sello del menú (`.marca-sello`). Los PNG salen de
  `web/public/icono.svg` con `web/scripts/generar-iconos.mjs` y se guardan
  en el repositorio.
- `/app` lleva sin sesión a «Iniciar sesión» y con sesión al inicio del rol.
  Al abrirse, la app instalada nunca entra por la landing.
- `web/public/sw.js` (alcance «/») **no usa la Cache Storage**: no guarda
  `/api`, ni páginas, ni el código de la app. Solo atiende las navegaciones
  (abrir o recargar una página) del mismo origen y fuera de `/api` (`/api`,
  `/api/…`, `/api?…`, la misma regla de `servidor-entrega.mjs`). Las manda a
  la red y, si la red falla, responde un aviso escrito dentro del propio
  `sw.js`: «No se pudo conectar con SGIP. Revisa tu internet y vuelve a
  intentarlo.», con un botón «Reintentar». Una navegación a `/api/` (abrir un
  PDF o un Excel) y todo lo demás van directo a la red.
- Al instalarse llama `skipWaiting()` y al activarse `clients.claim()`. Como
  no guarda nada, cada apertura usa la versión más reciente y una versión
  nueva no deja restos. El servidor de entrega sirve `sw.js` y el manifiesto
  con `no-cache`.
- Lo registra `web/src/servicios/registroSw.js` desde `main.jsx` cuando la
  página ya cargó, también en el servidor de Vite (la muestra). Si el
  navegador no lo admite o falla, la web sigue igual.
- Botón «Instalar SGIP» en el menú lateral, junto a «Salir», solo cuando el
  navegador ofrece instalar (`beforeinstallprompt`). El evento se captura en
  `main.jsx` antes de pintar (`web/src/servicios/instalacion.js`), porque
  puede llegar en «/acceso», antes de que exista el menú. El botón se oculta
  al instalar o dentro de la app instalada.
- `theme-color` sigue el tema: `index.html` trae uno por preferencia del
  aparato; su script previo a la pintura fija los dos en el color del tema
  guardado, y `aplicarTema` los cambia cuando el usuario elige claro u oscuro.
- El manifiesto usa el lienzo claro (`#F7F7F9`) en `theme_color` y en
  `background_color`: al abrir, la barra y la pantalla de arranque son del
  mismo color.

## Alternativas

| Enfoque | Qué da | Por qué no / por qué sí |
|---|---|---|
| Apps en React Native (ADR-0010) | Apps de tienda; caja sin conexión posible | Otro código y otra publicación; el usuario eligió la web instalable. |
| `vite-plugin-pwa` con Workbox | Manifiesto y caché generados | Exige descargar paquetes; guarda el código y tiende a cachear de más. |
| **Manifiesto y service worker a mano** | Instalable, aviso sin conexión, nada guardado | **Elegido**: lo mínimo que cumple, sin dependencias. |
| Solo manifiesto, sin service worker | Instalable en Chrome | Sin internet quedaría la página de error del navegador. |

## Consecuencias

**No cumple el motivo de la ADR-0012.** La web instalable no vende sin
internet: la caja sigue exigiendo conexión (CU-15 E6). La ADR-0012 sigue
vigente como diseño y sigue **sin construir**. Si algún día se construye,
tendrá que decidir dónde vive el almacén local, y eso tocará esta decisión,
cuyo service worker hoy no guarda nada.

**Cada apertura pide iniciar sesión.** La sesión vive en `sessionStorage` y
muere al cerrar la ventana (ADR-0037). Si la ventana sigue abierta con
sesión, `/app` lleva al inicio del rol. Recuperar la sesión desde la cookie
no entra en esta entrega.

**Una app que quedó abierta en segundo plano conserva la sesión.** «Cada
apertura pide entrar» no la protege. El manual pide usar «Salir» y el
bloqueo del aparato.

**Las fotos de productos pueden quedar en la caché del navegador**, igual que
en la web normal: salen con `Cache-Control: private, max-age` de 7 días
(`ImagenControlador`, ADR-0017). Son las mismas del catálogo. El service
worker no agrega nada a eso.

**El celular necesita HTTPS y un servidor publicado.** Hoy solo se instala en
el computador donde corre SGIP, porque `127.0.0.1` cuenta como origen seguro.
En el celular se podrá cuando SGIP esté publicado en internet con HTTPS (ver
«Antes de publicar en internet» en el manual técnico).

**En iPhone no hay botón.** Safari no avisa que se puede instalar; se instala
con «Compartir → Agregar a inicio». El manual de usuario lo explica.

**El service worker queda registrado por origen.** El navegador lo guarda
para `http://127.0.0.1:5173` (o la dirección que sea), no para SGIP. Si
después otro proyecto usa esa misma dirección y su servidor está apagado, se
vería el aviso de SGIP. El service worker no guarda nada, así que basta con
quitarlo desde las herramientas del navegador: F12 → **Application** →
**Service workers** → **Unregister**. De paso: la app instalada queda atada a
su dirección exacta, y la muestra usa el puerto 5173 solo si está libre (si
no, uno al azar); en otra dirección la app instalada mostraría el aviso
aunque la muestra esté encendida.

**Los e2e bloquean los service workers por omisión.** `playwright.config.js`
lleva `serviceWorkers: 'block'` para que los specs con `page.route` no
cambien de resultado. Solo `15-instalable.spec.js` los permite.

**Lo que no entra.** Tiendas de apps, notificaciones al celular y trabajar sin
internet. Tampoco dos cosas que traía el plan anterior y que quedan como
trabajo futuro posible, no como pendiente de esta entrega:

- **El reparto por canal.** La tabla del README raíz y el antiguo
  `movil/README.md` dejaban al super administrador y al administrador sin
  acceso desde el teléfono (pantallas densas). La web instalable es la misma
  web: cada rol entra igual desde el computador y desde el celular.
- **Leer códigos de barras o QR con la cámara.** Lo prometían el antiguo
  `movil/README.md` y el mockup P-10 «Lectura de código de barras»
  (`docs/mockups/README.txt`, línea 52). La web instalable no lee códigos con la cámara.

## Nota posterior: el logo de SGIP (2026-12-23)

El ícono ya no es el sello de tres barras del menú: SGIP tiene logo propio,
la «S» con toldo ([diseño](../superpowers/specs/2026-12-22-logo-sgip-design.md)).
`web/public/icono.svg` es esa «S» en claro sobre el cuadrado morado de marca
y de él salen los PNG de la app; `favicon.png` sale de `web/public/favicon.svg`.
`web/scripts/generar-iconos.mjs` usa el Chrome del sistema. El sello
`.marca-sello` y su token `--sello-fondo` ya no existen: la marca de la
interfaz es la pieza `MarcaSgip` y el aviso sin conexión de `sw.js` lleva una
copia en línea de `web/public/marca/sgip-s.svg`. La decisión no cambia.
