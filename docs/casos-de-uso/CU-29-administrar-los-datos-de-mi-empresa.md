# CU-29 Administrar los datos de Mi empresa

| Campo | Valor |
|---|---|
| Identificador | CU-29 |
| Actor principal | Administrador de empresa (el vendedor solo lee) |
| Módulo | Configuración |
| Requisitos relacionados | RF-03 |
| Estado | Construido |
| Manual de usuario | [Administrador de empresa](../manual-de-usuario/02-administrador.md) |

## Descripción

El administrador edita lo que sale en el recibo, los días de vigencia de las cotizaciones y su PIN.

## Precondiciones

- Sesión de administrador.

## Flujo básico

1. Menú «Mi empresa».
2. Edita nombre comercial, dirección, ciudad, teléfono y correo, y «Días que vale una cotización» (1 a 365).
3. Pulsa «Guardar cambios».
4. Los recibos nuevos usan los datos nuevos.
5. En «Mi PIN de autorización» guarda o cambia el PIN (de 4 a 6 números) con «Guardar PIN».

## Flujos alternos

- Ninguno.

## Flujos de excepción

- E1. PIN de menos de 4 o más de 6 dígitos, o igual a la contraseña: se rechaza.

## Postcondiciones

- Datos guardados.

## Reglas de negocio

- El NIT y la razón social solo los cambia la plataforma (CU-30).

![Administrar los datos de Mi empresa](../manual-de-usuario/img/mi-empresa.png)

[Volver al catálogo](README.md)
