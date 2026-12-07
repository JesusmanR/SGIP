# Diseño nuevo en el resto de pantallas (entrega del 12 de diciembre)

Estado: cerrado el 2026-11-30 (ver «Estado final»); revisión 2 · 2026-11-29 · decisiones del orquestador. El usuario delegó el alcance
(«avanzar sin preguntas», 2026-11-25) y fijó la entrega local del 12 de diciembre. La revisión 2
incorpora la revisión EGM en frío (diseño + preparación para implementar).

## Intención

El dueño quiere que toda la aplicación se vea como el diseño nuevo de Figma, no solo el marco
(ADR-0034) y las pantallas recientes. Para la entrega, las pantallas de uso diario (caja,
catálogo, inventario, usuarios, empresa) tienen que verse coherentes entre sí: mismas
cabeceras, mismas tarjetas, mismos filtros, mismas insignias de estado. **Es un cambio de
aspecto: ninguna pantalla pierde datos, acciones, atajos ni avisos legales que tenga hoy.**

Base: auditoría de solo lectura del 2026-11-29 (`.superpowers/sdd/diseno-nuevo/auditoria.md`,
fuera de git). Referencia visual: `C:/Users/sxepc/Downloads/Sistema de inventario completo/artifacts/sgip-screens/{desktop,mobile}/NN-*.png`
(se mira; nunca se instala ni se ejecuta).

## Alcance

**Mínimo comprometido (en este orden):**

1. **Piezas comunes** (una rama, antes que las demás).
2. **Familia Caja:** cabecera unificada en Caja, Devolución, Domicilios, Turnos y mis cierres,
   Encargos, Medios de pago y Cierre de turno.
3. **Catálogo:** tabla con el estilo nuevo y vista opcional de tarjetas (Figma 08 / 09 / 24).
4. **Inventario** (Figma 16): movimientos, ingreso/ajuste y kárdex del producto.
5. **Usuarios** (Figma 18) y **Mi empresa** (Figma 07).

**Si sobra tiempo (en este orden; el orquestador corta el 8 de diciembre):** Proveedores (15) y
la recepción de Compras; Plataforma empresas (32/35); Importar precios (11); Reglas de ganancia;
Impuestos; Plataforma tributario. Lo que no entre se aplaza entero, nunca a medias.

**Fuera:** funciones que solo existen en Figma (landing, registro autoservicio, lista de ventas,
suscripciones, dashboards del vendedor, panel del super administrador, facturas de membresías,
lector QR como pantalla propia, «Descargar catálogo», «Exportar» de movimientos, «Eliminar» y
estado «Pendiente» de usuarios). Cambios de backend, rutas, permisos, lógica de negocio y textos
legales del recibo. `App.jsx` y `secciones.js` no se tocan.

## Anti-metas (si pasa esto, fracasó aunque «funcione»)

- Cifras decorativas o datos inventados; botones de Figma sin función real.
- Colores fuera de `web/src/estilos/tokens.css`.
- Una pantalla de uso diario que pierde algo que hacía: campos, anotaciones de precio y su
  leyenda (RF-32), alertas del administrador, atajos, foco o la impresión del recibo.
- Que el vendedor vea costo, proveedores, kárdex o márgenes por una tarjeta nueva.
- Una pieza común nueva que conviva con la copia que debía reemplazar.

## Restricciones

- Todos los planes imprimen recibo, aunque Figma diga otra cosa (corrección del dueño).
- Colores solo de `tokens.css`; si falta uno, se agrega allí con contraste ≥ 4,5:1 (RNF-13).
- Skill `impeccable`, modo Operate, en todo encargo de interfaz.
- TDD con Vitest. Las pruebas que buscan clases o textos que cambian se actualizan en rojo →
  verde con la razón en el commit; nunca se borran para pasar.
- Cada pantalla conserva su hoja CSS. Las clases compartidas viven en `comun.css`; lo que migra
  desde `base.css` o desde una hoja de pantalla se borra de allí **en el mismo commit**
  (`estilos/pantallas.prueba.js` prohíbe duplicados). Cada hoja de pantalla que se toque entra
  en la lista `hojas` de `pantallas.prueba.js`.
- Estados de carga, vacío, error con reintento y sin permiso en cada pantalla tocada.
- Celular (390 px) sin desplazamiento horizontal de la página.

