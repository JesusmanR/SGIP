# Catálogo por páginas (RF-16) — diseño

Fecha: 2026-12-11 · Rama: `feat/rf16-catalogo-paginado` · Tamaño: cambio pequeño (diseño corto).

Las decisiones sin respaldo previo van marcadas *(decisión del orquestador)*: el usuario pidió avanzar sin preguntas
de alcance (2026-11-25) y continuar con el desarrollo principal (2026-12-11).

## 1. Intención

RF-16 (Tabla 8): «Consultar el catálogo con filtros por categoría, proveedor y estado de existencia, con
paginación. Percentil 95 inferior a 1 s sobre 10 000 referencias de la empresa consultada, medido con 200
peticiones. Página por omisión de 25 y máximo de 100; una petición mayor devuelve 400».

Hoy está a medias (informe v7, §14.8): los filtros existen, pero `GET /api/v1/productos` corta en 50 filas
(`ServicioProducto.listar`, `limite`) y la pantalla dice «Se muestran los primeros 50; afina la búsqueda o los
filtros» (`catalogo/ayudas.js`, `textoCuenta`). Con más de 50 productos, el resto no se puede ver sin filtrar.

## 2. Objetivos, no objetivos y antiobjetivos

- **Objetivo:** el catálogo se recorre entero por páginas de 25, con el total visible, con los mismos filtros y
  las mismas reglas por rol de hoy, y cumple el tiempo del RF-16.
- **No objetivo:** cambiar los buscadores que usan `GET /productos?busqueda=…&limite=N` (compras, impuestos,
  inventario): piden pocas filas a propósito y siguen igual. Ordenar por otras columnas. Elegir el tamaño de página
  en la pantalla.
- **Antiobjetivos:**
  - **A1.** Que un producto se repita o se salte al pasar de página (orden inestable con nombres iguales).
  - **A2.** Que el vendedor vea costo, proveedor o margen, o pueda filtrar por proveedor (hoy es 403).
  - **A3.** Que el total o la página mezclen productos de otra empresa.
  - **A4.** Que cambiar un filtro deje al usuario en una página que ya no existe.

## 3. Enfoques

| Enfoque | Veredicto |
|---|---|
| **A. Ruta nueva `GET /api/v1/productos/lista` que devuelve una página**, como `GET /api/v1/caja/clientes/lista` y `GET /api/v1/cotizaciones` (forma `PaginaDeClientes`) | **Elegido** *(decisión del orquestador)*: sigue el patrón del proyecto y no rompe a los buscadores que usan la lista corta |
| B. Cambiar `GET /productos` para que devuelva una página | Descartado: obliga a cambiar compras, impuestos, inventario y la caja sin beneficio |
| C. Paginar solo en el front sobre una lista grande | Descartado: no cumple el tiempo ni el máximo de 100 del RF-16 |

## 4. Diseño

Revisión 2: incorpora la revisión EGM (detalles de código).

### 4.1 Servidor

- **Ruta:** `GET /api/v1/productos/lista` con `busqueda`, `categoria`, `proveedor`, `estado` (los mismos de hoy) y
  `pagina` (desde 0, por omisión 0) y `tamano` (por omisión **25**, máximo **100**). La ruta literal no choca con
  `/productos/{productoId}` ni con `/productos/barras/{codigo}`.
- **Validación** *(decisión del orquestador, divergencia deliberada)*: clientes y cotizaciones **recortan** un tamaño
  mayor que el máximo; aquí el RF-16 exige **400** para «una petición mayor». En `ServicioProducto`, con
  `FiltroInvalidoException` (el 400 con ProblemDetail de `ManejadorErrores`): `tamano` < 1 o > 100, o `pagina` < 0.
  Textos: «El tamaño de página va de 1 a 100.» y «La página no puede ser negativa.». Un valor no numérico ya da 400
  por `MethodArgumentTypeMismatchException`. Orden: el 403 del filtro por proveedor (controlador) va antes que el
  400 (servicio).
- **Reglas por rol:** las de `listar` hoy. En el controlador se extrae un método privado que aplica el 403 del
  proveedor y devuelve si quien pregunta ve todo; lo usan `listar` y `lista`. Cada elemento pasa por el mismo
  `segunQuienPregunta`. El servicio nuevo usa el mismo `normalizarEstado`.
- **Respuesta:** `PaginaDeProductos(List<VistaDeProducto> elementos, int pagina, int tamano, long total)`.
- **Consulta:** `ConsultaCatalogo` gana **dos métodos nuevos** sin tocar la firma de `listar` (la usan
  `ServicioProducto` y `ServicioCajaProductos`, y muchos simulacros de prueba): `pagina(empresaId, busqueda,
  categoriaId, proveedorId, estado, desde, tamano)` con `ORDER BY nombre, producto_id LIMIT :tamano OFFSET :desde`
  y `contar(...)` con los mismos filtros (`COUNT(*)`). Ambos con `empresa_id = :empresa` de la sesión (A3). La
  página nueva usa dos sentencias; `listar` sigue siendo una. `listar` también pasa a `ORDER BY nombre,
  producto_id`: la caja verá el mismo orden salvo entre nombres iguales, y sus pruebas deben seguir verdes.
