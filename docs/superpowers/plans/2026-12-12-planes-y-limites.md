# Planes y límites Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Cada negocio usa solo lo que incluye su plan (Emprende, Crece, Pro): el servidor bloquea crear lo no incluido y los excesos de usuarios/productos; la pantalla lo muestra con candado y deja solicitar otro plan.

**Architecture:** `enum Plan`/`Funcion` en `modelo/` como fuente de verdad; `ServicioPlan` calcula el plan efectivo (prueba vigente = PRO); `ValidadorDePlan` se llama en cada punto de creación; los límites se comprueban con `FOR UPDATE` sobre la suscripción. El front lee `miPlan` de `GET /api/v1/empresa` vía `useEmpresaActual`.

**Tech Stack:** Java 25, Spring Boot 4.1.2, Flyway, MySQL 8.0.16+, JUnit 5; React 18, Vite, Vitest, Playwright (Chrome).

**Spec:** `docs/superpowers/specs/2026-12-12-planes-y-limites-design.md` (leer §1 tabla, §4 entero).

**Estado de la rama:** `feat/planes` ya trae develop con la landing (`web/src/landing/planes.js` existe).

## Global Constraints

- Cifras exactas: Emprende 2 usuarios / 1000 productos; Crece 5 / 5000; Pro 15 / sin límite. Funciones: IMPORTAR_PRECIOS, INFORMES, DOMICILIOS, ENCARGOS desde CRECE; ORDENES_COMPRA solo PRO.
- Valores del plan en base: `'EMPRENDE','CRECE','PRO'`; por omisión `'EMPRENDE'`; migración nueva `V55` en `backend/src/main/resources/db/migration`.
- Códigos de error: 403 `PLAN_NO_INCLUYE` (con `funcion`, `planMinimo`), 409 `LIMITE_PLAN`. Textos: plantillas de spec §4.3 y §4.4 tal cual.
- Bajar de plan solo impide **crear**; lecturas y acciones de cierre (entregar, cobrar, recibir) nunca se bloquean.
- Backend sin base: `cd backend && ./mvnw -q test -DexcludedGroups=conBase`; las `@Tag("conBase")` corren en CI (no usar MySQL local, nunca el puerto 3306).
- Front: desde `web/` (node_modules es una junction a `C:\dev\SGIP\web\node_modules`): `npx vitest run` y `node node_modules/eslint/bin/eslint.js src e2e`. Nunca `npm ci`/`npm install` en el worktree.
- Colores solo de `tokens.css`; skill impeccable en modo *Operate* para toda pantalla; `pantallas.prueba.js` debe seguir verde.
- Conventional Commits en español con `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`; `git add` con rutas explícitas; nunca `--no-verify`.

## Review Focus

1. Empresa en prueba vigente con plan guardado EMPRENDE → puede importar, crear domicilios y 15 usuarios (efectivo PRO). Test en Task 1 y Task 3.
2. Reenvío idempotente de una venta con domicilio ya registrada cuando el plan bajó → devuelve la venta existente, no 403. Test en Task 3.
3. Reactivar un usuario que ya está activo con el cupo lleno → no da 409. Test en Task 4.
4. Alta de empresa sin plan o con `"BASICO"` en el cuerpo → nulo = EMPRENDE; `"BASICO"` = 400 (no 500 por el CHECK). Test en Task 2.
5. Vendedor (no admin) en `/caja/domicilios` con plan Emprende → ve la página con aviso, sin botón «Ver planes» (no puede ir a `/mi-plan`). Test en Task 6.

---

### Task 1: Catálogo de planes y plan efectivo

**Files:**
- Create: `backend/src/main/java/co/com/bspstore/sgip/modelo/Plan.java`, `modelo/Funcion.java`, `logica/ServicioPlan.java`
- Test: `backend/src/test/java/co/com/bspstore/sgip/modelo/PlanTest.java`, `logica/ServicioPlanTest.java`

