# Logo de la empresa en los documentos (RF-64) — plan de implementación

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** el recibo de la caja, el recibo PDF y la cotización PDF llevan el logo de la empresa en su primera página;
sin logo, salen idénticos a hoy.

**Architecture:** el servidor lee y prepara el logo una vez por documento (`LogoDeEmpresa`) y se lo pasa como
parámetro a los generadores de PDF, que siguen sin leer disco ni sesión. El front lo pide con la sesión, lo guarda
en una caché en memoria que se vacía al cerrar sesión, y lo pinta en el recibo; la impresión espera a las imágenes
con un tope.

**Tech Stack:** Java 25, Spring Boot 4, PDFBox 3; React 18, Vitest; Playwright (solo Chrome).

**Spec:** `docs/superpowers/specs/2026-12-11-logo-en-documentos-design.md` (revisión 2). Léelo entero: este plan
no repite sus reglas.

## Global Constraints

- Rama `feat/rf64-logo-documentos`, worktree `C:/dev/SGIP-logo`. Un solo agente escribe a la vez.
- TDD: rojo (ver fallar por la razón correcta) → verde → refactor. Commits `test:` / `feat:` / `refactor:` / `docs:`.
- `git add` con rutas explícitas. Nunca `docs/informe/*`, `SGIP_*.docx|pdf`, `docs/mockups/svg/Logo-*`. Nunca
  `--no-verify` ni `push --force`. No tocar `main`.
- Cajas del logo: recibo **50 mm × 20 mm** centrado; cotización **60 mm × 22 mm** a la izquierda. Regla «contain»
  (escala arriba o abajo, conserva proporción).
- Topes de `LogoDeEmpresa`: **2 MB** y **2000 px** por lado. Tope de espera de la impresión: **2 s**.
- Nombre comercial con logo en la cotización: **12 pt** negrita, **4 pt** bajo el logo.
- Nada de bases de datos ni puertos del usuario: las pruebas con base usan la base de pruebas del proyecto (la de
  CI / `*ConBaseTest`), nunca la 3306 del usuario ni `C:/dev/SGIP-muestra`.
- Las pruebas con base llevan `@Tag("conBase")` como `EmpresaConBaseTest`: corren en el CI (MySQL del job). En
  local, sin base, no corren; su verde se confirma en el CI de la rama antes de unir.
- Comentarios solo para el *por qué*, en español, como el resto del código.
- Colores de la interfaz solo desde `web/src/estilos/tokens.css` (el blanco del fondo del logo es papel, no tema:
  usar el token de superficie del recibo si existe; si no, `#fff` comentado).

## Review Focus

1. **Recibo PDF largo que pasa a una segunda página con logo:** el logo solo en la primera y el alto total sin
   cortar la última línea → prueba en Task 2.
2. **Logo antiguo guardado en JPEG** (anterior a la normalización PNG): se dibuja igual → prueba en Task 1.
3. **Cerrar sesión con la precarga en vuelo y entrar con otra empresa en la misma pestaña:** nunca el logo anterior
   → prueba en Task 3.
4. **Doble clic en «Imprimir» mientras espera la imagen:** un solo `window.print()` → prueba en Task 3.
5. **Cotización larga con logo:** la primera fila de la tabla empieza debajo del bloque más alto del encabezado y
   todas las filas aparecen → prueba en Task 2.

---

### Task 1: `CajaDeLogo` y `LogoDeEmpresa` (backend)

**Files:**
- Create: `backend/src/main/java/co/com/bspstore/sgip/logica/CajaDeLogo.java`
- Create: `backend/src/main/java/co/com/bspstore/sgip/logica/LogoDeEmpresa.java`
- Test: `backend/src/test/java/co/com/bspstore/sgip/logica/CajaDeLogoTest.java`, `LogoDeEmpresaTest.java`

**Interfaces:**
- Produces: `record CajaDeLogo(float ancho, float alto)` con `static CajaDeLogo encajar(int anchoPx, int altoPx,
  float anchoMax, float altoMax)` (puntos) y `static float mm(float milimetros)`.
