# Capítulo 2. Administrador de empresa

El administrador es el dueño o responsable de la tienda. Ve todo lo de su empresa: catálogo, precios, compras, inventario, caja, informes y usuarios. Además puede hacer todo lo que hace el vendedor (capítulo 3).

El menú de la izquierda va agrupado en **Operación**, **Compras**, **Inventario** y **Configuración**.

![Panel del administrador](img/panel.png)

## Crear tu cuenta

Caso de uso [CU-37](../casos-de-uso/CU-37-registrar-mi-negocio.md). Si tu negocio todavía no está en SGIP, lo registras tú. Son 30 días gratis con todo incluido y no se pide tarjeta.

1. En la página de inicio pulsa «Comenzar gratis». También puedes llegar desde la pantalla de acceso, con «Créala gratis».
2. En **Tu negocio** escribe el «Nombre del negocio», elige el «Documento» (NIT o cédula) y escribe el «Número», sin el dígito de verificación (el que va después del guion). La ciudad y el teléfono son opcionales.
3. En **Tu cuenta de administrador** escribe tu nombre, tu correo y una contraseña de al menos 8 caracteres, dos veces. Revisa bien el correo: con él vas a entrar y a recuperar la contraseña si la olvidas.
4. Lee los términos (se abren en otra pestaña) y marca «Acepto los términos de uso y la política de datos».
5. Pulsa «Crear mi cuenta».

Quedas dentro de tu Panel, con el aviso «Tu cuenta quedó lista. Tienes todo SGIP gratis por 30 días.» Desde ahí puedes ir a lo primero que hace falta:

- «Agrega tus productos» te lleva al Catálogo.
- «Crea a tus vendedores» te lleva a Usuarios. Tú creas la cuenta de cada persona que trabaja contigo; ella no tiene que registrarse.

Si algo falta o está mal, el mensaje sale junto al campo y no se borra lo que ya escribiste.

Arriba verás cuántos días de prueba te quedan. Toca ese recuadro («Elige tu plan») cuando quieras escoger con qué plan seguir: mira la sección **Mi plan**, más abajo.

Si la cuenta de tu negocio la creó otra persona, no te registres: entra con la contraseña que te dio.

## Entrar al sistema

Caso de uso [CU-01](../casos-de-uso/CU-01-iniciar-sesion.md).

1. Abre la dirección del sistema; verás «Inicia sesión en tu cuenta».
2. Escribe tu correo y tu contraseña. El botón «Mostrar» deja ver la contraseña mientras la escribes.
3. Pulsa «Iniciar sesión». El administrador llega al **Panel**.

![Pantalla de acceso](img/acceso.png)

Si te equivocas varias veces, la cuenta se bloquea por unos minutos. El mensaje es siempre el mismo, sea cual sea el error, para no revelar qué correos existen.

Si es tu primer ingreso con la contraseña que te dio otra persona, el sistema te pide cambiarla antes de seguir ([CU-20](../casos-de-uso/CU-20-cambiar-la-contrasena-inicial.md)).

### Salir

Pulsa «Salir» al pie del menú ([CU-02](../casos-de-uso/CU-02-cerrar-sesion.md)).

## Recuperar la contraseña

Caso de uso [CU-19](../casos-de-uso/CU-19-recuperar-contrasena.md).

1. En la pantalla de acceso pulsa «¿Olvidaste tu contraseña?».
2. Escribe tu correo y pulsa «Enviar código».
3. Te llega un código de 6 dígitos por correo. Si no llega, revisa la carpeta de spam.
4. Escribe el código y la contraseña nueva dos veces (al menos 8 caracteres) y pulsa «Cambiar contraseña».
5. Vuelves al acceso con el aviso «Listo. Ya puedes entrar con tu contraseña nueva.»

![Recuperar la contraseña, paso 2](img/recuperar-clave-2.png)

Si no te llegó, «Pedir otro código» se habilita a los 60 segundos. En la muestra local no sale ningún correo.

## Panel

Caso de uso [CU-35](../casos-de-uso/CU-35-consultar-el-panel.md). Resume la operación: referencias activas, existencia crítica, agotadas, capital en inventario, la última carga de precios y el movimiento de los últimos 30 días. «Ver todas» lleva a los productos que hay que reponer.