## Piezas comunes (contratos)

Todas en `web/src/componentes/comun/`, estilos en `comun.css`, con pruebas en `comun.prueba.jsx`
o su propio archivo. Sin estado propio salvo lo indicado.

| Pieza | Contrato | Origen que reemplaza |
|---|---|---|
| `EncabezadoPagina({ etiqueta?, titulo, subtitulo?, acciones? })` | el alias `descripcion` se retiró (solo `subtitulo`). Sin `etiqueta`, muestra el grupo de la sección, y solo si hay Router (`useInRouterContext`); fuera de él no pinta etiqueta | ~30 llamadas; `comun.prueba.jsx` |
| `TarjetaSeccion({ numero?, titulo, descripcion?, acciones?, className?, children, ...resto })` (acepta `ref`) | `<section aria-labelledby>`, número `aria-hidden`; `ref` y atributos (`tabIndex`…) van a la `<section>`, que no pierde su clase ni su nombre; enfocar la región entera es válido cuando el paso es la región | se movió `paginas/caja/SeccionCaja.jsx`; **`SeccionCaja` ya no existe** (todos sus usos pasaron a `TarjetaSeccion`); Panel migra `.tarjeta-cabecera`/`.tarjeta-nota` de `panel.css` |
| `ResumenCifras({ cifras: [{ rotulo, valor, pie?, tono? }], etiqueta?, className?, ...resto })` | envoltura de `.tarjetas-cifra` / `.tarjeta.cifra`; `etiqueta` es el `aria-label` de la región; `tono` (`exito`, `aviso`, `peligro`) va **por cifra** y se ignora cuando el valor es 0 (`0` o `'0'`: un cero no se pinta de color); tamaño de cifra único (se quitan las sobreescrituras de `panel.css` e `importacion.css`) | CSS de `base.css` → `comun.css` |
| `InsigniaEstado({ tono = 'neutro', bloque = false, className?, children })` | presentacional; `tono` ∈ {exito, aviso, info, neutro, peligro, apagado}, por omisión `neutro`; `bloque` la pone en su propia línea bajo el dato. `apagado` (inactivo, cerrado, vencido, descartado) lleva borde (`--borde-control`) para que no se confunda con un fondo vacío; colores de cada tono una sola vez | `.insignia` de `base.css`; cada dominio **conserva su mapa** estado → {rótulo, tono}: `EstadoOrden` (sigue exportando `nombreDeEstado`), `EstadoCotizacion`, `estados.js` de empresas; `EstadoUsuario` compone varias insignias; `.estado-*` de compras, cotizaciones, usuarios, plataforma-empresas, `.estado-regla` (precios, impuestos) y `.estado-cuadre` (inventario) pasan a tonos |
| `Paginacion({ etiqueta, pagina, total, tamano, singular, plural, alCambiar })` | sin estado; conserva «Anterior», «Siguiente» y «Página N de M» y el `role="status"` | `Clientes.jsx` y `ListaCotizaciones.jsx` (la URL y el rango siguen en cada pantalla) |
| `BarraFiltros({ busqueda = false, alLimpiar?, textoLimpiar = 'Limpiar', as?, className?, children })` | solo contenedor y estilo (tarjeta, `flex-wrap`, «Limpiar» en un hueco); `busqueda` es un booleano que pone `role="search"`; `textoLimpiar` cambia el rótulo del botón; no impone `<form>`, pero `as="form"` lo permite donde Enter envía la búsqueda (Clientes, Cotizaciones) | `.filtros` (base), `.cotizaciones-filtros`, `.caja-filtros`; Inventario (autocompletar) y Turnos (fechas) solo toman el envoltorio |
| `Pestanas` | se mueve de `paginas/caja/` con sus reglas renombradas `pestanas*`; la regla `.seccion-caja .caja-pestanas + …` se queda en `caja.css`; se actualizan `caja.prueba.js`, Domicilios e Informes | `paginas/caja/Pestanas.jsx` |
| `Avatar({ nombre })` | iniciales (dos primeras palabras; una sola palabra → dos primeras letras), un solo color de tokens, `aria-hidden`, 32 px. Exporta también `iniciales(nombre)`, que usa el menú del marco: hay una sola regla de iniciales | nuevo |
| `TablaOTarjetas({ columnas, filas, claveFila, etiqueta })` | `columnas: { clave, titulo, render?, principal?, numerica?, clase? }`. `principal` convierte la celda en `th scope="row"` (el nombre del dato); `numerica` alinea a la derecha con cifras tabulares (también en la cabecera); `clase` va solo en las celdas del cuerpo, para reacomodar la fila con CSS sin cambiar el DOM. En el celular cada fila pasa a tarjeta **solo por CSS**: cada celda lleva `data-etiqueta` y `::before` la pinta, así el lector no oye el rótulo dos veces | tablas propias de cada pantalla (hoy la usan Caja, Catálogo, Clientes, Compras, Cotizaciones, Inventario, Usuarios, Proveedores, Plataforma, Panel, etc.) |
| Ficha (`.ficha`, `.ficha-cuerpo`, `.ficha-datos`) | solo CSS en `comun.css`: avatar grande de 48 px al lado de una lista `dl` con rótulos de 8rem. En ≤48rem el avatar grande se oculta y los rótulos pasan a una columna. `.orden-ficha` y `.cotizacion-ficha` **no** son esta pieza: son otras rejillas | `usuarios.css`, `plataforma-empresas.css`, `proveedores.css` |
| Nombre con avatar (`.nombre-con-avatar`) | solo CSS en `comun.css`: avatar y nombre (o enlace) en la primera columna de una lista | las mismas tres hojas |
| `servicios/estadosCarga.js` | no es una pieza visual: un solo mapa `ESTADOS_CARGA` (y `estadoDeCarga()`) para el estado de una carga de precios: CARGADA y VALIDADA `aviso`, APLICADA `exito`, RECHAZADA («Descartada») `apagado`, porque es una decisión de quien administra y no un fallo. Lo usan Panel e Importación | `Panel.jsx` e `Importacion.jsx` tenían rótulos y tonos distintos |