**Interfaces:**
- Produces: `enum Plan { EMPRENDE, CRECE, PRO; String nombre(); int maxUsuarios(); OptionalInt maxProductos(); boolean incluye(Funcion f); static Optional<Plan> de(String texto) }`
- Produces: `enum Funcion { IMPORTAR_PRECIOS, INFORMES, DOMICILIOS, ENCARGOS, ORDENES_COMPRA; Plan planMinimo(); String texto() }` — textos: «importar listas de precios», «informes en Excel», «domicilios», «encargos», «órdenes de compra».
- Produces: `ServicioPlan(RepositorioPlataforma, Clock)` con `planGuardado(Integer empresaId): Plan`, `planEfectivo(Integer empresaId): Plan`, `enPrueba(Integer empresaId): boolean`. **En prueba** = `RepositorioPlataforma.estadoDe` (:176, es `empresas.estado`, no `suscripciones.estado`) es PRUEBA **y** `VigenciaDePrueba.permiteEscritura(estado, finDePruebaDe(:237), reloj.instant())` — la misma regla que `FiltroEmpresaActiva.java:160-172` (`fin_prueba` es el último día incluido). Inyectar el `Clock` que ya usa el proyecto.

- [ ] **Step 1: tests rojos** — `PlanTest`: `cifrasDeLaLanding()` asserts `EMPRENDE.maxUsuarios()==2`, `CRECE==5`, `PRO==15`; `EMPRENDE.maxProductos().getAsInt()==1000`, `CRECE==5000`, `PRO.maxProductos().isEmpty()`; `funcionesPorPlan()`: EMPRENDE no incluye ninguna; CRECE incluye las cuatro primeras y no ORDENES_COMPRA; PRO incluye todas; `planMinimo`: ORDENES_COMPRA→PRO, resto→CRECE; `de("crece")`→CRECE, `de("BASICO")`→vacío. `ServicioPlanTest` (repos simulados con Mockito): prueba vigente + guardado EMPRENDE → efectivo PRO; **último día de la prueba** (reloj en `fin_prueba`) → PRO; prueba vencida → EMPRENDE; ACTIVA + CRECE → CRECE.
- [ ] **Step 2: ver fallar** — `./mvnw -q test -DexcludedGroups=conBase -Dtest='PlanTest,ServicioPlanTest'` → no compila.
- [ ] **Step 3: implementar** los tres tipos. `planDe` devuelve texto; convertir con `Plan.de` y, si no hay fila o el texto es desconocido, EMPRENDE.
- [ ] **Step 4: verde** — mismo comando; luego `./mvnw -q test -DexcludedGroups=conBase`.
- [ ] **Step 5: commit** `feat: catálogo de planes (Emprende, Crece, Pro) y plan efectivo`.

### Task 2: Migración V55 y el plan tipado en altas

**Files:**
- Create: `backend/src/main/resources/db/migration/V55__planes_emprende_crece_pro.sql`
- Modify: `api/dto/SolicitudAltaEmpresa.java` (campo `plan` pasa a `Plan`, nulo = EMPRENDE), `logica/ServicioPlataforma.java` (:49 constante `BASICO`, :167), `datos/RepositorioPlataforma.java` (`insertarSuscripcion` recibe `Plan`), `modelo/AccionPlataforma.java` (+`CAMBIO_PLAN`, `SOLICITUD_PLAN`: ambas `esDeEmpresa()=true`; en el switch exhaustivo `esCambio()` (:47) `CAMBIO_PLAN=true`, `SOLICITUD_PLAN=false`), quitar `@Size(max=40)` del campo `plan` de `SolicitudAltaEmpresa` (:58); fixtures con `"BASICO"`: `PlataformaIdentidadAutorizacionTest:105`, `ServicioPlataformaTest:125,143,349,376` (los `verify(insertarSuscripcion(…, "BASICO", …))` pasan a `Plan.EMPRENDE`), todo fixture con `'BASICO'` (`grep -rn "BASICO" backend/src`)
- Test: `backend/src/test/java/co/com/bspstore/sgip/datos/PlanesMigracionConBaseTest.java` (conBase), test existente del alta en `api/` para el 400