## Catálogo y productos

Casos de uso [CU-04](../casos-de-uso/CU-04-registrar-producto.md), [CU-05](../casos-de-uso/CU-05-editar-producto.md), [CU-07](../casos-de-uso/CU-07-consultar-catalogo.md) y [CU-33](../casos-de-uso/CU-33-administrar-categorias.md).

![Catálogo](img/catalogo.png)

**Buscar y filtrar.** Escribe en «Buscar por nombre, código o SKU» o usa los filtros **Categoría**, **Proveedor** y **Existencia** (Disponible, Stock bajo, Agotado). «Tabla» y «Tarjetas» cambian la forma de verlos. La lista va por páginas de 25 productos, en orden alfabético: abajo se ve cuántos productos hay y, cuando hay más de una página, los botones «Anterior» y «Siguiente». Al cambiar la búsqueda o un filtro se vuelve a la primera página. El enlace «Ver todas las existencias críticas» del Panel abre el Catálogo ya filtrado por «Stock bajo».

**Crear un producto.**

1. Pulsa «Nuevo producto».
2. Llena Nombre, Categoría, Proveedor, Código y Costo (y, si los tienes, SKU, Presentación, Código de barras y Descripción). Cada producto nuevo necesita un proveedor: si no hay, el formulario dice «No hay proveedores todavía. Sin proveedor no se puede crear el producto.» y hay que crear uno primero.
3. En **Precio de venta** escribe el «% de ganancia de contado» o el «Precio de venta de contado»: el otro se completa solo. Es obligatorio («Escribe el porcentaje o el precio.»). El que escribas es el que se conserva si después cambia el costo.
4. Si el crédito vale distinto, marca «Usar otro precio a crédito» y escribe su porcentaje o precio.
5. En **Existencias** escribe la «Existencia inicial» y la «Existencia mínima».
6. Guarda. El IVA se calcula según las reglas de impuestos.

Se puede guardar un precio por debajo del costo: la pantalla solo avisa «Queda por debajo del costo: se vendería con pérdida. Puedes guardarlo así.» Para vender sin ganancia o con pérdida hay que escribir el precio, no el porcentaje.

![Nuevo producto](img/catalogo-nuevo-producto.png)

**Editar un producto.** Pulsa «Editar» en su fila. Los productos con la marca «Sin proveedor» se arreglan asignándoles el proveedor correcto.

![Editar producto](img/catalogo-editar-producto.png)

**Imágenes.** En cada fila, «Añadir imágenes» (o «Ver imágenes» si ya tiene) abre la galería del producto: se pueden subir varias a la vez (hasta cinco por producto), elegir cuál es la «Principal» con «Hacer principal» (es la que se ve en el catálogo) y «Eliminar». El vendedor solo ve las que ya existen.

![Galería de imágenes del producto](img/catalogo-galeria.png)

**Categorías.** El botón «Categorías» abre el diálogo «Categorías del catálogo»: escribe el «Nombre de la categoría nueva» para crearla, o renombra y desactiva las existentes. Desactivar no borra: los productos que ya la tienen la conservan.

![Diálogo de categorías](img/categorias.png)

La marca «cerca del umbral» junto a un precio avisa que está cerca del límite de IVA de los celulares.

## Importar una lista de precios

Caso de uso [CU-11](../casos-de-uso/CU-11-importar-lista-de-precios.md).

1. Menú **Importar precios**.
2. Elige el proveedor.
3. Pulsa «Descargar plantilla con mis productos». Se descarga un Excel con los productos de ese proveedor.
4. Abre el Excel, cambia los costos y guárdalo.
5. Súbelo en «Archivo de lista de precios» (se admiten .xlsx y .csv de hasta 10 MB y 20.000 filas).
6. Revisa la vista previa: cuántas filas se aceptan o se rechazan, cuáles cruzan el umbral de IVA y, fila por fila, el costo actual, el nuevo y la variación.
7. Pulsa «Aplicar al catálogo», o «Rechazar carga» si algo no está bien.

![Importar precios](img/importar-precios.png)

![Vista previa de la importación](img/importar-precios-vista-previa.png)

