# Diseño nuevo en el resto de pantallas: plan de implementación

> **Para agentes:** REQUIRED SUB-SKILL: superpowers:subagent-driven-development (un implementador por tarea, revisión por tarea, revisión final por rama). Interfaz: skill `impeccable`, modo Operate. Pasos con casillas (`- [ ]`).

**Objetivo:** que las pantallas de uso diario de la web de SGIP sigan el diseño nuevo de Figma con piezas comunes únicas, sin perder nada de lo que hacen hoy.

**Arquitectura:** primero una rama de piezas comunes (`feat/piezas-comunes`) que se une a `develop`; luego ramas de pantalla en paralelo (máximo tres, cada una en su worktree `C:/dev/SGIP-<slug>`), que solo consumen las piezas.

**Tecnología:** React 18.3.1, Vite, Vitest + Testing Library, CSS propio (`web/src/estilos/`).

**Spec:** `docs/superpowers/specs/2026-11-29-diseno-nuevo-pantallas-design.md` (revisión 2). Los contratos de las piezas están en su tabla «Piezas comunes»; este plan no los repite.

## Restricciones globales

- Colores solo de `web/src/estilos/tokens.css`; si falta uno se agrega allí (contraste ≥ 4,5:1).
- Sin cambios de backend, `App.jsx`, `secciones.js`, rutas, permisos ni lógica de negocio.
- Ninguna pantalla pierde campos, acciones, atajos, foco, anotaciones de precio (RF-32), alertas del administrador ni la impresión del recibo.
- El vendedor nunca ve costo, proveedores, kárdex ni márgenes.
- Sin cifras ni botones que la API no respalde (regla de cifras del spec).
- TDD: prueba en rojo primero; las pruebas que cambian por clases o textos se actualizan con la razón en el commit, nunca se borran.
- Lo que migra a `comun.css` se borra de su hoja de origen en el mismo commit; toda hoja de pantalla tocada entra en la lista `hojas` de `web/src/estilos/pantallas.prueba.js`.
- Cada pantalla tocada: carga, vacío, error con reintento, sin permiso; 390 px sin desplazamiento horizontal.
- Verificación de cada tarea: `cd web && npm run test && npx eslint . && npm run build` en verde; búsqueda `grep -rnE "#[0-9a-fA-F]{3,8}\b|rgb\(" web/src --include=*.css --include=*.jsx | grep -v tokens.css` sin resultados nuevos.
- Si una hoja recién añadida a `hojas` falla porque su clase aparece en un `.jsx` que no la importa, se **renombra la clase con prefijo de sección**; no se amplía `homonimos` (salvo palabras de prosa).
- Las pruebas que buscan la clase base `insignia`, `cifra-valor` o los textos visibles siguen valiendo: las piezas conservan esas clases.
- `git add` con rutas explícitas; commits `test:` → `feat:`/`refactor:`; trailer del modelo que firme. Nunca `--no-verify` ni `push --force`; el push lo hace el orquestador.

## Review Focus

1. Catálogo en vista de tarjetas con un producto sin imagen, sin precio de crédito o con anotación de umbral: se ve igual de informativo que la fila. (Prueba en T6.)
2. Vendedor en el catálogo en vista de tarjetas: no aparece costo ni alertas de administrador. (Prueba en T6.)
3. `localStorage` bloqueado o vacío: el catálogo abre en tabla sin error. (Prueba en T6.)
4. Caja tras unificar la cabecera: el h1 «Caja», los atajos y el botón de imprimir recibo siguen funcionando. (Pruebas existentes de `Caja.prueba.jsx`, más una de etiqueta en T5.)
5. `InsigniaEstado` en `EstadoUsuario` con usuario bloqueado y «debe cambiar la contraseña» a la vez: se ven las dos insignias y se leen por texto, no solo por color. (Prueba en T2.)

---

## Rama 1: `feat/piezas-comunes` (un solo agente escribiendo; 29 nov – 1 dic)

La rama nace de **`develop`** (que ya trae la página Informes, `web/src/paginas/informes/`), con el plan y el spec traídos desde `docs/diseno-nuevo-pantallas`.

### Task 1: `subtitulo` en vez de `descripcion` en `EncabezadoPagina`

**Archivos:** `web/src/componentes/comun/EncabezadoPagina.jsx`, `comun.prueba.jsx` y todas las llamadas `<EncabezadoPagina … descripcion=` de `web/src/paginas/**`, incluida `informes/Informes.jsx` (no la prop `descripcion` de `SeccionCaja`).

