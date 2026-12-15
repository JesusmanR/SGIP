# ADR-0038 · El impuesto al consumo es un tipo más del catálogo

Estado: aceptada · 2026 · enmienda los ADR-0016 y ADR-0024

## Contexto

SGIP atiende también cafeterías, panaderías, pastelerías y restaurantes. A
la comida y la bebida que venden para consumir en el lugar, para llevar o a
domicilio no les aplica IVA sino el **impuesto nacional al consumo (INC) del
8 %** (arts. 512-1 num. 3 y 512-9 del Estatuto Tributario). Hasta ahora SGIP
solo sabía de IVA, así que esos negocios no podían facturar bien.

Había dos exigencias que se tiraban de lados opuestos. Una: que el negocio
active el INC y aun así pueda dejar productos o categorías con IVA (por
ejemplo, las bebidas empacadas). Otra: que SGIP es para muchas empresas
pequeñas que no siempre facturan impuestos, y que el INC debe estar
disponible sin estorbar a quien no lo usa. Las personas naturales con un solo
local e ingresos menores a 3.500 UVT no son responsables del INC (art.
512-13), así que **nada se activa por defecto**.

## Decisión

**El INC es un tipo más del catálogo de impuestos**, con una clase que lo
distingue del IVA. No hay un sistema de INC aparte ni dos impuestos por línea.

- `tipos_impuesto` gana la columna `clase` (`IVA` o `INC`). Las siete filas
  que ya existían quedan en `IVA`. La V57 siembra una fila nueva, `INC_8`
  («Impuesto al consumo 8 %», clase `INC`, `GRAVADO`, tarifa 0,0800, sin
  umbral, fundamento «Arts. 512-1 num. 3 y 512-9 E.T.»). La plataforma mantiene
  su tarifa como las del IVA (ADR-0016): si la ley cambia, se ajusta en un solo
  lugar.
- `empresa_config.responsable_inc` (falso por omisión) es el interruptor de la
  empresa, como `responsable_iva`.
- Las reglas por producto y por categoría (`reglas_iva`) sirven para los dos
  impuestos: una regla puede apuntar a `INC_8` igual que a `IVA_19`.
- **Un producto lleva un solo impuesto**, IVA o INC, nunca los dos.

### Qué impuesto lleva un producto

`v_regla_iva` sigue dando una fila por producto. La regla ganadora se elige
en este orden:

1. Regla de **producto** vigente.
2. Regla de **categoría** vigente.
3. **INC por defecto**, solo si `responsable_inc` es verdadero. Es una **fila
   virtual** que apunta a `INC_8`, sin `regla_iva_id`: no se inserta en
   `reglas_iva`, de modo que apagar el interruptor deja todo como estaba y no
   hay reglas que limpiar.
4. Regla **general** vigente.

Es decir: con el INC activo, todo producto sin regla propia (de producto o de
categoría) lleva INC 8 %; una regla propia con un tipo de IVA lo deja con IVA.
La regla **general** cede ante el INC por defecto: es lo que se le explica a
quien lo activa («todos los productos llevan el 8 %») y la pantalla lo avisa.

Después, cada impuesto se activa según **su** interruptor:

- Clase IVA: como en el ADR-0024 (si `responsable_iva` es falso →
  `NO_GRAVADO`, tarifa 0; el umbral solo cuenta con la exclusión activa).
- Clase INC: una regla de INC solo cuenta con `responsable_inc` verdadero.
  Apagado, la regla se conserva pero el `LATERAL` la ignora al elegir la
  ganadora, y el producto cae en la regla que sigue (la de categoría, después
  la general), como si la de INC no existiera. No se trata como una regla de
  IVA con la empresa no responsable (que deja el producto `NO_GRAVADO`): así,
  una regla de INC creada con el interruptor apagado no le quita el IVA a
  ningún producto. Encendido, cobra su tarifa aunque la empresa no sea
  responsable de IVA.

La vista expone además `clase_impuesto` (la del tipo ganador; `IVA` si no hay
ninguno) y `responsable_inc`. Si `INC_8` está inactivo en el catálogo, el
interruptor no tiene efecto. La fila virtual no tiene vigencia: rige mientras
el interruptor esté encendido. `tributacion_sin_configurar` pasa a significar
«la empresa es responsable de IVA y el producto se queda sin ningún
impuesto»: si le aplica el INC por defecto, vale 0.

| `responsable_iva` | `responsable_inc` | Regla | Resultado |
|---|---|---|---|
| cualquiera | falso | (las cuatro filas del ADR-0024) | idéntico a antes |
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
| falso | verdadero | ninguna, con `INC_8` inactivo | `NO_GRAVADO`, 0 % (como apagado) |
| verdadero | verdadero | ninguna | INC, 8 %, sin aviso |
| verdadero | falso | ninguna | vacío, 0 %, con aviso (como antes) |

### Cómo se guarda: `iva` es todo el impuesto e `inc` su parte

Una línea de venta o de cotización guarda `tarifa_iva` y `valor_iva` como **el
impuesto de la línea, sea de la clase que sea**, y la columna nueva
`clase_impuesto` dice cuál fue. La línea de INC se guarda `GRAVADO`. Los
nombres son históricos: nadie debe leer `valor_iva` o `tarifa_iva` como «solo
IVA».

