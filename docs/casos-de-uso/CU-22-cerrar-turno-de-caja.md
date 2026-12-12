# CU-22 Cerrar turno de caja

| Campo | Valor |
|---|---|
| Identificador | CU-22 |
| Actor principal | Vendedor, administrador de empresa |
| Módulo | Caja |
| Requisitos relacionados | RF-35 |
| Estado | Construido |
| Manual de usuario | [Vendedor](../manual-de-usuario/03-vendedor.md) |

## Descripción

Se cuenta el efectivo, el sistema compara con lo esperado y cierra el turno.

## Precondiciones

- Turno abierto.

## Flujo básico

1. En la caja pulsa «Cerrar turno».
2. Lee el resumen: base, efectivo esperado y lo cobrado por cada medio de pago.
3. En «Efectivo contado» escribe lo que hay en el cajón (base incluida).
4. Si cuadra, aparece «El efectivo cuadra».
5. Pulsa «Cerrar turno».
6. Ve «Turno cerrado» con esperado, contado y diferencia.

## Flujos alternos

- A1. Si no cuadra, aparece «Faltan $ 8.500» (o «Sobran…») y la «Observación» es obligatoria (hasta 200 caracteres).

## Flujos de excepción

- E1. «Escribe el efectivo que contaste; si no hay, escribe 0.»
- E2. «Explica la diferencia: por qué sobra o falta efectivo.»
- E3. «No se pudo cerrar el turno.»

## Postcondiciones

- Turno cerrado; el administrador lo ve en «Turnos de caja» con su diferencia.

## Reglas de negocio

- Un turno cerrado no se reabre.

![Cerrar turno de caja](../manual-de-usuario/img/cierre-turno-diferencia.png)

[Volver al catálogo](README.md)
