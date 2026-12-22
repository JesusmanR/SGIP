# Registro de autoservicio Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** que cada administrador cree su negocio en `/registro`, entre de una vez con 30 días de prueba y pueda elegir cualquier plan.

**Architecture:** el alta de la plataforma se extrae a un núcleo (`AltaDeEmpresa`) que comparten la plataforma y un servicio público de registro con tope por origen. «Mi plan» distingue «por elegir» (empresa en prueba) de «contratado», y la plataforma activa con el plan a la vista.

**Tech Stack:** Java 25, Spring Boot 4.1.2, MySQL + Flyway, JUnit 5 + Mockito; React 18, Vite 8, Vitest, Playwright (solo Chrome).

**Spec:** `docs/superpowers/specs/2026-12-21-registro-autoservicio-design.md`. Manda sobre este plan.

## Global Constraints

- TDD: prueba roja por la razón correcta, código mínimo, suite en verde. Commits en español (`test:`, `feat:`, `refactor:`, `docs:`).
- Trabajar solo en `C:/dev/SGIP-registro`, rama `feat/registro`. `git add` con rutas explícitas; nunca `.superpowers/`, `docs/informe/*`, `SGIP_*`, `Logo-*`. Sin `--no-verify`. No hacer push ni merge.
- No leer `application.yml` ni `.env`, no buscar credenciales, no usar MySQL ni el puerto 3306. Las pruebas `conBase` solo se compilan aquí (`./mvnw -q test-compile`) y corren en CI.
- No usar `C:/dev/SGIP-muestra` ni `muestra/lib/muestra.sh`. `web/node_modules` es un enlace a otra carpeta: no ejecutar `npm install` ni `npm ci`.
- Sin dependencias nuevas. Colores solo con variables de `web/src/estilos/tokens.css`.
- Textos de pantalla en español, con «tú», copiados tal cual del spec §5.1, §6.1 y §6.3.
- Comentarios y Javadoc en español, donde expliquen el porqué, con el estilo del archivo.
- Ningún log, `toString` ni mensaje lleva la contraseña.
- Versión de los términos: `2026-12-21`. Tope: 10 intentos por hora y origen.
- Comprobación del backend: `cd backend && ./mvnw -q test -DexcludedGroups=conBase && ./mvnw -q test-compile`. Del front: `cd web && npx vitest run && node node_modules/eslint/bin/eslint.js src e2e && npm run build`.

## Review Focus

1. Correo con mayúsculas o espacios (`" Ana@Tienda.CO "`): se guarda en minúsculas, choca con el existente y entra bien después (Tarea 2).
2. Documento con puntos (`900.123.456`) igual a uno guardado sin puntos o con dígito de verificación de semilla (`900123456-1`): 409, no una segunda empresa (Tarea 2).
3. La sesión de otra persona sigue en el navegador al terminar el registro: la pantalla no muestra nombre, logo ni venta pendiente de la anterior (Tarea 4).
4. Ciudad y teléfono en blanco o con solo espacios: se guardan nulos y el registro termina (Tarea 2).
5. El cliente cambia su elección mientras la plataforma confirma la activación: ni se aplica a ciegas ni se pierde (Tarea 3).

---

### Task 1: Núcleo compartido del alta

**Files:**
- Create: `backend/src/main/java/co/com/bspstore/sgip/logica/AltaDeEmpresa.java`
- Modify: `logica/ServicioPlataforma.java` (`darDeAlta` y constructor)
- Test: `backend/src/test/java/co/com/bspstore/sgip/logica/AltaDeEmpresaTest.java` (nuevo) y las pruebas que construyen `ServicioPlataforma`: `ServicioPlataformaTest`, `PeriodoDePruebaConBaseTest`, `CambioDeActivoConcurrenteConBaseTest`, `ClientesConBaseTest`, `MediosPagoConBaseTest` (buscar más con grep)

**Interfaces — Produces:**

