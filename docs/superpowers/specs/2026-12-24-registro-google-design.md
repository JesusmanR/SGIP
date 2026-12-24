# Crear cuenta e iniciar sesión con Google: diseño

Pedido del usuario (2026-12-24): «debes habilitar la opción de creación con cuenta de gmail».

Ese mismo día autorizó descargar `spring-security-oauth2-jose`. Antes, el registro de autoservicio (ADR-0039) había
dejado Google «en espera», sin mostrar un botón que no funciona.

## Intención

- Quien llega desde la landing debe poder crear su negocio sin inventar otra contraseña, con la cuenta de Google que ya
  usa en el celular.
- Quien se registró así debe poder volver a entrar con el mismo botón.
- No cambia lo que SGIP exige para dar de alta un negocio:
  - datos del comercio: razón social, documento, ciudad y teléfono;
  - aceptar los términos;
  - el tope de registros por origen.

## Metas

1. En `/registro` hay un botón «Registrarse con Google». Al usarlo:
   - el correo queda fijo, el de Google;
   - el nombre llega prellenado y se puede editar;
   - desaparecen los campos de contraseña;
   - la persona completa los datos del negocio y acepta los términos.
2. En `/acceso` hay un botón «Iniciar sesión con Google».
   - Si el correo ya tiene cuenta, entra igual que con contraseña: cookie de sesión, el mismo `RespuestaLogin` y su
     inicio según el rol.
   - Si no tiene cuenta, pasa a `/registro` ya en modo Google, sin volver a elegir la cuenta.
3. En `/registro`, si el correo de Google ya tiene cuenta, entra directo. No muestra un error de «correo repetido».
4. Sin ID de cliente configurado, los botones no aparecen y todo sigue como hoy.

## No metas

- Que un usuario existente vincule o desvincule Google desde su perfil. El vínculo es el correo y no hay tabla nueva.
- Otros proveedores (Microsoft, Apple).
- Un flujo OAuth con redirección y secreto de cliente en el servidor.

## Anti-metas

- Un botón visible que falla porque falta la configuración.
- Que alguien entre a una cuenta ajena: un token sin firma válida de Google, con otra audiencia, vencido o con
  `email_verified` distinto de `true` siempre se rechaza.
- Romper el ingreso con contraseña o sus bloqueos por intentos.

## Restricciones

- Java 25, Spring Boot 4.1.2, React 18 y Vite.
- Nueva dependencia, solo esta y ya autorizada: `org.springframework.security:spring-security-oauth2-jose`, con la
  versión que fija el parent de Boot. Trae `nimbus-jose-jwt`.
- El front carga el script oficial `https://accounts.google.com/gsi/client` en tiempo de ejecución, solo cuando hay ID
  de cliente. No es un paquete npm.
- No leer `application.yml` ni `.env`. La propiedad se lee con
  `@Value("${sgip.google.cliente-id:${SGIP_GOOGLE_CLIENTE_ID:}}")`, así basta la variable de entorno.
- TDD. Colores solo de tokens. `impeccable`, modo Operate. Pruebas e2e solo en Chrome.
- Las pruebas nunca llaman a Google: la verificación se prueba con llaves RSA generadas en la prueba.

## Enfoques

- **A. Botón de Google Identity Services en el front y verificación del ID token en el back (elegido).**
  - El back valida la firma con las llaves públicas de Google (JWKS) mediante `NimbusJwtDecoder`. Es el camino que
    Google recomienda para apps con back propio.
  - Sin secreto de cliente ni redirecciones. El ID de cliente es público.
- **B. El back llama a `oauth2.googleapis.com/tokeninfo`.**
  - No requiere dependencia.
  - Pero hace una llamada a Google por cada ingreso, y Google la presenta como herramienta de depuración, con límites.
    Se descarta.
- **C. `spring-boot-starter-oauth2-client` con redirección.**
  - Exige secreto de cliente y ajustar la seguridad y la cookie de sesión al flujo de redirección.
  - Es más grande que lo pedido. Se descarta.

## Diseño

### Configuración

- El ID de cliente (`sgip.google.cliente-id`) lo crea el usuario en Google Cloud Console. Es una cuenta externa y le
  daremos los pasos.
