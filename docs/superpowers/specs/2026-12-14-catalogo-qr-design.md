# Catálogo con código QR (plan Pro)

Fecha: 2026-12-14 · Estado: aprobado por el usuario en la conversación (propuesta del 2026-12-13, respuesta «continua»; permiso para descargar `uqr`: «si»). Ajustado tras la revisión EGM del mismo día.

## 1. Qué es y por qué

La landing y la tabla de planes prometen al plan Pro un «Catálogo con código QR». Es la única promesa de la tabla que todavía no existe (spec de planes y límites, §7). El diseño de referencia (Figma, landing) lo describe así: «Tu catálogo listo para compartir. Publica productos y precios en un enlace profesional que tus clientes pueden consultar».

Uso real: el dueño imprime un cartel con el QR y lo pone en el mostrador o lo comparte por WhatsApp. El cliente lo escanea con el celular, sin cuenta ni contraseña, y ve qué hay y a qué precio.

## 2. Metas, no metas y anti-metas

**Metas**
- Una página pública, sin sesión, con el nombre y el logo del negocio y sus productos activos. Cada producto muestra foto (si tiene), nombre, presentación, categoría, precio de contado con IVA y la marca «Disponible» o «Agotado». La página tiene buscador, filtro por categoría y paginación.
- Una pantalla de administrador, «Catálogo QR», con estas acciones:
  - encender o apagar el catálogo;
  - ver el QR;
  - copiar el enlace;
  - imprimir un cartel con el QR;
  - cambiar el enlace (el viejo deja de funcionar).
- La función es solo del plan Pro, y la prueba gratuita vigente cuenta como Pro. En los otros planes la pantalla aparece con candado, como las demás funciones.

**No metas**
- Pedidos, carrito o pagos desde el catálogo.
- Un dominio propio o una URL bonita con el nombre del negocio.
- Publicar en internet: hoy SGIP corre en local. Esto se cubre en §7.
- Un límite de peticiones por IP en las rutas públicas (§5).

**Anti-metas: si pasa esto, fracasó aunque funcione**
- La página pública muestra costos, proveedores, la cantidad exacta en existencia, productos inactivos o datos de otra empresa.
- Algo queda publicado sin que el administrador lo haya encendido.
- Un enlace viejo sigue funcionando después de «Cambiar enlace».
- Un negocio que ya no es Pro sigue mostrando su catálogo.
- Las respuestas dejan distinguir «el enlace no existe» de «está apagado» o de «el plan no lo incluye».

## 3. Enfoques considerados

1. **Enlace con clave aleatoria, guardada en la empresa (elegido).** El enlace es `/c/<clave>`. La clave tiene 192 bits de `SecureRandom` y se escribe en base64url, sin relleno, en 32 caracteres. No se puede adivinar, se revoca cambiándola y no revela el nombre del negocio. El costo es que el enlace es feo, algo que al cliente no le importa porque lo abre con el QR.
2. **Enlace con el nombre del negocio (`/c/ferreteria-el-tornillo`).** Es bonito, pero se puede adivinar y recorrer, y revocarlo exige cambiar el nombre. Se descarta.
3. **Catálogo en PDF que el administrador descarga y comparte.** No necesita rutas públicas, pero queda desactualizado al día siguiente y no tiene «Disponible» o «Agotado» en vivo. No cumple «enlace que tus clientes pueden consultar». Se descarta.

## 4. Diseño

Este apartado ya incorpora la revisión EGM del 2026-12-14 (dos revisores: diseño y preparación). Las decisiones están en §5.

### 4.1 Datos (migración V56)

Se agregan dos columnas a `empresas`:
- `catalogo_clave CHAR(32) CHARACTER SET ascii COLLATE ascii_bin NULL UNIQUE`. La colación binaria importa porque base64url distingue mayúsculas.
- `catalogo_activo BOOLEAN NOT NULL DEFAULT FALSE`.

Ninguna empresa queda publicada por la migración. La clave se crea la primera vez que se enciende y se guarda en claro: es un enlace de capacidad, no una contraseña, y el administrador necesita volver a ver su QR.

