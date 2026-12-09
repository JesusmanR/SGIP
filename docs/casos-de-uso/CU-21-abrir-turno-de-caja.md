# CU-21 Abrir turno de caja

| Campo | Valor |
|---|---|
| Identificador | CU-21 |
| Actor principal | Vendedor, administrador de empresa |
| Módulo | Caja |
| Requisitos relacionados | RF-35 |
| Estado | Construido |
| Manual de usuario | [Vendedor](../manual-de-usuario/03-vendedor.md) |

## Descripción

Antes de vender se cuenta el efectivo del cajón y se abre el turno.

## Precondiciones

- No hay otro turno abierto para esa persona.

## Flujo básico

1. Menú «Caja»: «Abrir turno».
2. Escribe la «Base de efectivo» (si no hay, 0).
3. Pulsa «Abrir turno».
4. La caja queda lista y el encabezado dice «Turno de … · base $ …».

## Flujos alternos

- Ninguno.

## Flujos de excepción

- E1. «Escribe la base de efectivo en pesos enteros; si no hay, escribe 0.»
- E2. «Ya hay un turno abierto».
- E3. «No se pudo abrir el turno.»

## Postcondiciones

- Turno abierto con su base.

## Reglas de negocio

- Sin turno abierto no se puede vender.
- El efectivo de una devolución sale del cajón: para devolver efectivo hace falta un turno.

![Abrir turno de caja](../manual-de-usuario/img/caja-abrir-turno.png)

[Volver al catálogo](README.md)
