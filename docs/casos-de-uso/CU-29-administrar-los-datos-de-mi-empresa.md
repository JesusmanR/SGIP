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
5. Sube el logo de la empresa: toca el logo, elige una imagen JPEG, PNG o WebP (se ajusta sola) y verás «Logo actualizado.».
6. En «Mi PIN de autorización» guarda o cambia el PIN (de 4 a 6 números) con «Guardar PIN».

## Flujos alternos

- Ninguno.

## Flujos de excepción

- E1. PIN de menos de 4 o más de 6 dígitos, o igual a la contraseña: se rechaza.

## Postcondiciones

- Datos guardados.

## Reglas de negocio

- El NIT y la razón social solo los cambia la plataforma (CU-30).
- El logo solo lo cambia el administrador. Una vez subido, el logo sale arriba en el recibo (en pantalla, al imprimirlo y en el PDF) y en el PDF de la cotización (RF-64). Si la empresa no tiene logo, los documentos salen sin él, como antes. No hay forma de quitarlo: solo de reemplazarlo. Una caja que ya estaba abierta en otro equipo o pestaña sigue mostrando el logo anterior hasta que se recarga o se vuelve a entrar.

![Administrar los datos de Mi empresa](../manual-de-usuario/img/mi-empresa.png)

[Volver al catálogo](README.md)
