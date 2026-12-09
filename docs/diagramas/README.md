# SGIP · Diagramas UML

Los diagramas están escritos en PlantUML (texto) y generados como imagen PNG.
Describen **el sistema construido** (rama `develop`, esquema V1 a V53), salvo
donde dice «no construido».

- `fuente/` el código PlantUML, editable en texto plano.
- `png/` las imágenes, con el mismo nombre que su fuente.
- `fuente/comun.iuml` la paleta y la tipografía compartidas.

## Índice

Los nombres de clases, tablas y rutas de cada diagrama son los reales del código;
las explicaciones en prosa están en [`../manual-tecnico.md`](../manual-tecnico.md),
[`../api.md`](../api.md) y [`../diccionario-de-datos.md`](../diccionario-de-datos.md).

### Casos de uso

Los diagramas `01*` los mantiene la documentación de casos de uso; se listan aquí para tenerlos todos juntos.

| Fuente | Qué muestra | Figura |
|---|---|---|
| [`01a_cu_seguridad_catalogo`](png/01a_cu_seguridad_catalogo.png) | Casos de uso de seguridad y catálogo | 1 |
| [`01b_cu_abastecimiento`](png/01b_cu_abastecimiento.png) | Casos de uso de abastecimiento y precios | 2 |
| [`01c_cu_comercial`](png/01c_cu_comercial.png) | Casos de uso comerciales, inventario e informes | 3 |

### Clases (por módulo, con las clases reales del back)

| Fuente | Qué muestra | Figura |
|---|---|---|
| [`02a_clases_catalogo`](png/02a_clases_catalogo.png) | Productos, categorías, proveedores e imágenes: controladores, servicios, repositorios y entidades | 4 |
| [`02b_clases_comercial`](png/02b_clases_comercial.png) | Caja: venta, turno, pagos, clientes, domicilios, encargos y recibo | 5 |
| [`02c_clases_logica`](png/02c_clases_logica.png) | Importación de listas de precios y reglas de margen | 6 |
| [`02d_clases_logica_comercial`](png/02d_clases_logica_comercial.png) | Cotizaciones, devoluciones y saldo a favor | 7 |
| [`02e_clases_seguridad`](png/02e_clases_seguridad.png) | Sesión, claves, PIN, recuperación y filtros | 8 |
| [`02f_clases_inventario_informes`](png/02f_clases_inventario_informes.png) | Inventario, compras, informes con Excel y panel | 8b |
| [`02g_clases_plataforma`](png/02g_clases_plataforma.png) | Plataforma (SUPER_ADMIN), empresa y configuración tributaria | 8c |

### Secuencias

| Fuente | Qué muestra | Figura |
|---|---|---|
| [`03a_sec_autenticacion`](png/03a_sec_autenticacion.png) | Ingreso con correo y clave, bloqueo, token y filtros de cada petición | 9 |
| [`03b_sec_importacion_lectura`](png/03b_sec_importacion_lectura.png) | Importación: subir, leer y validar la lista | 10 |
| [`03c_sec_importacion_aplicacion`](png/03c_sec_importacion_aplicacion.png) | Importación: aplicar la carga (histórico de costos y productos) | 11 |
| [`03d_sec_venta_caja`](png/03d_sec_venta_caja.png) | Venta en la caja con turno abierto, PIN, idempotencia y descuento de inventario | 12 |
| [`03e_sec_cotizacion_a_caja`](png/03e_sec_cotizacion_a_caja.png) | Crear una cotización y cobrarla en la caja | 12b |
| [`03f_sec_devolucion`](png/03f_sec_devolucion.png) | Devolución con PIN, reembolsos, saldo a favor y reingreso | 12c |

### Actividades y estados

| Fuente | Qué muestra | Figura |
|---|---|---|
| [`04_actividad_importacion`](png/04_actividad_importacion.png) | Flujo completo de la importación de precios | 13 |
| [`05a_estados_producto`](png/05a_estados_producto.png) | Estado de existencias: ACTIVO, CRITICO, AGOTADO | 14 |
| [`05b_estados_cotizacion`](png/05b_estados_cotizacion.png) | Estados de la cotización: VIGENTE, VENCIDA (calculada), CONVERTIDA, ANULADA | 15 |
| [`05c_estados_factura`](png/05c_estados_factura.png) | **No construido (fase siguiente):** estados de la factura electrónica | 16 |

### Arquitectura y despliegue

| Fuente | Qué muestra | Figura |
|---|---|---|
| [`06_componentes`](png/06_componentes.png) | Componentes: navegador, servidor del front, back, MySQL, archivos y correo | 17 |
| [`06b_componentes_web`](png/06b_componentes_web.png) | Estructura del front (`paginas`, `componentes`, `servicios`, `hooks`, `estilos`) | 17b |
| [`07_despliegue`](png/07_despliegue.png) | Paquete de entrega en un PC: `mysqld` 3307, `java` 8080 y `node` 5173 (según su diseño, rama `feat/paquete-entrega`) | 18 |
| [`07b_despliegue_desarrollo`](png/07b_despliegue_desarrollo.png) | Desarrollo (Vite 5173, Spring Boot 8080, MySQL 3306) y muestra local (puertos al azar) | 18b |

### Entidad-relación (generados del esquema real: 50 tablas, 6 vistas, 4 funciones)

| Fuente | Qué muestra | Figura |
|---|---|---|
| [`08_entidad_relacion`](png/08_entidad_relacion.png) | Mapa completo de tablas y llaves foráneas (las tablas sin relaciones se listan en una nota) | 37 |
| [`08a_er_seguridad`](png/08a_er_seguridad.png) | Empresas, usuarios, sesiones y seguridad | 19 |
| [`08b_er_catalogo`](png/08b_er_catalogo.png) | Catálogo, costos y precios | 20 |
| [`08c_er_comercial`](png/08c_er_comercial.png) | Clientes, cotizaciones, ventas, pagos, turnos y domicilios | 21 |
| [`08d_er_devoluciones`](png/08d_er_devoluciones.png) | Devoluciones, reembolsos y saldo a favor | 21b |
| [`09_er_parametrizacion`](png/09_er_parametrizacion.png) | Parametrización: impuestos, UVT, consecutivos y calendario | 22 |

Las columnas, tipos y restricciones de cada tabla están en
[`../diccionario-de-datos.md`](../diccionario-de-datos.md). Las figuras 23 a 36 del informe
son las pantallas (`../mockups/`).

## Cómo regenerar

Hace falta Java y el `plantuml.jar` (no se versiona). El motor `smetana` evita instalar Graphviz.
`PLANTUML_LIMIT_SIZE` permite imágenes grandes (el mapa completo mide unos 3600 por 5300 píxeles).

```
java -Djava.awt.headless=true -DPLANTUML_LIMIT_SIZE=16384 -jar plantuml.jar -Playout=smetana -charset UTF-8 -tpng -o ../png fuente/<archivo>.puml
```

Los diagramas `08*` y `09*` los genera una herramienta a partir del esquema de una base creada con las
migraciones; si cambia el esquema, hay que regenerarlos (y el diccionario de datos).

## Los de caso de uso (`01*`)

Pertenecen a otra rama de documentación y pueden no coincidir aún con lo construido; la fuente de verdad
de lo que hace el sistema es [`../api.md`](../api.md).
