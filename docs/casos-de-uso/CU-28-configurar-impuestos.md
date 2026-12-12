# CU-28 Configurar impuestos

| Campo | Valor |
|---|---|
| Identificador | CU-28 |
| Actor principal | Administrador de empresa |
| Módulo | Configuración |
| Requisitos relacionados | RF-17 |
| Estado | Construido |
| Manual de usuario | [Administrador de empresa](../manual-de-usuario/02-administrador.md) |

## Descripción

Dice si el negocio cobra IVA y qué impuesto lleva cada producto.

## Precondiciones

- Sesión de administrador.

## Flujo básico

1. Menú «Impuestos».
2. Responde «Sí, cobro IVA» o «No, no cobro IVA».
3. Si cobra, crea reglas de IVA por producto o categoría.
4. Guarda.

## Flujos alternos

- Ninguno.

## Flujos de excepción

- E1. Sin responder, los productos se venden al precio, sin IVA.

## Postcondiciones

- Las ventas calculan el IVA según estas reglas.

## Reglas de negocio

- Muchos comercios pequeños no están obligados a cobrar IVA.

![Configurar impuestos](../manual-de-usuario/img/impuestos.png)

[Volver al catálogo](README.md)
