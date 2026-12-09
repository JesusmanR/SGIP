# CU-08 Consultar producto por código

| Campo | Valor |
|---|---|
| Identificador | CU-08 |
| Actor principal | Vendedor, administrador de empresa |
| Módulo | Catálogo / Caja |
| Requisitos relacionados | RF-08 |
| Estado | Construido |
| Manual de usuario | [Vendedor](../manual-de-usuario/03-vendedor.md) |

## Descripción

En la caja se encuentra un producto escribiendo su código, escaneándolo o buscando por nombre.

## Precondiciones

- Turno de caja abierto.

## Flujo básico

1. En «Buscar producto o escanear código» escribe el código y pulsa Enter (o escanea con el lector o la cámara).
2. El producto entra directo al carrito.

## Flujos alternos

- A1. Si escribe un nombre y pulsa «Buscar», se listan los productos que coinciden; «Agregar» pone uno en el carrito.
- A2. «Escanear con la cámara»: «Apunta al código de barras. Se lee solo.»

## Flujos de excepción

- E1. «No hay productos con ese nombre.»
- E2. «No pudimos abrir la cámara. Revisa el permiso del navegador o escribe el código.»
- E3. «Este producto no se puede vender.» / «Este producto no tiene precio de venta.»

## Postcondiciones

- El producto está en el carrito.

## Reglas de negocio

- Un producto agotado se vende solo como encargo con autorización (CU-26).

![Consultar producto por código](../manual-de-usuario/img/caja-busqueda.png)

[Volver al catálogo](README.md)
