# ADR-0041 · Crear la cuenta e iniciar sesión con Google

Estado: aceptada · 2026-12-24 · completa la [ADR-0039](ADR-0039-cada-administrador-registra-su-negocio.md)

## Contexto

La ADR-0039 abrió el registro del propio negocio con correo y contraseña y
dejó Google en espera, sin mostrar un botón que no funciona. El 2026-12-24 el
usuario pidió habilitar la creación de la cuenta con Gmail y autorizó la
dependencia que hace falta.

Se quiere que quien llega desde la landing cree su negocio sin inventar otra
contraseña y vuelva a entrar con el mismo botón. Lo que SGIP exige para dar
de alta un negocio no cambia: datos del comercio, aceptar los términos y el
tope de registros por origen.

El diseño completo está en
`docs/superpowers/specs/2026-12-24-registro-google-design.md`.

## Decisión

**Botón de Google Identity Services en el front y verificación del ID token en
el back.** El front carga el script oficial
`https://accounts.google.com/gsi/client` en tiempo de ejecución, solo cuando
hay ID de cliente. El back verifica la firma con las llaves públicas de Google
(JWKS) mediante `NimbusJwtDecoder`. No hay secreto de cliente ni
redirecciones: el ID de cliente es público. Sin ID no aparece ningún botón y
nada llama a Google.

**Una dependencia nueva:** `spring-security-oauth2-jose`, con la versión que
fija el parent de Spring Boot (trae `nimbus-jose-jwt`). No se agrega el módulo
de resource server: la seguridad de la API no cambia y la sesión sigue siendo
la de siempre (token opaco y cookie, ADR-0037).

**Qué se comprueba de la credencial:** la firma, el vencimiento (`exp` es
obligatorio), el emisor (`accounts.google.com`, con o sin `https://`), que la
audiencia sea nuestro ID de cliente, `email_verified` verdadero y un correo
con la misma regla y el mismo tope que el del registro. Al pedir el JWKS se
esperan 5 segundos para conectar y 5 segundos para leer la respuesta.

**Las llaves se guardan 1 hora y se piden como máximo una vez cada 30
segundos** (tope de 50 KB), también cuando llega un `kid` desconocido o la
descarga falla: sin ese límite, tokens inventados forzaban una llamada a
Google por petición. **Si las llaves no se pueden descargar, se siguen usando
las últimas buenas durante 12 horas** (con la caché, unas 13 como máximo): los
tokens con una llave ya conocida entran y los demás se rechazan. El ingreso
solo responde 401 por esto si nunca se descargaron o la caída dura más.

**Qué llega de Google y qué se guarda.** Llegan el correo, el nombre y el
`sub` (el identificador estable de la cuenta). Se guardan los tres en el
usuario: correo y nombre como en cualquier cuenta (el nombre se puede editar
antes de crearla) y el `sub` en `usuarios.google_sub` (V59, única,
`utf8mb4_bin` porque distingue mayúsculas). **No se guarda ningún token de
Google.** No hay tabla de vínculos: una cuenta de SGIP tiene a lo sumo una
cuenta de Google.

**El vínculo es por `sub`, nunca solo por correo.** Solo lo llena el registro
con Google, al crear la cuenta. Las cuentas que ya existen **no se vinculan**:
si una cuenta con contraseña se abriera con cualquier cuenta de Google del
mismo correo, quien creó antes una cuenta de Google con un correo ajeno
entraría a la cuenta de esa persona (toma anticipada). A ese correo se le
responde 409 `CUENTA_CON_CLAVE`: entra con su contraseña. Los vendedores y el
super administrador nunca tienen `google_sub`, así que no entran con Google.

**Solo correos de los que Google es la autoridad:** `@gmail.com`,
`@googlemail.com`, o un Google Workspace cuyo dominio (`hd`) sea el del
correo. A los demás se les responde «Usa una cuenta de Gmail o de Google
Workspace.».

**La cuenta nueva nace con una contraseña al azar** (32 bytes) que nadie
conoce y se descarta. Quien quiera una usa «¿Olvidaste tu contraseña?». No
queda cambio de clave pendiente.

**El ingreso respeta las reglas de la cuenta:** una cuenta inactiva o
bloqueada no entra (401, sin decir cuál de las dos) y el intento queda en la
bitácora; un ingreso correcto limpia el contador de fallos, como con la
contraseña. La credencial se verifica antes de abrir la transacción que
bloquea la fila del usuario.

Las rutas son `GET /api/v1/auth/google`, `POST /api/v1/auth/google/ingreso` y
`POST /api/v1/auth/registro/google`, las tres públicas (ver `docs/api.md`).

## Alternativas

| Enfoque | Qué da | Por qué no / por qué sí |
|---|---|---|
| **A. Botón de Google y verificación del ID token en el back** | El camino que Google recomienda para apps con back propio | **Elegido**: sin secreto, sin redirecciones, una sola dependencia. |
| B. Preguntar a `oauth2.googleapis.com/tokeninfo` | Sin dependencia | Una llamada a Google por cada ingreso, y Google la ofrece para depurar, con límites. |
| C. `spring-boot-starter-oauth2-client` con redirección | Flujo OAuth completo | Exige secreto de cliente y adaptar la seguridad y la cookie de sesión; es más de lo pedido. |

## Consecuencias

**Riesgo aceptado: no se usa `nonce`.** Un ID token robado sirve durante su
hora de vida. Está atado a nuestra audiencia, viaja por HTTPS en producción y
no se guarda.

**Depende de una cuenta externa.** Alguien tiene que crear el ID de cliente en
Google Cloud Console y declarar los orígenes desde los que se usa. Un origen
que no esté declarado hace que el botón falle. En la muestra el origen es
`http://localhost:5173`: si la muestra no consigue el puerto 5173, el botón de
Google no funciona (riesgo aceptado).

**Cuando hay ID, las pantallas de acceso y registro cargan un script de
Google**, así que Google sabe que alguien las abrió. Sin ID no.

**Un correo con cuenta creada con contraseña no puede «pasarse» a Google.**
Vincular o desvincular desde el perfil queda fuera, como otros proveedores.

**El correo de quien se registra con Google sí está verificado**, a diferencia
del registro con contraseña. La condición de la ADR-0039 para publicar sigue
en pie mientras exista ese otro registro.