```java
@Component
public class AltaDeEmpresa {
    public AltaDeEmpresa(RepositorioPlataforma plataforma, UsuarioRepositorio usuarios, RolRepositorio roles, Clock reloj)

    /** Quién responde por el alta en la bitácora y si el administrador debe cambiar su clave al entrar. */
    public sealed interface Origen {
        record Plataforma(Integer responsableId) implements Origen {}  // motivo «administrador inicial <correo>», cambio de clave obligatorio
        record RegistroPropio() implements Origen {}                   // responsable = el administrador creado, motivo «registro propio», sin cambio de clave
    }
    public record Alta(Integer empresaId, Usuario administrador) {}

    @Transactional(propagation = Propagation.MANDATORY)
    public Alta crear(SolicitudAltaEmpresa solicitud, Origen origen)
}
```

Constructor nuevo: `ServicioPlataforma(RepositorioPlataforma, UsuarioRepositorio, AltaDeEmpresa, Clock, PoliticaDeBloqueo)`.

`ServicioPlataforma.darDeAlta(SolicitudAltaEmpresa)` conserva firma, textos y respuesta: llama a `crear(solicitud, new Origen.Plataforma(responsable()))` y devuelve `plataforma.buscar(...)`.

- [ ] **Step 1: pruebas rojas** en `AltaDeEmpresaTest` (Mockito, reloj fijo; `usuarios.save` asigna el id 31 con `thenAnswer` y `ReflectionTestUtils.setField`, patrón de `ServicioProductoTest:163`; sin id, el responsable esperado y el real serían los dos `null`):
  - `delegadaPorLaPlataformaExigeCambiarLaClave`: `assertTrue(alta.administrador().isCambioClaveRequerido())`; `registrar(1, empresaId, EMPRESA_ALTA, "empresas", "900123456", null, "PRUEBA", "administrador inicial ana@tienda.co")`.
  - `elRegistroPropioNoExigeCambiarLaClaveYRespondeElNuevoAdministrador`: `assertFalse(...isCambioClaveRequerido())`; el responsable de `registrar` es `eq(31)` y el motivo es `"registro propio"`.
  - `crearExigeUnaTransaccionAbierta`: por reflexión, `propagation() == MANDATORY`.
  - `unCorreoRepetidoNoEscribeNada` y `unDocumentoRepetidoNoEscribeNada`: excepción y `never()` sobre `insertarEmpresa`.
- [ ] **Step 2:** `./mvnw -q test -Dtest=AltaDeEmpresaTest` falla porque la clase no existe.
- [ ] **Step 3:** mover los pasos 1 a 7 de `darDeAlta` a `AltaDeEmpresa.crear`, con sus comentarios. Para no exigir cambio de clave usar `Usuario.cambiarClave(hash)`, que ya apaga la marca; no añadir un setter. `responsable()` se queda en `ServicioPlataforma`.
- [ ] **Step 4:** adaptar los constructores de las pruebas sin cambiar sus aserciones. En ellas `AltaDeEmpresa` se construye con `new` y **el mismo reloj** de la prueba; nunca con `@Autowired` (sin transacción abierta, `MANDATORY` fallaría y solo se vería en CI) ni como mock. Comprobación del backend en verde.
- [ ] **Step 5:** commits `test: …` y `refactor: el alta de una empresa vive en AltaDeEmpresa`.

---

### Task 2: Endpoint público de registro