- [ ] Prueba: `comun.prueba.jsx` pasa a `subtitulo=`; nueva prueba `encabezadoNoAceptaDescripcion` (renderizar con `descripcion="x"` no muestra «x»). Rojo.
- [ ] Quitar el alias del componente y cambiar cada llamada (`grep -rn "EncabezadoPagina" web/src/paginas` para listarlas). Verde y suite completa.
- [ ] Commit `refactor: EncabezadoPagina usa solo subtitulo`.

### Task 2: `InsigniaEstado` y los mapas de estado por dominio

**Archivos:** crear `web/src/componentes/comun/InsigniaEstado.jsx`; modificar `EstadoOrden`, `EstadoCotizacion`, `EstadoUsuario`, `EstadoEmpresa` (+ `estados.js`), las insignias de `precios`, `impuestos`, `inventario` (`.estado-regla`, `.estado-cuadre`) y del catálogo; estilos: `base.css` (`.insignia*`) y las hojas `compras.css`, `cotizaciones.css`, `usuarios.css`, `plataforma-empresas.css`, `precios.css`, `impuestos.css`, `inventario.css` → tonos en `comun.css`.

**Consumidores de `.insignia*` que también migran en esta tarea:** `Galeria.jsx`, `Panel.jsx` (existencias), `Importacion.jsx` (pastillas), `caja/Carrito.jsx` (umbral), `caja/Encargos.jsx`, `caja/Turnos.jsx`, `clientes/Clientes.jsx`, `Catalogo.jsx` (alertas, umbral, estado). Así no queda ninguna copia vieja.

**Contrato concreto:** `InsigniaEstado({ tono = 'neutro', bloque = false, children, ...resto })` pinta `<span class="insignia insignia--<tono>[ insignia--bloque]" {...resto}>` (`resto` lleva `title`, que exige `Catalogo.pantalla.prueba.jsx` en «cruza el umbral»; `bloque` reemplaza el `display:block` de `.insignia.umbral`). Mapa de tonos: activo/vigente/recibida/rige/cuadra → `exito`; por vencer/umbral/pendiente/critico/debe cambiar → `aviso`; borrador/enviada/parcial → `info`; agotado/bloqueado/anulada/descuadre → `peligro`; inactivo/cerrada/vencida/convertida → `apagado`; lo demás → `neutro`. Si un estado concreto no encaja, el implementador elige el tono más cercano y lo anota en el informe.

- [ ] Pruebas: `insigniaPintaElTonoYElTexto` (cada tono del contrato da su clase y el texto visible), `estadoUsuarioMuestraVariasInsignias` (Review Focus 5), y en cada dominio que el mapa conserva rótulos (las pruebas actuales de cada pantalla que buscan clases `estado-*` se actualizan a la clase de tono). Rojo.
- [ ] Implementar la pieza y migrar cada dominio; `EstadoOrden` sigue exportando `nombreDeEstado`. Borrar las reglas viejas en el mismo commit. Verde y suite completa.
- [ ] Commit `feat: InsigniaEstado con tonos únicos; los estados de cada sección la usan`.

### Task 3: `Paginacion` y `BarraFiltros`

**Archivos:** crear ambas piezas; migrar la paginación de `clientes/Clientes.jsx` y `cotizaciones/ListaCotizaciones.jsx` (se borran `clientes-paginacion`, `cotizaciones-paginacion`), y **todos** los usos de `.filtros` (base), `.caja-filtros` (caja.css), `.cotizaciones-filtros` y `clientes-busqueda`: Clientes, Cotizaciones, `compras/ListaOrdenes.jsx`, Turnos (solo envoltorio), Inventario (solo envoltorio del autocompletar), el Catálogo (solo envoltorio; su rediseño sigue en T6) e Informes (`informes/piezas.jsx`; ajustar `informes.css`). Así `.filtros` se borra de `base.css` sin dejar pantallas sin estilo.

**Contrato concreto de `Paginacion`:** `pagina` es **base 0** (se muestra `pagina + 1`); el total («1 cliente» / «N clientes») sale siempre con `role="status"`; el `<nav aria-label={etiqueta}>` solo cuando hay más de una página; `alCambiar(paginaBase0)`.

- [ ] Pruebas: `paginacionAnteriorYSiguiente` (con `pagina=1, total=45, tamano=10`: «Página 2 de 5»; «Anterior» llama `alCambiar(0)`; botones deshabilitados en los extremos), `paginacionUnaPaginaSoloTotal`, `barraFiltrosConBusquedaTieneRoleSearch`, `barraFiltrosLimpiarLlamaAlLimpiar`. Las pruebas de Clientes y Cotizaciones siguen verdes sin tocar sus aserciones de texto. Rojo.
- [ ] Implementar y migrar; la página y la URL siguen en cada pantalla. Verde y suite.
- [ ] Commit `feat: Paginacion y BarraFiltros comunes`.

