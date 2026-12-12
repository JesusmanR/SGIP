# CU-26 Gestionar encargos

| Campo | Valor |
|---|---|
| Identificador | CU-26 |
| Actor principal | Administrador de empresa (el vendedor vende con PIN) |
| Módulo | Caja |
| Requisitos relacionados | RF-28 |
| Estado | Construido |
| Manual de usuario | [Administrador de empresa](../manual-de-usuario/02-administrador.md) |

## Descripción

Productos vendidos sin existencia que el cliente espera.

## Precondiciones

- Producto con existencia 0.

## Flujo básico

1. En la caja se agrega el producto agotado.
2. Escribe el «Motivo del encargo» y la autorización (un vendedor usa el PIN).
3. Cobra la venta (CU-15).
4. El administrador ve el encargo en «Encargos» con la entrega estimada.
5. Cuando el producto llega pasa a «Encargos que ya llegaron» y se marca entregado.

## Flujos alternos

- Ninguno.

## Flujos de excepción

- E1. «No se pudo marcar el encargo como entregado.»

## Postcondiciones

- El encargo queda entregado y deja de ser pendiente; también sale en «Pendientes de reposición».

## Reglas de negocio

- Vender sin existencia exige autorización.

![Gestionar encargos](../manual-de-usuario/img/encargos.png)

[Volver al catálogo](README.md)