- Orígenes de JavaScript autorizados: `http://localhost:5173`, más el dominio cuando se publique.
- La muestra lo toma de `SGIP_GOOGLE_CLIENTE_ID`. `muestra/lib/muestra.sh` lo lee, si existe, de
  `.muestra-datos/google-cliente-id.txt` (una línea) y lo exporta antes de arrancar el back. Ese archivo no se
  versiona, porque `.muestra-datos/` ya está fuera de git.
- `GET /api/v1/auth/google` es pública y responde `{ "clienteId": "<id>" }`, o `{ "clienteId": null }` si no hay ID.

### Back

- **`IdentidadGoogle`** (record): `correo` normalizado (sin espacios y en minúsculas), `nombre` (puede venir vacío) y
  `sub`.
- **`VerificadorGoogle`**, una interfaz con `IdentidadGoogle verificar(String credencial)`. Si algo falla lanza
  `CredencialGoogleInvalidaException`, que se responde con 401 y el mensaje «No pudimos confirmar tu cuenta de Google.
  Vuelve a intentarlo.».
- **Implementación `VerificadorGoogleJwt`.** Recibe un `JwtDecoder` y el ID de cliente.
  - Valida:
    - la firma;
    - `exp` y `nbf`, con el validador de tiempo por omisión;
    - `iss` ∈ {`accounts.google.com`, `https://accounts.google.com`};
    - `aud` contiene el ID de cliente;
    - el claim `email_verified` es `true` (booleano, o el texto `"true"`);
    - `email` no está vacío.
  - El decodificador de producción se arma con
    `NimbusJwtDecoder.withJwkSetUri("https://www.googleapis.com/oauth2/v3/certs")`. Nimbus guarda las llaves en
    caché.
  - Credencial vacía o de más de 4096 caracteres: se rechaza sin decodificar.
  - Sin ID de cliente, el bean igual existe, pero cualquier `verificar` lanza la excepción y la configuración pública
    responde `null`.
- **`POST /api/v1/auth/google/ingreso`**, pública, con cuerpo `{ "credencial": "…" }`.
  1. Verifica la credencial.
  2. Busca al usuario por correo con la fila bloqueada, como `autenticar`. Si existe:
     - si está inactivo o bloqueado, responde el mismo rechazo genérico del ingreso (401, el mismo mensaje y la misma
       bitácora con su motivo);
     - si está bien, `registrarIngresoExitoso()`, auditoría de éxito, abre la sesión, pone la cookie y responde
       `RespuestaLogin`.
     - No se comprueba ni se toca la clave ni el contador de intentos.
     - Va en un método nuevo de `ServicioAutenticacion` (`ingresarConGoogle`) con la misma transacción y aislamiento
       que `ingresar`, y reutiliza las reglas de cuenta inactiva o bloqueada, sin copiarlas a mano.
  3. Si no existe: 404 con `{ "codigo": "SIN_CUENTA", "correo": "…", "nombre": "…" }`. Revela si hay cuenta, pero solo
     a quien acaba de probar que ese correo es suyo.
- **`POST /api/v1/auth/registro/google`**, pública, devuelve 201.
  - Cuerpo `SolicitudRegistroGoogle`: `credencial`, `razonSocial`, `tipoDocumento`, `nit`, `ciudad`, `telefono`,
    `nombre`, `terminosVersion`. Usa las mismas validaciones y recortes que `SolicitudRegistro` y no trae ni correo ni
    clave.
  - Verifica la credencial, toma el correo del token y arma una `SolicitudRegistro` con una clave aleatoria:
    32 bytes de `SecureRandom` en Base64 URL, que nadie conoce y que se descarta.
  - Pasa por `ServicioRegistro.registrar`, así aplican el tope, los repetidos, los términos y `AltaConSesion`.
  - Para tener contraseña después, la persona usa «¿Olvidaste tu contraseña?».
  - Si el correo ya tiene cuenta, el front nunca llega aquí (ver meta 3). Si llega, aplica el mismo 409 de correo
    repetido.