Qué prueba vigila los duplicados: `estilos/pantallas.prueba.js` impide que una hoja de pantalla
repita un selector de `base.css` y que se use una hoja fuera de donde se importa;
`toque.prueba.js`, `foco.prueba.js` y `ficha.prueba.js` impiden que las hojas de pantalla repitan
las reglas de `comun.css` (objetivos táctiles, foco, ficha y nombre con avatar).

## Decisiones por pantalla

**Familia Caja.** Solo cambian las cabeceras dentro de `<header>` (Caja, CierreTurno, Devolucion,
Domicilios, Encargos, MediosPago, Turnos) a `EncabezadoPagina` con `acciones`. **La etiqueta se
pasa explícita para no cambiar el texto visible** («Ventas» en Caja, «Caja» en las demás,
«Configuración» en Medios de pago). Los usos que no son cabecera (`caja-eyebrow` del resumen en
`Cobro.jsx` y en `Devolucion.jsx`, `caja-subtitulo-lista`) se conservan con un nombre propio.
Se retiran de `caja.css` las reglas de `.caja-cabecera*` que queden sin uso. La lógica no se toca;
`Caja.prueba.jsx` y `Devolucion.prueba.jsx` siguen verdes (el h1 «Caja» se mantiene).

**Catálogo.**
- La **tabla sigue siendo la vista por omisión**, con el estilo nuevo (filtros en `BarraFiltros`,
  insignias con `InsigniaEstado`). Sin pérdida de columnas.
- **Vista de tarjetas opcional** (selector «Tabla / Tarjetas», recordado por persona en
  `localStorage` con try/catch). Cada tarjeta muestra lo mismo que la fila: imagen (o un
  marcador si no hay), código, nombre, categoría, precio de contado y de crédito con sus
  anotaciones, existencia y mínimo, y para el administrador sus alertas (impuestos, costo,
  proveedor, «cruza el umbral»). Acciones: las de hoy («Editar», galería e imagen) en lugar del
  «Ver detalles» de Figma. La leyenda de anotaciones (RF-32) aparece en ambas vistas.
- Imágenes con `loading="lazy"` y `decoding="async"`. No cambian el temporizador ni la carga.
- Los filtros siguen en el estado del componente (hoy no están en la URL y no se añade).
  La categoría sigue siendo un select (las pastillas de Figma quedan fuera).

