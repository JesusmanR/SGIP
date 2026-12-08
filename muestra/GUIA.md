# Guía para presentar la muestra de SGIP

Esta guía es para quien va a presentar. No hace falta saber de programación.
Todo lo que sale aquí funciona en esta copia. Los productos nuevos los crea el
administrador desde el **Catálogo**; la caja solo vende.

La pantalla tiene el **diseño nuevo**: el menú de la izquierda va agrupado por
temas (Operación, Compras, Inventario y Configuración) y cada página tiene
arriba su título y sus botones principales. En el celular el menú se abre con
el botón de menú de la parte de arriba.

La muestra es una copia aparte del sistema: tiene su propia base de datos y no
toca ninguna otra información del computador.

---

## 1. Antes de empezar

En este computador ya están instalados: Java 25, Node 24, MySQL 9.7 y Git para
Windows. No hay que instalar nada más.

- **La primera vez** que se enciende hace falta internet y tarda **varios
  minutos** (descarga y prepara el programa). Pasado eso, las siguientes veces
  tarda menos de un minuto y ya no necesita internet.
- Conviene encenderla **un rato antes** de la presentación (por ejemplo, la
  noche anterior), para saber que arranca.

## 2. Encender la muestra

1. Abre la carpeta `muestra` y haz **doble clic en `arrancar-muestra.cmd`**.
2. Se abre una ventana negra con mensajes. **No la cierres.** Verás, en orden:
   - «Preparando la base de datos de la muestra…»
   - «Cargando la tienda de ejemplo…»
   - «Preparando el programa (la primera vez tarda varios minutos; espera, no cierres esta ventana)…»
   - «Iniciando el sistema…»
   - «Preparando los usuarios de la muestra…»
   - «Preparando la pantalla…» (solo la primera vez o después de una actualización)
   - «Iniciando la pantalla…»
3. Cuando diga **«Listo: abre http://127.0.0.1:…»** el navegador se abre solo
   con la pantalla de inicio de sesión. Si no se abre, copia esa dirección en
   el navegador.
4. Si lo enciendes dos veces, la segunda solo vuelve a abrir el navegador
   («La muestra ya está en marcha.»). No pasa nada.

## 3. Apagar la muestra

Haz **doble clic en `detener-muestra.cmd`**. Debe terminar con
**«Listo: todo apagado.»** Los datos se conservan para la próxima vez.

Para **empezar de cero** (por ejemplo, para borrar las ventas de un ensayo):
apaga la muestra y borra la carpeta `.muestra-datos`. La próxima vez que la
enciendas tardará varios minutos otra vez.

## 4. Si algo falla

