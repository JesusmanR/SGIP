# Impuesto al consumo (INC 8 %) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Que una empresa active el impuesto nacional al consumo (8 %), que sus productos sin regla propia lo lleven y que la venta, la cotización, la caja, el recibo, los PDF, el catálogo y el informe lo muestren aparte del IVA.

**Architecture:** El INC es un tipo más de `tipos_impuesto` (columna `clase`), activado por `empresa_config.responsable_inc`. `v_regla_iva` lo aplica como fila virtual entre las reglas específicas y la general. Cada línea guardada lleva `clase_impuesto`; la cabecera conserva `iva` como suma de todo el impuesto y agrega `inc` como la parte INC, así que ninguna columna generada cambia.

**Tech Stack:** Java 25 + Spring Boot 4.1.2 (JdbcClient), MySQL + Flyway, PDFBox 3, React 18 + Vite, Vitest, JUnit 5.

**Spec:** `docs/superpowers/specs/2026-12-14-impuesto-consumo-design.md`

## Global Constraints

- Migración única `backend/src/main/resources/db/migration/V57__impuesto_al_consumo.sql`, solo aditiva: nada se borra, ninguna columna generada se modifica.
- Código del tipo: `INC_8`; nombre «Impuesto al consumo 8 %»; clase `INC`; tratamiento `GRAVADO`; tarifa `0.0800`; fundamento «Arts. 512-1 num. 3 y 512-9 E.T.».
- Valores de clase: exactamente `"IVA"` y `"INC"` (Java `String`, JS string, SQL `ENUM('IVA','INC')`), por defecto `'IVA'`.
- Cabecera: `iva` = impuesto de todas las líneas; `inc` = la parte INC; el IVA que se muestra es `iva - inc`. Los DTO de salida (recibo, informe, cotización) entregan `iva` **ya sin el INC** e `inc` aparte.
- `responsable_inc` arranca en falso; con él apagado nada cambia para ninguna empresa.
- El impuesto de la línea: base después de repartir el descuento × tarifa, redondeo a peso HALF_UP (front: `mitadArriba`). El descuento va antes del impuesto.
- Rótulos: «Impuesto al consumo» (fila de totales), «INC» (por línea en el recibo), «INC 8 %» (por producto y en el PDF de cotización). Rótulos genéricos: «Precio (sin impuestos)», «Total con impuestos», «Se descuenta antes de los impuestos», «Vendido (con impuestos)», «Impuestos incluidos».
- Mensaje: «Clase de impuesto desconocida».
- Colores solo de `web/src/estilos/tokens.css`. TDD (rojo → verde). Commits Conventional en español con el trailer `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`. Nunca `--no-verify`. `git add` con rutas explícitas; nunca `docs/informe/*`, `SGIP_*`, `docs/mockups/svg/Logo-*`, `.superpowers/`.
- Verificación local: backend `cd backend && ./mvnw -q test -DexcludedGroups=conBase`; web `cd web && npx vitest run`, `node node_modules/eslint/bin/eslint.js src e2e`, `npm run build`. Las pruebas `conBase` (base real) solo corren en CI: escríbelas, compílalas (`./mvnw -q test-compile`) y repórtalas; el orquestador las ve en CI.
- Toda tarea que cambia un record o DTO de Java actualiza **todos** sus llamadores (producción y pruebas), estén o no listados en «Files»: la suite debe compilar y quedar en verde al final de cada tarea. Los componentes nuevos van donde lo dice el bloque Interfaces de cada tarea.
- No leer `application.yml`/`.env`, no usar MySQL local, no tocar el puerto 3306.

## Review Focus

1. Empresa **no** responsable de IVA que activa el INC: sus productos sin regla cobran 8 % (la vista vieja los dejaría en `NO_GRAVADO`). → Task 1, matriz.
2. Paridad caja ↔ servidor con líneas mezcladas y descuento: si difieren en un peso, el cobro con un clic falla. → Task 3 y Task 6, mismo caso numérico.
3. Venta mezclada: el recibo, el PDF y el informe muestran IVA 1.710 e INC 720, no IVA 2.430. → Task 4.
4. Cotización hecha antes de activar el INC y vendida después: se vende con la clase congelada (IVA). → Task 3.
5. INC apagado: las cuatro filas del ADR-0024 y las pruebas de presupuesto de la vista quedan idénticas. → Task 1.

