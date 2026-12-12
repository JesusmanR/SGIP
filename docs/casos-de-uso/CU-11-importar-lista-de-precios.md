# CU-11 Importar lista de precios

| Campo | Valor |
|---|---|
| Identificador | CU-11 |
| Actor principal | Administrador de empresa |
| Módulo | Abastecimiento |
| Requisitos relacionados | RF-11, RF-12, RF-14, RF-15, RF-16, RF-18, RF-28, RF-34 |
| Estado | Construido |
| Manual de usuario | [Administrador de empresa](../manual-de-usuario/02-administrador.md) |

## Descripción

El administrador sube la lista de costos de un proveedor, revisa fila por fila qué cambia y decide si aplicarla al catálogo.

## Precondiciones

- Sesión de administrador.
- Existe el proveedor.

## Flujo básico

1. Menú «Importar precios».
2. Elige el proveedor.
3. Pulsa «Descargar plantilla con mis productos», llena la columna de costo y guarda (o usa la lista del proveedor en .xlsx o .csv).
4. Sube el archivo en «Archivo de lista de precios».
5. Vista previa: Aceptados, Rechazados, Cruzan umbral, Cambian de tratamiento de IVA y una tabla con costo actual, costo nuevo, variación y resultado por fila.
6. Pulsa «Aplicar al catálogo» (o «Rechazar carga»).
7. El sistema actualiza costos y recalcula los precios de venta.

## Flujos alternos

- A1. Una fila de otro proveedor sale como «De otro proveedor» y el resto se aplica igual.

## Flujos de excepción

- E1. Archivo que no es .xlsx ni .csv, de más de 10 MB o de más de 20.000 filas: se rechaza.
- E2. Filas inválidas: salen como Rechazadas con su motivo.

## Postcondiciones

- Si se aplica, el catálogo queda con los costos y precios nuevos y el Panel muestra la fecha de la última carga.
- Si se rechaza, el catálogo no cambia.

## Reglas de negocio

- El catálogo no cambia hasta que el administrador pulsa «Aplicar al catálogo».
- Se avisan los productos que cruzan el umbral de IVA.

![Importar lista de precios](../manual-de-usuario/img/importar-precios-vista-previa.png)

[Volver al catálogo](README.md)
