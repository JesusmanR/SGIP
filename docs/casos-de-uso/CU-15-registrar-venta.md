# CU-15 Registrar venta

| Campo | Valor |
|---|---|
| Identificador | CU-15 |
| Actor principal | Vendedor, administrador de empresa |
| Módulo | Caja |
| Requisitos relacionados | RF-23, RF-27, RF-28, RF-35, RF-37 |
| Estado | Construido |
| Manual de usuario | [Vendedor](../manual-de-usuario/03-vendedor.md) |

## Descripción

Se venden productos en el mostrador, se cobra con uno o varios medios de pago y se entrega el recibo.

## Precondiciones

- Turno de caja abierto (CU-21).

## Flujo básico

1. Busca y agrega productos al carrito (CU-08); ajusta cantidades.
2. En «Cliente» deja «Consumidor final» o pulsa «Identificar cliente» (CU-24).
3. Si corresponde, escribe un descuento por producto o «Descuento de toda la compra» (se descuenta antes del IVA).
4. En «Resumen de la venta» revisa Subtotal, IVA, Descuento y «Total a cobrar».
5. Elige el medio de pago (Efectivo, Transferencia, Tarjeta…), el monto, y lo recibido, la referencia o el N.º de aprobación según el medio; pulsa «Agregar pago».
6. Repite hasta que «Falta por pagar» sea $ 0.
7. Pulsa «Cobrar».
8. Aparece «Venta registrada» con el recibo: «Imprimir», «Descargar PDF» o «Nueva venta».

## Flujos alternos

- A1. Cobro mixto: varios medios de pago en una misma venta.
- A2. Descuento: un vendedor necesita el PIN de un administrador (CU-36); el administrador no.
- A3. Domicilio contra entrega: ver CU-25.
- A4. Producto agotado: se vende como encargo con motivo y autorización (CU-26).

## Flujos de excepción

- E1. «Agrega al menos un producto.»
- E2. «Los pagos no suman el total de la venta.»
- E3. «El monto no puede pasar de lo que falta por pagar.»
- E4. «Lo recibido no alcanza para cubrir el monto.»
- E5. «Escribe el número de aprobación.» / «Escribe la referencia.»
- E6. «Sin conexión: no se puede cobrar.»
- E7. «No hay medios de pago activos. Pídele al administrador que los configure.»
- E8. Sin turno abierto: no se puede vender.

## Postcondiciones

- La venta queda registrada con consecutivo (V-00000001) y el inventario baja.
- El recibo muestra: «Este recibo no es una factura electrónica.»

## Reglas de negocio

- El IVA se calcula sobre el valor ya descontado.
- Un domicilio puede ser a Consumidor final (sin factura): se entrega a nombre de quien recibe. Teléfono, dirección, ciudad y «¿Quién recibe?» son obligatorios.
- El saldo a favor solo existe para clientes identificados.

![Registrar venta](../manual-de-usuario/img/caja-cobro-mixto.png)

[Volver al catálogo](README.md)
