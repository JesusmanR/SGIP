# Guion del video explicativo

Video de unos 9:07 minutos de narración (las grabaciones lo alargan unos segundos) para el instructor del SENA: cómo funciona SGIP (parte 1) y cómo está hecho
su código (parte 2), con voz (Microsoft Gonzalo, es-CO) y subtítulos en español.

Este archivo se genera con `node herramientas/guion.mjs` a partir de [`herramientas/escenas.json`](herramientas/escenas.json),
que es la fuente única: de ella salen también la voz, las láminas, los subtítulos y el armado. Para cambiar el video
se cambia `escenas.json` y se regenera (ver [README](README.md)).

- La **narración** es también el subtítulo.
- Cuando la voz no pronuncia bien una palabra (SGIP, siglas, nombres en inglés, cifras), lee otra versión: las de
  palabras sueltas están en `pronunciacion` dentro de `escenas.json`; las de frases enteras, en el campo `voz`
  de la frase.
- Las claves y el PIN no se leen ni se muestran: en pantalla las claves salen como puntos.

## Parte 1 · Cómo funciona

### 1. Portada (0:17)

- **Qué se ve:** Lámina de portada (fondo oscuro de la pantalla de acceso, sello de SGIP).
- **Texto en pantalla:** SGIP · Sistema de Gestión de Inventario de Productos · Video explicativo · Proyecto final, Tecnología en Análisis y Desarrollo de Software · SENA, Centro Industrial de Mantenimiento Integral, ficha 3234206
- **Narración:**
  - Este es SGIP, el Sistema de Gestión de Inventario de Productos.
  - Es el proyecto final del programa Tecnología en Análisis y Desarrollo de Software del SENA.
  - En la primera parte verá cómo funciona; en la segunda, cómo está construido el código.

- **Lo que lee la voz, cuando cambia:** «Es el proyecto final del programa Tecnología en Análisis y Desarrollo de Software del Sena.»

### 2. Qué es SGIP (0:22)

- **Qué se ve:** Lámina con una lista de puntos.
- **Texto en pantalla:** **Qué es SGIP** — Una plataforma para pequeños comercios · Cada empresa: su catálogo, sus clientes, sus precios y sus usuarios · Ninguna empresa ve los datos de otra · Caja, cotizaciones, devoluciones, inventario e informes
- **Narración:**
  - SGIP es una plataforma para pequeños comercios, como tiendas de barrio y minimercados.
  - Cada empresa tiene su propio catálogo, sus clientes, sus precios y sus usuarios, y ninguna ve los datos de otra.
  - Con él se vende en la caja, se cotiza, se devuelve, se controla el inventario y se sacan informes.

### 3. Cómo se enciende (0:25)

- **Qué se ve:** Lámina con la carpeta descomprimida (a la izquierda) y la salida real de la ventana de `INICIAR-SGIP.cmd` (a la derecha).
- **Texto en pantalla:** **Cómo se enciende** — La carpeta descomprimida · La ventana de INICIAR-SGIP
- **Narración:**
  - El sistema se entrega en un archivo comprimido. Al descomprimirlo aparece esta carpeta.
  - Para encenderlo basta con un doble clic en INICIAR-SGIP.
  - La ventana revisa que el equipo tenga lo necesario, enciende los tres programas y al final dice: Listo.
  - No necesita internet ni compilar nada. Para apagarlo está DETENER-SGIP.

### 4. Los tres programas (0:31)

- **Qué se ve:** Lámina con el diagrama PlantUML a la izquierda y sus notas a la derecha. Imagen: `docs/diagramas/png/07_despliegue.png`.
- **Texto en pantalla:** **Los tres programas** — Base de datos: MySQL · 127.0.0.1:3307 · carpeta de datos propia · Back: Java 25 + Spring Boot 4 · puerto 8080 · Front: Node · puerto 5173 · entrega la pantalla y reenvía /api al back · Navegador: Chrome: una sola dirección — _Diagrama 07 · despliegue del paquete de entrega_
- **Narración:**
  - Son tres programas. La base de datos MySQL usa su propia carpeta de datos y el puerto 3307, para no tocar otras bases del equipo.
  - El back: la aplicación en Java con Spring Boot, que atiende en el puerto 8080.
  - Y el front: un pequeño servidor de Node en el puerto 5173, que entrega la pantalla al navegador y le pasa al back cada petición de la API.
  - Así, desde Chrome se entra a una sola dirección.