La clave la genera un servicio con `SecureRandom`: 24 bytes en base64url sin relleno, que dan 32 caracteres. Si choca con el `UNIQUE`, reintenta hasta 3 veces.

Las columnas **no** se mapean en la entidad `Empresa`: `ddl-auto validate` ignora las columnas que no están mapeadas. Las lee y escribe un repositorio JDBC propio, para que `EmpresaResumen`, que `GET /empresa` entrega también al vendedor, nunca pueda llevar la clave.

`diccionario-de-datos.md` se actualiza.

### 4.2 Plan

`Funcion.CATALOGO_QR(Plan.PRO, "catálogo con código QR")`. El comentario de `Funcion.java` que dice que el catálogo QR «no está hasta que exista» se actualiza.

Se agrega en el front:
- `CATALOGO_QR: 'PRO'` en `web/src/servicios/plan.js`;
- su texto en `QUE_HACE` de `componentes/PlanNoIncluido.jsx`;
- `/catalogo-qr` en `CERRADAS_POR_PLAN` de `App.jsx`, para que sin el plan la pantalla se sustituya por `PlanNoIncluido` y no solo se marque el menú.

Hay pruebas que fijan la lista exacta de funciones y se actualizan:
- `PlanTest`, `ServicioMiPlanTest`, `EmpresaPlanControladorTest` y `PlanApiConBaseTest`;
- `MenuLateral.plan.prueba.jsx`, `MiPlan.prueba.jsx` y `secciones.prueba.js`.

Encender y cambiar el enlace exigen la función (`ValidadorDePlan.exigir` → 403 `PLAN_NO_INCLUYE`). Apagar no la exige.

Las tres son escrituras, así que `FiltroEmpresaActiva` las bloquea en modo consulta, y eso no cambia. No hace falta excepción porque en modo consulta el catálogo ya no se publica (§4.4).

Bajar de plan no apaga la bandera: la página pública deja de responder mientras la puerta no se cumpla, y vuelve con el mismo enlace si el negocio regresa a Pro.

### 4.3 API del administrador (`ADMINISTRADOR`, empresa de la sesión)

| Método | Ruta | Qué hace |
|---|---|---|
| `GET` | `/api/v1/empresa/catalogo-publico` | 200 `{ activo, clave }`. `clave` es `null` si nunca se encendió. |
| `PUT` | `/api/v1/empresa/catalogo-publico` | Cuerpo `{ activo: boolean }`, obligatorio. Encender exige el plan y crea la clave si falta. Responde 200 con el mismo cuerpo que el `GET`. |
| `POST` | `/api/v1/empresa/catalogo-publico/clave` | Cambia la clave y exige el plan. Responde 200 con el mismo cuerpo que el `GET`. |

### 4.4 API pública (`GET` sin sesión)

| Ruta | Respuesta |
|---|---|
| `GET /api/v1/publico/catalogos/{clave}` | `{ negocio, tieneLogo, categorias: [{ categoriaId, nombre }] }`. Solo las categorías con al menos un producto activo. |
| `GET /api/v1/publico/catalogos/{clave}/productos?busqueda&categoria&pagina` | `{ elementos, total, pagina, tamano }`. Detalle en las notas de abajo. |
| `GET /api/v1/publico/catalogos/{clave}/productos/{productoId}/imagen` | La miniatura guardada de la imagen principal. |
| `GET /api/v1/publico/catalogos/{clave}/logo` | El logo del negocio. |

Notas sobre la ruta de productos:
- `tamano` es fijo en 24 y no se acepta como parámetro.
- El orden es por nombre y luego por `productoId`.
- `pagina` negativa o que no es número da 400. Una página que pasa de la última devuelve `elementos: []`.
- `busqueda` admite hasta 60 caracteres (si pasa, 400) y compara **solo con el nombre** del producto. No se usa `ConsultaCatalogo.FILTROS`, que también busca en código y SKU, porque permitiría confirmar un SKU tanteando.
- Cada elemento lleva `{ productoId, nombre, presentacion, categoria, precio, disponible, tieneImagen }`.
- `precio` es `totalContado`, el total de contado con IVA. Vale `null` en dos casos, y entonces la página escribe «Pregunta el precio»:
  - si `totalContado` es null, porque no hay regla de margen;
  - si `tributacionSinConfigurar = 1`, porque ese total puede no traer el IVA. Mejor no mostrar un precio menor que el del mostrador.
