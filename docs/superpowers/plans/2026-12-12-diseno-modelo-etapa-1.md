# Diseño según el modelo — Etapa 1: piezas compartidas. Plan de implementación

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** que el armazón (barra lateral y barra superior) y las piezas comunes de SGIP se vean como el modelo de Figma, con datos reales.

**Architecture:**
- Hay un componente `Icono` de SVG propios, y un mapa de sección a ícono en `secciones.js`.
- Un hook `useEmpresaActual` pide `GET /api/v1/empresa` una vez por sesión. Lo comparten la tarjeta del negocio y la insignia del plan.
- `ContadorPrueba` se reestiliza como insignia; no se crea otro contador.
- El buscador y el botón «Nuevo» de la barra superior solo navegan a rutas que ya existen.

**Tech Stack:** React 18 + react-router 7 (JS), Vitest + Testing Library, CSS con tokens; backend Spring Boot 4 (Java 25) solo para el campo `plan`.

**Spec:** `docs/superpowers/specs/2026-12-12-diseno-segun-modelo-design.md`. Las reglas R1 a R12 de su «Revisión 2» mandan sobre el resto del texto.

## Global Constraints

- **Colores:** solo desde `web/src/estilos/tokens.css`. Un tono nuevo se agrega allí con nombre. Ninguna hoja CSS fuera de `tokens.css` lleva hex ni `rgb(`.
- **Sin dependencias npm ni Maven nuevas.**
- **Íconos:** `viewBox="0 0 24 24"`, `fill="none"`, `stroke="currentColor"`, `stroke-width="1.8"`, `stroke-linecap="round"`, `stroke-linejoin="round"`. Un ícono decorativo lleva `aria-hidden="true"` y `focusable="false"`.
- **Accesibilidad:** un botón de solo ícono lleva `aria-label` y mide al menos 44 px (`toque.prueba.js`). El nombre accesible de «Salir» sigue siendo «Salir».
- **Reglas de estilo:** se respetan las de `web/src/estilos/*.prueba.js` (`capas`, `pantallas`, `selectores`, `foco`, `toque`, `ficha`, `secciones`, `tipografia`, `tokens`). Toda hoja CSS nueva entra en la lista de `pantallas.prueba.js`.
- **Pruebas:** TDD (rojo, verde, refactor). Las pruebas que cambian por un texto o un rol se actualizan, nunca se borran.
- **Referencia visual:** `.superpowers/referencia/modelo/src/index.css` (clases `.sidebar`, `.workspace-brand`, `.nav-group`, `.profile`, `.topbar`, `.account-badge`, `.top-search`, `.quick-add`, `.stat-card`, `.stat-icon`, `.product-thumb`, `.status`, `.panel`) y su `App.tsx` (líneas 786-1001). Se traduce y no se copia: es TypeScript y Tailwind.
- **Comandos.**
  - Front, desde `C:/dev/SGIP-diseno/web`. Antes, crear el enlace con `cmd //c "mklink /J node_modules C:\\dev\\SGIP\\web\\node_modules"`; al terminar, quitarlo con `cmd //c "rmdir node_modules"`, nunca con `rm -rf`. Luego `npx vitest run` y `npx eslint src e2e`.
  - Backend, desde `C:/dev/SGIP-diseno/backend`: `./mvnw -q test -DexcludedGroups=conBase`.
- **Archivos de git:** nunca se agregan `docs/informe/*`, `SGIP_*.docx|pdf`, `docs/mockups/svg/Logo-*` ni `.superpowers/`. Siempre `git add` con rutas explícitas.

## Review Focus

1. **Empresa ACTIVA sin plan conocido** (`plan` null). La insignia dice «Plan contratado» sin nombre y no muestra «Plan null».
2. **`/empresa` o el logo fallan, o tardan.** La barra lateral muestra las iniciales y el resto de la pantalla funciona. No hay pedidos repetidos en cada cambio de ruta.
3. **Buscar estando ya en `/catalogo`.** El campo del catálogo toma el texto nuevo. Un texto en blanco no navega. Un texto de más de 100 caracteres se corta.
4. **El menú «Nuevo» con teclado.** Abre con Enter o Espacio, se recorre con las flechas, se cierra con Esc y el foco vuelve al botón. El vendedor no ve «Nuevo producto» ni «Nuevo cliente».
6. **Modo oscuro sin destello y con contraste.** Al recargar con el tema oscuro guardado no se ve un instante claro; ningún texto pierde contraste; el recibo impreso sale en claro.
5. **Celular (390 px).** El cajón del menú, la barra superior sin desbordes (el buscador se reduce a un botón de ícono de 44 px que lo despliega) y la insignia corta.

