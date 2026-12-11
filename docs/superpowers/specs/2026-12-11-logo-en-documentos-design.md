# Logo de la empresa en el recibo y en la cotización (RF-64) — diseño

Fecha: 2026-12-11 · Rama: `feat/rf64-logo-documentos` · Tamaño: cambio pequeño (diseño corto).

Las decisiones sin respaldo en un documento anterior van marcadas *(decisión del orquestador)*: el usuario pidió
avanzar sin preguntas de alcance (2026-11-25) y continuar con el desarrollo principal después de la entrega
(2026-12-11).

## 1. Intención

RF-64 (Tabla 8 del informe): «Registrar el logo de la empresa para encabezar el catálogo exportable y los
documentos que emite. El logo se conserva entero, sin recorte ni deformación, y se sirve acotado a la empresa del
usuario autenticado».

Hoy está a medias: el administrador sube el logo en «Mi empresa» (`POST /api/v1/empresa/logo`, PNG de lado máximo
400 px, sin recorte) y se sirve (`GET /api/v1/empresa/logo`), pero **ningún documento lo imprime**
(`docs/api.md`, CU-29). Este cambio lo lleva a los documentos que el sistema emite hoy:

1. el recibo que la caja imprime en pantalla (`ReciboImprimible.jsx` + `imprimir.js`, tirilla de 80 mm);
2. el recibo en PDF (`ReciboPdf`, `GET /api/v1/ventas/{id}/recibo.pdf`);
3. la cotización en PDF (`CotizacionPdf`, tamaño carta).

## 2. Objetivos, no objetivos y antiobjetivos

- **Objetivo:** con logo, los tres documentos lo llevan arriba; sin logo, salen **idénticos a hoy**.
- **No objetivo:** el catálogo exportable (no existe todavía); rediseñar el recibo o la cotización; guardar el logo
  por venta.
- **Antiobjetivos** (fallar aunque «funcione»):
  - que una venta o una cotización no se pueda imprimir o descargar porque el logo falta en el disco, está dañado o
    tarda en cargar;
  - que el logo de una empresa aparezca en un documento de otra;
  - que el logo salga recortado o deformado;
  - que cada respuesta de venta cargue los bytes del logo.

## 3. Enfoques considerados

| Enfoque | Qué implica | Veredicto |
|---|---|---|
| **A. El servidor dibuja el logo en los dos PDF; la pantalla lo pide aparte una vez y lo reutiliza** | Los PDF leen el PNG del almacén; el front lo pide con la sesión (como ya hace «Mi empresa») y lo pinta en el recibo | **Elegido** *(decisión del orquestador)*: no cambia ningún contrato de venta y cada documento usa la misma fuente |
| B. El logo viaja dentro del JSON del recibo (data URI) | Unos 30-100 KB más en cada venta y en cada reimpresión | Descartado: antiobjetivo 4 |
| C. Solo en los PDF | El recibo que el cajero imprime de verdad, el de pantalla, queda sin logo | Descartado: no cumple el requisito en el documento más usado |

## 4. Diseño

### 4.1 Lo común

- **Qué logo:** el **actual** de la empresa, también al reimprimir una venta vieja *(decisión del orquestador)*. Los
  datos de texto del recibo sí son los de la fecha de la venta (V48), pero el recibo no es documento fiscal y
  guardar una copia del logo por venta no aporta nada hoy. Queda escrito en el Javadoc.
- **Acotado a la empresa:** el logo se busca por la empresa **del documento** (la de la venta o la cotización), que
  ya está filtrada por la de la sesión. Prueba con dos empresas: el PDF de la empresa B nunca lleva el logo de A.
- **Sin recorte ni deformación:** se escala para caber en una caja, conservando la proporción y **sin agrandar**
  por encima de su tamaño natural a 150 ppp.
- **Tolerante:** logo ausente en el disco, ilegible o de formato inesperado → el documento sale sin logo, como hoy,
  y queda un aviso (`WARN`) en el registro con la empresa, sin la ruta completa. Nunca un 500.