- `disponible` es `existencia > 0`, sobre el campo `existencia` y no sobre `estadoStock`.

**La puerta.** Cada ruta pública hace las comprobaciones en este orden:
1. Valida la forma de la clave con `[A-Za-z0-9_-]{32}`, sin tocar la base.
2. Resuelve la clave con **una sola consulta**, que une `empresas` con `suscripciones` y trae el estado, el fin de la prueba, el plan guardado y `catalogo_activo`.
3. Solo después valida `pagina`, `busqueda` y `categoria`. Así un 400 nunca dice si la clave existe.

La puerta responde «no disponible» si se da cualquiera de estos casos:
- la forma de la clave no es válida, o la clave no existe;
- `catalogo_activo` es falso;
- la empresa está `DESACTIVADA`;
- la empresa está en modo consulta, es decir, `PRUEBA` con la prueba vencida;
- el plan efectivo no incluye `CATALOGO_QR`. El plan efectivo es Pro con la prueba vigente y, si no, el plan guardado: se calcula como `ServicioPlan`, a partir de la misma fila.

La empresa sale **solo** de la clave. Ningún método de estas rutas lee `ContextoEmpresa`, y por eso no se reutilizan `ServicioImagenes.miniaturaDe`, `ServicioProducto.pagina` ni `ImagenControlador`. Lo nuevo vive en un servicio y un repositorio propios que reciben `empresaId` explícito. Se puede llamar a `ConsultaCatalogo` solo con métodos que ya reciben `empresaId`, o escribir la consulta aparte.

La imagen exige, en la misma consulta:
- que el producto sea activo y de esa empresa;
- que la imagen sea la principal;
- que `miniatura_ruta` no sea null.

Si no hay miniatura guardada, la respuesta es «no disponible»: no se genera al vuelo en una ruta anónima.

**Un solo 404.** Hay una excepción propia, `CatalogoNoDisponibleException`, con su manejador. Responde 404 con un `ProblemDetail` de título y texto fijos, sin eco de la entrada. La usan todos los 404 de las rutas públicas:
- la puerta;
- el producto ajeno, inactivo o inexistente;
- el producto sin imagen;
- el negocio sin logo.

Una prueba compara byte a byte los cuerpos de varias causas.

**Lista blanca.** El DTO público se arma campo por campo, como `ProductoParaVenta.de`. Nunca lleva costo, proveedor, existencia, SKU, código, código de barras ni identificadores internos, salvo `productoId` y `categoriaId`.

**Cabeceras.** Todas las respuestas públicas, también las de error y las imágenes, llevan:
- `Cache-Control: no-store`, para que apagar o cambiar el enlace se note al instante;
- `Referrer-Policy: no-referrer`;
- `X-Robots-Tag: noindex`.

**Costo.** Cada petición cuesta la consulta de la puerta más una o dos consultas propias. La página de productos lleva una prueba de presupuesto: cuenta las sentencias, como `ContadorDeSentencias`, y su número no depende de cuántos productos haya.

### 4.5 Front

- **Pantalla `/catalogo-qr`** («Catálogo QR», solo administrador, grupo Operación, `funcion: 'CATALOGO_QR'`, ícono nuevo `qr` en `Icono.jsx`). Se registra en el mapa `paginas` de `App.jsx`.
  - Apagada, explica qué es y ofrece «Publicar catálogo».
  - Encendida, muestra:
    - el QR grande;
    - el enlace con «Copiar enlace»;
    - «Imprimir cartel»;
    - «Cambiar enlace», con confirmación en la propia pantalla y no con `window.confirm`;
    - «Dejar de publicar».
  - El enlace es `${window.location.origin}/c/${clave}`.
  - Sin el plan, la sustituye `PlanNoIncluido`, como `/importar` e `/informes`.