---

### Task 1: Tonos, `Icono` y la guarda de colores

**Files:**
- Modify: `web/src/estilos/tokens.css`, `web/src/estilos/tokens.prueba.js`
- Create: `web/src/componentes/comun/Icono.jsx`, `web/src/componentes/comun/Icono.prueba.jsx`, `web/src/estilos/colores.prueba.js`

**Interfaces:**
- Produces:
  - `Icono({ nombre, tamano = 20, className })`, que devuelve un `<svg>`.
  - `export const NOMBRES_ICONO` (array de strings). Un nombre que no está en la lista lanza `Error('Icono desconocido: <nombre>')`.
  - Tokens `--tono-{morado|verde|naranja|azul}-fondo` y `--tono-{…}-trazo`.

- [ ] **Step 1: Pruebas rojas.**
  - `Icono.prueba.jsx`:
    - (a) cada nombre de `NOMBRES_ICONO` dibuja un `svg` con `viewBox="0 0 24 24"`, `stroke-width="1.8"`, `aria-hidden="true"` y al menos un `path`, `circle`, `rect` o `polyline`;
    - (b) `tamano={17}` pone `width` y `height` en 17;
    - (c) `nombre="nada"` lanza «Icono desconocido: nada»;
    - (d) `NOMBRES_ICONO` contiene `grid`, `box`, `catalog`, `users`, `invoice`, `search`, `trend`, `truck`, `swap`, `settings`, `shield`, `plus`, `arrow`, `menu`, `close`, `logout`, `download`, `check`, `more`, `cart`, `cash`, `return`, `clock`, `chart`, `upload`, `tag`, `percent`, `card`, `building` y `user`. No contiene `bell`.
  - `tokens.prueba.js`: cada `--tono-X-trazo` sobre `--tono-X-fondo` tiene contraste ≥ 3:1.
  - `colores.prueba.js`: ninguna hoja de `web/src/**/*.css` salvo `tokens.css` contiene `#` seguido de 3, 4, 6 u 8 dígitos hex ni `rgb(`/`rgba(`.
- [ ] **Step 2:** `npx vitest run src/componentes/comun/Icono.prueba.jsx src/estilos/tokens.prueba.js src/estilos/colores.prueba.js` falla. Si la guarda de colores ya encuentra hex fuera de tokens, esos valores se mueven a tokens con nombre en este mismo paso.
- [ ] **Step 3: Implementar.**
  - Íconos: trazos del modelo (`App.tsx` 186-438) para los que existen ahí; para el resto, trazos propios con el mismo estilo.
  - Tonos: morado de `--acento`, más verde, naranja y azul del estilo de `.stat-icon` del modelo. Ajustar el trazo hasta llegar a 3:1.
- [ ] **Step 4:** pruebas en verde; `npx vitest run` completo en verde.
- [ ] **Step 5:** commit `feat: íconos propios, tonos de ficha y guarda de colores fuera de tokens`.

### Task 2: `plan` en la respuesta de la empresa (R1)

**Files:**
- Modify: `backend/.../EmpresaResumen.java` y su armado (servicio o repositorio que lo construye), las pruebas que ya cubren `GET /api/v1/empresa`, y `docs/` de la API (`api.md`).

**Interfaces:**
- Produces: `GET /api/v1/empresa` agrega `"plan": "<nombre del plan>" | null`. El valor sale del mismo lugar que `EmpresaEnPlataforma.plan`.

- [ ] **Step 1:** prueba roja: la empresa de prueba con plan conocido responde con ese `plan`, y una sin plan responde `null`. Va en la prueba del controlador que ya existe para `/empresa`; si esa prueba usa la base, va con `@Tag("conBase")` como sus vecinas.
- [ ] **Step 2:** `./mvnw -q test -DexcludedGroups=conBase` falla por la razón correcta. Si la prueba es `conBase`, lo verifica la CI.
- [ ] **Step 3:** se agrega el campo al record y a la consulta. No cambia ninguna escritura.
- [ ] **Step 4:** suite del backend en verde y SQL revisable por `database/verificar_sql_del_backend.py`, es decir, sin `\n` literales en strings de SQL.
- [ ] **Step 5:** se documenta en `api.md`. Commit `feat: la empresa informa su plan contratado (solo lectura)`.

### Task 3: Barra lateral con íconos, tarjeta del negocio y pie de perfil

