# CU-35 Consultar el panel

| Campo | Valor |
|---|---|
| Identificador | CU-35 |
| Actor principal | Administrador de empresa |
| Módulo | Panel |
| Requisitos relacionados | RF-29 |
| Estado | Construido |
| Manual de usuario | [Administrador de empresa](../manual-de-usuario/02-administrador.md) |

## Descripción

Resumen de la operación al entrar.

## Precondiciones

- Sesión de administrador.

## Flujo básico

1. Entra al Panel.
2. Lee referencias activas, existencia crítica, agotadas, capital en inventario, última carga de precios y movimiento de los últimos 30 días.

## Flujos alternos

- A1. «Ver todas» lleva a los productos en existencia crítica.

## Flujos de excepción

- E1. Sin cargas: «Sin cargas de precios registradas.»

## Postcondiciones

- Ninguna.

## Reglas de negocio

- Solo el administrador lo ve.

![Consultar el panel](../manual-de-usuario/img/panel.png)

[Volver al catálogo](README.md)
