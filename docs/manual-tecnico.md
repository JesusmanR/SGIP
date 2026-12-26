# SGIP · Manual técnico

Este manual explica cómo está construido SGIP: sus tres componentes, cómo hablan entre sí, qué hay en cada capa del
código, cómo se aísla cada empresa, cómo se protegen las cuentas, cómo se arma la base de datos y cómo se prueba todo.
Está escrito para quien va a leer el código (por ejemplo, el instructor): cada afirmación se puede comprobar en la
carpeta o la clase que se nombra.

La fuente de verdad es el código de la rama `develop` y las decisiones de arquitectura en
[`decisiones/`](decisiones/README.md). Lo que está planeado y todavía no existe se marca como **no construido**.

Documentos hermanos:

- [`api.md`](api.md): los 135 endpoints, rol por rol, con entradas y respuestas.
- [`diccionario-de-datos.md`](diccionario-de-datos.md): las 50 tablas, 6 vistas y 4 funciones de la base.
- [`diagramas/README.md`](diagramas/README.md): clases, secuencias, estados, componentes, despliegue y entidad-relación.
- [`README.md`](README.md): índice de toda la documentación (técnica y de usuario).

## 1. Qué es SGIP

SGIP (Sistema de Gestión de Inventario de Productos) es una plataforma multiempresa para pequeños comercios. Cada
empresa tiene su catálogo, sus clientes, sus precios y sus usuarios, y la plataforma que la opera (BSP) administra el
ciclo de vida de las empresas sin entrar en sus datos. Lo construido cubre:

| Área | Qué hace |
|---|---|
| Acceso | Registro del propio negocio, ingreso con correo y clave o con Google, cambio de clave, recuperación por correo, PIN de autorización. |
| Catálogo | Productos, categorías, proveedores, imágenes, precios y reglas de margen, impuestos. |
| Abastecimiento | Importación de listas de precios (.xlsx y .csv), órdenes de compra y su recepción, inventario con kardex. |
| Caja | Turnos, venta, descuentos y encargos con PIN, domicilios, devoluciones, saldo a favor, recibo en PDF. |
| Cotizaciones | Crear, entregar en PDF, cargar en la caja y cobrar. |
| Informes | Inventario valorizado, sin movimiento, ventas netas y pendientes de reposición, con Excel. |
| Plataforma | Alta, activación y desactivación de empresas, sus planes, UVT e impuestos globales. |

Roles: `SUPER_ADMIN` (la plataforma), `ADMINISTRADOR`, `VENDEDOR` y `CLIENTE` (los tres últimos pertenecen a una
empresa).

## 2. Arquitectura de tres componentes

[ADR-0001](decisiones/ADR-0001-arquitectura-de-tres-componentes.md) fija la forma: una base de datos, un servidor
(back) y una pantalla (front), unidos por una API REST.

```
 Navegador (Chrome)            Servidor web del front          Back                         Base de datos
 React 18 + Vite     --HTTP-->  Vite (desarrollo)      --/api-->  Spring Boot 4, Java 25 --JDBC--> MySQL 9.7
 web/src                        o servidor-entrega.mjs            backend/src/main/java            50 tablas
```

![Componentes del sistema construido](diagramas/png/06_componentes.png)

| Componente | Tecnología | Dónde está |
|---|---|---|
| Base de datos | MySQL 9.7 LTS ([ADR-0008](decisiones/ADR-0008-version-del-motor-de-base-de-datos.md)) | [`database/`](../database/README.md) y [`backend/src/main/resources/db/migration`](../backend/src/main/resources/db/migration) |
| Back | Java 25 y Spring Boot 4.1 ([ADR-0018](decisiones/ADR-0018-versiones-de-java-y-spring-boot.md), [ADR-0027](decisiones/ADR-0027-versiones-seguras.md)) | [`backend/`](../backend) |
| Front | React 18.3, React Router 7 y Vite ([ADR-0010](decisiones/ADR-0010-stack-del-front.md)); instalable como app en el computador y el celular ([ADR-0040](decisiones/ADR-0040-la-app-del-celular-y-del-escritorio-es-la-web-instalable.md), §4) | [`web/`](../web/README.md) |

### Cómo se comunican

- **Protocolo:** HTTP con JSON. Todas las rutas del back cuelgan de `/api/v1`. La lista completa, con método, rol,
  entrada y respuesta, está en [`api.md`](api.md).
- **Autenticación:** token opaco. El navegador lo recibe en una cookie `HttpOnly` (`sgip_sesion`) al ingresar con
  `POST /api/v1/auth/login` y la envía solo; el front guarda en `sessionStorage` la sesión **sin el token**
  (`web/src/servicios/sesion.js`) y manda `X-SGIP-Usuario` en cada petición (`pedir` en `web/src/servicios/api.js`).
  Los clientes que no son navegador usan `Authorization: Bearer <token>`. La política es `STATELESS`; CSRF de Spring
  está desactivado y la defensa es no habilitar CORS más `SameSite=Strict` ([ADR-0037](decisiones/ADR-0037-la-sesion-va-en-una-cookie-httponly.md),
  `config/ConfiguracionSeguridad`). Sin sesión solo se puede llamar a `login`, `registro`, `logout` (para poder borrar
  siempre la cookie), `recuperacion`, `recuperacion/confirmar` y las tres de Google (ADR-0041), y a las lecturas del
  catálogo público (§13).
- **Errores:** el back responde en formato RFC 9457 (`ProblemDetail`, clase `api/ManejadorErrores`) con un `type` del
  tipo `urn:sgip:...`. El front los convierte en `ErrorApi`. Un 401 borra la sesión y devuelve a la pantalla de acceso.
- **Proxy en desarrollo:** el front corre en `localhost:5173` y el back en `localhost:8080`. Vite reenvía `/api/*` al
  back (`web/vite.config.js`), así el navegador ve un solo origen y no hace falta CORS. La variable `SGIP_API_URL`
  cambia el destino (la muestra la usa).
- **Proxy en el paquete de entrega:** el mismo reenvío lo hace `web/servidor-entrega.mjs`, un servidor de Node sin
  dependencias que sirve `web/dist` y reenvía `/api/*` al back (ver §9). Sus pruebas: `web/servidor-entrega.prueba.js`.

## 3. El back por capas

El código vive en `backend/src/main/java/co/com/bspstore/sgip`. Cada capa es un paquete. La dirección general es `api` -> `logica` -> `datos` y `modelo`, con estas
excepciones que conviene conocer: los DTO viven en `api.dto`, y `logica`, `datos` y `config` los importan (para devolver
lo que el controlador entrega); y `ImagenControlador` (en `api`) usa directamente los repositorios de `datos`.

