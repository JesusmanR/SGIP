# Etapa 2 del diseño según el modelo: el panel — plan de implementación

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** que el panel del administrador se vea como el del modelo: saludo, gráfica de ventas de 6 meses, anillo del inventario y actividad reciente, conservando lo que ya muestra.

**Architecture:** tres piezas nuevas e independientes (`GraficoVentas`, `AnilloInventario`, `ActividadReciente`). Cada una pide sus propios datos y maneja su propio error, así que una falla no tumba el panel. Dos servicios puros (`ventasPorMes.js` y `saludo.js`) más un helper de fechas cargan con la lógica comprobable. Al final, `Panel.jsx` las acomoda en la rejilla del modelo.

**Tech Stack:** React 18 + Vite (JavaScript), Vitest + Testing Library. Las gráficas son SVG a mano, sin librerías.

**Spec:** `docs/superpowers/specs/2026-12-12-diseno-segun-modelo-design.md`: Etapa 2, R4, R5, R6, R12 y R13. La etapa 1 ya está en `develop` (íconos, tonos, `ResumenCifras` con ícono y modo oscuro).

## Global Constraints

- **Colores:** solo desde `web/src/estilos/tokens.css`. Un tono nuevo se agrega allí con nombre y con su valor en el bloque oscuro `:root[data-tema="oscuro"]`. Ninguna hoja CSS fuera de `tokens.css` lleva hex ni `rgb(` (`colores.prueba.js`). Los SVG usan `currentColor` o `var(--…)`, nunca un color escrito.
- **Gráficas:** se sigue la skill `dataviz`.
  - Línea de 2 px, sin eje doble y con la rejilla en segundo plano.
  - Cada gráfica trae su versión en texto para lectores de pantalla: una tabla oculta a la vista o un `aria-label` con todas las cifras.
  - La identidad nunca va solo por color: la leyenda lleva texto y porcentaje.
  - Toda marca de color contra `--tarjeta` cumple 3:1 en los dos temas. Se agregan esos pares a `tokens.prueba.js`.
- **Sin dependencias npm ni Maven nuevas. Sin endpoints nuevos** (R6).
- **Íconos:** solo los de `NOMBRES_ICONO` (`web/src/componentes/comun/Icono.jsx`). Si falta uno, se agrega allí con su prueba, en el mismo estilo de trazo.
- **Accesibilidad:** cada sección es un `<section>` con un encabezado `<h2>`. Un botón de solo ícono lleva `aria-label` y mide al menos 44 px.
- **Reglas de estilo:** se respetan las de `web/src/estilos/*.prueba.js`. Toda hoja CSS nueva entra en la lista de `pantallas.prueba.js`. Las clases compartidas van en `comun.css`.
- **Pruebas:** TDD. Primero se ve fallar la prueba y después se implementa. Las pruebas existentes de `Panel` se actualizan, nunca se borran.
- **Referencia visual (solo lectura, nunca se ejecuta):**
  - `.superpowers/referencia/modelo/src/App.tsx`, líneas 1002-1204 (`Dashboard`).
  - `.superpowers/referencia/modelo/src/index.css`: `.dashboard-grid`, `.sales-panel`, `.chart*`, `.stock-panel`, `.donut*`, `.legend`, `.recent-panel`, `.activity*`, `.page-head`.
- **Comandos:** desde `C:/dev/SGIP-diseno/web`, donde el enlace `node_modules` ya existe; si falta, se crea con `cmd //c "mklink /J node_modules C:\\dev\\SGIP\\web\\node_modules"`.
  - Pruebas: `npx vitest run`.
  - Lint: `node node_modules/eslint/bin/eslint.js src e2e`.
  - Nunca se ejecuta `database/verificar_sql_del_backend.py` ni se toca MySQL.
