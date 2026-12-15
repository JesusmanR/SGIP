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
  categorías o productos. (La regla **general** sí cede ante el INC: es lo que
  se le explicó al usuario, «todos los productos llevan el 8 %», y la pantalla
  lo avisa al activarlo; ver 5.5.)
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
  con `CHECK (inc >= 0 AND inc <= iva)`. **`iva` de la cabecera sigue siendo la
  suma del impuesto de todas las líneas** (el nombre es histórico: hoy significa
  «impuestos de la venta») e `inc` es **la parte de esa suma que es INC**. El
  IVA que se muestra es `iva - inc`.
- Por eso `ventas.total`, `cotizaciones.total` y `ventas.neto_a_recibir`
  (columnas generadas; la última depende de `total`, V12:305) **no se tocan**:
  su fórmula `subtotal - descuento + iva + envio` ya incluye el INC. La V57 no
  reescribe ninguna columna generada y solo agrega columnas con valor por
  defecto. Revertir es apagar el interruptor: lo ya vendido queda como se
  vendió.
- El diccionario de datos y el ADR-0038 dejan escrito el significado de `iva`,
  `valor_iva` y `tarifa_iva` («el impuesto de la línea o de la venta, sea de la
  clase que sea»), para que nadie los lea como «solo IVA».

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
- Clase INC: una regla de INC solo cuenta si `responsable_inc` es verdadero.
  Si es falso, la regla se conserva pero se ignora al elegir la ganadora: el
  producto cae en la regla que sigue (la de categoría, después la general),
  exactamente como si la de INC no existiera. Así, una regla de INC creada con
  el interruptor apagado no le quita el IVA a ningún producto. Con el
  interruptor encendido, la regla de INC cobra su tarifa aunque la empresa no
  sea responsable de IVA.

La vista expone además `clase_impuesto` (la clase del tipo ganador; `'IVA'`
cuando no hay ninguno) y `responsable_inc`.

**Forma de la vista (fijada, no se deja al constructor).** El `LATERAL` actual
(V38:139-153) sigue siendo uno solo por producto y sigue eligiendo la regla
real ganadora, ahora devolviendo también `ri.producto_id IS NOT NULL OR
ri.categoria_id IS NOT NULL` como `especifica` y con un filtro más:
`ti.clase <> 'INC' OR COALESCE(ec.responsable_inc, FALSE) = TRUE` (las reglas
de INC no cuentan con el interruptor apagado; las de IVA se eligen igual que
en la V38). Fuera del `LATERAL`, un `LEFT JOIN tipos_impuesto inc ON
inc.codigo = 'INC_8' AND inc.activo = TRUE AND ec.responsable_inc = TRUE`
(una sola fila, sin costo por producto). El tipo efectivo es:

```
si c.especifica                 → la regla real (c.*)
si no, si inc.tipo_impuesto_id  → INC_8 (sin regla_iva_id)
si no                           → la regla real general, o ninguna
```

Cada columna (`tipo_impuesto_id`, `codigo_impuesto`, `clase_impuesto`,
`tratamiento`, `umbral_uvt`, `tarifa`, `regla_iva_id`) se calcula con ese
`CASE`. La tarifa ya **no** depende de `regla_iva_id IS NULL` (V38:124-128),
sino de que haya tipo efectivo: la fila virtual del INC no tiene regla pero sí
tarifa. Si `INC_8` está inactivo en el catálogo, el interruptor no tiene efecto
(como si estuviera apagado). La fila virtual no tiene vigencia: rige mientras
el interruptor esté encendido.

`tributacion_sin_configurar` (V36:205) deja de mirar `regla_iva_id IS NULL` y
mira «sin tipo efectivo»: vale 1 solo cuando la empresa es responsable de IVA
y el producto se queda sin ningún impuesto; si le aplica el INC por defecto,
vale 0.

**Rendimiento.** El `LATERAL` sigue siendo uno solo y el INC es un `JOIN` de
una fila, así que el costo de la vista no debe subir. Las pruebas de
presupuesto que ya existen sobre la vista (precios, catálogo, informes) deben
seguir en verde sin aflojar sus límites.