- Produces: `@Component LogoDeEmpresa` con `Optional<BufferedImage> deLaEmpresaActual()` y, para probar sin sesión,
  `Optional<BufferedImage> de(Integer empresaId, String logoRuta)`. La imagen devuelta es `TYPE_INT_RGB`.

- [ ] **Step 1: pruebas rojas de `CajaDeLogo.encajar`** — casos del spec §5: 400×400, 400×40, 40×400, 40×20 contra
  la caja del recibo (`mm(50)`, `mm(20)`): `ancho <= anchoMax + 0.01`, `alto <= altoMax + 0.01`, toca uno de los
  dos lados (diferencia < 0.01), y `ancho/alto` igual a `anchoPx/altoPx` con tolerancia 0.01. Un lado en 0 →
  `IllegalArgumentException`.
- [ ] **Step 2: pruebas rojas de `LogoDeEmpresa.de`** con un `AlmacenArchivos` sobre `@TempDir`: ruta nula → vacío;
  archivo ausente → vacío; PNG truncado → vacío; archivo de 2 MB + 1 byte → vacío sin decodificar; PNG de 3000×100
  → vacío; JPEG válido → presente; PNG ARGB con un píxel transparente → presente, `TYPE_INT_RGB`, ese píxel blanco
  (`0xFFFFFF`). Con un appender de prueba de Logback: el `WARN` contiene el `empresaId` y no contiene la ruta.
- [ ] **Step 3: correr y ver fallar** — `cd backend && ./mvnw -q test -Dtest='CajaDeLogoTest,LogoDeEmpresaTest'`
  → error de compilación / fallos por clases inexistentes.
- [ ] **Step 4: implementar.** `encajar`: factor `min(anchoMax/anchoPx, altoMax/altoPx)`. `de`: tamaño con
  `AlmacenArchivos.leer`; dimensiones con `ImageIO.getImageReaders(...)` + `reader.getWidth(0)/getHeight(0)` antes de
  `reader.read(0)`; aplanar dibujando sobre un `TYPE_INT_RGB` rellenado de blanco. Atrapar `IOException` y
  `RuntimeException`; `log.warn("Logo de la empresa {} no utilizable ({})", empresaId, e.getClass().getSimpleName())`.
  `deLaEmpresaActual()` lee la empresa de la sesión con el mismo camino que `ServicioImagenes.empresaActual()`.
- [ ] **Step 5: verde** — el mismo comando pasa; luego `./mvnw -q test -DexcludedGroups=conBase` completo sin fallos.
- [ ] **Step 6: commit** — `git add` de los cuatro archivos; `feat: logo de la empresa listo para los PDF (RF-64)`.

### Task 2: el logo en `ReciboPdf` y `CotizacionPdf`, y los controladores

**Files:**
- Modify: `backend/src/main/java/co/com/bspstore/sgip/logica/ReciboPdf.java`, `CotizacionPdf.java`
- Modify: `backend/src/main/java/co/com/bspstore/sgip/api/VentasControlador.java` (`reciboEnPdf`),
  `CotizacionesControlador.java` (`pdf`)
- Test: `ReciboPdfTest.java`, `CotizacionPdfTest.java` (existentes) y una prueba con base nueva
  `backend/src/test/java/co/com/bspstore/sgip/logica/LogoDeEmpresaConBaseTest.java` (`@Tag("conBase")`)

**Interfaces:**
- Consumes: `CajaDeLogo.encajar`, `CajaDeLogo.mm`, `LogoDeEmpresa.deLaEmpresaActual()` (Task 1).
- Produces: `byte[] ReciboPdf.generar(Recibo recibo, Optional<BufferedImage> logo)` y
  `byte[] CotizacionPdf.generar(CotizacionDetalle cotizacion, EmpresaResumen empresa, Optional<BufferedImage> logo)`
  (mismo tipo de retorno que hoy). Sin sobrecargas viejas.

- [ ] **Step 1: adaptar las pruebas existentes** a la firma nueva con `Optional.empty()` (siguen afirmando lo mismo:
  así queda fijado «sin logo, idéntico a hoy»).
