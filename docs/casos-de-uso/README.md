# Casos de uso de SGIP

Catálogo de los casos de uso del sistema construido (rama `develop`, diciembre de 2026).

- La numeración CU-01 a CU-18 es la del [Anexo E](../informe/SGIP_Anexo_E_Casos_de_Uso.docx). Los casos CU-19 en adelante nacieron durante la construcción y no están en el informe.
- Tres casos del informe **no se construyeron**: CU-06 (desactivar producto), CU-10 (correspondencia de columnas) y CU-16 (factura electrónica). CU-14 se construyó de otra forma: la cotización se carga en la caja, en vez de convertirse en un pedido.
- Los mensajes entre comillas son los que muestra la pantalla.
- Cada especificación enlaza con el capítulo del [manual de usuario](../manual-de-usuario/README.md) donde se explica con capturas.
- Los requisitos RF-xx son los del informe v5. «ADR-00xx» indica que el caso nace de una decisión posterior, en `docs/decisiones/`.

Resumen: 37 casos de uso, 34 construidos y 3 no construidos.

## Diagramas

Las fuentes están en `docs/diagramas/fuente/01*_cu_*.puml` y los PNG en `docs/diagramas/png/`.

![SGIP — Seguridad y plataforma](../diagramas/png/01a_cu_seguridad_catalogo.png)

![SGIP — Catálogo](../diagramas/png/01e_cu_catalogo.png)

![SGIP — Abastecimiento, precios e inventario](../diagramas/png/01b_cu_abastecimiento.png)

![SGIP — Caja y ventas](../diagramas/png/01c_cu_comercial.png)

![SGIP — Cotizaciones, informes y configuración](../diagramas/png/01d_cu_cotizaciones_informes.png)

## Catálogo

