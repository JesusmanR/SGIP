# Catálogo con código QR (plan Pro)

Fecha: 2026-12-14 · Estado: aprobado por el usuario en la conversación. El orquestador propuso el diseño el 2026-12-13 y el usuario respondió «continua». La librería del QR (`uqr`) se descarga solo con el permiso explícito del usuario (§6).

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
- Un límite de peticiones por IP en las rutas públicas. Se justifica en §5.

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

### 4.1 Datos (migración V56)

Se agregan dos columnas a `empresas`:
- `catalogo_clave CHAR(32) NULL UNIQUE`;
- `catalogo_activo BOOLEAN NOT NULL DEFAULT FALSE`.

Ninguna empresa queda publicada por la migración. La clave se crea la primera vez que se enciende y se guarda en claro. Es un enlace de capacidad, no una contraseña: el administrador necesita volver a ver su QR. `diccionario-de-datos.md` se actualiza.

### 4.2 Plan

`Funcion.CATALOGO_QR(Plan.PRO, "catálogo con código QR")`. El front tiene su espejo en `web/src/servicios/plan.js`; se agrega allí también.

Encender y cambiar el enlace exigen la función (`ValidadorDePlan.exigir` → 403 `PLAN_NO_INCLUYE`). Apagar siempre se puede.

Bajar de plan no apaga la bandera: la página pública deja de responder mientras el plan efectivo no incluya la función, y vuelve con el mismo enlace si el negocio regresa a Pro.

### 4.3 API del administrador (`ADMINISTRADOR`, empresa de la sesión)

| Método | Ruta | Qué hace |
|---|---|---|
| `GET` | `/api/v1/empresa/catalogo-publico` | `{ activo, clave }`. `clave` es `null` si nunca se encendió. |
| `PUT` | `/api/v1/empresa/catalogo-publico` | Cuerpo `{ activo: boolean }`. Encender exige el plan y crea la clave si falta. Responde con el mismo cuerpo que el `GET`. |
| `POST` | `/api/v1/empresa/catalogo-publico/clave` | Cambia la clave (exige el plan). Responde con el mismo cuerpo que el `GET`. |

Son escrituras, así que `FiltroEmpresaActiva` ya las bloquea en modo consulta. Eso no cambia.

### 4.4 API pública (`permitAll`, solo `GET`, prefijo exacto `/api/v1/publico/catalogos/{clave}`)

| Ruta | Respuesta |
|---|---|
| `GET /api/v1/publico/catalogos/{clave}` | `{ negocio, tieneLogo, categorias: [{ categoriaId, nombre }] }`. Solo categorías con al menos un producto activo. |
| `GET …/{clave}/productos?busqueda&categoria&pagina` | `{ elementos, total, pagina, tamano }`. `tamano` es fijo: 24. Orden por nombre y luego por `productoId`. Cada elemento lleva `{ productoId, nombre, presentacion, categoria, precio, disponible, tieneImagen }`. `precio` es el total de contado con IVA y vale `null` si el producto no tiene la tributación configurada; la página escribe entonces «Pregunta el precio». `disponible` es existencia > 0. Fuera de rango, la página responde 400, como `/productos/lista`. |
| `GET …/{clave}/productos/{productoId}/imagen` | La miniatura de la imagen principal. 404 si el producto no es activo, no es de esa empresa o no tiene imagen. |
| `GET …/{clave}/logo` | El logo del negocio. 404 si no tiene. |

**Una sola puerta.** Todas las rutas resuelven primero la clave a una empresa. Responden el mismo 404, con el mismo cuerpo, si:
- la clave no existe;
- `catalogo_activo` es falso;
- el plan efectivo no incluye `CATALOGO_QR`;
- la empresa está `DESACTIVADA`.

Una empresa en modo consulta (prueba vencida) cuenta como «el plan no lo incluye»: su plan efectivo deja de ser Pro.

**Lista blanca.** El DTO público se arma campo por campo, como `ProductoParaVenta.de`, para que un campo nuevo del catálogo no llegue solo a la calle. Nunca lleva costo, proveedor, existencia, SKU, código de barras ni identificadores internos fuera de `productoId` y `categoriaId`.

**Cabeceras.** `Cache-Control: no-store` en el JSON, para que apagar se note al instante. En las imágenes, `Cache-Control: private, max-age=300`.

### 4.5 Front

- **Pantalla `/catalogo-qr`** («Catálogo QR», solo administrador, `funcion: 'CATALOGO_QR'`, grupo Operación, ícono nuevo `qr`).
  - Apagado: explica qué es y muestra el botón «Publicar catálogo».
  - Encendido: el QR grande y el enlace con «Copiar enlace». Además, «Imprimir cartel», «Cambiar enlace» (con confirmación propia en la pantalla, no `window.confirm`) y «Dejar de publicar».
  - El enlace es `${window.location.origin}/c/${clave}`.
  - Sin el plan, la pantalla muestra el candado y el aviso «Disponible en el plan Pro», como las demás.
