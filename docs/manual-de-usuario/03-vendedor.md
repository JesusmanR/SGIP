# Capítulo 3. Vendedor

El vendedor atiende en el mostrador. Su menú es corto: **Caja**, **Domicilios**, **Devoluciones**, **Cotizaciones**, **Catálogo**, **Clientes** y **Mi empresa** (solo lectura). No ve compras, inventario ni costos.

Este capítulo también le sirve al administrador, que puede vender, devolver y cotizar igual.

Para entrar y salir, mira el capítulo 2 ([CU-01](../casos-de-uso/CU-01-iniciar-sesion.md)). El vendedor llega directo a la **Caja**.

**Un navegador, una sesión.** Si dos personas usan el mismo navegador a la vez, la última que entra se queda con la sesión y la otra pestaña vuelve a pedir el ingreso. Para atender con dos usuarios al mismo tiempo, usa dos navegadores distintos o una ventana privada. Al terminar el turno, pulsa **Salir**: cerrar solo la pestaña no cierra la sesión.

## Abrir el turno

Caso de uso [CU-21](../casos-de-uso/CU-21-abrir-turno-de-caja.md). Antes de vender se cuenta el efectivo del cajón. Así, al final del día se sabe cuánto debería haber.

1. Entra a **Caja**.
2. En «Base de efectivo» escribe lo que hay en el cajón (si no hay nada, escribe 0).
3. Pulsa «Abrir turno».

![Abrir turno](img/caja-abrir-turno.png)

Sin un turno abierto no se puede vender.

## Vender

Casos de uso [CU-08](../casos-de-uso/CU-08-consultar-producto-por-codigo.md) y [CU-15](../casos-de-uso/CU-15-registrar-venta.md). La caja tiene dos tarjetas y un resumen: **01 Productos**, **02 Cliente** y **Resumen de la venta**.

![Caja lista para vender](img/caja-vacia.png)

### Agregar productos

1. En «Buscar producto o escanear código» escribe un código y pulsa Enter, o escanea con el lector de código de barras o con la cámara (la cámara lee también códigos QR). El producto entra directo al carrito.
2. Si escribes un nombre (por ejemplo «celular») y pulsas «Buscar», aparecen los productos que coinciden. Pulsa «Agregar» en el que quieras.
3. Cambia la cantidad si hace falta. «Quitar» saca la línea.

### Ver lo que lleva el cliente y quitar un producto

A la derecha, en «Resumen de la venta», arriba del total, está **«Lo que lleva»**. Es como la tirilla de una caja registradora: cada producto aparece ahí en cuanto lo agregas, con su nombre, cuántas unidades lleva, el precio de cada una y lo que suma esa línea. El número entre paréntesis dice cuántos productos distintos hay. El último que agregaste se marca un momento con un color suave.

Si el cliente cambia de opinión, pulsa **«Quitar»** al lado del producto: sale de la venta y el total baja de inmediato. No tienes que bajar hasta la tabla del carrito. Si ya habías agregado un pago, se borra, porque el total cambió; agrégalo otra vez.

- Si todavía no has agregado nada, dice «Aún no hay productos.».
- Si la lista es larga, se mueve por dentro (con la rueda del ratón o el dedo); el total y «Cobrar» se quedan en su sitio.
- Los precios de cada unidad se ven sin impuestos; lo que suma cada línea ya los incluye.
- Mientras la venta se está cobrando, o si quedó la duda de si se registró, «Quitar» no funciona: primero termina o abandona ese cobro.
- Para cambiar la cantidad o poner un descuento a un producto, usa la tabla del carrito, en «Productos».

![Resultados de la búsqueda](img/caja-busqueda.png)

La caja no crea productos. Si un código no existe, busca por nombre; los productos nuevos los crea el administrador en el Catálogo.

### Elegir el cliente

Caso de uso [CU-24](../casos-de-uso/CU-24-gestionar-clientes.md). Por defecto la venta es a «Consumidor final». Para identificar a un cliente:

1. Pulsa «Identificar cliente».
2. Elige el tipo de documento y escribe la «Identificación».
3. Pulsa «Buscar cliente».
4. Si existe, pulsa «Usar este cliente» (o «Corregir datos»).
5. Si no existe, llena nombre completo y correo, marca **«El cliente autoriza el tratamiento de sus datos»** (sin esa casilla no se puede guardar) y pulsa «Guardar cliente».

![Identificar cliente](img/caja-identificar-cliente.png)