- **Cartel imprimible:** el nombre del negocio, el QR y «Escanea y mira nuestros productos y precios». Se imprime con `window.print()` y `@media print`, sin PDF del servidor.
- **Página pública `/c/:clave`.** Es una `<Route>` fuera de `ArmazonConSesion` y de `SoloConSesion`, como `/acceso`, y está pensada primero para el celular (390 px). Lleva:
  - la cabecera con el logo y el nombre del negocio;
  - el buscador y las píldoras de categoría;
  - las tarjetas como la pantalla 09 de la referencia: imagen o ícono de caja con tono de `tokens.css`, categoría, nombre, precio o «Pregunta el precio», y «Disponible» o «Agotado»;
  - el botón «Ver más» para la paginación;
  - el pie «Catálogo hecho con SGIP».

  Si la clave no sirve, la página dice «Este catálogo no está disponible», sin decir por qué. Pone `<meta name="referrer" content="no-referrer">` y `<meta name="robots" content="noindex">`.
- **Cliente de la página pública.** Es un `fetch` propio, **no** `pedir` de `servicios/api.js`, porque `pedir` añade `X-SGIP-Usuario` y cierra la sesión ante un 401. Usa `credentials: 'omit'` y no manda cabeceras de sesión. Las imágenes van como `<img src="/api/v1/publico/catalogos/{clave}/…">` directas, sin `imagenAutenticada`.
- **QR:** se dibuja en SVG en el navegador con `uqr` (`renderSVG` o `encode`). Ningún servidor externo genera el QR, porque la clave no debe salir del sistema.

### 4.6 Seguridad

- `ConfiguracionSeguridad` agrega **cuatro** `requestMatchers(HttpMethod.GET, …).permitAll()` exactos, con las plantillas de §4.4. No usa `/**`, para seguir la regla «nada de prefijos» del archivo.
- Una prueba de arquitectura recorre los `@GetMapping` bajo `/api/v1/publico/` y falla si alguno no está en esa lista de cuatro. Otra comprueba que un `POST` a esas rutas da 401.
- `FiltroCambioClave` deja pasar exactamente esos cuatro `GET`. Compara sobre la ruta tal como llegó, sin decodificar, como `esRutaDeLaCuenta`. Así, un administrador con la clave inicial pendiente que abra su catálogo no recibe 403.
- `FiltroSesion` no cambia. El front público no manda `X-SGIP-Usuario`, así que la cookie no autentica y no renueva la sesión.
- `FiltroEmpresaActiva` no cambia: los `GET` pasan sin consultar.

## 5. Decisiones del orquestador (el usuario las delegó)

- **Sin límite de peticiones por IP por ahora.** La clave de 192 bits hace inútil probar claves, cada respuesta está acotada (24 productos, búsqueda de 60 caracteres, número fijo de consultas) y SGIP hoy solo corre en local. Antes de publicar en internet se revisa y se agrega un limitador con el despliegue. Queda anotado en el manual técnico.
- **Precio con IVA de contado**, que es lo que se paga en el mostrador. El precio a crédito no se muestra. Si el total puede no traer el IVA, se muestra «Pregunta el precio».
- **«Disponible» o «Agotado», sin cifra:** la cantidad exacta es información del negocio.
- **Búsqueda solo por nombre**, para no filtrar SKU ni códigos.
- **En modo consulta no se publica** (revisión EGM): una prueba vencida con plan guardado Pro no debe seguir mostrando el catálogo de un negocio que ya no puede ni apagarlo.
- **Sin descripción larga del producto** en la primera versión.
- **El menú dice «Catálogo QR»**, como lo promete la landing, aunque ya exista «Catálogo», que es el inventario del administrador.

## 6. Dependencia nueva

`uqr` 0.1.3 en el front: licencia MIT, sin dependencias, 79 KB desempaquetada. El usuario autorizó la descarga el 2026-12-14 y ya está en la rama (commit 9943f15).

