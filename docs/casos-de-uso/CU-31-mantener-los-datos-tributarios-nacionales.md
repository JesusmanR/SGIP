# CU-31 Mantener los datos tributarios nacionales

| Campo | Valor |
|---|---|
| Identificador | CU-31 |
| Actor principal | Super administrador de plataforma (BSP) |
| Módulo | Plataforma |
| Requisitos relacionados | RF-17 |
| Estado | Construido |
| Manual de usuario | [Plataforma](../manual-de-usuario/01-plataforma.md) |

## Descripción

La plataforma mantiene lo común a todas las tiendas: la UVT de cada año y los impuestos.

## Precondiciones

- Sesión de plataforma.

## Flujo básico

1. Menú «Datos tributarios».
2. Revisa el resumen y la alerta de UVT del año siguiente.
3. Carga o corrige la UVT y las tarifas.
4. Guarda.

## Flujos alternos

- Ninguno.

## Flujos de excepción

- E1. Valores inválidos: se señala el campo.

## Postcondiciones

- Todas las empresas usan los valores nuevos.

## Reglas de negocio

- Sin la UVT del año nuevo, nadie deja de vender.

![Mantener los datos tributarios nacionales](../manual-de-usuario/img/plataforma-tributario.png)

[Volver al catálogo](README.md)