Caso numérico compartido 2 (con residuo; lo calcula Task 3 con el algoritmo de `CalculoDeVenta.repartir`, lo deja en una constante comentada en su prueba y en su informe, y Task 6 copia las mismas cifras): línea 1 IVA 19 % precio 3.333, producto 11; línea 2 INC 8 % precio 3.333, producto 12; línea 3 IVA 19 % precio 3.334, producto 13; cantidad 1 cada una; descuento de la compra 1.000 en pesos.

Caso numérico compartido (Task 3 y Task 6): línea A, producto IVA 19 %, precio 10.000, cantidad 1; línea B, producto INC 8 %, precio 10.000, cantidad 1; descuento de la compra 2.000 en pesos. Esperado: descuento repartido 1.000 por línea; bases 9.000 y 9.000; impuesto A 1.710 (IVA), B 720 (INC); `subtotal` 20.000, `descuento` 2.000, `iva` 2.430 (todo), `inc` 720, `total` 20.430.

---

### Task 1: Esquema y vista (V57)

**Files:**
- Create: `backend/src/main/resources/db/migration/V57__impuesto_al_consumo.sql`
- Create: `backend/src/test/java/co/com/bspstore/sgip/datos/ImpuestoConsumoConBaseTest.java`
- Modify: `VentaEsquemaConBaseTest.java` y `CotizacionEsquemaConBaseTest.java` solo si alguna de sus aserciones enumera las columnas de `ventas`/`venta_items`/`cotizaciones`/`cotizacion_items` (las nuevas deben aparecer). Base de las vistas: `v_regla_iva` en V38:108, `v_precios_producto` en V36:176.

**Interfaces:**
- Produces: `tipos_impuesto.clase`; fila `INC_8`; `empresa_config.responsable_inc`; `venta_items.clase_impuesto`, `cotizacion_items.clase_impuesto`; `ventas.inc`, `cotizaciones.inc` con `CHECK (inc >= 0 AND inc <= iva)` (nombres `ck_ventas_inc`, `ck_cotizaciones_inc`); `v_regla_iva` con columnas nuevas `clase_impuesto`, `responsable_inc`; `v_precios_producto` con columna nueva `clase_impuesto` (todas las columnas existentes conservan nombre y orden; las nuevas van al final).

- [ ] **Step 1: Pruebas rojas** en `ImpuestoConsumoConBaseTest` (`@Tag("conBase")`, siguiendo el patrón de `PreciosPorEmpresaConBaseTest`): una prueba por fila de la tabla de la sección 5.2 del spec (11 filas), leyendo de `v_precios_producto` `tratamiento_iva`, `tarifa_contado`, `clase_impuesto`, `tributacion_sin_configurar` y `total_contado`. Ejemplos de aserción: fila «falso/verdadero/ninguna» → `clase_impuesto = 'INC'`, `tarifa_contado = 0.0800`, `total_contado = precio × 1,08`; fila «verdadero/verdadero/general IVA_19» → `'INC'`, `0.0800`; fila «verdadero/verdadero/categoría IVA_19» → `'IVA'`, `0.1900`. Más: `INC_8` sembrado con los valores de Global Constraints; insertar `ventas` con `inc > iva` viola `ck_ventas_inc`; una venta existente conserva `total` y `neto_a_recibir`.
- [ ] **Step 2:** `./mvnw -q test-compile` compila; las pruebas fallarían en CI (no hay V57).
- [ ] **Step 3: Escribir V57.** `ALTER TABLE ... ADD COLUMN` con `DEFAULT`; `INSERT` de `INC_8` (con `vigente_desde` igual al de los tipos existentes); `CREATE OR REPLACE VIEW v_regla_iva` con la forma fijada en la sección 5.2 del spec (`LATERAL` existente + `especifica`; `LEFT JOIN tipos_impuesto inc ON inc.codigo='INC_8' AND inc.activo AND ec.responsable_inc`; columnas por `CASE`; tarifa por «hay tipo efectivo» y no por `regla_iva_id`; cada clase activada por su interruptor); `CREATE OR REPLACE VIEW v_precios_producto` copiando la de V36 con `tributacion_sin_configurar` según «sin tipo efectivo» y `clase_impuesto` al final. Comentarios de cabecera en español como en V38.
- [ ] **Step 4:** `./mvnw -q test -DexcludedGroups=conBase` en verde (las pruebas de Java sin base no deben romperse).
- [ ] **Step 5: Commit** `test: matriz del impuesto al consumo en la vista` y `feat: V57 impuesto al consumo (clase, INC_8, interruptor y vista)`.