**Files:**
- Create: `backend/src/main/resources/db/migration/V58__aceptacion_de_terminos.sql`
- Create en `backend/src/main/java/co/com/bspstore/sgip/`: `api/dto/SolicitudRegistro.java`, `logica/registro/ServicioRegistro.java`, `logica/registro/TopeDeRegistro.java`, `logica/registro/AltaConSesion.java`, `logica/registro/OrigenDeRegistro.java`, `logica/registro/TerminosDelServicio.java`, `logica/LimiteDeRegistroException.java`, `logica/TerminosDesactualizadosException.java`
- Modify: `modelo/Usuario.java`, `modelo/MotivoRechazo.java`, `api/AutenticacionControlador.java`, `api/ManejadorErrores.java`, `config/ConfiguracionSeguridad.java`, `config/FiltroCambioClave.java`, `datos/RepositorioCodigosRecuperacion.java` o un repositorio propio para el conteo, `docs/api.md`, `docs/diccionario-de-datos.md`
- Test: `logica/registro/ServicioRegistroTest`, `TopeDeRegistroTest`, `OrigenDeRegistroTest`, `api/RegistroControladorTest`, `api/RutasPublicasTest`, `config/FiltroCambioClaveTest`, `config/FiltroEmpresaActivaTest`, `datos/RegistroConBaseTest`; y las que dependen del constructor del controlador: `AutenticacionControladorTest` (argumento nuevo) y `SesionEnCookieTest`, `RecuperacionControladorTest`, `AutorizacionPorRolTest` (`@MockitoBean ServicioRegistro`)

**Interfaces:**
- Consumes: `AltaDeEmpresa.crear(solicitud, new Origen.RegistroPropio())` → `Alta(empresaId, administrador)`; `ServicioSesion.abrir(Usuario, String origen, String dispositivo)`; `AuditoriaAcceso.evento(...)` y `.exitoso(Usuario, String)`; `RespuestaLogin.de(Usuario, String)`; `CookieDeSesion.emitir(token, cookieSegura)`.
- Produces:

```java
public record SolicitudRegistro(String razonSocial, TipoDocumentoEmpresa tipoDocumento, String nit, String ciudad, String telefono,
                                String nombre, String correo, String clave, String terminosVersion) // toString sin la clave
public final class TerminosDelServicio { public static final String VERSION = "2026-12-21"; }
public final class OrigenDeRegistro { public static String de(String direccion); } // IPv4 igual; IPv6 → su /64; nulo → "(desconocido)"; ≤ 60
public class TopeDeRegistro { static final int INTENTOS_POR_HORA = 10; public void exigir(String correo, String origen); } // no transaccional
public class AltaConSesion { @Transactional(isolation = READ_COMMITTED) public ServicioAutenticacion.Ingreso crear(SolicitudRegistro s, String origen, String dispositivo); }
public class ServicioRegistro { public ServicioAutenticacion.Ingreso registrar(SolicitudRegistro s, String direccion, String dispositivo); } // no transaccional
Usuario.aceptarTerminos(String version, LocalDateTime en)
MotivoRechazo.REGISTRO_INTENTO
```

Tipos de error: `urn:sgip:registro:limite` (429, título «Demasiados intentos»), `urn:sgip:registro:terminos` (400). El resto reutiliza los existentes. Textos: spec §5.1.

- [ ] **Step 1: pruebas rojas de lógica.**
  - `OrigenDeRegistroTest`: `203.0.113.7` igual; `2001:db8:1:2:aaaa::1` y `2001:db8:1:2:bbbb::9` dan lo mismo; `2001:db8:1:3::1` da otro; `::ffff:203.0.113.7` da `203.0.113.7`; `null` y `" "` dan `(desconocido)`; una zona (`fe80::1%eth0`) no falla.
  - `TopeDeRegistroTest`: con conteo 10 pasa y con 11 lanza `LimiteDeRegistroException`; `inOrder`: primero guarda la fila `REGISTRO_INTENTO` (`exitoso=false`, sin usuario) y después cuenta desde `ahora − 1 h` en hora de Bogotá.
  - `ServicioRegistroTest`:
    - `unDocumentoMalEscritoNoGastaIntento` y `unosTerminosViejosNoGastanIntento`: `verifyNoInteractions(tope)`;
    - `superadoElTopeNoConsultaNiEscribeNada`: `verifyNoInteractions(usuarios, plataforma, alta)`;
    - `compruebaElCorreoAntesQueElDocumento`: con los dos repetidos lanza `CorreoRepetidoException` con «Ese correo ya tiene una cuenta. Inicia sesión o recupera tu contraseña.»;
    - `documentoRepetido`: «Ya hay un negocio registrado con ese número de documento.»;
    - `elCorreoLlegaEnMinusculasYSinEspacios`; `ciudadYTelefonoEnBlancoSonNulos`.
  - `AltaConSesion` (con Mockito): la solicitud al núcleo lleva `plan = null`, `correoContacto` = el correo; el usuario queda con versión `2026-12-21` y fecha; abre la sesión; guarda `AuditoriaAcceso.exitoso`; `@Transactional` con `READ_COMMITTED` (por reflexión, como hagan otras pruebas del repo).