**Interfaces:**
- Consumes: `Plan` (Task 1).
- Produces: columnas `suscripciones.plan_solicitado`, `plan_solicitado_en`; acciones de auditoría `CAMBIO_PLAN`, `SOLICITUD_PLAN`.

- [ ] **Step 1: tests rojos** — conBase: tras migrar, la empresa 1 tiene `plan='PRO'`; `INSERT … plan='BASICO'` falla por CHECK; insertar sin plan deja `'EMPRENDE'`; `plan_solicitado='XX'` falla. Sin base: alta con `"plan":"BASICO"` → 400 (mensaje de Jackson/validación del proyecto); alta sin plan → la suscripción se inserta con `Plan.EMPRENDE` (verificar con el repositorio simulado).
- [ ] **Step 2: ver fallar** — `./mvnw -q test -DexcludedGroups=conBase -Dtest='<test del alta>'` rojo; `./mvnw -q test-compile` compila el conBase.
- [ ] **Step 3: implementar** — SQL de V55 = spec §4.2 **más** `MODIFY accion ENUM(...)` de `auditoria_plataforma` con las nueve acciones de V48 (:79-87) + `'CAMBIO_PLAN','SOLICITUD_PLAN'`, y rehacer (drop + add, patrón de V48) `ck_auditoria_plataforma_ambito` (V48:96-101, agregar ambas al ámbito de empresa) y `ck_auditoria_plataforma_cambio` (V48:91, agregar `CAMBIO_PLAN`, que lleva `valor_anterior`/`valor_nuevo`). El 400 del alta con `"BASICO"` lo da `ManejadorErrores.cuerpoNoLegible` (:900); comprobarlo en el test. Encabezado del SQL con el porqué, como las demás migraciones.
- [ ] **Step 4: verde** — `./mvnw -q test -DexcludedGroups=conBase`; `./mvnw -q test-compile`.
- [ ] **Step 5: commit** `feat: los planes en la base son Emprende, Crece o Pro (V55) y el alta los valida`.

### Task 3: Funciones bloqueadas al crear

**Files:**
- Create: `logica/ValidadorDePlan.java`, `logica/PlanNoIncluyeException.java`
- Modify: `api/ManejadorErrores.java` (403 + `codigo`, `funcion`, `planMinimo` en el ProblemDetail, como los demás `type` propios), `logica/ServicioImportacion.java` (`cargar` :77 y `aplicar` :133), `api/InformesControlador.java` (las cuatro `/excel`), `logica/ServicioVentas.java` (`procesar` :52: comprobar DOMICILIOS después del retorno de `siYaExiste` (:63-66) y antes de `autorizacion.autorizar` (:72-74); ahí no hay transacción abierta, se puede llamar a `ServicioPlan`), `logica/RegistradorDeVenta.java` (`repartirExistencias` :509-510: recibe un `boolean encargosPermitidos` calculado en `procesar`; si es false, se trata como `pideEncargo=false` y sale el error existente «No hay existencia suficiente de {nombre}.»), `logica/ServicioCompras.java` (`registrar` :111, al inicio, antes de buscar el proveedor); en `InformesControlador` `exigir` va antes de `new Descarga` (p. ej. :83-84)
- Test: `logica/ValidadorDePlanTest.java`, más un test por punto de entrada en los tests existentes de cada servicio/controlador

**Interfaces:**
- Consumes: `ServicioPlan.planEfectivo`, `Funcion`.
- Produces: `ValidadorDePlan.exigir(Integer empresaId, Funcion f): void` (lanza `PlanNoIncluyeException(Plan actual, Funcion f)`); `ValidadorDePlan.incluye(Integer empresaId, Funcion f): boolean`.