### Task 2: Configuración tributaria (backend)

**Files:**
- Modify: `datos/RepositorioConfiguracionTributaria.java` (SELECT de la configuración, l.41-44, lee `responsable_inc`; `guardarConfiguracion` y su UPSERT, l.59-96, lo escriben), `logica/ServicioConfiguracionTributaria.java` (valor por defecto de l.46 con `false`), `api/dto/ConfiguracionTributaria.java`, `api/dto/SolicitudConfiguracionTributaria.java`, `api/dto/TipoImpuestoNacional.java`, `api/dto/ReglaDeIva.java`, `datos/RepositorioConfiguracionTributaria.java`, `logica/ServicioConfiguracionTributaria.java`, `datos/RepositorioTributario.java` (selección de tipos de la plataforma)
- Test: `logica/ServicioConfiguracionTributariaTest.java`, `datos/RepositorioConfiguracionTributariaTest.java`, `api/ConfiguracionTributariaAutorizacionTest.java`, `logica/ServicioTributarioTest.java`

**Interfaces:**
- Produces: `ConfiguracionTributaria(..., boolean responsableInc)` (último componente); `SolicitudConfiguracionTributaria(..., Boolean responsableInc)` (último, **sin** `@NotNull`: `null` = conservar el valor guardado, para que el front actual y el e2e sigan funcionando hasta Task 5); `TipoImpuestoNacional(..., String clase)` (último); `ReglaDeIva(..., String clase)` (último). JSON: `responsableInc`, `clase`.

- [ ] **Step 1: Pruebas rojas:** guardar con `responsableInc=true` y releer → `true`; PUT sin `responsableInc` sobre una empresa con el INC activo → 200 y sigue activo (null conserva); el catálogo de la empresa y el de la plataforma incluyen `INC_8` con `clase = "INC"` e `IVA_19` con `clase = "IVA"`; crear una regla de categoría con `codigoImpuesto = "INC_8"` se acepta y el listado la devuelve con `clase = "INC"`.
- [ ] **Step 2:** verlas fallar (`./mvnw -q test -DexcludedGroups=conBase -Dtest=ServicioConfiguracionTributariaTest`).
- [ ] **Step 3:** agregar los campos; el UPSERT de `empresa_config` (línea ~64) incluye `responsable_inc`; las selecciones de tipos y reglas agregan `t.clase`/`ti.clase`.
- [ ] **Step 4:** suite sin base en verde.
- [ ] **Step 5: Commit** `test:` + `feat: interruptor y clase del impuesto al consumo en la configuración`.

### Task 3: Cálculo y registro de la venta y la cotización (backend)

**Files:**
- Modify: `logica/venta/LineaPedida.java`, `LineaCalculada.java`, `VentaCalculada.java`, `CalculoDeVenta.java`, `LineaVendible.java`, `datos/RepositorioVentas.java` (`PrecioVigente`, `insertarVenta`, `insertarLineas`, relectura 332-350), `logica/RegistradorDeVenta.java`, `logica/ServicioCotizaciones.java` (incl. `LineaCongelada`), `datos/RepositorioCotizaciones.java`
- Test: `logica/venta/CalculoDeVentaTest.java`, `LineaVendibleTest.java`, `datos/VentaConCotizacionConBaseTest.java`, nueva `datos/VentaConImpuestoConsumoConBaseTest.java`

