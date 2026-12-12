# Logo de la empresa en el recibo y en la cotización (RF-64) — diseño

Fecha: 2026-12-11 · Rama: `feat/rf64-logo-documentos` · Tamaño: cambio pequeño (diseño corto).
Revisión 2: incorpora la revisión EGM en frío (detalles de código y preparación para implementar).

Las decisiones sin respaldo en un documento anterior van marcadas *(decisión del orquestador)*: el usuario pidió
avanzar sin preguntas de alcance (2026-11-25) y continuar con el desarrollo principal después de la entrega
(2026-12-11).

## 1. Intención

RF-64 (Tabla 8 del informe): «Registrar el logo de la empresa para encabezar el catálogo exportable y los
documentos que emite. El logo se conserva entero, sin recorte ni deformación, y se sirve acotado a la empresa del
usuario autenticado».

Hoy está a medias: el administrador sube el logo en «Mi empresa» (`POST /api/v1/empresa/logo`; los logos nuevos se
guardan como PNG de lado máximo 400 px, sin recorte) y se sirve (`GET /api/v1/empresa/logo`), pero **ningún
documento lo imprime** (`docs/api.md`, CU-29). Este cambio lo lleva a los documentos que el sistema emite hoy:

1. el recibo que la caja muestra e imprime (`ReciboImprimible.jsx` + `imprimir.js`, tirilla de 80 mm). Es el que
   el cajero usa: sus dos botones, «Imprimir» y «Descargar PDF», pasan por la impresión del navegador;
2. el recibo en PDF del servidor (`ReciboPdf`, `GET /api/v1/ventas/{id}/recibo.pdf`), que la pantalla no llama hoy
   pero la API ofrece;
3. la cotización en PDF (`CotizacionPdf`, tamaño carta).

## 2. Objetivos, no objetivos y antiobjetivos

- **Objetivo:** con logo, los tres documentos lo llevan arriba, en su primera página; sin logo, salen **idénticos a
  hoy**.
- **No objetivo:** el catálogo exportable (no existe todavía); rediseñar el recibo o la cotización; guardar el logo
  por venta; convertir el logo a blanco y negro para la impresora térmica.
- **Antiobjetivos** (fallar aunque «funcione»):
  - **A1.** Que una venta o una cotización no se pueda imprimir o descargar porque el logo falta en el disco, está
    dañado o tarda en cargar.
  - **A2.** Que el logo de una empresa aparezca en un documento de otra, también en el mismo navegador tras cerrar
    sesión.
  - **A3.** Que el logo salga recortado o deformado.
  - **A4.** Que cada respuesta de venta cargue los bytes del logo.

## 3. Enfoques considerados

| Enfoque | Qué implica | Veredicto |
|---|---|---|
| **A. El servidor dibuja el logo en los dos PDF; la pantalla lo pide aparte una vez y lo reutiliza** | Los controladores leen el PNG y se lo pasan a los generadores de PDF; el front lo pide con la sesión y lo pinta en el recibo | **Elegido** *(decisión del orquestador)*: no cambia ningún contrato JSON y cada documento usa la misma fuente |
| B. El logo viaja dentro del JSON del recibo (data URI) | Unos 30-100 KB más en cada venta y en cada reimpresión | Descartado: A4 |
| C. Solo en los PDF del servidor | El recibo que el cajero imprime de verdad queda sin logo | Descartado: no cumple el requisito en el documento que se usa |

## 4. Diseño

### 4.1 Reglas comunes

- **Qué logo:** el **actual** de la empresa, también al reimprimir una venta vieja *(decisión del orquestador)*. Los
  datos de texto del recibo sí son los de la fecha de la venta (V48), pero el recibo no es documento fiscal y
  guardar una copia del logo por venta no aporta nada hoy. Queda escrito en el Javadoc de `ReciboPdf`.
- **De qué empresa:** la **de la sesión** (`ContextoEmpresa.empresaActual()`), que es la misma de la venta o la
  cotización porque estas ya se buscan filtradas por ella. No se amplía el DTO `Recibo` ni `EmpresaResumen`.
  `AlmacenArchivos` ya ancla la ruta bajo `empresa-N/` y bajo la raíz.
