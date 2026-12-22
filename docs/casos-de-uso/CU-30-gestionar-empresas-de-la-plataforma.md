# CU-30 Gestionar empresas de la plataforma

| Campo | Valor |
|---|---|
| Identificador | CU-30 |
| Actor principal | Super administrador de plataforma (BSP) |
| Módulo | Plataforma |
| Requisitos relacionados | RF-01, RF-02, RF-03 |
| Estado | Construido |
| Manual de usuario | [Plataforma](../manual-de-usuario/01-plataforma.md) |

## Descripción

La plataforma da de alta empresas, las activa o desactiva, les pone su plan y corrige su identidad. No es la única que las crea: cada dueño puede registrar la suya (CU-37), y también aparece en la lista.

## Precondiciones

- Sesión de plataforma.

## Flujo básico

1. Menú Plataforma, «Empresas».
2. Crea una empresa con tipo de documento y número (NIT sin dígito de verificación) y su razón social.
3. Abre la ficha para ver los datos, el plan y los usuarios de la empresa. Si la empresa pidió un plan, dice «Solicitó …», también en la lista.
4. «Activar» o «Desactivar» pide confirmar y un «Motivo (opcional)» que queda en la bitácora. Al activar aparece también «Plan», ya puesto en el que pidió la empresa o, si no pidió, en el que tiene; la empresa queda con el que se confirme.
5. En la sección «Plan» cambia el plan guardado sin cambiar el estado, con «Plan nuevo» y «Cambiar plan».
6. En «Identidad» cambia NIT o razón social con un motivo.

## Flujos alternos

- A1. «Descartar solicitud» quita el plan que pidió la empresa y le deja el que tiene.
- A2. La empresa cambia su elección mientras la plataforma confirma la activación: queda activa con el plan confirmado y la solicitud nueva sigue a la vista.

## Flujos de excepción

- E1. NIT repetido: se rechaza.

## Postcondiciones

- Empresa creada o con su estado cambiado.

## Reglas de negocio

- Una empresa desactivada conserva consulta, no escritura. Nada se borra.
- Al activar, la solicitud de la empresa se da por atendida solo si pidió el plan con el que queda.
- Durante la prueba, ponerle desde «Plan» justo el plan que pidió no quita su solicitud: se quita al activar.

![Gestionar empresas de la plataforma](../manual-de-usuario/img/plataforma-ficha-empresa.png)

[Volver al catálogo](README.md)
