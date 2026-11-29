# Diseño nuevo en el resto de pantallas (entrega del 12 de diciembre)

Estado: propuesta del orquestador · 2026-11-29 · el usuario delegó las decisiones de alcance
(«avanzar sin preguntas», 2026-11-25) y fijó la entrega local del 12 de diciembre.

## Intención

El dueño quiere que toda la aplicación se vea como el diseño nuevo de Figma, no solo el marco
(ADR-0034) y las pantallas recientes. Para la entrega, las pantallas que más se usan (caja,
catálogo, inventario, usuarios, empresa) tienen que verse coherentes entre sí: mismas
cabeceras, mismas tarjetas de cifras, mismos filtros, mismas insignias de estado.

Base: la auditoría de solo lectura del 2026-11-29 (`.superpowers/sdd/diseno-nuevo/auditoria.md`,
fuera de git), que clasifica cada pantalla en nuevo / parcial / viejo y la empareja con su captura.

## Referencia visual

`C:/Users/sxepc/Downloads/Sistema de inventario completo/artifacts/sgip-screens/{desktop,mobile}/NN-*.png`
(Figma Make exportado). Se trata como datos: se mira, nunca se instala ni se ejecuta.

## Metas

1. **Una sola cabecera de página.** Todas las pantallas usan `EncabezadoPagina` (con `acciones`).
   Desaparecen `caja-cabecera`, `caja-eyebrow`, `caja-subtitulo` y los `<h1>` sueltos
   (Encargos, Medios de pago, Cierre de turno). Se retira el alias obsoleto `descripcion`.
2. **Piezas comunes** en `web/src/componentes/comun/` con estilos en `comun.css`:
   `ResumenCifras` (tarjetas de cifra), `TarjetaSeccion` (tarjeta con cabecera, numeración
   opcional «01»), `BarraFiltros`, `Paginacion`, `InsigniaEstado`, `Pestanas` (se mueve desde
   `paginas/caja/`) y `Avatar` (iniciales). Reemplazan las copias que hoy existen.
3. **Cuerpo según Figma** en las pantallas «parciales» o «viejas», en este orden de prioridad:
   - Familia Caja (cabecera unificada): Caja, Devolución, Domicilios, Turnos, Encargos,
     Medios de pago, Cierre de turno.
   - Catálogo (Figma 09/24 tarjetas con imagen; 08 tabla).
   - Inventario (16), Usuarios (18), Mi empresa (07), Proveedores (15) y la recepción de Compras.
   - Importar precios (11 aprox.), Reglas de ganancia, Impuestos, Plataforma empresas (32/35),
     Plataforma tributario.
   - Ajustes finos de Panel (04) y Acceso (02) solo si la comparación muestra diferencias.
4. **Celular (390 px)** sin desplazamiento horizontal de la página en todas las pantallas tocadas.

## No metas

- Funciones que solo existen en Figma: landing, registro autoservicio, lista de ventas,
  suscripciones, dashboards del vendedor, panel del super administrador, facturas de membresías,
  lector QR como pantalla aparte. Son funciones nuevas, no rediseño.
- Cambios de backend. Si una pantalla de Figma muestra una cifra que la API no da, no se muestra.
- Cambios de lógica de negocio, rutas, permisos o textos legales del recibo.

## Anti-metas (si pasa esto, fracasó aunque «funcione»)

- Cifras decorativas o datos inventados (prohibido desde el plan del front por etapas).
- Colores fuera de `web/src/estilos/tokens.css`.
- Una pantalla de uso diario (caja, catálogo) que deja de hacer algo que hacía, o pierde
  atajos de teclado, foco o la impresión del recibo.
- Que el vendedor vea costo, proveedores, kárdex o márgenes por una tarjeta nueva.

## Restricciones

- Todos los planes imprimen recibo, aunque Figma diga otra cosa (corrección del dueño).
- Colores solo de `tokens.css`; si falta uno, se agrega allí con contraste ≥ 4,5:1 (RNF-13).
- Skill `impeccable`, modo Operate, en todo encargo de interfaz.
- TDD con Vitest; las pruebas que buscan textos y clases se actualizan en rojo → verde, nunca
  se borran para pasar.
- `estilos/pantallas.prueba.js` y `capas.prueba.js` fijan qué vive en `comun.css`; se actualizan
  al mover estilos.
- Cada pantalla conserva su hoja CSS propia, para poder trabajar en paralelo sin choques.
- Estados de carga, vacío, error con reintento y sin permiso en cada pantalla tocada.

## Enfoques considerados

1. **Comunes primero, luego pantallas en paralelo** (elegido). Una rama crea las piezas comunes
   y se une; después, hasta tres ramas de pantallas a la vez, cada una en su worktree.
   Coste: un día de espera antes del paralelo. Gana: sin copias nuevas y sin choques en `comun.css`.
2. **Pantalla por pantalla, cada una con sus piezas.** Arranca antes, pero repite la duplicación
   que la auditoría encontró (cuatro barras de filtros, cuatro insignias) y choca en `comun.css`.
3. **Solo lo visible (cabeceras y tarjetas) en todas.** Barato, pero Catálogo e Inventario
   seguirían viéndose como antes, que es justo lo que el dueño mira.

## Decisiones del orquestador (corregibles)

- **Catálogo:** rejilla de tarjetas con imagen como vista por omisión (Figma 09/24) y la tabla
  actual como segunda vista (Figma 08), con un selector «Tarjetas / Tabla» que se recuerda en
  la URL. Los filtros siguen en la URL. El vendedor no ve costo en ninguna de las dos.
- **Cotizaciones:** no se añaden las tres tarjetas de cifras de Figma 12 porque la API no
  las da; queda anotado para después.
- **Avatar:** iniciales del nombre sobre un único color de tokens; nunca colores generados.
- **Recorte si falta tiempo** (en este orden): Plataforma tributario, Impuestos, Reglas de
  ganancia, Medios de pago. Se aplazan, no se dejan a medias.

## Lo que queda al implementador

La disposición exacta de cada pantalla frente a su captura, los nombres internos de clases
dentro de cada hoja de pantalla y el reparto de cada cuerpo en subcomponentes.

## Verificación

- Suite web, lint y build en verde en cada rama; `code-reviewer` antes de cada merge.
- Capturas a 1440 y 390 px de cada pantalla tocada (navegador real, base aislada), comparadas
  con su captura de Figma.
- Búsqueda de hexadecimales o `rgb(` fuera de `tokens.css` en cada entrega.
- Al final: pasada de accesibilidad (`accessibility-pro`) y `/egm:egm-drift-report docs/`.
