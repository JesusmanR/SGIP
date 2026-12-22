# Web instalable (PWA): diseño

Fecha: 2026-12-22 · Estado: aprobado por el usuario («continua», 2026-12-22)

## 1. Intención

El usuario quiere SGIP en la web, en el celular y en el computador, y que le avisen cuando estén las tres
(2026-12-21). Eligió que la app del celular y la del computador sean **la misma web, instalable**, en vez de
apps aparte en React Native: «sí, web instalable está bien».

Instalada, SGIP se abre desde su propio ícono, en su ventana, sin la barra del navegador. Es el mismo código
y la misma versión que la web: no hay una segunda app que mantener ni que publicar en tiendas.

## 2. Metas, no metas y anti-metas

**Metas**
- Ícono propio de SGIP y ficha de instalación (manifiesto) que Chrome y Edge aceptan en Windows y Android.
- Al abrir la app instalada se va a «Iniciar sesión», nunca a la landing. La sesión vive en `sessionStorage` y
  muere al cerrar la ventana (por seguridad), así que cada apertura pide entrar; si la ventana sigue abierta con
  sesión, `/app` lleva al inicio del rol. Recuperar la sesión desde la cookie no entra en esta entrega.
- Abrir la app sin internet muestra un aviso claro en lugar de la página de error del navegador.
- Con la app abierta, si SGIP deja de responder por falta de conexión, un aviso lo dice mientras dura.
- Botón «Instalar SGIP» en el menú, donde el navegador lo permite; desaparece al instalarla.
- Cada apertura usa la versión más reciente, sin pasos del usuario.

**No metas**
- Tiendas de apps (Google Play, App Store).
- Vender o trabajar sin internet. La caja ya exige conexión (CU-15 E6) y ADR-0012 sigue sin construir;
  esto no lo cambia.
- Notificaciones al celular.

**Anti-metas (sería un fracaso aunque funcione)**
- Que queden datos de un negocio en el aparato: ventas, clientes, precios, productos o respuestas de la API.
  Un celular perdido no debe dar nada. Por eso el service worker no guarda nada de `/api`, ni páginas, ni
  el código de la app: solo el aviso sin conexión.
- Que alguien quede con una versión vieja porque quedó guardada.
- Que el service worker rompa la web normal, la muestra (servidor de Vite) o los e2e.

## 3. Restricciones

- Sin dependencias nuevas ni descargas: nada de `vite-plugin-pwa` ni Workbox. Manifiesto y service worker
  escritos a mano.
- Colores solo de `tokens.css` (acento `#6C54DF`, tinta `#1E1B2E`, y sus pares del tema oscuro).
- Los logos de Black Steel Parts sin seguimiento (`docs/mockups/svg/Logo-*`) no se usan ni se suben.
- Solo Chrome para probar. TDD, `code-reviewer` antes del merge, e2e en local antes del merge.
- La instalación en celular exige HTTPS y un servidor publicado: hoy solo se prueba en este computador
  (`127.0.0.1` cuenta como origen seguro).

## 4. Enfoques considerados

| Enfoque | Qué da | Por qué no / por qué sí |
|---|---|---|
| A. Apps en React Native (ADR-0010) | Apps de tienda, caja sin conexión posible | Otro código y otra publicación; el usuario eligió la web instalable. |
| B. `vite-plugin-pwa` + Workbox | Manifiesto y caché generados | Exige descargar paquetes; guarda el código y tiende a cachear de más. |
| **C. Manifiesto y service worker a mano** | Instalable, aviso sin conexión, nada guardado | **Elegido**: lo mínimo que cumple las metas, sin dependencias. |
| D. Solo manifiesto, sin service worker | Instalable en Chrome | Sin internet quedaría la página de error del navegador. |

## 5. Diseño

**Ícono.** El sello del menú (`.marca-sello`): cuadrado redondeado con fondo acento y tres barras blancas
inclinadas (decisión del orquestador: ya es la marca visible de SGIP y no depende de fuentes). Se dibuja en
un SVG fuente y un script con el Chrome de Playwright (ya instalado) lo pasa a PNG: 192, 512, 512 «maskable»
(con margen seguro), 180 para iPhone y el favicon. Los PNG se suben al repo; el script queda para regenerarlos.

