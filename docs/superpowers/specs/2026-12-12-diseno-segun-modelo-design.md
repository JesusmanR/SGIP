# Diseño de la interfaz según el modelo de Figma (2026-12-12)

## Intención

El usuario revisó la muestra actualizada y dijo que «le falta mucho al diseño UX/UI». Entregó un modelo a seguir: `C:\Users\sxepc\Downloads\SGIP-codigo-fuente.zip`, un proyecto de Figma Make (React 19 + Tailwind 4, un solo `App.tsx` y un `index.css`). Es la versión más nueva del diseño que ya era la referencia, `Downloads\Sistema de inventario completo`, y agrega dos pantallas: inicio de turno y punto de venta.

La meta es que SGIP **se vea como el modelo**: terminado, profesional y fácil de usar. Al final se graba un video de unos 2 minutos para la página de presentación; ese video tiene su propio documento después de esta etapa.

Orden decidido por el usuario: **primero el diseño, después el video**.

## Referencias (solo lectura; nunca se instalan ni se ejecutan)

- Modelo descomprimido: `.superpowers/referencia/modelo/` en este worktree (fuera de git). `src/index.css` trae las medidas exactas y `src/App.tsx` la estructura de cada pantalla.
- Capturas del modelo anterior, que son el mismo diseño: `C:\Users\sxepc\Downloads\Sistema de inventario completo\artifacts\sgip-screens\desktop\` (1440 px) y `mobile\` (390 px).
- Capturas de SGIP hoy (admin y vendedor, 1440 px): `.superpowers/referencia/capturas-antes/`.

## Qué falta hoy (comparación del 2026-12-12)

La base coincide: colores de `tokens.css`, barra lateral blanca de 248 px, encabezado con etiqueta morada, título y subtítulo, y fuentes DM Sans y Manrope. Lo que falta:

1. **Íconos.** No hay ninguno: ni en el menú ni en las tarjetas de cifras.
2. **Barra superior.** Solo tiene la ruta («Espacio de trabajo / X»). El modelo trae una insignia del plan o de la prueba gratuita, un buscador y el botón «Nuevo».
3. **Barra lateral.** Le falta la tarjeta del negocio actual, con su logo o sus iniciales y el nombre. El pie del perfil debe ir con el avatar oscuro y el ícono de salir.
4. **Tarjetas de cifras.** Les falta la ficha de ícono de color y la línea de cambio o nota.
5. **Panel.** Le faltan el saludo, la gráfica de ventas, el anillo del estado del inventario y la actividad reciente.
6. **Caja.** El turno se abre en una tarjeta simple. El modelo trae «Abre tu turno», una tarjeta centrada con el usuario, el campo de dinero con «$» y el botón «Abrir turno y empezar a vender». La venta en el modelo es: buscador grande con «Leer QR / barras», productos rápidos en tarjetas con miniatura, y a la derecha el carrito con el total grande, los medios de pago y «Cobrar $X».
7. **Listados.** Faltan las miniaturas de producto (foto si existe, si no una ficha de color con ícono), las píldoras de estado con punto y mejores estados vacíos.

## Metas

- Cada pantalla existente se ve como su equivalente del modelo, en escritorio (1440 px) y en celular (390 px).
- **Nada de lo que hoy funciona deja de funcionar.** Se cambia la presentación, no las reglas del negocio.
- Toda pieza nueva visible hace algo real con datos reales.

## No metas

- No se agregan funciones del modelo que SGIP no tiene: registro de empresas desde la web, notificaciones, membresías ni facturación de membresías. Tampoco el selector «Vista actual», que en el modelo sirve para la demostración. **Decisión del orquestador:** sin botones que no hagan nada, así que la campana del modelo no se pone.
- No se construye la página de presentación (landing) en esta etapa.
- No se cambian datos ni reglas del servidor. La única excepción es agregar el campo `plan` a la respuesta de solo lectura `GET /api/v1/empresa` (ver R1). No se crea ningún otro endpoint.

## Antimetas (sería un fracaso aunque «funcione»)

- Que una pantalla quede a medias entre el estilo viejo y el nuevo.
- Que se pierda una función de la caja: domicilios, encargos, descuentos con PIN, cliente, devoluciones, cierre o cualquier otra.
- Cifras inventadas o de ejemplo en el panel.
- Colores escritos a mano fuera de `tokens.css`.

## Restricciones

- Colores **solo desde `web/src/estilos/tokens.css`**; si falta uno del modelo, se agrega allí con nombre.
- **Sin dependencias nuevas.** Los íconos son SVG propios, con los trazos del modelo: `viewBox 0 0 24 24`, `stroke 1.8`, puntas redondeadas. Las gráficas son SVG a mano, como `GraficoMovimiento.jsx`.
- Accesibilidad: un ícono decorativo lleva `aria-hidden`, un botón con solo ícono lleva `aria-label`, el foco se ve y el contraste es AA. Las pruebas de axe en e2e siguen en verde.
- La skill `impeccable` se usa en modo *Operate*: claridad y consistencia antes que adorno.
- TDD. Las pruebas de Vitest y e2e se actualizan cuando cambia un texto o un rol, y nunca se borran para que pasen.
- React 18 y JavaScript, como el resto de `web/`. El código del modelo se traduce y no se copia tal cual: es TypeScript y Tailwind.

## Enfoques considerados

1. **Por piezas compartidas primero, después pantalla por pantalla (elegido).** Primero se arman las piezas comunes: íconos, barra lateral, barra superior, encabezado, tarjetas de cifras, miniaturas y píldoras. Con eso, todas las pantallas mejoran a la vez. Después se pule cada pantalla contra su captura. Es coherente y cada etapa se puede unir a develop sola.
2. **Pantalla por pantalla completa.** Cada pantalla se rehace entera. Corre el riesgo de que cada una resuelva distinto lo mismo y de dejar una mezcla de estilos.
3. **Copiar el CSS del modelo.** El modelo usa Tailwind y clases propias; meterlo rompería `tokens.css`, las pruebas de estilo (`estilos/*.prueba.js`) y la arquitectura de la web.

## Etapas (cada una es una rama, revisada y unida a develop por separado)

### Etapa 1 — Piezas compartidas (`feat/diseno-modelo`)

- **`Icono`** (`componentes/comun/Icono.jsx`): los íconos del modelo (`grid`, `box`, `catalog`, `users`, `invoice`, `search`, `trend`, `truck`, `swap`, `settings`, `shield`, `plus`, `arrow`, `menu`, `close`, `logout`, `download`, `check`, `more` y los que haga falta). Se usan por nombre. Un nombre que no existe falla en la prueba.
- **Barra lateral** (`MenuLateral.jsx`/`Armazon.jsx`):
  - Un ícono por sección. El mapa de sección a ícono está en `secciones.js`.
  - La tarjeta «NEGOCIO ACTUAL» muestra el logo de la empresa, que ya existe por RF-64, o las iniciales. No aparece para plataforma.
  - Pie con avatar, nombre, rol y salir.
  - En celular, el menú se abre como hoy.
- **Barra superior:**
  - **Insignia de la cuenta:** dice «PRUEBA GRATUITA · N días» o «PLAN CONTRATADO · Plan X», con datos reales de la empresa. Si los datos de la sesión no traen el plan o la prueba, se lee de la empresa con la llamada que ya existe; no se inventa.
  - **Ruta:** «Espacio de trabajo / X».
  - **Buscador:** busca productos. Al presionar Enter abre el catálogo filtrado (`/catalogo?buscar=…`). El catálogo debe leer y validar ese parámetro, igual que hoy lee `?estado=`. No aparece para plataforma.
  - **Botón «Nuevo»:** un menú con acciones reales según el rol: «Nueva venta» (caja) y «Nueva cotización» para todos; además «Nuevo producto» y «Nuevo cliente» para el administrador. Para plataforma lleva sus acciones o no aparece.
- **`EncabezadoPagina`:** queda con etiqueta, título, descripción y un lugar para una acción a la derecha, como `PageHead` del modelo.
- **`ResumenCifras` / tarjeta de cifra:** ficha de ícono con tono (morado, verde, naranja o azul), la cifra y una nota. La línea de cambio («+12 %») sale solo si hay un dato real para compararla.
- **Miniatura de producto:** la foto si existe; si no, una ficha de color con el ícono `box`. El color sale de forma estable del id o de la categoría.
- **Píldora de estado** (`InsigniaEstado`): punto más texto, con los tonos del modelo.
- **Tarjetas, tablas y estados vacíos** con las medidas del modelo: radio 13 px, borde suave, encabezados de tabla en gris pequeño.

### Etapa 2 — Panel e informes

- **Panel del administrador:**
  - **Saludo** según la hora («Buenos días / Buenas tardes / Buenas noches, <nombre>»).
  - **4 tarjetas de cifras**, con datos reales del panel actual.
  - **Gráfica de ventas:** líneas de los últimos meses. Sale de `/api/v1/informes/ventas-netas` o de lo que ya use la pantalla de informes.
  - **Anillo del inventario:** disponible, existencia baja y agotado, con los datos del panel.
  - **Actividad reciente:** los últimos movimientos de inventario y ventas. Si no existe una consulta que traiga los últimos movimientos de la empresa, se permite una de solo lectura con prueba, paginada y con un límite fijo.
  - Lo que hoy muestra el panel (existencia crítica, última carga de precios, movimiento de inventario) se conserva con el nuevo estilo.
- **Inicio del vendedor:** el modelo trae un «Resumen del turno». Si el vendedor hoy entra directo a la caja, sigue así.
- **Informes:** tarjetas de cifras y tablas con el nuevo estilo.

### Etapa 3 — Caja

- **Abrir turno:** la tarjeta centrada «Abre tu turno», como `ShiftStart` del modelo. Se ven el usuario y el rol, y el campo de dinero lleva «$». El botón dice «Abrir turno y empezar a vender». Se conservan las validaciones de hoy.
- **Venta:**
  - **Encabezado:** «TURNO ABIERTO · …», «Nueva venta» y la base de caja.
  - **Buscador grande** con el botón «Leer QR / barras», que es el lector de cámara de RF-18.
  - **Productos rápidos** en tarjetas con miniatura, existencia y precio.
  - **Carrito a la derecha:** «VENTA ACTUAL», líneas con miniatura, controles − / +, «Total a cobrar» grande, los medios de pago configurados y el botón «Cobrar $X».
  - Todas las funciones de hoy (cliente, descuentos con PIN, domicilio, encargo, IVA, recibo) siguen ahí, ordenadas en el carrito o en secciones numeradas 01/02/03 como la pantalla 28 del modelo.
- **Domicilios, devoluciones, encargos, turnos y cierre:** las mismas piezas y el mismo estilo.

### Etapa 4 — El resto de las pantallas

Catálogo, ficha de producto, clientes, cotizaciones, inventario, proveedores, compras, precios, importar precios, impuestos, medios de pago, usuarios, Mi empresa, acceso (ingreso, recuperar y cambiar clave, como `Auth` del modelo) y las pantallas de plataforma. Cada una se compara con su captura del modelo; las que no tienen captura siguen el estilo de las piezas compartidas.

## Verificación

Cada etapa se termina así:

1. Vitest, eslint y e2e en verde.
2. Capturas nuevas a 1440 y 390 px de las pantallas tocadas, comparadas con el modelo, con una revisión visual con `impeccable`.
3. `code-reviewer`.
4. CI en verde.
5. Unión con `--no-ff` a develop.

Al final de todas las etapas: `verificar_paquete` con 0 fallos y la muestra actualizada para que el usuario la vea.

## Queda a criterio del implementador

- La forma exacta de los SVG y de las clases CSS, siempre que coincidan con las medidas del modelo.
- Cómo partir cada etapa en tareas.
- El tono de color de cada sección o categoría, dentro de los tonos de `tokens.css`.

## Decisiones del orquestador (para que el usuario las revise)

1. Sin campana, sin registro web, sin membresías y sin «Vista actual»: no existen en SGIP.
2. El buscador de arriba busca productos y abre el catálogo filtrado.
3. El botón «Nuevo» solo ofrece acciones que existen.
4. El cambio porcentual de las tarjetas aparece solo si hay con qué compararlo.
5. La página de presentación (landing) no entra en esta etapa.

## Revisión 2 — decisiones tras la revisión en frío (2026-12-12)

Estas reglas mandan sobre el texto de arriba cuando no coinciden.

- **R1 Plan en la barra.** Se agrega `plan` (texto, el nombre del plan contratado) a `EmpresaResumen` (`GET /api/v1/empresa`), con su prueba. Es de solo lectura y no agrega datos nuevos, solo expone uno que ya existe.
- **R2 Insignia = `ContadorPrueba` con otra presentación.**
  - Se reestiliza el componente que ya existe; no se crea un segundo contador. Se conservan su consulta cada 5 minutos, el conteo por segundo, el modo consulta, el aviso `aria-live` y `textoDePrueba`, que muestra días, horas y minutos.
  - Con prueba vigente o vencida muestra «PRUEBA GRATUITA» con su texto actual. Con la empresa ACTIVA muestra «PLAN CONTRATADO · Plan X», con el plan de R1.
  - Para CLIENTE y SUPER_ADMIN no hay insignia, porque `/empresa/prueba` les responde 403.
  - Las pruebas de `capas.prueba.js` y `pantallas.prueba.js` sobre `.contador-prueba` se ajustan solo si cambia el selector; si no, se respetan.
- **R3 Productos rápidos de la caja.**
  - Sin escribir: los primeros 8 productos activos de `GET /api/v1/productos/lista?pagina=0&tamano=8`, que ya existe.
  - Al escribir: los resultados de la búsqueda actual de la caja.
  - Al tocar una tarjeta se agrega el producto igual que con el lector. No hay endpoint nuevo.
- **R4 Gráfica de ventas.**
  - Sale de 6 llamadas en paralelo a `/informes/ventas-netas`, una por mes calendario, de los 6 meses hasta hoy. Cada una aporta su `totales.neto`.
  - El tope es de 6 llamadas por carga.
  - Si una falla, la gráfica muestra «No se pudo cargar» y el resto del panel sigue funcionando.
- **R5 Anillo del inventario.**
  - Disponible = `referenciasActivas − enExistenciaCritica − agotadas`. Los tres estados no se cruzan (`RepositorioPanel.java:63-71`).
  - La gráfica de barras de movimiento de inventario que ya existe se queda, con el estilo nuevo.
- **R6 Actividad reciente.**
  - Son los últimos 8 movimientos de `api.movimientos(8)`, que ya existe y es solo del administrador.
  - No hay lista aparte de ventas: las ventas aparecen como movimientos de salida, si el servidor los registra así; si no, solo se ven los movimientos.
  - No hay endpoint nuevo.
- **R7 Buscador de arriba.**
  - El parámetro se llama `busqueda`, igual que en la API: `/catalogo?busqueda=…`.
  - El texto se recorta y no pasa de 100 caracteres.
  - El catálogo lee el parámetro al abrirse y también cuando cambia estando ya en `/catalogo`, con `useSearchParams` y un efecto, y llena su campo de búsqueda.
  - No se arregla en esta etapa el enlace `?producto=` del panel, que es una falla que ya existía.
- **R8 Botón «Nuevo».**
  - «Nueva venta» lleva a `/caja`.
  - «Nueva cotización» lleva a `/cotizaciones/nueva`.
  - «Nuevo producto» lleva a `/catalogo?nuevo=1` y «Nuevo cliente» a `/clientes?nuevo=1`, solo para el administrador. La pantalla abre su diálogo de crear y quita el parámetro de la dirección.
  - Es un menú desplegable accesible: abre con Enter o Espacio, se navega con las flechas y se cierra con Esc.
- **R9 Caja: no se pierde nada.** Se conservan:
  - el turno con base en pesos enteros, y los enlaces de cierre y «Mis cierres»;
  - el cliente (buscar, crear, corregir, saldo a favor) y el domicilio con pago contra entrega;
  - cargar una cotización;
  - el lector por teclado en cola, con las listas de «código desconocido» y «sin consultar»;
  - el botón de cámara, que solo aparece si el navegador lo soporta. El botón del modelo «Leer QR / barras» es ese mismo botón, con la misma detección;
  - la cantidad como campo de texto. Se permiten botones − / + al lado, con `aria-label`;
  - los descuentos por línea y total antes del IVA, el encargo, el tope de las cotizadas y «Quitar»;
  - el cobro dividido en varios medios, con recibido y cambio, aprobación, referencia y saldo a favor, y la variante de cobrar en la entrega;
  - el PIN, la recuperación de una venta dudosa, la clave de idempotencia, el bloqueo sin conexión y el recibo.

  Los medios de pago se muestran como botones, al estilo del modelo, pero el cobro sigue siendo dividido. El botón principal sigue llamándose «Cobrar».
- **R10 Logo del negocio.**
  - La barra lateral pide `api.empresa()` una vez por sesión para ADMINISTRADOR, VENDEDOR y CLIENTE, y usa `obtenerLogo(logoUrl)` (`servicios/logo.js`), que guarda la imagen por usuario.
  - Si no hay logo o falla, muestra las iniciales del nombre.
- **R11 Reglas de estilo que hay que respetar** (`web/src/estilos/*.prueba.js`).
  - Los tonos nuevos de las fichas (morado, verde, naranja y azul, cada uno con fondo suave y trazo) entran a `tokens.css` y a la lista de contraste de `tokens.prueba.js`.
  - Toda hoja CSS nueva se agrega a la lista de `pantallas.prueba.js`. Las clases compartidas van en `comun.css` o `armazon.css`.
  - Los botones de solo ícono miden al menos 44 px (`toque.prueba.js`).
  - Se respetan las reglas de `capas.prueba.js` para la barra, el velo y el cajón.
  - Se agrega una prueba que prohíbe colores hex fuera de `tokens.css`.
- **R12 Detalles.**
  - `ResumenCifras` recibe el ícono por una prop nueva (`icono`, `tonoIcono`). `tono` sigue siendo el color del valor.
  - «Salir» puede verse solo como ícono, pero su nombre accesible sigue siendo «Salir».
  - La ruta «Espacio de trabajo / X» ya existe: solo cambia de estilo.

## Revisión 3 — modo oscuro (pedido del usuario, 2026-12-12)

- **R13 Modo oscuro.** El modelo no lo trae: se diseña con la misma identidad morada.
  - **Tema inicial:**
    - Al abrir SGIP sigue el ajuste del sistema operativo (`prefers-color-scheme`).
    - Un botón de ícono sol/luna en la barra superior cambia entre claro y oscuro. Tiene `aria-label`: «Activar modo oscuro» o «Activar modo claro». Mide 44 px.
    - La elección se guarda en el navegador (`localStorage` `sgip.tema`, valores `claro` u `oscuro`; no es dato sensible) y manda sobre el ajuste del sistema.
  - **Aplicación:**
    - El tema se aplica como `data-tema="oscuro"` en `<html>` antes de que React dibuje, para que no haya destello claro.
    - `color-scheme` acompaña al tema, para que los controles nativos (selectores, barras de desplazamiento) también cambien.
  - **Colores:**
    - Están todos en `tokens.css`: un bloque `:root[data-tema="oscuro"]` redefine cada token de color, incluidos los tonos de las fichas y el velo.
    - La lista de contraste de `tokens.prueba.js` se prueba también con los valores oscuros: textos 4,5:1, bordes de control y trazos de ícono 3:1.
  - **Qué abarca:** todas las pantallas, incluida la de acceso, y las gráficas, que usan tokens. Las fotos y logos no cambian.
  - **Qué no cambia:** lo impreso (recibo de la caja con `@media print`) y los PDF del servidor siguen en claro.
  - **Verificación:** las capturas de cada etapa se toman en claro y en oscuro.