- [ ] **Step 1: tests rojos** — EMPRENDE: `cargar` → `PlanNoIncluyeException`; descarga `/informes/ventas-netas/excel` → 403 con `codigo=PLAN_NO_INCLUYE`, `planMinimo=CRECE`, mensaje «Tu plan Emprende no incluye informes en Excel. Está disponible desde el plan Crece.»; `GET /informes/ventas-netas` (JSON) → 200; venta con `domicilio` → 403; venta que necesita encargo (pide más de la existencia, con `entregaEstimada`/`motivoEncargo`) → `ExistenciaInsuficienteException` «No hay existencia suficiente de {nombre}.»; venta con `entregaEstimada` y existencia suficiente → OK (no es encargo); venta normal → OK; reenvío idempotente de venta con domicilio ya registrada → devuelve la existente (Review Focus 2); CRECE: `registrar` orden de compra → 403 con `planMinimo=PRO`; `recibir` de una orden existente con CRECE → OK. Prueba vigente con guardado EMPRENDE → `cargar` permitido (Review Focus 1).
- [ ] **Step 2: ver fallar** — `./mvnw -q test -DexcludedGroups=conBase -Dtest='ValidadorDePlanTest,<tests tocados>'`.
- [ ] **Step 3: implementar** según spec §4.3 (tabla).
- [ ] **Step 4: verde** — suite sin base completa.
- [ ] **Step 5: commit** `feat: el servidor no deja crear lo que el plan no incluye`.

### Task 4: Límites de usuarios y productos

**Files:**
- Create: `logica/LimitePlanException.java`
- Modify: `datos/UsuarioRepositorio.java` y `datos/ProductoRepositorio.java` (+`long countByEmpresaIdAndActivoTrue(Integer empresaId)`), `datos/RepositorioPlataforma.java` (+`void bloquearSuscripcion(Integer empresaId)` = `SELECT empresa_id FROM suscripciones WHERE empresa_id=:empresa FOR UPDATE`), `logica/ServicioUsuarios.java` (`crear` :86; `activar` :186 es un `.map`: leer `isActivo()` antes de `u.activar()` y comprobar solo si estaba inactivo), `logica/ServicioProducto.java` (`crear` :180: bloqueo y conteo al inicio del método), `api/ManejadorErrores.java` (409 `LIMITE_PLAN`)
- Test: tests existentes de `ServicioUsuarios`/`ServicioProducto` + `datos/LimitesDePlanConBaseTest.java` (conBase: conteos y FOR UPDATE)

**Interfaces:**
- Consumes: `ServicioPlan.planEfectivo`, `Plan.maxUsuarios/maxProductos`.
- Produces: `LimitePlanException(String mensaje)` → 409 `codigo=LIMITE_PLAN`.

- [ ] **Step 1: tests rojos** — EMPRENDE con 2 usuarios activos: `crear` → 409 «Tu plan Emprende permite 2 usuarios activos. Desactiva uno o mejora tu plan.»; `activar` de un inactivo → 409; `activar` de uno ya activo → sin excepción (Review Focus 3); EMPRENDE con 1000 productos activos: `crear` producto → 409 «Tu plan Emprende permite 1.000 productos. Mejora tu plan para crear más.» (número con `String.format(Locale.forLanguageTag("es-CO"), "%,d", n)`); PRO con 10.000 productos → crea. El alta de la plataforma (administrador inicial) no pasa por la comprobación.
- [ ] **Step 2: ver fallar** — tests de esos servicios.
- [ ] **Step 3: implementar** — en la misma transacción: `bloquearSuscripcion`, contar, comparar, insertar.
- [ ] **Step 4: verde** — suite sin base; `test-compile`.
- [ ] **Step 5: commit** `feat: usuarios y productos respetan el límite del plan`.

### Task 5: API del plan (consulta, solicitud, cambio por la plataforma)

