# Entrada con Google: plan de implementación

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Crear un negocio e iniciar sesión con una cuenta Gmail o Workspace, sin contraseña. Los botones se ocultan
mientras no haya ID de cliente.

**Architecture:**
- El front pinta el botón oficial de Google Identity Services y recibe un ID token.
- El back lo verifica con las llaves públicas de Google (`NimbusJwtDecoder`). Vincula la cuenta por `usuarios.google_sub`
  y reutiliza `ServicioRegistro` y `ServicioSesion`.
- Sin ID de cliente, `GET /api/v1/auth/google` responde `null` y el front no muestra nada.

**Tech Stack:** Spring Boot 4.1.2 (Java 25), `spring-security-oauth2-jose`, Flyway/MySQL, React 18, Vitest y Playwright
(Chrome).

**Spec:** `docs/superpowers/specs/2026-12-24-registro-google-design.md`. Su sección final, «Decisiones tras la revisión
EGM», manda sobre todo lo demás.

## Global Constraints

- Dependencia nueva única y autorizada: `org.springframework.security:spring-security-oauth2-jose`, sin versión (la
  pone el parent).
- No leer ni editar `application.yml` ni `.env`. La propiedad es `@Value("${sgip.google.cliente-id:}")`. Una cadena
  vacía o en blanco equivale a «sin ID».
- Las pruebas nunca llaman a Google. Los tokens de prueba se firman con una llave RSA generada en la prueba.
- Rutas nuevas, todas públicas:
  - `GET /api/v1/auth/google`
  - `POST /api/v1/auth/google/ingreso`
  - `POST /api/v1/auth/registro/google`
- Textos exactos:
  - Credencial inválida: «No pudimos confirmar tu cuenta de Google. Vuelve a intentarlo.»
  - Cuenta no usable: «No pudimos iniciar sesión con esa cuenta de Google.»
  - Correo sin autoridad de Google: «Usa una cuenta de Gmail o de Google Workspace.»
  - 409 `CUENTA_CON_CLAVE`: «Ese correo ya tiene una cuenta con contraseña. Entra con tu correo y tu contraseña.»
  - Credencial vencida en el registro: «Vuelve a elegir tu cuenta de Google».
- TDD. Commits `test:` → `feat:`, con `git add` y rutas explícitas. Trailer `Co-Authored-By: Claude Opus 5.5
  <noreply@anthropic.com>`. Nunca `--no-verify`.
- Front: colores solo de `tokens.css`, `impeccable` en modo Operate, botón oficial de Google sin recolorear. Nunca
  `npm install` ni `npm ci`, porque `web/node_modules` es un enlace.
- No tocar `docs/informe/*`, `*.docx` ni `*.pdf`, `docs/mockups/svg/Logo-*` ni `.superpowers/` (salvo el informe del
  agente).
- Back: `cd backend && ./mvnw -q test` (o `mvnw.cmd`). Front, desde `web/`: `node node_modules/vitest/vitest.mjs run`,
  `npm run lint` y `npm run build`.

## Review Focus

1. **Toma anticipada.** Hay una cuenta con clave para `ana@gmail.com` y llega una credencial de Google de
   `ana@gmail.com` con otro `sub`: responde 409 `CUENTA_CON_CLAVE` y no abre sesión (Task 1).
2. **Credencial adulterada o ajena.** Firma de otra llave, `aud` distinto, `iss` distinto, vencida o con
   `email_verified=false`: siempre 401, sin sesión ni cookie (Task 1).
3. **Sin ID de cliente.** No aparece ningún botón y nada llama a Google. El registro y el ingreso con clave siguen
   iguales (Tasks 1, 2 y 3).
4. **401 de Google con sesión vieja en el navegador.** No borra la sesión ni muestra «La sesión expiró»; aparece el
   aviso del formulario (Task 2).
5. **Registro en modo Google con 409 o 400.** El error se ve en el `Aviso` general y el botón no queda bloqueado
   (Task 2).

---

### Task 1: Back

**Files:**
- Modify: `backend/pom.xml` (dependencia).
- Create: `backend/src/main/resources/db/migration/V59__google_sub.sql`:
  `ALTER TABLE usuarios ADD COLUMN google_sub VARCHAR(255) NULL`, con índice único `uq_usuarios_google_sub`.
- Modify: `modelo/Usuario.java` (campo `googleSub` y `vincularGoogle(String sub)`) y `datos/UsuarioRepositorio.java`
  (`Optional<Usuario> bloquearPorGoogleSub(String sub)`, con el mismo `FOR UPDATE` que `bloquearPorCorreo`).
