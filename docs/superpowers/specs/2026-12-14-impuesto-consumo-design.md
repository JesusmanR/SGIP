# Impuesto nacional al consumo (INC 8 %) — diseño

Fecha: 2026-12-14 · Rama: `feat/impuesto-consumo` (desde `develop` b182690)
Estado: aprobado por el usuario en la conversación («si, construyelo»).

## 1. Intención y porqué

SGIP atiende cafeterías, panaderías, pastelerías y restaurantes. A la comida y
bebida que venden para consumir en el lugar, para llevar o a domicilio, no les
aplica IVA sino el **impuesto nacional al consumo (INC) del 8 %**
(arts. 512-1 num. 3 y 512-9 del Estatuto Tributario). Hoy SGIP solo sabe de IVA,
así que esos negocios no pueden facturar bien.

El usuario eligió la **opción B**: el negocio activa el INC y aun así puede
dejar productos o categorías con IVA (por ejemplo, bebidas empacadas). Además
pidió: «es una app para muchas empresas pequeñas, por lo que no siempre van a
facturar impuestos pero si deben aparecer para en caso que lo necesiten». Las
personas naturales con un solo local e ingresos menores a 3.500 UVT no son
responsables del INC (art. 512-13), así que **nada se activa por defecto**.

## 2. Metas, no metas y anti-metas

**Metas**
- Un interruptor por empresa «¿Tu negocio cobra impuesto al consumo (8 %)?»,
  apagado por defecto.
- Con el INC activo, todo producto sin regla propia (de producto o de
  categoría) lleva INC 8 %. Una regla de producto o de categoría con un tipo de
  IVA lo deja con IVA.
- La venta, la cotización, el recibo (pantalla y PDF), el PDF de la cotización,
  la caja y el informe de ventas (pantalla y Excel) muestran el INC **aparte**
  del IVA, solo cuando lo hay.
- La plataforma mantiene la tarifa del INC en su catálogo, igual que las del
  IVA. Si la ley cambia, se ajusta en un solo lugar.

**No metas**
- Propina (SGIP no la maneja; si llega, no hace parte de la base del INC).
- INC de otros bienes (vehículos, telefonía, bolsas plásticas, licores) y el
  INC del 4 % o el 16 %: solo el 8 % de comidas y bebidas.
- Facturación electrónica ante la DIAN (sigue fuera del alcance de SGIP).
- Límite por plan: los impuestos son ley, no una función extra; están en todos
  los planes (Emprende, Crece y Pro).

**Anti-metas** (sería un fracaso aunque «funcione»)
- Que una empresa que no activa el INC vea cualquier cambio en precios, totales,
  recibos o informes.
- Que activar el INC le cambie los precios a un negocio que ya configuró IVA en
  categorías o productos.
- Que la caja calcule un total distinto del que guarda el servidor (el «Cobrar
  con un clic» agregaría un pago que no cuadra y la venta fallaría).
- Que se pierdan datos de la muestra del usuario al migrar.

## 3. Restricciones

- Un producto lleva **un solo** impuesto: IVA o INC, nunca los dos.
- El descuento de la compra se resta antes del impuesto, también del INC
  (memoria «descuento antes del IVA»).
- Migración Flyway `V57`, **solo aditiva**: columnas nuevas con valor por
  defecto, una fila sembrada y vistas redefinidas. Nada se borra.
- El historial queda como está: toda línea ya guardada es de IVA.
- Colores solo de `web/src/estilos/tokens.css`. Pruebas en Chrome.
- TDD. `code-reviewer` antes del merge. Merge `--no-ff` solo a `develop`.

## 4. Enfoques considerados

| Enfoque | Qué cambia | Costo | Veredicto |
|---|---|---|---|
| **A. El INC es un tipo más del catálogo** (elegido) | `tipos_impuesto` gana una columna `clase` (IVA/INC) y una fila `INC_8`; las reglas por categoría y producto sirven para los dos; cada línea guardada dice de qué clase fue su impuesto | Una migración, la vista de la regla y las salidas | Reutiliza lo que ya funciona |
| B. Un sistema de INC aparte | Tabla y reglas propias para el INC, columnas propias en la venta | Duplica reglas, pantallas y cálculo | Dos fuentes que divergen |
| C. Dos impuestos por línea | Cada línea podría llevar IVA e INC a la vez | Cambia el cálculo, el ENUM y todas las salidas | La norma no lo pide: un bien es de uno o de otro |

El usuario aprobó la propuesta que usa A.

## 5. Diseño

### 5.1 Datos (V57)

- `tipos_impuesto.clase ENUM('IVA','INC') NOT NULL DEFAULT 'IVA'`: las siete
  filas existentes quedan en IVA.