**Files:**
- Modify: `web/src/secciones.js` (+ `secciones.prueba.js`), `web/src/componentes/MenuLateral.jsx` (+ pruebas), `web/src/estilos/armazon.css`, y `web/src/servicios/api.js` si hace falta.
- Create: `web/src/hooks/useEmpresaActual.js` (+ prueba), `web/src/componentes/TarjetaNegocio.jsx` (+ prueba).

**Interfaces:**
- Consumes: `Icono`, `NOMBRES_ICONO` (Task 1); `api.empresa()`; `obtenerLogo(logoUrl)` de `servicios/logo.js`.
- Produces:
  - Cada sección de `secciones` tiene `icono` (un nombre de `NOMBRES_ICONO`).
  - `useEmpresaActual()` devuelve `{ empresa, cargando, error }`. Pide `/empresa` una vez por usuario de sesión: la caché vive en el módulo con la clave `usuarioId` y se borra al salir. No pide nada para SUPER_ADMIN.

- [ ] **Step 1: Pruebas rojas.**
  - Toda sección tiene un `icono` válido.
  - `MenuLateral` dibuja un `svg` `aria-hidden` dentro de cada enlace.
  - `TarjetaNegocio`:
    - muestra «NEGOCIO ACTUAL» y el nombre;
    - con logo dibuja un `<img alt="">`;
    - sin logo, o si falla el logo o `/empresa`, muestra las iniciales (dos letras en mayúscula);
    - para SUPER_ADMIN no se dibuja.
  - `useEmpresaActual` llama a `api.empresa` una sola vez aunque se monte dos veces o cambie la ruta.
  - El pie muestra el avatar, el nombre y el rol, y un botón con nombre accesible «Salir».
- [ ] **Step 2:** las pruebas fallan.
- [ ] **Step 3: Implementar.**
  - Íconos por sección (decisión del implementador, coherente con el modelo): Caja `cart`, Domicilios `truck`, Devoluciones `return`, Cotizaciones `invoice`, Encargos `clock`, Turnos `cash`, Panel `grid`, Informes `chart`, Catálogo `catalog`, Clientes `users`, Importar `upload`, Proveedores `building`, Compras `box`, Inventario `swap`, Reglas `percent`, Impuestos `tag`, Medios de pago `card`, Usuarios `user`, Mi empresa `settings`, y para las de plataforma `grid` y `shield`.
  - Estilos de `.sidebar`, `.nav-group`, `.workspace-brand` y `.profile` del modelo, con tokens.
- [ ] **Step 4:** suite completa en verde y eslint limpio.
- [ ] **Step 5:** commit `feat: barra lateral con íconos, negocio actual y pie de perfil`.

### Task 4: Barra superior con insignia del plan y buscador de productos

**Files:**
- Modify: `web/src/componentes/ContadorPrueba.jsx` (+ prueba), `web/src/componentes/Armazon.jsx` (+ pruebas), `web/src/estilos/armazon.css`, `web/src/estilos/contador-prueba.css`, `web/src/paginas/Catalogo.jsx` (+ prueba).
- Create: `web/src/componentes/BuscadorGlobal.jsx` (+ prueba).

**Interfaces:**
- Consumes: `useEmpresaActual` (Task 3), `Icono`.
- Produces: `/catalogo?busqueda=<texto>` llena el campo de búsqueda del catálogo, al abrirlo y cuando cambia el parámetro.

- [ ] **Step 1: Pruebas rojas.**
  - **Insignia** (R2):
    - con prueba vigente muestra «PRUEBA GRATUITA» y el texto de `textoDePrueba`;
    - con empresa ACTIVA y `plan: 'Crece'` muestra «PLAN CONTRATADO» y «Plan Crece»;
    - con `plan: null` muestra «Plan contratado» sin «null»;
    - se conservan las pruebas de `ContadorPrueba` que ya existen: modo consulta y `aria-live`.
  - **`BuscadorGlobal`** (`role="search"`, campo con etiqueta «Buscar productos»):
    - Enter con «  taladro » navega a `/catalogo?busqueda=taladro`;
    - en blanco no navega;
    - 150 caracteres se cortan a 100;
    - no se dibuja para SUPER_ADMIN.
  - **Catálogo:**
    - abierto en `?busqueda=tornillo`, el campo vale «tornillo» y la consulta sale con `busqueda=tornillo`;
    - si el parámetro cambia sin desmontar, el campo se actualiza.