| Paquete | Qué contiene | Clases |
|---|---|---|
| `api` | Controladores REST (uno por área), `ManejadorErrores` y los DTO (entradas y respuestas) en `api/dto`. No tiene reglas de negocio. | 29 + 95 DTO |
| `logica` | Las reglas: servicios (`ServicioVentas`, `ServicioPrecios`...), registradores transaccionales, cálculos puros (`CalculoDeVenta`, `CalculoDePrecio`) y las excepciones de negocio. | 107 |
| `datos` | Acceso a la base: interfaces JPA (`UsuarioRepositorio`...) para entidades simples y clases `Repositorio*` y `ConsultaCatalogo` con `JdbcClient` para consultas y escrituras con bloqueo. | 36 |
| `modelo` | Entidades JPA y enumeraciones (`Usuario`, `Producto`, `Empresa`, `TipoMovimiento`...). | 18 |
| `config` | Seguridad y filtros, contexto de la empresa, correo, subidas, zona horaria y migraciones. | 14 |
| `util` | `Seguridad` (claves y tokens), `Hoy` (la fecha y hora de Bogotá), `Comodines` y `LecturaConfirmada`. | 4 |

Por qué hay dos formas de leer la base: las entidades JPA sirven donde la fila es el objeto (usuarios, productos,
sesiones); donde hace falta controlar el SQL (bloqueos `FOR UPDATE`, vistas, informes por streaming) se usa
`JdbcClient`. Hibernate solo valida (`ddl-auto: validate`): el esquema lo gobiernan las migraciones.

### Cómo se reparte una operación: el ejemplo de la venta

`VentasControlador` recibe la petición. `ServicioVentas` decide si ya existe (idempotencia) y, si hace falta,
valida el PIN en **su propia transacción**. Solo entonces `RegistradorDeVenta` abre la transacción de la venta
(`READ_COMMITTED`), bloquea productos, calcula con `CalculoDeVenta`, valida pagos con `ValidadorDePagos`, toma el
consecutivo y escribe venta, líneas, pagos y movimientos de inventario. Ver la
[secuencia de la venta](diagramas/png/03d_sec_venta_caja.png). El mismo patrón (servicio que autoriza + registrador
transaccional) se repite en las devoluciones.

Diagramas de clases por módulo:
[catálogo](diagramas/png/02a_clases_catalogo.png),
[caja](diagramas/png/02b_clases_comercial.png),
[importación y precios](diagramas/png/02c_clases_logica.png),
[cotizaciones y devoluciones](diagramas/png/02d_clases_logica_comercial.png),
[seguridad](diagramas/png/02e_clases_seguridad.png),
[inventario e informes](diagramas/png/02f_clases_inventario_informes.png) y
[plataforma](diagramas/png/02g_clases_plataforma.png).

### Reglas de diseño que conviene saber

- **Cantidades enteras** ([ADR-0013](decisiones/ADR-0013-cantidades-enteras.md)): la presentación es la unidad.
- **Existencia negativa = deuda de reposición** ([ADR-0014](decisiones/ADR-0014-venta-sin-existencia.md),
  [ADR-0019](decisiones/ADR-0019-la-deuda-de-reposicion-no-se-resta-del-inventario.md)): un encargo con PIN deja la
  existencia por debajo de cero.
- **Precios calculados, no guardados** ([ADR-0003](decisiones/ADR-0003-precios-en-vista.md),
  [ADR-0025](decisiones/ADR-0025-precio-y-margen-por-producto.md)): la vista `v_precios_producto` los calcula con el
  costo y la regla vigente.
- **Impuesto al consumo (INC 8 %)** ([ADR-0038](decisiones/ADR-0038-el-impuesto-al-consumo-es-un-tipo-mas.md), migración
  `V57__impuesto_al_consumo.sql`): es un tipo más de `tipos_impuesto` (`clase` = `INC`, código `INC_8`). El interruptor
  `empresa_config.responsable_inc` (apagado por omisión) hace que `v_regla_iva` ponga el INC a todo producto sin regla
  propia de producto o de categoría, con una fila virtual que no se guarda en `reglas_iva`. Cada línea guarda su
  `clase_impuesto`; en las tablas, `iva`, `valor_iva` y `tarifa_iva` significan «el impuesto, sea de la clase que
  sea» e `inc` (en `ventas` y `cotizaciones`) es la parte de `iva` que es INC, así que `total` no cambia de fórmula. Los DTO
  de salida entregan `iva` ya sin el INC e `inc` aparte. El cálculo vive en `logica/venta/CalculoDeVenta` y la caja lo
  repite en `web/src/paginas/caja/calculo.js` con los mismos casos de prueba. La matriz de la vista y la migración solo
  se prueban contra la base real (pruebas `conBase`, en CI).
- **«Hoy» lo pone la aplicación** en hora de Bogotá ([ADR-0030](decisiones/ADR-0030-hoy-lo-pone-la-aplicacion-en-hora-de-bogota.md)):
  la clase `util/Hoy` y el `Clock` inyectado, nunca el reloj de la base.
- **Idempotencia:** la venta lleva `claveIdempotencia` y la devolución `clave`; con la clave y una huella de la
  solicitud, un reintento devuelve el mismo resultado en lugar de duplicar.
- **Errores de negocio como excepciones tipadas** (`logica/*Exception`) que `ManejadorErrores` traduce a un estado
  HTTP y un `type` estable.

## 4. El front por carpetas

El código vive en `web/src`. Es una aplicación de una sola página (SPA) con React y React Router.

| Carpeta | Para qué sirve |
|---|---|
| `main.jsx`, `App.jsx` | Arranque y rutas. Las rutas protegidas salen de la tabla `secciones.js`. |
| `secciones.js` | Una sola tabla de secciones: de ella salen el menú y las guardas de ruta por rol. Es comodidad, no seguridad: el back responde 403 a quien no corresponde. |
| `paginas/` | Una carpeta por área (`caja`, `catalogo`, `cotizaciones`, `clientes`, `compras`, `inventario`, `precios`, `informes`, `usuarios`, `impuestos`, `plataforma-*`) más las pantallas de acceso. |
| `componentes/` | Piezas compartidas: el marco (`Armazon`, `MenuLateral`), `ErrorBoundary`, y `comun/` (campos, avisos, paginación, estados de carga, vacío y error). |
| `servicios/` | `api.js` y `api/*.js` (las llamadas al back, una por área), `sesion.js`, y utilidades de formato, fechas y precio. |
| `hooks/` | `useDatos`: carga datos con estados de carga y error. |
| `estilos/` | Una hoja CSS por sección sobre `tokens.css` (los colores, tipografías y espacios). |
| `e2e/` | Pruebas de navegador con Playwright (fuera de `src`). |

![Estructura del front](diagramas/png/06b_componentes_web.png)

El diseño visual sigue el diseño nuevo de Figma ([ADR-0026](decisiones/ADR-0026-el-acento-pasa-a-morado.md),
[ADR-0034](decisiones/ADR-0034-el-marco-de-la-app-pasa-al-diseno-nuevo.md)); una prueba (`estilos/*.prueba.js`)
vigila que las hojas usen los tokens.

### La web instalable (PWA)

La app del celular y la del computador son este mismo front, instalado
([ADR-0040](decisiones/ADR-0040-la-app-del-celular-y-del-escritorio-es-la-web-instalable.md)). No hay otra app ni
dependencias para esto: el manifiesto y el service worker están escritos a mano.