- [ ] **Step 2: pruebas rojas nuevas.** Ayudante de prueba que cuente las imágenes de cada página recorriendo
  `page.getResources().getXObjectNames()` (`isImageXObject`). Recibo con logo de 400×160: página 1 con exactamente
  1 imagen; el texto extraído (`PDFTextStripper`) contiene todo lo que contenía sin logo. Recibo largo (suficientes
  líneas para pasar de `ALTO_MAXIMO`) con logo: página 1 con 1 imagen, las demás con 0, y la última línea del texto
  está presente. Cotización con logo: página 1 con 1 imagen, demás con 0; el nombre comercial sigue en el texto. Una
  cotización larga con logo: todas las líneas presentes y la ordenada de la primera fila (posición del texto del
  primer código, con un `PDFTextStripper` que registre `TextPosition`) queda por debajo del borde inferior del logo.
- [ ] **Step 3: prueba con base** `LogoDeEmpresaConBaseTest` *(ruling: el aislamiento se prueba donde se decide, en
  `LogoDeEmpresa.deLaEmpresaActual()`, no montando ventas por HTTP)*: dos empresas con `logo_ruta` apuntando a PNG
  de color sólido distinto (rojo para A, azul para B) escritos en un `@TempDir` que se fija como
  `sgip.archivos.raiz` con `@DynamicPropertySource` (nunca la carpeta `archivos` del cwd). Con el contexto de
  empresa fijado a A devuelve la imagen roja; a B, la azul. Para crear las empresas, reutilizar el montaje de
  `datos/CopiaDeEmpresaEnVentaConBaseTest` o `api/EmpresaConBaseTest`. Rojo y verde de esta clase: en el CI.
- [ ] **Step 4: correr y ver fallar** — `./mvnw -q test -Dtest='ReciboPdfTest,CotizacionPdfTest'` (sin la de base).
- [ ] **Step 5: implementar** según el spec §4.2 (pieza de imagen en la `Hoja` del recibo, centrada, antes del
  nombre, separada por `SEPARACION`; encabezado de la cotización con el alto del logo dentro de
  `arriba = Math.max(izquierda, derecha) + 6f`; `LosslessFactory.createFromImage` una vez por documento). Los
  controladores llaman a `LogoDeEmpresa.deLaEmpresaActual()`. Corregir los Javadoc que nombra el spec §6.
- [ ] **Step 6: verde** — el comando del paso 4 y luego `./mvnw -q test -DexcludedGroups=conBase` completo. La
  clase `conBase` se confirma en el CI de la rama (el orquestador lo revisa antes de unir).
- [ ] **Step 7: commit** — `feat: el recibo y la cotización en PDF llevan el logo de la empresa (RF-64)`.

### Task 3: el logo en el recibo de la caja (front)

**Files:**
- Create: `web/src/servicios/logoEnMemoria.js`, `web/src/servicios/logo.js` (+ `*.prueba.js` de cada uno)
- Modify: `web/src/servicios/sesion.js` (`borrarSesion`), `web/src/servicios/api.js` (`subirLogo`),
  `web/src/paginas/caja/ReciboImprimible.jsx`, `web/src/paginas/caja/imprimir.js`, `web/src/paginas/caja/Caja.jsx`,
  `web/src/estilos/caja.css`
- Test: `sesion.prueba.js`, `ReciboImprimible` y `imprimir` (sus pruebas existentes o nuevas `*.prueba.js(x)`),
  `Caja` si ya tiene prueba de los botones

**Interfaces:**
- Produces: `logoEnMemoria.js` → `vaciarLogo(): void` (sube la generación y revoca la URL guardada),
  `estadoDelLogo(): { usuarioId, promesa, url, generacion }` y `guardarLogo({ usuarioId, promesa, url }): void`. `logo.js` →
  `obtenerLogo(logoUrl: string|null): Promise<string|null>`. `imprimir.js` → `imprimirRecibo(): Promise<void>`.
  `ReciboImprimible` → prop nueva `logo` (`string|null`).

- [ ] **Step 1: pruebas rojas de la caché** (`imagenAutenticada` simulada con promesas controladas): dos llamadas
  seguidas → una sola petición y la misma URL; un fallo devuelve `null` y la siguiente llamada vuelve a pedir;
  `vaciarLogo()` con la petición en vuelo → la llamada resuelve `null`, la URL tardía se revoca
  (`URL.revokeObjectURL` espiado) y la caché queda vacía; con otro `usuarioId` en la sesión → pide de nuevo y no
  devuelve la URL anterior; `obtenerLogo(null)` → `null` sin pedir. `borrarSesion()` llama a `vaciarLogo` y
  `api.subirLogo` también, tras éxito.
