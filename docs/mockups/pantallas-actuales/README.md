# Pantallas construidas

Capturas reales del sistema construido (muestra local, diciembre de 2026): escritorio de 1366 × 768 y, cuando existe, celular de 390 de ancho (archivos con el sufijo `-movil`). Se regeneran con los scripts de `docs/manual-de-usuario/capturas/`.

El marco de la aplicación pasó al **diseño nuevo de Figma** (ADR-0034): menú lateral agrupado en Operación, Compras, Inventario y Configuración, encabezado de página con título y acciones, tarjetas numeradas en la caja. Los mockups originales de `../png/` son de la primera paleta y de un sistema de una sola empresa, y se conservan como referencia histórica.

## De los mockups originales a las pantallas construidas

| Mockup original | Pantalla construida | Qué cambió |
|---|---|---|
| P-01 Acceso (escritorio) | [acceso.png](acceso.png) | Dos paneles: formulario a la izquierda y lema de marca a la derecha. Añade «Mostrar» la contraseña y el enlace «¿Olvidaste tu contraseña?». |
| P-01m Acceso (móvil) | [acceso-movil.png](acceso-movil.png) | El panel de marca se oculta; queda solo el formulario. |
| (sin mockup) | [recuperar-clave.png](recuperar-clave.png) | Pantalla nueva: recuperar la contraseña con un código de 6 dígitos por correo. |
| P-02 Panel de indicadores | [panel.png](panel.png) | Tarjetas de referencias activas, existencia crítica, agotadas y capital en inventario; tabla de existencia crítica, última carga de precios y movimiento de 30 días. |
| P-03 Catálogo de productos | [catalogo.png](catalogo.png), [catalogo-movil.png](catalogo-movil.png) | Filtros por categoría, proveedor y existencia; vista Tabla o Tarjetas; avisos «cerca del umbral» y «Sin proveedor». |
| P-04 Ficha de producto | [catalogo.png](catalogo.png) (acción «Editar») | No hay ficha aparte: el producto se ve en la tabla o tarjeta y se edita con «Editar». |
| P-05 Registro de producto | [catalogo-nuevo-producto.png](catalogo-nuevo-producto.png) | Formulario «Nuevo producto» desde el catálogo; es la única forma de crear productos (la caja no los crea). |
| P-06 Gestión de proveedores | [proveedores.png](proveedores.png) | Lista y alta de proveedores; solo razón social y NIT son obligatorios. |
| P-07 Importación de lista de precios | [importar-precios.png](importar-precios.png), [importar-precios-vista-previa.png](importar-precios-vista-previa.png) | Tres pasos (cargar, vista previa, resultado). Se usa una plantilla propia en vez de configurar columnas por proveedor. |
| P-08 Configuración de reglas de margen | [reglas-ganancia.png](reglas-ganancia.png) | Se llama «Reglas de ganancia». |
| P-09 Generación de cotización | [cotizacion-nueva.png](cotizacion-nueva.png), [cotizacion-detalle.png](cotizacion-detalle.png), [cotizaciones.png](cotizaciones.png) | Precios congelados con vencimiento, PDF descargable y carga de la cotización en la caja. |
| P-10 Lectura de código de barras | [caja-venta.png](caja-venta.png) | El lector vive en la caja («Buscar producto o escanear código» y «Escanear con la cámara»). |
| P-11 Ingresos y egresos | [inventario.png](inventario.png) | Lista de movimientos de inventario con historial por producto. |
| P-12 Rotación de inventario | [informes.png](informes.png) | Se resuelve con los informes «Inventario valorizado» y «Sin movimiento». |
| P-13 Emisión y consulta de facturas | [caja-recibo.png](caja-recibo.png) | No hay factura electrónica: el sistema emite un recibo («Este recibo no es una factura electrónica.»). |

## Pantallas sin mockup original

Faltaban en los mockups y hoy existen:

| Pantalla | Archivo |
|---|---|
| Caja sin turno | [caja-sin-turno.png](caja-sin-turno.png), [caja-sin-turno-movil.png](caja-sin-turno-movil.png) |
| Abrir turno | [caja-abrir-turno.png](caja-abrir-turno.png) |
| Caja con una venta en curso | [caja.png](caja.png), [caja-venta.png](caja-venta.png), [caja-venta-movil.png](caja-venta-movil.png) |
| Cierre de turno | [cierre-turno.png](cierre-turno.png) |
| Turnos de caja | [turnos-caja.png](turnos-caja.png) |
| Devoluciones | [devoluciones.png](devoluciones.png), [devolucion.png](devolucion.png) |
| Domicilios | [domicilios.png](domicilios.png) |
| Encargos | [encargos.png](encargos.png) |
| Medios de pago | [medios-pago.png](medios-pago.png) |
| Clientes | [clientes.png](clientes.png), [clientes-movil.png](clientes-movil.png) |
| Cotizaciones en el celular | [cotizaciones-movil.png](cotizaciones-movil.png) |
| Impuestos | [impuestos.png](impuestos.png) |
| Órdenes de compra | [ordenes-compra.png](ordenes-compra.png) |
| Usuarios | [usuarios.png](usuarios.png), [usuarios-nuevo.png](usuarios-nuevo.png) |
| Mi empresa | [mi-empresa.png](mi-empresa.png) |
| Menú en el celular | [menu-movil.png](menu-movil.png) |
| Empresas de la plataforma (alta y listado, que el README original daba por «falta diseñar») | [plataforma-empresas.png](plataforma-empresas.png), [plataforma-ficha-empresa.png](plataforma-ficha-empresa.png) |
| Datos tributarios | [plataforma-tributario.png](plataforma-tributario.png) |

No existe pantalla de estado de sincronización: la versión construida no tiene modo sin conexión (la caja avisa «Sin conexión: no se puede cobrar.»).
