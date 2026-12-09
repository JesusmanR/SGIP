# CU-12 Configurar reglas de margen (reglas de ganancia)

| Campo | Valor |
|---|---|
| Identificador | CU-12 |
| Actor principal | Administrador de empresa |
| Módulo | Precios |
| Requisitos relacionados | RF-17, RF-18, RF-19 |
| Estado | Construido |
| Manual de usuario | [Administrador de empresa](../manual-de-usuario/02-administrador.md) |

## Descripción

Define el porcentaje de ganancia por categoría; el sistema calcula con él el precio de venta de cada producto.

## Precondiciones

- Sesión de administrador.

## Flujo básico

1. Menú Configuración, «Reglas de ganancia».
2. Pulsa «Nueva regla».
3. Elige la categoría y escribe el porcentaje (contado y crédito).
4. Guarda.
5. Los precios de los productos afectados se recalculan.

## Flujos alternos

- A1. Editar o cerrar una regla vigente.

## Flujos de excepción

- E1. Porcentaje fuera de rango o dos reglas que se cruzan: el sistema las rechaza.

## Postcondiciones

- Los precios de venta reflejan la regla.

## Reglas de negocio

- El precio nunca se escribe producto por producto.

![Configurar reglas de margen (reglas de ganancia)](../manual-de-usuario/img/reglas-ganancia-nueva.png)

[Volver al catálogo](README.md)