**Inventario, Usuarios, Mi empresa** (y las de «si sobra»): cabecera, `BarraFiltros`,
`InsigniaEstado`, `TarjetaSeccion`, `Avatar` y tabla según la captura. **Regla de cifras:** una
tarjeta de `ResumenCifras` solo se pinta si su valor sale de la API o de los datos ya cargados en
la pantalla sin una consulta extra; si no, se omite. Cada encargo lista «Figma muestra → qué se
hace» (existe / se deriva / se omite). Mi empresa: NIT y razón social siguen en solo lectura.

**Panel y Acceso:** solo ajustes finos si la comparación con 04 y 02 muestra diferencias; sin
nuevas cifras.

## Enfoques considerados

1. **Comunes primero, luego pantallas en paralelo** (elegido). Coste: un día antes del paralelo.
   Gana: sin copias nuevas y sin choques en `comun.css`.
2. **Pantalla por pantalla, cada una con sus piezas.** Arranca antes, pero repite la duplicación
   (cuatro barras de filtros, siete familias de insignias) y choca en `comun.css`.
3. **Solo cabeceras y tarjetas en todas.** Barato, pero Catálogo e Inventario se seguirían
   viendo como antes, que es lo que el dueño mira.

## Calendario

- 29 nov – 1 dic: piezas comunes (rama única; `comun.css` tiene un solo agente hasta su merge).
- 2 – 5 dic: hasta tres ramas a la vez, cada una en su worktree: familia Caja, Catálogo,
  Inventario; luego Usuarios + Mi empresa.
- 6 – 8 dic: «si sobra», en orden. Corte el 8.
- 9 – 10 dic: versión de doble clic y pruebas; 11 – 12: margen y entrega.

## Verificación

- Suite web, lint y build en verde por rama; `code-reviewer` antes de cada merge.
- Cada rama adjunta capturas a 1440 y 390 px de sus pantallas (navegador real, base aislada)
  junto a la captura de Figma correspondiente.
- Búsqueda de hexadecimales o `rgb(` fuera de `tokens.css` en cada rama.
- Cierre: barrido de capturas de las seis pantallas diarias (Caja, Devolución, Catálogo,
  Inventario, Usuarios, Mi empresa), pasada de accesibilidad y `/egm:egm-drift-report docs/`.

## Lo que queda al implementador

La disposición exacta frente a cada captura, los nombres de clases dentro de cada hoja de
pantalla y el reparto en subcomponentes, siempre dentro de los contratos de arriba.

## Estado final (2026-11-30)

**Entró.** Las piezas comunes (T1 a T4, rama `feat/piezas-comunes`); la familia Caja (T5);
Catálogo con vista de tarjetas (T6); Inventario (T7); Usuarios y Mi empresa (T8); y todo lo de
«si sobra»: Proveedores y recepción de Compras (T9), Plataforma empresas (T10), Importar precios
(T11), Reglas de ganancia (T12), Impuestos (T13) y Plataforma tributario (T14). Después, dos
cierres:

- **Cierre A (`fix/cierre-estilos`):** la Caja en dos columnas desde 1024 px sin solape y con el
  carrito compacto (ver `2026-11-09-caja-design.md`, «Disposición vigente»); foco visible con el
  acento y un solo anillo para el foco por código; botones de 44 px con una regla común; ficha y
  nombre con avatar en `comun.css`; orden de hojas comprobado en el build.
- **Cierre B (`fix/cierre-pantallas`):** un solo mapa de estados de carga; cifras en 0 sin color;
  cabecera en los estados de carga, error y sin permiso; tarjetas armadas a mano pasadas a
  `TarjetaSeccion`; ajustes finos de Panel y Acceso.

**Se aparcó** (no bloquea la entrega):

- Roles `table`/`row`/`cell` en el carrito compacto de la Caja: con la rejilla de dos filas, el
  lector puede perder la semántica de tabla.
- Una pieza común para `.proveedor-datos`, `.orden-ficha` y `.cotizacion-ficha`.
- «Volver» tiene tres formas distintas en las pantallas de detalle.
- Iconos en las cifras del Panel.
- `hoyISO` usa la hora local del navegador, no la de Bogotá (ADR-0030).
- Sin probar: zoom al 200 %, un lector de pantalla real, Firefox y Safari.
