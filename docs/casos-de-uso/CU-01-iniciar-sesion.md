# CU-01 Iniciar sesión

| Campo | Valor |
|---|---|
| Identificador | CU-01 |
| Actor principal | Administrador de empresa, vendedor, super administrador de plataforma |
| Módulo | Seguridad |
| Requisitos relacionados | RF-01, RF-02, RF-03 |
| Estado | Construido |
| Manual de usuario | [Administrador de empresa](../manual-de-usuario/02-administrador.md) |

## Descripción

La persona escribe su correo y su contraseña y el sistema la lleva a la pantalla de inicio que corresponde a su rol.

## Precondiciones

- La persona tiene una cuenta activa.
- El sistema está disponible.

## Flujo básico

1. La persona abre la dirección del sistema; se muestra «Inicia sesión en tu cuenta».
2. Escribe su correo y su contraseña (el botón «Mostrar» deja ver la contraseña).
3. Pulsa «Iniciar sesión» (mientras se verifica dice «Iniciando sesión…»).
4. El sistema verifica las credenciales y abre la sesión.
5. Lleva a la persona a su inicio: el administrador al Panel, el vendedor a la Caja, la plataforma a Empresas.

## Flujos alternos

- A1. Si el sistema pide cambiar la contraseña inicial, lleva a CU-20 antes de mostrar cualquier otra pantalla.
- A2. «¿Olvidaste tu contraseña?» lleva a CU-19.
- A3. «¿No tienes cuenta? Créala gratis» lleva a CU-37.

## Flujos de excepción

- E1. Correo o contraseña incorrectos: «El correo o la contraseña no son correctos. Si te equivocas varias veces, la cuenta se bloquea durante N minutos.» El mensaje es el mismo exista o no el correo.
- E2. Cuenta bloqueada por intentos fallidos: el mismo mensaje y el acceso se rechaza hasta que pasa el tiempo de bloqueo.
- E3. Sin conexión con el servidor: «No se pudo conectar con el servidor.»

## Postcondiciones

- Hay una sesión abierta con el rol de la persona.
- El menú muestra solo las secciones de ese rol.

## Reglas de negocio

- El mensaje de error nunca distingue entre correo inexistente y contraseña equivocada.
- Tras varios intentos fallidos la cuenta se bloquea por un tiempo.
- Cada persona ve solo lo que su rol permite; el servidor responde 403 si se intenta otra cosa.

![Iniciar sesión](../manual-de-usuario/img/acceso.png)

[Volver al catálogo](README.md)