- [ ] **Step 2: pruebas rojas del recibo y la impresión.** `ReciboImprimible` con `logo="blob:x"` pinta
  `.recibo-logo` con `alt=""` antes del nombre; sin `logo`, `container.querySelector('.recibo-logo')` es `null`.
  `imprimirRecibo` (temporizadores falsos): con una `<img>` sin cargar, llama a `window.print` a los 2 s y no antes;
  con la imagen que dispara `load`, imprime en seguida; dos llamadas seguidas → un solo `print` y la misma promesa;
  si `print` lanza, la promesa se rechaza y no quedan `.recibo-impresion` ni el `style[data-impresion-recibo]`.
  **Todas** las pruebas existentes de `imprimir.prueba.js` pasan a `await imprimirRecibo()`; la de
  `toThrow()` pasa a `rejects`. Sin imágenes pendientes no hay demora más allá del `await`. «En curso» dura hasta
  que `window.print()` retorna o lanza; la promesa se resuelve o rechaza ahí, y una llamada posterior imprime de
  nuevo.
- [ ] **Step 3: correr y ver fallar** — `cd web && npx vitest run src/servicios src/paginas/caja`.
- [ ] **Step 4: implementar** según el spec §4.3. CSS: `.recibo-logo { display: block; width: 50mm; height: 20mm;
  object-fit: contain; margin: 0 auto 2mm; background: <blanco del papel> }`, válido también en `@media print`.
  En `Caja.jsx`, efecto sobre `empresa.datos?.logoUrl` → `obtenerLogo` → estado `logo`; los dos botones llaman
  `imprimirRecibo().catch(...)`; el rechazo guarda un estado local nuevo `falloImpresion` que pinta, en la pantalla
  del recibo, `<Aviso tipo="peligro">No se pudo abrir la impresión. Intenta de nuevo.</Aviso>` (se limpia al volver
  a imprimir y en «Nueva venta»). «Descargar PDF» sigue poniendo `impreso` en `true` antes de imprimir: la nota
  dice cómo guardar como PDF y vale igual si la impresión falla.
- [ ] **Step 5: verde** — `npx vitest run` completo y `npm run lint` limpios.
- [ ] **Step 6: commit** — `feat: el recibo de la caja muestra el logo de la empresa (RF-64)`.

### Task 4: recorrido de navegador y documentación

**Files:**
- Modify: `web/e2e/03-caja.spec.js` (o `02-administrador.spec.js`, donde viva «Mi empresa»), `docs/api.md`,
  `docs/casos-de-uso/CU-29-administrar-los-datos-de-mi-empresa.md`, el manual de usuario si nombra el logo
- Test: la prueba e2e nueva

- [ ] **Step 1: e2e** «el recibo muestra el logo que subió el administrador»: el administrador sube un PNG pequeño
  de prueba en «Mi empresa» (archivo generado en la prueba o guardado en `web/e2e/soporte/`), hace una venta y
  `page.locator('.recibo .recibo-logo')` es visible con `naturalWidth > 0` (`evaluate`). Solo Chrome. Debe correr
  contra la base de e2e del proyecto, nunca contra `C:/dev/SGIP-muestra`. La venta usa los ayudantes de
  `web/e2e/soporte/caja.js` y `api.js`, como `03-caja.spec.js`. *Ruling:* no hay ruta para borrar un logo, así que
  la prueba no lo restaura; el logo de prueba queda en la empresa de e2e y ninguna otra prueba depende de que no lo
  tenga (comprobarlo con `grep recibo-logo web/e2e`). Va al final del archivo para no cambiar lo que ven las
  anteriores.
- [ ] **Step 2: correr** la prueba nueva y el archivo completo donde vive; verde.
- [ ] **Step 3: documentación** según el spec §6 (sin tocar el informe).
- [ ] **Step 4: commit** — `test(e2e): ...` y `docs: el logo ya sale en el recibo y en la cotización (RF-64)`.
