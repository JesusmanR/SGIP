# CU-07 Consultar catálogo

| Campo | Valor |
|---|---|
| Identificador | CU-07 |
| Actor principal | Administrador de empresa, vendedor (con menos columnas) |
| Módulo | Catálogo |
| Requisitos relacionados | RF-07, RF-19, RF-32 |
| Estado | Construido |
| Manual de usuario | [Administrador de empresa](../manual-de-usuario/02-administrador.md) |

## Descripción

Buscar y filtrar productos con sus precios y existencias.

## Precondiciones

- Sesión de administrador o vendedor.

## Flujo básico

1. Menú «Catálogo».
2. Escribe en «Buscar por nombre, código o SKU» o usa los filtros Categoría y Existencia (Disponible, Stock bajo, Agotado). El administrador también filtra por Proveedor.
3. Cambia entre «Tabla» y «Tarjetas». La lista va de 25 en 25, en orden alfabético, con su total; «Anterior» y «Siguiente» pasan de página, y cambiar un filtro vuelve a la primera.
4. El administrador lee costo, ganancia, precio de contado y de crédito, existencias, estado y acciones. El vendedor lee producto, categoría, precios de contado y de crédito, existencias y estado.
5. El administrador puede ver o añadir las imágenes de cada producto; el vendedor solo ve las que ya existen.

## Flujos alternos

- A1. En el celular la tabla se muestra como tarjetas apiladas.

## Flujos de excepción

- E1. Sin resultados: la lista indica que no hay productos con ese filtro.

## Postcondiciones

- Ninguna: es una consulta.

## Reglas de negocio

- El vendedor no ve el costo, la ganancia, el proveedor ni las acciones: el servidor ni siquiera le manda el costo.
- «Cerca del umbral» avisa que el precio está cerca del límite de IVA de dispositivos móviles.

![Consultar catálogo](../manual-de-usuario/img/catalogo.png)

[Volver al catálogo](README.md)