- Create, en `logica/google/`:
  - `IdentidadGoogle` (record `correo, nombre, sub`);
  - `VerificadorGoogle` (interfaz);
  - `VerificadorGoogleJwt`;
  - `CredencialGoogleInvalidaException`;
  - `CorreoSinAutoridadGoogleException`;
  - `CuentaConClaveException`;
  - `SinCuentaGoogleException` (con `correo` y `nombre`);
  - `ConfiguracionGoogle` (el bean del decodificador con `RestTemplate` de 5 s de conexión y 5 s de lectura, y el
    `clienteId`).
- Modify: `logica/ServicioAutenticacion.java`.
  - Extraer `exigirCuentaUsable(Usuario, String correo, String origen, Rechazo rechazo)`, o una forma equivalente sin
    duplicar reglas: inactiva, vencimiento del bloqueo y bloqueada.
  - Agregar `ingresarConGoogle(IdentidadGoogle, String origen, String dispositivo): Ingreso`.
- Modify: `logica/registro/ServicioRegistro.java`: `registrarConGoogle(SolicitudRegistroGoogle, IdentidadGoogle,
  String direccion, String dispositivo)`. Arma la `SolicitudRegistro` con una clave aleatoria (32 bytes de
  `SecureRandom` en Base64 URL), la valida con el `Validator` de Jakarta y la pasa por `registrar`. Luego vincula
  `googleSub` dentro de la misma transacción de `AltaConSesion` (agregar un parámetro opcional `googleSub` a
  `AltaConSesion.crear` es aceptable).
- Create: `api/dto/SolicitudRegistroGoogle.java` (credencial, más los campos del negocio y `nombre` y
  `terminosVersion`, con las validaciones de `SolicitudRegistro`), `api/dto/SolicitudIngresoGoogle.java`
  (`credencial`, `@NotBlank`, máximo 4096) y `api/dto/ConfiguracionGooglePublica.java` (`clienteId`).
- Modify: `api/AutenticacionControlador.java` (las tres rutas; la verificación va antes de llamar al servicio
  transaccional), `api/ManejadorErrores.java` (los ProblemDetail nuevos: 401, 404 `SIN_CUENTA` con `correo` y
  `nombre`, y 409 `CUENTA_CON_CLAVE`), `config/ConfiguracionSeguridad.java` (`permitAll`) y `config/FiltroCambioClave.java`
  (la lista exacta de rutas públicas, que también usa `FiltroEmpresaActiva`).
- Test: `VerificadorGoogleJwtTest`, ampliaciones de `ServicioAutenticacionTest` y de los tests de registro, y
  `AutenticacionControladorTest` (o un `AutenticacionGoogleControladorTest` nuevo).

**Interfaces (produce):**
- `GET /api/v1/auth/google` → `200 {"clienteId": string|null}`.
- `POST /api/v1/auth/google/ingreso` con `{"credencial"}`:
  - `200 RespuestaLogin` más la cookie de sesión;
  - `401` con `codigo` `CREDENCIAL_GOOGLE`, `SIN_AUTORIDAD_GOOGLE` o `CUENTA_NO_USABLE`;
  - `404 {codigo:"SIN_CUENTA", correo, nombre}`;
  - `409 {codigo:"CUENTA_CON_CLAVE"}`.
- `POST /api/v1/auth/registro/google` con `SolicitudRegistroGoogle`:
  - `201 RespuestaLogin` más la cookie;
  - `400` por validación;
  - `401` como el anterior;
  - `409` `CUENTA_CON_CLAVE` o documento repetido;
  - `429` por el tope.
- Todos los errores son ProblemDetail con la propiedad `codigo` y el `detail` igual al texto exacto de Global
  Constraints.

- [ ] **Step 1: Pruebas en rojo.** Firmar tokens con un `RSAKey` generado y probar el verificador con
  `NimbusJwtDecoder.withPublicKey`.
  - `VerificadorGoogleJwtTest`:
    - acepta un token válido de `x@gmail.com` y devuelve `IdentidadGoogle("x@gmail.com", nombre, sub)` con el correo
      en minúsculas;
    - rechaza, con `CredencialGoogleInvalidaException`, cada uno de estos casos: firma de otra llave, `aud` ajeno,
      `iss` ajeno, vencido, `email_verified=false`, sin `email`, credencial en blanco y credencial de más de 4096
      caracteres;
    - lanza `CorreoSinAutoridadGoogleException` para `x@yahoo.com` sin `hd`;
    - acepta `x@empresa.co` con `hd=empresa.co`;
    - rechaza `x@empresa.co` con `hd=otra.co`;
    - con el ID de cliente en blanco, rechaza todo.
  - Servicio y controlador, con un `VerificadorGoogle` falso:
    - registro con Google: crea la empresa y el admin, guarda `google_sub` y abre la sesión (201 y cookie);
    - después, `/google/ingreso` con el mismo `sub` responde 200;
    - con un `sub` desconocido y un correo existente (cuenta con clave): 409 `CUENTA_CON_CLAVE`;
    - con `sub` y correo desconocidos: 404 `SIN_CUENTA` con `correo` y `nombre`;
    - con una cuenta vinculada pero inactiva o bloqueada: 401 `CUENTA_NO_USABLE` y bitácora con su motivo, que se
      confirma pese al rechazo;
    - `/registro/google` con un correo que ya existe: 409 `CUENTA_CON_CLAVE`;
    - `/registro/google` sin `razonSocial`: 400;
    - `GET /auth/google` con el ID vacío responde `{"clienteId":null}`, y con un ID configurado responde ese ID;
    - las tres rutas son accesibles sin sesión y ninguna se bloquea por `FiltroCambioClave`.
  - Pruebas de regresión: las de ingreso con clave siguen verdes sin cambios.