- **Cartel imprimible:** con el nombre del negocio, el QR y el texto «Escanea y mira nuestros productos y precios». Se imprime con `window.print()` y estilos `@media print`, sin PDF del servidor.
- **Página pública `/c/:clave`.** Va fuera de `SoloConSesion` y del armazón con menú, y está pensada primero para el celular (390 px). Lleva:
  - la cabecera con el logo y el nombre del negocio;
  - el buscador y las píldoras de categoría;
  - las tarjetas de producto, como la pantalla 09 del diseño de referencia: imagen o ícono de caja con tono, categoría, nombre, precio y la marca de disponibilidad;
  - el botón «Ver más» para la paginación;
  - el pie «Catálogo hecho con SGIP».

  Si la clave no sirve, la página dice «Este catálogo no está disponible». No dice por qué.

  La página pone `<meta name="referrer" content="no-referrer">`, para que la clave no viaje a otros sitios.
- **QR:** se dibuja en SVG en el navegador con la librería `uqr`. Ningún servidor externo genera el QR, porque la clave no debe salir del sistema.

### 4.6 Seguridad

- `ConfiguracionSeguridad` agrega `requestMatchers(HttpMethod.GET, "/api/v1/publico/catalogos/**").permitAll()` y nada más.
- `FiltroSesion`, `FiltroCambioClave` y `FiltroEmpresaActiva` deben dejar pasar esas rutas sin sesión, y con una sesión cualquiera sin cambiar nada.
- La empresa sale **solo** de la clave, nunca de la sesión.
- Una prueba de arquitectura o de seguridad fija que esa es la única ruta pública `GET` nueva.

## 5. Decisiones del orquestador (el usuario las delegó)

- **Sin límite de peticiones por IP.** La clave de 192 bits hace inútil probar claves. Lo publicado es lo que el dueño decidió mostrar, y la paginación de 24 acota cada respuesta. Un limitador se agregará cuando haya un servidor público, y su configuración va con el despliegue.
- **Precio con IVA de contado:** es lo que el cliente paga en el mostrador. El precio a crédito no se muestra.
- **«Disponible» o «Agotado», sin cifra:** la cantidad exacta es información del negocio.
- **Sin descripción larga del producto** en la primera versión: la tarjeta queda limpia, como en el diseño de referencia.

## 6. Dependencia nueva

`uqr` 0.1.3 en el front (licencia MIT, sin dependencias, 79 KB desempaquetada). Se descarga solo con el permiso explícito del usuario. Mientras tanto, el backend y la página pública se construyen sin ella. Si el usuario no da el permiso, el plan B es un codificador QR propio, verificado en Chrome con `BarcodeDetector`.

## 7. Restricción de despliegue

Hoy SGIP corre en el computador del usuario (`127.0.0.1:5173`). Un celular no puede abrir ese enlace. En local, el catálogo se prueba desde el mismo equipo. Para que funcione con clientes reales hace falta el servidor publicado, que está pendiente. El manual técnico lo dice en una línea, y la pantalla «Catálogo QR» muestra un aviso cuando el origen es `localhost` o `127.0.0.1`: «Este enlace solo abre en este computador hasta que SGIP esté publicado en internet».

## 8. Pruebas (criterios de aceptación)

**Backend (con base de datos, `conBase`)**
- Encender crea la clave, y volver a encender la conserva.
- Apagar deja la clave.
- Cambiar la clave invalida la anterior: la ruta pública da 404.
- Con Emprende o Crece, encender y cambiar la clave dan 403 `PLAN_NO_INCLUYE`, y apagar da 204 o 200.
- La ruta pública da el mismo 404 en los cuatro casos de §4.4.
- La ruta pública no muestra productos inactivos ni de otra empresa.
- El JSON público no contiene `costo`, `existencia`, `proveedor` ni `sku`. Esto se comprueba sobre el texto de la respuesta.
- La imagen de un producto de otra empresa da 404 con la clave propia.
- Paginación: tamaño 24, el total respeta los filtros y una página negativa da 400.

**Seguridad**
- La ruta pública responde sin sesión, y un `POST` a ella sigue dando 401.
- Las rutas del administrador sin sesión dan 401, y con un vendedor dan 403.

**Front (Vitest)**
- La pantalla, apagada y encendida, y su candado.
- La confirmación de «Cambiar enlace».
- La página pública: tarjetas, «Agotado», «Pregunta el precio», la búsqueda, la categoría, «Ver más» y «no disponible».
- El aviso de localhost.

**E2E** (`13-catalogo-qr.spec.js`, con su propia empresa)
1. Publicar el catálogo.
2. Abrir `/c/<clave>` en un contexto sin sesión y ver los productos.
3. Cambiar el enlace: el viejo dice «no disponible».
4. Pasar la empresa a Crece: candado y «no disponible».
5. Leer el QR del SVG con `BarcodeDetector` en Chrome y comprobar que da el enlace.

## 9. Lo que queda al constructor

- Los nombres de las clases.
- La consulta SQL concreta. Debe reutilizar `v_precios_producto` o la consulta de `/productos/lista`, y tener un índice si el `EXPLAIN` lo pide.
- El reparto de componentes del front.
- El tono de cada tarjeta sin imagen, tomado de `tokens.css`.
