# Catálogo por páginas (RF-16) — plan de implementación

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** el catálogo se recorre entero por páginas de 25 con el total visible, con los filtros y reglas por rol de
hoy, y una página responde en p95 < 1 s sobre 10 000 productos.

**Architecture:** ruta nueva `GET /api/v1/productos/lista` que devuelve `PaginaDeProductos`; dos lecturas nuevas
en `ConsultaCatalogo` (página y total) sin tocar `listar`; la pantalla del catálogo pide páginas y usa el componente
común `Paginacion`.

**Tech Stack:** Java 25, Spring Boot 4, MySQL (JdbcClient); React 18, Vitest; Playwright (solo Chrome).

**Spec:** `docs/superpowers/specs/2026-12-11-catalogo-paginado-design.md` (revisión 2). Léelo entero; este plan no
repite sus reglas.

## Global Constraints

- Rama `feat/rf16-catalogo-paginado`, worktree `C:/dev/SGIP-paginas`. Un solo agente escribe a la vez.
- TDD: rojo por la razón correcta → verde → refactor. Commits `test:` / `feat:` / `refactor:` / `docs:` en español.
- `git add` con rutas explícitas. Nunca `docs/informe/*`, `SGIP_*.docx|pdf`, `docs/mockups/svg/Logo-*`. Nunca
  `--no-verify` ni `push --force`. No tocar `main`.
- Tamaño por omisión **25**, máximo **100**; fuera de rango → **400** (`FiltroInvalidoException`), textos «El tamaño
  de página va de 1 a 100.» y «La página no puede ser negativa.».
- Orden de la página: `ORDER BY nombre, producto_id`.
- Backend sin base: `cd backend && ./mvnw -q test -DexcludedGroups=conBase`. Las clases `@Tag("conBase")` solo
  corren en el CI de la rama; en local se compilan (`./mvnw -q test-compile`). Nunca el puerto 3306 ni
  `C:/dev/SGIP-muestra`; no leer `application.yml` ni `.env`.
- Front: el worktree no tiene `web/node_modules`. Para correr, enlace temporal desde `C:/dev/SGIP-paginas/web`:
  `cmd //c "mklink /J node_modules C:\\dev\\SGIP\\web\\node_modules"`, luego `npx vitest run` y `npx eslint src e2e`,
  y al terminar `cmd //c "rmdir node_modules"` (nunca `rm -rf` sobre el enlace). Sin `npm install`.
- Comentarios solo para el *por qué*. Colores solo de `web/src/estilos/tokens.css`.

## Review Focus

1. **Nombres repetidos en el límite de página** (p. ej. 26 productos llamados igual): ninguno se repite ni se pierde
   entre la página 0 y la 1 → prueba con base en Task 1.
2. **Vendedor en la ruta nueva:** nunca recibe costo ni proveedor → prueba de controlador en Task 1.
3. **Escribir rápido en el buscador estando en la página 3:** la petición final es página 0 con el texto final, sin
   una intermedia con página 3 → prueba en Task 2.
4. **Crear un producto estando en la página 2:** vuelve a la 0 y el total sube en 1 → prueba en Task 2.
5. **`?estado=basura` en la URL:** se ignora, sin 400 en pantalla → prueba en Task 2.

---

### Task 1: servidor — `GET /productos/lista`

**Files:**
- Create: `backend/src/main/java/co/com/bspstore/sgip/api/dto/PaginaDeProductos.java`
- Modify: `backend/src/main/java/co/com/bspstore/sgip/datos/ConsultaCatalogo.java`,
  `backend/src/main/java/co/com/bspstore/sgip/logica/ServicioProducto.java`,
  `backend/src/main/java/co/com/bspstore/sgip/api/ProductoControlador.java`
- Create: `backend/src/main/resources/db/migration/V54__indice_del_catalogo_por_nombre.sql` *(ruling del
  orquestador sobre el spec §4.1: se crea siempre — en local no se puede medir y el índice
  `(empresa_id, nombre, producto_id)` sirve exactamente al orden de la página; el comentario explica eso y que la
  prueba de rendimiento del CI lo vigila)*
- Test: `ServicioProductoTest` (los 400 con su texto y el paso de `desde`), una clase MockMvc nueva
  `backend/src/test/java/co/com/bspstore/sgip/api/ProductoListaControladorTest.java` con el patrón de
  `CotizacionesControladorTest` (omisión 0/25, 403, vendedor sin costo), una prueba con base
  `backend/src/test/java/co/com/bspstore/sgip/datos/CatalogoPaginadoConBaseTest.java` y una de rendimiento
  `CatalogoPaginadoRendimientoConBaseTest.java` (ambas `@Tag("conBase")`)

**Interfaces:**
- Produces: `GET /api/v1/productos/lista?busqueda&categoria&proveedor&estado&pagina&tamano` →
  `PaginaDeProductos(List<VistaDeProducto> elementos, int pagina, int tamano, long total)` (JSON
  `{ elementos, pagina, tamano, total }`).

- [ ] **Step 1: pruebas rojas sin base** — `ProductoListaControladorTest` (MockMvc): sin parámetros el servicio
  recibe página 0 y tamaño 25; 403 al vendedor con `proveedor` (también con `tamano=0`: el 403 gana); el vendedor
  recibe en `elementos` la forma sin costo ni proveedor. `ServicioProductoTest`: 400 con `tamano=0`, `tamano=101` y
  `pagina=-1` y sus textos exactos; pasa `desde = pagina * tamano` y el estado normalizado a la consulta; una página
  más allá del final devuelve `elementos` vacío con el `total` de `contar`. El 403 del proveedor sale de un método
  privado del controlador que usan `listar` y `lista` (las pruebas existentes de `listar` siguen verdes).
