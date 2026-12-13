# Planes y límites: cada negocio usa lo que incluye su plan

Fecha: 2026-12-12 · Estado: aprobado por el usuario en la conversación (pedido «adecuar los perfiles según el plan contratado»; decisión «con candado»; el catálogo QR se construye después y se queda en la landing). Detalle técnico decidido por el orquestador tras la revisión EGM (§8).

**Depende de:** `feat/landing` (trae `web/src/landing/planes.js`). La rama `feat/planes` se pone al día con develop en cuanto la landing se una, antes de la parte de pantalla.

## 1. Intención

Hoy el plan de un negocio es un texto libre (`suscripciones.plan VARCHAR(40) DEFAULT 'BASICO'`, V10:40; la empresa 1 de la muestra dice `OPERADOR`) y nada lo hace cumplir: cualquier negocio usa todas las funciones y crea usuarios y productos sin límite. La landing ya vende tres planes. Se trata de cumplir lo que promete:

| | Emprende ($39.900) | Crece ($89.900) | Pro ($179.900) |
|---|---|---|---|
| Usuarios activos (contando administradores) | 2 | 5 | 15 |
| Productos activos | 1.000 | 5.000 | sin límite |
| Caja con recibo, clientes y proveedores, cotizaciones, control de inventario, panel | sí | sí | sí |
| Importar listas de precios | — | sí | sí |
| Informes con descarga en Excel | — | sí | sí |
| Domicilios y encargos | — | sí | sí |
| Órdenes de compra | — | — | sí |
| Catálogo con código QR | — | — | aún no existe (§7) |

**Fuente de verdad:** el `enum Plan` del backend. Una prueba del backend fija las cifras de esta tabla. La pantalla lee funciones y límites de `GET /api/v1/empresa` (§4.5); `planes.js` de la landing conserva sus textos de venta y una prueba del front fija que sus cifras (usuarios, productos) coinciden con esta tabla.

## 2. Metas, no metas y anti-metas

**Metas**
- El servidor hace cumplir funciones y límites: una llamada directa a la API para *crear* algo de una función no incluida responde 403, y crear usuarios o productos por encima del límite responde 409.
- Lo no incluido se ve en el menú **con candado** y explica «Disponible en el plan X».
- El administrador ve su plan y su uso, y **solicita** otro plan; la plataforma (SUPER_ADMIN) ve la solicitud y cambia el plan (se le dijo así al usuario).
- Con la prueba gratuita vigente el negocio usa todo como Pro.

**No metas:** cobros y pagos (en espera); construir el catálogo QR; el registro de autoservicio (otra entrega, usará este mismo `Plan`).

**Anti-metas**
- Que un negocio pierda datos o quede con trabajo a medias al bajar de plan: bajar de plan **solo impide crear** lo no incluido. Lo ya registrado se sigue viendo y se puede terminar (entregar, cobrar, recibir).
- Que la muestra o los negocios existentes amanezcan bloqueados: los planes actuales pasan a **PRO** (§4.2).
- Que el cajero quede atascado: una venta normal funciona en todos los planes.

## 3. Enfoques considerados
1. **Catálogo de planes en código + comprobación en los servicios (elegido).** `enum Plan` y un `ValidadorDePlan` que los servicios llaman en cada punto donde se *crea* algo de una función, más los límites al crear usuarios y productos.
2. **Filtro por prefijo de ruta.** Descartado tras la revisión: las funciones también se alcanzan por rutas compartidas (la venta crea domicilios y encargos) y bloquear lecturas impediría terminar lo pendiente.
3. **Planes en tablas editables / solo ocultar en pantalla.** Descartados: nadie pidió editar planes sin desplegar; ocultar sin servidor se salta con una llamada directa.

## 4. Diseño

### 4.1 Catálogo (backend, `modelo/`)
- `Plan`: `EMPRENDE`, `CRECE`, `PRO` con `nombre()` («Emprende»…), `maxUsuarios()` (2, 5, 15), `maxProductos()` (`OptionalInt`: 1000, 5000, vacío) y `incluye(Funcion)`.
- `Funcion`: `IMPORTAR_PRECIOS`, `INFORMES`, `DOMICILIOS`, `ENCARGOS`, `ORDENES_COMPRA`, cada una con `planMinimo()` y un `texto()` para mensajes («importar listas de precios», «informes», «domicilios», «encargos», «órdenes de compra»). Sin `CATALOGO_QR` hasta que exista.
- **Plan efectivo** (`ServicioPlan.planEfectivo(empresaId)`): con prueba vigente (estado PRUEBA y `fin_prueba` futuro, la misma regla que `FiltroEmpresaActiva` con `estadoDe`/`finDePruebaDe`) → PRO; en cualquier otro caso → el plan guardado. Prueba vencida y empresa desactivada ya están en modo consulta por `FiltroEmpresaActiva`; nada cambia ahí.

