# CU-32 Consultar movimientos de inventario

| Campo | Valor |
|---|---|
| Identificador | CU-32 |
| Actor principal | Administrador de empresa |
| Módulo | Inventario |
| Requisitos relacionados | RF-27 |
| Estado | Construido |
| Manual de usuario | [Administrador de empresa](../manual-de-usuario/02-administrador.md) |

## Descripción

Cada entrada, salida y ajuste de existencias, del más reciente al más antiguo.

## Precondiciones

- Sesión de administrador.

## Flujo básico

1. Menú Inventario.
2. Lee la lista de movimientos o busca un producto para ver su historial.
3. Para un ajuste, elige el producto, escribe la cantidad real y revisa antes de confirmar («Existencia anterior», «Existencia resultante»).

## Flujos alternos

- Ninguno.

## Flujos de excepción

- E1. «Este producto todavía no tiene movimientos.»

## Postcondiciones

- Un ajuste confirmado queda como movimiento.

## Reglas de negocio

- Los movimientos no se editan ni se borran.

![Consultar movimientos de inventario](../manual-de-usuario/img/inventario.png)

[Volver al catálogo](README.md)