### Task 4: `TarjetaSeccion`, `Pestanas`, `ResumenCifras` y `Avatar`

**Archivos:** mover `paginas/caja/SeccionCaja.jsx` → `componentes/comun/TarjetaSeccion.jsx` (actualizar Caja, Devolución, CierreTurno, DatosCliente, NuevaCotizacion; Panel migra `.tarjeta-cabecera`/`.tarjeta-nota`); mover `paginas/caja/Pestanas.jsx` → `componentes/comun/Pestanas.jsx` con reglas `pestanas*` (Domicilios e Informes actualizan el import; `informes.css` cambia sus selectores `.caja-pestana*`; la regla `.seccion-caja .caja-pestanas + …` se queda en `caja.css` con el nombre nuevo); crear `ResumenCifras` (Panel, su Esqueleto, Importación e Informes `piezas.jsx` lo usan; se quitan las sobreescrituras de tamaño en `panel.css`, `importacion.css` e `informes.css`) y `Avatar`.

**Renombrado de la tarjeta de sección** (todo a `comun.css`, borrado de `caja.css` en el mismo commit): `.caja-seccion` → `.tarjeta-seccion`, `.caja-seccion-cabeza` → `.tarjeta-seccion-cabeza`, `.caja-paso` → `.tarjeta-seccion-numero`, `.caja-seccion-titulo` → `.tarjeta-seccion-titulo`, `.caja-seccion-descripcion` → `.tarjeta-seccion-descripcion`. `.caja-resumen` se separa de la regla compartida y se queda en `caja.css`. Los usos directos sin `SeccionCaja` (`CierreTurno.jsx`, `Devolucion.jsx`, `MediosPago.jsx`, `Domicilios.jsx`) pasan a `TarjetaSeccion` o a la clase nueva, y los selectores compuestos `.caja-seccion …` de `caja.css` se actualizan.

**Contrato concreto de `ResumenCifras`:** `cifras: [{ rotulo, valor, pie?, tono? }]` con `tono` ∈ {exito, aviso, peligro} (conserva el color de existencia crítica, agotados, cruces de umbral y filas válidas de importación); conserva las clases `.tarjetas-cifra`, `.tarjeta.cifra`, `.cifra-valor` que buscan las pruebas. El `Cifra` local de `Panel.jsx` se reemplaza.

- [ ] Pruebas: `tarjetaSeccionNumeroOcultoYTituloEtiquetaLaSeccion`, `tarjetaSeccionPintaAcciones`, `resumenCifrasPintaRotuloValorYPie`, `avatarIniciales` («Ana María Ruiz» → «AM», por las dos primeras palabras; «Ferretería» → «FE»; con `aria-hidden`), y `caja.prueba.js` actualizado para leer `.pestana:focus-visible` desde `comun.css`. Las pruebas de Domicilios, Informes, Panel e Importación siguen verdes. Rojo.
- [ ] Implementar y mover; borrar lo migrado de su hoja de origen. Verde y suite.
- [ ] Commit `feat: TarjetaSeccion, Pestanas, ResumenCifras y Avatar comunes`.

**Cierre de la rama 1:** revisión final (code-reviewer, opus), un envío de arreglos, CI verde, merge `--no-ff` a `develop`.

---

## Ramas de pantalla (desde `develop` con la rama 1 ya unida; 2 – 5 dic, máximo tres a la vez)

Cada encargo de pantalla incluye: la captura de Figma a comparar, la tabla «Figma muestra → existe / se deriva / se omite», y capturas a 1440 y 390 px de la pantalla resultante en `C:/dev/SGIP/.superpowers/sdd/diseno-nuevo/capturas/<rama>/` (fuera de git), tomadas con su propio backend y base aislados.

### Task 5: familia Caja (`feat/diseno-familia-caja`)

**Archivos:** `paginas/caja/{Caja,CierreTurno,Devolucion,Domicilios,Encargos,MediosPago,Turnos}.jsx`, `estilos/caja.css`, sus pruebas.

- [ ] Pruebas: por pantalla, `getByRole('heading', { level: 1 })` con el título de hoy y la etiqueta explícita del spec («Ventas» en Caja, «Caja» en las demás, «Configuración» en Medios de pago); Encargos, Medios de pago y Cierre ya no tienen un h1 suelto fuera de `.encabezado-pagina`. Rojo.
- [ ] Cambiar solo las cabeceras dentro de `<header>`; el subtítulo dinámico de la Caja (turno y base, o «Vender y cobrar…») pasa a `subtitulo=` sin perder texto; `caja-eyebrow` del resumen (`Cobro.jsx`, `Devolucion.jsx`) se renombra `caja-resumen-rotulo`; `caja-subtitulo-lista` se queda como está; se borran de `caja.css` `.caja-cabecera*`, `.caja-subtitulo` y la regla `.caja-cabecera h1` del media query. `Caja.prueba.jsx` y `Devolucion.prueba.jsx` verdes. Verde y suite.
- [ ] Commit `refactor: la familia Caja usa EncabezadoPagina`.

