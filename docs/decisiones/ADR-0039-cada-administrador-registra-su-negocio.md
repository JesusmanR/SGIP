# ADR-0039 · Cada administrador registra su propio negocio

Estado: aceptada · 2026-12-21

## Contexto

Hasta ahora una empresa solo existía si el super administrador la daba de alta
a mano (RF-01). La landing pública ya invitaba a «Comenzar gratis» y ese botón
llevaba a `/registro`, que no existía.

El usuario decidió el 2026-12-12 que cada administrador cree su propia cuenta,
use todo el sistema 30 días, elija después un plan y cree él mismo las cuentas
de sus vendedores. Faltaban tres piezas: una puerta pública que no se pueda
usar para crear empresas en masa, la prueba de que la persona aceptó unos
términos, y que quien está en prueba pueda elegir cualquier plan, también
Emprende, que es el que le tocó al nacer.

El diseño completo está en
`docs/superpowers/specs/2026-12-21-registro-autoservicio-design.md`.

## Decisión

**Una ruta pública que crea la empresa y abre la sesión.**
`POST /api/v1/auth/registro` recibe los datos del negocio y de su
administrador, y responde lo mismo que el ingreso: el token en el cuerpo y en
la cookie (ADR-0037). La persona queda dentro de su panel. No hay campos de
plan, estado, rol ni fechas: si llegan, se ignoran.

**Un solo núcleo para el alta.** Lo que es crear una empresa vive en
`logica/AltaDeEmpresa` y lo usan los dos caminos. Exige una transacción ya
abierta (`MANDATORY`), porque quien llama puede tener más pasos suyos dentro.
Lo que cambia llega como parámetro:

| | Alta de la plataforma | Registro propio |
|---|---|---|
| Responsable en `auditoria_plataforma` | el super administrador | el administrador recién creado |
| Motivo | `administrador inicial <correo>` | `registro propio` |
| Cambio de clave al entrar | obligatorio | no: la acaba de elegir |
| Plan guardado | el que se pida; Emprende por omisión | Emprende |
| Correo de contacto | el que se pida | el del administrador |

La acción de la bitácora sigue siendo `EMPRESA_ALTA`: una acción nueva
obligaría a cambiar el `ENUM` y dos `CHECK`, y no diría más que el motivo.

**El orden de la petición es parte de la decisión.** `ServicioRegistro` no es
transaccional:

1. Comprueba el documento y la versión de los términos. Un error al escribir no
   gasta un intento.
2. Pasa el **tope**: 10 intentos por hora y origen, salgan bien o mal; el
   siguiente recibe 429. `TopeDeRegistro` anota el intento en
   `auditoria_accesos` (`REGISTRO_INTENTO`), lo confirma y solo después cuenta.
   Confirmar antes de contar es lo que impide que una ráfaga simultánea se
   cuele.
3. Comprueba los repetidos: primero el correo y después el documento. Quien
   reintenta tras perder la conexión ya tiene su cuenta y debe leer «Inicia
   sesión», no que alguien usó su documento.
4. Crea la empresa, guarda la aceptación, abre la sesión y anota el ingreso en
   **una sola transacción** (`AltaConSesion`), en `READ_COMMITTED`: dos altas a
   la vez ya son normales y, con el nivel por omisión de MySQL, la siembra de
   los genéricos las haría esperarse o interbloquearse.

El origen es `getRemoteAddr()`; una dirección IPv6 se reduce a su bloque `/64`,
porque una sola conexión doméstica dispone de todas las de su bloque. Ese bloque
es solo para contar los intentos: la sesión y la fila del ingreso guardan la
dirección completa, como en cualquier otro ingreso.

**La aceptación de los términos se guarda.** La V58 agrega a `usuarios`
`terminos_version` y `terminos_aceptados_en`, las dos o ninguna. La versión es
la fecha del texto y vive en dos sitios que una prueba compara:
`TerminosDelServicio.VERSION` y `web/src/paginas/publico/terminos.js`. **Todo
cambio del texto cambia la versión**, también completar los datos del
responsable: si no, una misma versión señalaría dos textos.

**En prueba se elige; ya activa, se solicita.** Con la empresa en estado
`PRUEBA`, vigente o vencida, el administrador puede pedir cualquiera de los tres
planes, también el guardado (`miPlan.porElegir`). Vale también para las empresas
que creó la plataforma: en prueba nadie ha contratado nada. Elegir no cobra
nada: deja una solicitud.

