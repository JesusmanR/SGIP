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

`POST /api/v1/auth/registro`, pública, solo `POST` y con la ruta exacta. Vive en `AutenticacionControlador`, que ya emite la cookie según `sgip.sesion.cookie-segura`. Cuerpo (`SolicitudRegistro`, un `record` cuyo `toString` no imprime la clave):

| Campo | Regla |
|---|---|
| `razonSocial` | obligatorio, hasta 160 |
| `tipoDocumento` | `NIT` o `CC`; obligatorio |
| `nit` | obligatorio, hasta 40; lo normaliza `DocumentoEmpresa` (5 a 15 dígitos, sin dígito de verificación) |
| `ciudad` | opcional, hasta 80 |
| `telefono` | opcional, hasta 20 |
| `nombre` | obligatorio, hasta 120 |
| `correo` | obligatorio, hasta 120, con dominio completo: `@Pattern` equivalente al `CHECK ck_usuarios_correo` (`juan@gmail` es un 400, no un error de la base) |
| `clave` | obligatoria, de 8 a 100 |
| `terminosVersion` | obligatoria: la versión del texto que la persona aceptó. Si no es la vigente, 400 |

No hay campos de plan, estado, rol ni fechas. Si llegan se ignoran, igual que en el alta de la plataforma.

Respuestas:

| Código | `type` | Texto |
|---|---|---|
| 201 | | el cuerpo del ingreso (`RespuestaLogin`) y la cookie |
| 400 | sin `type` propio | los mensajes de validación, como en el resto de la API |
| 400 | `urn:sgip:empresa:documento-invalido` | el que ya existe |
| 400 | `urn:sgip:registro:terminos` | «Los términos cambiaron. Recarga la página y léelos de nuevo.» |
| 409 | `urn:sgip:correo-repetido` | «Ese correo ya tiene una cuenta. Inicia sesión o recupera tu contraseña.» |
| 409 | `urn:sgip:nit-repetido` | «Ya hay un negocio registrado con ese número de documento.» |
| 409 | `urn:sgip:dato-repetido` | el de la clave única (otro registro igual terminó primero) |
| 429 | `urn:sgip:registro:limite` | «Hiciste muchos intentos de registro. Espera una hora y vuelve a intentarlo.» |

El 429 es nuevo en la API: excepción y manejador propios, con el título «Demasiados intentos».

### 5.2 Un solo núcleo para el alta

La creación de `darDeAlta` pasa a `logica/AltaDeEmpresa`, que se une a la transacción de quien la llama y devuelve el identificador de la empresa y el `Usuario` guardado. Lo que cambia entre los dos caminos llega como parámetro:

| | Plataforma | Registro |
|---|---|---|
| Responsable en `auditoria_plataforma` | el super administrador | el administrador recién creado |
| Motivo en esa bitácora | `administrador inicial <correo>` | `registro propio` |
| Cambio de clave al entrar | obligatorio | no: la persona la acaba de elegir |
| Plan guardado | el que se pida (Emprende por omisión) | Emprende |
| Correo de contacto | el que se pida | el del administrador; se edita en «Mi empresa» |

La acción de la bitácora sigue siendo `EMPRESA_ALTA`: una acción nueva exigiría cambiar el `ENUM` y dos `CHECK`, y no dice más que el motivo.

El correo de contacto se llena con el del administrador para que la plataforma sepa a quién escribir cuando pida un plan *(decisión del orquestador)*.

El núcleo conserva sus comprobaciones y sus textos de hoy. `ServicioRegistro` comprueba antes por su cuenta el correo y **después** el documento, con los textos del registro. El correo va primero porque quien reintenta tras perder la conexión ya tiene su cuenta: debe leer «Inicia sesión», no que alguien usó su documento.

### 5.3 Orden de la petición

`ServicioRegistro.registrar` **no** es transaccional. Sus pasos:

1. Normaliza el documento y comprueba la versión de los términos. Un 400 de aquí no gasta un intento.
2. **El tope**, en un componente aparte (`TopeDeRegistro`):
   - anota el intento en `auditoria_accesos` y lo **confirma**;
   - después, en otra lectura, cuenta los intentos de ese origen en la última hora, incluido el suyo;
   - si pasan de **10**, lanza el 429.

   Confirmar antes de contar es lo que impide que una ráfaga simultánea se cuele: el que confirma de undécimo ve al menos once filas.
3. Comprueba los repetidos.
4. **El alta y la sesión**, en una sola transacción `READ_COMMITTED` (componente aparte o `TransactionTemplate`; una llamada dentro de la misma clase no abre transacción): el núcleo, la aceptación de los términos, `ServicioSesion.abrir` y la fila de ingreso correcto en `auditoria_accesos`.