- Fila nueva `INC_8`: nombre «Impuesto al consumo 8 %», clase `INC`,
  tratamiento `GRAVADO`, tarifa `0.0800`, sin umbral, fundamento
  «Arts. 512-1 num. 3 y 512-9 E.T.», activa.
- `empresa_config.responsable_inc BOOLEAN NOT NULL DEFAULT FALSE`.
- `venta_items.clase_impuesto` y `cotizacion_items.clase_impuesto`:
  `ENUM('IVA','INC') NOT NULL DEFAULT 'IVA'`. Por línea, `tarifa_iva` y
  `valor_iva` siguen guardando **el impuesto de la línea**, sea de la clase que
  sea; `clase_impuesto` dice cuál. Así las devoluciones
  (`subtotal - descuento + valor_iva`) y todo lo que suma el valor de la línea
  siguen correctos sin tocarlos. La línea de INC se guarda con
  `tratamiento_iva = 'GRAVADO'`.
- Cabecera: `ventas.inc` y `cotizaciones.inc`, `DECIMAL(14,2) NOT NULL DEFAULT 0`,
  con `CHECK (inc >= 0)`. `iva` queda como la suma de las líneas de IVA e `inc`
  como la suma de las de INC.
- `ventas.total` y `cotizaciones.total` son columnas generadas STORED; pasan a
  `subtotal - descuento + iva + inc + envio`. Primero se intenta
  `MODIFY COLUMN ... GENERATED ALWAYS AS (...) STORED` y se comprueba con una
  prueba conBase; si MySQL no lo permite, se quita y se vuelve a crear la
  columna (el valor se recalcula solo, no se pierde nada).

### 5.2 Qué impuesto lleva un producto (`v_regla_iva`)

La vista sigue dando **una fila por producto**. La regla ganadora se elige así:

1. Regla de **producto** vigente.
2. Regla de **categoría** vigente.
3. **INC por defecto**, solo si `responsable_inc` es verdadero: una fila
   virtual que apunta a `INC_8`, sin `regla_iva_id`. No se inserta en
   `reglas_iva`, de modo que apagar el interruptor deja todo como antes y no
   hay reglas que limpiar.
4. Regla **general** vigente.

Después, cada impuesto se activa según **su** clase:
- Clase IVA: como hoy (si `responsable_iva` es falso → `NO_GRAVADO`, tarifa 0;
  umbral según `aplica_exclusion_umbral`).
- Clase INC: si `responsable_inc` es falso → `NO_GRAVADO`, tarifa 0 (la regla
  se conserva pero no se aplica, igual que el IVA del ADR-0024).

La vista expone además `clase_impuesto` (la clase del tipo ganador; `'IVA'`
cuando no hay ninguno) y `responsable_inc`.

`tributacion_sin_configurar` sigue valiendo 1 solo cuando la empresa es
responsable de IVA y el producto se queda sin regla; si le aplica el INC por
defecto, vale 0.

`v_precios_producto` lee la tarifa como hoy (`precio × (1 + tarifa)`) y expone
`clase_impuesto`. Con la clase INC no hay umbral: los avisos de
`cerca_umbral` y cruce de umbral no se disparan.

Tabla que deben cumplir las pruebas:

| `responsable_iva` | `responsable_inc` | Regla | Resultado |
|---|---|---|---|
| cualquiera | falso | (las 4 filas del ADR-0024) | idéntico a hoy |
| falso | verdadero | ninguna | INC, 8 % |
| verdadero | verdadero | general `IVA_19` | INC, 8 % (el INC por defecto gana a la general) |
| verdadero | verdadero | categoría `IVA_19` | IVA, 19 % |
| falso | verdadero | categoría `IVA_19` | `NO_GRAVADO`, 0 % |
| verdadero | verdadero | producto `EXCLUIDO` | `EXCLUIDO`, 0 % |
| cualquiera | falso | producto `INC_8` | `NO_GRAVADO`, 0 % |

### 5.3 Venta y cotización

- `LineaVendible`, `LineaPedida`, `LineaCalculada`: llevan `claseImpuesto`
  (`"IVA"` o `"INC"`), leída de la vista.
- `CalculoDeVenta`: el impuesto de cada línea se calcula igual que hoy (base
  después de repartir el descuento × tarifa, redondeo a peso con HALF_UP). La
  venta suma aparte `iva` (líneas IVA) e `inc` (líneas INC).
  `VentaCalculada` gana `inc`; su total incluye `inc`.
- `RegistradorDeVenta` y `RepositorioVentas` guardan `clase_impuesto` por línea
  e `inc` en la cabecera. Igual en `ServicioCotizaciones` y
  `RepositorioCotizaciones`.
- Al convertir una cotización, `LineaCongelada` congela también la clase. Una
  cotización hecha antes de activar el INC se vende con lo que se cotizó.
