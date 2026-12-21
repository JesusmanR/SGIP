# Registro de autoservicio (`/registro`) — diseño

- **Fecha:** 2026-12-21.
- **Rama:** `feat/registro`, desde `develop` 156d7c7.
- **Decisiones:** las del usuario son del 2026-12-12. El usuario pidió avanzar sin más preguntas, así que lo que no sale de ahí va marcado **(decisión del orquestador)**.

## 1. Para qué

Hoy una empresa solo existe si el super administrador la crea a mano (RF-01). La landing pública ya invita a «Comenzar gratis» y ese botón lleva a `/registro`, que no existe: la ruta desconocida devuelve a la persona a otra pantalla.

El usuario quiere que cada administrador cree su propia cuenta, use todo el sistema 30 días, elija después un plan y cree él mismo las cuentas de sus vendedores.

## 2. Lo que ya existe y se reutiliza

- **El alta de una empresa.** `ServicioPlataforma.darDeAlta` crea la empresa, la suscripción de prueba de 30 días (ADR-0031), la configuración, los medios de pago, el consumidor final, el proveedor y la categoría genéricos y el administrador, todo en una transacción.
- **La prueba con todo.** Con la prueba vigente rige el plan Pro, sea cual sea el plan guardado (`ServicioPlan.planEfectivo`).
- **Pedir un plan.** «Mi plan» muestra los tres planes con «Solicitar este plan». El servidor guarda la solicitud y la plataforma la atiende. `FiltroEmpresaActiva` deja pasar esa solicitud con la prueba vencida.
- **Los límites de cada plan** ya se hacen cumplir, y **la creación de usuarios** ya está en «Usuarios».
- **La sesión** en cookie `HttpOnly` (ADR-0037) y la bitácora de accesos.

## 3. Objetivos, no objetivos y antiobjetivos

**Objetivos**
- La pantalla pública `/registro` y el endpoint `POST /api/v1/auth/registro`. Al terminar, la persona queda dentro de su panel.
- La página pública `/terminos`, con los términos de uso y la política de datos, y la prueba de que la persona los aceptó.
- Que quien está en prueba, vigente o vencida, pueda elegir **cualquiera** de los tres planes.
- Que el aviso de la prueba lleve a «Mi plan» en lugar de decir «comunícate con el equipo».

**No objetivos**
- Google: en espera por decisión del usuario. No se muestra un botón que no funciona *(decisión del orquestador)*.
- Pagos: en espera. Elegir un plan deja una solicitud; no cobra nada.
- Verificar el correo antes de entrar. No hay servidor de correo contratado, y en el modo local el código solo sale en el log: quien prueba el sistema no podría entrar. Queda anotado para cuando haya SMTP *(decisión del orquestador)*.
- Crear más de una empresa con el mismo correo.

**Antiobjetivos**
- Que quien se registra pueda elegir su rol, su plan, su estado o la fecha en que vence la prueba.
- Que un programa cree empresas en masa.
- Que quede una empresa a medias, sin administrador o sin medios de pago.
- Que falte la prueba de la aceptación de los términos.
- Que se rompa el alta que hace la plataforma.

## 4. Enfoques considerados

1. **Un endpoint público que comparte el alta de la plataforma y abre la sesión (elegido).** Hay una sola forma de crear empresas, ya probada, y la persona entra de inmediato.
2. **Una solicitud que la plataforma aprueba.** Frena el abuso, pero contradice al usuario: el administrador crea su cuenta solo.
3. **Registro con código al correo.** Es lo más seguro y evita revelar qué correos existen, pero hoy no hay SMTP. Se retoma al publicar.

## 5. Backend

### 5.1 Contrato

`POST /api/v1/auth/registro`, pública, solo `POST` y con la ruta exacta. Cuerpo (`SolicitudRegistro`):

| Campo | Regla |
|---|---|
| `razonSocial` | obligatorio, hasta 160 |
| `tipoDocumento` | `NIT` o `CC`; obligatorio |
| `nit` | obligatorio; lo normaliza `DocumentoEmpresa` (5 a 15 dígitos, sin dígito de verificación) |
| `ciudad` | opcional, hasta 80 |
| `telefono` | opcional, hasta 20 |
| `nombre` | obligatorio, hasta 120 |
| `correo` | obligatorio, con forma de correo, hasta 120 |
| `clave` | obligatoria, de 8 a 100 |
| `aceptaTerminos` | tiene que ser `true` |

No hay campos de plan, estado, rol ni fechas. Un campo desconocido se ignora, como en el resto de la API.

Respuestas:

- **201** con el mismo cuerpo del ingreso (`RespuestaLogin`) y la cookie de sesión.
- **400** si un dato no cumple, con los mensajes de cada campo como en el resto de la API.
- **409** `urn:sgip:nit-repetido` o `urn:sgip:correo-repetido`. Los textos del registro no repiten lo que escribió la persona: «Ya hay un negocio registrado con ese número de documento.» y «Ese correo ya tiene una cuenta. Inicia sesión o recupera tu contraseña.»
- **429** `urn:sgip:registro-limite`: «Hiciste muchos intentos de registro. Espera una hora y vuelve a intentarlo.»