- **Lo que lee la voz, cuando cambia:** «Son tres programas. La base de datos mai ese cu ele usa su propia carpeta de datos y el puerto tres mil trescientos siete, para no tocar otras bases del equipo.» «El bak: la aplicación en Yava con Espring But, que atiende en el puerto ocho mil ochenta.» «Y el front: un pequeño servidor de Noud en el puerto cinco mil ciento setenta y tres, que entrega la pantalla al navegador y le pasa al bak cada petición de la a pe i.»

### 5. Ingreso y roles (0:38)

- **Qué se ve:** Fase B: grabación en vivo «ingreso» (Playwright, Chromium) que reemplaza las capturas. Capturas de respaldo (Fase A), en orden: `acceso.png`, `plataforma-empresas.png`, `panel.png`, `caja-abrir-turno.png`.
- **Texto en pantalla:** La propia pantalla de SGIP.
- **Narración:**
  - Se entra con correo y contraseña. La contraseña siempre se ve como puntos.
  - Hay tres roles, y cada uno ve un menú distinto.
  - La plataforma da de alta las empresas, las activa o las desactiva y fija los datos tributarios, sin entrar en sus ventas.
  - El administrador de la tienda maneja todo lo de su empresa: catálogo, compras, inventario, usuarios, informes y configuración.
  - El vendedor, o cajero, tiene un menú corto: abre su turno de caja, vende, cotiza y atiende devoluciones. No ve costos ni compras.

### 6. Catálogo (0:23)

- **Qué se ve:** Fase B: grabación en vivo «catalogo» (Playwright, Chromium) que reemplaza las capturas. Capturas de respaldo (Fase A), en orden: `catalogo.png`, `catalogo-galeria.png`, `catalogo-nuevo-producto.png`.
- **Texto en pantalla:** La propia pantalla de SGIP.
- **Narración:**
  - El catálogo muestra cada producto con su imagen, su precio de venta y su existencia, con filtros por categoría, proveedor y existencia.
  - Cada producto puede tener hasta cinco imágenes; una es la principal.
  - Al crear un producto, el administrador escribe el costo y el porcentaje de ganancia o el precio de venta, y el otro valor se calcula solo.

### 7. Importar una lista de precios (0:17)

- **Qué se ve:** Capturas de respaldo (Fase A), en orden: `importar-precios-vista-previa.png`.
- **Texto en pantalla:** La propia pantalla de SGIP.
- **Narración:**
  - Los costos también se actualizan en bloque, subiendo la lista de precios del proveedor en Excel o CSV.
  - Antes de cambiar nada, el sistema muestra una vista previa fila por fila, con el costo actual, el nuevo y la variación. Solo al aplicarla cambia el catálogo.

### 8. Caja: una venta (0:32)

- **Qué se ve:** Fase B: grabación en vivo «caja» (Playwright, Chromium) que reemplaza las capturas. Capturas de respaldo (Fase A), en orden: `caja-carrito.png`, `caja-descuento.png`, `caja-cobro-mixto.png`, `caja-pin.png`.
- **Texto en pantalla:** La propia pantalla de SGIP.
- **Narración:**
  - La caja es el corazón del sistema. Con el turno abierto, el vendedor busca o escanea los productos y los agrega al carrito.
  - Aquí se aplica un descuento de 50.000 pesos a toda la compra. El descuento se resta antes del IVA.
  - El medio de pago puede ser efectivo, transferencia o tarjeta, y un mismo cobro se puede repartir entre varios medios.
  - Al cobrar, como quien vende es un vendedor, el descuento necesita la autorización de un administrador con su PIN, que se usa una sola vez.

- **Lo que lee la voz, cuando cambia:** «Aquí se aplica un descuento de cincuenta mil pesos a toda la compra. El descuento se resta antes del iva.»

### 9. El recibo (0:31)

- **Qué se ve:** Fase B: grabación en vivo «caja» (Playwright, Chromium) que reemplaza las capturas. Capturas de respaldo (Fase A), en orden: `caja-recibo-descuento.png`.
- **Texto en pantalla:** La propia pantalla de SGIP.
- **Narración:**
  - Ya autorizada, la venta queda registrada con su consecutivo y aparece el recibo.
  - El monitor vale $1.200.000; menos el descuento quedan $1.150.000, y el IVA del 19 % sobre esa base da $218.500. Total: $1.368.500.
  - El cliente entregó $1.400.000 y el sistema calcula el cambio: $31.500. El recibo se imprime o se descarga en PDF.

