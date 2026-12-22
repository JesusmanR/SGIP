# Manual de usuario de SGIP

SGIP es el sistema de gestión de inventario y precios de una tienda: catálogo, precios, compras, caja, cotizaciones, devoluciones e informes. Este manual explica, tarea por tarea, cómo se usa cada pantalla. Las capturas son reales: se tomaron de la muestra local del sistema (escritorio de 1366 × 768 y celular de 390 de ancho).

## Cómo leerlo

Cada persona entra con su correo y su contraseña y ve solo lo que su rol permite. Lee el capítulo del rol que te toca.

| Capítulo | Para quién | Qué cubre |
|---|---|---|
| [1. Plataforma (BSP)](01-plataforma.md) | Super administrador de plataforma | Empresas, activar y desactivar, planes, identidad, datos tributarios |
| [2. Administrador de empresa](02-administrador.md) | Dueño o responsable de la tienda | Crear tu cuenta, entrar, recuperar contraseña, catálogo, importar precios, reglas de ganancia, impuestos, proveedores, compras, inventario, informes, usuarios, medios de pago, Mi empresa, Mi plan, turnos |
| [3. Vendedor](03-vendedor.md) | Quien atiende en el mostrador | Turno, vender, cobrar, descuento, recibo, cierre, devoluciones, cotizaciones, clientes, domicilios |
| [4. Preguntas frecuentes y mensajes](04-preguntas-frecuentes.md) | Todos | Instalar SGIP como app en el computador o el celular, y qué hacer ante los mensajes de error más comunes |

El administrador también puede hacer todo lo del vendedor (vender, devolver, cotizar); por eso el capítulo 3 le sirve igual.

## Datos de prueba de la muestra

Para practicar con la muestra local (ver `muestra/LEEME.md` en el repositorio):

| Quién | Correo | Clave |
|---|---|---|
| Administrador | admin@muestra.com | Admin-Muestra-26 |
| Vendedor | vendedor@muestra.com | Vende-Muestra-26 |
| Plataforma | plataforma@muestra.com | Plata-Muestra-26 |

El PIN del administrador de la muestra es 4829. Son claves de prueba, solo locales.

## Cosas que conviene saber

- Los valores están en pesos colombianos, sin decimales.
- Los productos nuevos solo los crea el administrador desde el Catálogo. La caja solo vende.
- Un documento de ayuda por cada caso de uso está en [casos de uso](../casos-de-uso/README.md); las pantallas originales de diseño y cómo cambiaron, en [mockups](../mockups/README.md).
- En el celular el menú se abre con el botón «Menú» de la parte de arriba.

![Menú en el celular](img/movil-menu.png)

## Cómo se tomaron las capturas

Los scripts están en [capturas](capturas/). Necesitan la muestra encendida (`muestra/lib/muestra.sh arrancar`) y usan el Chromium que Playwright ya tiene instalado:

```
node docs/manual-de-usuario/capturas/simples.mjs
```

Los demás scripts (`caja.mjs`, `caja2.mjs`, `cotizacion.mjs`, `caja3.mjs`, `admin.mjs`, `extra.mjs`, `extra2.mjs`) hacen los recorridos con clics y se ejecutan en ese orden sobre una muestra limpia.