| Pieza | Dónde | Qué hace |
|---|---|---|
| Manifiesto | `web/public/manifest.webmanifest` | «SGIP · Inventario y ventas», `id` y `scope` «/», `start_url` «/app», `display` «standalone», `lang` «es-CO», `theme_color` y `background_color` `#F7F7F9` (`--lienzo` claro), íconos 192, 512 y 512 «maskable». `index.html` lo enlaza junto con dos `theme-color` (claro `#F7F7F9`, oscuro `#14121C`), el ícono de iPhone y los dos favicon (`favicon.svg` primero y `favicon.png` para quien no lee SVG). |
| Íconos | `web/public/iconos/*.png`, `web/public/favicon.svg`, `web/public/favicon.png` | La «S» de SGIP (`web/public/marca/sgip-s.svg`, la misma que muestra la pieza `MarcaSgip` en el menú, el acceso y la landing). Los PNG de la app salen de `web/public/icono.svg` (la «S» clara sobre el cuadrado morado) y `favicon.png` de `web/public/favicon.svg`. Se regeneran con `node scripts/generar-iconos.mjs` (usa el Chrome del sistema). |
| Ruta `/app` | `web/src/App.jsx` | Entrada de la app instalada: sin sesión va a «/acceso», con sesión al inicio del rol. |
| Service worker | `web/public/sw.js` (script clásico) | No usa la Cache Storage. `install` llama `skipWaiting()` y `activate` hace `clients.claim()`. Solo atiende navegaciones del mismo origen fuera de `/api` (`/api`, `/api/…`, `/api?…`, la regla de `servidor-entrega.mjs`): va a la red y, si falla, responde el aviso «No se pudo conectar con SGIP.» con «Reintentar», escrito dentro del propio archivo. |
| Registro | `web/src/servicios/registroSw.js`, llamado desde `main.jsx` tras el `load` | Registra `/sw.js` con alcance «/», también en el servidor de Vite (la muestra). Nunca lanza: si falla, la web sigue igual. |
| Botón «Instalar SGIP» | `web/src/servicios/instalacion.js`, `useInstalacion.js`, `MenuLateral.jsx` | `main.jsx` captura `beforeinstallprompt` antes de pintar; el botón aparece en el menú junto a «Salir» solo si hay evento guardado y se oculta al instalar o dentro de la app instalada. |
| Color de la barra | `web/src/servicios/tema.js`, `web/index.html` | El script de `index.html` fija los dos `theme-color` en el `--lienzo` del tema guardado antes de pintar; `aplicarTema` los cambia cuando el usuario elige claro u oscuro. |

Cosas que conviene saber:

- **Nada del negocio queda en el aparato por la instalación.** El service worker no guarda `/api`, ni páginas, ni el
  código. Las fotos de productos sí pueden quedar en la caché HTTP del navegador (`Cache-Control: private, max-age` de
  7 días, `ImagenControlador`), igual que en la web normal.
- **Sin venta sin conexión.** La web instalable no cumple el motivo de la
  [ADR-0012](decisiones/ADR-0012-operacion-sin-conexion.md); la caja sigue exigiendo conexión.
- **Sesión.** Vive en `sessionStorage`: cada apertura de la app pide iniciar sesión. Una app que quedó abierta en
  segundo plano la conserva; el manual de usuario pide usar «Salir» y el bloqueo del aparato.
- **El celular necesita HTTPS.** Hoy solo se instala en el computador donde corre SGIP (`127.0.0.1` cuenta como origen
  seguro). En el celular, cuando SGIP esté publicado con HTTPS (§9).
- **El service worker queda registrado por origen**, no por proyecto. Si después otro proyecto usa
  `127.0.0.1:5173` y su servidor está caído, se vería el aviso de SGIP. No guarda nada, así que basta con quitarlo desde
  las herramientas del navegador: F12 → **Application** → **Service workers** → **Unregister**.
- **La app instalada queda atada a su dirección exacta.** La muestra usa el 5173 solo si está libre; si arrancó en otro
  puerto, la app instalada desde el 5173 muestra el aviso aunque la muestra esté encendida.
- **Versiones.** Como no hay caché propia, cada apertura usa lo último. `servidor-entrega.mjs` sirve `sw.js` y el
  manifiesto con `no-cache` y el tipo `application/manifest+json`.
- **Pruebas.** `src/servicios/sw.prueba.js` ejecuta `sw.js` con `node:vm` y un `self` simulado; las demás son
  `registroSw.prueba.js`, `instalacion.prueba.js`, `instalable.prueba.js` (manifiesto, colores contra `tokens.css`,
  `index.html`) y `servidor-entrega.prueba.js`. En el navegador, `web/e2e/15-instalable.spec.js` (§8).

## 5. Aislamiento multiempresa

([ADR-0011](decisiones/ADR-0011-aislamiento-multiempresa.md)) Todas las empresas comparten una base de datos; el
aislamiento va por columna.

- **En la base:** casi toda tabla tiene `empresa_id`. Las llaves foráneas entre tablas de empresa son compuestas
  `(empresa_id, id)` y se llaman `fk_*_emp`: una fila de una empresa no puede apuntar a una fila de otra (migraciones
  V11, V24, V28 y V31). Los detalles de cada tabla están en el
  [diccionario de datos](diccionario-de-datos.md).
- **En el back:** la empresa de cada operación sale de la **sesión**, no de la petición. `FiltroSesion` pone un
  `UsuarioAutenticado` (con su `empresaId`) en el `SecurityContext` y `ContextoEmpresa.empresaActual()` lo lee. Todos los
  repositorios reciben esa empresa como primer parámetro y la ponen en el `WHERE`. Un usuario `SUPER_ADMIN` no tiene
  empresa: pedir `empresaActual()` lanza `SinEmpresaException`
  ([ADR-0020](decisiones/ADR-0020-la-plataforma-no-entra-en-las-empresas.md)).
- **Suscripción:** `FiltroEmpresaActiva` consulta el estado de la empresa. Con la prueba vencida o la empresa inactiva la
  API pasa a **modo consulta** (se lee, no se escribe)
  ([ADR-0015](decisiones/ADR-0015-suscripcion-y-estados-de-empresa.md),
  [ADR-0031](decisiones/ADR-0031-la-prueba-son-30-dias.md)).
- **Comprobación automática:** `database/verificar_aislamiento.sh` crea una segunda empresa y comprueba en el esquema
  que no se pueden cruzar datos entre ellas; varias pruebas `*ConBaseTest` del back crean una segunda empresa para repetir esa comprobación en su área.

## 6. Seguridad