![Cliente nuevo](img/caja-cliente-nuevo.png)

### El carrito

![Carrito con cliente](img/caja-carrito.png)

### Descuento antes de los impuestos

Debajo del carrito está **«Descuento de toda la compra»**, con la nota «Se descuenta antes de los impuestos.» Eliges si el descuento es en `%` o en `$` y escribes el valor. El descuento se resta antes de calcular el impuesto (el IVA o el impuesto al consumo), por eso el total baja un poco más que la cifra del descuento. También hay un descuento por cada producto.

Como vendedor, un descuento necesita el PIN de un administrador (ver más abajo). Un administrador no lo necesita.

![Descuento de toda la compra](img/caja-descuento.png)

### Cobrar

En «Resumen de la venta» están el Subtotal, el IVA, el Descuento y el **Total a cobrar**. Si en tu negocio hay productos con impuesto al consumo, aparece también una fila «Impuesto al consumo», aparte del IVA. El **Total a cobrar** ya los trae sumados: no tienes que calcular nada.

1. Elige el **Medio de pago**: Efectivo, Transferencia o Tarjeta.
2. Escribe el **Monto**.
3. En efectivo escribe también lo **Recibido** (el sistema calcula el cambio). En tarjeta, el **N.º de aprobación** del datáfono. En transferencia, la **Referencia** del comprobante.
4. Pulsa «Agregar pago».
5. Si el cliente paga con dos medios, repite los pasos con lo que falta: es el cobro mixto.
6. Cuando «Falta por pagar» sea $ 0, pulsa **Cobrar**.

![Cobro mixto](img/caja-cobro-mixto.png)

### Autorizar con el PIN

Caso de uso [CU-36](../casos-de-uso/CU-36-autorizar-con-pin.md). Si algo necesita permiso (un descuento, vender algo agotado, una devolución), aparece **Autorización del administrador**: elige al administrador, escribe su PIN de 4 a 6 números y pulsa «Autorizar y cobrar». El PIN se usa una sola vez.

![Autorización con PIN](img/caja-pin.png)

### El recibo

Al cobrar aparece «Venta registrada» con el recibo, con el consecutivo (V-00000001), los datos de la empresa, el detalle y los pagos. Junto a cada producto el recibo dice «IVA» o «INC» según el impuesto que lleva. Si la venta tuvo impuesto al consumo, al final hay una fila «Impuesto al consumo»; si solo tuvo ese impuesto, no sale la fila «IVA».

- **Imprimir:** abre el cuadro de impresión del navegador; elige «Guardar como PDF» para no gastar papel.
- **Descargar PDF:** baja el recibo.
- **Nueva venta:** deja la caja lista para la siguiente.

El recibo dice «Este recibo no es una factura electrónica.»

![Recibo](img/caja-recibo.png)

![Recibo de una venta con descuento](img/caja-recibo-descuento.png)

## Cotizaciones

Casos de uso [CU-13](../casos-de-uso/CU-13-generar-cotizacion.md) y [CU-14](../casos-de-uso/CU-14-cobrar-una-cotizacion-en-la-caja.md). Una cotización congela los precios por unos días: si el cliente vuelve, se le cobra exactamente lo cotizado.

![Lista de cotizaciones](img/cotizaciones.png)

### Crear una cotización

1. Menú «Cotizaciones», botón «Nueva cotización».
2. Elige el cliente («Identificar cliente») o deja «Consumidor final».
3. Busca y agrega los productos.
4. Si quieres, escribe observaciones (hasta 400 caracteres).
5. Pulsa «Guardar cotización».

![Nueva cotización](img/cotizacion-nueva-llena.png)

Se abre la cotización con su número (por ejemplo `COT-00000001`), la fecha en que vence y el botón «Descargar PDF» para mandársela al cliente. «Anular cotización» pide un motivo; la anula el administrador o quien la creó.

![Detalle de la cotización](img/cotizacion-detalle.png)

### Cargarla en la caja

1. Con el turno abierto y el carrito vacío, en la caja pulsa «Cargar cotización».
2. Escribe el número (basta con las cifras, por ejemplo `1`) y pulsa «Cargar».
3. Los productos aparecen con los precios cotizados. Cobra como cualquier venta.
4. «Quitar cotización» la suelta sin cobrarla.

![Cargar cotización](img/caja-cargar-cotizacion.png)

![Cotización cargada en la caja](img/caja-cotizacion-cargada.png)

