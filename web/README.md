# Front web

React sobre HTML, CSS y JavaScript. Consume la API REST del backend y no
implementa lógica de negocio propia.

Es el canal principal: los cuatro roles entran por aquí. El módulo
administrativo en Java Swing de la fase previa **no se migra**; su
función la asume este front. Ver
`../docs/decisiones/ADR-0010-stack-del-front.md`.

También es la app del computador y del celular: se instala desde el navegador (web instalable, con
`public/manifest.webmanifest` y `public/sw.js`, que no guarda nada). Ver
`../docs/decisiones/ADR-0040-la-app-del-celular-y-del-escritorio-es-la-web-instalable.md`.

## Alcance

| Área | Rol | Pantallas diseñadas |
|---|---|---|
| Plataforma | Super administrador (BSP) | Empresas, accesos y datos tributarios |
| Configuración y usuarios | Administrador | P-02, P-12, P-13 |
| Catálogo y precios | Administrador | P-03 a P-07 |
| Cotización y venta | Vendedor | P-08 a P-11 |
| Consulta | Cliente | P-03 (restringida) |

Las maquetas originales están en `../docs/mockups/`. La lista completa de
pantallas construidas (incluidas las de caja y plataforma) está en
`src/secciones.js`.

## Estructura

```
src/
  componentes/   Armazón (menú y barra), formularios compartidos y comun/ (piezas de todas las pantallas)
  paginas/       Una carpeta o archivo por sección; su index.jsx es el único punto de entrada
  servicios/     Cliente de la API (api.js, api/<seccion>.js); el único lugar que conoce rutas y tokens
  hooks/         useDatos y demás estado compartido
  estilos/       tokens, base, comun, armazon y una hoja por pantalla
  secciones.js   Tabla única de secciones: de aquí salen el menú y las guardas de ruta
public/          Archivos estáticos: manifiesto, íconos y sw.js de la web instalable
```

### Hojas de estilo

El color sale **solo** de `tokens.css`. Ningún componente escribe un valor hexadecimal suelto: si
un color hace falta y no está en los tokens, se agrega allí y se discute, porque los colores de
estado están calculados para cumplir el contraste que exige el RNF-13.

| Hoja | Qué vive en ella |
|---|---|
| `tokens.css` | Variables: paleta, estados, radios, espacios, tipografía, `--alto-control`, `--toque-minimo`, `--ancho-contenido`; la numeración tabular de las cifras y el anillo de foco de enlaces, botones y campos |
| `base.css` | Lo que usan dos o más pantallas: controles, campos y sus mensajes, estructura de página, tablas, imágenes |
| `comun.css` | El estilo de las piezas de `componentes/comun/`, los objetivos táctiles y el anillo del foco por código; más la ficha y el nombre con avatar |
| `armazon.css` | El marco de la aplicación: menú lateral, barra superior, cajón del celular |
| `<pantalla>.css` | Solo lo de esa pantalla; la importa su `index.jsx` o su componente principal |

`componentes/comun/` tiene: `Avatar`, `Aviso`, `AvisoConexion`, `BarraFiltros`, `Campo`,
`Confirmacion`, `EncabezadoPagina`, `EstadoCarga`, `EstadoError`, `EstadoSinPermiso`,
`EstadoVacio`, `IconoEstado`, `InsigniaEstado`, `Paginacion`, `Pestanas`, `ResumenCifras`,
`TablaOTarjetas` y `TarjetaSeccion`. Sus contratos están en
`../docs/superpowers/specs/2026-11-29-diseno-nuevo-pantallas-design.md`.

## Reglas que este front debe respetar

**Las insignias de estado siempre llevan texto.** Nunca un punto o un
círculo de color a secas. Los colores de estado de `tokens.css` (la paleta Aurora Mist del
ADR-0009 quedó reemplazada por el ADR-0026) se vuelven indistinguibles
en escala de grises, de modo que un usuario con dificultad para distinguir colores depende del texto.
Ver `../docs/decisiones/ADR-0009-sistema-de-diseno.md` y
`../docs/decisiones/ADR-0026-el-acento-pasa-a-morado.md`.

**El medidor de umbral tributario es el único componente inventado.**
Sitúa el precio respecto del tope de exclusión de IVA, con la zona
excluida en verde y la gravada en rojo. Aparece en la ficha de producto,
en el registro y en la importación de precios. El resto son patrones
establecidos, y conviene que lo sean: en una herramienta de uso diario
la originalidad en los controles se paga en confusión.

**Las cifras usan numeración tabular** (`font-variant-numeric:
tabular-nums`), o las columnas de dinero no alinean.