- **Archivos de git:** nunca se agregan `docs/informe/*`, `SGIP_*.docx|pdf`, `docs/mockups/svg/Logo-*`, `.superpowers/` ni `node_modules`. Siempre `git add` con rutas explícitas. Cada commit termina con `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.

## Review Focus

1. **Empresa nueva, sin ventas ni movimientos:** la gráfica dice «Todavía no hay ventas en estos meses», el anillo dice «Aún no hay referencias» y la actividad dice «Todavía no hay movimientos», sin un 0 % dividido por cero ni `NaN`. Lo cubren las pruebas de las Tareas 2, 3 y 4.
2. **Una de las 6 llamadas de ventas falla:** la gráfica muestra «No se pudo cargar» con «Reintentar», y el resto del panel sigue igual. Lo cubren las Tareas 1, 2 y 5.
3. **Inicio de mes:** el día 1, el mes actual va del 1 a hoy, y el anterior termina el último día real del mes, febrero incluido. Lo cubre la Tarea 1.
4. **Hora del saludo en los bordes:** a las 11:59 dice «Buenos días», a las 12:00 «Buenas tardes», a las 19:00 «Buenas noches» y a las 04:59 «Buenas noches». Si no hay nombre en la sesión, el saludo queda sin coma ni nombre. Lo cubre la Tarea 1.
5. **Cifras incoherentes del servidor** (críticas + agotadas > activas): «disponible» nunca es negativo, sino que se acota a 0. Lo cubre la Tarea 3.

---

### Task 1: Servicios de saludo, meses y ventas por mes

**Files:**
- Create: `web/src/servicios/saludo.js`, `web/src/servicios/saludo.prueba.js`
- Create: `web/src/servicios/ventasPorMes.js`, `web/src/servicios/ventasPorMes.prueba.js`
- Modify: `web/src/servicios/fechas.js` y su prueba (agregar `haceCuanto`)

**Interfaces:**
- Consumes: `api.informe(nombre, filtros)` de `web/src/servicios/api.js`, que devuelve `{ totales: { neto } }`, y `hoyISO(ahora)` de `fechas.js`.
- Produces:
  - `saludoSegunHora(ahora: Date, nombre?: string): string`. Da «Buenos días, Ana», o «Buenas tardes» sin nombre. Usa solo el primer nombre (`'Ana María Ruiz'` → `'Ana'`).
  - `mesesHastaHoy(cuantos = 6, ahora = new Date()): Array<{ clave: 'YYYY-MM', etiqueta: string, desde: 'YYYY-MM-DD', hasta: 'YYYY-MM-DD' }>`.
    - Del más viejo al más nuevo. La etiqueta es el mes corto en español sin punto («jul», «ago»…).
    - El último mes termina hoy.
  - `cargarVentasPorMes(ahora = new Date(), pedir = api.informe): Promise<Array<{ clave, etiqueta, neto: number }>>`.
    - Lanza exactamente 6 llamadas en paralelo, `pedir('ventas-netas', { desde, hasta })`.
    - Si una falla, la promesa se rechaza (R4).
  - `haceCuanto(iso: string, ahora = new Date()): string`. Devuelve «Hace un momento» (< 1 min), «Hace 12 min», «Hace 3 h», «Ayer» o, desde 2 días, `fechaCorta(iso)`.

- [ ] **Step 1: Pruebas en rojo.**
  - `saludo`: los bordes del Review Focus 4 (11:59, 12:00, 18:59, 19:00, 04:59, 05:00); el primer nombre; sin nombre no hay coma.
  - `mesesHastaHoy`:
    - con `ahora = 2026-12-12`, da 6 meses `2026-07`…`2026-12`, el último con `hasta: '2026-12-12'` y julio con `desde: '2026-07-01'` y `hasta: '2026-07-31'`;
    - con `ahora = 2026-03-01`, febrero termina el `2026-02-28` y marzo va del `2026-03-01` al `2026-03-01`;
    - con `ahora = 2027-01-05`, la serie cruza el año (`2026-08`…`2027-01`).
  - `cargarVentasPorMes`:
    - con un `pedir` falso, se llama exactamente 6 veces con `'ventas-netas'` y los rangos correctos, y se devuelve `neto` por mes en orden;
    - si una llamada se rechaza, la promesa se rechaza.
  - `haceCuanto`: los cinco tramos.
- [ ] **Step 2:** `npx vitest run src/servicios` y confirmar que fallan porque los módulos no existen.
- [ ] **Step 3:** Implementar según el ajuste B1 (fechas en hora de Bogotá).
- [ ] **Step 4:** Suite completa y lint en verde.
- [ ] **Step 5:** Commit `feat: saludo según la hora y ventas netas de los últimos 6 meses`.

### Task 2: Gráfica de ventas (`GraficoVentas`)

**Files:**
- Create: `web/src/componentes/GraficoVentas.jsx`, `web/src/componentes/GraficoVentas.prueba.jsx`
- Create: `web/src/estilos/graficas.css`, agregada a `pantallas.prueba.js`
- Modify: `web/src/estilos/tokens.css` y `tokens.prueba.js`, solo si hace falta un token de relleno de área (p. ej. `--grafica-area`, con su valor oscuro)

**Interfaces:**
- Consumes: `cargarVentasPorMes` (Tarea 1) y `pesosAbreviados` y `PESOS` de `formato.js`.
- Produces:
  - `export default function GraficoVentas({ cargar = cargarVentasPorMes })`: una `<section aria-labelledby>` con `<h2>Rendimiento de ventas</h2>` y `<p>Ventas netas de los últimos 6 meses</p>`.
  - Arriba va el resumen: el total de los 6 meses con `pesosAbreviados` y debajo el valor exacto.
  - El SVG lleva área y línea con `viewBox` fijo y `preserveAspectRatio="none"`, el eje Y con 4 marcas redondeadas y las etiquetas de mes abajo.
  - Al pasar el ratón o el foco por un mes, sale un tooltip con el mes y `PESOS.format(neto)`. Cada mes es un objetivo enfocable o, en su lugar, se expone la tabla oculta.

- [ ] **Step 1: Pruebas en rojo**, con `cargar` falso:
  - cargando: se ve un esqueleto con `aria-busy="true"`;
  - con datos: el título, el total, las 6 etiquetas de mes y una tabla accesible (`getByRole('table', { name: /ventas por mes/i })`) con 6 filas de mes y neto;
  - todo en 0: el texto «Todavía no hay ventas en estos meses» y no se dibuja la línea;
  - `cargar` rechaza: «No se pudo cargar» y un botón «Reintentar» que vuelve a llamar a `cargar`;
  - un neto negativo (más devoluciones que ventas): el eje incluye el 0 y la línea no se sale del `viewBox`.
- [ ] **Step 2:** Confirmar el rojo.
- [ ] **Step 3:** Implementar. La línea usa `--acento` y el área un relleno de `--acento` con opacidad baja, vía token. Las clases van en `graficas.css`.
- [ ] **Step 4:** Suite completa y lint en verde.
- [ ] **Step 5:** Commit `feat: gráfica de ventas netas de los últimos 6 meses`.

### Task 3: Anillo del inventario (`AnilloInventario`)

**Files:**
- Create: `web/src/componentes/AnilloInventario.jsx`, `web/src/componentes/AnilloInventario.prueba.jsx`
- Modify: `web/src/estilos/graficas.css`, y tokens con su prueba de contraste si hace falta un tono para «agotado»

**Interfaces:**
- Consumes: `cifras` de `api.panel()`, ya cargado por `Panel`: `{ referenciasActivas, enExistenciaCritica, agotadas }`.
- Produces: `export default function AnilloInventario({ cifras })`.
  - Una `<section>` con `<h2>Estado del inventario</h2>` y `<p>Referencias según su existencia</p>`.
  - Un anillo SVG con tres arcos. Disponible va en `--acento`, existencia baja en `--tono-naranja-trazo` y agotado en un tono neutro que cumpla 3:1, separados por un hueco de 2 px.
  - En el centro, `referenciasActivas` con el rótulo «Referencias».
  - La leyenda lleva el punto, el texto y el porcentaje entero.
  - Abajo, el enlace «Ver inventario completo» a `/catalogo`.

- [ ] **Step 1: Pruebas en rojo:**
  - con `{10, 2, 1}`, la leyenda dice «Disponible 70 %», «Existencia baja 20 %» y «Agotado 10 %»;
  - el SVG tiene `role="img"` y un `aria-label` con las tres cifras;
  - con `{0, 0, 0}`, dice «Aún no hay referencias», no hay arcos ni `NaN`;
  - con `{5, 4, 3}`, que es incoherente, disponible queda en 0 y no es negativo;
  - el redondeo nunca suma más de 100.
- [ ] **Step 2:** Confirmar el rojo.
- [ ] **Step 3:** Implementar. El cálculo puro `partesDelInventario(cifras)` va exportado desde el mismo archivo y se prueba aparte.
- [ ] **Step 4:** Suite completa y lint en verde.
- [ ] **Step 5:** Commit `feat: anillo del estado del inventario`.

### Task 4: Actividad reciente (`ActividadReciente`)

**Files:**
- Create: `web/src/componentes/ActividadReciente.jsx`, `web/src/componentes/ActividadReciente.prueba.jsx`
- Modify: `web/src/estilos/graficas.css`, o `panel.css` si encaja mejor

**Interfaces:**
- Consumes:
  - `apiInventario.movimientos(limite)` de `web/src/servicios/api/inventario.js`, que devuelve `MovimientoDeInventario[]` con `{ movimientoId, producto, tipo, existenciaAnterior, existenciaPosterior, fecha }`;
  - `tipoDe`, `variacion`, `conSigno` y `unidades` de `web/src/paginas/inventario/movimientos.js`;
  - `haceCuanto` (Tarea 1).
- Produces: `export default function ActividadReciente({ cargar = () => apiInventario.movimientos(8) })`.
  - Una `<section>` con `<h2>Actividad reciente</h2>`, `<p>Últimos movimientos registrados</p>` y el enlace «Ver todos» a `/inventario`.
  - Una lista `<ul>` de hasta 8 movimientos. Cada uno lleva:
    - la ficha de ícono por tipo (`aria-hidden`): INGRESO→`box` verde, EGRESO→`cart` naranja, DEVOLUCION→`return` azul, AJUSTE→`swap` morado;
    - el título, que es `tipoDe(tipo).texto`;
    - la línea `producto · conSigno(variacion) unidades`;
    - un `<time dateTime={fecha}>` con `haceCuanto`.

- [ ] **Step 1: Pruebas en rojo:**
  - pide exactamente 8;
  - pinta título, producto, «+24 unidades» y «Hace 12 min» con un reloj fijo;
  - con una lista vacía, «Todavía no hay movimientos»;
  - si `cargar` rechaza, «No se pudo cargar» y «Reintentar»;
  - un tipo desconocido cae en la ficha morada con el texto crudo del tipo, sin romperse.
- [ ] **Step 2:** Confirmar el rojo.
- [ ] **Step 3:** Implementar.
- [ ] **Step 4:** Suite completa y lint en verde.
- [ ] **Step 5:** Commit `feat: actividad reciente del inventario en el panel`.

### Task 5: El panel con la rejilla del modelo

**Files:**
- Modify: `web/src/paginas/Panel.jsx`, `web/src/estilos/panel.css` y la prueba existente del panel (búscala con `grep -rl "Panel" web/src/paginas --include=*.prueba.jsx`)

**Interfaces:**
- Consumes:
  - `saludoSegunHora` (Tarea 1);
  - `GraficoVentas`, `AnilloInventario` y `ActividadReciente` (Tareas 2-4);
  - `leerSesion()?.nombre` de `sesion.js`;
  - `EncabezadoPagina({ etiqueta, titulo, subtitulo, acciones })`.
- Produces: el panel en este orden.
  1. Encabezado con `etiqueta="Resumen general"`, `titulo={saludoSegunHora(new Date(), nombre)}` y `subtitulo="Esto es lo que está pasando con tu negocio hoy."`.
  2. El aviso de catálogo vacío, sin cambios.
  3. Las 4 tarjetas de cifras, sin cambios.
  4. El aviso de unidades pendientes, sin cambios.
  5. Una fila con `GraficoVentas` (2/3) y `AnilloInventario` (1/3). En pantallas angostas va apilada.
  6. La rejilla actual: existencia crítica y última carga de precios.
  7. El movimiento de inventario, con la gráfica de barras de hoy (R5).
  8. `ActividadReciente`.
  - El esqueleto de carga se actualiza para reservar la nueva fila.
  - El vendedor sigue sin panel (spec: «si el vendedor hoy entra directo a la caja, sigue así»).

- [ ] **Step 1: Pruebas en rojo** en la prueba del panel:
  - el `h1` es el saludo con el primer nombre de la sesión simulada;
  - existen los encabezados «Rendimiento de ventas», «Estado del inventario», «Actividad reciente», «Existencia crítica» y «Movimiento de inventario»;
  - si el informe de ventas falla, las tarjetas y «Existencia crítica» siguen visibles y solo la gráfica dice «No se pudo cargar».
- [ ] **Step 2:** Confirmar el rojo.
- [ ] **Step 3:** Implementar. La rejilla va en `panel.css` y usa `--radio-panel` y `--sombra-panel`.
- [ ] **Step 4:** Suite completa y lint en verde.
- [ ] **Step 5:** Commit `feat: panel con saludo, ventas, anillo y actividad como el modelo`.

### Task 6: Verificación y cierre (lo hace el orquestador)

- [ ] Capturas del panel y de `/informes` en claro y oscuro, a 1440 y 390, con datos de la muestra y con una empresa vacía si se puede. Se comparan con la captura 06 del modelo usando la skill `impeccable` (modo Operate). Si los informes desentonan, se arreglan solo con CSS.
- [ ] `verificar_paquete` completo con 0 fallos.
- [ ] Revisión final de toda la rama (opus) y una ronda de arreglos si hace falta.
- [ ] Push, CI en verde, merge `--no-ff` a `develop` y actualización de la muestra.

---

## Ajustes tras la revisión de preparación (mandan sobre lo de arriba)

- **B1 Zona horaria: todo en hora de Bogotá**, igual que el servidor (`Hoy.de(reloj)`) y que `fechas.js`.
  - `mesesHastaHoy` parte de `hoyISO(ahora)` y arma los rangos con aritmética de cadenas `YYYY-MM-DD` (`sumarDias` y el último día del mes calculado), sin `Date` local.
  - `saludoSegunHora` usa la hora de Bogotá: `new Date(ahora.getTime() - 5h).getUTCHours()`. Se reutiliza el desfase de `fechas.js`, exportando un helper `horaEnBogota(ahora)` si hace falta.
  - Las pruebas pasan instantes explícitos con zona, por ejemplo `new Date('2026-12-12T15:00:00Z')`, que son las 10:00 en Bogotá. Así no dependen de la zona de la máquina.
- **B2 `haceCuanto` va en `formato.js`, no en `fechas.js`**, para no crear un ciclo de imports, porque `formato.js` ya importa de `fechas.js`.
  - La `fecha` del servidor es un `LocalDateTime` de Bogotá sin zona. `haceCuanto` la interpreta como hora de Bogotá (le agrega `-05:00` antes de parsear) y compara con `ahora`.
  - «Ayer» significa el día anterior en Bogotá.
- **B3 Pruebas existentes del panel** (`web/src/paginas/Panel.prueba.jsx`), dentro del Step 1 de la Tarea 5:
  - El mock de `api` suma `informe: vi.fn()`, que resuelve unas ventas mínimas, y se mockea `apiInventario.movimientos` de `servicios/api/inventario.js`.
  - El `h1` es el saludo solo con datos cargados. En el esqueleto, el error y el 403, el `h1` sigue siendo «Panel». Por eso las pruebas de las líneas ~332 y ~335-339 se ajustan a eso y no se borran.
  - La prueba de la línea ~366 (`/ventas del mes|caja|reporte/i`) se revisa. Si choca con «Rendimiento de ventas», se acota a lo que de verdad protege (que no aparezcan accesos de la caja) y se documenta por qué.
- **B4 El texto de unidades** de cada actividad es `` `${conSigno(v)} ${Math.abs(v) === 1 ? 'unidad' : 'unidades'}` ``, con `v = variacion(m)`. No se usa `unidades()`, que no lleva signo.
- **B5 Hojas y clases.**
  - `GraficoVentas`, `AnilloInventario` y `ActividadReciente` importan `../estilos/graficas.css`. Sus clases llevan los prefijos `grafico-`, `anillo-` y `actividad-`.
  - La rejilla nueva del panel, `.panel-fila-principal`, va en `panel.css`.
  - `graficas.css` entra en la lista `hojas` de `pantallas.prueba.js`.
- **B6 Datos de cada componente.**
  - `GraficoVentas` y `ActividadReciente` usan `useDatos(cargar)` de `hooks/useDatos.js`. «Reintentar» llama a `recargar`.
  - `Panel` los monta sin pasar `cargar`, porque usan su valor por omisión.
  - `AnilloInventario` no pide nada: recibe `cifras`.
- **B7 Escala de la gráfica.**
  - `min = Math.min(0, ...netos)` y `max = Math.max(...netos)`. Si `max === min`, se usa `max = min + 1`.
  - `y = alto - (neto - min) / (max - min) * alto`.
  - La prueba del neto negativo mira que todas las coordenadas `y` del atributo `d` estén entre 0 y el alto del `viewBox`.
- **B8 Versión accesible:** una tabla `oculto-visualmente`, con `caption` «Ventas por mes», más un `<title>` en cada punto con el mes y el valor. No hay tooltip propio en esta etapa.
- **B9 Tokens.**
  - «Agotado» usa `--neutro`, que ya existe en los dos temas.
  - El área usa un token nuevo, `--grafica-area`: en claro, `--acento` al 18 % ya resuelto en hex con alfa (#6C54DF2E); en oscuro, #A594FF33. Va en los tres bloques (claro, oscuro e impresión).
  - Los pares de 3:1 contra `--tarjeta` que se agregan a `tokens.prueba.js` son `acento`, `tono-naranja-trazo` y `neutro`. El área es relleno decorativo y no exige contraste.
- **B10 Las llamadas de ventas** llevan `{ desde, hasta, tamano: 1 }` para no traer una página de filas que no se usa. Si el servidor no acepta `tamano: 1`, se quita y se anota.
- **B11 Porcentajes del anillo:** redondeo por el método del mayor resto, de modo que la suma de los enteros sea exactamente 100 cuando hay referencias. Con `{10, 2, 1}` da 70/20/10, y la prueba lo fija.
- **B12** R12 (`ResumenCifras` con ícono) ya está en `Panel.jsx` desde la etapa 1. El modo oscuro aquí solo exige tokens en los tres bloques.
