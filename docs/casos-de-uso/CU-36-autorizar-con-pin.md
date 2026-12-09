# CU-36 Autorizar con PIN

| Campo | Valor |
|---|---|
| Identificador | CU-36 |
| Actor principal | Administrador de empresa (autoriza), vendedor (pide) |
| Módulo | Caja |
| Requisitos relacionados | ADR-0032 |
| Estado | Construido |
| Manual de usuario | [Vendedor](../manual-de-usuario/03-vendedor.md) |

## Descripción

Cuando un vendedor intenta un descuento, un encargo o una devolución, un administrador lo autoriza con su PIN, una sola vez.

## Precondiciones

- El administrador tiene un PIN guardado (CU-29).

## Flujo básico

1. El vendedor pulsa «Cobrar» (o confirmar).
2. Aparece «Autorización del administrador» con lo que se va a autorizar.
3. Elige al administrador y escribe el PIN.
4. Pulsa «Autorizar y cobrar».

## Flujos alternos

- A1. Si quien opera es administrador, no se pide.

## Flujos de excepción

- E1. PIN incorrecto: «… PIN no son correctos.»
- E2. PIN bloqueado por intentos fallidos: debe esperar.

## Postcondiciones

- La operación se registra con quién la autorizó.

## Reglas de negocio

- El PIN se usa una sola vez.

![Autorizar con PIN](../manual-de-usuario/img/caja-pin.png)

[Volver al catálogo](README.md)