En la cabecera, `ventas.iva` y `cotizaciones.iva` **siguen siendo la suma del
impuesto de todas las líneas**, y la columna nueva `inc` es **la parte de esa
suma que es INC**, con `CHECK (inc >= 0 AND inc <= iva)`. El IVA que se
muestra es `iva - inc`.

Con esto no se toca ninguna columna generada: `total` y `neto_a_recibir`
conservan su fórmula (`subtotal - descuento + iva + envio`) y ya incluyen el
INC; las devoluciones siguen devolviendo `subtotal - descuento + valor_iva`
por línea; y todo lo que suma el valor de una línea sigue correcto. La
migración V57 es solo aditiva (columnas con valor por defecto, una fila
sembrada y las vistas redefinidas); el historial queda como estaba, porque
toda línea anterior es de IVA.

### Cálculo, salidas y configuración

- El impuesto de cada línea se calcula como siempre (base después de repartir
  el descuento × tarifa, redondeo a peso con HALF_UP); el descuento de la
  compra se resta antes del impuesto, también del INC. `CalculoDeVenta` rechaza
  una clase que no sea `IVA` ni `INC` («Clase de impuesto desconocida»). La
  caja repite el cálculo exacto en el navegador, con los mismos casos de
  prueba en Java y en JS.
- Una cotización congela la clase de cada línea: una cotización hecha antes de
  activar el INC se vende con lo que se cotizó.
- Los DTO de salida entregan `iva` **ya sin el INC** y `inc` aparte (en el
  recibo y en el detalle de la cotización `inc` es nulo cuando vale 0; el
  informe de ventas lleva `inc` justo después de `iva`). Los DTO de catálogo y
  de caja llevan `claseImpuesto`; la línea de cotización, `claseImpuesto` y
  `claseImpuestoHoy`.
- La fila «Impuesto al consumo», en el recibo, la cotización y la caja, solo
  sale cuando hay INC. La pantalla del informe de ventas y su Excel muestran la
  columna y el total del INC solo si el período tiene INC. El recibo en
  pantalla no muestra «IVA $0» cuando la venta solo tuvo INC. Donde el total
  puede incluir INC, «IVA» pasa a «impuestos» («Total con impuestos», «Se
  descuenta antes de los impuestos»). La vitrina pública no muestra impuesto
  por producto, y eso no cambia.
- `PUT /api/v1/empresa/tributacion` acepta `responsableInc`, **opcional**: si
  no viene, se conserva el valor guardado (así un cliente anterior a esta
  decisión no apaga el INC sin querer). Al activarlo, la pantalla avisa que
  todos los productos llevarán el 8 % y, si hay regla general de IVA, que esa
  regla dejará de aplicarse a los productos sin regla propia. Elegir en una
  regla un tipo cuya clase no está activa muestra un aviso, pero no bloquea.
- **Sin límite por plan**: los impuestos son ley, no una función extra; el INC
  está en todos los planes (Emprende, Crece y Pro).

## Alternativas descartadas

- **Un sistema de INC aparte** (tabla y reglas propias, columnas propias en la
  venta): duplica reglas, pantallas y cálculo, y las dos fuentes terminan
  divergiendo.
- **Dos impuestos por línea** (IVA e INC a la vez): cambia el cálculo, el ENUM
  y todas las salidas, y la norma no lo pide: un bien es de uno o de otro.

## Consecuencias

**Quien no activa el INC no ve ningún cambio** en precios, totales, recibos ni
informes. Es la condición de aceptación: la tabla de arriba lo fija con una
prueba contra la base real.

**Revertir es apagar el interruptor.** Lo ya vendido queda como se vendió, con
su clase; no hay nada que migrar de vuelta.

**Los nombres `iva`, `valor_iva` y `tarifa_iva` significan «impuesto»**, con
la clase al lado. Es una deuda de nombres aceptada para no tocar columnas
generadas ni reescribir el historial; el diccionario de datos lo deja escrito.

**Las consultas de umbral no cambian.** Las que filtran
`EXCLUIDO_HASTA_UMBRAL` (panel, importación, precios) solo tratan el umbral
del IVA; el INC no tiene umbral y los avisos de cercanía al umbral no se
disparan con él.

**La base de la retención de IVA debe restar el INC.** `tipos_retencion.RETEIVA`
(inactiva hoy) no debe tomar `ventas.iva` como base sin restarle `inc`, porque
`iva` incluye el impuesto al consumo.

**El costo de la vista no sube.** El `LATERAL` es uno solo y el INC es un
`JOIN` de una fila; los presupuestos de consultas que ya existían no se
aflojan.

## Lo que no resuelve

- **La propina.** SGIP no la maneja; si llegara, no haría parte de la base del
  INC.
- **Otros INC.** Vehículos, telefonía, bolsas plásticas, licores, y el INC del
  4 % o el 16 %: solo está el 8 % de comidas y bebidas. Otro INC sería otra
  fila en el catálogo, pero sin pensar en bases especiales ni en declaraciones.
- **Si el negocio es responsable del INC.** Es una obligación legal que
  depende de sus ingresos y su actividad: el sistema lo deja elegir y no lo
  decide por él (igual que el IVA en el ADR-0024).
- **La facturación electrónica ante la DIAN**, que sigue fuera del alcance.
