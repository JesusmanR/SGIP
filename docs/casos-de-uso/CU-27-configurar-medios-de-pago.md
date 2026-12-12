# CU-27 Configurar medios de pago

| Campo | Valor |
|---|---|
| Identificador | CU-27 |
| Actor principal | Administrador de empresa |
| Módulo | Configuración |
| Requisitos relacionados | RF-35 |
| Estado | Construido |
| Manual de usuario | [Administrador de empresa](../manual-de-usuario/02-administrador.md) |

## Descripción

Elige con qué se puede pagar en la caja.

## Precondiciones

- Sesión de administrador.

## Flujo básico

1. Menú Configuración, «Medios de pago».
2. Activa o desactiva cada medio.

## Flujos alternos

- Ninguno.

## Flujos de excepción

- E1. «No se pudo cambiar el medio de pago.»
- E2. Dejar todos apagados: no se permite; debe quedar al menos uno activo.

## Postcondiciones

- La caja ofrece solo los medios activos.

## Reglas de negocio

- «Saldo a favor» lo gestiona el sistema.

![Configurar medios de pago](../manual-de-usuario/img/medios-pago.png)

[Volver al catálogo](README.md)