Detalles del tope:

- La fila es `AuditoriaAcceso.evento(null, correo, false, REGISTRO_INTENTO, origen)`. `REGISTRO_INTENTO` es un valor nuevo de `MotivoRechazo`; la columna es `VARCHAR`, sin migración. Como `RECUPERACION_*`, ningún informe debe leerlo como un ingreso.
- La ventana es deslizante. El conteo se hace como `RepositorioCodigosRecuperacion.contarSolicitudesDesdeOrigen`.
- Un intento rechazado también cuenta, así que insistir alarga la espera. El texto pide esperar una hora, y esa espera siempre basta.
- El origen es `getRemoteAddr()`. Una dirección IPv6 se reduce a su bloque `/64`, porque una sola conexión doméstica dispone de todas las de su bloque. Ese bloque es lo que guarda y cuenta la fila `REGISTRO_INTENTO`; la sesión y la fila del ingreso guardan la dirección completa, como en el ingreso normal.

`READ_COMMITTED` porque dos altas a la vez ya son normales: con el nivel por omisión, la siembra de genéricos bloquea huecos del índice y dos negocios distintos se esperarían o se interbloquearían.

No se llama a `ServicioAutenticacion.ingresar`: exige que leer al usuario sea la primera lectura de su transacción y repetiría el cálculo de la clave.

Si dos registros con el mismo correo o documento pasan a la vez las comprobaciones, la clave única rechaza al segundo, su transacción se deshace entera y recibe el 409 de la clave única, con `type` `urn:sgip:dato-repetido`.

### 5.4 Filtros y seguridad

- `ConfiguracionSeguridad`: un `requestMatchers(POST, "/api/v1/auth/registro").permitAll()`.
- `FiltroCambioClave.esRutaDeLaCuenta` incluye la ruta, igual que las de recuperación; la usa también `FiltroEmpresaActiva`. El navegador no lo necesita, porque en las rutas públicas no manda `X-SGIP-Usuario` y la cookie sola no autentica. Sí lo necesita un cliente que mande un token viejo o la cookie con esa cabecera.
- La cookie nueva reemplaza la que hubiera, igual que en el ingreso.
- No hay campo trampa oculto *(decisión del orquestador)*: los gestores de contraseñas pueden llenarlo y rechazarían a una persona real.

### 5.5 Migración V58

Dos columnas en `usuarios`, las dos nulas para quien ya existe y para los usuarios que crea otra persona:

- `terminos_version VARCHAR(20)`;
- `terminos_aceptados_en DATETIME`, en hora de Bogotá, escrita por la aplicación (ADR-0030).

Un `CHECK` exige que estén las dos o ninguna. La versión vigente vive en una constante del servidor y es la fecha del texto: `2026-12-21`. Una prueba del front lee esa constante del archivo Java y la compara con la de `/terminos`.

**Regla:** todo cambio del texto cambia la versión, también completar los datos del responsable. Si no, una misma versión señalaría dos textos.

### 5.6 Elegir plan mientras se está en prueba

`ServicioMiPlan.solicitar` rechaza hoy pedir el plan guardado. Quien se registra solo queda con Emprende guardado y nunca podría elegir Emprende. Cambios:

- **Pedir.** Con la empresa en estado `PRUEBA`, vigente o vencida, se puede pedir cualquiera de los tres. Con la empresa `ACTIVA` sigue el 400 «Ya tienes el plan…». El estado se lee **después** de tomar la fila de la suscripción. Volver a pedir reemplaza la solicitud, como hoy.
- **Mostrar.** `GET /api/v1/empresa` agrega a `miPlan` el campo `porElegir`: `true` si la empresa está en `PRUEBA`, vigente o vencida.
- **Activar con el plan a la vista.** Hoy la plataforma puede pulsar «Activar» y dejar la empresa en Emprende aunque haya pedido Crece. `POST /plataforma/empresas/{id}/activar` acepta un `plan` opcional:
  - con `plan`: en una sola transacción guarda ese plan, anota `CAMBIO_PLAN` si cambió y activa la empresa;
  - sin `plan`: el guardado no cambia, como hoy;
  - en los dos casos, la solicitud se limpia solo si coincide con el plan que queda. Si el cliente la cambió a última hora, sigue pendiente a la vista;
  - toma primero la fila de la suscripción y después la de la empresa, el mismo orden de quien crea usuarios o productos;
  - con la empresa ya `ACTIVA` no cambia nada, tampoco el plan. `desactivar` no cambia.
