# CU-17 Registrar ingreso de mercancía

| Campo | Valor |
|---|---|
| Identificador | CU-17 |
| Actor principal | Administrador de empresa |
| Módulo | Inventario |
| Requisitos relacionados | RF-26, RF-27, RF-28 |
| Estado | Construido |
| Manual de usuario | [Administrador de empresa](../manual-de-usuario/02-administrador.md) |

## Descripción

Se registra la llegada de mercancía de una orden de compra y el inventario sube.

## Precondiciones

- Existe una orden de compra pendiente (CU-34).

## Flujo básico

1. Menú Compras, «Órdenes de compra»; abre la orden.
2. Pulsa registrar una recepción.
3. Escribe solo lo que llegó.
4. Confirma la recepción (se muestra «Confirma la recepción»).
5. El sistema sube la existencia y anota el movimiento.

## Flujos alternos

- A1. Recepción parcial: lo que falta sigue pendiente para otra entrega.

## Flujos de excepción

- E1. Cantidad mayor que la pendiente: se rechaza.

## Postcondiciones

- Existencias actualizadas y movimiento registrado (CU-32).

## Reglas de negocio

- Una orden de compra no mueve el inventario hasta que se recibe.

![Registrar ingreso de mercancía](../manual-de-usuario/img/ordenes-compra.png)

[Volver al catálogo](README.md)