Una cotización ya cobrada no se puede usar otra vez. Si el carrito tiene productos, la caja pide vaciarlo primero.

## Cerrar el turno

Caso de uso [CU-22](../casos-de-uso/CU-22-cerrar-turno-de-caja.md).

1. En la caja, arriba a la derecha, pulsa «Cerrar turno».
2. Mira el resumen: base, efectivo esperado y lo cobrado por cada medio de pago.
3. En «Efectivo contado» escribe lo que hay en el cajón, con la base incluida.
4. Si cuadra, verás «El efectivo cuadra». Pulsa «Cerrar turno».
5. Si no cuadra, la pantalla muestra cuánto sobra o falta y **exige una observación** (hasta 200 caracteres) antes de cerrar.
6. Queda el resumen final con el efectivo esperado, el contado, la diferencia y lo cobrado por medio de pago.

![Resumen del turno](img/cierre-turno-resumen.png)

![Con diferencia](img/cierre-turno-diferencia.png)

![El efectivo cuadra](img/cierre-turno-cuadra.png)

![Turno cerrado](img/cierre-turno-final.png)

«Mis cierres» (en la caja) muestra tus turnos anteriores.

## Devoluciones

Caso de uso [CU-23](../casos-de-uso/CU-23-registrar-devolucion.md).

1. Menú «Devoluciones».
2. Escribe el «Consecutivo de la venta» (el del recibo, como `V-00000001`) y pulsa «Buscar venta».
3. En «Productos a devolver» escribe cuántas unidades en «A devolver», o pulsa «Anular toda la venta».
4. Escribe el «Motivo de la devolución».
5. En «Devolución del dinero» reparte lo que se devuelve hasta ver «Todo repartido».
6. Pulsa «Confirmar devolución».

![Buscar la venta](img/devolucion-venta.png)

- **El vendedor necesita un turno abierto** para devolver cualquier cosa: sin turno la pantalla dice «Abre un turno de caja antes de registrar esta operación.», aunque un administrador le dé el PIN. Solo el administrador puede devolver sin turno, y nunca en efectivo (ver el capítulo 2).
- El **efectivo sale del cajón**: devolver efectivo siempre exige un turno abierto.
- El **saldo a favor** necesita un cliente identificado.
- Un vendedor necesita el PIN de un administrador; el administrador se autoriza a sí mismo.
- Mientras diga «Falta repartir $ …» no deja confirmar.

## Domicilios

Caso de uso [CU-25](../casos-de-uso/CU-25-gestionar-domicilios.md). Sirve para pedidos que salen de la tienda y se cobran al entregar.

1. En la caja elige el cliente y marca «Domicilio». Si el cliente no quiere factura, deja «Consumidor final» (o cámbialo a «Consumidor final»: lo que ya escribiste del domicilio se conserva): el pedido se entrega a nombre de quien recibe. En el resumen, junto a «Cobrar», siempre ves a quién le vendes («Cliente: …»); «Cambiar» te lleva al bloque del cliente.
2. Escribe teléfono, dirección, ciudad y «¿Quién recibe?».
3. Pulsa «Registrar para cobrar en la entrega». La mercancía sale de la tienda al registrarlo y no lleva pagos.
4. En el menú «Domicilios» verás «Domicilios por despachar» y «Domicilios por cobrar». Al entregar se registra el cobro.

![Domicilios](img/domicilios.png)

## Catálogo

Caso de uso [CU-07](../casos-de-uso/CU-07-consultar-catalogo.md). El vendedor consulta productos, categorías, precios de contado y de crédito, existencias y estado. No ve el costo, la ganancia, el proveedor ni las acciones de editar: eso es del administrador. La lista va por páginas de 25 productos; abajo se ve el total y, cuando hay más de una página, los botones «Anterior» y «Siguiente».

![Catálogo en el celular](img/movil-catalogo.png)

## Clientes

En el menú «Clientes» hay una lista con buscador. «Editar» cambia teléfono, correo y dirección.

![Clientes](img/clientes.png)

![Editar un cliente](img/clientes-editar.png)

## En el celular

La caja funciona en el celular: el menú se abre con «Menú», y la caja, la lista de clientes y las cotizaciones se apilan en una sola columna.

En el celular «Resumen de la venta», con «Lo que lleva», queda debajo de los productos.

![Caja en el celular](img/movil-caja-venta.png)

![Cotizaciones en el celular](img/movil-cotizaciones.png)
