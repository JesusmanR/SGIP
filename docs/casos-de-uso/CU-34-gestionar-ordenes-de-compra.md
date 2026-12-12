# CU-34 Gestionar órdenes de compra

| Campo | Valor |
|---|---|
| Identificador | CU-34 |
| Actor principal | Administrador de empresa |
| Módulo | Abastecimiento |
| Requisitos relacionados | RF-26 |
| Estado | Construido |
| Manual de usuario | [Administrador de empresa](../manual-de-usuario/02-administrador.md) |

## Descripción

Pide mercancía a un proveedor; no entra al inventario hasta recibirla.

## Precondiciones

- Existe un proveedor.

## Flujo básico

1. Menú Compras, «Órdenes de compra».
2. Pulsa «Nueva orden de compra».
3. Elige proveedor, productos y cantidades.
4. Guarda; queda pendiente.
5. La recepción se registra con CU-17.

## Flujos alternos

- A1. Filtrar por estado.

## Flujos de excepción

- E1. Sin proveedores: «Primero crea un proveedor».

## Postcondiciones

- Orden pendiente.

## Reglas de negocio

- Una orden no mueve el inventario.

![Gestionar órdenes de compra](../manual-de-usuario/img/ordenes-compra-nueva.png)

[Volver al catálogo](README.md)
