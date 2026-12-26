# Catálogo de la API REST de SGIP

Generado leyendo los 29 controladores de `backend/src/main/java/co/com/bspstore/sgip/api/` (135 endpoints). La fuente de verdad es el código: si una ruta cambia, este documento se vuelve a derivar de allí. Todo cuelga de `/api/v1`. El front la consume desde un único punto, `web/src/servicios/api.js` (y `servicios/api/*.js`).

## Cómo leer este catálogo

- La columna **Rol** es lo que exige el controlador (`@PreAuthorize`; el del método manda sobre el de la clase). «cualquier usuario de empresa» quiere decir: autenticado, sin restricción de rol en el controlador; pero esas rutas leen de la empresa de la sesión y el super administrador, que no pertenece a ninguna, recibe 403 (`Operación propia de una empresa`).
- **Entrada** nombra el tipo del cuerpo JSON (los campos están en el [apéndice de cuerpos](#apéndice-cuerpos-de-las-peticiones-y-respuestas)), los parámetros de ruta `{x}` y los de query (`x?` es opcional).
- La empresa **nunca** viaja en la petición: sale de la sesión (`ContextoEmpresa`). Un cuerpo con `empresaId` se ignora; un identificador de otra empresa da 404 o 422, nunca datos ajenos (ADR-0011).

## Reglas comunes

### Autenticación

- **Ocho rutas públicas de cuenta.** Siete `POST`: `/api/v1/auth/login`, `/api/v1/auth/registro` (quien registra su propio negocio aún no tiene cuenta), `/api/v1/auth/logout` (para poder borrar siempre la cookie), `/api/v1/auth/recuperacion`, `/api/v1/auth/recuperacion/confirmar` y las dos de Google, `/api/v1/auth/google/ingreso` y `/api/v1/auth/registro/google` ([ADR-0041](decisiones/ADR-0041-entrada-con-google.md)); y un `GET`, `/api/v1/auth/google`. Y **cuatro rutas públicas de lectura**, todas `GET`, las del [catálogo público](#catálogo-público-sin-sesión) bajo `/api/v1/publico/catalogos`. Todo lo demás exige sesión.
- **La regla de las rutas públicas.** Una ruta se abre sin sesión solo escribiéndola, exacta y con su verbo, en `ConfiguracionSeguridad` (`RutasPublicasDelCatalogo` para las del catálogo): nada de prefijos ni de `/**`. Una prueba (`RutasPublicasTest`) recorre todos los controladores y falla si bajo `/api/v1/publico/` hay algo que no sea esos cuatro `GET`; un `POST` (o cualquier otro verbo) a esas mismas rutas da 401.
- La sesión es un **token opaco** (256 bits de azar, sin datos dentro) que se manda en la cabecera `Authorization: Bearer <token>`. El servidor guarda solo su hash SHA-256 en la tabla `sesiones`; vale si está allí, vigente y el usuario sigue activo. La sesión no es un JWT (el único JWT que llega es la credencial de Google, que se verifica y se descarta). El navegador no manda ese token a mano: lo lleva una cookie `HttpOnly` (ver abajo).
- **Cookie del navegador** ([ADR-0037](decisiones/ADR-0037-la-sesion-va-en-una-cookie-httponly.md)). `POST /auth/login` además de devolver el token en el JSON emite `Set-Cookie: sgip_sesion=<token>; HttpOnly; SameSite=Strict; Path=/api` (con `Secure` si `sgip.sesion.cookie-segura=true`). Una petición con esa cookie solo se autentica si trae la cabecera **`X-SGIP-Usuario: <usuarioId>`** igual al dueño de la sesión; sin ella, o con otro número (solo dígitos), da 401. Si la petición trae `Authorization: Bearer`, solo se usa esa cabecera y no se cae a la cookie. Los clientes que no son navegador siguen con `Bearer`. No hay CORS: eso, con `SameSite=Strict`, es la defensa contra CSRF.
- **Salir** (`POST /auth/logout`) es pública, responde siempre 204 y siempre borra la cookie (`Max-Age=0`).
- La sesión caduca a los **30 minutos de inactividad** (`sgip.seguridad.sesion-minutos`); cada petición corre la expiración. La única excepción es `GET /api/v1/empresa/prueba` (el contador de la prueba): valida la sesión pero **no la renueva**, para que una pestaña olvidada caduque.
- Tras **5 intentos fallidos** la cuenta se bloquea 15 minutos (423 al cambiar clave; el ingreso sigue respondiendo 401 con un texto que avisa). El bloqueo caduca solo y la plataforma puede levantarlo (ADR-0028).
- **Límite de registro.** `POST /auth/registro` y `POST /auth/registro/google` comparten un tope de **10 intentos por hora y origen**, salgan bien o mal (en el de Google, una credencial que no sirve se rechaza antes de contar); el siguiente recibe 429 `urn:sgip:registro:limite`. Cada intento deja una fila `REGISTRO_INTENTO` en `auditoria_accesos`, y es lo que se cuenta. El origen es la dirección de la petición; en IPv6, su bloque `/64`. Ese bloque es solo para contar: la sesión y la fila del ingreso guardan la dirección completa, como cualquier otro ingreso. No cuentan los que no pasan la validación del formulario, ni un documento o una versión de los términos que no valen.
- Un token faltante, vencido o cerrado da **401**; el front lo trata como «la sesión expiró». Por eso los errores de datos en rutas de cuenta (clave actual incorrecta, PIN) nunca son 401. La excepción son los 401 de las rutas de Google: no dicen nada de la sesión y el front no la borra.

### Los filtros que se aplican antes de los controladores

En este orden (`ConfiguracionSeguridad`): `FiltroSesion` → `FiltroCambioClave` → `FiltroEmpresaActiva`.

1. **Cambio de clave obligatorio** (`FiltroCambioClave`). Un usuario con `cambio_clave_req` solo puede llamar a siete rutas `POST`: `/auth/clave`, `/auth/logout`, `/auth/recuperacion`, `/auth/recuperacion/confirmar`, `/auth/registro`, `/auth/google/ingreso` y `/auth/registro/google`, a `GET /auth/google`, y a los cuatro `GET` del catálogo público, que no son de su cuenta (el administrador que abre el enlace de su catálogo no recibe 403). Cualquier otra responde **403** con `codigo: CAMBIO_CLAVE_REQUERIDO`. Las rutas se comparan exactas, sobre la ruta tal como llegó, sin decodificar.
2. **Modo consulta** (`FiltroEmpresaActiva`, RN-15). Si la empresa está `DESACTIVADA`, o en `PRUEBA` con la prueba vencida (desde las 00:00 de Bogotá del día siguiente al último, sin tarea programada), **toda petición que no sea de lectura** (`GET`, `HEAD`, `OPTIONS`, `TRACE`) responde **403** con un texto fijo; las lecturas siguen dando 200. No afecta al super administrador ni a las peticiones sin autenticar. **Excepciones**: las siete rutas `POST` de la cuenta de arriba y `POST /api/v1/caja/turnos/actual/cierre` (cerrar el turno no trae dinero nuevo).
3. El método HTTP decide, no una lista de rutas: un endpoint nuevo de escritura queda bloqueado en modo consulta sin que nadie lo recuerde.

### Formato de los errores

Toda respuesta de error es un `ProblemDetail` (RFC 9457) con `Content-Type: application/problem+json`, escrito por `ManejadorErrores` con textos en español y sin repetir lo enviado:

```json
{ "type": "about:blank", "title": "Datos inválidos", "status": 400, "detail": "nombre: El nombre es obligatorio" }
```

- `type` es `about:blank` salvo cuando el cliente necesita distinguir una causa sin leer el texto: `urn:sgip:producto-cambio` (409, el producto cambió mientras se editaba), `urn:sgip:nit-repetido`, `urn:sgip:correo-repetido`, `urn:sgip:dato-repetido` (409, un dato repetido que solo vio la base: dos escrituras a la vez pasaron las comprobaciones; un interbloqueo o una espera agotada también son 409, pero sin `type`), `urn:sgip:campo-no-permitido`, `urn:sgip:empresa:documento-invalido`, `urn:sgip:registro:limite` (429), `urn:sgip:registro:terminos` (400, la versión aceptada no es la vigente), `urn:sgip:clave-actual-incorrecta`, `urn:sgip:caja:pin-invalido`, `urn:sgip:caja:pin-bloqueado`, `urn:sgip:caja:autorizacion-requerida`, `urn:sgip:caja:clave-en-uso` y `urn:sgip:caja:turno-requerido-para-efectivo`.
- `codigo` aparece solo en el 403 de cambio de clave obligatorio (`CAMBIO_CLAVE_REQUERIDO`).
- Los errores de validación de campos llevan en `detail` el prefijo `campo: ` seguido del mensaje.

| Estado | Cuándo |
|---|---|
| 400 | Validación del cuerpo, valor de parámetro no válido, regla de negocio con dato corregible (descuento, efectivo, turno, período…) |
| 401 | Sin sesión, token vencido o cerrado; credenciales inválidas en el ingreso |
| 403 | Rol sin permiso; modo consulta; cambio de clave pendiente; PIN errado o bloqueado; autorización requerida; operación propia de una empresa pedida por el super administrador |
| 404 | El recurso no existe **o es de otra empresa** (no se distingue) |
| 409 | Estado que no admite la operación: nombre repetido, producto cambiado, existencia insuficiente, turno ya abierto o inexistente, cotización no anulable, clave de idempotencia en uso, último administrador… |
| 413 | Archivo demasiado grande |
| 422 | Referencia a un registro de otra empresa, o impuesto no disponible |
| 423 | Cuenta bloqueada (cambio de contraseña) |
| 429 | Demasiados intentos de registro desde el mismo origen en la última hora |

### Convenciones de las peticiones

- **JSON UTF-8**. Fechas `aaaa-mm-dd`; instantes ISO-8601 con desplazamiento -05:00 (hora de Bogotá, ADR-0030). Dinero en pesos con decimales como número; los precios de venta son enteros.
- **Paginación**: `pagina` (desde 0) y `tamano` (20 por omisión y máximo 100 en clientes y cotizaciones; 50 y 200 en informes). Un valor fuera de rango es 400.
- **Idempotencia**: `POST /caja/ventas` (`claveIdempotencia`) y `POST /caja/devoluciones` (`clave`) llevan un UUID que inventa el cliente una vez por operación. Repetirla con la misma carga devuelve la misma respuesta (200 en vez de 201); con otra carga, 409 `urn:sgip:caja:clave-en-uso`.
- **Autorización con PIN** (ADR-0032): lo que un vendedor no puede hacer solo (descuento de la compra, venta sin existencia, encargo, devolución) lleva en el cuerpo una `autorizacion` con el administrador y su PIN; el administrador no la necesita.
- **Archivos**: las subidas son `multipart/form-data` con el campo `archivo`. Los PDF (`recibo.pdf`, `cotizaciones/{id}/pdf`) y los Excel (`/informes/*/excel`) se descargan con el token en la cabecera, no en la URL.
- **Imágenes**: una etiqueta `<img>` no manda cabeceras, así que el front las pide con `fetch` y las muestra desde una URL de objeto.
- No hay CORS: en desarrollo el proxy de Vite (`/api` → `http://localhost:8080`) y, en el paquete de entrega (ver el [manual técnico](manual-tecnico.md#9-cómo-se-ejecuta-el-sistema)), un servidor Node con el mismo reenvío mantienen un solo origen.

### Roles

| Rol | Ámbito | Qué puede |
|---|---|---|
| `SUPER_ADMIN` | plataforma | Empresas, UVT e impuestos nacionales. No entra a las empresas (ADR-0020). |
| `ADMINISTRADOR` | empresa | Todo lo de su empresa: catálogo, precios, impuestos, usuarios, importación, inventario, compras, informes, medios de pago, turnos, encargos; además vende. |
| `VENDEDOR` | empresa | Caja: ventas, clientes, cotizaciones, domicilios, devoluciones (con autorización), turnos propios. Consulta el catálogo. |
| `CLIENTE` | empresa | Solo consulta del catálogo y de su empresa. |

## Índice

- [Acceso y cuenta](#acceso-y-cuenta): `/api/v1/auth`, `/api/v1`, `/api/v1/empresa/prueba`
- [Plataforma (super administrador)](#plataforma-super-administrador): `/api/v1/plataforma/empresas`, `/api/v1/plataforma/tributario`
- [Catálogo público (sin sesión)](#catálogo-público-sin-sesión): `/api/v1/publico/catalogos`
- [Mi empresa y usuarios](#mi-empresa-y-usuarios): `/api/v1/empresa`, `/api/v1/empresa/catalogo-publico`, `/api/v1/empresa/tributacion`, `/api/v1/usuarios`, `/api/v1`
- [Catálogo](#catálogo): `/api/v1/productos`, `/api/v1/categorias`, `/api/v1`, `/api/v1/proveedores`
- [Precios](#precios): `/api/v1/precios/reglas`
- [Importación de listas de precios](#importación-de-listas-de-precios): `/api/v1/importaciones`
- [Inventario y compras](#inventario-y-compras): `/api/v1/inventario`, `/api/v1/compras/ordenes`
- [Cotizaciones](#cotizaciones): `/api/v1/cotizaciones`
- [Caja](#caja): `/api/v1/caja/turnos`, `/api/v1/caja/productos`, `/api/v1/caja/clientes`, `/api/v1/caja/ventas`, `/api/v1/caja/domicilios`, `/api/v1/caja/encargos`, `/api/v1/caja`
- [Panel e informes](#panel-e-informes): `/api/v1/panel`, `/api/v1/informes`

## Acceso y cuenta

### `/api/v1/auth` (AutenticacionControlador)

| Método | Ruta | Rol | Qué hace | Entrada | Respuesta |
|---|---|---|---|---|---|
| `POST` | `/api/v1/auth/login` | pública (sin sesión) | Inicia sesión con correo y contraseña. Devuelve el token y los datos del usuario (`rol`, `debeCambiarClave`) y pone la cookie `sgip_sesion` (`HttpOnly`). 401 si las credenciales no valen y también si la cuenta está bloqueada (el texto avisa del bloqueo; el ingreso nunca responde 423). Pública. | cuerpo `SolicitudLogin` | `RespuestaLogin` |
| `POST` | `/api/v1/auth/registro` | pública (sin sesión) | Registra el negocio de quien aún no tiene cuenta y lo deja con la sesión abierta: devuelve el token y pone la cookie, como el ingreso, sin cambio de clave pendiente. La empresa nace en prueba (30 días) con el plan `EMPRENDE`; un `plan`, `estado` o `rol` en el cuerpo se ignora. Responde **201**. 400 por un campo inválido, `urn:sgip:empresa:documento-invalido` o `urn:sgip:registro:terminos`; 409 `urn:sgip:correo-repetido` o `urn:sgip:nit-repetido` (o `urn:sgip:dato-repetido` si otro registro con los mismos datos terminó primero; un 409 sin `type` es un choque de escrituras y se reintenta); 429 `urn:sgip:registro:limite`. | cuerpo `SolicitudRegistro` | `RespuestaLogin` |
| `POST` | `/api/v1/auth/logout` | pública | Cierra la sesión del `Bearer`, o la de la cookie solo si trae `X-SGIP-Usuario` igual a su dueño, y siempre borra la cookie `sgip_sesion` (`Max-Age=0`). Siempre 204, también sin sesión o con un token que ya no valía (no revela si existe). | — | sin cuerpo |
| `POST` | `/api/v1/auth/clave` | cualquier usuario de empresa | Cambia la propia contraseña (la de la sesión) y cierra las demás sesiones del usuario, conservando esta. Es lo único, además de salir, que puede hacer quien aún tiene la clave inicial. Los errores de contraseña son 400, no 401; con la cuenta bloqueada responde 423. | cuerpo `SolicitudCambioClave` | sin cuerpo |
| `POST` | `/api/v1/auth/recuperacion` | pública (sin sesión) | Pide el código de recuperación de la contraseña (RF-65). Pública. Responde siempre 200 y el mismo texto, exista el correo o no; el envío corre en otro hilo (ADR-0036). | cuerpo `SolicitudRecuperacion` | `MensajeRecuperacion` |
| `POST` | `/api/v1/auth/recuperacion/confirmar` | pública (sin sesión) | Confirma el código y fija la contraseña nueva (RF-65). Pública. No inicia sesión. Un código que no sirve da siempre el mismo 400. | cuerpo `ConfirmacionRecuperacion` | `MensajeRecuperacion` |
| `GET` | `/api/v1/auth/google` | pública (sin sesión) | Lo que el front necesita para mostrar el botón de Google: el ID de cliente, o `null` si el servidor no tiene ([ADR-0041](decisiones/ADR-0041-entrada-con-google.md)). | — | `ConfiguracionGooglePublica` |
| `POST` | `/api/v1/auth/google/ingreso` | pública (sin sesión) | Entra con la cuenta de Google con que se creó el negocio. Responde como `login` (token y cookie). 400 si la credencial llega vacía o pasa de 4096 caracteres (sin `codigo`); 401 `CREDENCIAL_GOOGLE` (credencial que no sirve, o sin ID de cliente), 401 `SIN_AUTORIDAD_GOOGLE` (el correo no es de Gmail ni de Workspace), 401 `CUENTA_NO_USABLE` (inactiva o bloqueada, sin decir cuál); 404 `SIN_CUENTA` con `correo` y `nombre`; 409 `CUENTA_CON_CLAVE` (el correo tiene una cuenta que no se creó con Google). | cuerpo `SolicitudIngresoGoogle` | `RespuestaLogin` |
| `POST` | `/api/v1/auth/registro/google` | pública (sin sesión) | Registra el negocio con Google: el correo sale de la credencial y no hay contraseña. Responde **201** como `registro` y vincula la cuenta de Google. Los mismos 400, 429 y 409 de documento que `registro`, y además 400 si la credencial llega vacía o pasa de 4096 caracteres; 401 `CREDENCIAL_GOOGLE` o `SIN_AUTORIDAD_GOOGLE`; si el correo ya tiene cuenta, 409 `CUENTA_CON_CLAVE`. | cuerpo `SolicitudRegistroGoogle` | `RespuestaLogin` |

Los errores propios de Google no se distinguen por `type` sino por la propiedad `codigo` del `ProblemDetail`.

### `/api/v1` (PinControlador)

El PIN con el que el administrador autoriza en la caja (ADR-0032).

| Método | Ruta | Rol | Qué hace | Entrada | Respuesta |
|---|---|---|---|---|---|
| `PUT` | `/api/v1/perfil/pin` | ADMINISTRADOR | Fija el PIN de autorización del administrador (primera vez) o lo cambia (enviando el actual). El PIN tiene de 4 a 6 dígitos (ADR-0032). | cuerpo `SolicitudPin` | sin cuerpo |
| `GET` | `/api/v1/perfil/pin` | ADMINISTRADOR | Dice si el administrador ya tiene PIN. Nunca devuelve el PIN. | — | `EstadoPin` |
| `GET` | `/api/v1/caja/administradores` | ADMINISTRADOR, VENDEDOR | Los administradores de la empresa que pueden autorizar con su PIN, para el diálogo de autorización de la caja. | — | `List<AdministradorParaAutorizar>` |

### `/api/v1/empresa/prueba` (PruebaControlador)

El contador de la prueba gratuita (RF-73).

| Método | Ruta | Rol | Qué hace | Entrada | Respuesta |
|---|---|---|---|---|---|
| `GET` | `/api/v1/empresa/prueba` | ADMINISTRADOR, VENDEDOR | Estado de la prueba gratuita de la empresa: `estado`, `venceEn` (ISO-8601 con -05:00) y `segundosRestantes`. La pregunta el contador del encabezado cada 5 minutos y **no renueva la sesión**. | — | `EstadoDePrueba` |

## Plataforma (super administrador)

### `/api/v1/plataforma/empresas` (PlataformaControlador)

El ciclo de vida de las empresas, para el super administrador (RF-01 a RF-03).

| Método | Ruta | Rol | Qué hace | Entrada | Respuesta |
|---|---|---|---|---|---|
| `GET` | `/api/v1/plataforma/empresas` | SUPER_ADMIN | Lista las empresas de la plataforma con su estado y su suscripción. | — | `List<EmpresaEnPlataforma>` |
| `GET` | `/api/v1/plataforma/empresas/{empresaId}` | SUPER_ADMIN | Detalle de una empresa. | ruta `{empresaId}` | `EmpresaEnPlataforma` |
| `POST` | `/api/v1/plataforma/empresas` | SUPER_ADMIN | Da de alta una empresa (RF-01): crea la empresa, su suscripción de prueba (30 días calendario desde mañana, ADR-0031), su configuración, los medios de pago, el cliente «Consumidor final», el proveedor «Sin proveedor», la categoría «Sin categoría» y su primer administrador (con clave inicial que debe cambiar). 409 si el NIT o el correo ya existen. | cuerpo `SolicitudAltaEmpresa` | `EmpresaEnPlataforma` |
| `POST` | `/api/v1/plataforma/empresas/{empresaId}/activar` | SUPER_ADMIN | Activa una empresa (RF-02). El cuerpo y sus dos datos son opcionales. Con `plan`, la empresa queda con ese plan en la misma operación (y el cambio va a la bitácora); sin `plan`, conserva el guardado. La solicitud del cliente se limpia solo si pedía el plan con el que queda; si pedía otro, sigue pendiente. Con la empresa ya activa no cambia nada, tampoco el plan. 404 si la empresa no existe, o si no está ya activa, llega un `plan` y no tiene suscripción; 400 si el plan no es uno de los tres. | cuerpo `SolicitudActivacion` (opcional); ruta `{empresaId}` | `EmpresaEnPlataforma` |
| `PUT` | `/api/v1/plataforma/empresas/{empresaId}/identidad` | SUPER_ADMIN | Cambia el tipo de documento, el NIT o CC y la razón social de una empresa: lo único que el administrador de la empresa no puede cambiar. Cada campo cambiado queda en `auditoria_plataforma`. | cuerpo `SolicitudIdentidad`; ruta `{empresaId}` | `EmpresaEnPlataforma` |
| `GET` | `/api/v1/plataforma/empresas/{empresaId}/usuarios` | SUPER_ADMIN | Los usuarios de la empresa y cuáles no pueden entrar hoy (bloqueados o inactivos). | ruta `{empresaId}` | `List<UsuarioEnPlataforma>` |
| `POST` | `/api/v1/plataforma/empresas/{empresaId}/usuarios/{usuarioId}/desbloquear` | SUPER_ADMIN | Levanta el bloqueo por intentos fallidos de un usuario de esa empresa (ADR-0028). | ruta `{empresaId}`; ruta `{usuarioId}` | sin cuerpo |
| `POST` | `/api/v1/plataforma/empresas/{empresaId}/desactivar` | SUPER_ADMIN | Desactiva una empresa: queda en modo consulta (se lee todo, no se escribe). | cuerpo `SolicitudCambioEstado`; ruta `{empresaId}` | `EmpresaEnPlataforma` |
| `PUT` | `/api/v1/plataforma/empresas/{empresaId}/plan` | SUPER_ADMIN | Cambia el plan guardado de la empresa y atiende su solicitud (la limpia). El motivo es opcional (hasta 200 caracteres) y va a la bitácora solo si el plan cambió. Vale también durante la prueba; ahí, poner justo el plan que el cliente pidió conserva la solicitud hasta activar, y mandar el plan guardado la descarta. 404 si la empresa no existe, 400 si el plan no es uno de los tres. | cuerpo `SolicitudCambioPlan`; ruta `{empresaId}` | `EmpresaEnPlataforma` |

### `/api/v1/plataforma/tributario` (TributarioControlador)

Los datos tributarios de alcance nacional (RF-05).

| Método | Ruta | Rol | Qué hace | Entrada | Respuesta |
|---|---|---|---|---|---|
| `GET` | `/api/v1/plataforma/tributario/uvt` | SUPER_ADMIN | Valores de la UVT por año. | — | `List<ValorUvt>` |
| `GET` | `/api/v1/plataforma/tributario/alerta-uvt` | SUPER_ADMIN | Aviso de que falta la UVT del año que viene o la del que corre. | — | `AlertaUvt` |
| `PUT` | `/api/v1/plataforma/tributario/uvt/{anio}` | SUPER_ADMIN | Fija el valor de la UVT de un año. | cuerpo `SolicitudValorUvt`; ruta `{anio}` | `ValorUvt` |
| `GET` | `/api/v1/plataforma/tributario/impuestos` | SUPER_ADMIN | Catálogo nacional de tipos de impuesto (`tipos_impuesto`). | — | `List<TipoImpuestoNacional>` |
| `PUT` | `/api/v1/plataforma/tributario/impuestos/{codigo}` | SUPER_ADMIN | Cambia la tarifa, el umbral y el fundamento de un tipo de impuesto. | cuerpo `SolicitudTipoImpuesto`; ruta `{codigo}` | `TipoImpuestoNacional` |

## Catálogo público (sin sesión)

### `/api/v1/publico/catalogos` (VitrinaControlador)

El catálogo con código QR visto por quien tiene el enlace (plan Pro). Son las **únicas rutas de lectura que se abren sin sesión**: la clave del enlace (32 caracteres de `[A-Za-z0-9_-]`, que el administrador enciende y cambia en `/empresa/catalogo-publico`) es la única credencial y la única fuente de la empresa; ninguna de estas rutas lee la sesión, y con la sesión de otro negocio se ve exactamente lo mismo. Rol: ninguno.

**La puerta.** Cada ruta hace, en este orden: (1) valida la forma de la clave sin tocar la base; (2) resuelve la clave con una sola consulta (empresa y suscripción); (3) solo entonces valida `pagina`, `busqueda`, `categoria` y el identificador del producto. Responde «no disponible» si la forma no es válida o la clave no existe, si el catálogo está apagado, si la empresa está `DESACTIVADA` o en modo consulta (prueba vencida), o si el plan que rige hoy no incluye `CATALOGO_QR` (Pro con la prueba vigente; si no, el plan guardado).

**Un solo 404.** Todos los 404 de estas rutas (la puerta, un producto ajeno, inactivo, inexistente o con un identificador que no es número, un producto sin miniatura guardada, un negocio sin logo, un archivo que se perdió del disco) son el mismo `ProblemDetail` de título «Catálogo no disponible» y detalle «Este catálogo no está disponible.», idéntico byte a byte, sin repetir la clave ni la ruta (`instance` es `about:blank`). Un 400 solo sale después de la puerta, con un texto fijo.

**Cabeceras.** Todas las respuestas, también las de error, las imágenes y el 401 de un `POST`, llevan `Cache-Control: no-store`, `Referrer-Policy: no-referrer` y `X-Robots-Tag: noindex` (`CabecerasPublicas`, un filtro que corre antes de la cadena de seguridad).

| Método | Ruta | Rol | Qué hace | Entrada | Respuesta |
|---|---|---|---|---|---|
| `GET` | `/api/v1/publico/catalogos/{clave}` | ninguno | El nombre del negocio (comercial o, si falta, la razón social), si tiene logo y las categorías con al menos un producto activo. | ruta `clave` | `Vitrina` |
| `GET` | `/api/v1/publico/catalogos/{clave}/productos` | ninguno | Una página de 24 productos activos del negocio, por nombre y luego por `productoId`. `busqueda` (hasta 60 caracteres, si pasa es 400) compara **solo con el nombre**: no busca por código, SKU ni código de barras. `categoria` y `pagina` (desde 0) son enteros no negativos; si no, 400. Una página pasada la última devuelve `elementos: []`. El tamaño es fijo y no es parámetro. `precio` es el total de contado con impuestos incluidos (IVA o INC), y es `null` sin regla de margen o con la tributación sin configurar; `disponible` es existencia mayor que cero. | ruta `clave`; query `busqueda`?, `categoria`?, `pagina`? | `PaginaDeVitrina` |
| `GET` | `/api/v1/publico/catalogos/{clave}/productos/{productoId}/imagen` | ninguno | La miniatura guardada de la imagen principal del producto (nunca se genera al vuelo). | ruta `clave`, `productoId` | bytes de la imagen |
| `GET` | `/api/v1/publico/catalogos/{clave}/logo` | ninguno | El logo del negocio. | ruta `clave` | bytes de la imagen |

Cada petición cuesta la consulta de la puerta más, como mucho, dos propias (el logo, ninguna), sin importar cuántos productos haya (una prueba con base lo comprueba). Todavía no hay límite de peticiones por IP: hoy SGIP corre solo en local, y se agrega con el despliegue en internet.

## Mi empresa y usuarios

### `/api/v1/empresa` (EmpresaControlador)

Los datos de contacto de la empresa, editados por su administrador.

| Método | Ruta | Rol | Qué hace | Entrada | Respuesta |
|---|---|---|---|---|---|
| `PUT` | `/api/v1/empresa` | ADMINISTRADOR | El administrador edita los cinco datos de contacto de su empresa (`nombreComercial`, `direccion`, `ciudad`, `telefono`, `correoContacto`); es una sustitución completa (lo que no llega queda vacío). Cualquier otro campo (NIT, razón social…) da 400 `urn:sgip:campo-no-permitido`. | cuerpo `SolicitudDatosEmpresa` | `EmpresaResumen` |
| `POST` | `/api/v1/empresa/plan/solicitud` | ADMINISTRADOR | El administrador pide un plan para su empresa; no lo cambia, deja la solicitud a la vista de la plataforma. Una segunda solicitud reemplaza la anterior. Con la empresa en prueba, vigente o vencida, puede pedir cualquiera de los tres, también el guardado. 204 sin cuerpo; 400 si el plan no existe o si, fuera de la prueba, ya es el que tiene. | cuerpo `SolicitudPlan` | sin cuerpo (204) |

### `/api/v1/empresa/catalogo-publico` (CatalogoPublicoControlador)

El catálogo con código QR de la empresa de la sesión (plan Pro), visto por su administrador. Las tres rutas responden 200 con el mismo cuerpo, `EstadoCatalogo` `{ activo, clave }`; `clave` es `null` si nunca se encendió, y apagar la conserva. Las rutas que sirven el catálogo a quien no tiene sesión están en el [catálogo público](#catálogo-público-sin-sesión).

| Método | Ruta | Rol | Qué hace | Entrada | Respuesta |
|---|---|---|---|---|---|
| `GET` | `/api/v1/empresa/catalogo-publico` | ADMINISTRADOR | El estado: si está publicado y la clave del enlace. | — | `EstadoCatalogo` |
| `PUT` | `/api/v1/empresa/catalogo-publico` | ADMINISTRADOR | Enciende o apaga. Encender exige el plan (403 `PLAN_NO_INCLUYE` sin Pro) y crea la clave si falta; volver a encender la conserva. Apagar no exige el plan. Sin `activo` da 400. | cuerpo `SolicitudCatalogoPublico` `{ activo: boolean }` | `EstadoCatalogo` |
| `POST` | `/api/v1/empresa/catalogo-publico/clave` | ADMINISTRADOR | Cambia la clave: el enlace anterior deja de funcionar. Exige el plan (403 `PLAN_NO_INCLUYE`). No cambia si está publicado o no. 409 si tres claves seguidas chocan (casi imposible; repetir lo resuelve). | — | `EstadoCatalogo` |

### `/api/v1/empresa/tributacion` (ConfiguracionTributariaControlador)

Lo que la empresa decide sobre sus impuestos (ADR-0016, ADR-0024, ADR-0038). `clase` vale `IVA` o `INC`; las reglas de la empresa sirven para los dos.

| Método | Ruta | Rol | Qué hace | Entrada | Respuesta |
|---|---|---|---|---|---|
| `GET` | `/api/v1/empresa/tributacion` | ADMINISTRADOR | La configuración tributaria de la empresa (responsable de IVA, responsable del impuesto al consumo, exclusión por umbral, retenciones, ICA, envíos, vigencia de cotización). | — | `ConfiguracionTributaria` |
| `PUT` | `/api/v1/empresa/tributacion` | ADMINISTRADOR | Fija la configuración entera y la deja completa. `responsableInc` es opcional: si no viene, se conserva el valor guardado (ADR-0038). | cuerpo `SolicitudConfiguracionTributaria` | `ConfiguracionTributaria` |
| `GET` | `/api/v1/empresa/tributacion/impuestos` | ADMINISTRADOR | El catálogo nacional de impuestos, solo lectura; incluye `INC_8` con `clase` = `INC`. | — | `List<TipoImpuestoNacional>` |
| `GET` | `/api/v1/empresa/tributacion/reglas` | ADMINISTRADOR | Las reglas de IVA de la empresa (por producto o categoría). | — | `List<ReglaDeIva>` |
| `POST` | `/api/v1/empresa/tributacion/reglas` | ADMINISTRADOR | Crea una regla de IVA. 409 si ya hay una del mismo alcance con vigencia solapada. | cuerpo `SolicitudReglaIva` | `ReglaDeIva` |
| `POST` | `/api/v1/empresa/tributacion/reglas/{reglaId}/cerrar` | ADMINISTRADOR | Cierra la vigencia de una regla (no la borra). Parámetro `hasta`. | ruta `{reglaId}`; query `hasta`? | `ReglaDeIva` |

### `/api/v1/usuarios` (UsuarioControlador)

Los usuarios del propio negocio (RF-12).

| Método | Ruta | Rol | Qué hace | Entrada | Respuesta |
|---|---|---|---|---|---|
| `GET` | `/api/v1/usuarios` | ADMINISTRADOR | Usuarios de la empresa, activos y desactivados. | — | `List<UsuarioDeEmpresa>` |
| `GET` | `/api/v1/usuarios/{usuarioId}` | ADMINISTRADOR | Un usuario de la empresa. | ruta `{usuarioId}` | `UsuarioDeEmpresa` |
| `POST` | `/api/v1/usuarios` | ADMINISTRADOR | Crea un usuario con una clave inicial que deberá cambiar. 409 si el correo ya está en la plataforma; 403 si el rol no le toca asignar. | cuerpo `SolicitudUsuario` | `UsuarioDeEmpresa` |
| `PUT` | `/api/v1/usuarios/{usuarioId}` | ADMINISTRADOR | Edita nombre y rol de un usuario. 409 si dejaría a la empresa sin administrador. | cuerpo `SolicitudEdicionUsuario`; ruta `{usuarioId}` | `UsuarioDeEmpresa` |
| `POST` | `/api/v1/usuarios/{usuarioId}/desactivar` | ADMINISTRADOR | Desactiva un usuario (no se borra). 409 si es el último administrador. | ruta `{usuarioId}` | `UsuarioDeEmpresa` |
| `POST` | `/api/v1/usuarios/{usuarioId}/activar` | ADMINISTRADOR | Reactiva un usuario. | ruta `{usuarioId}` | `UsuarioDeEmpresa` |
| `POST` | `/api/v1/usuarios/{usuarioId}/desbloquear` | ADMINISTRADOR | Levanta el bloqueo por intentos fallidos. | ruta `{usuarioId}` | sin cuerpo |

### `/api/v1` (MediosPagoControlador)

Los medios de pago de la empresa (RF-43).

| Método | Ruta | Rol | Qué hace | Entrada | Respuesta |
|---|---|---|---|---|---|
| `GET` | `/api/v1/caja/medios-pago` | ADMINISTRADOR, VENDEDOR | Medios de pago activos, para cobrar (administrador y vendedor). | — | `List<MedioDePago>` |
| `GET` | `/api/v1/medios-pago` | ADMINISTRADOR | Todos los medios de pago de la empresa, activos o no. | — | `List<MedioDePago>` |
| `POST` | `/api/v1/medios-pago` | ADMINISTRADOR | Crea un medio de pago. El medio de sistema (saldo a favor) no se crea ni se toca (400). | cuerpo `SolicitudMedioPago` | `MedioDePago` |
| `PATCH` | `/api/v1/medios-pago/{medioId}` | ADMINISTRADOR | Activa o desactiva un medio. 409 si dejaría a la empresa sin medios activos. | cuerpo `SolicitudActivoMedioPago`; ruta `{medioId}` | `MedioDePago` |

## Catálogo

### `/api/v1/productos` (ProductoControlador)

| Método | Ruta | Rol | Qué hace | Entrada | Respuesta |
|---|---|---|---|---|---|
| `GET` | `/api/v1/productos` | cualquier usuario de empresa | Lista corta del catálogo con precios para los buscadores (compras, impuestos, inventario); la pantalla P-03 usa `/productos/lista`. Filtros opcionales: `busqueda`, `categoria`, `proveedor`, `estado`, `limite`. Lee de la vista `v_precios_producto`; el cliente no ve costos. | query `busqueda`?, `categoria`?, `proveedor`?, `estado`?, `limite`? | `List<VistaDeProducto>` |
| `GET` | `/api/v1/productos/lista` | cualquier usuario de empresa | Página del catálogo (RF-16), ordenada por `nombre` y `productoId`; el total es el de los filtros aplicados. Mismos filtros que la lista corta (`busqueda`, `categoria`, `proveedor`, `estado`) más `pagina` (desde 0, por omisión 0) y `tamano` (1 a 100, por omisión 25). Fuera de rango responde 400 («El tamaño de página va de 1 a 100.», «La página no puede ser negativa.»): a diferencia de clientes y cotizaciones, que recortan el valor, aquí se rechaza. El vendedor recibe elementos sin costo (`ProductoParaVenta`). | query `busqueda`?, `categoria`?, `proveedor`?, `estado`?, `pagina`?, `tamano`? | `PaginaDeProductos` |
| `GET` | `/api/v1/productos/{productoId}` | cualquier usuario de empresa | Un producto con sus precios (P-04). | ruta `{productoId}` | `VistaDeProducto` |
| `GET` | `/api/v1/productos/barras/{codigoBarras}` | cualquier usuario de empresa | Un producto por su código de barras (P-10). | ruta `{codigoBarras}` | `VistaDeProducto` |
| `POST` | `/api/v1/productos` | ADMINISTRADOR | Crea un producto (P-05). El cuerpo trae `contado` y, opcional, `credito` (`SolicitudPrecio`: el porcentaje de ganancia o el precio, ADR-0025). Admin. | cuerpo `SolicitudProducto` | `ProductoEnCatalogo` |
| `PUT` | `/api/v1/productos/{productoId}` | ADMINISTRADOR | Edita un producto (RF-15). Lleva la `version`: 409 de tipo `urn:sgip:producto-cambio` si alguien lo cambió mientras se editaba. | cuerpo `SolicitudEdicionProducto`; ruta `{productoId}` | `ProductoEnCatalogo` |

### `/api/v1/categorias` (CategoriaControlador)

Ningún método recibe la empresa.

| Método | Ruta | Rol | Qué hace | Entrada | Respuesta |
|---|---|---|---|---|---|
| `GET` | `/api/v1/categorias` | cualquier usuario de empresa | Categorías de la empresa; cualquier usuario de la empresa las consulta. | — | `List<CategoriaResumen>` |
| `GET` | `/api/v1/categorias/{categoriaId}` | cualquier usuario de empresa | Una categoría. | ruta `{categoriaId}` | `CategoriaResumen` |
| `POST` | `/api/v1/categorias` | ADMINISTRADOR | Crea una categoría (RF-19). 409 si el nombre se repite. | cuerpo `SolicitudCategoria` | `CategoriaResumen` |
| `PUT` | `/api/v1/categorias/{categoriaId}` | ADMINISTRADOR | Edita una categoría (P-17). | cuerpo `SolicitudCategoria`; ruta `{categoriaId}` | `CategoriaResumen` |
| `POST` | `/api/v1/categorias/{categoriaId}/desactivar` | ADMINISTRADOR | Desactiva una categoría (no se borra). 409 si tiene productos activos. | ruta `{categoriaId}` | `CategoriaResumen` |

### `/api/v1` (ImagenControlador)

| Método | Ruta | Rol | Qué hace | Entrada | Respuesta |
|---|---|---|---|---|---|
| `GET` | `/api/v1/productos/{productoId}/imagenes` | cualquier usuario de empresa | Imágenes de un producto. | ruta `{productoId}` | `List<ImagenResumen>` |
| `POST` | `/api/v1/productos/{productoId}/imagenes` | ADMINISTRADOR | Sube una imagen (multipart, campo `archivo`); se normaliza y se guarda con su miniatura (ADR-0017). 413 si es demasiado grande. | ruta `{productoId}`; multipart `archivo` | `ImagenResumen` |
| `DELETE` | `/api/v1/imagenes/{imagenId}` | ADMINISTRADOR | Elimina una imagen del producto. | ruta `{imagenId}` | sin cuerpo |
| `POST` | `/api/v1/imagenes/{imagenId}/principal` | ADMINISTRADOR | Marca una imagen como la principal del producto. | ruta `{imagenId}` | `ImagenResumen` |
| `GET` | `/api/v1/productos/{productoId}/imagen` | cualquier usuario de empresa | Sirve el archivo de la imagen principal de un producto. Binario; hay que mandar el token (por eso el front la trae con `fetch`). | ruta `{productoId}` | archivo binario |
| `GET` | `/api/v1/imagenes/{imagenId}` | cualquier usuario de empresa | Sirve el archivo de una imagen. Binario. | ruta `{imagenId}` | archivo binario |
| `GET` | `/api/v1/imagenes/{imagenId}/miniatura` | cualquier usuario de empresa | La versión pequeña de una imagen, para el catálogo. Binario. | ruta `{imagenId}` | archivo binario |
| `GET` | `/api/v1/empresa` | cualquier usuario de empresa | Datos de la empresa de la sesión: `id`, `nit`, `razonSocial`, `tipoDocumento`, `nombreComercial`, `direccion`, `ciudad`, `telefono`, `correoContacto`, `logoUrl` y `plan`: el plan contratado, de **solo lectura** (viene de la suscripción de la empresa; `null` si no tiene). Solo esta ruta lo informa: el `PUT`, la subida del logo y los documentos lo dejan en `null`. Trae además `miPlan` (`MiPlan`). Cualquier rol de empresa. | — | `EmpresaResumen` |
| `POST` | `/api/v1/empresa/logo` | ADMINISTRADOR | Sube el logo de la empresa (multipart, `archivo`), normalizado a 400 px. **El logo se guarda, se sirve y se imprime: `recibo.pdf` y el PDF de la cotización lo llevan arriba cuando la empresa tiene uno (RF-64); sin logo salen como antes.** | multipart `archivo` | `EmpresaResumen` |
| `GET` | `/api/v1/empresa/logo` | cualquier usuario de empresa | Sirve el logo de la empresa. Binario. | — | archivo binario |

### `/api/v1/proveedores` (ProveedorControlador)

Pantalla P-06.

| Método | Ruta | Rol | Qué hace | Entrada | Respuesta |
|---|---|---|---|---|---|
| `GET` | `/api/v1/proveedores` | ADMINISTRADOR | Proveedores de la empresa. | — | `List<ProveedorResumen>` |
| `GET` | `/api/v1/proveedores/{proveedorId}` | ADMINISTRADOR | Un proveedor. | ruta `{proveedorId}` | `ProveedorResumen` |
| `POST` | `/api/v1/proveedores` | ADMINISTRADOR | Crea un proveedor. 409 si el NIT se repite en la empresa. | cuerpo `SolicitudProveedor` | `ProveedorResumen` |

## Precios

### `/api/v1/precios/reglas` (PreciosControlador)

Las reglas de ganancia de la empresa (RF-30, RF-32).

| Método | Ruta | Rol | Qué hace | Entrada | Respuesta |
|---|---|---|---|---|---|
| `GET` | `/api/v1/precios/reglas` | ADMINISTRADOR | Reglas de ganancia, ordenadas como el motor las elige. | — | `List<ReglaDeMargen>` |
| `GET` | `/api/v1/precios/reglas/{reglaId}` | ADMINISTRADOR | Una regla de ganancia. | ruta `{reglaId}` | `ReglaDeMargen` |
| `GET` | `/api/v1/precios/reglas/alcance` | ADMINISTRADOR | Cuántas referencias alcanzaría una regla de ese ámbito (`categoria`, `proveedor`), para avisar antes de crearla. | query `categoria`?, `proveedor`? | `Alcance` |
| `POST` | `/api/v1/precios/reglas/simulacion` | ADMINISTRADOR | Qué referencias cambiarían de tratamiento tributario si se aplicara la regla (cruce del umbral, ADR-0021). No guarda nada. | cuerpo `SolicitudReglaMargen` | `List<CruceDeUmbral>` |
| `POST` | `/api/v1/precios/reglas` | ADMINISTRADOR | Crea una regla de ganancia con vigencia. 409 si ya hay una del mismo alcance con vigencia solapada. | cuerpo `SolicitudReglaMargen` | `ReglaDeMargen` |
| `PUT` | `/api/v1/precios/reglas/{reglaId}` | ADMINISTRADOR | Corrige la fórmula, el factor y la vigencia de una regla. | cuerpo `SolicitudReglaMargen`; ruta `{reglaId}` | `ReglaDeMargen` |
| `POST` | `/api/v1/precios/reglas/{reglaId}/reemplazar` | ADMINISTRADOR | Reemplaza una regla vigente: cierra la vieja el día anterior y abre la nueva. | cuerpo `SolicitudReglaMargen`; ruta `{reglaId}` | `ReglaDeMargen` |
| `POST` | `/api/v1/precios/reglas/{reglaId}/cerrar` | ADMINISTRADOR | Cierra la vigencia de una regla (`hasta`); no la borra, para que una venta antigua se explique con su regla. | ruta `{reglaId}`; query `hasta`? | `ReglaDeMargen` |

## Importación de listas de precios

### `/api/v1/importaciones` (ImportacionControlador)

Importación de listas de precios (RF-24, RF-26, RF-27).

| Método | Ruta | Rol | Qué hace | Entrada | Respuesta |
|---|---|---|---|---|---|
| `POST` | `/api/v1/importaciones` | ADMINISTRADOR | Sube una lista de precios (multipart: `proveedor` y `archivo`), la lee, la valida y la deja registrada **sin aplicar**. Devuelve el resumen con la muestra para la vista previa. | multipart `proveedor` y `archivo` | `ResumenCarga` |
| `GET` | `/api/v1/importaciones/plantilla` | ADMINISTRADOR | Descarga un .xlsx de plantilla con los productos activos del proveedor y su costo actual (`proveedorId`). | query `proveedorId` | sin cuerpo |
| `GET` | `/api/v1/importaciones/{cargaId}` | ADMINISTRADOR | Resumen de una carga con su muestra de filas. | ruta `{cargaId}` | `ResumenCarga` |
| `POST` | `/api/v1/importaciones/{cargaId}/rechazar` | ADMINISTRADOR | Descarta una carga validada sin aplicarla. | ruta `{cargaId}` | `ResumenCarga` |
| `POST` | `/api/v1/importaciones/{cargaId}/aplicar` | ADMINISTRADOR | Aplica los costos aceptados de una carga validada (RF-27): cierra el costo vigente, abre el nuevo y recalcula los precios. 409 si la carga no está VALIDADA. | ruta `{cargaId}` | `ResumenCarga` |

## Inventario y compras

### `/api/v1/inventario` (InventarioControlador)

El inventario de la propia empresa (RF-48, RF-49).

| Método | Ruta | Rol | Qué hace | Entrada | Respuesta |
|---|---|---|---|---|---|
| `GET` | `/api/v1/inventario/productos/{productoId}/movimientos` | ADMINISTRADOR | El kárdex de un producto, del movimiento más reciente al más antiguo (`limite`). | ruta `{productoId}`; query `limite`? | `List<MovimientoDeInventario>` |
| `GET` | `/api/v1/inventario/movimientos` | ADMINISTRADOR | Los últimos movimientos de la empresa (`limite`). | query `limite`? | `List<MovimientoDeInventario>` |
| `GET` | `/api/v1/inventario/productos/{productoId}/cuadre` | ADMINISTRADOR | Compara la existencia del producto con la suma de sus movimientos (RF-49). | ruta `{productoId}` | `CuadreDeInventario` |
| `POST` | `/api/v1/inventario/ingresos` | ADMINISTRADOR | Registra un ingreso de mercancía (RF-48). La cantidad debe ser mayor que cero. | cuerpo `SolicitudIngreso` | `MovimientoDeInventario` |
| `POST` | `/api/v1/inventario/ajustes` | ADMINISTRADOR | Ajusta la existencia al conteo físico (RF-49). 200 con el movimiento, o 204 si el conteo coincidía. | cuerpo `SolicitudAjuste` | `MovimientoDeInventario` |

### `/api/v1/compras/ordenes` (ComprasControlador)

Órdenes de compra y recepciones (RF-22, RF-23).

| Método | Ruta | Rol | Qué hace | Entrada | Respuesta |
|---|---|---|---|---|---|
| `GET` | `/api/v1/compras/ordenes` | ADMINISTRADOR | Órdenes de compra, de la más reciente a la más antigua (`estado`, `limite`). | query `estado`?, `limite`? | `List<OrdenDeCompra>` |
| `GET` | `/api/v1/compras/ordenes/{ordenId}` | ADMINISTRADOR | Una orden con sus líneas. | ruta `{ordenId}` | `OrdenDeCompra` |
| `POST` | `/api/v1/compras/ordenes` | ADMINISTRADOR | Registra una orden de compra a un proveedor (RF-22). | cuerpo `SolicitudOrdenCompra` | `OrdenDeCompra` |
| `POST` | `/api/v1/compras/ordenes/{ordenId}/recepciones` | ADMINISTRADOR | Registra la recepción de mercancía contra una orden (RF-23): genera ingresos al kárdex y avanza el estado a PARCIAL o RECIBIDA. | cuerpo `SolicitudRecepcion`; ruta `{ordenId}` | `OrdenDeCompra` |

## Cotizaciones

### `/api/v1/cotizaciones` (CotizacionesControlador)

Las cotizaciones (RF-37).

| Método | Ruta | Rol | Qué hace | Entrada | Respuesta |
|---|---|---|---|---|---|
| `POST` | `/api/v1/cotizaciones` | ADMINISTRADOR, VENDEDOR | Crea una cotización con los precios de hoy, congelados (RF-37). 201. No necesita turno abierto. | cuerpo `SolicitudCotizacion` | `CotizacionDetalle` |
| `GET` | `/api/v1/cotizaciones` | ADMINISTRADOR, VENDEDOR | Lista paginada, la más reciente primero. Filtros `estado` y `q` (número, o nombre o documento del cliente). | query `estado`?, `q`?, `pagina`?, `tamano`? | `PaginaDeCotizaciones` |
| `GET` | `/api/v1/cotizaciones/{id}` | ADMINISTRADOR, VENDEDOR | La cotización con sus líneas. Una vencida trae además el precio de hoy de cada línea. | ruta `{id}` | `CotizacionDetalle` |
| `GET` | `/api/v1/cotizaciones/numero/{numero}` | ADMINISTRADOR, VENDEDOR | Lo mismo, por número escrito como sea (`12`, `cot-12`, `COT-00000012`). | ruta `{numero}` | `CotizacionDetalle` |
| `GET` | `/api/v1/cotizaciones/{id}/pdf` | ADMINISTRADOR, VENDEDOR | La cotización en PDF carta (RF-39), adjunto `cotizacion-COT-00000012.pdf`. Lleva el logo actual de la empresa si lo tiene (RF-64). También se descarga en modo consulta. | ruta `{id}` | archivo binario |
| `POST` | `/api/v1/cotizaciones/{id}/anulacion` | ADMINISTRADOR, VENDEDOR | Anula una cotización vigente o vencida, con un motivo. La anula el administrador o quien la creó. 409 si ya está anulada o convertida. | cuerpo `SolicitudAnulacion`; ruta `{id}` | `CotizacionDetalle` |

## Caja

### `/api/v1/caja/turnos` (TurnosControlador)

El turno de caja (RF-45): abrirlo, consultar el del usuario en sesión, ver su resumen, cerrarlo con el efectivo contado y listar los turnos.

| Método | Ruta | Rol | Qué hace | Entrada | Respuesta |
|---|---|---|---|---|---|
| `POST` | `/api/v1/caja/turnos` | ADMINISTRADOR, VENDEDOR | Abre el turno del usuario con su base de efectivo. 409 si ya tiene uno abierto. | cuerpo `SolicitudApertura` | `Turno` |
| `GET` | `/api/v1/caja/turnos/actual` | ADMINISTRADOR, VENDEDOR | El turno abierto del usuario. 204 si no tiene. | — | `Turno` |
| `GET` | `/api/v1/caja/turnos/actual/resumen` | ADMINISTRADOR, VENDEDOR | Resumen del turno abierto con el efectivo esperado en este momento. 404 si no hay turno. | — | `ResumenDeTurno` |
| `POST` | `/api/v1/caja/turnos/actual/cierre` | ADMINISTRADOR, VENDEDOR | Cierra el turno con el efectivo contado y calcula la diferencia. 400 si hay diferencia sin explicar; 409 si no hay turno abierto. Funciona aunque la empresa esté en modo consulta. | cuerpo `SolicitudCierre` | `ResumenDeTurno` |
| `GET` | `/api/v1/caja/turnos` | ADMINISTRADOR, VENDEDOR | Turnos entre `desde` y `hasta` (aaaa-mm-dd). El administrador ve los de toda la empresa; el vendedor solo los suyos. | query `desde`, `hasta` | `List<ResumenDeTurno>` |

### `/api/v1/caja/productos` (CajaProductosControlador)

Buscar productos desde la caja (RF-31, RF-32): una sola ruta con dos formas.

| Método | Ruta | Rol | Qué hace | Entrada | Respuesta |
|---|---|---|---|---|---|
| `GET` | `/api/v1/caja/productos` | ADMINISTRADOR, VENDEDOR | Busca productos para la caja: `?codigo=` (código de barras o interno; 404 si no existe) o `?q=` (hasta 20 coincidencias; con `q` vacío o en blanco, los primeros 12 productos vendibles por nombre, para empezar a vender sin escribir; `limite` los acorta o los alarga hasta 20). Una sola de las dos (400); `?q=` vacío cuenta como presente. Nunca devuelve costo ni margen. | query `codigo`?, `q`?, `limite`? | `ProductoParaCaja` o lista de ellos |

### `/api/v1/caja/clientes` (ClientesControlador)

Los clientes de la caja (RF-66): buscar por documento, crear y editar.

| Método | Ruta | Rol | Qué hace | Entrada | Respuesta |
|---|---|---|---|---|---|
| `GET` | `/api/v1/caja/clientes` | ADMINISTRADOR, VENDEDOR | El cliente por `tipo` e `identificacion` de documento. 404 si la empresa no lo tiene. | query `tipo`, `identificacion` | `Cliente` |
| `GET` | `/api/v1/caja/clientes/lista` | ADMINISTRADOR, VENDEDOR | Lista paginada de clientes con su saldo a favor (`buscar`, `pagina`, `tamano`). | query `buscar`?, `pagina`?, `tamano`? | `PaginaDeClientes` |
| `POST` | `/api/v1/caja/clientes` | ADMINISTRADOR, VENDEDOR | Crea un cliente (RF-66). Exige el consentimiento de datos y la ciudad cuando corresponde. | cuerpo `SolicitudCliente` | `Cliente` |
| `PUT` | `/api/v1/caja/clientes/{id}` | ADMINISTRADOR, VENDEDOR | Edita un cliente. 409 con el Consumidor final. | cuerpo `SolicitudCliente`; ruta `{id}` | `Cliente` |

### `/api/v1/caja/ventas` (VentasControlador)

Las ventas del mostrador.

| Método | Ruta | Rol | Qué hace | Entrada | Respuesta |
|---|---|---|---|---|---|
| `POST` | `/api/v1/caja/ventas` | ADMINISTRADOR, VENDEDOR | Registra una venta (RF-41). El servidor calcula los precios; el cliente nunca los envía. 201 con la venta nueva, o 200 con la misma si la `claveIdempotencia` ya la había registrado. Los pagos, el descuento de toda la compra, las ventas sin existencia, el encargo, el domicilio y la cotización cargada van en el cuerpo (un domicilio admite al Consumidor final, sin `clienteId`: es un domicilio sin factura y se entrega a nombre de quien recibe; un cliente identificado debe tener nombre e identificación; el teléfono, la dirección, la ciudad y quién recibe son los del domicilio de la venta, no los de la ficha del cliente); lo que requiere autorización lleva `autorizacion` (PIN de un administrador). | cuerpo `SolicitudVenta` | `VentaRegistrada` |
| `GET` | `/api/v1/caja/ventas` | ADMINISTRADOR, VENDEDOR | La venta por `consecutivo` (`V-00000001`) con sus líneas, lo devuelto y sus pagos, para devolverla (RF-68). Sin costo ni utilidad. | query `consecutivo` | `VentaConsultada` |
| `GET` | `/api/v1/caja/ventas/{id}/recibo` | ADMINISTRADOR, VENDEDOR | El recibo de una venta en JSON, para reimprimirlo (RF-70). | ruta `{id}` | `Recibo` |
| `GET` | `/api/v1/caja/ventas/{id}/recibo.pdf` | ADMINISTRADOR, VENDEDOR | El recibo en PDF de tirilla de 80 mm (RF-70, ADR-0035). Lleva el logo actual de la empresa si lo tiene (RF-64). | ruta `{id}` | archivo binario |

### `/api/v1/caja/domicilios` (DomiciliosControlador)

Los domicilios de la caja (RF-44, RF-69): lo que falta por despachar y por cobrar, la marca de entrega y el cobro de un domicilio contra entrega.

| Método | Ruta | Rol | Qué hace | Entrada | Respuesta |
|---|---|---|---|---|---|
| `GET` | `/api/v1/caja/domicilios` | ADMINISTRADOR, VENDEDOR | Domicilios `?estado=POR_DESPACHAR\|POR_COBRAR` (obligatorio), con valor por cobrar y antigüedad en días. | query `estado` | `List<DomicilioPendiente>` |
| `POST` | `/api/v1/caja/domicilios/{ventaId}/entrega` | ADMINISTRADOR, VENDEDOR | Marca la entrega de un domicilio (quién y cuándo). 409 la segunda vez. | ruta `{ventaId}` | `EntregaRegistrada` |
| `POST` | `/api/v1/caja/domicilios/{ventaId}/cobro` | ADMINISTRADOR, VENDEDOR | Cobra un domicilio contra entrega: el cuerpo es la lista de pagos, que debe sumar el saldo por cobrar completo, en el turno abierto de quien cobra. 201. | cuerpo `List<PagoSolicitado>`; ruta `{ventaId}` | `CobroRegistrado` |

### `/api/v1/caja/encargos` (EncargosControlador)

Los encargos (RF-42, RF-69), solo del administrador : el vendedor, el cliente y el super administrador reciben 403 en las dos rutas.

| Método | Ruta | Rol | Qué hace | Entrada | Respuesta |
|---|---|---|---|---|---|
| `GET` | `/api/v1/caja/encargos` | ADMINISTRADOR | Encargos sin entregar `?estado=PENDIENTE\|LLEGO` (obligatorio). El estado se calcula con la existencia del producto. Solo administrador. | query `estado` | `List<EncargoPendiente>` |
| `POST` | `/api/v1/caja/encargos/{itemId}/entrega` | ADMINISTRADOR | Marca la entrega a mano de un encargo. 409 la segunda vez. Solo administrador. | ruta `{itemId}` | `EntregaRegistrada` |

### `/api/v1/caja` (DevolucionesControlador)

Devoluciones, anulaciones y saldo a favor de la caja (RF-68).

| Método | Ruta | Rol | Qué hace | Entrada | Respuesta |
|---|---|---|---|---|---|
| `POST` | `/api/v1/caja/devoluciones` | ADMINISTRADOR, VENDEDOR | Devuelve unidades de una venta, o la anula entera si `unidades` va vacía (RF-68). Siempre lleva la autorización de un administrador (el administrador no necesita PIN). `reembolsos` dice cómo se devuelve el dinero (efectivo, tarjeta, transferencia o saldo a favor) y suma lo que valen las unidades. Idempotente por `clave`. 201. El administrador puede devolver sin turno, pero no en efectivo. | cuerpo `SolicitudDevolucion` | `DevolucionRegistrada` |
| `GET` | `/api/v1/caja/clientes/{id}/saldo` | ADMINISTRADOR, VENDEDOR | Lo que el cliente tiene a favor y el medio con que se gasta. 404 si es de otra empresa; el Consumidor final responde cero. | ruta `{id}` | `SaldoDeCliente` |

## Panel e informes

### `/api/v1/panel` (PanelControlador)

El panel de indicadores (P-02).

| Método | Ruta | Rol | Qué hace | Entrada | Respuesta |
|---|---|---|---|---|---|
| `GET` | `/api/v1/panel` | ADMINISTRADOR | El panel de indicadores (P-02) en una sola lectura. Siempre 200, aun con la empresa vacía. | — | `Panel` |

### `/api/v1/informes` (InformesControlador)

Los informes de la empresa (RF-57, RF-58, RF-59, RF-69).

| Método | Ruta | Rol | Qué hace | Entrada | Respuesta |
|---|---|---|---|---|---|
| `GET` | `/api/v1/informes/inventario-valorizado` | ADMINISTRADOR | Inventario valorizado: totales, lo vendido sin existencia y el detalle paginado (`categoriaId`, `q`). | query `categoriaId`?, `q`?, `pagina`?, `tamano`? | `InformeInventario` |
| `GET` | `/api/v1/informes/inventario-valorizado/excel` | ADMINISTRADOR | El mismo informe en .xlsx, completo. | query `categoriaId`?, `q`? | sin cuerpo |
| `GET` | `/api/v1/informes/sin-movimiento` | ADMINISTRADOR | Productos en bodega que no se vendieron entre `desde` y `hasta` (aaaa-mm-dd; por omisión, los últimos 90 días) (RF-58). Un período invertido o de más de un año es 400. `tamano` 50 por omisión, máximo 200. | query `desde`?, `hasta`?, `categoriaId`?, `pagina`?, `tamano`? | `InformeSinMovimiento` |
| `GET` | `/api/v1/informes/sin-movimiento/excel` | ADMINISTRADOR | El mismo informe en .xlsx. | query `desde`?, `hasta`?, `categoriaId`? | sin cuerpo |
| `GET` | `/api/v1/informes/ventas-netas` | ADMINISTRADOR | Ventas netas (RF-59): lo vendido, lo devuelto y lo que queda entre `desde` y `hasta` (por omisión, del primer día del mes a hoy), agrupado por `agrupar=producto\|vendedor`. Período inválido o `agrupar` desconocido es 400. | query `desde`?, `hasta`?, `agrupar`?, `pagina`?, `tamano`? | `InformeVentas` |
| `GET` | `/api/v1/informes/ventas-netas/excel` | ADMINISTRADOR | El mismo informe en .xlsx. | query `desde`?, `hasta`?, `agrupar`? | sin cuerpo |
| `GET` | `/api/v1/informes/pendientes-reposicion` | ADMINISTRADOR | Pendientes de reposición (RF-69): encargos por reponer (`estado=PENDIENTE`, por omisión) o ya llegados (`LLEGO`), de la venta más antigua a la más reciente. `tamano` 50 por omisión, máximo 200. | query `estado`?, `pagina`?, `tamano`? | `InformePendientes` |
| `GET` | `/api/v1/informes/pendientes-reposicion/excel` | ADMINISTRADOR | El mismo informe en .xlsx. | query `estado`? | sin cuerpo |

## Apéndice: cuerpos de las peticiones y respuestas

Campos de cada tipo que aparece en las tablas (y de los tipos anidados), tal como están declarados en el código (`api/dto/` y los registros de `logica/`). El nombre de campo es el del JSON. Los tipos básicos (`String`, `Integer`, `BigDecimal`, `LocalDate`…) son los de Java;Las restricciones de cada campo (obligatorio, largo, rango) están en las anotaciones de validación de cada registro y sus mensajes en español llegan en el `detail` del 400.

- **AdministradorParaAutorizar** — `id`: Integer, `nombre`: String
- **Alcance** — `categoriaId`: Integer, `proveedorId`: Integer, `productos`: int
- **AlertaUvt** — `activa`: boolean, `anio`: int, `diasRestantes`: long
- **CargaEnPanel** — `cargaId`: Long, `proveedor`: String, `nombreArchivo`: String, `estado`: String, `fecha`: LocalDateTime, `fechaAplicacion`: LocalDateTime, `leidos`: int, `aceptados`: int, `rechazados`: int
- **CategoriaDeVitrina** — `categoriaId`: Integer, `nombre`: String
- **CategoriaResumen** — `id`: Integer, `nombre`: String, `descripcion`: String
- **Cifras** — `referenciasActivas`: int, `altasDeLaSemana`: int, `enExistenciaCritica`: int, `agotadas`: int, `capitalAlCosto`: BigDecimal, `capitalAPrecioVenta`: BigDecimal, `unidadesPendientes`: int
- **Cliente** — `id`: Integer, `nombre`: String, `tipoDocumento`: TipoDocumento, `identificacion`: String, `correo`: String, `telefono`: String, `direccion`: String, `ciudad`: String, `consumidorFinal`: boolean
- **ClienteEnLista** — `id`: Integer, `tipoDocumento`: TipoDocumento, `identificacion`: String, `nombre`: String, `telefono`: String, `correo`: String, `direccion`: String, `ciudad`: String, `autorizoDatos`: boolean, `saldoAFavor`: BigDecimal, `editable`: boolean
- **CobroRegistrado** — `ventaId`: Long, `consecutivo`: String, `cobrado`: BigDecimal, `cambio`: BigDecimal
- **ConfiguracionGooglePublica** — `clienteId`: String (o `null`)
- **ConfiguracionTributaria** — `responsableIva`: boolean, `aplicaExclusionUmbral`: boolean, `practicaRetenciones`: boolean, `tarifaIca`: BigDecimal, `manejaEnvios`: boolean, `cotizacionVigenciaDias`: int, `configuracionCompleta`: boolean, `responsableInc`: boolean
- **ConfirmacionRecuperacion** — `correo`: String, `codigo`: String, `nueva`: String
- **CopiaDeEmpresa** — `nombre`: String, `tipoDocumento`: String, `nit`: String, `direccion`: String, `telefono`: String
- **CotizacionDetalle** — `id`: Long, `numero`: String, `estado`: String, `fechaEmision`: LocalDate, `fechaVencimiento`: LocalDate, `vigenciaDias`: int, `clienteId`: Integer, `clienteNombre`: String, `clienteIdentificacion`: String, `usuarioId`: Integer, `creadaPor`: String, `lineas`: List<LineaDeCotizacion>, `subtotal`: BigDecimal, `iva`: BigDecimal, `inc`: BigDecimal, `total`: BigDecimal, `observaciones`: String, `ventaId`: Long, `motivoAnulacion`: String, `consumidorFinal`: boolean, `ventaNumero`: String
- **CotizacionEnLista** — `id`: Long, `numero`: String, `fechaEmision`: LocalDate, `clienteNombre`: String, `total`: BigDecimal, `fechaVencimiento`: LocalDate, `estado`: String
- **CotizacionEnVenta** — `id`: Long, `preciosCongelados`: Boolean
- **CruceDeUmbral** — `productoId`: Integer, `codigo`: String, `nombre`: String, `costo`: BigDecimal, `precioAntes`: Integer, `precioDespues`: Integer, `umbral`: BigDecimal, `tratamientoAntes`: String, `tratamientoDespues`: String
- **CuadreDeInventario** — `productoId`: Integer, `existencia`: int, `sumaDeMovimientos`: int, `cuadra`: boolean
- **Descuento** — `tipo`: TipoDescuento, `valor`: BigDecimal
- **DevolucionRegistrada** — `id`: Long, `consecutivo`: String, `valorDevuelto`: BigDecimal, `reembolsado`: BigDecimal, `saldoPorCobrar`: BigDecimal, `estadoVenta`: String, `reembolsos`: List<Reembolso>
- **DiaDeMovimiento** — `fecha`: LocalDate, `ingresos`: int, `egresos`: int
- **Domicilio** — `direccion`: String, `ciudad`: String, `telefono`: String, `recibe`: String, `contraEntrega`: boolean
- **DomicilioPendiente** — `ventaId`: Long, `consecutivo`: String, `fecha`: OffsetDateTime, `cliente`: String, `direccion`: String, `ciudad`: String, `telefono`: String, `recibe`: String, `contraEntrega`: boolean, `estadoPago`: String, `total`: BigDecimal, `valorPorCobrar`: BigDecimal, `antiguedadDias`: long, `clienteId`: Long, `entregado`: boolean
- **EmpresaEnPlataforma** — `empresaId`: Integer, `tipoDocumento`: String, `nit`: String, `razonSocial`: String, `correoContacto`: String, `telefono`: String, `ciudad`: String, `estado`: String, `creadaEn`: LocalDateTime, `plan`: String, `inicioPrueba`: LocalDate, `finPrueba`: LocalDate, `estadoSuscripcion`: String, `usuarios`: long
- **EmpresaResumen** — `id`: Integer, `nit`: String, `razonSocial`: String, `logoUrl`: String, `tipoDocumento`: TipoDocumentoEmpresa, `nombreComercial`: String, `direccion`: String, `ciudad`: String, `telefono`: String, `correoContacto`: String, `plan`: String (solo lectura; `null` sin suscripción o fuera de `GET /api/v1/empresa`)
- **EncargoPendiente** — `itemId`: Long, `ventaId`: Long, `consecutivo`: String, `fecha`: OffsetDateTime, `cliente`: String, `telefono`: String, `productoId`: Integer, `codigo`: String, `producto`: String, `cantidad`: int, `cantidadEncargo`: int, `entregaEstimada`: LocalDate, `existencia`: int, `estado`: String, `antiguedadDias`: long
- **EntregaRegistrada** — `id`: Long, `entregadoEn`: OffsetDateTime, `entregadoPor`: Integer
- **EstadoDePrueba** — `estado`: String, `venceEn`: String, `segundosRestantes`: Long
- **EstadoPin** — `configurado`: boolean
- **ExistenciaCritica** — `productoId`: Integer, `codigo`: String, `nombre`: String, `presentacion`: String, `categoria`: String, `proveedor`: String, `contactoProveedor`: String, `existencia`: int, `existenciaMinima`: int, `estadoStock`: String
- **Fila** — `productoId`: Integer, `codigo`: String, `nombre`: String, `categoria`: String, `activo`: boolean, `existencia`: int, `costo`: BigDecimal, `precio`: BigDecimal, `valorAlCosto`: BigDecimal, `valorAPrecio`: BigDecimal
- **FilaDeCarga** — `numeroFila`: Integer, `productoId`: Integer, `referencia`: String, `descripcion`: String, `costo`: BigDecimal, `costoAnterior`: BigDecimal, `aceptado`: boolean, `motivoRechazo`: String, `motivoCodigo`: String
- **ImagenResumen** — `id`: Integer, `url`: String, `urlMiniatura`: String, `orden`: int, `principal`: boolean, `bytes`: Integer
- **InformeInventario** — `totales`: Totales, `filas`: List<Fila>, `totalFilas`: long
- **InformePendientes** — `estado`: String, `encargos`: long, `unidadesPorReponer`: long, `unidadesBajoCero`: long, `filas`: List<Fila>, `totalFilas`: long
- **InformeSinMovimiento** — `periodo`: Periodo, `referencias`: long, `capital`: BigDecimal, `filas`: List<Fila>, `totalFilas`: long
- **InformeVentas** — `periodo`: Periodo, `agrupar`: String, `totales`: Totales, `filas`: List<Fila>, `totalFilas`: long
- **Linea** — `productoId`: Integer, `nombre`: String, `cantidad`: int, `cantidadDevuelta`: int, `total`: BigDecimal, `valorDevuelto`: BigDecimal
- **LineaCalculada** — `productoId`: Integer, `cantidad`: int, `precioUnitario`: BigDecimal, `subtotal`: BigDecimal, `descuento`: BigDecimal, `base`: BigDecimal, `tarifaIva`: BigDecimal, `tratamientoIva`: String, `claseImpuesto`: String, `iva`: BigDecimal, `total`: BigDecimal
- **LineaCotizada** — `productoId`: Integer, `cantidad`: Integer
- **LineaDeCotizacion** — `productoId`: Integer, `codigo`: String, `nombre`: String, `cantidad`: int, `precioUnitario`: BigDecimal, `tarifaIva`: BigDecimal, `tratamientoIva`: String, `subtotal`: BigDecimal, `valorIva`: BigDecimal, `precioHoy`: BigDecimal, `disponible`: boolean, `existenciaHoy`: Integer, `precioContadoHoy`: BigDecimal, `tarifaIvaHoy`: BigDecimal, `tratamientoIvaHoy`: String, `claseImpuesto`: String, `claseImpuestoHoy`: String
- **LineaDeOrden** — `itemId`: Long, `productoId`: Integer, `codigo`: String, `producto`: String, `cantidad`: Integer, `cantidadRecibida`: Integer, `pendiente`: Integer, `costoUnitario`: BigDecimal, `subtotal`: BigDecimal
- **LineaDeRecibo** — `nombre`: String, `cantidad`: int, `precioUnitario`: BigDecimal, `descuento`: BigDecimal, `iva`: BigDecimal, `total`: BigDecimal, `claseImpuesto`: String
- **LineaOrden** — `productoId`: Integer, `cantidad`: Integer, `costoUnitario`: BigDecimal
- **LineaRecepcion** — `productoId`: Integer, `cantidadRecibida`: Integer
- **LineaSolicitada** — `productoId`: Integer, `productoNuevo`: Object, `cantidad`: int, `descuento`: Descuento, `entregaEstimada`: LocalDate
- **MedioDePago** — `id`: Integer, `nombre`: String, `tipo`: TipoMedio, `activo`: boolean
- **MensajeRecuperacion** — `mensaje`: String
- **MiPlan** — `actual`: Plan (el guardado), `efectivo`: Plan (el que rige; `PRO` con la prueba vigente), `enPrueba`: boolean, `porElegir`: boolean (`true` con la empresa en estado de prueba, vigente o vencida), `funciones`: List<Funcion>, `limites`: `{ usuarios, productos }` (`productos` es `null` sin tope), `uso`: `{ usuarios, productos }`, `solicitado`: Plan (`null` sin solicitud pendiente), `solicitadoEn`: LocalDateTime
- **MovimientoDeInventario** — `movimientoId`: Long, `productoId`: Integer, `codigo`: String, `producto`: String, `tipo`: String, `cantidad`: Integer, `existenciaAnterior`: Integer, `existenciaPosterior`: Integer, `documento`: String, `motivo`: String, `recepcionId`: Long, `usuarioId`: Integer, `usuario`: String, `fecha`: LocalDateTime
- **OrdenDeCompra** — `ordenId`: Long, `consecutivo`: String, `proveedorId`: Integer, `proveedor`: String, `usuarioId`: Integer, `usuario`: String, `estado`: String, `fecha`: LocalDateTime, `observacion`: String, `total`: BigDecimal, `items`: List<LineaDeOrden>
- **PaginaDeClientes** — `elementos`: List<ClienteEnLista>, `pagina`: int, `tamano`: int, `total`: long
- **PaginaDeCotizaciones** — `elementos`: List<CotizacionEnLista>, `pagina`: int, `tamano`: int, `total`: long
- **PaginaDeProductos** — `elementos`: List<VistaDeProducto> (el vendedor recibe `ProductoParaVenta`, sin costo), `pagina`: int, `tamano`: int, `total`: long
- **PaginaDeVitrina** — `elementos`: List<ProductoDeVitrina>, `total`: long, `pagina`: int, `tamano`: int
- **Pago** — `medioId`: Integer, `medio`: String, `tipo`: TipoMedio, `monto`: BigDecimal
- **PagoDeRecibo** — `medio`: String, `tipo`: TipoMedio, `monto`: BigDecimal, `recibido`: BigDecimal, `referencia`: String
- **PagoSolicitado** — `medioId`: Integer, `monto`: BigDecimal, `recibido`: BigDecimal, `referencia`: String
- **Panel** — `cifras`: Cifras, `criticas`: List<ExistenciaCritica>, `ultimaCarga`: CargaEnPanel, `cruces`: List<CruceDeUmbral>, `movimientos`: List<DiaDeMovimiento>
- **Periodo** — `desde`: LocalDate, `hasta`: LocalDate
- **ProductoDeVitrina** — `productoId`: Integer, `nombre`: String, `presentacion`: String, `categoria`: String, `precio`: BigDecimal, `disponible`: boolean, `tieneImagen`: boolean
- **ProductoEnCatalogo** — `productoId`: Integer, `codigo`: String, `sku`: String, `nombre`: String, `presentacion`: String, `descripcion`: String, `codigoBarras`: String, `categoriaId`: Integer, `categoria`: String, `proveedorId`: Integer, `proveedor`: String, `costo`: BigDecimal, `existencia`: Integer, `existenciaMinima`: Integer, `estadoStock`: String, `precioContado`: BigDecimal, `precioCredito`: BigDecimal, `tratamientoIva`: String, `tarifaContado`: BigDecimal, `totalContado`: BigDecimal, `totalCredito`: BigDecimal, `baseContado`: String, `baseCredito`: String, `tributacionSinConfigurar`: Integer, `cercaUmbral`: Integer, `cercaUmbralCredito`: Integer, `cruzaUmbralEnCredito`: Integer, `imagenPrincipalId`: Integer, `tieneImagen`: Integer, `margenContado`: BigDecimal, `margenCredito`: BigDecimal, `precioFijoContado`: BigDecimal, `precioFijoCredito`: BigDecimal, `porcentajeContado`: BigDecimal, `porcentajeCredito`: BigDecimal, `version`: Integer, `costoProvisional`: boolean, `claseImpuesto`: String
- **ProveedorResumen** — `id`: Integer, `razonSocial`: String, `nit`: String, `contacto`: String, `correo`: String, `telefono`: String, `plazoDias`: int
- **Recibo** — `empresa`: String, `nitEmpresa`: String, `consecutivo`: String, `fecha`: OffsetDateTime, `cajero`: String, `cliente`: String, `identificacionCliente`: String, `lineas`: List<LineaDeRecibo>, `subtotal`: BigDecimal, `descuento`: BigDecimal, `iva`: BigDecimal, `inc`: BigDecimal, `total`: BigDecimal, `pagos`: List<PagoDeRecibo>, `cambio`: BigDecimal, `marcas`: List<String>, `tipoDocumentoEmpresa`: String, `direccionEmpresa`: String, `telefonoEmpresa`: String
- **Reembolso** — `medioId`: Integer, `monto`: BigDecimal, `referencia`: String
- **ReglaDeIva** — `reglaId`: Integer, `categoriaId`: Integer, `categoria`: String, `productoId`: Integer, `producto`: String, `codigoImpuesto`: String, `impuesto`: String, `tratamiento`: String, `tarifa`: BigDecimal, `vigenteDesde`: LocalDate, `vigenteHasta`: LocalDate, `fundamento`: String, `especificidad`: int, `vigente`: boolean, `clase`: String
- **ReglaDeMargen** — `reglaId`: Integer, `categoriaId`: Integer, `categoria`: String, `proveedorId`: Integer, `proveedor`: String, `formaPago`: String, `formaCalculo`: String, `factor`: BigDecimal, `vigenteDesde`: LocalDate, `vigenteHasta`: LocalDate, `especificidad`: int, `vigente`: boolean
- **RespuestaLogin** — `token`: String, `usuarioId`: Integer, `nombre`: String, `correo`: String, `rol`: String, `debeCambiarClave`: boolean
- **ResumenCarga** — `cargaId`: Long, `proveedorId`: Integer, `proveedor`: String, `nombreArchivo`: String, `estado`: String, `fecha`: LocalDateTime, `fechaAplicacion`: LocalDateTime, `leidos`: int, `aceptados`: int, `rechazados`: int, `muestra`: List<FilaDeCarga>, `cruces`: List<CruceDeUmbral>
- **ResumenDeTurno** — `id`: Long, `cajero`: String, `apertura`: OffsetDateTime, `cierre`: OffsetDateTime, `baseEfectivo`: BigDecimal, `efectivoEsperado`: BigDecimal, `efectivoContado`: BigDecimal, `diferencia`: BigDecimal, `porMedio`: Map<TipoMedio, BigDecimal>, `observacion`: String
- **SaldoDeCliente** — `saldo`: BigDecimal, `medioId`: Integer
- **SolicitudActivoMedioPago** — `activo`: Boolean
- **SolicitudAjuste** — `productoId`: Integer, `existenciaContada`: Integer, `motivo`: String, `documento`: String
- **SolicitudActivacion** — `motivo`: String, opcional (máx. 200), `plan`: Plan (`EMPRENDE`, `CRECE` o `PRO`), opcional
- **SolicitudAltaEmpresa** — `tipoDocumento`: TipoDocumentoEmpresa, `nit`: String, `razonSocial`: String, `correoContacto`: String, `telefono`: String, `ciudad`: String, `plan`: String, `administradorNombre`: String, `administradorCorreo`: String, `administradorClave`: String
- **SolicitudAnulacion** — `motivo`: String
- **SolicitudApertura** — `baseEfectivo`: BigDecimal
- **SolicitudAutorizacion** — `administradorId`: Integer, `pin`: String
- **SolicitudCambioClave** — `claveActual`: String, `claveNueva`: String
- **SolicitudCambioEstado** — `motivo`: String
- **SolicitudCambioPlan** — `plan`: Plan (`EMPRENDE`, `CRECE` o `PRO`), `motivo`: String, opcional (máx. 200)
- **SolicitudCatalogoPublico** — `activo`: Boolean
- **SolicitudCategoria** — `nombre`: String, `descripcion`: String
- **SolicitudCierre** — `efectivoContado`: BigDecimal, `observacion`: String
- **SolicitudCliente** — `nombre`: String, `tipoDocumento`: TipoDocumento, `identificacion`: String, `correo`: String, `telefono`: String, `direccion`: String, `ciudad`: String, `autorizacionDatos`: boolean
- **SolicitudConfiguracionTributaria** — `responsableIva`: Boolean, `aplicaExclusionUmbral`: Boolean, `practicaRetenciones`: Boolean, `tarifaIca`: BigDecimal, `manejaEnvios`: Boolean, `cotizacionVigenciaDias`: Integer, `responsableInc`: Boolean (opcional; sin él se conserva el guardado)
- **SolicitudCotizacion** — `clienteId`: Integer, `lineas`: List<LineaCotizada>, `observaciones`: String
- **SolicitudDatosEmpresa** — `nombreComercial`: String, `direccion`: String, `ciudad`: String, `telefono`: String, `correoContacto`: String, `camposDesconocidos`: Map<String, Object>
- **SolicitudDevolucion** — `clave`: UUID, `ventaId`: Long, `unidades`: List<UnidadDevuelta>, `motivo`: String, `reembolsos`: List<Reembolso>, `autorizacion`: SolicitudAutorizacion
- **SolicitudEdicionProducto** — `categoriaId`: Integer, `proveedorId`: Integer, `codigo`: String, `sku`: String, `codigoBarras`: String, `nombre`: String, `presentacion`: String, `descripcion`: String, `costo`: BigDecimal, `existenciaMinima`: Integer, `contado`: SolicitudPrecio, `credito`: SolicitudPrecio, `creditoIgualAlContado`: Boolean, `version`: Integer
- **SolicitudEdicionUsuario** — `nombre`: String, `rol`: String
- **SolicitudIdentidad** — `tipoDocumento`: TipoDocumentoEmpresa, `numero`: String, `razonSocial`: String, `motivo`: String
- **SolicitudIngreso** — `productoId`: Integer, `cantidad`: Integer, `documento`: String, `motivo`: String
- **SolicitudIngresoGoogle** — `credencial`: String (el ID token de Google)
- **SolicitudLogin** — `correo`: String, `clave`: String
- **SolicitudMedioPago** — `nombre`: String, `tipo`: TipoMedio
- **SolicitudOrdenCompra** — `proveedorId`: Integer, `consecutivo`: String, `observacion`: String, `items`: List<LineaOrden>
- **SolicitudPin** — `pinActual`: String, `pinNuevo`: String
- **SolicitudPlan** — `plan`: Plan (`EMPRENDE`, `CRECE` o `PRO`)
- **SolicitudPrecio** — `porcentaje`: BigDecimal, `precio`: BigDecimal
- **SolicitudProducto** — `categoriaId`: Integer, `proveedorId`: Integer, `codigo`: String, `sku`: String, `codigoBarras`: String, `nombre`: String, `presentacion`: String, `descripcion`: String, `costo`: BigDecimal, `existencia`: Integer, `existenciaMinima`: Integer, `contado`: SolicitudPrecio, `credito`: SolicitudPrecio
- **SolicitudProveedor** — `razonSocial`: String, `nit`: String, `contacto`: String, `correo`: String, `telefono`: String, `plazoDias`: Integer
- **SolicitudRecepcion** — `items`: List<LineaRecepcion>, `observacion`: String, `documento`: String
- **SolicitudRecuperacion** — `correo`: String
- **SolicitudRegistro** — `razonSocial`: String, `tipoDocumento`: TipoDocumentoEmpresa, `nit`: String, `ciudad`: String (opcional), `telefono`: String (opcional), `nombre`: String, `correo`: String, `clave`: String, `terminosVersion`: String (la vigente, `2026-12-21`)
- **SolicitudRegistroGoogle** — `credencial`: String, `razonSocial`: String, `tipoDocumento`: TipoDocumentoEmpresa, `nit`: String, `ciudad`: String (opcional), `telefono`: String (opcional), `nombre`: String, `terminosVersion`: String
- **SolicitudReglaIva** — `categoriaId`: Integer, `productoId`: Integer, `codigoImpuesto`: String, `vigenteDesde`: LocalDate, `vigenteHasta`: LocalDate, `fundamento`: String
- **SolicitudReglaMargen** — `categoriaId`: Integer, `proveedorId`: Integer, `formaPago`: String, `formaCalculo`: String, `factor`: BigDecimal, `vigenteDesde`: LocalDate, `vigenteHasta`: LocalDate
- **SolicitudTipoImpuesto** — `tarifa`: BigDecimal, `umbralUvt`: BigDecimal, `fundamento`: String, `motivo`: String
- **SolicitudUsuario** — `nombre`: String, `correo`: String, `clave`: String, `rol`: String
- **SolicitudValorUvt** — `valor`: BigDecimal, `resolucion`: String, `motivo`: String
- **SolicitudVenta** — `claveIdempotencia`: UUID, `clienteId`: Integer, `lineas`: List<LineaSolicitada>, `descuentoTotal`: Descuento, `pagos`: List<PagoSolicitado>, `motivoEncargo`: String, `autorizacion`: SolicitudAutorizacion, `domicilio`: Domicilio, `cotizacion`: CotizacionEnVenta
- **TipoImpuestoNacional** — `tipoImpuestoId`: Integer, `codigo`: String, `nombre`: String, `tratamiento`: String, `tarifa`: BigDecimal, `umbralUvt`: BigDecimal, `fundamento`: String, `vigenteDesde`: LocalDate, `vigenteHasta`: LocalDate, `activo`: boolean, `clase`: String
- **Totales** — `referencias`: long, `unidades`: long, `valorAlCosto`: BigDecimal, `valorAPrecio`: BigDecimal, `sinPrecio`: long, `referenciasNegativas`: long, `unidadesBajoCero`: long, `valorPendienteAlCosto`: BigDecimal
- **Turno** — `id`: Long, `cajeroId`: Integer, `cajero`: String, `apertura`: OffsetDateTime, `baseEfectivo`: BigDecimal, `cierre`: OffsetDateTime
- **UnidadDevuelta** — `productoId`: Integer, `cantidad`: int
- **UsuarioDeEmpresa** — `usuarioId`: Integer, `nombre`: String, `correo`: String, `rol`: String, `activo`: boolean, `bloqueado`: boolean, `cambioClaveRequerido`: boolean, `creadoEn`: LocalDateTime
- **UsuarioEnPlataforma** — `id`: Integer, `nombre`: String, `correo`: String, `rol`: String, `activo`: boolean, `bloqueado`: boolean
- **ValorUvt** — `anio`: Integer, `valor`: BigDecimal, `resolucion`: String
- **VentaConsultada** — `id`: Long, `consecutivo`: String, `estado`: String, `estadoPago`: String, `total`: BigDecimal, `cliente`: Cliente, `lineas`: List<Linea>, `pagos`: List<Pago>, `reembolsadoSinSaldo`: BigDecimal
- **VentaRegistrada** — `id`: Long, `consecutivo`: String, `total`: BigDecimal, `cambio`: BigDecimal, `lineas`: List<LineaCalculada>, `empresa`: CopiaDeEmpresa
- **Vitrina** — `negocio`: String, `tieneLogo`: boolean, `categorias`: List<CategoriaDeVitrina>

## Lo que la API no tiene (todavía)

- **Factura electrónica** (RF de facturación, ADR-0005): ninguna ruta la emite. La tabla `facturas_electronicas` existe en el esquema sin uso; el recibo lleva la frase «Este recibo no es una factura electrónica».
- **Envío** (RF-38): no hay ruta para cotizar ni cobrar envío; `ventas.envio` queda en 0. Los **domicilios** sí existen (entrega y cobro contra entrega), pero los hace un tercero.
- **Compras por proveedor** (RF-60): no hay informe; sí hay órdenes de compra y recepciones.
- **Retenciones**, **sincronización sin conexión** (`cola_sincronizacion`) y **listas de precios por servicio web**: previstas en el esquema, sin rutas.

### Impuesto al consumo en los DTO (ADR-0038)

`clase` / `claseImpuesto` valen `"IVA"` o `"INC"`. En las cabeceras de salida de una venta o una cotización (`Recibo`, `CotizacionDetalle` y los `Totales` y `Fila` de `InformeVentas`), `iva` es **solo el IVA** (el servidor ya le resta el INC) e `inc` es el impuesto al consumo aparte. En las líneas (`LineaCalculada`, `LineaDeRecibo`, `LineaDeCotizacion`), `iva` / `valorIva` es el impuesto de la línea, sea de la clase que sea, y `claseImpuesto` dice cuál. Dónde aparece cada uno:

- `Recibo` y `CotizacionDetalle`: `inc` va después de `iva` y es `null` cuando vale 0. En `LineaDeRecibo`, `iva` es el impuesto de la línea de cualquier clase y `claseImpuesto` dice cuál.
- `LineaDeCotizacion`: `claseImpuesto` (la cotizada) y `claseImpuestoHoy` (la que rige hoy, para avisar de cambios).
- `InformeVentas` (`Totales` y `Fila`): `inc` va después de `iva`, nunca es nulo; `iva` suma solo las líneas de clase IVA, `inc` las de clase INC, y `vendido = subtotal - descuentos + iva + inc`. Las devoluciones no separan impuesto. El Excel (`/informes/ventas-netas/excel`) agrega la columna y el total «Impuesto al consumo» solo si el período tiene INC.
- `VentaRegistrada.lineas` (`LineaCalculada`): `claseImpuesto` por línea.
- `ProductoEnCatalogo`, `ProductoParaVenta` (vendedor) y `ProductoParaCaja`: `claseImpuesto` al final, tal como sale de `v_precios_producto`. Con el interruptor apagado una regla de INC no cuenta y el producto lleva la regla que sigue, así que no sale `"INC"` con tarifa 0; aun así, un rótulo «INC 8 %» exige clase INC y tarifa mayor que 0.
- La vitrina pública no lleva impuesto por producto.