- **Lo que lee la voz, cuando cambia:** «El monitor vale un millón doscientos mil pesos; menos el descuento quedan un millón ciento cincuenta mil, y el iva del diecinueve por ciento sobre esa base da doscientos dieciocho mil quinientos. Total: un millón trescientos sesenta y ocho mil quinientos pesos.» «El cliente entregó un millón cuatrocientos mil pesos y el sistema calcula el cambio: treinta y un mil quinientos. El recibo se imprime o se descarga en pe de efe.»

### 10. Cotización y su paso a la caja (0:23)

- **Qué se ve:** Fase B: grabación en vivo «cotizacion» (Playwright, Chromium) que reemplaza las capturas. Capturas de respaldo (Fase A), en orden: `cotizacion-detalle.png`, `caja-cotizacion-cargada.png`.
- **Texto en pantalla:** La propia pantalla de SGIP.
- **Narración:**
  - Una cotización congela los precios por unos días. Tiene su número, su fecha de vencimiento y se descarga en PDF para enviarla al cliente.
  - Cuando el cliente vuelve, en la caja se carga la cotización por su número y los productos llegan con los precios cotizados.
  - Se cobra como cualquier venta, y una cotización cobrada ya no se puede usar otra vez.

### 11. Una devolución (0:16)

- **Qué se ve:** Fase B: grabación en vivo «devolucion» (Playwright, Chromium) que reemplaza las capturas. Capturas de respaldo (Fase A), en orden: `devolucion-venta.png`.
- **Texto en pantalla:** La propia pantalla de SGIP.
- **Narración:**
  - Para una devolución se busca la venta por el consecutivo del recibo, se indica cuántas unidades vuelven y el motivo.
  - El dinero se reparte entre las formas de devolverlo, por ejemplo efectivo o saldo a favor del cliente, y las unidades vuelven al inventario.

### 12. Informes (0:13)

- **Qué se ve:** Fase B: grabación en vivo «informes» (Playwright, Chromium) que reemplaza las capturas. Capturas de respaldo (Fase A), en orden: `informes-inventario.png`, `informes-ventas-netas.png`.
- **Texto en pantalla:** La propia pantalla de SGIP.
- **Narración:**
  - Los informes muestran el inventario valorizado, los productos sin movimiento, las ventas netas y lo que falta por reponer.
  - Cada informe se filtra en pantalla y se descarga completo en Excel.

### 13. Mi empresa (0:14)

- **Qué se ve:** Fase B: grabación en vivo «mi-empresa» (Playwright, Chromium) que reemplaza las capturas. Capturas de respaldo (Fase A), en orden: `mi-empresa.png`.
- **Texto en pantalla:** La propia pantalla de SGIP.
- **Narración:**
  - En Mi empresa, el administrador edita los datos que salen en el recibo: el nombre comercial, la dirección, el teléfono y el logo.
  - El NIT y la razón social solo los cambia la plataforma.

## Parte 2 · El código

### 14. Parte 2: la arquitectura (0:41)

- **Qué se ve:** Lámina con el diagrama PlantUML a la izquierda y sus notas a la derecha. Imagen: `docs/diagramas/png/06_componentes.png`.
- **Texto en pantalla:** **Parte 2 · Cómo está hecho** — Front: React 18 · web/src · API: REST en JSON · /api/v1 · token de sesión · Back por capas: api → logica → datos → modelo · Base de datos: MySQL 9.7 · 50 tablas · una empresa no ve a otra — _Diagrama 06 · componentes del sistema_
- **Narración:**
  - Ahora, el código, empezando por sus componentes.
  - El front está hecho en React. Cada pantalla habla con el back por una API REST en JSON, y cada petición lleva el token de la sesión.
  - El back, en Java 25 con Spring Boot 4, está ordenado en capas: api recibe la petición, logica aplica las reglas del negocio, datos habla con la base y modelo tiene las entidades.
  - Debajo está MySQL, con 50 tablas. La empresa de cada operación sale siempre de la sesión, nunca de lo que manda el navegador: así una empresa no puede ver los datos de otra.
  - Sigamos una venta de principio a fin.