- **Tamaño (una sola regla para los tres documentos)** *(decisión del orquestador)*: el logo **se encaja en una caja
  máxima conservando la proporción** («contain»): se escala, hacia arriba o hacia abajo, hasta tocar el ancho o el
  alto de la caja, y se centra en el otro eje. Un logo pequeño puede verse pixelado; es preferible a uno ilegible de
  7 mm, y el administrador puede subir uno mejor. Cajas:
  - recibo (pantalla y PDF): **50 mm × 20 mm**, centrado;
  - cotización: **60 mm × 22 mm**, alineado a la izquierda.
  La cuenta vive en una función pura, `CajaDeLogo.encajar(anchoPx, altoPx, anchoMax, altoMax)` → `(ancho, alto)` en
  puntos, probada aparte. En pantalla, la misma regla es CSS: `width: 50mm; height: 20mm; object-fit: contain`.
- **Transparencia:** el servidor **aplana el logo sobre blanco** antes de dibujarlo (imagen RGB, sin canal alfa),
  para que una impresora o un visor no pinte de negro lo transparente. En pantalla, `.recibo-logo` lleva fondo
  blanco. No se pasa a escala de grises: lo hace el controlador de la impresora térmica.
- **Primera página solamente:** el recibo PDF largo y la cotización de varias páginas llevan el logo solo en la
  primera página. Las siguientes de la cotización siguen con su encabezado de una línea, como hoy.

### 4.2 Servidor

- **`LogoDeEmpresa`** (componente nuevo, paquete `logica`):
  `Optional<BufferedImage> deLaEmpresaActual()`. Lee la empresa de la sesión; si no tiene `logoRuta`, vacío. Si
  tiene: `AlmacenArchivos.leer(logoRuta)`; si pasa de **2 MB**, vacío; lee el ancho y el alto con un `ImageReader`
  **antes** de decodificar y, si alguno pasa de **2000 px**, vacío; decodifica y aplana sobre blanco.
  Atrapa `IOException` y `RuntimeException` (no `Error`) y devuelve vacío con un `WARN` que nombra **solo el
  `empresaId` y la clase de la excepción**, nunca el mensaje (que trae la ruta). Un aviso por documento, sin
  limitar: un logo roto debe notarse en el registro.
- **Firmas** *(decisión del orquestador)*: los generadores reciben el logo por parámetro y siguen sin leer disco ni
  sesión, para probarlos sin base:
  - `ReciboPdf.generar(Recibo recibo, Optional<BufferedImage> logo)`;
  - `CotizacionPdf.generar(CotizacionDetalle cotizacion, EmpresaResumen empresa, Optional<BufferedImage> logo)`.
  `VentasControlador.reciboEnPdf` y `CotizacionesControlador.pdf` llaman a `LogoDeEmpresa` y pasan el resultado.
  No quedan sobrecargas sin logo: las pruebas existentes pasan `Optional.empty()`.
- **`ReciboPdf`:** una pieza nueva de imagen en la `Hoja`, con su alto en el cálculo de dos pasadas, **antes** del
  nombre de la empresa y separada por `SEPARACION`.
- **`CotizacionPdf`:** con logo, el bloque izquierdo del encabezado de la primera página es: el logo, 4 pt de
  separación y el nombre comercial en **12 pt negrita** (en vez de 20 pt), y debajo los datos de siempre. El alto del
  bloque se calcula con el logo ya encajado y entra en `arriba = Math.max(izquierda, derecha) + 6f`, de modo que la
  tabla empieza donde corresponde y la paginación usa ese alto real. El bloque derecho no cambia (el logo ocupa como
  mucho 170 pt; las fechas empiezan en 330 pt). Sin logo, todo como hoy. Se corrige el Javadoc que dice que el
  nombre ocupa el lugar del logo «mientras la empresa no pueda subirlo».
- Dibujo: `LosslessFactory.createFromImage(documento, imagen)`, un objeto de imagen por documento (PDFBox no es
  seguro entre hilos; misma regla que la fuente).

### 4.3 Front

- **Caché en dos módulos, para no crear un ciclo** (`sesion.js` es una hoja y `api.js` la importa):
  - `servicios/logoEnMemoria.js`, hoja sin importaciones: guarda `{ usuarioId, promesa, url }`, un contador de
    generación y `vaciarLogo()`, que sube la generación y revoca la URL guardada con `URL.revokeObjectURL`.
  - `servicios/logo.js`: `obtenerLogo(logoUrl)` devuelve una promesa de URL de blob o `null`. Usa
    `imagenAutenticada(logoUrl)` de `api.js` (ya pide con la sesión y no cierra sesión ante un 401). Comparte la
    promesa en vuelo entre llamadas; la clave es el `usuarioId` de `leerSesion()` (la sesión guardada no trae la empresa, y cada usuario pertenece a una sola), y si cambió, vacía primero. Un
    fallo **no se guarda**: la próxima llamada reintenta. Si al resolver la generación ya cambió, revoca su URL y
    devuelve `null`.
