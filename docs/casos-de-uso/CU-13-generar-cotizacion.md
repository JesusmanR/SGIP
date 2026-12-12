# CU-13 Generar cotización

| Campo | Valor |
|---|---|
| Identificador | CU-13 |
| Actor principal | Vendedor, administrador de empresa |
| Módulo | Comercial |
| Requisitos relacionados | RF-19, RF-20, RF-21, RF-33, RF-35, RF-37 |
| Estado | Construido |
| Manual de usuario | [Vendedor](../manual-de-usuario/03-vendedor.md) |

## Descripción

Se arma una cotización con precios congelados por unos días y se descarga en PDF para el cliente.

## Precondiciones

- Sesión de vendedor o administrador.

## Flujo básico

1. Menú «Cotizaciones», «Nueva cotización».
2. Elige el cliente («Identificar cliente») o deja «Consumidor final».
3. Busca y agrega productos.
4. Escribe observaciones si hace falta (hasta 400 caracteres).
5. Pulsa «Guardar cotización».
6. Se abre la cotización con su número (COT-00000001), la fecha de vencimiento y «Descargar PDF».

## Flujos alternos

- A1. «Anular cotización» con un motivo (la anula el administrador o quien la creó).

## Flujos de excepción

- E1. Sin productos: «Agrega al menos un producto.»
- E2. Más de 200 líneas: el sistema lo rechaza.

## Postcondiciones

- La cotización queda Vigente con precios congelados.

## Reglas de negocio

- Vale por los días configurados en Mi empresa (de 1 a 365).
- Los valores en pantalla son aproximados; el servidor confirma los precios al guardar.

![Generar cotización](../manual-de-usuario/img/cotizacion-nueva-llena.png)

[Volver al catálogo](README.md)