**Files:**
- Create: `api/dto/MiPlan.java` (record con `actual`, `efectivo`, `enPrueba`, `funciones: List<Funcion>`, `limites: {usuarios, productos(nullable)}`, `uso: {usuarios, productos}`, `solicitado`, `solicitadoEn`), `api/dto/SolicitudPlan.java` (`@NotNull Plan plan`), `api/dto/SolicitudCambioPlan.java` (`@NotNull Plan plan`, `String motivo`)
- Modify: `api/ImagenControlador.java` (:155-159 `GET /api/v1/empresa` responde `EmpresaResumen` + `miPlan`; no tocar el PUT ni los documentos), `api/EmpresaControlador.java` (+`POST /api/v1/empresa/plan/solicitud`, ADMINISTRADOR, 204), `api/PlataformaControlador.java` (+`PUT /{empresaId}/plan`, SUPER_ADMIN), `api/dto/EmpresaEnPlataforma.java` (+`planSolicitado`), `datos/RepositorioPlataforma.java` (guardar/limpiar solicitud, cambiar plan), `logica/ServicioPlataforma.java` (`cambiarPlan` con auditoría `CAMBIO_PLAN` valor anterior/nuevo), nuevo `logica/ServicioMiPlan.java` (arma `MiPlan` y hace `solicitar(Plan)`; auditoría `SOLICITUD_PLAN` con `usuarioId` = el administrador de la sesión, `empresaId` = su empresa, `valor_nuevo` = el plan pedido)
- Test: tests de controlador existentes (`EmpresaConBaseTest`, `PlataformaAutorizacionTest`) + nuevos sin base

**Interfaces:**
- Consumes: Tasks 1–4.
- Produces: JSON exacto de spec §4.5 en `miPlan` (funciones como nombres del enum; `limites.productos` null = sin límite). Endpoints: `POST /api/v1/empresa/plan/solicitud {plan}` → 204; 400 si es el plan actual. `PUT /api/v1/plataforma/empresas/{id}/plan {plan, motivo}` → 200 con `EmpresaEnPlataforma`; 404/400.

- [ ] **Step 1: tests rojos** — `miPlan` con prueba vigente y guardado CRECE: `actual=CRECE, efectivo=PRO, enPrueba=true`, 5 funciones, `limites.productos=null`; vendedor no puede solicitar (403); solicitud del plan actual → 400; segunda solicitud reemplaza; cambio por plataforma limpia `planSolicitado`; vendedor/administrador en el PUT de plataforma → 403.
- [ ] **Step 2–4:** ver fallar, implementar, suite sin base + `test-compile` verdes.
- [ ] **Step 5: commit** `feat: consultar el plan, solicitar otro y cambiarlo desde la plataforma`.

### Task 6: Pantalla — candados, avisos e insignia

**Files:**
- Modify: `web/src/secciones.js` (+`funcion` en las cinco secciones de spec §4.6; nueva `{ ruta: '/mi-plan', icono: 'shield', etiqueta: 'Mi plan', roles: ADMIN, grupo: 'Configuración' }`), `web/src/componentes/MenuLateral.jsx` (candado + texto para lector «no incluida en tu plan», también plegado), `web/src/App.jsx` (ruta `/importar` e `/informes` sin función → `PlanNoIncluido`), `web/src/paginas/caja/Domicilios.jsx` y `paginas/caja/Encargos.jsx` (aviso), `web/src/paginas/compras/ListaOrdenes.jsx` (botón «Nueva orden» con candado) y `NuevaOrden.jsx` (aviso si se entra directo), la casilla «Domicilio» en `paginas/caja/DatosCliente.jsx` (también la usa `NuevaCotizacion.jsx` por la prop `conDomicilio`), `web/src/componentes/comun/Icono.jsx` (+ícono `lock`; no existe), `web/src/componentes/ContadorPrueba.jsx` (insignia «Plan Emprende/Crece/Pro» desde `miPlan.actual`)
- Create: `web/src/componentes/PlanNoIncluido.jsx` (+ prueba), `web/src/servicios/plan.js` (`incluye(miPlan, funcion)`, `nombreDePlan(codigo)`, `planMinimo(funcion)`) (+ prueba)
- Test: pruebas existentes de MenuLateral, App, Domicilios, Compras, ContadorPrueba

**Interfaces:**
- Consumes: `miPlan` de `useEmpresaActual(rol).empresa.miPlan` (Task 5).
- Produces: `PlanNoIncluido({ funcion, rol })`; `servicios/plan.js` como arriba.