- `ConfiguracionSeguridad`: `permitAll` para `GET /api/v1/auth/google`, `POST /api/v1/auth/google/ingreso` y
  `POST /api/v1/auth/registro/google`.

### Front

- **`servicios/google.js`**:
  - `clienteGoogle()` pide la configuración una sola vez por carga y la guarda en memoria;
  - `cargarGoogle()` inyecta el script una sola vez y devuelve una promesa que rechaza si el script no carga.
- **`componentes/comun/BotonGoogle.jsx`**: `BotonGoogle({ accion: 'registro' | 'ingreso', alRecibir })`.
  - Sin ID de cliente, o si el script falla, no pinta nada (`null`), sin aviso.
  - Con ID, llama a `google.accounts.id.initialize({ client_id, callback })` y a `renderButton` en su contenedor:
    texto `signup_with` o `signin_with`, `locale: 'es'`, ancho del formulario y tema `outline` en claro o
    `filled_black` en oscuro.
  - Arriba del botón va una línea divisoria con «o».
- **`Acceso`**: el botón va bajo el formulario.
  - Al recibir la credencial: `POST /google/ingreso`.
  - Con 200: `guardarSesion` e `inicioSegunRol`, lo mismo que hace hoy el ingreso con clave.
  - Con `SIN_CUENTA`: navega a `/registro` con `state.google = { credencial, correo, nombre }`.
  - Con 401: muestra el mensaje en el `Aviso` del formulario.
- **`Registro`**: el botón va arriba del formulario.
  - Al recibir la credencial intenta primero `POST /google/ingreso`. Si entra, va al inicio con la misma bienvenida
    que tras registrarse, si aplica. Con `SIN_CUENTA` pasa a modo Google.
  - **Modo Google:**
    - el correo se muestra como texto fijo («Tu cuenta de Google: ana@gmail.com») con «Usar otro correo», que sale del
      modo;
    - no hay campos de contraseña;
    - el nombre llega prellenado;
    - se envía a `/registro/google`.
  - También entra en modo Google si llega `location.state.google`.
  - Si el back responde 401 porque la credencial venció (dura cerca de una hora), sale del modo Google y avisa
    «Vuelve a elegir tu cuenta de Google».

### Documentación

- **ADR-0041:** entrada con Google: el enfoque A, la dependencia, qué datos llegan de Google (correo, nombre y `sub`),
  que no se guarda ningún token y por qué no hay tabla de vínculos.
- **`manual-tecnico.md`:** cómo configurar el ID de cliente y los orígenes autorizados.
- **`muestra/LEEME.md`:** cómo activar Google en la muestra.
- **`docs/api.md`:** las tres rutas nuevas.

## Lo que queda al constructor

- Nombres internos, la forma de la prueba del verificador (JWKS local o `NimbusJwtDecoder.withPublicKey`) y el lugar
  exacto del divisor «o».
- El estilo del botón, con `impeccable`, siempre que respete la guía de marca de Google: su botón oficial, sin
  recolorearlo.

## Decisiones tras la revisión EGM (2026-12-24). Mandan sobre lo anterior.

1. **Vínculo por `sub`, nunca solo por correo. Evita la toma anticipada de cuentas.**
   - Columna nueva `usuarios.google_sub VARCHAR(255) NULL UNIQUE`, con migración Flyway y entrada en
     `docs/diccionario-de-datos.md`.
   - Solo la llenan las cuentas creadas con `POST /auth/registro/google`. No se vinculan cuentas existentes.
   - **`/google/ingreso`:**
     - busca por `google_sub`. Si lo encuentra, aplica las reglas de cuenta usable (punto 2) y entra;
     - si no, y el correo ya existe: 409, ProblemDetail con `codigo: "CUENTA_CON_CLAVE"` y el mensaje «Ese correo ya
       tiene una cuenta con contraseña. Entra con tu correo y tu contraseña.»;
     - si tampoco: 404 con `codigo: "SIN_CUENTA"`.
   - **`/registro/google`** con un correo que ya existe: el mismo 409 `CUENTA_CON_CLAVE`.
   - Con esto, la meta 3 queda así: en `/registro` entra directo solo si la cuenta de Google ya tiene su negocio
     creado con Google. Si el correo tiene cuenta con clave, se muestra el aviso.
   - `SUPER_ADMIN` y las cuentas que crea el administrador (VENDEDOR) nunca tienen `google_sub`, así que no pueden
     entrar con Google.
