# CU-18 Consultar reportes (informes)

| Campo | Valor |
|---|---|
| Identificador | CU-18 |
| Actor principal | Administrador de empresa |
| Módulo | Informes |
| Requisitos relacionados | RF-29, RF-30, RF-31 |
| Estado | Construido |
| Manual de usuario | [Administrador de empresa](../manual-de-usuario/02-administrador.md) |

## Descripción

Cuatro informes con descarga a Excel.

## Precondiciones

- Sesión de administrador.

## Flujo básico

1. Menú «Informes».
2. Elige la pestaña: «Inventario valorizado», «Sin movimiento», «Ventas netas» o «Pendientes de reposición».
3. Si el informe usa fechas, escribe «desde» y «hasta».
4. Lee el resultado en pantalla.
5. Pulsa «Descargar en Excel».

## Flujos alternos

- A1. Ventas netas por producto o por vendedor.

## Flujos de excepción

- E1. Fechas mal puestas: «Indica las fechas desde y hasta, la primera no posterior a la segunda y con un año a lo sumo entre ellas.»

## Postcondiciones

- Ninguna en los datos; se genera un archivo .xlsx.

## Reglas de negocio

- Ventas netas = lo vendido menos lo devuelto.
- Rango máximo de un año.

![Consultar reportes (informes)](../manual-de-usuario/img/informes-ventas-netas.png)

[Volver al catálogo](README.md)