| Tema | Cómo está construido | Dónde |
|---|---|---|
| Claves | PBKDF2 con HMAC-SHA256, 120 000 iteraciones y sal por clave ([ADR-0002](decisiones/ADR-0002-derivacion-de-contrasenas.md)). | `util/Seguridad` |
| Token de sesión | Aleatorio y opaco; en el navegador viaja solo en la cookie `HttpOnly`. En la base solo se guarda su SHA-256 (`sesiones`); el token en claro se entrega una sola vez. La sesión caduca a los 30 minutos sin uso y cada petición la renueva. | `ServicioSesion`, `Sesion` |
| Bloqueo | Cinco intentos fallidos bloquean la cuenta 15 minutos; el bloqueo caduca y la plataforma puede levantarlo ([ADR-0028](decisiones/ADR-0028-el-bloqueo-de-una-cuenta-caduca.md)). Cada intento queda en `auditoria_accesos`. | `PoliticaDeBloqueo`, `ServicioAutenticacion` |
| Cambio de clave | Una cuenta nueva o repuesta debe cambiar la clave: `FiltroCambioClave` rechaza todo lo demás con el código `CAMBIO_CLAVE_REQUERIDO`. | `FiltroCambioClave` |
| PIN del administrador | De 4 a 6 dígitos, guardado como hash, con su propio contador de fallos. Autoriza en la caja descuentos, encargos (venta sin existencia) y devoluciones ([ADR-0032](decisiones/ADR-0032-autorizacion-con-pin.md)). | `ServicioAutorizacion`, `RepositorioPin` |
| Recuperación de clave | Código de 6 dígitos enviado por correo, de un solo uso, con límite de intentos y de solicitudes ([ADR-0036](decisiones/ADR-0036-correo-saliente-y-recuperacion.md)). El correo tiene dos modos: SMTP real o «en registro» (el código se escribe en el log). | `ServicioRecuperacion`, `EnviadorDeCorreo` |
| Registro propio | `POST /auth/registro` crea la empresa con su administrador y abre la sesión ([ADR-0039](decisiones/ADR-0039-cada-administrador-registra-su-negocio.md)). Tope de 10 intentos por hora y origen (429): el intento se anota y se confirma antes, aparte, y después se cuenta. El alta, la aceptación de los términos (en `usuarios`) y la sesión van juntas en una transacción. El correo **no** se verifica: ver «Antes de publicar en internet» (§9). | `logica/registro`, `AltaDeEmpresa` |
| Entrada con Google | El back verifica el ID token de Google (firma, emisor, audiencia, vencimiento y correo verificado de Gmail o Workspace) y abre su propia sesión. El vínculo es el `sub` (`usuarios.google_sub`), nunca solo el correo; no se guarda ningún token ([ADR-0041](decisiones/ADR-0041-entrada-con-google.md)). | `logica/google` |
| Roles | `SUPER_ADMIN`, `ADMINISTRADOR`, `VENDEDOR`, `CLIENTE`. Cada endpoint declara su rol; el front solo esconde lo que no corresponde. | [`api.md`](api.md) |
| Cookie de sesión | `sgip_sesion`: `HttpOnly; SameSite=Strict; Path=/api`, sin `Max-Age`. Solo vale con `X-SGIP-Usuario` igual al dueño; `Bearer` tiene prioridad y no cae a la cookie ([ADR-0037](decisiones/ADR-0037-la-sesion-va-en-una-cookie-httponly.md)). **Propiedad `sgip.sesion.cookie-segura`:** `false` por omisión (el paquete local corre en `http://localhost`); **en producción con HTTPS debe ir en `true`** para que la cookie lleve `Secure`. Los puertos del mismo host comparten cookies: dos instancias en `localhost` comparten sesión. | `config/CookieDeSesion`, `FiltroSesion` |
| Enlaces a la API | **Regla:** ningún `<a href>`, `<img src>` ni `window.open` apunta a `/api`: no llevarían `X-SGIP-Usuario` y darían 401. Imágenes y descargas van por `fetch` (`imagenAutenticada`, `descargar`). | `web/src/servicios/api.js` |
| Cadena de filtros | `FiltroSesion` (valida el token) → `FiltroCambioClave` → `FiltroEmpresaActiva`. | `config/ConfiguracionSeguridad` |
| Entradas | Validación con Bean Validation en los DTO; consultas parametrizadas (`JdbcClient`, JPA). `database/verificar_sql_del_backend.py` pasa por el analizador de MySQL todas las sentencias SQL escritas a mano en los repositorios. | `api/dto`, `datos` |
| Secretos | Nada en el repositorio: `application.yml` no se versiona, se arma desde `application.yml.ejemplo` con variables de entorno (`SGIP_BD_USUARIO`, `SGIP_BD_CLAVE`...). | `backend/src/main/resources` |

[Secuencia de la autenticación](diagramas/png/03a_sec_autenticacion.png).

## 7. La base de datos y las migraciones

El esquema completo son **50 tablas, 6 vistas y 4 funciones**, descritas una por una en el
[diccionario de datos](diccionario-de-datos.md). Mapas: [completo](diagramas/png/08_entidad_relacion.png),
[seguridad](diagramas/png/08a_er_seguridad.png), [catálogo](diagramas/png/08b_er_catalogo.png),
[comercial](diagramas/png/08c_er_comercial.png), [devoluciones](diagramas/png/08d_er_devoluciones.png) y
[parametrización](diagramas/png/09_er_parametrizacion.png).

### Dos cadenas de migraciones

| Rango | Quién las aplica | Dónde están |
|---|---|---|
| V1 a V31 | `database/aplicar.sh` (cliente `mysql`, en orden, con la V8 de datos de demostración en medio) | [`database/migrations/`](../database/migrations) |
| V32 en adelante | **Flyway**, al arrancar el back ([ADR-0023](decisiones/ADR-0023-flyway-desde-la-v32.md)) | [`backend/src/main/resources/db/migration/`](../backend/src/main/resources/db/migration) |

Flyway está configurado con `baselineOnMigrate` y `baselineVersion=31` (`config/ConfiguracionMigraciones`): ante una
base que ya tiene las tablas de la V1 a la V31 y no tiene historial, toma la V31 como línea base y aplica solo lo
posterior. Las cadenas no se mezclan: no hay migración nueva en `database/migrations`.

La **V51 no existe a propósito**: su número quedó reservado para otra rama de trabajo, y Flyway admite huecos en la
numeración.

La página del catálogo (RF-16, `GET /api/v1/productos/lista`) la sirve el índice V54 `ix_productos_empresa_nombre` (`empresa_id, nombre, producto_id`); la prueba de rendimiento de CI afirma, con `EXPLAIN`, que la página usa `ix_productos_empresa_nombre`.

Scripts de verificación en `database/`: `verificar_aislamiento.sh`, `verificar_caja.sh`, `verificar_caja_guardas.sh`, `verificar_codificacion.sh`,
`verificar_importacion.sh`, `verificar_kardex.sh`, `verificar_panel.sh`, `verificar_precios.sh`,
`verificar_puesta_a_punto.sh` y `verificar_tributacion.sh` (todos con `bash`, contra una base desechable).

### Cómo carga la base el paquete de entrega

> Diseño: `docs/superpowers/specs/2026-12-09-paquete-entrega-design.md`. Archivos: `INICIAR-SGIP.cmd`,
> `DETENER-SGIP.cmd`, `herramientas/sgip.ps1`, `web/servidor-entrega.mjs`, `empaquetar/empaquetar.sh` y
> `LEEME-INSTRUCTOR.md`. El volcado `database/entrega/sgip_entrega.sql` y `database/entrega/usuarios_entrega.sql` no
> se versionan: los genera `empaquetar.sh` dentro del zip.

El paquete (un zip con doble clic para otro PC) **no ejecuta `aplicar.sh`**:

1. Al armar el zip (`bash empaquetar/empaquetar.sh`), en la máquina del autor, se construye una base temporal con la
   cadena real (`aplicar.sh --demo`, el back con Flyway y los usuarios de ejemplo, reutilizando las funciones de
   `muestra/lib/muestra.sh`) y se vuelca con `mysqldump` en un **único archivo**,
   `database/entrega/sgip_entrega.sql`, que incluye el esquema, los datos y la tabla `flyway_schema_history`.
2. En el PC del instructor, la primera vez, `INICIAR-SGIP.cmd` (que llama a `herramientas/sgip.ps1`) crea una base
   propia en `datos-sgip/mysql` (puerto **3307**, solo en `127.0.0.1`, sin tocar el MySQL ni el puerto 3306 del
   instructor) y carga ese volcado. El back arranca sin migraciones pendientes. Al terminar deja la marca
   `datos-sgip/base.cargada`; si la carga se corta, el siguiente arranque recrea la base.
   Justo después de la carga, y antes de esa marca, aplica `usuarios_entrega.sql` (claves ya derivadas).
3. Las veces siguientes reutiliza los datos tal cual: no repone claves, PIN ni desbloqueos (como en producción);
   un administrador bloqueado lo desbloquea la cuenta de plataforma. Para volver de fábrica se borra `datos-sgip`.

Es una sola fuente de verdad: el volcado sale de la cadena de migraciones verdadera.

## 8. Pruebas

| Capa | Herramienta | Qué cubre | Cómo se corre |
|---|---|---|---|
| Back | JUnit 5 con Spring Boot Test | 237 archivos de prueba (`*Test.java`) en `backend/src/test/java/.../{api,config,datos,logica,modelo,util}`. Las `*ConBaseTest` (82) prueban contra el esquema real; las demás son unitarias. | `cd backend && ./mvnw test` (`./mvnw verify` también empaqueta) |
| Front, unitarias | Vitest y Testing Library | 159 archivos `*.prueba.js(x)` junto al código que prueban: componentes, servicios, cálculos y reglas de estilo. | `cd web && npm test` |
| Front, calidad | ESLint y comprobación de orden de estilos | Estilo del código y orden de las hojas CSS. | `npm run lint` y `npm run build` |
| Front, navegador | Playwright (Chromium, escritorio y móvil) | 15 especificaciones en `web/e2e`: acceso, administrador, caja, informes, plataforma, permisos, robustez, accesibilidad, landing, menú plegable, planes, catálogo QR, registro propio, web instalable y entrada con Google sin ID de cliente. | `cd web && SGIP_E2E_URL=http://127.0.0.1:5173 npm run e2e` |
| Base | Scripts `bash` | Aislamiento entre empresas, caja de punta a punta desde el JAR, kardex, panel, precios, importación, tributación y codificación. | `bash database/verificar_<nombre>.sh -u root -p` |
| Arranque | `muestra/verificar_muestra.sh` | Arranca la muestra, entra como administrador y vendedor, pide el catálogo, detiene todo y comprueba que los datos no se dupliquen. | `bash muestra/verificar_muestra.sh` |
| Paquete de entrega | `empaquetar/verificar_paquete.sh` | Genera el zip, revisa su contenido (lista blanca y secretos), lo descomprime en una ruta con tildes, lo enciende con `INICIAR-SGIP.cmd`, corre la suite e2e, sube una imagen, descarga Excel y PDF, apaga y vuelve a encender. Exige libres 3307, 8080 y 5173. | `bash empaquetar/verificar_paquete.sh [--informe-desde C:/dev/SGIP]` |

Notas para correrlas:

- Las pruebas del back con base necesitan un MySQL 9.7 con el esquema aplicado y un `application.yml` (se copia de
  `application.yml.ejemplo`) con `SGIP_BD_USUARIO` y `SGIP_BD_CLAVE`. La integración continua
  ([`.github/workflows/ci.yml`](../.github/workflows/ci.yml)) hace exactamente eso y además comprueba que Flyway
  tomó la V31 como línea base.
- Las pruebas e2e necesitan la aplicación ya en marcha (por ejemplo la muestra) y no deben apuntarse a datos que se
  quieran conservar. La CI no las ejecuta: las lanzan `empaquetar/verificar_paquete.sh` (paso 6b) o una persona. Cada
  corrida de `14-registro.spec.js` gasta uno de los 10 registros por hora de esa dirección: más de 10 corridas en una
  hora reciben 429.
- Los e2e corren con los service workers bloqueados (`serviceWorkers: 'block'` en `web/e2e/playwright.config.js`), para
  que el de SGIP no cambie el resultado de los specs que interceptan con `page.route`. Solo `15-instalable.spec.js` los
  permite: comprueba el manifiesto y sus íconos, que el service worker toma el control, el aviso sin red y que la Cache
  Storage queda vacía.
- La muestra y las pruebas `bash` requieren Git Bash en Windows. El paquete de entrega, en el PC del instructor,
  usa solo PowerShell 5.1 y archivos `.cmd` (Git Bash solo hace falta para armarlo y probarlo).

La política del proyecto es escribir primero la prueba (rojo), luego el código mínimo (verde) y limpiar después.

## 9. Cómo se ejecuta el sistema

| Entorno | Base | Back | Front | Para qué |
|---|---|---|---|---|
| **Desarrollo** | MySQL 3306, base `sgip`, esquema con `database/aplicar.sh` | `./mvnw spring-boot:run` en 8080 | `npm run dev` (Vite) en 5173 con proxy a 8080 | Programar. |
| **Muestra** (`muestra/`) | `mysqld` propio en puerto al azar (34000 a 34999) | Spring Boot en puerto al azar | Vite en el 5173 si está libre; si no, al azar | Enseñar el sistema con datos de ejemplo; arranque con doble clic (usa bash). Guía en [`muestra/LEEME.md`](../muestra/LEEME.md). |
| **Paquete de entrega** (`INICIAR-SGIP.cmd`) | `mysqld` 3307 | `java` 8080 (Java mínimo del paquete, hecho con `jlink`) | `node` 5173 (`web/servidor-entrega.mjs` sirve `web/dist` y reenvía `/api`) | Llevar el sistema a otro PC y usarlo con doble clic, sin internet ni instalar nada más que lo ya instalado. |

![Despliegue del paquete de entrega](diagramas/png/07_despliegue.png)

![Despliegue en desarrollo y en la muestra](diagramas/png/07b_despliegue_desarrollo.png)

El paquete de entrega lo arma `empaquetar/empaquetar.sh` (zip `SGIP-entrega-AAAA-MM-DD.zip` en `C:/dev/SGIP-entregas`,
desde una copia limpia `git archive HEAD`) y lo enciende `herramientas/sgip.ps1` a través de `INICIAR-SGIP.cmd` y
`DETENER-SGIP.cmd` (también como tareas de VS Code en `.vscode/tasks.json`). Puertos fijos 3307, 8080 y 5173, todo en
`127.0.0.1`; `DETENER-SGIP.cmd` apaga solo lo que el lanzador encendió (lo comprueba por la línea de órdenes de cada
proceso); sin compilar ni descargar nada en el PC del instructor. Datos en `datos-sgip/` (base, imágenes, registros y
`estado.json`). La guía para el instructor está en `LEEME-INSTRUCTOR.md`.

