# CU-30 Gestionar empresas de la plataforma

| Campo | Valor |
|---|---|
| Identificador | CU-30 |
| Actor principal | Super administrador de plataforma (BSP) |
| Módulo | Plataforma |
| Requisitos relacionados | RF-36 |
| Estado | Construido |
| Manual de usuario | [Plataforma](../manual-de-usuario/01-plataforma.md) |

## Descripción

La plataforma da de alta empresas, las activa o desactiva y corrige su identidad.

## Precondiciones

- Sesión de plataforma.

## Flujo básico

1. Menú Plataforma, «Empresas».
2. Crea una empresa con tipo de documento y número (NIT sin dígito de verificación) y su razón social.
3. Abre la ficha para ver los usuarios de la empresa.
4. «Activar» o «Desactivar» pide confirmar y un «Motivo (opcional)» que queda en la bitácora.
5. En «Identidad» cambia NIT o razón social con un motivo.

## Flujos alternos

- Ninguno.

## Flujos de excepción

- E1. NIT repetido: se rechaza.

## Postcondiciones

- Empresa creada o con su estado cambiado.

## Reglas de negocio

- Una empresa desactivada conserva consulta, no escritura. Nada se borra.

![Gestionar empresas de la plataforma](../manual-de-usuario/img/plataforma-ficha-empresa.png)

[Volver al catálogo](README.md)