- [ ] **Step 2:** Correrlas y ver que fallan por la razón correcta.
- [ ] **Step 3:** Implementar según las interfaces y la spec.
- [ ] **Step 4:** Suite completa del back en verde.
- [ ] **Step 5:** Commits `test:` y luego `feat:`.

### Task 2: Front

**Files:**
- Modify: `web/src/servicios/api.js`.
  - `ErrorApi` gana `cuerpo`, que es el objeto JSON completo de la respuesta de error.
  - `RUTAS_PUBLICAS` agrega `/auth/google`, `/auth/google/ingreso` y `/auth/registro/google`.
- Create: `web/src/servicios/google.js`:
  - `clienteGoogle(): Promise<string|null>`, con memoria por carga;
  - `cargarGoogle(): Promise<void>`, que inyecta `https://accounts.google.com/gsi/client` una sola vez y rechaza si
    falla.
- Create: `web/src/componentes/comun/BotonGoogle.jsx`: `BotonGoogle({ accion: 'registro'|'ingreso', alRecibir })`.
  - Devuelve `null` sin ID o si el script falla.
  - Con ID llama a `initialize({ client_id, callback })` y a `renderButton` con `text` `signup_with` o `signin_with`,
    `locale: 'es'`, y `theme` `outline` en claro o `filled_black` en oscuro.
  - Arriba va el divisor «o».
- Modify: `web/src/paginas/Acceso.jsx`.
  - `BotonGoogle accion="ingreso"` va bajo el formulario.
  - Con 200: `guardarSesion` e `inicioSegunRol`.
  - Con 404 `SIN_CUENTA`: `navigate('/registro', { state: { google: { credencial, correo, nombre } } })`.
  - Con 401 o 409: el texto de `detail` va en el `Aviso`.
- Modify: `web/src/paginas/Registro.jsx`: `BotonGoogle accion="registro"` arriba y el modo Google, según el punto 6 de
  las decisiones de la spec.
- Test: `servicios/google.prueba.js`, `componentes/comun/BotonGoogle.prueba.jsx`, `paginas/Acceso.prueba.jsx`,
  `paginas/Registro.prueba.jsx` y `servicios/api.prueba.js`. Simular `window.google.accounts.id` y `fetch`.

**Interfaces:**
- Consumes: las rutas y códigos de la Task 1.
- Produces: `BotonGoogle` y `clienteGoogle`.

- [ ] **Step 1: Pruebas en rojo.**
  - `BotonGoogle`:
    - con `clienteId: null` no pinta nada y no inyecta el script;
    - con ID inyecta el script una vez y llama a `renderButton` con `text: 'signin_with'` o `'signup_with'`;
    - si el script falla, no pinta nada.
  - `api`:
    - un 401 de `/auth/google/ingreso` con una sesión guardada no borra la sesión ni envía `X-SGIP-Usuario`;
    - el `ErrorApi` trae `cuerpo.correo`.
  - `Acceso`:
    - con la credencial y un 200, guarda la sesión y navega al inicio del rol (un VENDEDOR va a `/caja`);
    - con 404 `SIN_CUENTA`, navega a `/registro` con `state.google`;
    - con 409, muestra el texto exacto de `CUENTA_CON_CLAVE`.
  - `Registro`:
    - con `state.google` entra en modo Google: muestra «Tu cuenta de Google: ana@gmail.com», no muestra campos de
      contraseña y deja el nombre prellenado;
    - enviar llama a `/auth/registro/google` sin `correo` ni `clave`;
    - si `/google/ingreso` responde 200, navega con `inicioSegunRol` y sin bienvenida;
    - un 409 en modo Google se ve en el `Aviso` general, y un segundo envío vuelve a llamar al back;
    - un 401 en modo Google sale del modo y muestra «Vuelve a elegir tu cuenta de Google»;
    - «Usar otro correo» sale del modo;
    - `state.google` se limpia tras leerse.