**Interfaces:**
- Consumes: columnas de Task 1.
- Produces: `LineaPedida(Integer productoId, int cantidad, BigDecimal precioUnitario, BigDecimal tarifaIva, String tratamientoIva, String claseImpuesto, Descuento descuento)`; `LineaCalculada(..., String tratamientoIva, String claseImpuesto, BigDecimal iva, BigDecimal total)`; `VentaCalculada(List<LineaCalculada> lineas, BigDecimal subtotal, BigDecimal descuento, BigDecimal iva, BigDecimal inc, BigDecimal total, boolean tieneDescuento)`; `PrecioVigente(Integer productoId, BigDecimal precio, BigDecimal tarifa, String tratamiento, String clase)` leído con `COALESCE(clase_impuesto, 'IVA') AS clase` en la consulta de `RepositorioVentas` (l.102-113); los `new PrecioVigente(...)` a mano (`ServicioCotizaciones.java:407`, `RegistradorDeVenta.java:464`) pasan la clase. `LineaCongelada` lee `cotizacion_items.clase_impuesto` (NOT NULL, sin COALESCE). `LineaDeCotizacion` gana `claseImpuesto` y `claseImpuestoHoy` (al final, en ese orden; la de hoy sale de la vista igual que `tarifaIvaHoy`). Toda la parte de cotización (incl. `ServicioCotizaciones.java:407-415` y `LineaDeCotizacion`) se hace aquí, no en Task 4.

- [ ] **Step 1: Pruebas rojas:** `CalculoDeVentaTest.ventaMezcladaSeparaElImpuestoAlConsumo` con el caso numérico compartido (aserciones exactas: líneas 1.710/IVA y 720/INC, `iva` 2.430, `inc` 720, `total` 20.430) y `ventaMezcladaConResiduo` con el caso compartido 2 (cifras calculadas a mano desde `repartir`, escritas como constantes); el rojo puede ser de compilación (los records aún no tienen los componentes) y eso vale; `claseDesconocidaSeRechaza` (`"ICA"` → `IllegalArgumentException` con «Clase de impuesto desconocida»); `lineaIncSeGuardaGravada` (tratamiento guardado `GRAVADO`). conBase: venta registrada con el caso compartido → `ventas.iva=2430`, `ventas.inc=720`, `ventas.total=20430`, líneas con `clase_impuesto` IVA/INC; devolución de la línea INC devuelve 9.720; cotización creada con la empresa sin INC, se activa `responsable_inc`, se convierte → la línea vende con clase `IVA` y su tarifa cotizada.
- [ ] **Step 2:** verlas fallar.
- [ ] **Step 3:** implementar; `inc` suma el impuesto de las líneas `INC`; total sin cambiar de fórmula; `null` en `claseImpuesto` se trata como `"IVA"` solo al leer de la vista (`COALESCE` en SQL), nunca en el cálculo.
- [ ] **Step 4:** suite sin base en verde; `test-compile` en verde.
- [ ] **Step 5: Commit** `test:` + `feat: la venta y la cotización guardan la clase del impuesto y el INC`.

### Task 4: Salidas del backend (recibo, PDF, informe, catálogo)

**Files:**
- Modify: `api/dto/Recibo.java`, `datos/RepositorioRecibos.java`, `logica/ServicioRecibos.java`, `logica/ReciboPdf.java`, `api/dto/CotizacionDetalle.java`, `logica/CotizacionPdf.java`, `logica/ServicioCajaProductos.java` (l.128), `api/dto/InformeVentas.java`, `datos/RepositorioInformeVentas.java`, `logica/informes/ServicioInformeVentas.java`, `datos/ConsultaCatalogo.java`, `api/dto/ProductoEnCatalogo.java`, `api/dto/ProductoParaCaja.java`, `api/dto/ProductoParaVenta.java` (l.49). La vitrina pública **no** cambia de DTO: muestra el precio final y no rotula impuestos por producto.
- Test: `ServicioRecibosTest`, `ReciboPdfTest`, `CotizacionPdfTest`, `RecibosConBaseTest`, `InformeVentasConBaseTest`, `InformeVentasControladorTest`; y para compilar: `AutorizacionPorRolTest`, `CajaProductosAutorizacionTest`, `ProductoControladorTest`, `ProductoListaControladorTest`, `ServicioCajaProductosTest`, `RecibosAutorizacionTest`, `CotizacionesControladorTest`, `CajaRolesTest`, `VentasAutorizacionTest`, `EmpresaConBaseTest` (y cualquier otro llamador que el compilador señale)

