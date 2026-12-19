# CU-25 Gestionar domicilios

| Campo | Valor |
|---|---|
| Identificador | CU-25 |
| Actor principal | Vendedor, administrador de empresa |
| Módulo | Caja |
| Requisitos relacionados | RF-23 |
| Estado | Construido |
| Manual de usuario | [Vendedor](../manual-de-usuario/03-vendedor.md) |

## Descripción

Ventas que salen de la tienda: se registran con cliente y dirección y se cobran al entregar.

## Precondiciones

- Turno abierto. El cliente puede ser Consumidor final (domicilio sin factura) o un cliente identificado.

## Flujo básico

1. En la caja deja «Consumidor final» (sin factura) o identifica al cliente, y marca «Domicilio».
2. Escribe teléfono, dirección, ciudad y «¿Quién recibe?».
3. Pulsa «Registrar para cobrar en la entrega».
4. La mercancía sale de la tienda al registrarlo.
5. En «Domicilios», el pedido aparece por despachar; al entregarlo se registra el cobro («Domicilios por cobrar»).

## Flujos alternos

- A1. «Cancelar el cobro» antes de confirmarlo.

## Flujos de excepción

- E1. «Falta la dirección del domicilio.» / «Falta el teléfono del domicilio.» / «Falta la ciudad del domicilio.» / «Falta quién recibe el domicilio.»
- E2. «Un domicilio contra entrega no lleva pagos.»
- E3. «No se pudo registrar el cobro.»

## Postcondiciones

- Saldo por cobrar hasta la entrega.

## Reglas de negocio

- Un domicilio no se paga al registrarlo.

![Gestionar domicilios](../manual-de-usuario/img/domicilios.png)

[Volver al catálogo](README.md)