- **Lo que lee la voz, cuando cambia:** «El front está hecho en Riact. Cada pantalla habla con el bak por una a pe i rest en yéison, y cada petición lleva el token de la sesión.» «El bak, en Yava veinticinco con Espring But cuatro, está ordenado en capas: a pe i recibe la petición, lógica aplica las reglas del negocio, datos habla con la base y modelo tiene las entidades.» «Debajo está mai ese cu ele, con cincuenta tablas. La empresa de cada operación sale siempre de la sesión, nunca de lo que manda el navegador: así una empresa no puede ver los datos de otra.»

### 15. Código: la pantalla de la Caja (0:21)

- **Qué se ve:** Lámina con el código citado tal cual (números de línea reales, «⋮» donde se omiten líneas), resaltado con los colores de `tokens.css`. Archivos: `web/src/paginas/caja/Caja.jsx`.
- **Texto en pantalla:** **1 · La pantalla envía la venta**
- **Narración:**
  - Empieza en la pantalla de la Caja, en la función enviar del archivo Caja.jsx.
  - Cada paso está comentado en español: se arma la solicitud con una clave única, se envía y, si sale bien, se arma el recibo y la caja queda vacía.
  - Esa clave única evita que un doble clic registre la venta dos veces.

### 16. Código: la llamada a la API (0:15)

- **Qué se ve:** Lámina con el código citado tal cual (números de línea reales, «⋮» donde se omiten líneas), resaltado con los colores de `tokens.css`. Archivos: `web/src/servicios/api/caja.js`, `web/src/servicios/api.js`.
- **Texto en pantalla:** **2 · La llamada a la API**
- **Narración:**
  - La solicitud sale por registrarVenta, que hace un POST a la ruta de las ventas de la caja.
  - Todas las llamadas pasan por la función pedir: agrega el token, envía el cuerpo en JSON y convierte cualquier error del servidor en un mensaje para el usuario.

### 17. Código: el controlador (0:20)

- **Qué se ve:** Lámina con el código citado tal cual (números de línea reales, «⋮» donde se omiten líneas), resaltado con los colores de `tokens.css`. Archivos: `backend/src/main/java/co/com/bspstore/sgip/api/VentasControlador.java`.
- **Texto en pantalla:** **3 · El controlador recibe la petición**
- **Narración:**
  - En el back la recibe VentasControlador. Solo el administrador y el vendedor pueden usar esta ruta.
  - El controlador no decide nada: valida la forma de la solicitud y se la pasa a la lógica. Responde 201 si la venta es nueva, o 200 si es el reintento de una venta ya registrada.

- **Lo que lee la voz, cuando cambia:** «El controlador no decide nada: valida la forma de la solicitud y se la pasa a la lógica. Responde doscientos uno si la venta es nueva, o doscientos si es el reintento de una venta ya registrada.»

### 18. Código: el registro de la venta (0:34)

- **Qué se ve:** Lámina con el código citado tal cual (números de línea reales, «⋮» donde se omiten líneas), resaltado con los colores de `tokens.css`. Archivos: `backend/src/main/java/co/com/bspstore/sgip/logica/RegistradorDeVenta.java`.
- **Texto en pantalla:** **4 · La lógica registra la venta en una transacción**
- **Narración:**
  - El trabajo de verdad lo hace RegistradorDeVenta, en una sola transacción.
  - Sus pasos están numerados en los comentarios: la empresa y el cajero salen de la sesión, se exige un turno abierto, se bloquean los productos y se revisa la clave de idempotencia.
  - Luego se toma el precio de la base, se calcula la venta y, si hay descuento, se exige el PIN.
  - Al final se toma el siguiente consecutivo y se guardan la venta, sus líneas, sus pagos y la salida de inventario en el kárdex. Si algo falla, no queda nada a medias.

- **Lo que lee la voz, cuando cambia:** «Sus pasos están numerados en los comentarios: la empresa y el cajero salen de la sesión, se exige un turno abierto, se bloquean los productos y se revisa la clave de idempotencia.»

### 19. Código: el cálculo (0:29)

- **Qué se ve:** Lámina con el código citado tal cual (números de línea reales, «⋮» donde se omiten líneas), resaltado con los colores de `tokens.css`. Archivos: `backend/src/main/java/co/com/bspstore/sgip/logica/venta/CalculoDeVenta.java`.
- **Texto en pantalla:** **5 · Las cuentas: descuento antes del IVA**
- **Narración:**
  - Las cuentas están en CalculoDeVenta, una clase que no usa la base de datos y por eso es fácil de probar.
  - Primero, el subtotal de cada línea menos su propio descuento. Después se reparte el descuento de toda la compra.
  - Luego, el IVA de cada línea sobre esa base, redondeado a pesos. Y el total es el subtotal, menos el descuento, más el IVA.
  - Es exactamente la cuenta del recibo que vimos antes.

