# ADR-0036 · El correo saliente tiene dos modos y se envía fuera de la petición

Estado: aceptada · 2026-11-26

## Contexto

Hasta ahora SGIP no enviaba correo y no había forma de recuperar una contraseña
olvidada: no existe un restablecimiento de la clave por el administrador, y el
super administrador tampoco puede cambiarla. La recuperación por correo
(`docs/superpowers/specs/2026-11-25-recuperar-clave-design.md`) manda un código de
6 dígitos al correo del usuario, y eso exige tres cosas que el proyecto no tenía:
una forma de enviar correo, una forma de no hacer esperar a la petición mientras
se envía, y una decisión explícita sobre qué protege a un código tan corto.

## Decisión

**Una interfaz y dos modos.** `EnviadorDeCorreo.enviar(destino, asunto, texto)`,
elegida con la propiedad `sgip.correo.modo` en `ConfiguracionCorreo`:

- **`registro`** (por omisión). `CorreoEnRegistro` escribe en el log, nivel INFO,
  la marca `[CORREO LOCAL]` con destino, asunto y texto. Al arrancar avisa «Los
  correos no salen: modo registro.». **No arranca** si el perfil activo incluye
  `prod`: «El modo de correo «registro» no se permite en producción.». El texto
  lleva el código, así que este modo es solo para desarrollo y pruebas.
- **`smtp`.** `CorreoSmtp` usa `JavaMailSender` y `SimpleMailMessage`.
  - Host, puerto, usuario y clave van en las variables `SPRING_MAIL_*`; el
    remitente, en `SGIP_CORREO_REMITENTE`. Nunca van en el repositorio ni en
    `application.yml`.
  - STARTTLS es obligatorio (`mail.smtp.starttls.enable` y `.required` en `true`)
    y los tiempos de espera de conexión, lectura y escritura son de 10 s. Las dos
    cosas las fija `ConfiguracionCorreo` solo en este modo.
  - El log nunca lleva el texto ni el código, ni el mensaje de la excepción (un
    servidor puede repetir en él lo que recibió). El destinatario va enmascarado
    (`j***@dominio.com`) y de un fallo solo se anotan la clase de la excepción y la
    de su causa raíz.
  - Un fallo del envío se registra como error y no cambia la respuesta al usuario.

El modo se lee con `trim` y en minúsculas: «SMTP» y « smtp » valen como `smtp`. Un
valor que no sea `registro` ni `smtp`, incluido el vacío (la variable definida pero
sin valor), impide arrancar con «sgip.correo.modo debe ser «registro» o «smtp»; se
recibió «...».». Una errata no deja la aplicación sin correo ni cae en silencio al
registro. Un único método `@Bean` elige la implementación, para que la
normalización no pueda contradecirse con una condición aparte.

El modo `smtp` tampoco arranca a medias: falla con un mensaje claro si falta
`SGIP_CORREO_REMITENTE` (o está en blanco), si no hay un `JavaMailSenderImpl` (es
decir, falta `SPRING_MAIL_HOST`), o si `spring.mail.protocol` es algo distinto de
`smtp` (por ejemplo `smtps`). Con otro protocolo las propiedades `mail.smtp.*`
(STARTTLS obligatorio y tiempos de espera) no rigen, y se prefiere no arrancar a
enviar sin ellas. Si algún día hace falta SMTPS (puerto 465), es una decisión nueva.

**Dependencia nueva: `spring-boot-starter-mail`**, con la versión que fija el
parent de Spring Boot (4.1.2). Trae `jakarta.mail-api` y la implementación Angus
(Eclipse, licencia EPL/BSD) en tiempo de ejecución. Hay que seguirla con el resto
de las versiones (ADR-0027). Solo el modo `smtp` la usa; con `registro` ni siquiera
se crea un `JavaMailSender`.

**El envío no espera la petición.** `ConfiguracionAsincrona` activa `@EnableAsync` y
define el ejecutor `ejecutorDeCorreo`: 2 hilos y una cola de 50. Con la cola llena
la tarea se **descarta** con un aviso en el log (`DiscardPolicy`); no se usa
`CallerRunsPolicy`, que haría el envío en el hilo de la petición y devolvería, en el
tiempo de respuesta, la diferencia que la ejecución asíncrona esconde (por ejemplo,
entre un correo registrado y uno que no lo está). Un error que se escape de un
método `@Async` se anota con la clase de la excepción y el método, sin los
argumentos, que pueden llevar el código.

**El límite del resumen PBKDF2 de un código de 6 dígitos.** El código se guarda con
`Seguridad.derivar` (ADR-0002), igual que una contraseña. Pero solo hay un millón
de códigos posibles: si se filtra la base de datos mientras hay códigos vigentes,
un ataque fuera de línea los recupera en minutos por mucho que el resumen sea
lento. **El resumen no es la protección.** La protección real son los 15 minutos de
vida del código, que solo sirve una vez, y los topes de solicitudes y de intentos
fallidos descritos en la spec. Lo que cubre el resumen es que un código ya usado o
vencido no se pueda leer a simple vista en una copia de la base.

**No se agrega un secreto adicional.** Se pudo derivar el resumen con una clave del
servidor (un «pimienta») para que la base sola no bastara. Se descartó: es otra
clave que guardar, rotar y proteger, y para los 15 minutos de vida de un código no
compensa. Si esta decisión se revisa, es una decisión nueva con su ADR.