### Entrar con Google: el ID de cliente

Es opcional ([ADR-0041](decisiones/ADR-0041-entrada-con-google.md)). Sin ID de cliente no aparece ningún botón de
Google y el resto funciona igual.

1. En Google Cloud Console se crea un cliente OAuth de tipo «Aplicación web» (los pasos están en
   [`muestra/LEEME.md`](../muestra/LEEME.md)).
2. En «Orígenes autorizados de JavaScript» va la dirección exacta desde la que se abre SGIP, por ejemplo
   `https://sgip.midominio.com`. Para probar en local, `http://localhost` y `http://localhost:5173`. No hay URI de
   redirección.
3. El back lo recibe en la variable de entorno `SGIP_GOOGLE_CLIENTE_ID` (propiedad `sgip.google.cliente-id`) y hay
   que reiniciarlo. En la muestra se escribe en un archivo (ver el LEEME).

El ID de cliente no es secreto. El «secreto del cliente» que también muestra Google no se usa: no se copia a ningún
archivo. El back necesita salida a internet hacia `www.googleapis.com` para leer las llaves de Google.

### Antes de publicar en internet

Hoy SGIP corre en local. Esto es lo que falta para abrirlo a internet. Mientras un punto siga pendiente, no se publica.

1. **Verificar el correo de quien se registra.** Es condición de la
   [ADR-0039](decisiones/ADR-0039-cada-administrador-registra-su-negocio.md): sin eso, alguien puede registrar una empresa
   con el correo de otra persona, crear dentro un segundo administrador y conservar el acceso cuando la dueña del correo
   recupere la contraseña y cargue sus datos. **No construido.**
2. **Que el servidor vea la dirección real de cada cliente.** Los topes por hora del registro y de la recuperación de la
   clave cuentan por `getRemoteAddr()`, la dirección de la conexión. Detrás de un proxy todas las peticiones llegan con la
   del proxy, y el tope sería común a todos: 10 registros por hora entre todos los clientes. El proxy tiene que
   **reemplazar** `X-Forwarded-For` con la dirección real, y solo entonces se activa `server.forward-headers-strategy`; si
   se confía en la cabecera tal como llega, cualquiera la falsifica ([ADR-0036](decisiones/ADR-0036-correo-saliente-y-recuperacion.md)).
3. **Completar los datos del responsable en `/terminos`** (`web/src/paginas/publico/terminos.js`): el nombre, el documento
   y el correo dicen «Por completar antes de publicar». Los da el dueño de SGIP. La página tampoco trae el domicilio, la
   dirección y el teléfono del responsable ni la vigencia de la base de datos, que pide el artículo 13 del Decreto 1377 de
   2013. Todo cambio del texto cambia la versión en los dos sitios: `TERMINOS.version` y `fecha` en ese archivo y
   `TerminosDelServicio.VERSION` en el back; una prueba los compara.
4. **Revisión jurídica de `/terminos`.** El texto es una base escrita por el equipo; ningún abogado lo ha revisado.
5. **Decidir cómo se atiende un pedido de borrado de datos.** `/terminos` reconoce el derecho a pedirlo, y no hay operación
   para borrar un cliente: `PUT /api/v1/caja/clientes/{id}` solo edita, y un usuario solo se desactiva. **No construido.**
6. **Límite de peticiones por dirección para el resto de las rutas públicas.** Solo lo tienen el registro y la solicitud
   de recuperación; el catálogo público (§13) y el ingreso, no. El ingreso con Google tampoco, y una credencial con un
   identificador de llave (`kid`) inventado obliga a volver a pedir las llaves a Google.
7. **Configuración de producción:** `SPRING_PROFILES_ACTIVE=prod`, `sgip.correo.modo=smtp` con sus variables (sin ellos los
   códigos de recuperación quedan en el log o el back no arranca) y HTTPS con `sgip.sesion.cookie-segura=true` (§6). Con HTTPS, SGIP también se puede instalar en el celular (§4, ADR-0040).
8. **Contar en `/terminos` los datos que llegan de Google.** La página habla del nombre y del correo, pero no dice que
   lleguen de Google ni menciona el identificador de la cuenta
   ([ADR-0041](decisiones/ADR-0041-entrada-con-google.md)). Cambiar el texto exige una nueva versión de los términos (ver
   el punto 3).
9. **La contraseña de una cuenta creada con Google.** Nadie la conoce, y «Cambiar contraseña» pide la actual. La única
   salida es «¿Olvidaste tu contraseña?», que depende del correo saliente (punto 7).

## 10. Estructura de carpetas

```
SGIP/
  backend/            Servidor: Spring Boot (pom.xml, mvnw)
    src/main/java/co/com/bspstore/sgip/{api,config,datos,logica,modelo,util}
    src/main/resources/{application.yml.ejemplo, db/migration}   migraciones V32 en adelante
    src/test/java/...                                            234 archivos de prueba
  web/                Pantalla: React + Vite
    src/{paginas,componentes,servicios,hooks,estilos}
    e2e/              Pruebas de navegador (Playwright)
    public/           Archivos estáticos: manifiesto, íconos y sw.js (web instalable)
  database/           Esquema y verificación
    migrations/       V1 a V31
    aplicar.sh        Aplica V1 a V31
    verificar_*.sh    Comprobaciones contra una base desechable
    muestras/         Datos de ejemplo (casos de precio)
  muestra/            Muestra local con doble clic (bash)
  INICIAR-SGIP.cmd    Paquete de entrega: enciende base (3307), back (8080) y front (5173)
  DETENER-SGIP.cmd    Paquete de entrega: apaga lo que encendió INICIAR
  LEEME-INSTRUCTOR.md Guía del paquete de entrega para el instructor
  herramientas/       sgip.ps1, el lanzador del paquete (PowerShell 5.1)
  empaquetar/         empaquetar.sh (arma el zip) y verificar_paquete.sh (su prueba de punta a punta)
  web/servidor-entrega.mjs  Servidor del front en el paquete (sirve web/dist y reenvía /api)
  docs/
    decisiones/       Los 41 ADR
    diagramas/        Fuentes PlantUML y PNG
    api.md  diccionario-de-datos.md  manual-tecnico.md
    informe/          Informes del proyecto
    mockups/          Pantallas diseñadas
    superpowers/      Diseños y planes de cada entrega
  escritorio/ movil/  Solo un README que remite a la ADR-0040 (la app es la web instalable)
  .github/workflows/  Integración continua
```

## 11. Índice de decisiones (ADR)

Cada decisión de arquitectura tiene su archivo en [`decisiones/`](decisiones/README.md). Una línea por cada una.