- **Cambiar el plan durante la prueba.** Si la plataforma pone justo el plan que el cliente pidió, distinto del guardado, y la empresa está en `PRUEBA`, la solicitud **no** se limpia: el cliente seguiría viendo «Elige un plan» como si no hubiera elegido. Se limpia al activar. «Descartar solicitud», que manda el plan guardado, sigue limpiándola.

Vale para todas las empresas en prueba, también las que creó la plataforma *(decisión del orquestador)*: en prueba nadie ha contratado nada todavía.

## 6. Frontend

### 6.1 `/registro`

Pantalla pública con el estilo de `/acceso`, fuera del armazón. Un solo formulario, en dos grupos:

```
Crea tu cuenta gratis
30 días con todo incluido. Sin tarjeta.

Tu negocio
  Nombre del negocio
  Documento  [NIT | CC (cédula)]   Número (sin dígito de verificación)
  Ciudad (opcional)       Teléfono (opcional)

Tu cuenta de administrador
  Tu nombre
  Correo
  Contraseña              Repite la contraseña
  Al menos 8 caracteres.

[ ] Acepto los términos de uso y la política de datos   (enlace, pestaña nueva)

[ Crear mi cuenta ]       → «Creando tu cuenta…» mientras envía
¿Ya tienes cuenta? Inicia sesión
```

- **Patrón:** el de `FormularioEmpresa.jsx`: valida todo en el navegador con los límites de §5.1, muestra cada motivo en su campo y lleva el foco al primero con `aria-invalid`. Textos propios: «Las contraseñas no coinciden.» y «Para crear tu cuenta tienes que aceptar los términos.»
- **Errores del servidor.** Marcan su campo, por su `type`, el documento (`nit-repetido`, `documento-invalido`) y el correo (`correo-repetido`). Todo lo demás (429, términos, 400 de validación, 409 `dato-repetido` o sin `type`) sale en un aviso arriba, con el foco en él. Sin conexión: «No se pudo conectar con el servidor.» El correo repetido y el 409 `dato-repetido` (otro registro igual terminó primero) ofrecen el enlace «Iniciar sesión»; un 409 sin `type` es un interbloqueo o una espera agotada y no lo ofrece.
- Un error no borra lo escrito, tampoco las contraseñas.
- Dos clics no crean dos cuentas.
- Quien ya tiene sesión va a su inicio.
- **Al terminar** guarda la sesión como el ingreso, borra las contraseñas de la memoria y va a `/panel` con un aviso de bienvenida que llega en el estado de la navegación y se limpia al leerlo, como en `Acceso.jsx`: no vuelve al recargar. Dice «Tu cuenta quedó lista. Tienes todo SGIP gratis por 30 días.», con los enlaces «Agrega tus productos» (`/catalogo`) y «Crea a tus vendedores» (`/usuarios`) y el botón «Cerrar aviso», que devuelve el foco al título.
- `/auth/registro` entra en `RUTAS_PUBLICAS` de `api.js`.
- `/acceso` agrega «¿No tienes cuenta? Créala gratis» y su comentario deja de decir que no hay registro público.

### 6.2 `/terminos`

Página pública y simple, con el texto, la versión y la fecha en un solo archivo (`web/src/paginas/publico/terminos.js`). Contenido base:

- qué es el servicio y la prueba gratuita;
- qué puede y qué no puede hacer el usuario;
- qué datos se guardan y para qué;
- los derechos que da la Ley 1581 de 2012 y cómo ejercerlos;
- que cada negocio responde por los datos de sus propios clientes.

**El nombre, el documento y el correo del responsable no se inventan.** Una constante los reúne y en su lugar se lee «Por completar antes de publicar». El usuario los da y revisa el texto antes de publicar en internet. No impide usarlo en local. La landing enlaza la página en su pie.

### 6.3 El aviso de la prueba y «Mi plan»

**`ContadorPrueba`.** Para el administrador, con la prueba vigente o vencida, toda la insignia es un enlace a `/mi-plan`, y «Elige tu plan» reemplaza a «Para activar tu cuenta, comunícate con el equipo de SGIP.» Así también funciona en el celular, donde ese texto no se ve pero la insignia sí, y se sigue leyendo en el nombre accesible. El vendedor ve la insignia sin enlace. `DESACTIVADA` sigue sin enlace.

En los **últimos 5 días** la insignia toma el color de aviso que hoy usa el último día *(decisión del orquestador)*. La clase pasa a llamarse `contador-prueba--por-terminar`.

**«Mi plan».**