**Despliegue: la IP del tope.** El tope de 10 solicitudes por hora se cuenta por
`getRemoteAddr()`. No se debe activar `server.forward-headers-strategy` (ni confiar en
`X-Forwarded-For`) salvo detrás de un proxy propio que **reemplace** esa cabecera con
la dirección real del cliente. Si la aplicación acepta la cabecera tal como llega, quien
pide códigos puede falsificarla en cada petición y saltarse el tope por IP. Sin proxy,
la dirección es la del último salto; con un proxy sin configurar, el tope cuenta la del
proxy (ver el §8 de la spec).

**Solicitudes y confirmaciones simultáneas.** Tanto la solicitud como la confirmación leen al
usuario con su fila tomada (`UsuarioRepositorio.bloquearPorCorreo`, `FOR UPDATE`) como
**primera** lectura de su transacción, y solo después cuentan topes, toman el código y deciden si
la cuenta está activa. Así una cuenta que otra transacción desactiva o bloquea mientras se espera se
decide con lo que esa transacción confirmó, y no con una foto anterior. La solicitud va en
`READ COMMITTED`: con el nivel por omisión de MySQL, la segunda leería los conteos con la foto
anterior a su espera y no vería el código de la primera.

**La confirmación no tiene tope por IP propio.** Cada intento de confirmar cuesta una derivación
PBKDF2 (igual que un ingreso, que tampoco lo tiene) y está limitado por cuenta: 5 intentos por
código y 10 fallos en 24 horas. Poner un tope por IP también a la confirmación dejaría a quien
comparte dirección (una tienda con una sola salida a Internet) bloqueado por lo que hagan otros.
Riesgo aceptado: desde una IP se pueden sondear muchas cuentas a razón de un cálculo por petición.
Sus filas de bitácora sí cuentan en el tope de solicitudes de esa IP.

**Detrás de un proxy sin `forward-headers`, todas las peticiones comparten origen.** Con
`getRemoteAddr()` y un proxy que no reenvía la dirección real, todo el tráfico llega con la del
proxy: el tope de 10 solicitudes por hora pasa a ser global, y las filas de bitácora de todas las
confirmaciones se cuentan contra ese mismo origen. Es el caso contrario al de la cabecera
falsificable, y se resuelve igual: configurar el proxy para que reemplace `X-Forwarded-For` y solo
entonces activar `server.forward-headers-strategy`.

**Topes de largo.** La contraseña nueva admite de 8 a 100 caracteres, y un código de más de 6 cuenta
como código errado (suma un intento, con el mismo 400).

## Consecuencias

- Una dependencia más en el `pom.xml`, y tres variables de entorno más en
  producción (`SPRING_MAIL_*` y `SGIP_CORREO_REMITENTE`) y `sgip.correo.modo=smtp`.
  Producción debe arrancar con `SPRING_PROFILES_ACTIVE=prod` y `sgip.correo.modo=smtp`:
  con el perfil `prod`, el modo `registro` no arranca y el modo `smtp` sin su configuración
  tampoco, que es lo que se quiere. **Sin el perfil `prod`, el modo `registro` (el valor por
  omisión) arranca y escribe los códigos en el log.** La plantilla
  `backend/src/main/resources/application.yml.ejemplo` lo recuerda.
- Un solo ejecutor para todo lo asíncrono: por ahora solo envía correos. Si llega
  otro trabajo asíncrono, debe nombrarlo `@Async("...")` o tener su propio
  ejecutor. Al existir un bean de ejecutor, Spring Boot ya no crea el suyo
  (`applicationTaskExecutor`).
- Cuando el servidor se cae justo después de responder, la solicitud en cola se
  pierde y el usuario pide otro código. Se acepta.
- Con `DiscardPolicy` una tarea descartada no se ejecuta ni se completa: un
  `@Async` futuro que devuelva `CompletableFuture` (o `Future`) en este ejecutor
  dejaría ese futuro sin completar para siempre si la cola está llena. Hoy los
  métodos son `void`; quien añada uno con retorno debe decidirlo (otro ejecutor o
  un tiempo de espera).
- Cuando la cola está llena el usuario recibe la misma respuesta de siempre y no
  llega correo; solo el log lo dice.
- En el modo `registro` el código queda en el log. Quien lea logs de un entorno de
  desarrollo ve los códigos: por eso no se permite en `prod`.
- El ingreso toma la fila del usuario (`SELECT ... FOR UPDATE`, como primera lectura) y abre
  la sesión en la misma transacción. Así un ingreso con la clave vieja que comprueba la clave
  mientras otra transacción la cambia (confirmación de la recuperación o cambio de la propia
  contraseña) espera su turno, y la sesión que abre queda dentro de su turno: no sobrevive al
  cambio. Cerró una carrera preexistente (antes eran dos transacciones: comprobar y luego abrir).
  Los fallos de ingreso también parten del contador confirmado y ya no compiten con la
  confirmación por los bloqueos de la bitácora y del usuario. Riesgo aceptado: dos ingresos
  simultáneos de la misma cuenta se atienden uno detrás de otro durante el cálculo de la clave
  (PBKDF2), unos 100 ms. No afecta a cuentas distintas.
  Tres precisiones sobre ese riesgo, todas aceptadas:
  - **Es observable.** N ingresos simultáneos a un correo que existe tardan unos N×100 ms, y a uno
    que no existe unos 100 ms. Bajo concurrencia eso revela si la cuenta existe. Se acepta.
  - **Conexiones del pool.** Quien ataca en paralelo una sola cuenta deja esos ingresos esperando
    con una conexión del pool cada uno. No hay limitador de ritmo en la aplicación y el ingreso ya
    era vulnerable a una inundación de peticiones; se recomienda un límite de ritmo en el proxy del
    despliegue.
  - **Tiempo de espera.** El `FOR UPDATE` espera hasta `innodb_lock_wait_timeout` (50 s por omisión)
    y entonces da un 500 en vez de un 401.
