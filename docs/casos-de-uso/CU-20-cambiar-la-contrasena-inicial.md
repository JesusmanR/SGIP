# CU-20 Cambiar la contraseña inicial

| Campo | Valor |
|---|---|
| Identificador | CU-20 |
| Actor principal | Usuario nuevo |
| Módulo | Seguridad |
| Requisitos relacionados | RF-04 |
| Estado | Construido |
| Manual de usuario | [Administrador de empresa](../manual-de-usuario/02-administrador.md) |

## Descripción

Quien entra por primera vez con la contraseña que le dio el administrador debe cambiarla antes de seguir.

## Precondiciones

- El usuario fue creado con una contraseña inicial.

## Flujo básico

1. Entra con la contraseña inicial (CU-01).
2. El sistema lo lleva a la pantalla de cambiar la contraseña, la única que puede ver.
3. Escribe la nueva contraseña y la confirma.
4. Guarda y sigue a su inicio.

## Flujos alternos

- Ninguno.

## Flujos de excepción

- E1. Contraseña nueva igual a la actual o demasiado corta: se rechaza («La contraseña nueva debe ser distinta de la actual.»).

## Postcondiciones

- La contraseña inicial deja de servir.

## Reglas de negocio

- Mientras no la cambie, el servidor responde 403 a todo lo demás.

[Volver al catálogo](README.md)