| ADR | Decisión | Estado en el código |
|---|---|---|
| [0001](decisiones/ADR-0001-arquitectura-de-tres-componentes.md) | Tres componentes (base, back, front) sobre una API REST. | Construido (el celular y el computador usan la web instalable, ADR-0040). |
| [0002](decisiones/ADR-0002-derivacion-de-contrasenas.md) | Claves con PBKDF2 (no bcrypt). | Construido. |
| [0003](decisiones/ADR-0003-precios-en-vista.md) | Los precios de venta se calculan en la vista `v_precios_producto`. | Construido. |
| [0004](decisiones/ADR-0004-umbrales-en-uvt.md) | Los umbrales tributarios se guardan en UVT. | Construido. |
| [0005](decisiones/ADR-0005-factura-fuera-de-la-transaccion.md) | La factura electrónica se emite fuera de la transacción de venta. | **No construido**: la tabla `facturas_electronicas` está prevista en el esquema (V4), sin clases ni endpoints. |
| [0006](decisiones/ADR-0006-umbral-de-envio-sobre-el-subtotal.md) | El envío sin costo se mide sobre el subtotal. | **No construido** (el envío, RF-38, queda para la fase siguiente). |
| [0007](decisiones/ADR-0007-lector-de-listas-de-precios.md) | La lectura de listas de precios va tras la interfaz `LectorListaPrecios`. | Construido (lector de hojas de cálculo; servicios web: no construido). |
| [0008](decisiones/ADR-0008-version-del-motor-de-base-de-datos.md) | MySQL 9.7 LTS. | Construido. |
| [0009](decisiones/ADR-0009-sistema-de-diseno.md) | Sistema de diseño de la interfaz (tipografía y menú reemplazados por la 0034). | Construido, parcialmente reemplazado. |
| [0010](decisiones/ADR-0010-stack-del-front.md) | React y React Native en lugar de Kotlin y Swing (la parte de React Native la reemplaza la 0040). | Web construido; React Native: reemplazado por la 0040, no se construye. |
| [0011](decisiones/ADR-0011-aislamiento-multiempresa.md) | Aislamiento por columna `empresa_id` en una sola base. | Construido. |
| [0012](decisiones/ADR-0012-operacion-sin-conexion.md) | Operación sin conexión con cola e idempotencia. | **No construido** (existe la tabla `cola_sincronizacion`, no el servicio; la idempotencia sí). La web instalable (0040) no la cumple. |
| [0013](decisiones/ADR-0013-cantidades-enteras.md) | Las cantidades son enteras. | Construido. |
| [0014](decisiones/ADR-0014-venta-sin-existencia.md) | La existencia negativa es la deuda de reposición. | Construido. |
| [0015](decisiones/ADR-0015-suscripcion-y-estados-de-empresa.md) | Un mes gratis y tres estados de empresa. | Construido. |
| [0016](decisiones/ADR-0016-tributacion-en-dos-capas.md) | La tributación se reparte en dos capas (global y por empresa). | Construido. |
| [0017](decisiones/ADR-0017-imagenes-normalizadas-y-direcciones-inmutables.md) | Imágenes normalizadas al subirlas y servidas por direcciones inmutables. | Construido (el logo se sube desde «Mi empresa» y sale en el recibo y en el PDF de la cotización, RF-64). |
| [0018](decisiones/ADR-0018-versiones-de-java-y-spring-boot.md) | Java 25 y Spring Boot 4.1. | Construido. |
| [0019](decisiones/ADR-0019-la-deuda-de-reposicion-no-se-resta-del-inventario.md) | La deuda de reposición se declara aparte, no se resta del inventario. | Construido. |
| [0020](decisiones/ADR-0020-la-plataforma-no-entra-en-las-empresas.md) | La plataforma administra las empresas desde fuera. | Construido. |
| [0021](decisiones/ADR-0021-la-simulacion-del-umbral-repite-la-formula.md) | La simulación del umbral repite la fórmula de la vista y una prueba la sostiene. | Construido. |
| [0022](decisiones/ADR-0022-el-mes-de-prueba-es-un-mes-de-calendario.md) | El mes de prueba es un mes de calendario. | Sustituida por la 0031. |
| [0023](decisiones/ADR-0023-flyway-desde-la-v32.md) | Flyway gobierna las migraciones desde la V32. | Construido. |
| [0024](decisiones/ADR-0024-los-impuestos-son-opcionales.md) | Los impuestos son opcionales para una empresa. | Construido. |
| [0025](decisiones/ADR-0025-precio-y-margen-por-producto.md) | El precio y el porcentaje se escriben por producto. | Construido. |
| [0026](decisiones/ADR-0026-el-acento-pasa-a-morado.md) | El acento del producto pasa a morado. | Construido. |
| [0027](decisiones/ADR-0027-versiones-seguras.md) | LTS en Java y Node y último parche estable en las librerías. | Construido. |
| [0028](decisiones/ADR-0028-el-bloqueo-de-una-cuenta-caduca.md) | El bloqueo de una cuenta caduca y la plataforma puede levantarlo. | Construido. |
| [0029](decisiones/ADR-0029-el-precio-se-calcula-solo-para-la-empresa.md) | El precio se calcula solo para la empresa que pregunta. | Construido. |
| [0030](decisiones/ADR-0030-hoy-lo-pone-la-aplicacion-en-hora-de-bogota.md) | «Hoy» lo pone la aplicación, en hora de Bogotá. | Construido. |
| [0031](decisiones/ADR-0031-la-prueba-son-30-dias.md) | La prueba son 30 días y el contador no se fía del reloj del equipo. | Construido. |
| [0032](decisiones/ADR-0032-autorizacion-con-pin.md) | El administrador autoriza en la caja con un PIN. | Construido. |
| [0033](decisiones/ADR-0033-saldo-a-favor.md) | El saldo a favor es del cliente identificado y no vence. | Construido. |
| [0034](decisiones/ADR-0034-el-marco-de-la-app-pasa-al-diseno-nuevo.md) | El marco de la app pasa al diseño nuevo (menú blanco, barra con migas, DM Sans y Manrope). | Construido. |
| [0035](decisiones/ADR-0035-el-pdf-del-recibo-con-pdfbox.md) | El PDF del recibo se genera con Apache PDFBox. | Construido. |
| [0036](decisiones/ADR-0036-correo-saliente-y-recuperacion.md) | El correo saliente tiene dos modos y se envía fuera de la petición. | Construido. |
| [0037](decisiones/ADR-0037-la-sesion-va-en-una-cookie-httponly.md) | La sesión del navegador va en una cookie httpOnly. | Construido. |
| [0038](decisiones/ADR-0038-el-impuesto-al-consumo-es-un-tipo-mas.md) | El impuesto al consumo (INC 8 %) es un tipo más del catálogo; `iva` es todo el impuesto e `inc` su parte. | Construido. |
| [0039](decisiones/ADR-0039-cada-administrador-registra-su-negocio.md) | Cada administrador registra su propio negocio, con tope por origen y aceptación de términos guardada. | Construido; la verificación del correo, condición para publicar, no. |
| [0040](decisiones/ADR-0040-la-app-del-celular-y-del-escritorio-es-la-web-instalable.md) | La app del celular y del escritorio es la web instalable: manifiesto y service worker a mano, sin Cache Storage. | Construido; en el celular, cuando SGIP esté publicado con HTTPS. |
| [0041](decisiones/ADR-0041-entrada-con-google.md) | Crear la cuenta e iniciar sesión con Google: se verifica el ID token en el back y se vincula por `sub`. | Construido; funciona cuando se configura el ID de cliente. |