- [ ] **Step 2:** fallan por clases inexistentes.
- [ ] **Step 3:** implementar. `TopeDeRegistro.exigir` no es transaccional: `auditoria.save` confirma por sí solo y el conteo es otra lectura. El conteo es `origen = :origen AND motivo = 'REGISTRO_INTENTO' AND fecha >= :desde`.
- [ ] **Step 4: pruebas rojas de web** en `RegistroControladorTest` (patrón de `RecuperacionControladorTest`/`SesionEnCookieTest`):
  - 201 con `Set-Cookie` y el cuerpo de `RespuestaLogin`, sin pedir cambio de clave;
  - `" Ana@Tienda.CO "` da 201: el patrón admite espacios alrededor y pide al menos dos caracteres tras el último punto;
  - 400 por cada campo de la tabla del spec, incluidos `juan@gmail` y `juan@gmail.c`, clave de 7 y de 101 y `terminosVersion` ausente;
  - 400 `documento-invalido` y `registro:terminos`; 409 `correo-repetido` y `nit-repetido`; 429 `registro:limite`;
  - un cuerpo con `"plan":"PRO","estado":"ACTIVA","rol":"SUPER_ADMIN"` da 201 y el servicio recibe la solicitud sin ellos;
  - `GET` a la ruta sin sesión da 401;
  - con la cookie **y** `X-SGIP-Usuario` de una empresa vencida, de una desactivada y de alguien con cambio de clave pendiente: 201.
- [ ] **Step 5:** implementar `POST /api/v1/auth/registro` en `AutenticacionControlador` (`@ResponseStatus(CREATED)`), los dos manejadores, el `permitAll` exacto y `RUTA_REGISTRO` en `esRutaDeLaCuenta`. Actualizar los Javadoc que cuentan las rutas públicas.
- [ ] **Step 6:** V58 con las dos columnas nulas en `usuarios` y `CONSTRAINT ck_usuarios_terminos CHECK ((terminos_version IS NULL) = (terminos_aceptados_en IS NULL))`, con cabecera como las demás. Mapear en `Usuario`.
- [ ] **Step 7:** `RegistroConBaseTest` (patrón y etiqueta de `CodigosRecuperacionConBaseTest` y `AltasSimultaneasConBaseTest`; limpia lo que crea):
  - `quedaConLoMismoQueUnaCreadaPorLaPlataforma`: medios de pago, consumidor final, proveedor y categoría genéricos, configuración y suscripción `EMPRENDE` con `fin_prueba` = hoy + 30;
  - `laBitacoraNombraAlNuevoAdministrador`; `guardaLaVersionYLaFechaDeLosTerminos`;
  - `unRepetidoNoDejaEmpresaPeroSiCuentaElIntento`, con `900.123.456` frente a uno guardado `900123456-1`;
  - `entraConSuClaveSinCambiarla`;
  - `quinceIntentosALaVezDejanPasarDiezComoMaximo` (además, todo rechazo es `LimiteDeRegistroException` y quedan 15 filas `REGISTRO_INTENTO`; cada prueba usa su propio origen); `dosAltasDistintasALaVezTerminanBien`.
- [ ] **Step 8:** `docs/api.md` (endpoint, errores y que ya hay un límite en el registro) y diccionario (dos columnas; el responsable de `EMPRESA_ALTA` puede ser el propio administrador). Comprobación del backend en verde.
- [ ] **Step 9:** commits por ciclo; el último `feat: cada administrador puede registrar su negocio`.

---

### Task 3: Elegir plan en prueba y activar con el plan a la vista

