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
| **A. Ruta nueva `GET /api/v1/productos/lista` que devuelve una página**, como `GET /clientes/lista` y `GET /cotizaciones` (patrón `PaginaDeClientes`) | **Elegido** *(decisión del orquestador)*: sigue el patrón del proyecto y no rompe a los buscadores que usan la lista corta |
| B. Cambiar `GET /productos` para que devuelva una página | Descartado: obliga a cambiar compras, impuestos e inventario sin beneficio |
| C. Paginar solo en el front sobre una lista grande | Descartado: no cumple el tiempo ni el máximo de 100 del RF-16 |

## 4. Diseño

### 4.1 Servidor

- **Ruta:** `GET /api/v1/productos/lista` con `busqueda`, `categoria`, `proveedor`, `estado` (los mismos de hoy) y
  `pagina` (desde 0, por omisión 0) y `tamano` (por omisión **25**, máximo **100**).
- **Validación:** `tamano` menor que 1 o mayor que 100, o `pagina` negativa → **400** con el formato de errores de
  siempre. *(decisión del orquestador: el RF-16 pide 400 para «una petición mayor»; no se recorta en silencio)*.
- **Reglas por rol:** las de `listar` hoy: filtrar por proveedor es del administrador (403 para los demás) y cada
  elemento se recorta con `segunQuienPregunta`. Se reutiliza el mismo código, no se copia.
- **Respuesta:** `PaginaDeProductos(List<VistaDeProducto> elementos, int pagina, int tamano, long total)`, como
  `PaginaDeClientes`.
- **Consulta:** `ConsultaCatalogo` gana una lectura paginada sobre `v_precios_producto` con los mismos filtros que
  `listar` y `ORDER BY nombre, producto_id` (el desempate evita A1) con `LIMIT :tamano OFFSET :desde`, y un
  `COUNT(*)` con los mismos filtros. Ambas con `empresa_id = :empresa` de la sesión (A3). La lista corta de hoy
  también pasa a `ORDER BY nombre, producto_id` (sin costo y quita el mismo riesgo).
- Una página más allá del final devuelve `elementos` vacío con el `total` real (no es error), como cotizaciones.

### 4.2 Pantalla del catálogo

- `api.catalogoPagina({ busqueda, categoria, proveedor, estado, pagina })` → `GET /productos/lista`.
- `Catalogo.jsx` pide la página en vez de la lista. **La página vive en la URL** (`?pagina=`, desde 0, como
  `ListaCotizaciones`) para que «Atrás» del navegador funcione; **cualquier cambio de filtro vuelve a la página 0**
  (A4). Si llega una página vacía con `total > 0` (por ejemplo, alguien borró productos), se vuelve a la última
  página que existe, como `ListaCotizaciones` con `fueraDeRango`.
- Bajo la tabla o las tarjetas va el componente común `Paginacion` (total + Anterior / Siguiente), con etiqueta
  «Páginas del catálogo», singular «producto», plural «productos». El texto «Se muestran los primeros 50…» y
  `LIMITE_DEL_SERVICIO` desaparecen: `Paginacion` ya anuncia el total.
- **Filtro de estado desde la URL** *(decisión del orquestador; arreglo de paso)*: el Panel enlaza a
  `/catalogo?estado=CRITICO` («Ver todas las existencias críticas»), pero hoy la pantalla no lee la URL y muestra
  todo. Con este cambio, `estado` se toma de la URL al entrar.
- Al cambiar de página, el foco va al título de la lista (o al primer elemento enfocable de la tabla), como hacen las
  otras listas paginadas, y la página vuelve arriba.

## 5. Pruebas (TDD)

- **Servidor sin base:** el controlador: valores por omisión (0 y 25), 400 con `tamano=0`, `tamano=101` y
  `pagina=-1`, 403 al vendedor que filtra por proveedor, y el vendedor recibe los elementos recortados (sin costo).
- **Con base (`@Tag("conBase")`):** dos empresas; 60 productos en A (varios con el mismo nombre) y 5 en B: las tres
  páginas de 25 de A juntan los 60 identificadores **sin repetir ni faltar**; `total` = 60; nada de B aparece; los
  filtros reducen el total igual que la lista corta.
- **Rendimiento (`@Tag("conBase")`, como `InformesRendimientoConBaseTest`):** 10 000 productos en una empresa;
  200 peticiones de página con filtros variados (texto, categoría, estado, página alta); el percentil 95 del tiempo
  de la consulta (página + total) es menor de 1 s.
- **Front:** `Catalogo` pide `/productos/lista` con `pagina` de la URL; cambiar un filtro quita `pagina` de la URL;
  muestra `Paginacion` con el total; `?estado=CRITICO` filtra al entrar; página vacía con total > 0 vuelve a la
  última; las pruebas viejas del texto de 50 se retiran.
- **E2E:** el recorrido existente «Ver todas las existencias críticas» (04-informes) comprueba además que la lista
  muestra solo productos en estado crítico.

## 6. Documentación

`docs/api.md` (fila nueva y modelo `PaginaDeProductos`), el caso de uso del catálogo si menciona el tope de 50, el
manual de usuario del catálogo y `docs/manual-tecnico.md` si lista RF-16 como parcial. El informe no se toca.

## 7. Lo que queda al implementador

Nombres internos, la forma de reutilizar el recorte por rol entre `listar` y la ruta nueva, y cómo se generan los
10 000 productos en la prueba de rendimiento (inserción por lotes).
