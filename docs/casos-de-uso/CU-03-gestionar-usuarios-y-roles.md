# CU-03 Gestionar usuarios y roles

| Campo | Valor |
|---|---|
| Identificador | CU-03 |
| Actor principal | Administrador de empresa |
| Módulo | Seguridad |
| Requisitos relacionados | RF-04 |
| Estado | Construido |
| Manual de usuario | [Administrador de empresa](../manual-de-usuario/02-administrador.md) |

## Descripción

El administrador crea los usuarios de su empresa, les asigna rol, los activa, desactiva o desbloquea.

## Precondiciones

- Sesión de administrador.

## Flujo básico

1. Menú Configuración, «Usuarios»: lista de usuarios con rol y estado.
2. Pulsa el botón para crear un usuario.
3. Escribe Nombre, Correo, Rol, «Contraseña inicial» y «Repite la contraseña».
4. Guarda; el usuario aparece en la lista.
5. Le entrega la contraseña inicial por su cuenta; al entrar, el sistema le pedirá cambiarla (CU-20).

## Flujos alternos

- A1. Abrir un usuario y desactivarlo, activarlo o desbloquearlo desde su detalle.
- A2. Cambiar el rol de un usuario existente.

## Flujos de excepción

- E1. Correo ya registrado: el sistema rechaza el alta e indica el conflicto.
- E2. Contraseña inicial vacía: «Escribe la contraseña inicial.»
- E3. Las dos contraseñas no coinciden: se señala el campo «Repite la contraseña».

## Postcondiciones

- El usuario queda creado o actualizado con su rol.

## Reglas de negocio

- Un usuario no se borra; se desactiva para conservar la historia.
- El usuario nuevo debe cambiar la contraseña inicial en su primer ingreso.
- Los usuarios de una empresa no ven los de otra.

![Gestionar usuarios y roles](../manual-de-usuario/img/usuarios-nuevo.png)

[Volver al catálogo](README.md)
