# CU-04 Registrar producto

| Campo | Valor |
|---|---|
| Identificador | CU-04 |
| Actor principal | Administrador de empresa |
| Módulo | Catálogo |
| Requisitos relacionados | RF-05, RF-17, RF-19, RF-27 |
| Estado | Construido |
| Manual de usuario | [Administrador de empresa](../manual-de-usuario/02-administrador.md) |

## Descripción

El administrador crea un producto en el catálogo con su costo, categoría, proveedor y existencia; el precio de venta se calcula con las reglas de ganancia.

## Precondiciones

- Sesión de administrador.
- Existe al menos un proveedor (cada producto nuevo necesita uno).

## Flujo básico

1. Menú Operación, «Catálogo»; pulsa «Nuevo producto».
2. Llena nombre, código, categoría, proveedor y costo (y existencia mínima).
3. Guarda.
4. El sistema calcula el precio de contado y de crédito con la regla de ganancia que corresponde y el IVA según las reglas de impuestos.
5. El producto aparece en la lista.

## Flujos alternos

- A1. Si no hay proveedores, la pantalla de proveedores dice «Primero crea un proveedor».

## Flujos de excepción

- E1. Código ya usado por otro producto: el sistema lo rechaza.
- E2. Faltan datos obligatorios: se señala cada campo.

## Postcondiciones

- El producto existe con precios calculados.

## Reglas de negocio

- La caja nunca crea productos: solo el administrador, desde el catálogo.
- El precio de venta sale del costo y de la regla de ganancia, no se escribe a mano.

![Registrar producto](../manual-de-usuario/img/catalogo-nuevo-producto.png)

[Volver al catálogo](README.md)
