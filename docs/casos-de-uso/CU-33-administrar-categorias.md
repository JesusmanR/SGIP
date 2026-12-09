# CU-33 Administrar categorías

| Campo | Valor |
|---|---|
| Identificador | CU-33 |
| Actor principal | Administrador de empresa |
| Módulo | Catálogo |
| Requisitos relacionados | RF-19 |
| Estado | Construido |
| Manual de usuario | [Administrador de empresa](../manual-de-usuario/02-administrador.md) |

## Descripción

Crea y organiza las categorías de productos desde el botón «Categorías» del catálogo.

## Precondiciones

- Sesión de administrador.

## Flujo básico

1. En el «Catálogo» pulsa «Categorías».
2. En el diálogo «Categorías del catálogo» escribe el «Nombre de la categoría nueva» y pulsa para crearla.
3. Renombra o desactiva las existentes. Desactivar no borra: los productos que ya la tienen la conservan.

## Flujos alternos

- Ninguno.

## Flujos de excepción

- E1. Nombre repetido: se rechaza.

## Postcondiciones

- Las categorías sirven para filtrar y para las reglas de ganancia.

## Reglas de negocio

- Una categoría con productos no se borra.

![Administrar categorías](../manual-de-usuario/img/categorias.png)

[Volver al catálogo](README.md)