| | Sin `porElegir` | `porElegir`, prueba vigente (`enPrueba`) | `porElegir`, vencida (`!enPrueba`) |
|---|---|---|---|
| Línea del plan | «Tu plan actual es X.» | no sale | no sale |
| Aviso | como hoy | «Tienes todo el plan Pro hasta el <fecha>. Elige con cuál quieres seguir.» (sin fecha: «…durante tu prueba gratuita. Elige…») | «Tu prueba terminó. Elige un plan para volver a registrar ventas y cambios.» |
| Tarjeta del plan guardado | «Tu plan actual» | como las demás | como las demás |
| Botón | «Solicitar este plan» | «Elegir este plan» | «Elegir este plan» |
| Insignia del pedido | «Plan solicitado» | «Plan elegido» | «Plan elegido» |
| Tras pedir | el texto de hoy | «Elegiste el plan Crece el <fecha>. Te escribiremos para el pago y activarlo.» | igual |
| Descripción de «Planes» | la de hoy | «Elige el plan con el que quieres seguir. Puedes cambiarlo hasta que lo activemos.» | igual |

Con un plan ya elegido, el aviso no repite «Elige…». Los medios de pago siguen en espera: no se promete una fecha.

**La ficha de la plataforma.** Al confirmar «Activar» aparece «Plan», con los tres planes y ya elegido el que pidió la empresa o, si no pidió, el que tiene. Se envía ese plan.

## 7. Pruebas

- **Lógica:**
  - el tope (10 pasan, 11 no; por origen y por hora, con reloj fijo; IPv6 por bloque);
  - con el tope superado no se consulta ni se escribe nada más;
  - un documento mal escrito o unos términos viejos no gastan intento;
  - los dos caminos del núcleo;
  - pedir plan en prueba vigente, vencida y activa;
  - activar con plan, sin plan, con una solicitud distinta y ya activa.
- **Web:** 201 con cookie, cada 400 (incluido `juan@gmail`), los dos 409, el 429, un cuerpo con `plan`, `estado` y `rol` que no tiene efecto, y una sesión vieja que **sí** autentica (cookie con `X-SGIP-Usuario`) de una empresa vencida, de una desactivada y de alguien con el cambio de clave pendiente.
- **Con base real (conBase):**
  - una empresa registrada queda con los mismos datos sembrados que una creada por la plataforma;
  - la bitácora lleva al administrador nuevo como responsable;
  - un correo o un documento repetido no deja ninguna fila de empresa, y el intento sí queda contado;
  - el ingreso posterior con la clave elegida no pide cambiarla;
  - 15 intentos simultáneos del mismo origen: pasan 10 como máximo;
  - dos altas distintas a la vez terminan bien las dos.
- **Front:** validación, foco, cada error en su sitio, doble envío, sesión previa, bienvenida que no vuelve, `/terminos` y su versión, contador y «Mi plan» en los tres estados, y activar con plan.
- **E2E** (`14-registro.spec.js`): landing → registro → panel → crear un vendedor → elegir plan. Corre en Chrome contra una pila local ya arrancada y con base desechable. La CI no ejecuta los e2e: los lanzan `empaquetar/verificar_paquete.sh` (paso 6b) o una persona. Hace un solo registro por corrida, para no toparse con el límite.

## 8. Documentos

ADR-0039, `docs/api.md`, diccionario (columnas nuevas y que el responsable de un alta puede ser el propio administrador), `docs/manual-tecnico.md` (rutas públicas y condiciones para publicar), manual de usuario (crear la cuenta y elegir plan), casos de uso y su índice, y los comentarios de código que dicen que solo la plataforma crea empresas.

## 9. Riesgos aceptados y una condición

**Condición para publicar en internet: verificar el correo.** Sin eso, alguien puede registrar una empresa con el correo de otra persona, crear dentro un segundo administrador y esperar. Cuando la dueña del correo recupera su contraseña y carga sus datos, el otro sigue teniendo acceso. En producción siempre habrá correo saliente (la ADR-0036 no deja arrancar sin él), así que la razón para no verificar solo vale en local. Queda en la ADR-0039 y en la lista de publicación del manual técnico.

Riesgos aceptados:

- **El 409 dice si un correo tiene cuenta.** El ingreso y la recuperación lo ocultan. Aquí la persona tiene que saber por qué no pudo registrarse. Lo limita el tope.
- **Alguien puede registrar el documento de otro negocio.** El remedio es el cambio de identidad de la plataforma, que ya existe y queda en la bitácora.
- **El tope frena, no impide.** Desde un mismo origen caben hasta 240 empresas al día, y más con muchas direcciones.
- **El tope es por la dirección que ve el servidor.** Detrás de un proxy sin configurar sería global; es la misma nota de la ADR-0036.
- **Un correo mal escrito** crea una cuenta que después no podrá recuperar su contraseña. Se resuelve con la verificación.
- **El conteo por origen recorre las filas de la última hora**, porque `auditoria_accesos` no tiene índice por origen. Es el mismo costo de la recuperación de la contraseña.