### 20. Código: la base de datos (0:27)

- **Qué se ve:** Lámina con el código citado tal cual (números de línea reales, «⋮» donde se omiten líneas), resaltado con los colores de `tokens.css`. Archivos: `backend/src/main/resources/db/migration/V44__venta_en_caja.sql`, `backend/src/main/resources/db/migration/`.
- **Texto en pantalla:** **6 · La base de datos: migraciones versionadas**
- **Narración:**
  - La base de datos se construye con migraciones versionadas. Desde la versión 32, Flyway las aplica solas cuando arranca el back.
  - Esta es la V44, la que preparó la venta en la caja. Su cabecera explica qué cambia y por qué: por ejemplo, la clave de idempotencia que impide duplicar una venta.
  - El diccionario de datos documenta las 50 tablas, con sus columnas y sus llaves.

- **Lo que lee la voz, cuando cambia:** «La base de datos se construye con migraciones versionadas. Desde la versión treinta y dos, Flaiguei las aplica solas cuando arranca el bak.» «Esta es la ve cuarenta y cuatro, la que preparó la venta en la caja. Su cabecera explica qué cambia y por qué: por ejemplo, la clave de idempotencia que impide duplicar una venta.» «El diccionario de datos documenta las cincuenta tablas, con sus columnas y sus llaves.»

### 21. Calidad: pruebas e integración continua (0:31)

- **Qué se ve:** Lámina con tarjetas de cifras.
- **Texto en pantalla:** **Calidad comprobada** — 2.800+ pruebas del back · 2.200+ pruebas del front · 165 pruebas de punta a punta · CI en cada cambio — _Cifras de las últimas ejecuciones completas antes de la entrega (diciembre de 2026)._
- **Narración:**
  - La calidad se comprueba con pruebas automáticas.
  - El back tiene más de 2.800 pruebas con JUnit, muchas contra un MySQL real, y el front más de 2.200 con Vitest.
  - Además, 165 pruebas de punta a punta con Playwright manejan el navegador como lo haría una persona.
  - Y cada cambio pasa por integración continua en GitHub: compila y prueba el back y el front, y arma la base desde cero para verificar, entre otras cosas, el aislamiento entre empresas.

- **Lo que lee la voz, cuando cambia:** «El bak tiene más de dos mil ochocientas pruebas con yei iunit, muchas contra un mai ese cu ele real, y el front más de dos mil doscientas con Vaitest.» «Además, ciento sesenta y cinco pruebas de punta a punta con Pléirait manejan el navegador como lo haría una persona.» «Y cada cambio pasa por integración continua en Guit Jab: compila y prueba el bak y el front, y arma la base desde cero para verificar, entre otras cosas, el aislamiento entre empresas.»

### 22. Documentación (0:18)

- **Qué se ve:** Lámina con tarjetas de cifras.
- **Texto en pantalla:** **Todo está en docs/** — Manual de usuario · 33 casos de uso · Manual técnico · 121 rutas de la API · 50 tablas · 36 decisiones (ADR) — _Índice: docs/README.md · Diagramas UML: docs/diagramas/ · Este video: docs/video/_
- **Narración:**
  - Todo está documentado en la carpeta docs: el manual de usuario por rol, los casos de uso y el manual técnico.
  - También la API completa, con sus 121 rutas, el diccionario de datos, los diagramas y 36 decisiones de arquitectura, cada una con su porqué.

- **Lo que lee la voz, cuando cambia:** «También la a pe i completa, con sus ciento veintiún rutas, el diccionario de datos, los diagramas y treinta y seis decisiones de arquitectura, cada una con su porqué.»

### 23. Cierre (0:11)

- **Qué se ve:** Lámina de cierre (fondo oscuro, sello de SGIP).
- **Texto en pantalla:** SGIP · Gracias · LEEME-INSTRUCTOR.md y docs/README.md
- **Narración:**
  - Eso es SGIP: un sistema que funciona de punta a punta, y un código que se puede leer, comprobar y mantener.
  - Gracias por su atención.