- El front de la caja (`web/src/paginas/caja/calculo.js` y `venta.js`) repite
  el cálculo **exactamente**: mismo reparto del descuento, mismo redondeo, y
  sumas aparte de IVA e INC. Un mismo caso de prueba (con líneas de las dos
  clases y descuento) se usa en `CalculoDeVentaTest` y en `calculo.prueba.js`,
  con los mismos números esperados.
- Las devoluciones no cambian (ya devuelven el valor completo de la línea).

### 5.4 Salidas

- **Recibo** (`ServicioRecibos`, DTO `Recibo`, `ReciboImprimible.jsx`,
  `ReciboPdf`): por línea, «· IVA $x» o «· INC $x» según la clase. En los
  totales, la fila «IVA» sale como hoy (`responsable_iva` o `iva > 0`) y una
  fila «Impuesto al consumo» sale cuando `inc > 0`.
- **PDF de cotización** (`CotizacionPdf`): ya agrupa por tarifa; el rótulo pasa
  a ser por clase y tarifa («IVA 19 %», «INC 8 %»).
- **Cotización en pantalla** (`DetalleCotizacion.jsx`, `NuevaCotizacion.jsx`):
  fila «Impuesto al consumo» aparte cuando la hay.
- **Caja** (`Cobro.jsx`, `Carrito.jsx`): fila «Impuesto al consumo» aparte del
  «IVA», solo cuando es mayor que cero.
- **Informe de ventas** (`RepositorioInformeVentas`, DTO `InformeVentas`,
  `ServicioInformeVentas` para el Excel, `InformeVentas.jsx`): columna e
  indicador «Impuesto al consumo» aparte del IVA; el «vendido» incluye el INC.
- **Rótulos genéricos.** Donde el total puede incluir INC, «IVA» pasa a
  «impuestos»: «Precio (sin impuestos)», «Total con impuestos», «Se descuenta
  antes de los impuestos», «Vendido (con impuestos)», «Impuestos incluidos»,
  y los textos equivalentes de la vitrina y del catálogo. Las filas que solo
  muestran IVA siguen diciendo «IVA».

### 5.5 Configuración

- **Empresa** (`/impuestos`, rol administrador): en `Configuracion.jsx`, debajo
  de la pregunta del IVA, la pregunta «¿Tu negocio cobra impuesto al consumo
  (8 %)?» con la explicación «Lo cobran restaurantes, cafeterías, panaderías y
  pastelerías por la comida y bebida que venden. Si tu negocio es de una
  persona, con un solo local y vende menos de 3.500 UVT al año, no estás
  obligado.» Al activarlo, un aviso corto: «Todos tus productos llevarán el
  8 %. Si alguno debe seguir con IVA, crea una regla para su categoría o para
  el producto.» `GET/PUT /api/v1/empresa/tributacion` agregan
  `responsableInc`.
- El catálogo de impuestos de la empresa (`GET .../impuestos`) incluye `INC_8`
  con su `clase`, y el formulario de reglas lo ofrece. `tributos.js` gana el
  rótulo de la clase INC («Impuesto al consumo»).
- **Plataforma** (`/plataforma/tributario`): la lista muestra `INC_8` con su
  clase y su tarifa editable, igual que las de IVA. No se crean tipos desde la
  pantalla (sigue igual).

### 5.6 Documentación

- `ADR-0038 · El impuesto al consumo es un tipo más del catálogo`, que enmienda
  los ADR-0016 y 0024: la clase, el INC por defecto como fila virtual, la
  precedencia y por qué no hay límite por plan.
- `docs/api.md`, `docs/diccionario-de-datos.md`, manual de usuario (sección de
  impuestos y del recibo) y manual técnico.

## 6. Qué queda al constructor

- Nombres internos de métodos y clases de prueba, siempre que sigan los del
  repositorio.
- Cómo se escribe la fila virtual del INC por defecto dentro de la vista
  (`UNION` dentro del `LATERAL` o columnas de prioridad), siempre que cumpla la
  tabla de 5.2 y siga dando una fila por producto.
- El orden de las tareas, siempre que el esquema y la vista vayan primero y el
  front después del backend.

## 7. Verificación

- La matriz de la vista y las migraciones solo corren en CI (pruebas
  `conBase`), así que hay que contar con varias vueltas de CI.
- Prueba completa en Chrome en el stack desechable del worktree, nunca en la
  muestra del usuario: activar el INC, vender un producto con INC y otro con
  IVA y descuento, cobrar con un clic, ver el recibo y el PDF, devolver la línea
  con INC y revisar el informe.
- Después del merge, actualizar la muestra (`C:/dev/SGIP-muestra`) conservando
  `.muestra-datos`; la V57 es aditiva y no toca los datos.
