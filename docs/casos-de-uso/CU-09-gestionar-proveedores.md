# CU-09 Gestionar proveedores

| Campo | Valor |
|---|---|
| Identificador | CU-09 |
| Actor principal | Administrador de empresa |
| Módulo | Abastecimiento |
| Requisitos relacionados | RF-10, RF-12 |
| Estado | Construido |
| Manual de usuario | [Administrador de empresa](../manual-de-usuario/02-administrador.md) |

## Descripción

Alta, consulta y edición de los proveedores.

## Precondiciones

- Sesión de administrador.

## Flujo básico

1. Menú Compras, «Proveedores».
2. Pulsa «Nuevo proveedor».
3. Escribe razón social y NIT (son lo único obligatorio) y los demás datos.
4. Guarda.

## Flujos alternos

- A1. Abrir un proveedor para ver o corregir sus datos y sus condiciones (plazo de pago).

## Flujos de excepción

- E1. Falta la razón social o el NIT: se señala el campo.

## Postcondiciones

- El proveedor queda disponible para productos y órdenes de compra.

## Reglas de negocio

- Sin proveedores no se pueden crear productos ni órdenes.

![Gestionar proveedores](../manual-de-usuario/img/proveedores-nuevo.png)

[Volver al catálogo](README.md)