**El front no calcula precios.** El precio de venta, el tratamiento de
IVA y el umbral vienen resueltos del backend, en la vista
`v_precios_producto`. Replicar ese cálculo en JavaScript crea una
segunda implementación de la regla que divergirá de la primera.

## Integración continua

La CI corre el trabajo `web` (`.github/workflows/ci.yml`): `npm ci`, `npm audit`, `npm run lint`,
`npm test` y `npm run build`. El build falla si el orden de las hojas de estilo es incorrecto (ver
más abajo).

## Orden de hojas

El orden es **tokens → base → comun → pantalla**: una hoja de pantalla solo gana a lo común si
llega después. Tres piezas lo sostienen:

- `main.jsx` importa `base.css` y luego `comun.css`, antes que `App.jsx`.
- El grupo de trozos `estilos` de `vite.config.js` junta `base.css` y `comun.css` en un trozo
  propio que el HTML enlaza primero; sin él, `comun.css` quedaba en el trozo compartido de las
  piezas comunes y podía llegar antes que `base.css`.
- `npm run build` ejecuta `scripts/comprobar-orden-estilos.js` tras `vite build`: lee
  `dist/index.html` y falla si la primera hoja no es `estilos-*.css` o si en ella `base.css` no va
  antes que `comun.css`. Reconoce cada hoja por una regla que solo ella tiene
  (`scripts/ordenEstilos.js`, `MARCA_BASE` y `MARCA_COMUN`).

Las pruebas son `estilos/pantallas.prueba.js` (imports de `main.jsx`, grupo `estilos`, duplicados
con `base.css`) y `estilos/ordenBuild.prueba.js` (la comprobación del build).

## Objetivos táctiles

`--toque-minimo` (44 px) es el alto mínimo de botones, enlaces con aspecto de botón, campos y
enlaces aislados en `@media (max-width: 48rem), (pointer: coarse)`, en `comun.css`. Una excepción de
escritorio con ratón (`pointer: fine` y más de 48rem): los botones de `.tabla-tarjetas td` bajan a
`--alto-control`. Los botones `.menudo` de la caja se quedan en 44 px. `estilos/toque.prueba.js`
impide que una hoja de pantalla repita la regla.

## Foco

- Una sola regla para el foco puesto por código: `:where([tabindex="-1"]):focus-visible`, en
  `comun.css`. Una hoja de pantalla no vuelve a declararla.
- Los contenedores de página que reciben el foco (`.contenido`) no llevan anillo: rodear toda la
  página no ayuda.
- El contorno (`outline`) es del acento. `--acento-sutil` (1,1:1 sobre blanco) solo va como
  contorno donde además cambia el borde del control, y como halo (`box-shadow`) del foco global
  de `tokens.css`.
- Lo vigila `estilos/foco.prueba.js`.

## Cifras

`ResumenCifras` pinta una cifra solo si su valor sale de la API o de datos ya cargados en la
pantalla. Además:

- El tono (`exito`, `aviso`, `peligro`) **nunca** se aplica a un 0.
- Ninguna cifra decorativa ni inventada.
- Nunca se suma ni se cuenta una lista que el servidor limita (por ejemplo, «N productos» con un
  tope de 50): sería un número falso.

## Añadir una sección

La base común (`feature/web-base`) deja cada sección con su propio sitio. Quien construye una sección solo escribe en **sus** archivos:

- `src/paginas/<seccion>/` (su `index.jsx` es el único punto de entrada; las subrutas se declaran dentro, con su propio `<Routes>`).
- `src/servicios/api/<seccion>.js` (sus llamadas, con `pedir` de `servicios/api.js`).
- `src/estilos/<seccion>.css` (importado desde su `index.jsx`; el color solo sale de `tokens.css`).
- Sus pruebas, junto a sus archivos.

Cada hoja nueva entra en la lista `hojas` de `src/estilos/pantallas.prueba.js`, que comprueba que no
repita nada de `base.css` ni se use fuera de donde se importa. No se amplía `homonimos` en esa
prueba: si una clase choca con una palabra corriente, se renombra con el prefijo de la sección.

**No se tocan** `App.jsx`, `secciones.js`, `componentes/Armazon.jsx`, `componentes/MenuLateral.jsx`, `estilos/base.css`, `estilos/comun.css`, `estilos/armazon.css`, `servicios/api.js` ni `componentes/comun/`. Una pantalla solo **consume** lo común. Si necesita algo nuevo o distinto de ahí, el cambio a `comun.css` o a `componentes/comun/` va en una rama de piezas comunes, que es la única dueña de esos archivos hasta su merge; la pantalla espera a esa rama o lo informa.

Para el encabezado, las tablas que pasan a tarjetas, los estados (carga, vacío, error, sin permiso), el aviso y la carga de datos, usa `componentes/comun/` y `hooks/useDatos.js`.