- [ ] **Step 2:** las pruebas fallan.
- [ ] **Step 3: Implementar.**
  - Clases `.account-badge`, `.top-search` y `.topbar` del modelo, con tokens. La ruta «Espacio de trabajo / X» solo cambia de estilo.
  - En celular, el buscador es un botón de ícono de 44 px con `aria-label="Buscar productos"` que despliega el campo.
  - Se respetan `capas.prueba.js` y `pantallas.prueba.js`. Si cambia el selector `.contador-prueba`, se ajustan esas pruebas en el mismo commit, explicándolo.
- [ ] **Step 4:** suite completa en verde y eslint limpio.
- [ ] **Step 5:** commit `feat: barra superior con plan o prueba y buscador de productos`.

### Task 5: Botón «Nuevo» (R8)

**Files:**
- Create: `web/src/componentes/MenuNuevo.jsx` (+ prueba).
- Modify: `Armazon.jsx`, `armazon.css`, `web/src/paginas/Catalogo.jsx`, `web/src/paginas/clientes/Clientes.jsx` (o donde viva) y sus pruebas.

**Interfaces:**
- Consumes: `Icono`.
- Produces: `/catalogo?nuevo=1` y `/clientes?nuevo=1` abren el diálogo de crear y quitan `nuevo` de la dirección con `replace`.

- [ ] **Step 1: Pruebas rojas.**
  - **Administrador:** el botón «Nuevo» abre un menú (`aria-haspopup="menu"`, `aria-expanded`) con cuatro opciones: «Nueva venta» → `/caja`, «Nueva cotización» → `/cotizaciones/nueva`, «Nuevo producto» → `/catalogo?nuevo=1` y «Nuevo cliente» → `/clientes?nuevo=1`.
  - **Vendedor:** solo «Nueva venta» y «Nueva cotización».
  - **CLIENTE y SUPER_ADMIN:** no hay botón.
  - **Teclado:** Esc cierra y el foco vuelve al botón; las flechas mueven el foco entre las opciones.
  - **Diálogos:** el catálogo con `?nuevo=1` abre «Nuevo producto» y deja la dirección sin `nuevo`. Lo mismo para clientes.
- [ ] **Step 2:** las pruebas fallan.
- [ ] **Step 3:** se implementa con el estilo `.quick-add` del modelo. En celular queda solo el ícono `plus`, con `aria-label="Nuevo"` y 44 px.
- [ ] **Step 4:** suite completa en verde y eslint limpio.
- [ ] **Step 5:** commit `feat: botón Nuevo con las acciones reales de cada rol`.

### Task 6: Tarjetas de cifras, miniatura de producto y píldoras de estado

**Files:**
- Modify: `web/src/componentes/comun/ResumenCifras.jsx`, `InsigniaEstado.jsx`, `EstadoVacio.jsx`, sus pruebas y `web/src/estilos/comun.css`.
- Create: `web/src/componentes/comun/MiniaturaProducto.jsx` (+ prueba).
- Modify too: las pantallas que ya usan `ResumenCifras`, para pasarles el ícono.

**Interfaces:**
- Consumes: `Icono`, los tonos (Task 1).
- Produces:
  - `ResumenCifras`: cada cifra acepta `icono` (nombre) y `tonoIcono` (`morado|verde|naranja|azul`). `tono` sigue siendo el color del valor.
  - `MiniaturaProducto({ nombre, imagenUrl, semilla, tamano = 'md' })`.
  - `InsigniaEstado` con un punto delante del texto.

- [ ] **Step 1: Pruebas rojas.**
  - `ResumenCifras` con `icono="box"` dibuja la ficha `svg` dentro de un contenedor con la clase del tono. Sin `icono`, no hay ficha.
  - `MiniaturaProducto`:
    - con `imagenUrl` dibuja `<img alt="">`;
    - sin ella, una ficha con el ícono `box` y un tono que depende solo de `semilla`: la misma semilla da siempre el mismo tono;
    - si la imagen falla al cargar, cae a la ficha.
  - `InsigniaEstado` conserva su texto y su rol y agrega un punto `aria-hidden`.
- [ ] **Step 2:** las pruebas fallan.
- [ ] **Step 3: Implementar.**
  - Medidas de `.stat-card`, `.stat-icon`, `.product-thumb`, `.status` y `.panel` del modelo.
  - Tarjetas con radio `--radio-panel`.
  - Encabezados de tabla en gris pequeño.
  - `EstadoVacio` con un ícono grande en una ficha suave, como `.cart-empty` del modelo.
  - Las pantallas que usan `ResumenCifras` reciben sus íconos.