## 12. Planes y límites

Cada empresa tiene un plan guardado (`suscripciones.plan`, migración `V55__planes_emprende_crece_pro.sql`) y el servidor
hace cumplir lo que incluye. La fuente de verdad es el `enum Plan` del back (una prueba fija estas cifras); no hay cobros.

| Plan | Usuarios activos | Productos activos | Funciones |
|---|---|---|---|
| Emprende | 2 | 1.000 | Lo básico (venta, catálogo, inventario) |
| Crece | 5 | 5.000 | + importar precios, informes, domicilios, encargos, órdenes de compra |
| Pro | 15 | sin límite | Todo lo de Crece + catálogo QR |

- **Prueba gratuita = Pro.** Con la prueba vigente (estado `PRUEBA` y `fin_prueba` futuro) el plan efectivo es Pro
  (`ServicioPlan`); al activarse la empresa rige el plan guardado. Mientras el estado sea `PRUEBA`, vigente o vencida, `miPlan.porElegir`
  es `true` y el administrador puede pedir cualquiera de los tres, también el guardado; ya activa, pedir el que tiene da 400. Las empresas que existían antes de V55 quedaron en PRO.
- **Función no incluida:** `403` con `codigo: "PLAN_NO_INCLUYE"`, `funcion` y `planMinimo`.
- **Límite alcanzado:** `409` con `codigo: "LIMITE_PLAN"` al crear (o reactivar) un usuario o crear un producto por encima del tope.
- **Dónde se comprueba:** `ValidadorDePlan` lo llaman `ServicioImportacion` (importar precios), `InformesControlador`
  (las descargas a Excel), `ServicioVentas` (domicilios y encargos) y `ServicioCompras` (órdenes de compra); los límites,
  `ServicioUsuarios` y `ServicioProducto`. Solo impide **crear**: lo ya registrado se sigue viendo y terminando. Las
  consultas JSON de informes quedan abiertas (el Panel las usa).
- **API:** `GET /api/v1/empresa` trae `miPlan`; `POST /api/v1/empresa/plan/solicitud` (el administrador pide un plan);
  `PUT /api/v1/plataforma/empresas/{id}/plan` (solo SUPER_ADMIN; deja bitácora solo si el plan cambió y limpia la solicitud, salvo que la empresa esté
  en prueba y sea justo el plan que pidió) y `POST /api/v1/plataforma/empresas/{id}/activar` con un `plan` opcional (la deja activa con
  ese plan en la misma transacción y limpia la solicitud solo si coincide).
- **Pantalla:** el menú muestra con candado lo no incluido, `/importar` e `/informes` dicen «Disponible en el plan X» y
  `/mi-plan` muestra el uso y permite elegir un plan (en prueba) o solicitarlo (ya activa). La insignia de la prueba lleva allí. Las pruebas
  de navegador son `web/e2e/12-planes.spec.js` y `14-registro.spec.js` (cada una con su propia empresa, nunca la de la muestra).

- **Despliegue:** la V55 no tiene vuelta atrás: el binario anterior escribiría `BASICO` y fallaría el `CHECK` de
  `suscripciones.plan`. Antes de migrar, hacer una copia de la base de datos. La V55 deja en PRO a todas las
  empresas que ya existían (el plan viejo no se corresponde con ninguno nuevo); las que estaban en prueba la terminan
  en PRO. Es intencional: ninguna debe amanecer bloqueada por una regla nueva. Después, la plataforma les asigna su plan.

## 13. Catálogo QR

El administrador publica una página pública de solo lectura con los productos y precios del negocio y la reparte como
un código QR. Es función del plan Pro (`Funcion` del back; con otro plan, encender o cambiar el enlace da `403 PLAN_NO_INCLUYE`
y apagar sigue permitido). Migración `V56__catalogo_publico.sql`.

- **Administrador (con sesión):** `GET /api/v1/empresa/catalogo-publico`, `PUT` con `{activo}` y `POST .../clave`
  (cambia la clave y deja inválido el enlace anterior). Lo atiende `CatalogoPublicoControlador` con `ServicioCatalogoPublico`.
- **Público (sin sesión):** `GET /api/v1/publico/catalogos/{clave}…` (portada, productos paginados de a 24, imágenes y logo),
  con `VitrinaControlador` y `ServicioVitrina`. Cualquier caso «no disponible» (clave mala o cambiada, apagado, empresa
  desactivada, prueba vencida, plan sin la función) responde el mismo 404, idéntico byte a byte, y las respuestas llevan
  `no-store`, `no-referrer` y `noindex`. No se devuelve costo, existencia, proveedor, SKU ni código de barras.
- **Front:** pantalla `/catalogo-qr` (QR dibujado en el navegador con `uqr`, sin servicios externos; copiar enlace,
  imprimir cartel, cambiar enlace con confirmación, dejar de publicar) y página pública `/c/:clave`.
- **Prueba de navegador:** `web/e2e/13-catalogo-qr.spec.js` (su propia empresa; abre el enlace en un contexto sin sesión
  y lo revisa a 390 px). La lectura del QR con `BarcodeDetector` se omite, con anotación, donde el navegador no lo tiene
  (el Chrome de Windows); el contenido del QR lo cubre Vitest.
- **Despliegue:** (1) estas rutas públicas no requieren sesión y no tienen límite de peticiones por IP (ver `docs/api.md`): hay que AGREGARLO antes de publicar SGIP en internet (lista completa en §9). (2) En local el enlace usa
  `127.0.0.1`: solo abre en el mismo equipo, y la pantalla lo avisa. Para que un celular lo abra hace falta el servidor publicado.

## 14. Lo que está planeado y no se construyó (fase siguiente)

| Qué | Estado |
|---|---|
| Factura electrónica (ADR-0005; diagrama [`05c`](diagramas/png/05c_estados_factura.png)) | La tabla `facturas_electronicas` está prevista en el esquema (V4), sin clases ni endpoints. La venta termina en su recibo. Quedan solo las propiedades `sgip.facturacion.*` en el ejemplo de configuración. |
| Envío y su umbral (RF-38, ADR-0006) | No construido. |
| Compras automáticas por proveedor (RF-60) | No construido. Sí existen las órdenes de compra y su recepción (`ServicioCompras`). |
| Retenciones | Existe la tabla `venta_retenciones`; ningún código del back la usa. |
| Operación sin conexión (ADR-0012) | Existen las tablas `cola_sincronizacion` y `descuadres_existencia`, que ningún código del back usa; no hay servicio de sincronización ni cola en el cliente. La idempotencia de venta y devolución sí está. |
| Listas de precios por servicio web o portal | Solo el lector de hojas de cálculo (.xlsx y .csv). |
| Estado «borrador» y prórroga de una cotización | El estado existe en el esquema; la aplicación nunca lo escribe. |
| Desactivar o reactivar un producto por la API | La entidad lo permite (`Producto.desactivar()`); no hay endpoint. |
| Notificación al entrar un producto en estado CRITICO | No construido; el panel y el informe de reposición lo muestran al consultar. |