**Files:**
- Modify en `backend/src/main/java/co/com/bspstore/sgip/`: `logica/SituacionDePlan.java`, `logica/ServicioPlan.java`, `logica/ServicioMiPlan.java`, `api/dto/MiPlan.java`, `logica/ServicioPlataforma.java`, `datos/RepositorioPlataforma.java`, `api/PlataformaControlador.java`, `docs/api.md`
- Create: `api/dto/SolicitudActivacion.java`
- Test: `ServicioMiPlanTest`, `ServicioPlanTest` (o donde se pruebe `situacionDe`), `ServicioPlataformaTest`, `EmpresaPlanControladorTest`, `PlataformaAutorizacionTest`, `PlanApiConBaseTest`

**Interfaces — Produces:**
- `MiPlan` gana `boolean porElegir` justo después de `enPrueba`; `SituacionDePlan` también.
- `record SolicitudActivacion(@Size(max = 200) String motivo, Plan plan)`, los dos opcionales. `SolicitudCambioEstado` queda para `desactivar`.
- `ServicioPlataforma.activar(Integer empresaId, String motivo, Plan planONull)`.
- `RepositorioPlataforma.limpiarSolicitudDePlanSiEs(Integer empresaId, Plan plan)` y `cambiarPlanConservandoSolicitud(Integer empresaId, Plan plan)`; `cambiarPlan` no cambia.
- `activar` sin suscripción: sin `plan`, activa como hoy; con `plan`, `RecursoNoEncontradoException("La empresa no tiene una suscripción.")`.

Reglas exactas: spec §5.6.

- [ ] **Step 1: pruebas rojas.**
  - `ServicioMiPlanTest`: con estado `PRUEBA` pedir el guardado se acepta (vigente y vencida) y con `ACTIVA` da «Ya tienes el plan Emprende.»; `inOrder`: `bloquearSuscripcion` antes de `estadoDe`; `porElegir` se copia de la situación. En la prueba existente de la línea 189, stub explícito `estadoDe → ACTIVA` y `enPrueba = false`.
  - `ServicioPlanTest`, sobre `situacionDe`: `porElegir` es `true` en prueba vigente y vencida y `false` en `ACTIVA`, en `DESACTIVADA` y sin suscripción.
  - `PlanApiConBaseTest:215` y `:232` describen reglas que ahora solo rigen con la empresa activa: ponen antes `empresas.estado = 'ACTIVA'`, y se añade el caso en `PRUEBA` de cada una.
  - Las llamadas existentes a `activar` en `ServicioPlataformaTest` pasan `null` como tercer argumento, con las mismas aserciones.
  - `ServicioPlataformaTest`:
    - `activarConElPlanPedidoLoGuardaYLimpiaLaSolicitud` (anota `CAMBIO_PLAN` y `EMPRESA_ACTIVACION`);
    - `activarConOtroPlanDejaLaSolicitudPendiente`;
    - `activarSinPlanConservaElGuardado` y limpia la solicitud solo si es ese mismo;
    - `activarUnaActivaNoCambiaNadaTampocoElPlan`;
    - `activarTomaLaSuscripcionAntesQueLaEmpresa`;
    - `cambiarAlPlanPedidoEnPruebaConservaLaSolicitud`; `descartarLaSolicitudEnPruebaLaLimpia` (mandar el guardado); `cambiarPlanConLaEmpresaActivaLimpiaComoHoy`.
  - Web: `POST …/activar` con `{"plan":"CRECE"}`, sin cuerpo, y con `{"plan":"BASICO"}` (400).
  - conBase en `PlanApiConBaseTest`: pedir Emprende en prueba, activar con Emprende y leer `solicitado` nulo y `porElegir` `false`.
- [ ] **Step 2:** fallan por la razón esperada.
- [ ] **Step 3:** implementar. `desactivar` sigue por `cambiarEstado` sin tomar la suscripción.
- [ ] **Step 4:** `docs/api.md`; comprobación del backend en verde; commits.

---

### Task 4: Pantallas `/registro` y `/terminos`

