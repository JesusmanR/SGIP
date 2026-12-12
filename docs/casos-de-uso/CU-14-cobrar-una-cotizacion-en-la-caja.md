# CU-14 Cobrar una cotización en la caja (reemplaza «Convertir cotización en pedido»)

| Campo | Valor |
|---|---|
| Identificador | CU-14 |
| Actor principal | Vendedor, administrador de empresa |
| Módulo | Comercial / Caja |
| Requisitos relacionados | RF-22, RF-23 |
| Estado | Construido |
| Manual de usuario | [Vendedor](../manual-de-usuario/03-vendedor.md) |

## Descripción

El informe preveía convertir la cotización en un pedido; el sistema construido la carga directamente en el carrito de la caja y se cobra con los precios cotizados.

## Precondiciones

- Turno abierto y carrito vacío.
- La cotización está vigente y no se ha cobrado.

## Flujo básico

1. En la caja pulsa «Cargar cotización».
2. Escribe el número («Por ejemplo 12 o COT-00000012») y pulsa «Cargar».
3. Los productos aparecen con los precios cotizados.
4. Cobra como cualquier venta (CU-15).

## Flujos alternos

- A1. «Quitar cotización» la suelta sin cobrarla.

## Flujos de excepción

- E1. Carrito con productos: «Vacía el carrito para cargar una cotización.»
- E2. Cotización vencida mientras se cobra: «…venció mientras la cobrabas; vuelve a cargarla.»
- E3. Cotización ya cobrada: no se puede usar otra vez.
- E4. «No se pudieron consultar los precios de hoy. Revisa la conexión; la cotización sigue cargada.»

## Postcondiciones

- Al cobrar, la cotización queda cobrada y enlazada a la venta.

## Reglas de negocio

- Se cobra exactamente lo cotizado.

![Cobrar una cotización en la caja (reemplaza «Convertir cotización en pedido»)](../manual-de-usuario/img/caja-cotizacion-cargada.png)

[Volver al catálogo](README.md)