Todos los mensajes de error empiezan con «No se pudo continuar:» y dicen qué
archivo mirar dentro de `.muestra-datos\registros\`. Los más comunes:

| Lo que dice la ventana | Qué hacer |
|---|---|
| «Falta Java…» / «Tu Java es demasiado viejo…» | Hay que instalar Java 25. Avisa a quien mantiene el equipo. |
| «Falta Node.js…» | Hay que instalar Node 24. |
| «Falta MySQL Server 9.7…» | Hay que instalar MySQL 9.7 (la muestra no usa tu base, solo el programa). |
| «Falta Git para Windows…» | Hay que instalar Git para Windows. |
| «La muestra ya se está iniciando, espera unos minutos.» | Alguien ya la está encendiendo. Espera y no abras otra. |
| «No se pudo iniciar: otra ejecución tiene el cerrojo; intenta de nuevo en un minuto.» | Espera un minuto y vuelve a hacer doble clic. |
| «No se pudo continuar: … Mira …\registros\….log» | Haz doble clic en `detener-muestra.cmd` y vuelve a encender. Si se repite, manda ese archivo `.log` a quien mantiene esto. |
| «No se pudo continuar: no se pudo preparar la pantalla (… hace falta internet) …» | Pasa la primera vez o después de una actualización. Conecta el equipo a internet y vuelve a encender. |
| «No se pudo continuar: la pantalla no compila …» | Apaga la muestra, borra la carpeta `web/node_modules` y vuelve a encender (con internet). |
| «Algo sigue escuchando; vuelve a ejecutar detener-muestra.cmd.» | Haz doble clic otra vez en `detener-muestra.cmd`. |
| La página no carga o dice que no hay conexión | Mira que la ventana negra siga abierta y que haya dicho «Listo». Si no, apaga y vuelve a encender. |

Regla de oro: **ante la duda, apagar y volver a encender**. Es seguro y no
pierde datos.

## 5. Usuarios y claves

Son claves de prueba, solo para esta muestra y solo en este computador.

| Quién | Correo | Clave | Qué ve |
|---|---|---|---|
| Administrador | admin@muestra.com | Admin-Muestra-26 | Todo lo de la tienda |
| Vendedor | vendedor@muestra.com | Vende-Muestra-26 | La caja, domicilios, devoluciones, cotizaciones, el catálogo, los clientes y los datos de la empresa |
| Plataforma | plataforma@muestra.com | Plata-Muestra-26 | Solo la administración de empresas (no se usa en el guion) |

**PIN del administrador: 4829.** Lo pide la caja cuando un vendedor intenta
algo que necesita permiso (un descuento, por ejemplo, o vender algo agotado como encargo). Si el administrador
mismo hace una devolución, **no necesita el PIN**: se autoriza a sí mismo. El
guion de abajo está armado para que **no haga falta**.

La tienda de ejemplo vende equipos de cómputo y celulares. Los precios están
en pesos, y son cifras de millones.

---

## 6. Guion de la presentación (5 a 7 minutos)

Antes de empezar: la muestra encendida y el navegador en la pantalla de
inicio de sesión. Tener la ventana a pantalla completa.

### Parte A. La mirada del administrador (unos 3 minutos)

1. **Entrar.** Escribe `admin@muestra.com` y `Admin-Muestra-26`; pulsa el botón
   para entrar.
   *Decir:* «Cada persona entra con su usuario y ve solo lo que le
   corresponde. Esto es lo que ve el dueño de la tienda.»
2. **Panel.** Llegas al **Panel**. Señala «Existencia crítica» y «Última carga
   de precios».
   *Decir:* «De un vistazo el dueño ve qué productos se están acabando y cuándo
   se actualizaron los precios por última vez.»
3. **Catálogo.** Menú de la izquierda, **Catálogo**. Escribe algo en el
   buscador (por ejemplo «celular») y abre un producto.
   *Decir:* «Todo el inventario en un solo lugar: productos, precios y
   existencias. Se puede buscar y filtrar.»
4. **Precios.** Menú, **Reglas de ganancia**.
   *Decir:* «Aquí el dueño decide cuánto quiere ganar. El sistema calcula
   solo el precio de venta a partir del costo; no se hace producto por
   producto a mano.»
5. **Impuestos.** Menú, **Impuestos**.
   *Decir:* «El IVA también está configurado: qué productos pagan, cuáles no.
   Al vender, el sistema ya lo calcula bien.»
6. **Compras.** Menú, **Órdenes de compra**.
   *Decir:* «Cuando se compra mercancía a un proveedor se registra una orden;
   al recibirla, el inventario sube solo.»
7. **Inventario.** Menú, **Inventario**.
   *Decir:* «Cada entrada y cada salida queda anotada: se puede ver la
   historia de un producto, quién movió qué y cuándo.»
8. **Salir.** Abajo del menú, en el perfil, pulsa **Salir**.

### Parte B. La mirada del vendedor (unos 3 a 4 minutos)

1. **Entrar.** Escribe `vendedor@muestra.com` y `Vende-Muestra-26`.
   *Decir:* «El vendedor entra y va directo a la caja. No ve compras, inventario ni
   precios.» (Muestra que el menú es corto.)
2. **Abrir turno.** La caja pide abrir el turno. Escribe `0` en «Base de
   efectivo» y pulsa **Abrir turno**.
   *Decir:* «Antes de vender se cuenta el efectivo del cajón. Así, al final del
   día se sabe cuánto debería haber.»
3. **Vender con la búsqueda.** En «Buscar producto o escanear código» escribe
   `celular` y pulsa **Buscar**: aparecen directamente los productos que
   coinciden. Elige **Celular económico**.
   *Decir:* «Se busca por nombre o por código. Con un lector de código de
   barras se escanea: el código llega solo y, al pulsar Enter, el producto
   entra directo al carrito. La caja también puede usar la cámara.»
   Si hay un lector disponible, escanea un producto (o escribe `CEL-001` y
   pulsa Enter, que hace lo mismo); si no, sigue con la búsqueda. El producto
   aparece en el carrito; puedes cambiar la cantidad.
4. **Agregar un cliente.** En la tarjeta «Cliente» pulsa **Identificar
   cliente**. Deja «Cédula de ciudadanía», escribe un número cualquiera
   (por ejemplo `1098765432`) y pulsa **Buscar cliente**. Como es nuevo,
   llena nombre y correo (inventados), **marca la casilla «El cliente autoriza
   el tratamiento de sus datos»** (sin ella no deja guardar) y pulsa **Guardar
   cliente**.
   *Decir:* «Si el cliente ya existe se encuentra con su documento; si no, se
   crea en el momento. También se puede vender como Consumidor final.»
5. **Cobro mixto.** En «Resumen de la venta» mira el **Total a cobrar**.
   - Medio de pago **Efectivo**, monto `500000`, recibido `500000`;
     pulsa **Agregar pago**.
   - Medio de pago **Tarjeta**, monto: lo que falta por pagar, número de
     aprobación `123456`; pulsa **Agregar pago**.
   *Decir:* «El cliente puede pagar una parte en efectivo y otra con tarjeta.
   El sistema avisa cuánto falta y calcula el cambio.»
6. **Cobrar.** Cuando «Falta por pagar» esté en cero, pulsa **Cobrar**.
   Aparece «Venta registrada» con el recibo.
   *Decir:* «La venta queda guardada y el inventario baja automáticamente.»
7. **Imprimir el recibo.** Pulsa **Imprimir** (se abre el cuadro de impresión
   del navegador; puedes elegir «Guardar como PDF» para no gastar papel).
   *Decir:* «El recibo sale al instante, con los datos de la empresa y el
   detalle de la venta.»
8. **Nueva venta.** Pulsa **Nueva venta** para dejar la caja lista.

### Cerrar turno

(Puede hacerse al final de la parte B, o saltarse si falta tiempo.)

1. En la caja, arriba a la derecha, pulsa **Cerrar turno**.
2. Se abre el resumen del turno: base, efectivo esperado y lo cobrado por cada
   medio de pago. Baja a la tarjeta **Cuenta el efectivo** («Contar el
   efectivo»).
3. En **Efectivo contado** escribe la cifra que la pantalla dice que se espera
   (el «Efectivo esperado» del resumen). Debe aparecer «El efectivo cuadra».
4. Pulsa **Cerrar turno**.
5. Mira el resumen final: el efectivo esperado, el contado, la diferencia y lo
   cobrado **por cada medio de pago** (efectivo y tarjeta).
   *Decir:* «Al final del día el vendedor cuenta el cajón y el sistema le dice
   si cuadra, y cuánto entró por cada medio de pago.»

*Opcional:* si el efectivo contado no coincide con el esperado, la pantalla
muestra cuánto sobra o falta y **exige escribir una observación** (hasta 200
caracteres) antes de poder cerrar.

Para seguir vendiendo después, vuelve a la caja y abre un turno nuevo.

### Si sobra tiempo: otra vez el administrador (opcional)

Cierra la sesión del vendedor (**Salir**) y entra como administrador
(`admin@muestra.com`).

1. **Turnos de caja.** Menú, **Turnos de caja**. Aparece el turno que acabas de
   cerrar con su diferencia.
   *Decir:* «El dueño ve los cierres de todos los cajeros, con sus diferencias.»
2. **Devolución de la venta que acabas de hacer.** Anota el consecutivo de la
   venta (sale en el recibo, algo como `V-00000001`).
   - **Primero abre un turno del administrador:** menú **Caja**, escribe una
     base (por ejemplo `1100000`) y pulsa **Abrir turno**. Sin turno abierto,
     la devolución muestra «Abre un turno de caja antes de registrar esta
     operación».
   - Menú, **Devoluciones**.
   - Escribe el consecutivo en «Consecutivo de la venta» y pulsa **Buscar venta**.
   - En «Productos a devolver» escribe `1` en «A devolver» (o pulsa **Anular
     toda la venta**).
   - En «Motivo de la devolución» escribe, por ejemplo, «El cliente se arrepintió».
   - En «Devolución del dinero» escribe todo el valor en **Efectivo** (lo más
     sencillo). Si devuelves por tarjeta, la pantalla pide además el «N.º de
     aprobación». Debe aparecer «Todo repartido».
   - Pulsa **Confirmar devolución**.
   - **No pide PIN:** el administrador se autoriza a sí mismo. Si lo hiciera un
     vendedor, la pantalla pediría el PIN de un administrador (4829).
   *Decir:* «La devolución devuelve el dinero y el producto al inventario, y
   queda anotada.»

### Lo nuevo después de la muestra del 21 (opcional)

Como administrador (`admin@muestra.com`):

1. **Devolver sin abrir turno.** Menú **Devoluciones**, sin abrir caja. Se puede
   devolver por tarjeta, transferencia o saldo a favor. El campo **Efectivo**
   queda desactivado y dice «Para devolver efectivo, abre un turno de caja.»,
   porque el efectivo sale del cajón.
2. **Clientes.** Menú **Clientes**: lista con buscador; **editar** cambia
   teléfono, correo y dirección.
3. **Mi empresa.** Menú **Mi empresa**: nombre comercial, dirección, ciudad,
   teléfono y correo se editan y salen en los recibos nuevos. El NIT y la razón
   social solo los cambia la plataforma (`plataforma@muestra.com`, menú
   **Empresas**, ficha de la empresa, sección «Identidad», con un motivo).
4. **Plantilla de precios.** Menú **Importar precios**, elige un proveedor y
   pulsa **Descargar plantilla con mis productos**. Abre el Excel, cambia
   algunos costos, guárdalo y súbelo: la revisión muestra el cambio antes de
   aplicarlo. Si una fila es de otro proveedor, sale como «De otro proveedor»
   y el resto se aplica igual.
5. **Productos sin proveedor.** Si los hay, en el menú **Catálogo** llevan la
   marca «Sin proveedor» y el filtro **Proveedor** los separa; con **editar**
   se les asigna el proveedor correcto. En la tienda de ejemplo puede que no
   haya ninguno.

### Lo nuevo de diciembre (opcional)

1. **Cotizaciones** (vendedor o administrador). Menú **Cotizaciones**, botón
   **Nueva cotización**. Elige el cliente (o déjalo como Consumidor final),
   busca uno o dos productos y pulsa **Guardar cotización**. Se abre la
   cotización con su número (algo como `COT-00000001`), la fecha en que vence y
   el botón **Descargar PDF** para mandársela al cliente.
   *Decir:* «Los precios quedan congelados unos días: el cliente recibe el PDF
   y, si vuelve, se le cobra exactamente lo cotizado.»
2. **Cobrar la cotización en la caja.** Con el turno abierto y el carrito
   vacío, en la caja pulsa **Cargar cotización**, escribe el número (basta con las cifras, por
   ejemplo `1`) y pulsa **Cargar**.
   Los productos aparecen en el carrito con los precios cotizados; se cobra
   como cualquier venta. **Quitar cotización** la suelta sin cobrarla. Una
   cotización ya cobrada no se puede usar otra vez.
3. **Descuento de toda la compra.** Debajo del carrito está «Descuento de toda
   la compra», con la nota **«Se descuenta antes del IVA.»**: el descuento se
   resta antes de calcular el IVA, por eso el total baja un poco más que la
   cifra del descuento. Como vendedor pide el PIN (4829).
4. **Informes** (administrador). Menú **Informes**, con cuatro pestañas:
   **Inventario valorizado** (lo que hay en bodega y cuánto vale), **Sin
   movimiento** (productos que no se venden en unas fechas), **Ventas netas**
   (lo vendido menos lo devuelto entre dos fechas, por producto o por vendedor) y **Pendientes de
   reposición** (lo vendido sin existencia que falta traer). Cada uno se
   descarga con **Descargar en Excel**.
   *Decir:* «El dueño ve en un minuto qué tiene, qué no se mueve y qué vende,
   y se lo lleva a Excel.»

### Cierre de la presentación

*Decir:* «Es un sistema para varias empresas, con cada persona viendo solo lo
suyo: el dueño controla precios, impuestos, compras, inventario e informes, y
el vendedor cotiza y atiende en el mostrador con una caja rápida.»

---

## 7. Cosas que NO hay que hacer en vivo

- **No vender «Servidor de torre» (agotado):** tiene existencia 0, la caja lo
  trata como encargo y pide el PIN del administrador.
- **La caja no crea productos:** si un código no existe, usa «Buscar por
  nombre». Los productos nuevos se crean en el **Catálogo** (administrador).
- **Descuentos como vendedor:** piden el PIN (4829). Se pueden enseñar, pero
  conviene ensayarlo antes. Recuerda que se restan antes del IVA.
- **No uses «¿Olvidaste tu contraseña?»:** la muestra no envía correos, así
  que el enlace para cambiar la clave nunca llega. Las claves están en la
  sección 5.
- **No cargar una cotización con productos en el carrito:** la caja pide
  vaciarlo primero («Vacía el carrito para cargar una cotización.»).
- Después de ensayar, **borra los datos** (sección 3) para presentar con la
  tienda limpia.