| Código | Nombre | Actor | Módulo | RF relacionado | Estado |
|---|---|---|---|---|---|
| CU-01 | [Iniciar sesión](CU-01-iniciar-sesion.md) | Administrador de empresa, vendedor, super administrador de plataforma | Seguridad | RF-01, RF-02, RF-03 | Construido |
| CU-02 | [Cerrar sesión](CU-02-cerrar-sesion.md) | Administrador de empresa, vendedor, super administrador de plataforma | Seguridad | RF-01 | Construido |
| CU-03 | [Gestionar usuarios y roles](CU-03-gestionar-usuarios-y-roles.md) | Administrador de empresa | Seguridad | RF-04 | Construido |
| CU-04 | [Registrar producto](CU-04-registrar-producto.md) | Administrador de empresa | Catálogo | RF-05, RF-17, RF-19, RF-27 | Construido |
| CU-05 | [Editar producto](CU-05-editar-producto.md) | Administrador de empresa | Catálogo | RF-06, RF-16, RF-18, RF-27 | Construido |
| CU-06 | Desactivar producto | Administrador de empresa | Catálogo | RF-09 | No construido |
| CU-07 | [Consultar catálogo](CU-07-consultar-catalogo.md) | Administrador de empresa, vendedor (con menos columnas) | Catálogo | RF-07, RF-19, RF-32 | Construido |
| CU-08 | [Consultar producto por código](CU-08-consultar-producto-por-codigo.md) | Vendedor, administrador de empresa | Catálogo / Caja | RF-08, RF-18 | Construido |
| CU-09 | [Gestionar proveedores](CU-09-gestionar-proveedores.md) | Administrador de empresa | Abastecimiento | RF-10, RF-12 | Construido |
| CU-10 | Configurar correspondencia de columnas | Administrador de empresa | Abastecimiento | RF-13 | No construido |
| CU-11 | [Importar lista de precios](CU-11-importar-lista-de-precios.md) | Administrador de empresa | Abastecimiento | RF-11, RF-12, RF-14, RF-15, RF-16, RF-18, RF-28, RF-34 | Construido |
| CU-12 | [Configurar reglas de margen (reglas de ganancia)](CU-12-configurar-reglas-de-margen.md) | Administrador de empresa | Precios | RF-17, RF-18, RF-19 | Construido |
| CU-13 | [Generar cotización](CU-13-generar-cotizacion.md) | Vendedor, administrador de empresa | Comercial | RF-19, RF-20, RF-21, RF-33, RF-35, RF-37 | Construido |
| CU-14 | [Cobrar una cotización en la caja (reemplaza «Convertir cotización en pedido»)](CU-14-cobrar-una-cotizacion-en-la-caja.md) | Vendedor, administrador de empresa | Comercial / Caja | RF-22, RF-23 | Construido |
| CU-15 | [Registrar venta](CU-15-registrar-venta.md) | Vendedor, administrador de empresa | Caja | RF-23, RF-27, RF-28, RF-35, RF-37 | Construido |
| CU-16 | Emitir factura electrónica | Administrador de empresa | Comercial | RF-24, RF-25 | No construido |
| CU-17 | [Registrar ingreso de mercancía](CU-17-registrar-ingreso-de-mercancia.md) | Administrador de empresa | Inventario | RF-26, RF-27, RF-28 | Construido |
| CU-18 | [Consultar reportes (informes)](CU-18-consultar-reportes.md) | Administrador de empresa | Informes | RF-29, RF-30, RF-31 | Construido |
| CU-19 | [Recuperar contraseña](CU-19-recuperar-contrasena.md) | Cualquier usuario con cuenta | Seguridad | RF-02 (ampliado, ADR-0036) | Construido |
| CU-20 | [Cambiar la contraseña inicial](CU-20-cambiar-la-contrasena-inicial.md) | Usuario nuevo | Seguridad | RF-04 | Construido |
| CU-21 | [Abrir turno de caja](CU-21-abrir-turno-de-caja.md) | Vendedor, administrador de empresa | Caja | RF-35 | Construido |
| CU-22 | [Cerrar turno de caja](CU-22-cerrar-turno-de-caja.md) | Vendedor, administrador de empresa | Caja | RF-35 | Construido |
| CU-23 | [Registrar devolución](CU-23-registrar-devolucion.md) | Administrador de empresa, vendedor | Caja | RF-23 (ampliado, ADR-0033) | Construido |
| CU-24 | [Gestionar clientes](CU-24-gestionar-clientes.md) | Vendedor, administrador de empresa | Clientes | RF-37 | Construido |
| CU-25 | [Gestionar domicilios](CU-25-gestionar-domicilios.md) | Vendedor, administrador de empresa | Caja | RF-23 | Construido |
| CU-26 | [Gestionar encargos](CU-26-gestionar-encargos.md) | Administrador de empresa (el vendedor vende con PIN) | Caja | RF-28 | Construido |
| CU-27 | [Configurar medios de pago](CU-27-configurar-medios-de-pago.md) | Administrador de empresa | Configuración | RF-35 | Construido |
| CU-28 | [Configurar impuestos](CU-28-configurar-impuestos.md) | Administrador de empresa | Configuración | RF-17 | Construido |
| CU-29 | [Administrar los datos de Mi empresa](CU-29-administrar-los-datos-de-mi-empresa.md) | Administrador de empresa (el vendedor solo lee) | Configuración | RF-03 | Construido |
| CU-30 | [Gestionar empresas de la plataforma](CU-30-gestionar-empresas-de-la-plataforma.md) | Super administrador de plataforma (BSP) | Plataforma | RF-01, RF-02, RF-03 | Construido |
| CU-31 | [Mantener los datos tributarios nacionales](CU-31-mantener-los-datos-tributarios-nacionales.md) | Super administrador de plataforma (BSP) | Plataforma | RF-17 | Construido |
| CU-32 | [Consultar movimientos de inventario](CU-32-consultar-movimientos-de-inventario.md) | Administrador de empresa | Inventario | RF-27 | Construido |
| CU-33 | [Administrar categorías](CU-33-administrar-categorias.md) | Administrador de empresa | Catálogo | RF-19 | Construido |
| CU-34 | [Gestionar órdenes de compra](CU-34-gestionar-ordenes-de-compra.md) | Administrador de empresa | Abastecimiento | RF-26 | Construido |
| CU-35 | [Consultar el panel](CU-35-consultar-el-panel.md) | Administrador de empresa | Panel | RF-29 | Construido |
| CU-36 | [Autorizar con PIN](CU-36-autorizar-con-pin.md) | Administrador de empresa (autoriza), vendedor (pide) | Caja | ADR-0032 | Construido |
| CU-37 | [Registrar mi negocio](CU-37-registrar-mi-negocio.md) | Dueño de un negocio, sin cuenta todavía | Seguridad / Plataforma | RF-01 (ampliado, ADR-0039) | Construido |

## Casos no construidos

- **CU-06 Desactivar producto.** El informe previó retirar productos del catálogo sin borrarlos. En la versión construida no existe una acción de desactivar productos en la pantalla; no se especifica.
- **CU-10 Configurar correspondencia de columnas.** El informe previó mapear las columnas de cada proveedor. La versión construida usa una plantilla única: el administrador descarga «Descargar plantilla con mis productos», llena el costo y la sube. No hay pantalla de correspondencia de columnas; no se especifica.
- **CU-16 Emitir factura electrónica.** No construido. El sistema entrega un recibo que dice «Este recibo no es una factura electrónica.»; la facturación con un proveedor tecnológico queda fuera de esta versión.