2. **Reglas de cuenta usable, extraídas.**
   - Se extrae de `autenticar` (`ServicioAutenticacion.java:125-151`) un método común, por ejemplo
     `exigirCuentaUsable`, para inactiva, bloqueada y el vencimiento del bloqueo. Lo usan `autenticar` y el nuevo
     `ingresarConGoogle`.
   - Para Google, el rechazo:
     - no deriva ninguna clave;
     - anota la bitácora con su `MotivoRechazo`;
     - lanza una excepción propia que se responde 401 con «No pudimos iniciar sesión con esa cuenta de Google.»
   - `ingresarConGoogle` lleva `@Transactional(isolation = READ_COMMITTED, noRollbackFor = <la excepción del
     rechazo>)` y lee primero la fila bloqueada (`FOR UPDATE`), como `autenticar`.
   - `registrarIngresoExitoso()` limpia el contador, como en cualquier ingreso correcto. Esto corrige la frase de
     arriba que decía que no se tocaba.
   - **La credencial se verifica antes, fuera de esa transacción:** primero la llamada a Google o la caché de llaves,
     y después el bloqueo de la fila.
3. **Solo cuentas de las que Google es autoridad.**
   - El correo debe terminar en `@gmail.com` o `@googlemail.com`, o el token debe traer `hd` igual al dominio del
     correo (Workspace).
   - Si no: 401 con «Usa una cuenta de Gmail o de Google Workspace.».
   - El verificador valida además el correo con la misma regla `CORREO_CON_DOMINIO` y el tope de 120 caracteres.
   - La `SolicitudRegistro` armada en el back pasa por el `Validator` de Jakarta. Si hay violaciones, responde el mismo
     400 que el registro normal.
4. **Rutas públicas en las listas que faltaban.**
   - Front: `RUTAS_PUBLICAS` (`web/src/servicios/api.js:175`).
   - Back: la lista exacta de `FiltroCambioClave` (también la usa `FiltroEmpresaActiva`).
   - Así, un 401 de Google no borra la sesión ni muestra «La sesión expiró».
5. **El front conserva los datos del ProblemDetail.**
   - `ErrorApi` guarda el cuerpo completo, en un campo nuevo como `cuerpo`. De ahí salen `correo` y `nombre` del 404
     `SIN_CUENTA`.
   - En el back, los 404 y 409 nuevos salen por `ManejadorErrores` como ProblemDetail, con propiedades `codigo`,
     `correo` y `nombre`.
6. **`Registro.jsx` en modo Google.**
   - `motivos()` no exige correo ni clave.
   - Un 409 `CUENTA_CON_CLAVE`, o cualquier error sin campo visible, va al `Aviso` general. No queda bloqueado en
     silencio.
   - Si `/google/ingreso` entra a una cuenta existente: `borrarSesion()`, luego `guardarSesion` y luego
     `inicioSegunRol`, sin bienvenida.
   - Tras `/registro/google`: lo mismo que el registro normal (`/panel` con bienvenida).
   - `location.state.google` se lee una vez y se limpia con `navigate(…, { replace: true, state: null })`.
7. **Verificación del token.**
   - El `RestOperations` del JWKS tiene tiempos de espera de 5 s (conexión y lectura).
   - Sin `nonce`: un token robado sirve durante su hora de vida, pero está atado a nuestra audiencia, viaja por HTTPS
     en producción y no se guarda. Es un riesgo aceptado y queda escrito en el ADR.
   - Una cadena vacía o en blanco en el ID de cliente equivale a «sin ID».
   - Basta `@Value("${sgip.google.cliente-id:}")`: Spring ya convierte la propiedad en la variable de entorno
     `SGIP_GOOGLE_CLIENTE_ID`.
8. **Textos.** Ciudad y teléfono son opcionales, como hoy. Las cuentas creadas con Google nacen sin `debeCambiarClave`
   (`RegistroPropio`).
