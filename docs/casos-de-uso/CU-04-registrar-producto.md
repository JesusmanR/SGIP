# CU-04 Registrar producto

| Campo | Valor |
|---|---|
| Identificador | CU-04 |
| Actor principal | Administrador de empresa |
| Módulo | Catálogo |
| Requisitos relacionados | RF-05, RF-17, RF-19, RF-27 |
| Estado | Construido |
| Manual de usuario | [Administrador de empresa](../manual-de-usuario/02-administrador.md) |

## Descripción

El administrador crea un producto en el catálogo con su costo, categoría, proveedor, existencia inicial y precio de venta. El precio se escribe como porcentaje de ganancia o como precio, y el otro valor se completa solo.

## Precondiciones

- Sesión de administrador.
- Existe al menos un proveedor (cada producto nuevo necesita uno).

## Flujo básico

1. Menú Operación, «Catálogo»; pulsa «Nuevo producto».
2. Llena Nombre, Categoría, Proveedor, Código y Costo (más SKU, Presentación, Código de barras y Descripción si los hay).
3. En «Precio de venta» escribe el «% de ganancia de contado» o el «Precio de venta de contado»; el otro se completa solo.
4. Si el crédito vale distinto, marca «Usar otro precio a crédito» y escribe su porcentaje o precio.
5. En «Existencias» escribe la «Existencia inicial» y la «Existencia mínima».
6. Guarda. El IVA se calcula según las reglas de impuestos.
7. El producto aparece en la lista; con «Añadir imágenes» se le suben las fotos (hasta cinco; la principal es la que sale en el catálogo).

## Flujos alternos

- A1. Si no hay proveedores, el alta dice «No hay proveedores todavía. Sin proveedor no se puede crear el producto.»; si no hay categorías, «No hay categorías todavía. Créalas con el botón Categorías del catálogo.»
- A2. Un precio por debajo del costo se puede guardar: la pantalla solo advierte «Queda por debajo del costo: se vendería con pérdida. Puedes guardarlo así.»

## Flujos de excepción

- E1. Código ya usado por otro producto: el sistema lo rechaza.
- E2. Falta el precio: «Escribe el porcentaje o el precio.»
- E3. Costo no válido: «Escribe un costo mayor que cero, con dos decimales como máximo.»
- E4. Faltan otros datos obligatorios: «Escribe el nombre del producto.», «Elige una categoría.», «Elige un proveedor.», «Escribe el código del producto.»

## Postcondiciones

- El producto existe con precios calculados.

## Reglas de negocio

- La caja nunca crea productos: solo el administrador, desde el catálogo.
- El precio se escribe en cada producto (obligatorio en el alta). El valor que escribas, porcentaje o precio, es el que se conserva si luego cambia el costo.
- Un porcentaje debe ser mayor que cero; para vender sin ganancia o con pérdida se escribe el precio.

![Registrar producto](../manual-de-usuario/img/catalogo-nuevo-producto.png)

[Volver al catálogo](README.md)