**Interfaces:**
- Produces (JSON para Tasks 5-6): `Recibo` gana `inc` justo después de `iva` (`iva` ya sin INC; `null` cuando la fila no se muestra, como hoy); `LineaDeRecibo` gana `claseImpuesto` al final; `CotizacionDetalle` gana `inc` justo después de `iva` (mismo criterio); `InformeVentas.Totales` y `Fila` ganan `inc` justo después de `iva`; `ProductoEnCatalogo`, `ProductoParaCaja` y `ProductoParaVenta` ganan `claseImpuesto` al final.

- [ ] **Step 1: Pruebas rojas:** recibo del caso compartido → `iva` 1.710, `inc` 720, líneas con su clase; recibo sin INC → `inc` `null` y `iva` como hoy; texto del PDF contiene «· INC $720» e «Impuesto al consumo» y «IVA» con 1.710; PDF de cotización con renglones «IVA 19 %» e «INC 8 %»; informe → `iva` 1.710, `inc` 720, `vendido` 20.430; Excel con columna «Impuesto al consumo»; `ProductoParaCaja` de un producto INC trae `claseImpuesto = "INC"`.
- [ ] **Step 2:** verlas fallar.
- [ ] **Step 3:** el informe separa `valor_iva` con `CASE WHEN i.clase_impuesto = 'INC'`; `vendido` y `neto` suman `iva + inc`; el recibo arma `iva - inc` en el servicio; la fila IVA sigue la regla de hoy aplicada a `iva - inc`.
- [ ] **Step 4:** suite sin base en verde.
- [ ] **Step 5: Commit** `test:` + `feat: el recibo, los PDF, el informe y el catálogo muestran el impuesto al consumo`.

### Task 5: Configuración en el front

**Files:**
- Modify: `web/src/paginas/impuestos/Configuracion.jsx`, `FormularioReglaIva.jsx`, `CatalogoImpuestos.jsx`, `ReglasIva.jsx`, `tributos.js`, `web/src/servicios/api/impuestos.js`, `web/src/paginas/plataforma-tributario/SeccionImpuestos.jsx`
- Test: `paginas/impuestos/impuestos.prueba.jsx`, `servicios/api/impuestos.prueba.js`, `paginas/plataforma-tributario/tributario.prueba.jsx`

**Interfaces:**
- Consumes: `responsableInc`, `clase` (Task 2).

- [ ] **Step 1: Pruebas rojas:** la pregunta «¿Tu negocio cobra impuesto al consumo (8 %)?» aparece con la explicación del spec 5.5 y viaja como `responsableInc` en el PUT; al activarla se ve el aviso «Todos tus productos llevarán el 8 %…»; con una regla general de IVA vigente se ve además «Tu regla general de IVA dejará de aplicarse…»; en el formulario de reglas, elegir `INC_8` con el interruptor apagado muestra «Tu negocio no cobra este impuesto; la regla se guardará pero no se aplicará hasta que lo actives.» y no bloquea el envío; la lista de la plataforma muestra `INC_8` con su clase.
- [ ] **Step 2:** verlas fallar (`npx vitest run src/paginas/impuestos`).
- [ ] **Step 3:** implementar con los componentes y tokens existentes (skill `impeccable`, modo Operate; leer su `reference/craft-floor.md` antes de editar UI).
- [ ] **Step 4:** vitest completo, eslint y build en verde.
- [ ] **Step 5: Commit** `test:` + `feat: interruptor del impuesto al consumo en Impuestos`.