**Lo que no cambia.** Las consultas que filtran `EXCLUIDO_HASTA_UMBRAL`
(panel, importación, precios) solo tratan el umbral del IVA; el INC no tiene
umbral, así que no se tocan. El listado de reglas
(`RepositorioConfiguracionTributaria`) agrega `t.clase` a su selección.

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
| verdadero | falso | general `IVA_19` y producto `INC_8` | IVA, 19 % (la regla de INC no cuenta: rige la general) |
| verdadero | falso | solo producto `INC_8` | vacío, 0 %, `tributacion_sin_configurar = 1` (como sin regla) |
| falso | falso | solo producto `INC_8` | `NO_GRAVADO`, 0 % |
| verdadero | falso | general `IVA_19` y categoría `INC_8` | IVA, 19 % |
| verdadero | verdadero | general `IVA_19` y categoría `INC_8` | INC, 8 % (la regla de categoría) |
| verdadero | verdadero | producto `INC_8` | INC, 8 % |
| falso | verdadero | ninguna, pero `INC_8` inactivo en el catálogo | `NO_GRAVADO`, 0 % (como apagado) |
| verdadero | verdadero | ninguna | INC, 8 %, `tributacion_sin_configurar = 0` |
| verdadero | falso | ninguna | vacío, 0 %, `tributacion_sin_configurar = 1` (como hoy) |

### 5.3 Venta y cotización

- `LineaVendible`, `LineaPedida`, `LineaCalculada`: llevan `claseImpuesto`
  (`"IVA"` o `"INC"`), leída de la vista.
- `CalculoDeVenta`: el impuesto de cada línea se calcula igual que hoy (base
  después de repartir el descuento × tarifa, redondeo a peso con HALF_UP). Una
  línea INC es `GRAVADO` con su tarifa (0,08), así que `validarLinea` no cambia
  su regla de tratamientos. Una clase que no sea `IVA` ni `INC` se rechaza
  («Clase de impuesto desconocida»), igual que hoy el tratamiento desconocido.
  `VentaCalculada.iva` sigue siendo la suma de todas las líneas y gana `inc`
  (la suma de las líneas INC); el total no cambia de fórmula.
- `RegistradorDeVenta` y `RepositorioVentas` guardan `clase_impuesto` por línea
  e `inc` en la cabecera. Igual en `ServicioCotizaciones` y
  `RepositorioCotizaciones`.
- Caso de prueba compartido (mismos números en Java y en JS): una línea IVA de
  $10.000 al 19 % y una línea INC de $10.000 al 8 %, con un descuento de $2.000
  en pesos sobre la compra. El reparto del descuento y los números esperados
  los fija el plan a partir del algoritmo actual.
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
  totales, la fila «IVA» muestra `iva - inc` y sale con la regla de hoy
  aplicada a ese valor (`responsable_iva` o `iva - inc > 0`); una fila
  «Impuesto al consumo» muestra `inc` y sale cuando `inc > 0`. El DTO del
  recibo lleva los dos valores ya separados (`iva` e `inc`), para que el front
  y el PDF no resten.
- **PDF de cotización** (`CotizacionPdf`): ya agrupa por tarifa; el rótulo pasa
  a ser por clase y tarifa («IVA 19 %», «INC 8 %»).
- **Cotización en pantalla** (`DetalleCotizacion.jsx`, `NuevaCotizacion.jsx`):
  fila «Impuesto al consumo» aparte cuando la hay.
- **Caja** (`Cobro.jsx`, `Carrito.jsx`): fila «Impuesto al consumo» aparte del
  «IVA», solo cuando es mayor que cero.
- **Informe de ventas** (`RepositorioInformeVentas`, DTO `InformeVentas`,
  `ServicioInformeVentas` para el Excel, `InformeVentas.jsx`): la rama de
  ventas separa `valor_iva` por `clase_impuesto` en dos columnas (`iva` solo de
  líneas IVA, `inc` de líneas INC); el «vendido» y el «neto» suman las dos.
  Columna e indicador «Impuesto al consumo» aparte del IVA. Las devoluciones no
  separan impuesto (tampoco hoy separan el IVA): restan su valor completo.
- **Catálogo y vitrina**: los DTO por producto (`ProductoEnCatalogo`,
  `ProductoParaCaja`, `ProductoParaVenta` y el de la vitrina) ganan
  `claseImpuesto`; `PrecioAnotado.jsx` y la vitrina rotulan «INC 8 %» o
  «IVA 19 %» según la clase.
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
  el producto.» Si la empresa tiene una regla **general** de IVA, el aviso lo
  dice: «Tu regla general de IVA dejará de aplicarse a los productos sin regla
  propia; ellos llevarán el 8 %.» `GET/PUT /api/v1/empresa/tributacion`
  agregan `responsableInc` (el UPSERT de `empresa_config` y el alta de empresa
  lo incluyen, con falso por defecto).
- En el formulario de reglas, si el administrador elige un tipo cuya clase no
  está activa en su empresa (IVA sin ser responsable de IVA, o `INC_8` con el
  interruptor apagado), un aviso: «Tu negocio no cobra este impuesto; la regla
  se guardará pero no se aplicará hasta que lo actives.» No bloquea.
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