### 5.2 Un solo núcleo para el alta

La creación de `darDeAlta` pasa a un núcleo compartido (por ejemplo, `AltaDeEmpresa`), que usan la plataforma y el registro. Lo que cambia entre los dos:

| | Plataforma | Registro |
|---|---|---|
| Responsable en `auditoria_plataforma` | el super administrador | el administrador recién creado |
| Motivo en esa bitácora | `administrador inicial <correo>` | `registro propio` |
| Cambio de clave al entrar | obligatorio | no: la persona la acaba de elegir |
| Plan guardado | el que se pida (Emprende por omisión) | Emprende |
| Correo de contacto | el que se pida | el del administrador; se edita en «Mi empresa» |
| Aceptación de términos | no se guarda | se guarda |

La acción de la bitácora sigue siendo `EMPRESA_ALTA`: una acción nueva exigiría cambiar el `ENUM` y dos `CHECK`, y no dice más que el motivo.

El correo de contacto se llena con el del administrador para que la plataforma sepa a quién escribir cuando pida un plan *(decisión del orquestador)*.

### 5.3 Orden de la petición

`ServicioRegistro.registrar` hace dos transacciones, una tras otra:

1. **El tope.** Anota el intento en `auditoria_accesos` (`REGISTRO_INTENTO`) y después cuenta los intentos de ese origen en la última hora, incluido el que acaba de anotar. Si pasan de **10**, responde 429 sin tocar nada más. Se confirma aparte para que un 409 no borre el intento. Se anota antes de contar para que una ráfaga simultánea no se cuele.
2. **El alta y la sesión**, todo junto o nada:
   1. el núcleo del alta;
   2. la aceptación de los términos;
   3. `ServicioSesion.abrir`;
   4. una fila de ingreso correcto en `auditoria_accesos`.

La contraseña se deriva solo después del tope y de comprobar los repetidos. No se llama a `ServicioAutenticacion.ingresar`: exige que leer al usuario sea la primera lectura de su transacción y repetiría el cálculo de la clave.

Los datos que no pasan la validación del cuerpo (400) no llegan al servicio y no cuentan para el tope.

Dos registros simultáneos con el mismo correo o documento: la clave única de la base rechaza al segundo, su transacción se deshace entera y recibe el 409 genérico que ya existe.

### 5.4 Filtros y seguridad

- `ConfiguracionSeguridad`: un `requestMatchers(POST, "/api/v1/auth/registro").permitAll()`.
- `FiltroCambioClave.esRutaDeLaCuenta` incluye la ruta. La usa también `FiltroEmpresaActiva`. Sin eso, un navegador con la cookie de una empresa vencida, o de alguien con el cambio de clave pendiente, recibiría un 403 al registrarse.
- La cookie nueva reemplaza la que hubiera, igual que en el ingreso.
- Ni el log ni un `toString` llevan la clave.
- No hay campo trampa oculto *(decisión del orquestador)*: los gestores de contraseñas pueden llenarlo y rechazarían a una persona real. El tope por origen es la protección.

### 5.5 Migración V58

Dos columnas en `usuarios`, las dos nulas para quien ya existe y para los usuarios que crea otra persona:

- `terminos_version VARCHAR(20)`;
- `terminos_aceptados_en DATETIME`, en hora de Bogotá, escrita por la aplicación (ADR-0030).

Un `CHECK` exige que estén las dos o ninguna. La versión vive en una constante del servidor y es la fecha del texto: `2026-12-21`. Una prueba del front compara esa constante con la versión que muestra `/terminos`, para que no se separen.

### 5.6 Elegir plan mientras se está en prueba

`ServicioMiPlan.solicitar` rechaza hoy pedir el plan guardado. Quien se registra solo queda con Emprende guardado y nunca podría elegir Emprende. Cambio:

- Con la empresa en estado `PRUEBA`, vigente o vencida, se puede pedir cualquiera de los tres. Con la empresa `ACTIVA` sigue el 400 «Ya tienes el plan…».
- `GET /api/v1/empresa` agrega a `miPlan` el campo `porElegir`: `true` si la empresa está en `PRUEBA`.
- `ServicioPlataforma.activar` limpia la solicitud pendiente cuando el plan pedido es el guardado: activar la cuenta es atenderla. Si pidió otro, la solicitud queda y la plataforma la atiende con «cambiar plan», como hoy. Toma primero la fila de la suscripción y después la de la empresa, el orden que ya usa `cambiarPlan`.

Vale para todas las empresas en prueba, también las que creó la plataforma *(decisión del orquestador)*: en prueba nadie ha contratado nada todavía.

## 6. Frontend

### 6.1 `/registro`

Pantalla pública con el estilo de `/acceso`. Un solo formulario, en dos grupos:

```
Crea tu cuenta gratis
30 días con todo incluido. Sin tarjeta.

Tu negocio
  Nombre del negocio
  Documento  [NIT | CC]   Número (sin dígito de verificación)
  Ciudad (opcional)       Teléfono (opcional)

Tu cuenta de administrador
  Tu nombre
  Correo
  Contraseña              Repite la contraseña
  Al menos 8 caracteres.

[ ] Acepto los términos de uso y la política de datos   (enlace, pestaña nueva)

[ Crear mi cuenta ]
¿Ya tienes cuenta? Inicia sesión
```

- Quien ya tiene sesión va a su inicio.
- Los errores se muestran junto a su campo y el foco va al primero. Un 409 marca el documento o el correo según su `type`. El del correo ofrece el enlace a iniciar sesión. El 429 y los fallos de conexión salen en un aviso arriba.
- Un error no borra lo escrito.
- El botón se desactiva mientras envía: dos clics no crean dos cuentas.
- Al terminar guarda la sesión como el ingreso y va al inicio del administrador, con un aviso de bienvenida que se puede cerrar y no vuelve al recargar: «Tu cuenta quedó lista. Tienes todo SGIP gratis por 30 días.», con los enlaces «Agrega tus productos» y «Crea a tus vendedores».
- `/auth/registro` entra en `RUTAS_PUBLICAS` de `api.js`.
- `/acceso` agrega «¿No tienes cuenta? Créala gratis».

### 6.2 `/terminos`

Página pública y simple, con el texto en un solo archivo (`web/src/paginas/publico/terminos.js`), su versión y su fecha. Contenido base:

- qué es el servicio y la prueba gratuita;
- qué puede y qué no puede hacer el usuario;
- qué datos se guardan y para qué;
- los derechos que da la Ley 1581 de 2012 y cómo ejercerlos;
- que cada negocio responde por los datos de sus propios clientes.

**El nombre, el documento y el correo del responsable no se inventan.** El texto dice «Por completar antes de publicar» en esos sitios y una constante los reúne. El usuario los da y revisa el texto antes de publicar en internet. No impide usarlo en local. La landing enlaza la página en su pie.

### 6.3 El aviso de la prueba y «Mi plan»

- `ContadorPrueba`, para el administrador: el texto «Para activar tu cuenta, comunícate con el equipo de SGIP.» pasa a ser el enlace «Elige tu plan», que lleva a «Mi plan», con la prueba vigente o vencida. El vendedor no lo ve, igual que hoy. Con la empresa `DESACTIVADA` no hay enlace.
- En los **últimos 5 días** la insignia toma el color de aviso que hoy usa el último día *(decisión del orquestador)*.
- «Mi plan» con `porElegir`: ningún plan dice «Tu plan actual» y los tres se pueden pedir, con el botón «Elegir este plan». El aviso dice «Tienes todo el plan Pro hasta el <fecha>. Elige con cuál quieres seguir.» o, vencida, «Tu prueba terminó. Elige un plan para volver a registrar ventas y cambios.»
- Al elegir: «Elegiste el plan Crece el <fecha>. Te escribiremos para el pago y activarlo.» Los medios de pago siguen en espera y no se promete una fecha.
- Sin `porElegir`, todo queda como hoy.

## 7. Pruebas

- **Lógica:** el tope (10 pasan, 11 no; se cuenta por origen y por hora), el orden tope → repetidos → derivar la clave, los dos caminos del núcleo, y elegir plan en prueba vigente, vencida y activa.
- **Web:** 201 con cookie, cada 400, los dos 409, el 429, un cuerpo con `plan`, `estado` y `rol` que no tiene efecto, y las tres cookies viejas (empresa vencida, desactivada, y cambio de clave pendiente).
- **Con base real (conBase):**
  - una empresa registrada queda con los mismos datos sembrados que una creada por la plataforma;
  - la bitácora lleva al administrador nuevo como responsable;
  - un correo o un documento repetido no deja ninguna fila de empresa, y el intento sí queda contado;
  - el ingreso posterior con la clave elegida no pide cambiarla.
- **Front:** validación, foco, 409 por campo, doble envío, sesión previa, bienvenida, `/terminos`, contador y «Mi plan» en los tres estados.
- **E2E** (`14-registro.spec.js`, Chrome, solo en CI): landing → registro → panel → crear un producto → crear un vendedor → elegir plan.

## 8. Documentos

ADR-0039, `docs/api.md`, diccionario, manual de usuario (crear la cuenta y elegir plan) y casos de uso.

## 9. Riesgos aceptados

- **El 409 dice si un correo tiene cuenta.** El ingreso y la recuperación lo ocultan. Aquí no se puede ocultar sin correo saliente: la persona tiene que saber por qué no pudo registrarse. Lo limita el tope de 10 por hora y origen.
- **Alguien puede registrar el documento de otro negocio.** Sin verificar no se puede impedir. El remedio es el cambio de identidad de la plataforma, que ya existe y queda en la bitácora.
- **El tope es por la dirección que ve el servidor.** Detrás de un proxy sin configurar sería global; es la misma nota de la ADR-0036. En una red compartida, 10 intentos por hora alcanzan para varias personas.
- **Un correo mal escrito** crea una cuenta que después no podrá recuperar su contraseña. La plataforma puede ver el contacto. Se resuelve con la verificación, cuando haya SMTP.
