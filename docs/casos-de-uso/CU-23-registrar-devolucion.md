# CU-23 Registrar devolución

| Campo | Valor |
|---|---|
| Identificador | CU-23 |
| Actor principal | Administrador de empresa, vendedor |
| Módulo | Caja |
| Requisitos relacionados | RF-23 (ampliado, ADR-0033) |
| Estado | Construido |
| Manual de usuario | [Vendedor](../manual-de-usuario/03-vendedor.md) |

## Descripción

Se devuelven todos o algunos productos de una venta y el dinero se reparte entre las formas de devolución.

## Precondiciones

- La venta existe.
- Un turno de caja abierto, para el vendedor y para devolver efectivo. Solo el administrador puede devolver sin turno, y nunca en efectivo.

## Flujo básico

1. Menú «Devoluciones».
2. Escribe el «Consecutivo de la venta» (V-00000001) y pulsa «Buscar venta».
3. En «Productos a devolver» pone la cantidad «A devolver» (o pulsa «Anular toda la venta»).
4. Escribe el «Motivo de la devolución».
5. En «Devolución del dinero» reparte el valor entre las formas disponibles hasta ver «Todo repartido».
6. Pulsa «Confirmar devolución».

## Flujos alternos

- A1. Un vendedor con turno abierto necesita el PIN de un administrador; el administrador se autoriza a sí mismo.
- A2. Saldo a favor: si la venta tenía cliente identificado, el valor puede quedar como saldo a favor.
- A3. El administrador sin turno puede devolver por las formas que no son efectivo.

## Flujos de excepción

- E1. Vendedor sin turno: «Abre un turno de caja antes de registrar esta operación.» No puede devolver nada, ni siquiera con el PIN de un administrador.
- E1b. Administrador sin turno que intenta devolver efectivo: «Para devolver efectivo, abre un turno de caja.»
- E2. Saldo a favor sin cliente: «Necesita un cliente identificado.»
- E3. «Falta repartir $ …»: no deja confirmar hasta repartir todo.
- E4. PIN incorrecto o bloqueado.

## Postcondiciones

- Las unidades vuelven al inventario y la devolución queda registrada.

## Reglas de negocio

- Las ventas netas de los informes descuentan lo devuelto.
- Lo pagado se devuelve solo por las formas que permite ese pago.

![Registrar devolución](../manual-de-usuario/img/devolucion-sin-turno.png)

[Volver al catálogo](README.md)
