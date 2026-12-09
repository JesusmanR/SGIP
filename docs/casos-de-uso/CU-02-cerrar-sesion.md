# CU-02 Cerrar sesión

| Campo | Valor |
|---|---|
| Identificador | CU-02 |
| Actor principal | Administrador de empresa, vendedor, super administrador de plataforma |
| Módulo | Seguridad |
| Requisitos relacionados | RF-01 |
| Estado | Construido |
| Manual de usuario | [Administrador de empresa](../manual-de-usuario/02-administrador.md) |

## Descripción

La persona termina su sesión desde el menú.

## Precondiciones

- Hay una sesión abierta.

## Flujo básico

1. La persona pulsa «Salir» al pie del menú de la izquierda.
2. El sistema borra la sesión del navegador.
3. Se muestra la pantalla «Inicia sesión en tu cuenta».

## Flujos alternos

- A1. Sesión vencida por inactividad: el sistema devuelve a la pantalla de acceso la próxima vez que se usa.

## Flujos de excepción

- E1. Sin conexión: la sesión local se descarta igual y el servidor la deja vencer.

## Postcondiciones

- No queda sesión en el navegador.

## Reglas de negocio

- La sesión caduca sola por inactividad.

![Cerrar sesión](../manual-de-usuario/img/panel.png)

[Volver al catálogo](README.md)