**La plataforma activa con el plan a la vista.** `activar` acepta un `plan`
opcional, que se guarda en la misma transacción. La pantalla propone el que
pidió la empresa o, si no pidió, el que tiene. La solicitud se limpia solo si
coincide con el plan que queda: si el cliente la cambió a última hora, ni se
aplica a ciegas ni se pierde. Y poner durante la prueba justo el plan pedido no
la limpia; se limpia al activar.

## Alternativas descartadas

- **Una solicitud que la plataforma aprueba.** Frena el abuso, pero contradice
  lo que pidió el usuario: el administrador crea su cuenta solo.
- **Registro con un código al correo.** Es lo más seguro y evita revelar qué
  correos existen, pero hoy no hay servidor de correo contratado: en local el
  código solo saldría en el log y quien prueba el sistema no podría entrar. Se
  retoma al publicar (ver la condición de abajo).
- **Un botón de Google.** En espera por decisión del usuario; no se muestra un
  botón que no funciona.
- **Un campo trampa oculto contra programas.** Los gestores de contraseñas
  pueden llenarlo y se rechazaría a una persona real.

## Condición para publicar en internet: verificar el correo

**SGIP no se publica en internet mientras el registro no verifique el correo.**
Sin eso, alguien puede registrar una empresa con el correo de otra persona,
crear dentro un segundo administrador y esperar. Cuando la dueña del correo
recupera su contraseña y carga sus datos, el otro sigue teniendo acceso. En
producción siempre habrá correo saliente: con el perfil `prod`, la ADR-0036 no
deja arrancar sin él. Sin ese perfil el back arranca en el modo «registro», y
la razón para no verificar solo vale ahí, en local.

La lista completa de lo que falta está en el manual técnico, §9, «Antes de
publicar en internet».

## Riesgos aceptados

- **El 409 dice si un correo tiene cuenta.** El ingreso y la recuperación lo
  ocultan. Aquí la persona tiene que saber por qué no pudo registrarse. Lo
  limita el tope.
- **Alguien puede registrar el documento de otro negocio.** El remedio es el
  cambio de identidad de la plataforma, que ya existe y queda en la bitácora.
- **El tope frena, no impide.** Desde un mismo origen caben hasta 240 empresas
  al día, y más con muchas direcciones.
- **El tope es por la dirección de la conexión.** Detrás de un proxy sin
  configurar, todas las peticiones llegan con la del proxy y los 10 intentos por
  hora serían de todos los clientes juntos. Es la misma nota de la ADR-0036. En
  local ya es así, porque Vite y `servidor-entrega.mjs` reenvían la petición, y
  ahí no molesta.
- **Un correo mal escrito** crea una cuenta que después no podrá recuperar su
  contraseña. Se resuelve con la verificación.
- **El conteo por origen recorre las filas de la última hora**, porque
  `auditoria_accesos` no tiene índice por origen. Es el mismo costo de la
  recuperación de la contraseña.

## Consecuencias

- El super administrador ya no es el único que crea empresas. Conserva su alta
  manual, y activar, desactivar y corregir la identidad siguen siendo solo suyos.
- `auditoria_plataforma` puede tener como responsable de un alta al propio
  administrador de la empresa.
- `auditoria_accesos` guarda también intentos de registro. Ningún informe debe
  leer `REGISTRO_INTENTO` como un ingreso.
- Los usuarios anteriores a la V58, y los que crea otra persona, tienen la
  aceptación en nulo: nadie les mostró el texto.
- `/terminos` dice «Por completar antes de publicar» donde van el nombre, el
  documento y el correo del responsable. No se inventan: los da el usuario.
- **Ningún abogado ha revisado `/terminos`.** El texto es una base escrita por
  el equipo; revisarlo es otro punto de la lista para publicar.
- `/terminos` reconoce el derecho a pedir que se borren los datos y pide a cada
  negocio atender a sus clientes, pero **el sistema no tiene una operación para
  borrar un cliente**: hoy solo se pueden editar algunos de sus datos.

## Lo que no resuelve

- **El cobro.** Elegir un plan deja una solicitud; el pago y la activación
  siguen siendo manuales.
- **Más de una empresa con el mismo correo.** Un correo es una cuenta y una
  cuenta es de una empresa.
- **Una segunda aceptación** cuando cambien los términos: la cuenta guarda la
  versión que aceptó al nacer y nadie le pide aceptar la nueva.

## Nota posterior: Google (2026-12-24)

Google ya no está en espera: se puede crear la cuenta del negocio e iniciar
sesión con Gmail o Google Workspace cuando hay un ID de cliente configurado
([ADR-0041](ADR-0041-entrada-con-google.md)). El registro con correo y
contraseña no cambia, y la verificación de su correo sigue siendo condición
para publicar.