### 4.2 Datos: migración `V55__planes_emprende_crece_pro.sql` (en `backend/src/main/resources/db/migration`)
```sql
UPDATE suscripciones SET plan = 'PRO' WHERE plan NOT IN ('EMPRENDE','CRECE','PRO');
ALTER TABLE suscripciones
  MODIFY plan VARCHAR(10) NOT NULL DEFAULT 'EMPRENDE',
  ADD CONSTRAINT ck_suscripciones_plan CHECK (plan IN ('EMPRENDE','CRECE','PRO')),
  ADD COLUMN plan_solicitado VARCHAR(10) NULL AFTER plan,
  ADD COLUMN plan_solicitado_en DATETIME NULL AFTER plan_solicitado,
  ADD CONSTRAINT ck_suscripciones_plan_solicitado CHECK (plan_solicitado IS NULL OR plan_solicitado IN ('EMPRENDE','CRECE','PRO'));
```
- Por omisión **EMPRENDE**: una empresa nueva está en prueba (efectivo PRO) y, al activarse, queda en Emprende salvo que la plataforma elija otro.
- Sitios que escriben o leen `plan` y deben ajustarse: `SolicitudAltaEmpresa.plan` (pasa a `Plan`, opcional; nulo = EMPRENDE; un texto que no sea de los tres → 400), `ServicioPlataforma` (:49, :167, constante `BASICO`), `RepositorioPlataforma.insertarSuscripcion` (:290-301) y `planDe` (:250), fixtures de prueba como `CajaDePrueba.java:253` ('BASICO' → 'EMPRENDE') y cualquier otro que use 'BASICO' (buscar con grep). La muestra (`OPERADOR`, sembrado en V10) y la entrega quedan en PRO por el UPDATE.

### 4.3 Funciones: dónde se comprueba
`ValidadorDePlan.exigir(empresaId, Funcion)` lanza `PlanNoIncluyeException` → 403 con el cuerpo de error del proyecto y `codigo: "PLAN_NO_INCLUYE"`, `funcion`, `planMinimo`. Mensaje (plantilla): «Tu plan {plan} no incluye {funcion.texto}. Está disponible desde el plan {planMinimo}.»

| Punto de entrada | Condición | Función | Dónde |
|---|---|---|---|
| Cargar y aplicar una lista (`/api/v1/importaciones` POST) | siempre | IMPORTAR_PRECIOS | servicio de importación, al cargar y al aplicar |
| Las cuatro descargas `/api/v1/informes/*/excel` | siempre | INFORMES | `InformesControlador`. Las consultas JSON de informes quedan abiertas: la gráfica del Panel (todos los planes) usa `ventas-netas` (`web/src/servicios/ventasPorMes.js`). La página `/informes` lleva candado en la pantalla (§4.6). |
| Registrar venta | `SolicitudVenta.domicilio != null` | DOMICILIOS | `ServicioVentas`, después del retorno idempotente `siYaExiste` |
| Registrar venta | encargo: `motivoEncargo != null` o alguna línea con `entregaEstimada != null` (ServicioVentas:93) | ENCARGOS | igual; **sin la función se responde el error que ya existe de existencia insuficiente**, no PLAN_NO_INCLUYE (para el cajero es el mismo caso: no hay existencia) |
| Crear orden de compra (`POST /api/v1/compras/ordenes`) | siempre | ORDENES_COMPRA | servicio de compras |

No se bloquean: lecturas de domicilios, encargos y órdenes; entregar y cobrar domicilios; entregar encargos; registrar recepciones de órdenes existentes; cotizaciones (están en todos los planes; si una cotización se convierte en venta con domicilio, la regla de la venta aplica).

### 4.4 Límites de usuarios y productos
- `ServicioUsuarios.crear` y `activar` (este solo si el usuario está inactivo) comprueban `countByEmpresaIdAndActivoTrue < maxUsuarios` (conteo nuevo en `UsuarioRepositorio`). `ServicioProducto` al crear (:225) comprueba `countByEmpresaIdAndActivoTrue` (nuevo en `ProductoRepositorio`) contra `maxProductos`. Los productos no se desactivan ni reactivan por API hoy; no hay más puntos. La importación no crea productos (solo actualiza costos).
- Concurrencia: dentro de la misma transacción, antes de contar, `SELECT … FROM suscripciones WHERE empresa_id = ? FOR UPDATE` (patrón ya usado en `RepositorioPlataforma`:162).
- 409 `codigo: "LIMITE_PLAN"`. Plantillas: «Tu plan {plan} permite {n} usuarios activos. Desactiva uno o mejora tu plan.» y «Tu plan {plan} permite {n} productos. Mejora tu plan para crear más.»
- Exentos: el administrador inicial que crea la plataforma en el alta (`ServicioPlataforma`:207) y `InicializadorAdministrador`:88.
- Bajar de plan con más de lo permitido: nada se desactiva; solo no se crea más.