## 7. Restricción de despliegue

Hoy SGIP corre en el computador del usuario (`127.0.0.1:5173`), así que un celular no puede abrir ese enlace. En local, el catálogo se prueba desde el mismo equipo. Para que lo usen clientes reales hace falta el servidor publicado, que está pendiente.

El manual técnico lo dice en una línea. La pantalla «Catálogo QR» muestra un aviso cuando el origen es `localhost`, `127.0.0.1` o `[::1]`: «Este enlace solo abre en este computador hasta que SGIP esté publicado en internet».

## 8. Pruebas (criterios de aceptación)

**Backend (con base, `conBase`)**
- Encender crea la clave; volver a encender la conserva; apagar deja la clave.
- Cambiar la clave invalida la anterior: la ruta pública da 404.
- Con Emprende o Crece, encender y cambiar la clave dan 403 `PLAN_NO_INCLUYE`, y apagar da 200.
- La ruta pública da el mismo 404, idéntico byte a byte, en estos casos:
  - forma inválida;
  - clave inexistente;
  - apagado;
  - `DESACTIVADA`;
  - prueba vencida;
  - plan sin la función;
  - producto ajeno;
  - producto sin imagen;
  - negocio sin logo.
- Un `pagina=-1` con clave inexistente da 404, no 400.
- No aparecen productos inactivos ni de otra empresa.
- Con una sesión de la empresa B, la clave de A muestra los productos de A.
- Buscar por el SKU o el código de un producto no lo devuelve.
- El texto JSON no contiene `costo`, `existencia`, `proveedor`, `sku` ni `codigoBarras`.
- El precio vale `null` sin regla de margen y con `tributacionSinConfigurar = 1`.
- Paginación: tamaño 24, el total respeta los filtros, una página pasada la última viene vacía y una página negativa da 400.
- Las cabeceras `no-store`, `no-referrer` y `noindex` están en las respuestas de éxito, de error y de imagen.
- Presupuesto de sentencias de la página de productos.

**Seguridad**
- Las rutas públicas responden sin sesión; un `POST` a ellas da 401.
- Un usuario con el cambio de clave pendiente recibe 200 en un `GET` público.
- Las rutas del administrador sin sesión dan 401; con un vendedor, 403.
- La prueba de arquitectura de los cuatro `GET`.

**Front (Vitest)**
- La pantalla apagada y encendida, y `PlanNoIncluido` sin el plan.
- La confirmación de «Cambiar enlace».
- El aviso de localhost.
- El SVG del QR codifica el enlace: se decodifica la matriz de `encode` o se compara con `encode(enlace)`.
- La página pública: tarjetas, «Agotado», «Pregunta el precio», búsqueda, categoría, «Ver más», «no disponible», y que el `fetch` va sin credenciales ni `X-SGIP-Usuario`.

**E2E** (`web/e2e/13-catalogo-qr.spec.js`, con su propia empresa creada desde la plataforma, como `12-planes.spec.js`)
1. La empresa nueva está en prueba y rige como Pro. El administrador publica el catálogo.
2. Se abre `/c/<clave>` en un contexto de navegador sin sesión y se ven los productos.
3. Al cambiar el enlace, el viejo dice «no disponible» y el nuevo funciona.
4. La plataforma desactiva y activa la empresa, lo que termina la prueba. Luego le asigna Crece desde «Cambiar plan». El catálogo público dice «no disponible» y la pantalla muestra `PlanNoIncluido`.
5. Si `'BarcodeDetector' in window`, se lee el QR del SVG y se comprueba que da el enlace. Si no está, se omite solo ese paso, con una anotación, porque Vitest ya cubre el contenido del QR.

## 9. Lo que queda al constructor

- Los nombres de clases y componentes.
- La consulta SQL concreta de la página pública. Debe ser propia o usar métodos con `empresaId` explícito, y llevar un índice si el `EXPLAIN` lo pide.
- El tono de cada tarjeta sin imagen, tomado de `tokens.css`.
