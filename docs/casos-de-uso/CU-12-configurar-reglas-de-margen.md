# CU-12 Configurar reglas de margen (reglas de ganancia)

| Campo | Valor |
|---|---|
| Identificador | CU-12 |
| Actor principal | Administrador de empresa |
| Módulo | Precios |
| Requisitos relacionados | RF-17, RF-18, RF-19 |
| Estado | Construido |
| Manual de usuario | [Administrador de empresa](../manual-de-usuario/02-administrador.md) |

## Descripción

Define un porcentaje de ganancia general por categoría o proveedor, para darle el mismo porcentaje a muchos productos a la vez sin escribirlo producto por producto. Es opcional: el precio de cada producto se escribe en el propio producto (CU-04).

## Precondiciones

- Sesión de administrador.

## Flujo básico

1. Menú Configuración, «Reglas de ganancia».
2. Pulsa «Nueva regla».
3. Elige a qué se aplica («Todas las categorías» o una; «Todos los proveedores» o uno), si es de contado o a crédito, el «Porcentaje de ganancia» (con coma, por ejemplo 12,5) y, si quieres, hasta cuándo rige.
4. Revisa «Productos que cambian de impuesto» (la pantalla busca cuáles cambiarían de tratamiento de IVA).
5. Guarda.
6. Los productos a los que aplica toman el porcentaje.

## Flujos alternos

- A1. Editar o cerrar una regla vigente.

## Flujos de excepción

- E1. Porcentaje fuera de rango o dos reglas que se cruzan: el sistema las rechaza.

## Postcondiciones

- Los productos afectados reflejan el porcentaje de la regla.

## Reglas de negocio

- Las reglas no son obligatorias: sin ninguna, el precio sale del que se escribe en cada producto.
- Una regla cerrada deja de regir; las cerradas se ven marcando la casilla de la lista.
- A qué productos se aplica y si es de contado o a crédito no se cambia: sería otra regla.

![Configurar reglas de margen (reglas de ganancia)](../manual-de-usuario/img/reglas-ganancia-nueva.png)

[Volver al catálogo](README.md)