- **Quién vacía:** `borrarSesion()` de `sesion.js` llama a `vaciarLogo()` (por ahí pasan todos los cierres: botón,
  401, cambio de clave). `api.subirLogo` lo llama tras subir con éxito.
- **Caja:** ya tiene `GET /empresa` (`datosDeLaEmpresa`) con `logoUrl`. Un efecto sobre `logoUrl` llama a
  `obtenerLogo` (precarga al abrir la caja) y guarda la URL en el estado; `ReciboImprimible` recibe `logo` (URL o
  `null`) y, si hay, pinta `<img className="recibo-logo" alt="" src={logo}>` arriba del nombre. El `alt` es vacío
  *(decisión del orquestador)*: el nombre de la empresa va escrito justo debajo y un lector de pantalla lo leería
  dos veces. Sin logo no hay nodo `.recibo-logo`.
- **Si la precarga no ha terminado** cuando sale el recibo, el recibo se muestra sin logo y lo gana al llegar; si se
  imprime antes, sale sin logo *(decisión del orquestador: limitación aceptada; la venta tarda más que la precarga
  en la práctica, y no se demora una impresión por una imagen)*.
- **`imprimirRecibo()` pasa a devolver `Promise<void>`:**
  1. si ya hay una impresión en curso, devuelve la misma promesa (un doble clic no imprime dos veces);
  2. espera a que cada `<img>` de `.recibo` termine (`load` o `error`; si ya está `complete`, no espera), con un
     tope total de **2 s**;
  3. solo después clona, mide el alto y fija el `@page`, como hoy;
  4. un error de `window.print()` limpia y **rechaza** la promesa.
  En `Caja.jsx` los dos botones llaman `imprimirRecibo().catch(...)` y muestran el error con el aviso de error que
  la caja ya usa.

## 5. Pruebas (TDD)

- **`CajaDeLogo.encajar`:** logo cuadrado, muy ancho (400×40), muy alto (40×400) y diminuto (40×20): nunca pasa de
  la caja, toca uno de sus lados y la proporción se conserva con tolerancia de 0,01.
- **`LogoDeEmpresa`:** sin `logoRuta`; archivo ausente; PNG truncado; más de 2 MB; 3000 × 100 px; un JPEG válido
  (logo antiguo) se acepta; un PNG con alfa sale sin alfa y lo transparente queda blanco. El `WARN` no contiene la
  ruta.
- **`ReciboPdf` y `CotizacionPdf`** (sin base, con `Optional`): sin logo, el texto (`PDFTextStripper`) y el número
  de páginas son los mismos que hoy (las pruebas existentes siguen verdes pasando `Optional.empty()`); con logo, la
  **primera página tiene exactamente una imagen** entre sus `XObject` y las demás ninguna; en la cotización con
  logo, el texto sigue completo y una cotización larga reparte las filas sin solaparlas con el encabezado (la
  primera fila empieza debajo del bloque más alto).
- **Con base, aislamiento:** dos empresas con logos distintos (colores sólidos distintos); el PDF que pide cada una
  lleva su color y no el de la otra.
- **Front:** `ReciboImprimible` con `logo` pinta `.recibo-logo` y sin él no existe el nodo; `obtenerLogo` comparte
  la promesa en vuelo, no guarda fallos, `vaciarLogo` durante una petición en vuelo deja la caché vacía y revoca la
  URL que llegue tarde, y cambiar de `usuarioId` no devuelve el logo anterior; `borrarSesion` vacía;
  `imprimirRecibo` imprime aunque la imagen no cargue (temporizadores falsos, 2 s), no imprime dos veces con dos
  llamadas seguidas y rechaza si `print` falla.
- **E2E (Chrome):** el administrador sube un logo en «Mi empresa», hace una venta y el recibo muestra
  `.recibo .recibo-logo` con `naturalWidth > 0`. El PDF del servidor queda cubierto por las pruebas del backend.

## 6. Documentación

- `docs/api.md`: quitar la frase de que ni el recibo ni la cotización lo imprimen (filas de `POST /empresa/logo` y
  de las notas de RF-64), y decir que `recibo.pdf` y el PDF de la cotización llevan el logo si existe.
- `docs/casos-de-uso/CU-29`: quitar «RF-64 construido a medias».
- El manual de usuario, si nombra el logo.
- Javadoc de `ReciboPdf` (qué logo se usa al reimprimir) y de `CotizacionPdf`.
- El informe no se toca en esta rama.

## 7. Lo que queda al implementador

El orden interno de las piezas dentro de las reglas anteriores, los nombres de variables y de pruebas, y cómo se
recorren los `XObject` en las pruebas.