- [ ] **Step 4:** suite completa en verde y eslint limpio.
- [ ] **Step 5:** commit `feat: tarjetas de cifras con ícono, miniatura de producto y píldoras con punto`.

### Task 7: Modo oscuro (R13)

**Files:**
- Modify: `web/src/estilos/tokens.css`, `web/src/estilos/tokens.prueba.js`, `web/src/main.jsx` (o `web/index.html`), `Armazon.jsx`, `armazon.css`, y las hojas que necesiten `@media print`.
- Create: `web/src/servicios/tema.js` (+ prueba), `web/src/componentes/BotonTema.jsx` (+ prueba).

**Interfaces:**
- Consumes: `Icono`. Agrega `sun` y `moon` a `NOMBRES_ICONO`, con prueba.
- Produces:
  - `temaInicial()`: devuelve `'claro'` o `'oscuro'` según `localStorage['sgip.tema']` y, si no hay nada guardado, según `matchMedia('(prefers-color-scheme: dark)')`.
  - `aplicarTema(tema)`: pone `data-tema` y `color-scheme` en `document.documentElement`.
  - `guardarTema(tema)`.

- [ ] **Step 1: Pruebas rojas.**
  - **`tema.js`:**
    - sin nada guardado y con el sistema oscuro, `temaInicial()` da `'oscuro'`;
    - con `'claro'` guardado manda lo guardado;
    - un valor guardado inválido se ignora;
    - `aplicarTema('oscuro')` pone `data-tema="oscuro"` y el `color-scheme` oscuro.
  - **`BotonTema`:**
    - en claro, su nombre es «Activar modo oscuro»;
    - al pulsarlo cambia el tema, lo guarda y su nombre pasa a «Activar modo claro».
  - **`tokens.prueba.js`:**
    - existe el bloque `:root[data-tema="oscuro"]` y define los mismos tokens de color que `:root`;
    - la lista de pares de contraste se cumple también con los valores oscuros;
    - `--acento` en claro sigue siendo exactamente `#6C54DF`. En oscuro el acento puede aclararse para cumplir el contraste.
  - **Impresión:** una prueba de estilo comprueba que existe `@media print` con los tokens claros, o que se fuerza el tema claro, para el recibo.
- [ ] **Step 2:** las pruebas fallan.
- [ ] **Step 3: Implementar.**
  - **Paleta oscura** con la identidad del modelo:
    - lienzo casi negro con matiz morado (por ejemplo `#14121C`) y tarjetas un escalón más claras;
    - texto claro y bordes sutiles;
    - acento morado aclarado;
    - tonos de ficha con fondo oscuro y trazo claro.
  - **Sin destello:** el tema se aplica en `main.jsx` antes de `createRoot().render`, o con un script en línea en `index.html` si hace falta para no destellar.
  - **Botón:** `BotonTema` va en la barra superior, junto al buscador.
- [ ] **Step 4:** suite completa en verde y eslint limpio.
- [ ] **Step 5:** commit `feat: modo oscuro que sigue al sistema y se puede cambiar`.

### Task 8: Verificación visual y e2e (orquestador)

- [ ] **Step 1:** con la muestra o el paquete, se toman capturas a 1440 y 390 px, en claro y en oscuro, de panel, caja, catálogo y clientes, como administrador y como vendedor. Se comparan con el modelo con `impeccable` en modo *Operate*. Se corrige lo que se aleje.
- [ ] **Step 2:** e2e completo (`verificar_paquete`). Los selectores de e2e que cambien por texto o rol se actualizan, sin borrar pruebas.
- [ ] **Step 3:** revisión final de la rama, CI en verde y unión con `--no-ff` a develop.

---

## Ajustes tras la revisión de preparación (mandan sobre el texto de cada tarea)

- **A1 (Task 2) De dónde sale el plan.**
  - El plan está en `suscripciones.plan`, con la misma unión que `RepositorioPlataforma.java:91-98` (`LEFT JOIN suscripciones`). Un plan null es normal.
  - Se agrega una consulta de solo lectura `planDe(empresaId)`, en `RepositorioPlataforma` o en el repositorio de empresa, que reúse esa misma lógica de unión.
  - `EmpresaResumen` gana `plan` como último componente:
    - `EmpresaResumen.de(e)` lo deja en null;
    - el nuevo `EmpresaResumen.de(e, plan)` lo llena.
  - Solo `GET /api/v1/empresa` (`ImagenControlador.java:148-151`) pasa el plan. El PUT (`ServicioEmpresa.actualizarDatos`) y el PDF de cotización (`ServicioEmpresa.resumen()`) lo dejan en null.
  - Se actualizan los constructores posicionales en `CotizacionesControladorTest`, `EmpresaControladorTest`, `CotizacionPdfTest` y `ServicioEmpresaResumenTest`.
  - **Pruebas:**
    - una prueba unitaria roja de `EmpresaResumen.de(e, "Crece")` y de `de(e)`, con plan null;
    - un caso nuevo en `EmpresaConBaseTest` (`conBase`, lo verifica la CI) con una empresa con suscripción y otra sin ella.
