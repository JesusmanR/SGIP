# Catálogo con código QR — plan de implementación

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** que un negocio Pro publique su catálogo en un enlace con QR que sus clientes abren sin cuenta.

**Architecture:** el backend tiene dos lados separados:
- el lado del administrador (`/api/v1/empresa/catalogo-publico`), que toma la empresa de la sesión;
- el lado público (`/api/v1/publico/catalogos/{clave}`), que toma la empresa **solo de la clave**, con una puerta de una sola consulta y un 404 único.

El front tiene dos piezas: una pantalla de administrador con el QR, dibujado con `uqr`, y una página pública `/c/:clave` con su propio `fetch` sin sesión.

**Tech Stack:** Java 25, Spring Boot 4.1.2, JdbcClient, MySQL + Flyway (V56), React 18, Vite 8, Vitest, Playwright solo en Chrome.

**Spec:** `docs/superpowers/specs/2026-12-14-catalogo-qr-design.md`. Es la autoridad: el plan solo fija nombres, archivos y pruebas.

## Global Constraints

- Paquete base `co.com.bspstore.sgip`. Backend en `backend/src/main/java/co/com/bspstore/sgip/{api,config,datos,logica,modelo}`.
- Las pruebas con base llevan `@Tag("conBase")` y solo corren en CI.
- Localmente se corre `./mvnw -q test -DexcludedGroups=conBase` desde `backend/`.
- En `JdbcClient`, `query(String.class).single()` falla con NULL; se usa un row mapper.
- Front: `npx vitest run`, `node node_modules/eslint/bin/eslint.js src e2e` y `npm run build` desde `web/`. El build incluye el chequeo de orden de estilos.
- Los colores salen solo de `web/src/estilos/tokens.css`. No hay hex sueltos en CSS ni JSX.
- Los textos van en español y son los literales del spec. «Pregunta el precio», «Este catálogo no está disponible», «Escanea y mira nuestros productos y precios», «Catálogo hecho con SGIP» y el aviso de localhost van tal cual.
- Ningún método de las rutas públicas lee `ContextoEmpresa`.
- TDD: primero la prueba roja y luego el código.
- Commits Conventional en español, cada uno con la línea `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.
- Nunca `--no-verify`. `git add` con rutas explícitas.
- Nunca se suben `docs/informe/*`, `SGIP_*.docx|pdf`, `docs/mockups/svg/Logo-*` ni `.superpowers/`.
- No se descarga ninguna dependencia nueva: `uqr@0.1.3` ya está en `web/package.json`.

## Review Focus

1. **Sesión de otra empresa abierta en el mismo navegador:** el catálogo público debe mostrar la empresa de la clave. Lo prueba la Tarea 2, con la sesión de B y la clave de A.
2. **Búsqueda por SKU o código:** no debe devolver el producto. Tarea 2.
3. **Prueba vencida con plan guardado Pro:** el catálogo debe dar «no disponible». Tarea 2.
4. **Administrador con la clave inicial pendiente** que abre su propio catálogo: debe recibir 200, no 403. Tarea 2.
5. **El catálogo público abierto en un navegador con sesión guardada:** la petición sale sin `X-SGIP-Usuario` y sin credenciales, y un 404 no cierra la sesión. Tarea 4.

---

### Task 1: Backend, lado del administrador (V56, función, encender, apagar y cambiar la clave)

**Files:**
- Create: `backend/src/main/resources/db/migration/V56__catalogo_publico.sql`
- Create: `modelo/EstadoCatalogo.java`
- Create: `datos/RepositorioCatalogoPublico.java`
- Create: `logica/GeneradorDeClave.java`
- Create: `logica/ServicioCatalogoPublico.java`
- Create: `api/CatalogoPublicoControlador.java`
- Create: `api/dto/SolicitudCatalogoPublico.java`
- Modify: `modelo/Funcion.java`, para agregar `CATALOGO_QR(Plan.PRO, "catálogo con código QR")` y actualizar el comentario de la clase.
- Modify: las pruebas que fijan la lista de funciones: `ServicioMiPlanTest:98`, `EmpresaPlanControladorTest:108,119` y `PlanApiConBaseTest:221`. En `PlanTest` se agregan aserciones sueltas: Pro incluye `CATALOGO_QR`, Crece no, `planMinimo()==PRO` y el `texto()`.
- Modify: `docs/api.md`, solo las 3 rutas del administrador. La regla de las rutas públicas es de la Tarea 2.
- Modify: `docs/diccionario-de-datos.md` (V56).
- Test: `datos/CatalogoPublicoConBaseTest.java` (`conBase`) y `api/CatalogoPublicoAutorizacionTest.java`.

**Interfaces:**
- Produces:
  - `record EstadoCatalogo(boolean activo, String clave)`. `clave` es null si nunca se encendió. Es también el JSON de las tres rutas.
  - `RepositorioCatalogoPublico`:
    - `EstadoCatalogo estadoDe(Integer empresaId)`;
    - `void guardarActivo(Integer empresaId, boolean activo)`;
    - `boolean guardarClave(Integer empresaId, String clave)`, que devuelve false ante `DuplicateKeyException`;
  - `GeneradorDeClave.nueva(): String`. Usa `SecureRandom`, 24 bytes y `Base64.getUrlEncoder().withoutPadding()`, y produce 32 caracteres que cumplen `[A-Za-z0-9_-]{32}`.
  - `ServicioCatalogoPublico`: `EstadoCatalogo estado()`, `EstadoCatalogo cambiarActivo(boolean activo)` y `EstadoCatalogo cambiarClave()`. Toman la empresa de la sesión, que solo se usa en este lado. Encender y cambiar llaman a `ValidadorDePlan.exigir(empresa, Funcion.CATALOGO_QR)`. Al crear la clave, reintentan hasta 3 veces si `guardarClave` devuelve false.
  - Rutas `GET|PUT /api/v1/empresa/catalogo-publico` y `POST /api/v1/empresa/catalogo-publico/clave`, solo para `ADMINISTRADOR`, con respuesta 200 y `EstadoCatalogo`. El cuerpo del PUT es `SolicitudCatalogoPublico(@NotNull Boolean activo)`.

- [ ] **Step 1: Pruebas rojas**
  - En `CatalogoPublicoConBaseTest`:
    - `encenderCreaLaClaveYVolverAEncenderLaConserva`;
    - `apagarConservaLaClave`;
    - `cambiarLaClaveDaOtraDistinta`;
    - `conEmprendeOCreceEncenderYCambiarDan403PlanNoIncluye_yApagarDa200`. Usa `EmpresaDePrueba.conPlan` con estado `'AL_DIA'`.
    - `laMigracionNoPublicaNinguna`: `SELECT COUNT(*) FROM empresas WHERE catalogo_activo` da 0.
    - `laClaveDistingueMayusculas`: guarda `A…` y `a…` en dos empresas y las dos quedan.
  - En `CatalogoPublicoAutorizacionTest`: sin sesión las rutas dan 401, con un vendedor dan 403, y un PUT sin `activo` da 400.
  - Una prueba unitaria de `GeneradorDeClave`: 1.000 claves distintas y todas cumplen el patrón.
  - Una prueba unitaria del reintento, con el repositorio simulado: dos `false` y luego `true` deja la tercera clave; tres `false` falla.
  - Agregar `CATALOGO_QR` a las listas esperadas en las cuatro pruebas existentes.
- [ ] **Step 2: Correrlas y ver que fallan.** Comando: `./mvnw -q test -DexcludedGroups=conBase` (fallan las que no son `conBase`). Las `conBase` se verán en CI.
- [ ] **Step 3: Implementar.** La migración V56 lleva exactamente:
  - `catalogo_clave CHAR(32) CHARACTER SET ascii COLLATE ascii_bin NULL`, con `UNIQUE`;
  - `catalogo_activo BOOLEAN NOT NULL DEFAULT FALSE`.

  No se tocan la entidad `Empresa` ni `EmpresaResumen`.
- [ ] **Step 4: Verde.** `./mvnw -q test -DexcludedGroups=conBase` termina con rc=0.
- [ ] **Step 5: Commit** (`feat: el administrador enciende, apaga y cambia el enlace del catálogo QR`) **y push**, para que CI corra las `conBase`.

### Task 2: Backend, lado público (la puerta, cuatro rutas, el 404 único y la seguridad)

**Files:**
- Create: `modelo/PuertaDeCatalogo.java`
- Create: `logica/ServicioVitrina.java`
- Create: `logica/CatalogoNoDisponibleException.java`
- Create: `api/VitrinaControlador.java`
- Create: los DTO `api/dto/Vitrina.java`, `api/dto/ProductoDeVitrina.java` y `api/dto/PaginaDeVitrina.java`
- Create: `datos/ConsultaVitrina.java`, que guarda todas las consultas del lado público, incluida la puerta. `RepositorioCatalogoPublico` queda solo para el lado del administrador.
- Create: `config/CabecerasPublicas.java`, un `OncePerRequestFilter` registrado antes de la cadena de seguridad y limitado a las 4 plantillas. Pone las 3 cabeceras también en el 401 del `POST` y en los 404. Si Spring Security pisa `Cache-Control`, se desactiva `headers().cacheControl` solo para esas rutas o se fija después.
- Create: `backend/src/test/java/co/com/bspstore/sgip/api/ContadorDeSentencias.java`, extraído de la clase anidada de `PlanApiConBaseTest`, con métodos estáticos para leer y vaciar. `PlanApiConBaseTest` pasa a usarlo.
- Modify: `api/ManejadorErrores.java`, con el manejador del 404 fijo.
- Modify: `config/ConfiguracionSeguridad.java`, con 4 matchers exactos.
- Modify: `config/FiltroCambioClave.java`, para dejar pasar exactamente esos 4 `GET`.
- Modify: `logica/ServicioPlan.java`, para extraer `static Plan efectivo(EstadoEmpresa estado, LocalDate finPrueba, String planGuardado, Instant ahora)`, que usan `situacionDe` y la puerta. Devuelve Pro si el estado es `PRUEBA` y `VigenciaDePrueba.permiteEscritura`; si no, el plan guardado, y Emprende si el texto no se reconoce.
- Modify: `docs/api.md` (sección pública y regla de rutas públicas).
- Test: `api/VitrinaConBaseTest.java` (`conBase`, en `api/`, junto a `ContadorDeSentencias`), `api/VitrinaSeguridadTest.java` y `api/RutasPublicasTest.java`. Esta última es local, sin base de datos: escanea el classpath con `ClassPathScanningCandidateComponentProvider`, busca los `@RestController` del paquete base y lee por reflexión sus `@RequestMapping` y `@GetMapping`.

**Interfaces:**
- Consumes: `RepositorioCatalogoPublico`, `EstadoCatalogo`, `Funcion.CATALOGO_QR` y `GeneradorDeClave` (Tarea 1).
- Produces: `record PuertaDeCatalogo(Integer empresaId, String negocio, String logoRuta, boolean activo, EstadoEmpresa estado, LocalDate finPrueba, String plan)` en `modelo/`, devuelto por `ConsultaVitrina.puertaDe(String clave): Optional<PuertaDeCatalogo>`.
- Produces, en `VitrinaControlador` bajo `/api/v1/publico/catalogos`:
  - `GET /{clave}` → `Vitrina(String negocio, boolean tieneLogo, List<CategoriaDeVitrina> categorias)`, donde `CategoriaDeVitrina(Integer categoriaId, String nombre)`;
  - `GET /{clave}/productos?busqueda&categoria&pagina` → `PaginaDeVitrina(List<ProductoDeVitrina> elementos, long total, int pagina, int tamano)`, donde `ProductoDeVitrina(Integer productoId, String nombre, String presentacion, String categoria, BigDecimal precio, boolean disponible, boolean tieneImagen)`;
  - `GET /{clave}/productos/{productoId}/imagen` → los bytes de la miniatura guardada;
  - `GET /{clave}/logo` → los bytes del logo.
- `ServicioVitrina` recibe los parámetros como `String` y valida **después** de la puerta. La puerta es `PuertaDeCatalogo puerta(String clave)`, que lanza `CatalogoNoDisponibleException` en los cinco casos de §4.4 del spec.
- El 404 es un `ProblemDetail` con título «Catálogo no disponible» y detalle «Este catálogo no está disponible.». Lleva `setInstance(URI.create("about:blank"))`, porque si no Spring rellena `instance` con la ruta y repetiría la clave. No lleva eco de la entrada. `CatalogoNoDisponibleException` **no** extiende `RecursoNoEncontradoException`.
- Todas las respuestas, incluidos los errores y las imágenes, llevan `Cache-Control: no-store`, `Referrer-Policy: no-referrer` y `X-Robots-Tag: noindex`, puestas por `CabecerasPublicas`. `FiltroSesion` y `FiltroEmpresaActiva` no cambian.
- Fixtures: `EmpresaDePrueba.crear` deja la empresa en PRUEBA, con PRO y 20 días. «Prueba vencida» y «DESACTIVADA» se preparan con `UPDATE` directos (`suscripciones.fin_prueba` en el pasado; `empresas.estado='DESACTIVADA'`), o con un ayudante nuevo en `EmpresaDePrueba`.

- [ ] **Step 1: Pruebas rojas** (`VitrinaConBaseTest`, una por línea de §8 del spec, apartado Backend)
  - `el404EsIdenticoEnTodasLasCausas`: compara los cuerpos byte a byte. Las causas son: forma inválida, clave inexistente, apagado, `DESACTIVADA`, prueba vencida con plan PRO guardado, plan Crece, producto ajeno, producto sin imagen y negocio sin logo.
  - `paginaNegativaConClaveInexistenteDa404`.
  - `laClaveAnteriorDa404TrasCambiarla`.
  - `el404NoRepiteLaClave`: el texto del cuerpo no contiene la clave pedida.
  - `noMuestraInactivosNiDeOtraEmpresa`.
  - `conSesionDeBMuestraLosProductosDeA`.
  - `buscarPorSkuOCodigoNoLoDevuelve`.
  - `elJsonNoTraeCamposPrivados`: sobre el texto, ninguno de `costo`, `existencia`, `proveedor`, `sku` ni `codigoBarras`.
  - `precioNuloSinReglaDeMargenYConTributacionSinConfigurar`.
  - `disponibleEsExistenciaMayorQueCero`.
  - `paginacionDe24`: el total respeta los filtros, la página pasada la última viene vacía, la negativa da 400 y una búsqueda de 61 caracteres da 400.
  - `cabecerasEnExitoErrorEImagen`.
  - `presupuestoDeSentenciasNoDependeDelVolumen`: usa `ContadorDeSentencias`, como `PlanApiConBaseTest`, con 3 y con 30 productos y el mismo conteo.
  - En `VitrinaSeguridadTest`: sin sesión, el GET da 200 (con mocks) y un POST da 401; un usuario con `cambio_clave_req` recibe 200 en el GET público.
  - `RutasPublicasTest`: recorre los handler mappings de Spring (`RequestMappingHandlerMapping`). Los `GET` bajo `/api/v1/publico/` deben ser exactamente las 4 plantillas.
- [ ] **Step 2: Rojo** con `./mvnw -q test -DexcludedGroups=conBase`.
- [ ] **Step 3: Implementar.**
  - La puerta es una sola consulta: `empresas JOIN suscripciones`, por `catalogo_clave = ?`.
  - La página de productos tiene SQL propio. Filtra por empresa y `activo`, y la búsqueda usa solo `nombre LIKE`. Puede leer `v_precios_producto` para `total_contado`, `tributacion_sin_configurar` y `existencia`.
  - La imagen sale de una consulta que exige producto activo de la empresa, imagen principal y `miniatura_ruta IS NOT NULL`.
  - Los archivos se leen con `AlmacenArchivos.leer(String)` (`logica/AlmacenArchivos.java`), sin pasar por `ServicioImagenes`.
- [ ] **Step 4: Verde**, rc=0.
- [ ] **Step 5: Commit** (`feat: catálogo público por clave con puerta única y 404 fijo`) **y push**. CI debe quedar verde antes de la Tarea 3.

### Task 3: Front, pantalla «Catálogo QR» del administrador

**Files:**
- Create: `web/src/servicios/catalogoPublico.js`, con `estadoCatalogo()`, `cambiarActivo(activo)` y `cambiarClave()` usando `pedir`, porque es el lado con sesión.
- Create: `web/src/componentes/CodigoQr.jsx`, que recibe `{ texto, tamano }` y dibuja un SVG con `encode` o `renderSVG` de `uqr`, con `role="img"` y `aria-label="Código QR del enlace del catálogo"`.
- Create: `web/src/paginas/CatalogoQr.jsx` y `web/src/estilos/catalogo-qr.css`, que incluye el `@media print` del cartel.
- Modify:
  - `web/src/servicios/plan.js`: `CATALOGO_QR: 'PRO'`.
  - `web/src/componentes/PlanNoIncluido.jsx`: la entrada `QUE_HACE`.
  - `web/src/App.jsx`: `'/catalogo-qr': CatalogoQr` en `paginas`, y `/catalogo-qr` en `CERRADAS_POR_PLAN`.
  - `web/src/secciones.js`: `{ ruta: '/catalogo-qr', icono: 'qr', etiqueta: 'Catálogo QR', roles: ADMIN, grupo: 'Operación', funcion: 'CATALOGO_QR' }`, después de `/catalogo`.
  - `web/src/componentes/Icono.jsx`: el ícono `qr`.
  - Las pruebas que fijan funciones o secciones: `MenuLateral.plan.prueba.jsx`, `MiPlan.prueba.jsx` y `secciones.prueba.js`.
- Test: `web/src/paginas/CatalogoQr.prueba.jsx` y `web/src/componentes/CodigoQr.prueba.jsx`.

**Interfaces:**
- Consumes: las rutas de la Tarea 1 y el `EstadoCatalogo` `{ activo, clave }`.
- Produces: `enlaceDelCatalogo(clave, origen = window.location.origin) => \`${origen}/c/${clave}\``, exportada desde `servicios/catalogoPublico.js`; la usa el e2e. Produce también `esOrigenLocal(origen): boolean`, verdadero para `localhost`, `127.0.0.1` y `[::1]`.

- [ ] **Step 1: Pruebas rojas**
  - Pantalla apagada: el texto que explica qué es y el botón «Publicar catálogo».
  - Pantalla encendida: el QR, el enlace, «Copiar enlace», «Imprimir cartel», «Cambiar enlace» y «Dejar de publicar».
  - «Cambiar enlace» pide confirmación en la pantalla; «Cancelar» no llama al servicio.
  - El aviso «Este enlace solo abre en este computador hasta que SGIP esté publicado en internet» aparece con origen local y no con `https://tienda.example`.
  - «Imprimir cartel» llama a `window.print`, con un espía.
  - Sin el plan, `App` muestra `PlanNoIncluido` en `/catalogo-qr`.
  - `CodigoQr`: la matriz es la de `encode(texto)` (comparando celdas) y el SVG tiene `aria-label`.
- [ ] **Step 2: Rojo** con `npx vitest run`.
- [ ] **Step 3: Implementar.** Usa la skill `impeccable` en modo Operate y sigue la referencia visual de Figma (`C:\Users\sxepc\Downloads\Sistema de inventario completo`), que solo se lee y nunca se ejecuta. El cartel lleva el nombre del negocio, el QR grande y el texto literal.
- [ ] **Step 4: Verde**: vitest, eslint y build.
- [ ] **Step 5: Commit** (`feat: pantalla Catálogo QR con código, enlace y cartel imprimible`) **y push**.

### Task 4: Front, página pública `/c/:clave`

**Files:**
- Create: `web/src/servicios/vitrina.js`, con un `fetch` propio con `credentials: 'omit'` y sin cabeceras de sesión. Exporta `portada(clave)` y `productos(clave, { busqueda, categoria, pagina })`. Ante un 404 lanza `CatalogoNoDisponible`, y nunca toca la sesión.
- Create: `web/src/paginas/publico/Vitrina.jsx` y `web/src/estilos/vitrina.css`.
- Modify: `web/src/App.jsx`, para agregar `<Route path="/c/:clave" element={<Vitrina />} />` junto a `/acceso`, fuera del armazón.
- Test: `web/src/paginas/publico/Vitrina.prueba.jsx` y `web/src/servicios/vitrina.prueba.js`.

**Interfaces:**
- Consumes: las rutas de la Tarea 2: `Vitrina` y `PaginaDeVitrina`. Las imágenes se piden con `<img src="/api/v1/publico/catalogos/{clave}/productos/{id}/imagen">` y el logo con `…/logo`.

- [ ] **Step 1: Pruebas rojas**
  - Tarjetas con nombre, categoría y precio en pesos (formato de la app).
  - «Agotado» cuando `disponible` es false, y «Pregunta el precio» cuando `precio` es null.
  - La búsqueda pide `busqueda`, la píldora pide `categoria` y «Ver más» pide la página siguiente y agrega las tarjetas.
  - El 404 muestra «Este catálogo no está disponible».
  - El servicio llama a `fetch` con `credentials: 'omit'` y sin `X-SGIP-Usuario`, aun con una sesión guardada, y un 404 no borra la sesión.
  - Los `<meta>` `referrer=no-referrer` y `robots=noindex` están presentes mientras la página está montada.
  - Se renderiza a 390 px sin desbordes. Esto se verifica en el e2e.
- [ ] **Step 2: Rojo.**
- [ ] **Step 3: Implementar** con `impeccable`, pensando primero en el celular. Las tarjetas siguen la pantalla 09 de la referencia, y los tonos de las tarjetas sin imagen salen de `tokens.css`.
- [ ] **Step 4: Verde**: vitest, eslint y build.
- [ ] **Step 5: Commit** (`feat: página pública del catálogo para los clientes`) **y push**.

### Task 5: E2E y manuales

**Files:**
- Create: `web/e2e/13-catalogo-qr.spec.js`.
- Modify:
  - `docs/manual-tecnico.md`: la sección del catálogo QR, la nota de despliegue (el limitador de peticiones antes de publicar en internet, y el enlace que solo abre en local), y la cuenta de especificaciones e2e de 11 a 12 (lista en torno a la línea 246, que hoy termina en «planes»).
  - `docs/manual-de-usuario/02-administrador.md`: la sección «Catálogo QR».

**Interfaces:**
- Consumes: todo lo anterior, `enlaceDelCatalogo` (Tarea 3) y los ayudantes de `web/e2e/soporte`. Como `12-planes.spec.js`, crea su propia empresa y desactiva al final los usuarios que crea.

- [ ] **Step 1: Escribir la especificación con los cinco pasos de §8 del spec**, en este orden: publicar, abrir sin sesión, cambiar el enlace, terminar la prueba y bajar a Crece, y leer el QR con `BarcodeDetector` si existe (`test.info().annotations` si se omite). Incluye una vista a 390 px de la página pública sin desborde horizontal.
- [ ] **Step 2: Correrla contra una pila desechable**, nunca contra la muestra del usuario: `SGIP_E2E_URL=… npx playwright test --config e2e/playwright.config.js e2e/13-catalogo-qr.spec.js`. El orquestador provee la pila.
- [ ] **Step 3: Escribir los manuales.**
- [ ] **Step 4: Commit** (`test: e2e del catálogo QR` y `docs: …`) **y push**.