- [ ] **Step 2:** Correrlas y ver que fallan.
- [ ] **Step 3:** Implementar. Revisar a ojo `/acceso` y `/registro` en claro y oscuro, a 1440 y a 390 px. Para ver el
  botón sin Google real, simular `window.google` en una captura.
- [ ] **Step 4:** Suite completa de Vitest, lint y build en verde.
- [ ] **Step 5:** Commits.

### Task 3: Muestra, documentación y e2e

**Files:**
- Modify: `muestra/lib/muestra.sh`.
  - Antes de arrancar el back, si existe `$DATOS/google-cliente-id.txt` (`.muestra-datos/`), lee su primera línea sin
    espacios y exporta `SGIP_GOOGLE_CLIENTE_ID`.
  - Si no existe, no hace nada.
- Modify: `muestra/LEEME.md` (cómo activar Google en la muestra: crear ese archivo, abrir `http://localhost:5173` y
  dar los orígenes autorizados), `docs/manual-tecnico.md` (configuración del ID de cliente para despliegue),
  `docs/api.md` (las tres rutas) y `docs/diccionario-de-datos.md` (`google_sub`).
- Create: `docs/decisiones/ADR-0041-entrada-con-google.md`. Cubre:
  - el enfoque A y los descartes B y C;
  - la dependencia;
  - qué datos llegan de Google y que no se guarda ningún token;
  - el vínculo por `sub` y por qué no se vinculan cuentas con clave (toma anticipada);
  - la regla Gmail/Workspace;
  - el riesgo aceptado de no usar `nonce`.
- Modify: `web/e2e/` (spec nueva o la del registro): sin ID de cliente, `/acceso` y `/registro` no muestran ningún botón
  de Google y no se pide `accounts.google.com`.
- Test: la prueba de `muestra.sh`, si existe una suite de shell (`muestra/pruebas` o similar). Si no hay, la verificación
  manual que corre el orquestador.

- [ ] **Step 1:** Prueba e2e en rojo y, si aplica, la prueba del script.
- [ ] **Step 2:** Implementar el script y escribir los documentos.
- [ ] **Step 3:** Commits `test:`, `feat:` y `docs:`.

## Decisiones tras la revisión EGM del plan (2026-12-24). Mandan sobre las tareas.

1. **Correo repetido en `/registro/google`.**
   - `ServicioRegistro` extrae su cuerpo a un método interno que recibe `googleSub` (puede ser null) y el tipo de
     rechazo por correo repetido.
   - `registrar(s, dir, disp)` delega con `googleSub=null` y `CorreoRepetidoException`, igual que hoy.
   - `registrarConGoogle` delega con el `sub` y `CuentaConClaveException`.
   - El orden se mantiene: términos, luego tope, luego correo, luego documento, luego alta.
   - `AltaConSesion.crear` recibe `googleSub` (puede ser null) y lo vincula en su transacción.
2. **Errores.**
   - Se agrega `CuentaNoUsableGoogleException`, que es la del `noRollbackFor`.
   - `detail` de `SIN_CUENTA`: «Aún no tienes un negocio creado con esta cuenta de Google.»
   - **No hay `Validator` programático.** El correo del token lo valida el verificador (`CORREO_CON_DOMINIO` y
     máximo 120). El resto lo valida `@Valid` sobre `SolicitudRegistroGoogle`. La clave aleatoria siempre cumple.
   - La propiedad `codigo` solo es obligatoria en los errores nuevos. Los 400, 409 de documento y 429 reutilizados
     quedan como están.
3. **`FiltroCambioClave`:** se agrega una rama que deja pasar `GET /api/v1/auth/google`, además de las dos POST nuevas
   en su lista.
4. **Pruebas existentes.**
   - Se actualizan los slices que construyen el controlador o el contexto: `AutenticacionControladorTest`,
     `RegistroControladorTest`, `RecuperacionControladorTest`, `SesionEnCookieTest` y `AutorizacionPorRolTest`.
     Agregan `@MockitoBean VerificadorGoogle` o lo que pida su forma actual.
   - En el front, `Acceso.prueba.jsx` y `Registro.prueba.jsx` simulan el módulo `BotonGoogle`, con un botón de prueba
     que llama `alRecibir('cred-prueba')`. Así no dependen de `clienteGoogle` ni de `window.google`. `BotonGoogle` se
     prueba en su propio archivo.
5. **E2e.** Es una prueba de regresión, no un paso en rojo. Se escribe y debe pasar.
6. **Origen en la muestra.**
   - Si existe `.muestra-datos/google-cliente-id.txt`, `muestra.sh` abre `http://localhost:<puerto>` en lugar de
     `http://127.0.0.1:<puerto>`.
   - El LEEME dice que el origen autorizado es `http://localhost:5173` y que con otro puerto el botón de Google no
     funcionará.
   - Es un riesgo aceptado y documentado: el botón falla si la muestra no consigue el 5173.