### Task 6: Catálogo (`feat/diseno-catalogo`)

**Archivos:** `paginas/Catalogo.jsx` (separar la tarjeta en `paginas/catalogo/TarjetaProducto.jsx` si conviene), `estilos/catalogo.css`, `Catalogo.prueba.jsx`, `Catalogo.pantalla.prueba.jsx`.

- [ ] Pruebas: `abreEnTablaPorOmision`; `cambiaATarjetasYLoRecuerda` (clave `sgip.catalogo.vista.<idUsuario>` en `localStorage`, para que vendedor y administrador en el mismo mostrador no se pisen); `sinLocalStorageAbreEnTabla` (el acceso lanza y la pantalla carga); el selector es un grupo de dos botones con `aria-pressed`; cada tarjeta es un `<li>` dentro de una `<ul aria-label="Productos">`; `tarjetaMuestraLoMismoQueLaFila` (código, nombre, categoría, contado y crédito con anotación, existencia y mínimo); `tarjetaSinImagenMuestraMarcador`; `vendedorEnTarjetasNoVeCostoNiAlertas`; `adminEnTarjetasVeSusAlertas`; `leyendaRF32EnAmbasVistas`; `imagenesDiferidas` (`loading="lazy"` y `decoding="async"`). Rojo.
- [ ] Tabla con estilo nuevo (`BarraFiltros`, `InsigniaEstado`); vista de tarjetas según Figma 09/24 con las acciones de hoy («Editar», galería, imagen). Sin tocar el temporizador ni la carga. Verde y suite.
- [ ] Commits `test:` → `feat: catálogo con estilo nuevo y vista opcional de tarjetas`.

### Task 7: Inventario (`feat/diseno-inventario`)

**Archivos:** `paginas/inventario/*`, `estilos/inventario.css`, sus pruebas. Figma 16.

- [ ] Pruebas: cabecera, `InsigniaEstado` en tipo de movimiento y cuadre (el envoltorio `BarraFiltros` ya lo puso T3), estados de carga, vacío, error con reintento y sin permiso de cada vista (existentes o nuevos), `TarjetaSeccion` en ingreso/ajuste, y que «Exportar» y los filtros de tipo/fecha de Figma no aparecen. Rojo.
- [ ] Implementar según la captura; el kárdex (gráfico) conserva sus datos. Verde y suite.
- [ ] Commit `feat: inventario con el diseño nuevo`.

### Task 8: Usuarios y Mi empresa (`feat/diseno-usuarios-empresa`)

**Archivos:** `paginas/usuarios/*`, `paginas/Empresa.jsx`, `estilos/usuarios.css`, `estilos/empresa.css`, sus pruebas. Figma 18 y 07.

- [ ] Pruebas: tabla de usuarios con `Avatar`, rol e `InsigniaEstado`; acciones solo activar, desactivar, desbloquear (no «Eliminar» ni «Pendiente»); Mi empresa en `TarjetaSeccion` con NIT y razón social de solo lectura y los campos editables de hoy; estados de carga, vacío, error con reintento y sin permiso. Rojo.
- [ ] Implementar. Verde y suite.
- [ ] Commit `feat: usuarios y Mi empresa con el diseño nuevo`.

### Tasks 9–14 («si sobra», en orden; corte del orquestador el 8 de diciembre)

Mismo patrón que T7–T8, una rama cada una: T9 Proveedores (15) + `compras/FormularioRecepcion.jsx`; T10 Plataforma empresas (32/35); T11 Importar precios (11); T12 Reglas de ganancia; T13 Impuestos; T14 Plataforma tributario. Cada encargo se escribe con la tabla «Figma muestra → qué se hace» antes de despachar.

**Cierre de cada rama de pantalla:** revisión (code-reviewer), arreglos, capturas adjuntas, CI verde, merge `--no-ff` a `develop`, borrar el worktree.

**Panel y Acceso:** no tienen tarea propia. El Panel cambia solo por las piezas (T2, T4); la comparación con Figma 04 y 02 se hace en el barrido de cierre y, si muestra diferencias, se abre una tarea pequeña «si sobra».

**Cierre de la etapa:** barrido de capturas de las seis pantallas diarias, pasada de accesibilidad (`accessibility-pro`) y `/egm:egm-drift-report docs/`.