### Task 6: Caja, cotizaciones, recibo, informe y catálogo en el front

**Files:**
- Modify: `web/src/paginas/caja/calculo.js` (devuelve también `claseImpuesto` e `inc` por línea), `venta.js` (incl. `lineasParaVista` l.54 y la rama de precio de hoy l.143/182, que usa `claseImpuestoHoy`), `Caja.jsx` (l.179), `ayuda.js` (su réplica del cálculo, l.20-100, sigue la misma regla), `Cobro.jsx`, `Carrito.jsx`, `ReciboImprimible.jsx`, `Domicilios.jsx`, `web/src/paginas/cotizaciones/DetalleCotizacion.jsx`, `NuevaCotizacion.jsx`, `web/src/paginas/informes/InformeVentas.jsx`, `web/src/paginas/catalogo/PrecioAnotado.jsx`, `web/src/paginas/publico/Vitrina.jsx` (solo el texto genérico «IVA incluido» → «Impuestos incluidos», l.25), y las fábricas de `web/src/prueba/` que arman recibos, informes, productos o cotizaciones (`productos.js`, `panel.js` y las que `grep -l "iva" web/src/prueba` devuelva)
- Test: `calculo.prueba.js`, `venta.prueba.js`, `Cobro.prueba.jsx`, `ReciboImprimible.prueba.jsx`, `informes.prueba.jsx`, pruebas de cotizaciones, catálogo y vitrina

**Interfaces:**
- Consumes: JSON de Task 4.
- Produces: `calcularVistaPrevia(lineas, descuentoTotal)` acepta `claseImpuesto` por línea y devuelve también `inc`; `iva` sigue siendo todo el impuesto, igual que el servidor.

- [ ] **Step 1: Pruebas rojas:** `calculo.prueba.js` con los dos casos numéricos compartidos y las mismas cifras de Task 3 (léelas de su prueba `CalculoDeVentaTest`); `Cobro` muestra «IVA» 1.710 e «Impuesto al consumo» 720 y no muestra la fila INC cuando `inc` es 0; el cobro con un clic del caso compartido agrega un pago de 20.430; `ReciboImprimible` muestra «· INC $720» y la fila «Impuesto al consumo»; el informe muestra la columna y el indicador «Impuesto al consumo» y «Vendido (con impuestos)»; los rótulos genéricos de Global Constraints reemplazan a los viejos; `PrecioAnotado` de un producto INC dice «INC 8 %».
- [ ] **Step 2:** verlas fallar.
- [ ] **Step 3:** implementar; `venta.js` lleva `claseImpuesto` desde `ProductoParaCaja` hasta `calcularVistaPrevia`.
- [ ] **Step 4:** vitest completo, eslint, build y `node node_modules/@playwright/test/cli.js test --list` sin errores de sintaxis.
- [ ] **Step 5: Commit** `test:` + `feat: la caja, el recibo, las cotizaciones y el informe muestran el impuesto al consumo`.

### Task 7: Documentación

**Files:**
- Create: `docs/decisiones/ADR-0038-el-impuesto-al-consumo-es-un-tipo-mas.md`
- Modify: `docs/api.md`, `docs/diccionario-de-datos.md`, `docs/manual-de-usuario/` (impuestos y recibo), `docs/manual-tecnico.md`, cabecera de enmienda en ADR-0016 y ADR-0024 («Enmendado por el ADR-0038»)

- [ ] **Step 1:** ADR-0038 con contexto, decisión (clase, fila virtual, precedencia, `iva` = todo el impuesto e `inc` su parte, sin límite por plan), consecuencias y lo que no resuelve (propina, otros INC). Diccionario: significado de `iva`, `valor_iva`, `tarifa_iva`, `inc`, `clase_impuesto`, `responsable_inc`. API: campos nuevos. Manual de usuario en lenguaje sencillo.
- [ ] **Step 2:** `grep` de los nombres nuevos en los documentos para comprobar que están todos.
- [ ] **Step 3: Commit** `docs: impuesto al consumo (ADR-0038, API, diccionario y manuales)`.