**Files:**
- Create: `web/src/paginas/Registro.jsx`, `web/src/paginas/Registro.prueba.jsx`, `web/src/paginas/publico/Terminos.jsx`, `web/src/paginas/publico/terminos.js`, `web/src/paginas/publico/Terminos.prueba.jsx`, `web/src/componentes/Bienvenida.jsx` y su prueba
- Modify: `web/src/App.jsx`, `web/src/servicios/api.js`, `web/src/paginas/Acceso.jsx`, `web/src/paginas/Panel.jsx`, `web/src/landing/Landing.jsx`, `web/src/estilos/acceso.css` y las pruebas de cada uno

**Interfaces:**
- Consumes: `POST /auth/registro` (Tarea 2) con `{ razonSocial, tipoDocumento, nit, ciudad, telefono, nombre, correo, clave, terminosVersion }`; errores por `ErrorApi.estado` y `.tipo`.
- Produces: `api.registrar(datos)`; `TERMINOS = { version: '2026-12-21', fecha, responsable: { nombre: null, documento: null, correo: null }, secciones: [{ titulo, parrafos: [] }] }`; estado de navegación `{ bienvenida: true }` hacia `/panel`.

Skill `impeccable`, modo Operate. Boceto, textos y comportamiento: spec §6.1 y §6.2. Reutilizar `Campo`, `Aviso`, `EntradaClave` y el patrón de `FormularioEmpresa.jsx`; si `FORMA_DE_CORREO` queda en tres sitios, llevarla a un módulo común.

- [ ] **Step 1: pruebas rojas de `Registro.prueba.jsx`:**
  - envía exactamente el cuerpo de arriba, sin repetición de la clave, con `ciudad`/`telefono` recortados y `null` si están vacíos;
  - vacío: no llama a la API, muestra el motivo en cada obligatorio y el foco está en «Nombre del negocio»;
  - `juan@gmail` y `juan@gmail.c`, documento `900123456-1`, clave de 7, «Las contraseñas no coinciden.» y «Para crear tu cuenta tienes que aceptar los términos.»;
  - 409 y 400 con `type` marcan su campo; el de correo ofrece «Iniciar sesión»; 429, `registro:terminos`, 409 sin `type` y sin conexión van arriba con el foco en el aviso;
  - tras un error conserva todo lo escrito; doble clic, una sola llamada; botón «Creando tu cuenta…»;
  - éxito: guarda la sesión, navega a `/panel` con `{ bienvenida: true }` y reemplaza la historia;
  - con sesión abierta redirige a su inicio. La redirección va en un envoltorio de `App.jsx`, como `Principal`, o se decide una sola vez al montar: si `Registro` mira `haySesion()` en cada pintada, la sesión recién guardada dispararía un `<Navigate>` que borra la bienvenida;
  - la prueba del éxito usa el enrutador real y comprueba que la bienvenida se ve en `/panel`;
  - al terminar no quedan datos de la cuenta anterior: al recibir el 201, `borrarSesion()` y después `guardarSesion(sesion)`, nunca antes de la respuesta (`guardarSesion` sola no limpia). La prueba siembra una venta pendiente, un logo y una empresa en memoria y afirma que los tres quedan vacíos.
- [ ] **Step 2: pruebas rojas de lo demás:** `/terminos` muestra la versión y «Por completar antes de publicar» donde falta un dato del responsable; `TERMINOS.version` es igual a la constante leída con `readFileSync` de `backend/src/main/java/co/com/bspstore/sgip/logica/registro/TerminosDelServicio.java`; las dos rutas son públicas en `App.prueba.jsx`; `/auth/registro` no lleva `X-SGIP-Usuario`; `Acceso` enlaza «Créala gratis»; el pie de la landing enlaza `/terminos`; `Bienvenida` aparece con el estado, se cierra con «Cerrar aviso» (foco al título de la página) y no aparece al recargar.
- [ ] **Step 3:** implementar. El enlace a los términos dentro de la casilla abre en pestaña nueva y su nombre lo dice (texto oculto «(se abre en otra pestaña)»). Los dos grupos son `fieldset` con `legend`. A 360 px no hay desplazamiento horizontal.
- [ ] **Step 4:** redactar `terminos.js` con los cinco puntos del spec §6.2, en lenguaje llano, sin inventar datos del responsable ni promesas de disponibilidad.
- [ ] **Step 5:** comprobación del front en verde; commits.