- [ ] **Step 1: tests rojos** — con `miPlan` EMPRENDE: el menú muestra «Importar precios» con candado (nombre accesible incluye «no incluida en tu plan»); con PRO no hay candado; `/importar` muestra «Disponible en el plan Crece» y, para ADMINISTRADOR, enlace «Ver planes» → `/mi-plan`; vendedor en `/caja/domicilios` ve el aviso «Tu plan Emprende no incluye crear nuevos domicilios. Puedes terminar los que ya tienes.» y **no** ve «Ver planes» (Review Focus 5); casilla Domicilio deshabilitada con «Disponible en el plan Crece»; insignia «Plan Crece» con `actual=CRECE`. Sin `miPlan` (respuesta vieja o error) → sin candados (no se bloquea nada por falta de dato).
- [ ] **Step 2–4:** ver fallar; implementar con skill impeccable (*Operate*), colores de `tokens.css`; `npx vitest run` completo + lint verdes.
- [ ] **Step 5: commit** `feat: lo que el plan no incluye se ve con candado`.

### Task 7: Pantalla — Mi plan, uso y plataforma

**Files:**
- Create: `web/src/paginas/MiPlan.jsx` (+ prueba)
- Modify: `web/src/servicios/api.js` (junto a `empresa()` :307: +`solicitarPlan(plan)`; y `cambiarPlanDeEmpresa(id, plan, motivo)` junto a las demás llamadas de plataforma; tras cada una, `invalidarEmpresaActual()` de `servicios/empresaActual.js`), `web/src/paginas/usuarios/*` y `web/src/paginas/Catalogo.jsx` (línea «3 de 5 usuarios de tu plan» / «48 de 1.000 productos de tu plan»; el 409 `LIMITE_PLAN` con enlace a `/mi-plan`), `web/src/paginas/plataforma-empresas/*` (dato «Plan», «Solicitó {X}», acción «Cambiar plan» con selector y motivo; reemplazar el test «no habla de planes ni de cobros» por «habla de planes, nunca de cobros»), `web/src/landing/planes.js` (+ prueba que fija usuarios/productos = tabla spec §1)
- Test: los de cada archivo

**Interfaces:**
- Consumes: `miPlan`, endpoints de Task 5, `PLANES` de `landing/planes.js`.

- [ ] **Step 1: tests rojos** — `/mi-plan` con prueba vigente muestra «Tienes todo el plan Pro hasta {fecha}»; muestra uso «3 de 5 usuarios»; «Solicitar este plan» no aparece en la tarjeta del plan actual; al solicitar → llama `solicitarPlan('PRO')` y muestra «Solicitaste el plan Pro el {fecha}. Quedará activo cuando lo confirmemos.»; ninguna palabra de cobro/pago/precio a pagar en el botón; plataforma: «Cambiar plan» envía plan y motivo; empresa con solicitud muestra «Solicitó Crece».
- [ ] **Step 2–4:** ver fallar; implementar (impeccable *Operate*); `npx vitest run` + lint verdes.
- [ ] **Step 5: commit** `feat: Mi plan, uso del plan y cambio de plan desde la plataforma`.

### Task 8: e2e y verificación del paquete

**Files:**
- Create: `web/e2e/12-planes.spec.js`
- Modify: `docs/manual-tecnico.md` (sección corta: planes, códigos 403/409, V55), `docs/manual-de-usuario/` (una línea por plan si hay índice de funciones)

- [ ] **Step 1:** e2e (entrar como SUPER_ADMIN con el mismo helper que `e2e/05-plataforma.spec.js`; con la base del propio e2e, nunca la del usuario): plataforma cambia la empresa de la muestra a EMPRENDE con motivo → admin ve «Importar precios» con candado y la pantalla «Disponible en el plan Crece»; vuelve a PRO al final del test (dejar los datos como estaban).
- [ ] **Step 2:** el orquestador corre `bash empaquetar/empaquetar.sh` + `bash empaquetar/verificar_paquete.sh` → `RESULTADO: todo bien (0 fallos)`.
- [ ] **Step 3: commit** `test: e2e de planes y documentación`.
