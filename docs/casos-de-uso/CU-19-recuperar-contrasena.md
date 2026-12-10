# CU-19 Recuperar contraseña

| Campo | Valor |
|---|---|
| Identificador | CU-19 |
| Actor principal | Cualquier usuario con cuenta |
| Módulo | Seguridad |
| Requisitos relacionados | RF-02 (ampliado, ADR-0036) |
| Estado | Construido |
| Manual de usuario | [Administrador de empresa](../manual-de-usuario/02-administrador.md) |

## Descripción

Quien olvidó su contraseña pide un código de 6 dígitos por correo y elige una nueva.

## Precondiciones

- La cuenta existe.
- El servidor puede enviar correos (en la muestra local no sale ninguno).

## Flujo básico

1. En el acceso pulsa «¿Olvidaste tu contraseña?».
2. Escribe su correo y pulsa «Enviar código».
3. Ve «Si el correo está registrado, te enviamos un código. Revisa también la carpeta de spam.»
4. Escribe el código de 6 dígitos y la contraseña nueva dos veces (al menos 8 caracteres).
5. Pulsa «Cambiar contraseña».
6. Vuelve al acceso con «Listo. Ya puedes entrar con tu contraseña nueva.»

## Flujos alternos

- A1. «Pedir otro código» queda disponible tras 60 segundos.
- A2. «Cambiar correo» vuelve al paso 1.

## Flujos de excepción

- E1. Las contraseñas no coinciden: «Las contraseñas no coinciden.»
- E2. Código incorrecto o vencido: el sistema lo rechaza con su mensaje.

## Postcondiciones

- La contraseña queda cambiada.

## Reglas de negocio

- La respuesta no revela si el correo existe.

![Recuperar contraseña](../manual-de-usuario/img/recuperar-clave-2.png)

[Volver al catálogo](README.md)