---

### Task 5: Insignia de la prueba, «Mi plan» y activar en la plataforma

**Files:**
- Modify: `web/src/componentes/ContadorPrueba.jsx`, `web/src/estilos/contador-prueba.css`, `web/src/paginas/MiPlan.jsx`, `web/src/paginas/plataforma-empresas/FichaEmpresa.jsx`, `web/src/servicios/api/plataforma-empresas.js` y sus pruebas (`barra.prueba.js`, `ContadorPrueba.prueba.jsx`, `MiPlan.prueba.jsx`, las de la ficha y las que simulan `miPlan`)

**Interfaces — Consumes:** `miPlan.porElegir` (Tarea 3; si falta, tratarlo como `false`); `apiPlataformaEmpresas.activar(empresaId, motivo, plan)` manda `{ motivo, plan }`.

Textos y tabla de estados: spec §6.3. Skill `impeccable`, modo Operate.

- [ ] **Step 1: pruebas rojas.**
  - `ContadorPrueba`: administrador en `PRUEBA` y `PRUEBA_VENCIDA` ve un enlace a `/mi-plan` cuyo nombre accesible contiene «Elige tu plan»; vendedor y `DESACTIVADA`, sin enlace; con `5 * 86400 - 1` segundos lleva `contador-prueba--por-terminar` y con `5 * 86400` no.
  - `MiPlan`: una prueba por columna de la tabla, más «ya eligió» (no repite «Elige…», insignia «Plan elegido», los otros dos se pueden elegir).
  - Ficha: al activar, el selector «Plan» arranca en el pedido o, sin solicitud, en el actual; se envía el elegido; al desactivar no hay selector.
- [ ] **Step 2:** fallan por la razón esperada.
- [ ] **Step 3:** implementar. La insignia enlazada tiene foco visible y zona táctil de 44 px en celular, y conserva el tamaño actual en escritorio. La región `role="status"` sigue fuera del enlace.
- [ ] **Step 4:** comprobación del front en verde; commits.

---

### Task 6: Recorrido completo y documentos

**Files:**
- Create: `web/e2e/14-registro.spec.js`, `docs/decisiones/ADR-0039-cada-administrador-registra-su-negocio.md`, `docs/casos-de-uso/CU-37-registrar-mi-negocio.md`
- Modify: `web/e2e/12-planes.spec.js` si el selector de plan al activar lo afecta, `web/e2e/10-landing.spec.js` si afirma algo de `/registro`, `docs/casos-de-uso/README.md`, `CU-30`, `docs/manual-tecnico.md`, `docs/manual-de-usuario/01-plataforma.md`, `02-administrador.md`, `04-preguntas-frecuentes.md`, el índice de ADR si existe, y los comentarios de código que digan que solo la plataforma crea empresas

- [ ] **Step 1:** e2e en escritorio con los auxiliares de `soporte/`: `/` → «Comenzar gratis» → registro → bienvenida en `/panel` → crear un vendedor en `/usuarios` → `/mi-plan` → elegir Emprende → «Plan elegido». Un segundo caso, en móvil: el formulario vacío lleva el foco al primer error y no hay desplazamiento horizontal. Un registro en total. Comprobar con `node node_modules/@playwright/test/cli.js test --list`; no ejecutarlo aquí.
- [ ] **Step 2:** ADR-0039 con contexto, decisión, enfoques descartados y el §9 del spec completo. La condición «no publicar en internet sin verificar el correo» va también en la lista de publicación del manual técnico.
- [ ] **Step 3:** caso de uso y manuales en el tono de los demás; el manual de usuario, en lenguaje sencillo.
- [ ] **Step 4:** comprobación del front en verde; commit `docs: …` y `test: …`.