- **A2 (Task 1) Lo que ya existe y la guarda de colores.**
  - Si los tonos `--tono-*` ya existen, se conservan y solo se completa lo que falte.
  - `colores.prueba.js` es una guarda contra regresiones: puede pasar en verde desde el inicio, y eso se dice en el informe.
  - **Archivos:** se enumeran con `fs`, recorriendo `web/src`, y se excluye `tokens.css` por nombre.
  - **Qué revisa:** se quitan los comentarios `/* */` y se busca `#[0-9a-fA-F]{3,8}\b` que no venga después de `&` ni de `url(`, y `\brgba?\(`.
- **A3 (Task 3) Caché de la empresa.**
  - Vive en `web/src/servicios/empresaActual.js`, con `obtenerEmpresaActual(usuarioId)` (una promesa compartida por usuario) y `vaciarEmpresaActual()`.
  - `borrarSesion()` (`sesion.js:48-54`) llama a `vaciarEmpresaActual()`, igual que ya llama a `vaciarLogo()`.
  - `useEmpresaActual` usa ese servicio.
  - `obtenerLogo` nunca rechaza: si devuelve null, se muestran las iniciales.
  - Si «Salir» queda solo con ícono, lleva `aria-label="Salir"` explícito.
  - Las pruebas de `MenuLateral` y `Armazon` simulan `api.empresa`.
  - Íconos de plataforma: «Empresas» `building` y «Tributario» `tag`.
- **A4 (Task 4) Insignia, buscador y catálogo.**
  - **Insignia:**
    - Conserva la clase `.contador-prueba` en su raíz, así siguen valiendo `capas.prueba.js:81`, `ContadorPrueba.prueba.jsx:29` y `pantallas.prueba.js`.
    - El estado (prueba o ACTIVA) sigue saliendo de `apiPrueba.estado()`, como hoy. El nombre del plan sale de `useEmpresaActual`.
    - Hoy ACTIVA no dibuja nada; ahora dibuja «PLAN CONTRATADO».
    - Las pruebas simulan las dos fuentes de forma coherente.
    - En celular, la regla `order: 3; flex-basis: 100%` de `contador-prueba.css` se reemplaza por la versión corta de la insignia: solo «Prueba · N días» o «Plan X». Se mantiene la regla `margin-left: 0` que exige `capas.prueba.js`.
  - **Catálogo:**
    - Recorta el valor de `?busqueda=` y lo limita a 100 caracteres.
    - Al cambiar el parámetro pone el estado `busqueda` en ese valor y deja correr la espera de 300 ms que ya existe.
    - El parámetro queda en la dirección, para que se pueda compartir.
    - Escribir en el campo del catálogo no cambia la dirección.
- **A5 (Task 5) Diálogos y permisos.**
  - **Cómo se abren:** el catálogo hace `setCreando(true)` y clientes hace `setFormulario({ cliente: null })`. En los dos se quita solo `nuevo`, con `replace`, y se conservan los demás parámetros.
  - **Opciones del menú:** tienen `role="menuitem"`, así que no chocan con los botones de la pantalla en las pruebas por rol.
  - **Quién ve cada opción** (corrige R8):
    - «Nuevo cliente» la ve quien hoy ve el botón «Nuevo cliente» en `clientes/Clientes.jsx`, con la misma condición de rol;
    - «Nuevo producto» es solo para el administrador. Recuerda: los productos se crean solo en el catálogo y solo el administrador.
- **A6 (Task 6) Pantallas y hojas.**
  - **`ResumenCifras`:** el implementador lista con grep las pantallas que lo usan y elige un ícono coherente por cifra. La lista va en el informe.
  - **Hojas CSS:** antes de crear una hoja, lee `pantallas.prueba.js` para saber si `comun.css` y `armazon.css` se tratan aparte. Las piezas compartidas van en `comun.css`.
