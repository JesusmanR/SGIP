# CU-24 Gestionar clientes

| Campo | Valor |
|---|---|
| Identificador | CU-24 |
| Actor principal | Vendedor, administrador de empresa |
| Módulo | Clientes |
| Requisitos relacionados | RF-37 |
| Estado | Construido |
| Manual de usuario | [Vendedor](../manual-de-usuario/03-vendedor.md) |

## Descripción

Buscar, crear y corregir clientes, en la caja o en la lista de clientes.

## Precondiciones

- Sesión de vendedor o administrador.

## Flujo básico

1. En la caja, «Identificar cliente»; elige el tipo de documento y escribe la «Identificación».
2. Pulsa «Buscar cliente».
3. Si existe, «Usar este cliente»; si no, llena nombre completo y correo, marca «El cliente autoriza el tratamiento de sus datos» y pulsa «Guardar cliente».
4. En el menú «Clientes» se ve la lista con buscador y se edita teléfono, correo y dirección.

## Flujos alternos

- A1. «Corregir datos» a un cliente encontrado.

## Flujos de excepción

- E1. «Escribe el número de identificación.»
- E2. Sin la autorización: «Falta la autorización para tratar sus datos.»
- E3. «No se pudo buscar el cliente.»

## Postcondiciones

- El cliente queda asociado a la venta.

## Reglas de negocio

- El tratamiento de datos exige autorización expresa.
- Se puede vender como Consumidor final.

![Gestionar clientes](../manual-de-usuario/img/clientes-editar.png)

[Volver al catálogo](README.md)