### 4.5 API
- `GET /api/v1/empresa` (hoy en `ImagenControlador`:155-159, devuelve `EmpresaResumen`) agrega, **solo en esta respuesta** (no en el PUT de Mi empresa ni en documentos), un objeto `miPlan`:
  `{"actual":"CRECE","efectivo":"PRO","enPrueba":true,"funciones":["IMPORTAR_PRECIOS","INFORMES","DOMICILIOS","ENCARGOS","ORDENES_COMPRA"],"limites":{"usuarios":15,"productos":null},"uso":{"usuarios":3,"productos":48},"solicitado":null,"solicitadoEn":null}`
  `funciones` y `limites` son los del plan **efectivo**; `productos: null` = sin límite. El campo de texto `plan` que ya existe se mantiene por compatibilidad (la insignia lo usa) con el nombre legible del plan actual.
- `POST /api/v1/empresa/plan/solicitud` `{"plan":"CRECE"}` (solo ADMINISTRADOR): guarda `plan_solicitado` y la fecha; una segunda solicitud reemplaza la anterior; 400 si el plan no existe o es el plan actual. Bitácora.
- `PUT /api/v1/plataforma/empresas/{id}/plan` `{"plan":"CRECE","motivo":"…"}` (solo SUPER_ADMIN): cambia el plan guardado (se permite también en prueba: el efectivo sigue siendo PRO hasta que la prueba termine), limpia la solicitud, bitácora; 404 si la empresa no existe, 400 si el plan no existe. `EmpresaEnPlataforma` agrega `planSolicitado`.

### 4.6 Pantalla (modo *Operate*, skill impeccable, colores solo de `tokens.css`)
- `secciones.js`: `funcion` en `/importar` (IMPORTAR_PRECIOS), `/informes` (INFORMES), `/caja/domicilios` (DOMICILIOS), `/caja/encargos` (ENCARGOS), `/compras` (ORDENES_COMPRA). El rol se aplica primero (quien no ve la sección por rol no la ve, con o sin plan).
- Menú: la sección no incluida se muestra **con candado** (ícono + texto para lector «no incluida en tu plan»). Con el menú plegado, el candado va sobre el ícono.
- `/importar` e `/informes` sin función: pantalla «Disponible en el plan {X}» con una línea de qué hace la función y, para el administrador, botón «Ver planes» → `/mi-plan`; para el vendedor, «Pídele a tu administrador que mejore el plan».
- `/caja/domicilios`, `/caja/encargos` y `/compras` sin función: la página normal (para terminar lo pendiente) con un aviso arriba «Tu plan {X} no incluye crear nuevos {texto}. Puedes terminar los que ya tienes.»; en `/compras` el botón de nueva orden aparece con candado.
- Caja: la casilla «Domicilio» aparece deshabilitada con candado y «Disponible en el plan Crece» cuando no hay función.
- `/mi-plan` (nueva, ADMINISTRADOR, grupo Configuración, ícono existente): plan actual (y «en prueba gratuita: tienes todo el plan Pro hasta {fecha}» si aplica), uso («3 de 5 usuarios», «48 de 5.000 productos»), las tres tarjetas con los textos de `planes.js` y «Solicitar este plan» (no en el plan actual). Con solicitud pendiente: «Solicitaste el plan {X} el {fecha}. Quedará activo cuando lo confirmemos.» Sin pagos.
- Usuarios y Catálogo: línea fija «3 de 5 usuarios de tu plan» / «48 de 1.000 productos de tu plan» (sin línea si es sin límite); el 409 se muestra con su mensaje y un enlace a `/mi-plan`.
- Barra superior: la insignia muestra «Plan Emprende/Crece/Pro».
- Plataforma › Empresas: dato «Plan» con «Solicitó {X}» cuando haya solicitud, y acción «Cambiar plan» (selector de los tres + motivo). La prueba actual «no habla de planes ni de cobros» se reemplaza: habla de planes, nunca de cobros.

## 5. Restricciones
- TDD; `code-reviewer` antes de cada merge; merge `--no-ff` a develop. Java 25 + Spring Boot 4.1.2, Flyway, MySQL 8.0.16+ (CHECK se aplica), React 18 + Vite, Vitest, Playwright solo Chrome.
- `verificar_paquete` debe seguir en 0 fallos (la muestra y la entrega quedan en PRO).

## 6. Lo que queda al implementador
Nombres de clases de prueba, textos de una línea por función en la pantalla de candado, ícono de `/mi-plan` entre los existentes.

## 7. Decisiones del usuario
- Catálogo con código QR (Pro): no existe; se construye después y se queda en la landing (2026-12-12).
- «Soporte prioritario» (Pro) es solo texto de la landing.

## 8. Decisiones sobre la revisión EGM (orquestador)
- Fuente única → backend (`Plan`), con pruebas que fijan cifras en back y en `planes.js`. 
- Default EMPRENDE + CHECK + alta con `Plan` tipado (el texto libre rompía el CHECK).
- Sin filtro por ruta ni 409 al bajar de plan: solo se bloquea crear; lo pendiente se termina.
- Encargo sin función → error existente de existencia insuficiente.
- `FOR UPDATE` sobre la suscripción para los límites; `activar` cuenta solo si el usuario estaba inactivo.
- Se mantiene el flujo de solicitud (se le prometió al usuario); se quita `CATALOGO_QR` del enum.
