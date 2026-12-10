# CU-05 Editar producto

| Campo | Valor |
|---|---|
| Identificador | CU-05 |
| Actor principal | Administrador de empresa |
| Módulo | Catálogo |
| Requisitos relacionados | RF-06, RF-16, RF-18, RF-27 |
| Estado | Construido |
| Manual de usuario | [Administrador de empresa](../manual-de-usuario/02-administrador.md) |

## Descripción

El administrador corrige los datos de un producto existente, incluido su proveedor.

## Precondiciones

- Sesión de administrador.
- El producto existe.

## Flujo básico

1. En el «Catálogo» pulsa «Editar» en la fila del producto.
2. Cambia los datos necesarios.
3. Guarda.
4. El sistema recalcula el precio que depende del costo: si lo fijaste como porcentaje, se conserva el porcentaje; si lo fijaste como precio, se conserva el precio.

## Flujos alternos

- A1. Un producto «Sin proveedor» se corrige asignándole el proveedor correcto; el filtro «Proveedor» los separa.

## Flujos de excepción

- E1. Datos inválidos: se señala el campo.

## Postcondiciones

- Los cambios quedan guardados y los precios al día.

## Reglas de negocio

- El historial de ventas ya hechas no cambia.

![Editar producto](../manual-de-usuario/img/catalogo-editar-producto.png)

[Volver al catálogo](README.md)