- [ ] **Step 2: pruebas con base** (Review Focus 1 y spec §5): 60 productos en A con varios nombres repetidos
  (incluido un bloque que cruza el límite 25/26), 5 en B; las tres páginas juntan los 60 ids sin repetir ni faltar;
  `total` 60; nada de B; con un filtro, `total` igual al tamaño de la lista corta con el mismo filtro y límite alto;
  la página 3 (vacía) trae `total` 60; `listar` devuelve los de nombre igual ordenados por `producto_id`.
- [ ] **Step 3: prueba de rendimiento** exactamente como el spec §5 (10 000 productos, `ANALYZE TABLE`, 10 de
  calentamiento, las 200 llamadas en el orden fijo, posición 190, < 1 s). Siembra: copiar el patrón de
  `PreciosPorEmpresaConBaseTest` (empresa, categorías y proveedor propios; `INSERT … WITH RECURSIVE` con
  `SET_VAR(cte_max_recursion_depth=…)`; limpieza `@AfterAll` por `empresa_id`), con nombres que repitan un prefijo
  buscable (p. ej. «Producto {n}») y valores de existencia y mínimo que produzcan **dos** `estado_stock` reales
  (mirar en las migraciones de qué se calcula esa columna y usar los dos que salgan). `EXPLAIN FORMAT=JSON` sobre la
  SQL **real** de la página, expuesta como constante de paquete en `ConsultaCatalogo` (la prueba vive en el mismo
  paquete `datos`): el acceso a `productos` usa un índice cuya primera parte usada es `empresa_id`.
- [ ] **Step 4: correr y ver fallar** las de sin base:
  `./mvnw -q test -Dtest='ProductoControladorTest,ProductoListaControladorTest,ServicioProductoTest'`.
- [ ] **Step 5: implementar** según el spec §4.1, con la V54.
- [ ] **Step 6: verde** — el comando del paso 4, luego `./mvnw -q test -DexcludedGroups=conBase` y
  `./mvnw -q test-compile`. El rojo/verde de las `conBase` se confirma en el CI.
- [ ] **Step 7: commit** — `feat: el catálogo se pide por páginas de 25 con su total (RF-16)`.

### Task 2: pantalla del catálogo por páginas

**Files:**
- Modify: `web/src/servicios/api.js` (`catalogo` → `catalogoPagina`), `web/src/paginas/Catalogo.jsx`,
  `web/src/paginas/catalogo/ayudas.js` (quitar `textoCuenta` y `LIMITE_DEL_SERVICIO`)
- Test: `web/src/servicios/api.prueba.js`, `web/src/paginas/Catalogo.prueba.jsx`,
  `Catalogo.pantalla.prueba.jsx`, `Catalogo.vista.prueba.jsx`, la prueba de `ayudas.js` si existe

**Interfaces:**
- Consumes: la respuesta de Task 1.
- Produces: `api.catalogoPagina({ busqueda, categoria, proveedor, estado, pagina }) → Promise<{ elementos, pagina,
  tamano, total }>`.

- [ ] **Step 1: pruebas rojas** — spec §5 «Front» y Review Focus 3, 4 y 5 (con temporizadores falsos para el
  retardo de 300 ms del texto), más: página vacía con `total > 0` vuelve a la 0; `Paginacion` con la etiqueta
  «Páginas del catálogo» y «1 producto» / «N productos». Antes de tocar nada, `grep -rn "api.catalogo\b"
  web/src` para encontrar todos los simulacros (el `catalogo` de `api/impuestos.js` es otro y no se toca).
  Adaptar los simulacros a objetos página y quitar la prueba del texto «Se muestran los primeros 50» de
  `Catalogo.vista.prueba.jsx`.
- [ ] **Step 2: correr y ver fallar** — `npx vitest run src/paginas/Catalogo src/servicios/api.prueba.js`.
- [ ] **Step 3: implementar** según el spec §4.2 (estado local, un solo estado con la respuesta, filtro → página 0
  en el mismo manejador, retardo solo para el texto, `Paginacion` con datos, crear → página 0 y recarga, `estado`
  inicial de la URL validado contra `ESTADOS`).
- [ ] **Step 4: verde** — `npx vitest run` completo y `npx eslint src e2e` limpios.
- [ ] **Step 5: commit** — `feat: la pantalla del catálogo pasa de página en página (RF-16)`.

### Task 3: recorrido de navegador y documentación

**Files:**
- Modify: `web/e2e/04-informes.spec.js` (el recorrido de «Ver todas las existencias críticas»), `docs/api.md`, el
  manual de usuario del catálogo, `docs/manual-tecnico.md` si nombra RF-16 como parcial

- [ ] **Step 1: e2e** según el spec §5 «E2E». Se escribe sin correr (no se levanta ninguna pila); lo corre el
  orquestador en la verificación completa del paquete. Lint: `npx eslint e2e`.
- [ ] **Step 2: documentación** según el spec §6.
- [ ] **Step 3: commits** — `test(e2e): el enlace de existencias críticas filtra el catálogo (RF-16)` y
  `docs: el catálogo va por páginas (RF-16)`.