El catálogo no cambia hasta que pulsas «Aplicar al catálogo». Si una fila es de otro proveedor, sale como «De otro proveedor» y el resto se aplica igual.

## Reglas de ganancia

Caso de uso [CU-12](../casos-de-uso/CU-12-configurar-reglas-de-margen.md). Menú Configuración, «Reglas de ganancia». Son porcentajes generales por categoría o proveedor, para darle el mismo porcentaje a muchos productos a la vez sin escribirlo producto por producto. Son opcionales: el precio de cada producto se escribe en el propio producto.

![Reglas de ganancia](img/reglas-ganancia.png)

Para crear una, pulsa «Nueva regla», elige a qué se aplica (todas las categorías o una, todos los proveedores o uno), si es de contado o a crédito, y el «Porcentaje de ganancia» (con coma, por ejemplo 12,5). La pantalla avisa qué productos cambiarían de impuesto. Las reglas cerradas se ven marcando la casilla de arriba.

![Nueva regla](img/reglas-ganancia-nueva.png)

## Impuestos

Caso de uso [CU-28](../casos-de-uso/CU-28-configurar-impuestos.md). Menú «Impuestos». Primero responde si tu negocio cobra IVA («Sí, cobro IVA» o «No, no cobro IVA»). Después elige qué impuesto lleva cada producto con las «Reglas de impuestos». Mientras no respondas, los productos se venden al precio, sin impuestos.

### Impuesto al consumo (8 %)

Es un impuesto distinto del IVA. Lo cobran los restaurantes, las cafeterías, las panaderías y las pastelerías por la comida y la bebida que venden. Si tu negocio es de una persona, tiene un solo local y vende menos de 3.500 UVT al año, no estás obligado. Si no sabes si te toca, pregúntale a tu contador: el sistema no lo decide por ti.

- **Para activarlo:** en «Impuestos», responde «¿Tu negocio cobra impuesto al consumo (8 %)?» marcando «Sí, cobro impuesto al consumo» y guarda. Si en ese momento hay una venta abierta en la Caja, recarga la Caja antes de cobrar.
- **Qué pasa al activarlo:** todos tus productos llevan el 8 %. La pantalla te lo avisa. Si tenías una regla general de IVA, deja de aplicarse a los productos que no tienen regla propia.
- **Si algún producto debe seguir con IVA** (por ejemplo, una bebida empacada), crea una regla para su categoría o para ese producto con «Nueva regla de impuesto» y elige el IVA que le toca.
- **Si no lo activas**, no cambia nada: tus precios, recibos e informes quedan como siempre.
- **Para apagarlo:** quita la marca y guarda. Lo que ya vendiste queda como se vendió. Las reglas que creaste con este impuesto se guardan, pero no se aplican mientras esté apagado: esos productos siguen con la otra regla que les toque (por ejemplo, tu regla general de IVA).

Cuando un producto lleva este impuesto, en el catálogo ves «con INC 8 %» junto a su precio. En el recibo, la cotización y la caja el impuesto sale en su propia fila, «Impuesto al consumo», separado del IVA. Esa fila solo aparece cuando hay algo que mostrar.

![Impuestos](img/impuestos.png)

## Proveedores y órdenes de compra

Casos de uso [CU-09](../casos-de-uso/CU-09-gestionar-proveedores.md), [CU-34](../casos-de-uso/CU-34-gestionar-ordenes-de-compra.md) y [CU-17](../casos-de-uso/CU-17-registrar-ingreso-de-mercancia.md).

**Proveedores.** Menú Compras, «Proveedores», botón «Nuevo proveedor». Solo la razón social y el NIT son obligatorios.

![Nuevo proveedor](img/proveedores-nuevo.png)

**Órdenes de compra.** Menú «Órdenes de compra», «Nueva orden de compra»: elige el proveedor, los productos y las cantidades. Una orden aún no mueve el inventario.

![Órdenes de compra](img/ordenes-compra.png)

![Nueva orden de compra](img/ordenes-compra-nueva.png)

**Recibir mercancía.** Abre la orden y registra la recepción escribiendo solo lo que llegó; lo que falte sigue pendiente para otra entrega. Al confirmar, las existencias suben.

## Inventario