### 4.2 PDF (servidor)

- Una pieza común nueva, `LogoDeEmpresa` (paquete `logica`), que dada una empresa devuelve el PNG o nada
  (`Optional<byte[]>`), leyendo con `AlmacenArchivos.leer(logoRuta)` y atrapando los errores del punto anterior.
- `ReciboPdf`: el logo va **centrado arriba**, en una caja de **50 mm × 20 mm** como máximo, antes del nombre de la
  empresa, con la separación habitual (`SEPARACION`). El cálculo de alto en dos pasadas suma ese alto.
- `CotizacionPdf`: el logo va **arriba a la izquierda**, en una caja de **60 mm × 22 mm** como máximo, en el lugar que
  hoy ocupa el nombre comercial en grande. **Con logo**, el nombre comercial pasa al tamaño normal debajo del logo
  (los datos tributarios siguen igual); **sin logo**, todo como hoy. El encabezado se repite en cada página, logo
  incluido.
- Se dibuja con `PDImageXObject` de PDFBox a partir de los bytes (`LosslessFactory` para PNG con transparencia).
  Cada documento crea su propio objeto de imagen (PDFBox no es seguro entre hilos; misma regla que la fuente).

### 4.3 Recibo en pantalla (front)

- `GET /api/v1/empresa` ya dice si hay logo (`logoUrl` no nulo). La caja pide el logo **una vez por sesión** como
  blob con la sesión (mismo mecanismo que `SubirImagen`), en un pequeño servicio con caché en memoria
  (`servicios/logo.js`), y lo **precarga al abrir la caja**, para que esté listo cuando salga el primer recibo.
- `ReciboImprimible` recibe la dirección del blob (o nada) y pinta `<img class="recibo-logo" alt="">` arriba, con
  `max-width: 50mm; max-height: 20mm; object-fit: contain`. El `alt` es vacío *(decisión del orquestador)*: el nombre
  de la empresa ya está escrito justo debajo y un lector de pantalla lo leería dos veces.
- `imprimirRecibo` espera a que las imágenes del recibo terminen de cargar, **con un tope de 2 s**; si no cargan, se
  imprime sin ellas. Nunca bloquea la impresión.
- Si el logo se reemplaza en «Mi empresa», la caché se vacía (mismo evento que hoy refresca la miniatura) y también
  al cerrar sesión, para que otra empresa en el mismo navegador no vea el logo anterior.

## 5. Pruebas (TDD)

- **Backend:** `LogoDeEmpresa` (sin logo; archivo ausente; bytes dañados → vacío y aviso). `ReciboPdf` y
  `CotizacionPdf`: con logo el PDF contiene **una** imagen y su caja no pasa de los máximos; sin logo, ninguna
  imagen y el mismo número de páginas y el mismo texto que hoy; un logo muy ancho y uno muy alto respetan la
  proporción. Prueba con base: dos empresas, cada PDF lleva solo su logo.
- **Front:** el recibo con logo muestra la imagen y sin logo no deja hueco; la caché se vacía al cerrar sesión y al
  reemplazar el logo; `imprimirRecibo` imprime aunque la imagen no cargue (tope de 2 s, con temporizadores falsos).
- **E2E:** el recorrido de «Mi empresa» sube un logo y el recibo de la siguiente venta lo muestra.

## 6. Documentación

`docs/api.md` (quitar «a medias» de RF-64), CU-29, el manual de usuario si nombra el logo, y el Javadoc de
`CotizacionPdf` (párrafo del nombre comercial «en el lugar del logo»). El informe no se toca en esta rama.

## 7. Lo que queda al implementador

Nombres internos, el orden exacto de las piezas del encabezado dentro de los máximos de §4.2 y cómo se cuentan las
imágenes en las pruebas de PDF (recorrer los recursos `XObject` de cada página es suficiente).