**Manifiesto** (`web/public/manifest.webmanifest`): `name` «SGIP · Inventario y ventas», `short_name`
«SGIP», `id` y `scope` «/», `start_url` «/app», `display` «standalone», `lang` «es-CO», colores de los tokens
y los íconos. `index.html` lo enlaza, con `theme-color` para tema claro y oscuro, el ícono de iPhone y el favicon.

**Ruta `/app`.** Usa `<IrAlInicio />` (que también cierra una sesión sin inicio): sin sesión a «/acceso», con
sesión al inicio de su rol.

**Service worker** (`web/public/sw.js`, alcance «/»):
- Al instalarse guarda solo `/sin-conexion.html`, en una caché con versión; al activarse borra
  las cachés de versiones anteriores y toma el control.
- Solo atiende las navegaciones (abrir o recargar una página) fuera de `/api/`: va a la red y, si la red
  falla, responde el aviso guardado. Una navegación a `/api/` (abrir un PDF o un Excel) y todo lo demás
  (`/assets`, imágenes) pasa directo a la red y no se guarda.
- Es un script clásico en `public/`, sin `import`. Se registra al cargar la app, también en el servidor de
  desarrollo de Vite (la muestra lo usa); si el navegador no lo admite o falla, la web sigue igual.

**Aviso sin conexión** (`/sin-conexion.html`): página autosuficiente (CSS y marca en línea, sin el código de
la app ni archivos externos), con «No se pudo conectar con SGIP. Revisa tu internet y vuelve a intentarlo.» y
un botón «Reintentar». Sirve igual si falla el internet o el servidor está apagado. Respeta el tema claro u
oscuro del aparato; sus colores, y los del manifiesto, son copias de `tokens.css` que una prueba compara.

**Aviso dentro de la app.** Cuando el navegador avisa que no hay red, se confirma con una petición liviana al
mismo origen (sin caché); solo si falla aparece una franja, anunciada a lectores de pantalla: «Sin conexión.
No se puede guardar nada por ahora; repítelo cuando vuelva.» Mientras está visible se vuelve a comprobar y se
va sola al volver. Así no miente en la muestra (127.0.0.1 responde aunque se caiga el wifi). No hay cola: lo
que falló no se reenvía solo.

**Botón «Instalar SGIP».** En el menú lateral, junto a «Salir». El evento `beforeinstallprompt` puede llegar
antes de que exista el menú (en «/acceso»): se captura a nivel de módulo desde `main.jsx`, antes de pintar,
con `preventDefault()`, y se avisa a quien se suscriba. El botón aparece solo si hay evento guardado, abre el
diálogo del navegador, descarta el evento tras usarlo (`prompt()` sirve una vez) y se oculta al instalar
(`appinstalled`) o dentro de la app instalada (`display-mode: standalone`). En iPhone no existe ese aviso: el manual explica «Compartir → Agregar a inicio».

**Servidor de entrega.** Ya sirve los archivos de la raíz de `dist` sin caché larga y conoce `.webmanifest`;
se confirma con pruebas que `sw.js`, el manifiesto y el aviso salen con el tipo correcto y `no-cache`.

**Documentos.** ADR-0040 «La app del celular y del escritorio es la web instalable», que reemplaza la parte de
React Native de ADR-0010. Dice claro que la web instalable **no** cumple el motivo de ADR-0012 (caja sin red):
esa decisión sigue sin construir. Nota posterior en ADR-0010 y en ADR-0012. Se busca «React Native» en todo
`docs/` y el README. Manual de usuario: cómo instalar en Windows,
Android y iPhone. Manual técnico, README y el índice de decisiones al día.

## 6. Pruebas

- Unidad (Vitest): el registro del service worker, el botón de instalar (aparece, instala, se oculta), el aviso
  sin conexión, la ruta `/app`, y las cabeceras del servidor de entrega.
- El service worker es un archivo suelto: su lógica de qué atender va en funciones puras probadas con Vitest.
- e2e en Chrome: el manifiesto carga y es válido, el service worker toma el control, y con la red cortada al
  recargar se ve el aviso sin conexión; `/api` nunca queda en la caché. Los demás specs corren con los service
  workers bloqueados (`serviceWorkers: 'block'` en la config) para no interferir con sus `page.route`; el spec
  nuevo los permite.

## 7. Lo que queda al constructor

Nombres de archivos y componentes, el diseño fino del ícono y de la franja (modo Operate de `impeccable`), y
cómo compartir el código puro entre `sw.js` y sus pruebas.