Caso de uso [CU-32](../casos-de-uso/CU-32-consultar-movimientos-de-inventario.md). Menú «Inventario»: cada entrada, salida y ajuste, del más reciente al más antiguo. Puedes ver el historial de un producto y registrar un ajuste revisando antes «Existencia anterior» y «Existencia resultante».

![Inventario](img/inventario.png)

## Informes y Excel

Caso de uso [CU-18](../casos-de-uso/CU-18-consultar-reportes.md). Menú «Informes», cuatro pestañas:

- **Inventario valorizado:** lo que hay en bodega y cuánto vale.
- **Sin movimiento:** productos que no se venden en unas fechas.
- **Ventas netas:** lo vendido menos lo devuelto entre dos fechas, por producto o por vendedor.
- **Pendientes de reposición:** lo vendido sin existencia que falta traer.

Cada informe se baja con «Descargar en Excel». Las fechas pueden abarcar a lo sumo un año.

En «Ventas netas», si en las fechas elegidas vendiste productos con impuesto al consumo, verás también una columna y una cifra «Impuesto al consumo», separadas del IVA, y lo mismo en el Excel. Si no hubo, no aparecen. «Vendido (con impuestos)» ya trae todos los impuestos incluidos.

![Informe de inventario valorizado](img/informes-inventario.png)

![Informe de ventas netas](img/informes-ventas-netas.png)

![Informe sin movimiento](img/informes-sin-movimiento.png)

![Informe de pendientes de reposición](img/informes-pendientes.png)

## Usuarios

Caso de uso [CU-03](../casos-de-uso/CU-03-gestionar-usuarios-y-roles.md). Menú Configuración, «Usuarios».

1. Crea un usuario: nombre, correo, rol y «Contraseña inicial» (repítela).
2. Entrégale la contraseña por tu cuenta; al entrar, el sistema le pedirá cambiarla.
3. Desde su detalle puedes desactivarlo, activarlo o desbloquearlo. Un usuario nunca se borra.

![Usuarios](img/usuarios.png)

![Nuevo usuario](img/usuarios-nuevo.png)

## Medios de pago

Caso de uso [CU-27](../casos-de-uso/CU-27-configurar-medios-de-pago.md). Menú «Medios de pago»: activa o apaga con qué se puede pagar en la caja. Debe quedar al menos uno activo. «Saldo a favor» lo gestiona el sistema.

![Medios de pago](img/medios-pago.png)

## Mi empresa

Caso de uso [CU-29](../casos-de-uso/CU-29-administrar-los-datos-de-mi-empresa.md). Menú «Mi empresa».

- Edita nombre comercial, dirección, ciudad, teléfono y correo: salen en el encabezado de los recibos nuevos.
- «Días que vale una cotización» (de 1 a 365).
- «Mi PIN de autorización» (de 4 a 6 números): el PIN que autoriza descuentos, encargos y devoluciones de los vendedores. «Guardar PIN».
- El **logo** de la empresa: toca el logo, elige una imagen JPEG, PNG o WebP (se ajusta sola) y verás «Logo actualizado.». Solo el administrador lo cambia. Una vez subido, aparece arriba en el recibo y en el PDF de la cotización; no se puede quitar, solo reemplazar.
- El NIT y la razón social solo los cambia la plataforma.

![Mi empresa](img/mi-empresa.png)

## Mi plan

Menú «Mi plan» (grupo Configuración). Aquí ves qué plan tiene tu negocio y cuánto llevas usado.

- **Emprende**: hasta 2 usuarios y 1.000 productos. Incluye la venta, el catálogo y el inventario.
- **Crece**: hasta 5 usuarios y 5.000 productos. Suma importar precios, informes en Excel, domicilios, encargos y órdenes de compra.
- **Pro**: hasta 15 usuarios y productos sin límite. Incluye todo, también el catálogo QR.
- Durante tu prueba gratuita tienes todo el plan Pro, sin importar cuál elijas.
- Lo que tu plan no incluye aparece en el menú con un candado y dice «Disponible en el plan…». Lo que ya registraste sigue ahí y lo puedes terminar.

**Mientras estás en la prueba, o si ya se terminó**, eliges con cuál quieres seguir:

1. Toca «Elegir este plan» en el que te sirva. Puede ser cualquiera de los tres.
2. Esa tarjeta queda marcada como «Plan elegido» y verás «Elegiste el plan… Te escribiremos para el pago y activarlo.» Te escribimos al correo de contacto de «Mi empresa»: revisa que sea el correcto.
3. Si cambias de idea, elige otro. Puedes hacerlo hasta que lo activemos.

Elegir un plan no te cobra nada ni acorta tu prueba: sigues con todo hasta el último día. Si la prueba ya terminó, solo puedes consultar hasta que lo activemos. Conviene elegir antes de que se acabe: en los últimos 5 días el recuadro de arriba cambia de color para avisarte.

**Cuando la prueba termina** puedes entrar y ver toda tu información, pero no vender ni hacer cambios. «Mi plan» dice «Tu prueba terminó. Elige un plan para volver a registrar ventas y cambios.» Elige uno y, cuando lo activemos, sigues donde ibas. No se borra nada.

**Con tu plan ya activo**, para cambiarte toca «Solicitar este plan». Verás «Solicitaste el plan…» y quedará activo cuando lo confirmemos. Mientras tanto sigues con el actual. Aquí no se paga nada.

## Catálogo QR

Menú «Catálogo QR». Con él tus clientes escanean un código con el celular y ven tus productos y precios, sin iniciar sesión. Está incluido en el plan Pro.

1. Toca «Publicar catálogo». Aparece un cartel con el nombre de tu negocio, el código y el enlace.
2. Toca «Imprimir cartel» y ponlo en el mostrador, o «Copiar enlace» para mandarlo por mensaje.
3. Tus clientes ven nombre, foto y precio de cada producto, y si está «Disponible» o «Agotado». Nunca ven costos, existencias ni proveedores.
4. Si quieres que dejen de verlo, toca «Dejar de publicar». Puedes volver a publicarlo cuando quieras con el mismo enlace.
5. Si el enlace cayó en manos equivocadas, toca «Cambiar enlace» y confirma. El enlace y el código de antes dejan de funcionar y tendrás que imprimir el cartel de nuevo.

Salen todos tus productos activos. Los que no tienen foto se ven con un ícono, y si un producto no tiene precio configurado, el cliente ve «Pregunta el precio». El logo de «Mi empresa» es opcional. Mientras SGIP corra solo en tu computador, el enlace únicamente abre en ese mismo computador; no lo abrirá el celular de un cliente hasta que SGIP esté publicado en internet. Con Emprende o Crece, el menú muestra el candado y «Disponible en el plan Pro». Si tu plan deja de incluirlo (por ejemplo, al terminar la prueba con un plan menor), el catálogo deja de verse («Este catálogo no está disponible»).

## Turnos de caja, encargos y domicilios

**Turnos de caja** muestra los cierres de todos los cajeros con lo que sobró o faltó.

![Turnos de caja](img/turnos-caja.png)

**Encargos** lista los productos vendidos sin existencia que el cliente espera ([CU-26](../casos-de-uso/CU-26-gestionar-encargos.md)): «Encargos pendientes» y «Encargos que ya llegaron». Márcalos entregados cuando salgan.

![Encargos](img/encargos.png)

**Devolver sin abrir turno.** El administrador puede registrar una devolución sin turno, pero nunca en efectivo: el efectivo sale del cajón. El campo «Efectivo» queda desactivado y dice «Para devolver efectivo, abre un turno de caja.»; se devuelve por las otras formas (por ejemplo, saldo a favor si la venta tenía cliente identificado). El vendedor, en cambio, no puede devolver nada sin turno. Los pasos están en el capítulo 3.

![Devolución del administrador sin turno](img/devolucion-sin-turno.png)

**Domicilios** se explica en el capítulo 3.

**Vender en la caja** es igual para ti que para el vendedor (capítulo 3). En «Resumen de la venta» ves **«Lo que lleva»**: la lista de lo que el cliente está comprando, que crece a medida que agregas productos. Si el cliente ya no quiere uno, pulsa «Quitar» a su lado y el total baja al instante.

## El celular

Todas las pantallas se adaptan al celular: el menú se abre con el botón «Menú» y las tablas pasan a tarjetas.

![Catálogo en el celular](img/movil-catalogo.png)