- Una página más allá del final devuelve `elementos` vacío con el `total` real (no es error), como cotizaciones.
- **Índice:** hoy no hay `(empresa_id, nombre)`. El implementador **mide primero** con la prueba de rendimiento; si
  el percentil 95 no baja de 1 s, o el `EXPLAIN` muestra un recorrido de productos de todas las empresas, añade la
  migración Flyway siguiente (`V54__…`, en `backend/src/main/resources/db/migration/`) con un índice
  `(empresa_id, nombre, producto_id)` y lo deja anotado en el comentario de la migración con la medida de antes y
  después. Si no hace falta, no se añade.

### 4.2 Pantalla del catálogo

- `api.catalogo` lo usa solo `Catalogo.jsx`: se **reemplaza** por `api.catalogoPagina({ busqueda, categoria,
  proveedor, estado, pagina })` → `GET /productos/lista`, y sus pruebas en `api.prueba.js` se adaptan (sin código
  muerto).
- **Modelo de estado** *(decisión del orquestador; lo mínimo)*: los cuatro filtros siguen en estado local, como hoy.
  La **página también es estado local** (no va a la URL; «Atrás» se comporta como hoy). Un solo estado guarda la
  respuesta completa `{ elementos, pagina, tamano, total }`.
  - Cambiar cualquier filtro pone la página en 0 **en el mismo manejador** que cambia el filtro (un solo render, sin
    una petición con filtro nuevo y página vieja).
  - El retardo de 300 ms sigue solo para el texto de búsqueda; cambiar de página o un `<select>` pide en seguida.
  - Mientras llega la página siguiente se conserva la anterior en pantalla (con el indicador de carga de hoy);
    `Paginacion` se muestra solo cuando hay respuesta.
  - Una página vacía con `total > 0` vuelve a la página 0, como `ListaCotizaciones`.
  - Al crear un producto ya no se antepone en la lista: se vuelve a la página 0 y se recarga (así el total y los
    filtros quedan bien). Las ediciones en el sitio de una fila siguen como hoy.
- Bajo la tabla o las tarjetas va `Paginacion` con etiqueta «Páginas del catálogo», singular «producto», plural
  «productos». `textoCuenta` y `LIMITE_DEL_SERVICIO` desaparecen (y su prueba): `Paginacion` anuncia el total.
- **Filtro de estado desde la URL** *(decisión del orquestador; arreglo de paso)*: el Panel enlaza a
  `/catalogo?estado=CRITICO`, pero hoy la pantalla no lee la URL. Al entrar, `estado` se toma de la URL **si es uno
  de `ESTADOS`**; si no, se ignora. Después la URL no se sincroniza con los filtros. `?producto=` (otro enlace del
  Panel) queda fuera de este cambio.
- **Foco al paginar:** fuera de alcance. Ninguna lista paginada del proyecto mueve el foco hoy; se deja igual.

## 5. Pruebas (TDD)

- **Servidor sin base:** el controlador: valores por omisión (0 y 25), 400 con `tamano=0`, `tamano=101` y
  `pagina=-1` (con su texto), 403 al vendedor que filtra por proveedor (antes que el 400), y el vendedor recibe
  `ProductoParaVenta` (sin costo) en `elementos`.
- **Con base (`@Tag("conBase")`), sobre la siembra de `PreciosPorEmpresaConBaseTest` o una propia del mismo
  estilo:** dos empresas; 60 productos en A (varios con el mismo nombre) y 5 en B: las tres páginas de 25 de A
  juntan los 60 identificadores **sin repetir ni faltar**; `total` = 60; nada de B aparece; los filtros reducen el
  total igual que la lista corta.
- **Rendimiento (`@Tag("conBase")`):** 10 000 productos en una empresa (inserción por lotes) y `ANALYZE TABLE`.
  Se mide el servicio (página + total, lo que pide la pantalla). 10 llamadas de calentamiento que no cuentan; luego
  **200** en este orden fijo: 50 sin filtro (páginas 0, 8, 16, …, 392), 50 con texto (un patrón distinto por llamada
  que coincida con parte de los nombres, página 0), 50 por categoría (página `i % 10`), 50 por estado (alternando
  dos estados, página 0). Se ordenan los 200 tiempos y el percentil 95 es la muestra en la posición 190 (base 1):
  debe ser < 1 s. Además una aserción del `EXPLAIN` de la página sin filtro: el acceso a `productos` usa un índice
  que empieza por `empresa_id`.
- **Front:** `Catalogo` pide `/productos/lista` con la página del estado; un filtro devuelve a la página 0 sin una
  petición intermedia; `Paginacion` con el total; `?estado=CRITICO` filtra al entrar y `?estado=basura` se ignora;
  página vacía con total > 0 vuelve a 0; crear un producto recarga la página 0. Los simulacros de `api.catalogo`
  (que devolvían listas) pasan a devolver `{ elementos, pagina, tamano, total }`.
- **E2E:** en el recorrido existente «Ver todas las existencias críticas» (04-informes), antes de escribir en el
  buscador se comprueba que el selector de existencia muestra «Stock bajo» y que ninguna fila visible tiene otra
  insignia de existencia; después, con el buscador, la fila del producto, como hoy. No se exige que el producto
  aparezca sin buscar (la base de e2e es compartida). Los demás e2e que usan `GET /productos` no cambian.

## 6. Documentación

`docs/api.md` (fila nueva y modelo `PaginaDeProductos`; la nota del 400 frente al recorte), el manual de usuario del
catálogo y `docs/manual-tecnico.md` si lista RF-16 como parcial. El informe no se toca.

## 7. Lo que queda al implementador

Nombres internos, la forma de reutilizar el recorte por rol entre `listar` y la ruta nueva, y cómo se generan los
10 000 productos en la prueba de rendimiento (inserción por lotes).
