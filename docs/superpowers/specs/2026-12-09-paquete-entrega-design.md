# Paquete de entrega de SGIP (zip con doble clic) — diseño

Fecha: 2026-12-09 · Rama: `feat/paquete-entrega` · Entrega: 2026-12-12

## Intención

SGIP es el proyecto que el usuario presenta. El usuario quiere **un solo archivo .zip** que se copie a otro
computador (el del instructor), se descomprima y, con **doble clic**, deje funcionando el sistema completo.
El instructor debe poder ver:

- la **base de datos** creada, con todas sus tablas y la tienda de ejemplo;
- el **front** (la pantalla en el navegador) y el **back** (el servidor);
- cómo se **comunican** entre ellos.

Además, el zip lleva el **código completo** para abrirlo en VS Code y mirarlo.

## Decisiones del usuario (2026-12-09)

- **Opción 1 de uso:** el otro computador es para usar y mostrar el sistema, no para seguir programándolo.
- **Ese computador ya tiene instalados Java, MySQL y Node.**
- **Ningún `.sh`:** nada de ejecutar scripts de bash para crear o cargar la base de datos.
- **Base propia del proyecto:** el sistema usa el MySQL instalado, pero con su propia carpeta de datos dentro de la
  carpeta descomprimida y en el **puerto 3307**. No pide la contraseña de MySQL del instructor ni toca sus bases.
  El instructor ve las tablas conectando MySQL Workbench a `127.0.0.1:3307`.

## Objetivos

1. `INICIAR-SGIP.cmd`, con doble clic, la primera vez:
   1. crea la base propia;
   2. carga el esquema completo y la tienda de ejemplo;
   3. enciende base, back y front;
   4. abre Chrome en el sistema.

   Las veces siguientes reutiliza los datos.
2. `DETENER-SGIP.cmd` apaga todo lo que encendió y nada más.
3. **Sin internet:**
   - no compila (el back ya viene compilado);
   - no ejecuta `npm install` (el front ya viene construido);
   - no descarga nada.
4. Tres procesos visibles, que muestran la arquitectura:

   | Proceso | Programa | Puerto |
   |---|---|---|
   | base | `mysqld` | 3307 |
   | back | `java` | 8080 |
   | front | `node` | 5173 |

   El front llama al back por `/api`, igual que en desarrollo.
5. Una guía para el instructor (`LEEME-INSTRUCTOR.md` en la raíz) con:
   - cómo encender y apagar;
   - usuarios y claves de ejemplo;
   - cómo conectar Workbench al 3307;
   - un mapa de carpetas: qué es front, back y base, y dónde están las migraciones;
   - qué hacer si algo falla.
6. Abrible en VS Code: la carpeta raíz es el repositorio con su código. Se añade `.vscode/tasks.json` con las tareas
   «Iniciar SGIP» y «Detener SGIP», que llaman a los mismos `.cmd`.

## No-objetivos

- Programar en el otro computador: no se instalan herramientas ni se arranca Vite en modo desarrollo.
- Publicar en un servidor, enviar correos (SMTP) o el logo (RF-64). Todo eso es después del 12.
- Sustituir la muestra actual (`muestra/`, bash). Sigue igual y es independiente.
- Otros sistemas operativos: solo Windows 10 y 11.

## Anti-objetivos (fracaso aunque «funcione»)

- Que el zip lleve el `application.yml` o un `.env` locales del usuario, o cualquier secreto.
  - El jar se construye desde una copia limpia del repositorio (`git archive`), nunca desde la carpeta de trabajo.
- Que toque el MySQL del instructor: su servicio, su puerto 3306 o sus bases.
- Que deje procesos colgados que el `DETENER` no apague, o que apague procesos ajenos.
- Que falle en silencio. Cada fallo dice en español qué pasó y qué hacer.

## Restricciones

- **Java:**
  - El back está compilado para Java 25.
  - El instructor puede tener otra versión, así que el paquete lleva su **propio Java mínimo**, generado con `jlink`
    desde el JDK 25 local, sin descargar nada.
  - Se usa siempre ese. Es decisión del orquestador, para que una versión distinta de Java no lo rompa.
- **MySQL:**
  - Se usa el `mysqld.exe` instalado, buscado así:
    1. el PATH;
    2. `C:\Program Files\MySQL\MySQL Server *\bin`;
    3. `C:\Program Files (x86)\...`.
  - Probado en 9.7. Se exige **8.0 o superior**; con una versión menor, mensaje claro.
  - La carpeta de datos propia se crea con `mysqld --initialize-insecure`: `root` sin clave, escuchando solo en
    `127.0.0.1`.
- **Node:** el front corre con un servidor de archivos de **Node sin dependencias**: `web/servidor-entrega.mjs`, con
  módulos estándar de Node 18 o superior y sin `node_modules`. Hace dos cosas:
  - sirve `web/dist`;
  - reenvía `/api/*` al back en 8080 (proxy).
- **Lanzador:**
  - Escrito en **PowerShell 5.1**, que viene con Windows: `herramientas/sgip.ps1`.
  - Los `.cmd` solo lo llaman con `-ExecutionPolicy Bypass`.
  - Sin Git Bash.
- **Puertos fijos 3307, 8080 y 5173:**
  - Se usan puertos fijos porque son más fáciles de explicar al instructor.
  - Si uno está ocupado por algo ajeno, mensaje claro con el puerto y el programa que lo usa. No se elige otro en
    silencio.
- **Rutas:** la carpeta descomprimida puede tener espacios y tildes (por ejemplo «Escritorio\Proyecto Final»).
- **Datos:** carpeta `datos-sgip\` dentro de la raíz, ignorada por git. Contiene:
  - `mysql\`;
  - `archivos\` (las imágenes subidas);
  - `registros\` (los logs);
  - `estado.json` (PIDs y puertos).

## Cómo se carga la base sin `.sh`

### Enfoques considerados

1. **El lanzador ejecuta las migraciones en orden con `mysql.exe`.** Es fiel a la cadena real, pero reescribe en
   PowerShell el orden a mano de `aplicar.sh`, incluidas sus particularidades (V8 de demostración en medio). Habría
   dos fuentes de verdad.
2. **Volcado único generado al empaquetar.** **Elegido.**
   - Al construir el zip, en esta máquina, se levanta una base limpia con la cadena real:
     - `aplicar.sh --demo`;
     - el back, que aplica V32 y siguientes con Flyway;
     - los usuarios de ejemplo.
   - Después se vuelca con `mysqldump` a `database/entrega/sgip_entrega.sql`. El volcado incluye esquema, datos,
     rutinas o triggers si los hubiera, y la tabla `flyway_schema_history`.
   - En el otro computador el lanzador solo hace `mysql.exe < sgip_entrega.sql` y el back arranca sin migraciones
     pendientes.
   - Es una sola fuente: el volcado sale de la cadena verdadera.
   - El instructor sigue viendo las migraciones en `database/migrations` y `backend/src/main/resources/db/migration`.
3. **Llevar la carpeta de datos de MySQL ya cargada.** Es lo más rápido al abrir, pero esa carpeta solo la abre la
   misma versión de MySQL (9.7). Con otra versión no arranca. Descartado.

### Generación del volcado

- Usa el `mysqldump` 9.7 local.
- Opciones: `--routines --triggers --events --default-character-set=utf8mb4 --set-gtid-purged=OFF`, más las
  opciones de compatibilidad que haga falta.
- El volcado debe cargar sin errores en 8.0 o superior. Riesgo: no se puede probar 8.x aquí sin descargarlo. El
  volcado se revisa en busca de sintaxis propia de 9.x.
- Los usuarios de ejemplo van con sus claves ya derivadas (PBKDF2), así que no se calcula nada en el otro
  computador.
- Mismos correos y claves que la muestra (`muestra/lib/muestra.sh`) y la guía los nombra.
- La tienda de ejemplo es la de la muestra actual.

## El empaquetado (lado nuestro)

`empaquetar/empaquetar.sh` se ejecuta solo en esta máquina. El instructor nunca lo usa, y el bash aquí sí vale.
Pasos:

1. Copia limpia del commit actual con `git archive HEAD`, en una carpeta temporal.
2. Back: `mvnw -DskipTests package` en la copia limpia. El jar va a `entrega/backend/sgip.jar`.
3. Front: `npm ci && npm run build` en la copia limpia, que produce `web/dist`.
4. Java mínimo: `jlink` con los módulos que pida el jar (se calculan con `jdeps` y se fijan en el script), hacia
   `entrega/java/`.
5. Volcado, como se describe arriba, con una base temporal propia en un puerto al azar. **Nunca la 3306.**
6. Zip: `SGIP-entrega-AAAA-MM-DD.zip`, con una carpeta raíz `SGIP\` que contiene:
   - el código (copia limpia);
   - `entrega\` (jar y Java);
   - `web\dist\`;
   - `database\entrega\sgip_entrega.sql`;
   - `INICIAR-SGIP.cmd` y `DETENER-SGIP.cmd`;
   - `herramientas\sgip.ps1`;
   - `LEEME-INSTRUCTOR.md`;
   - `.vscode\tasks.json`.

   Quedan fuera: `node_modules`, `target`, `.muestra-datos`, `datos-sgip`, `docs/informe/*` sin versionar y los
   archivos `SGIP_*.pdf` o `.docx` sueltos. Va solo lo versionado más lo generado.

### Decisiones del orquestador

- Se calcula un tamaño de 150 a 250 MB, sobre todo por el Java mínimo y el jar.
- El zip se deja en `C:\dev\SGIP-entregas\`, fuera del repositorio.
- No se commitea ningún zip, jar, `dist` ni volcado. Sí se commitean:
  - el script que genera el volcado;
  - el `.gitignore` de `database/entrega/`.

## El lanzador (`herramientas/sgip.ps1`)

### `iniciar`

1. Comprueba Node 18 o superior y `mysqld` 8.0 o superior. Si falta algo, lo dice y para.
2. Si ya está encendido y es nuestro, no vuelve a encender nada: abre el navegador y termina.
3. Libera puertos: si el 3307, 8080 o 5173 está ocupado por un proceso ajeno, dice cuál y para.
4. Base, la primera vez:
   - `--initialize-insecure` en `datos-sgip\mysql`;
   - arranque en 3307 con `--no-defaults` y las mismas banderas que la muestra (utf8mb4, `bind-address=127.0.0.1`);
   - carga del volcado con `mysql.exe --default-character-set=utf8mb4`;
   - una marca `base.cargada`.

   Si la carga se corta, el siguiente intento recrea la base.
5. Back: `entrega\java\bin\java.exe -jar entrega\backend\sgip.jar`, con las mismas propiedades que pasa hoy la
   muestra (URL JDBC al 3307, `root` sin clave, `SGIP_ARCHIVOS_RAIZ`, `--server.address=127.0.0.1`). Espera a que
   `/api/v1/...` responda 401.
6. Front: `node web\servidor-entrega.mjs --puerto 5173 --api http://127.0.0.1:8080`. Espera hasta que `/` y un
   recurso de `dist/assets` respondan 200.
7. Guarda el estado y abre `http://127.0.0.1:5173` en el navegador predeterminado.
8. Ventana: muestra los pasos en español y al final «Listo». Se puede cerrar; los procesos siguen.

### `detener`

- Apaga solo los PIDs guardados.
- Antes comprueba que cada uno sigue siendo nuestro: su línea de comandos lleva la ruta de `datos-sgip`, del jar o
  del `servidor-entrega.mjs`.
- La base se apaga limpia, con `mysqladmin shutdown` al 3307, y solo si no responde se fuerza.

### Errores

Cada paso deja su log en `datos-sgip\registros\` y el mensaje nombra el archivo.

## `servidor-entrega.mjs`

- Usa solo `node:http`, `node:fs` y `node:path`.
- Sirve `web/dist`:
  - tipos MIME correctos;
  - `index.html` para cualquier ruta del SPA sin extensión;
  - impide salirse de `dist` (path traversal).
- Proxy de `/api/*` al back: conserva método, cabeceras y cuerpo, y reenvía también las descargas en binario
  (Excel, PDF).
- Escucha solo en `127.0.0.1`.

## Pruebas (qué demuestra que está terminado)

- **Unitarias del servidor del front** (Vitest, en `web/`):
  - sirve `index.html` y los recursos;
  - responde a una ruta del SPA;
  - bloquea `../`;
  - el proxy reenvía método, cuerpo y estado.
- **Prueba de punta a punta del paquete** (script de verificación nuestro, en bash está bien):
  1. genera el zip;
  2. lo descomprime en una carpeta temporal **con espacios y tildes en la ruta**;
  3. ejecuta `INICIAR-SGIP.cmd` sin navegador (variable `SGIP_SIN_NAVEGADOR=1`);
  4. comprueba que:
     - las tablas existen en el 3307;
     - el login de admin a través del front (5173 → 8080) funciona;
     - las tildes salen bien;
     - existe un recurso del front;
  5. `DETENER`: los tres procesos terminan y los puertos quedan libres;
  6. segundo `INICIAR`: no recarga la base y los datos persisten.
- **e2e:** la suite Playwright completa contra esa instancia (`SGIP_E2E_CONFIRMO=si`), en Chromium.
- **Seguridad:**
  - el zip no contiene `application.yml`, `.env`, `.muestra-datos` ni claves locales (comprobación automática
    sobre la lista del zip);
  - nada escucha fuera de `127.0.0.1`.

## Lo que queda al implementador

- Estructura interna del `.ps1`.
- Cómo esperar a cada servicio.
- Módulos exactos de `jlink`.
- Opciones finas de `mysqldump`.
- Redacción de la guía, en español sencillo, para alguien técnico que no conoce el proyecto.

## Decisiones tras la revisión en frío (orquestador, 2026-12-09)

1. **Fin de línea y codificación.** `.gitattributes` gana `*.cmd text eol=crlf` y `*.ps1 text eol=crlf`. El `.ps1` se
   guarda en UTF-8 con BOM para que PowerShell 5.1 lea las tildes. La prueba del zip comprueba CRLF en `.cmd`/`.ps1` y
   el BOM del `.ps1`.
2. **Qué entra al zip.** Todo lo nuevo se commitea en la rama antes de empaquetar. `empaquetar.sh` usa siempre
   `HEAD` (imprime el commit) y avisa, sin abortar, si el árbol tiene cambios: no entran. Los archivos del informe del
   usuario (`docs/informe/*`, `SGIP_*.pdf|docx`) siguen la decisión del usuario (ver abajo).
3. **Usuarios de ejemplo en cada arranque.** Al empaquetar se genera `database/entrega/usuarios_entrega.sql` con las
   claves ya derivadas (mismo contenido que arma `cargar_usuarios` de la muestra). El lanzador lo aplica en **cada**
   `iniciar`, como la muestra: repone claves y PIN y desbloquea cuentas. Orden del volcado: `aplicar.sh --demo` →
   back (Flyway V32+) → usuarios → **apagar el back** → `mysqldump`.
4. **MySQL mínimo: 8.0.16** (primer CHECK real). El lanzador lee `mysqld --version` y, si es menor, lo dice antes de
   tocar nada; si la carga del volcado falla con una versión válida, el mensaje dice «la carga falló» y nombra el log.
5. **Base temporal del empaquetado.** `empaquetar.sh` reutiliza las funciones de `muestra/lib/muestra.sh` (`source`,
   con su carpeta de datos en un temporal y puertos al azar) para no duplicar la cadena. Es lado nuestro; la muestra no
   cambia.
6. **e2e del paquete.** Se genera el zip primero; la prueba lo descomprime en una carpeta aparte y corre allí el e2e
   (`SGIP_E2E_URL=http://127.0.0.1:5173`, `SGIP_E2E_CONFIRMO=si`). El zip entregado nunca se toca. Antes de probar, la
   prueba exige los puertos 3307/8080/5173 libres (si la muestra del usuario está encendida, lo dice y para).
7. **Java mínimo (`jlink`).** Criterio de aceptación: no basta con que arranque; en el paquete deben funcionar el e2e
   completo, subir una imagen de producto y descargar un informe en Excel y un PDF de cotización.
8. **Correo de recuperación.** Sin SMTP, el código sale solo en `datos-sgip\registros\backend.log`; la guía lo dice.
9. Las pruebas no cuentan migraciones consecutivas (no existe V51).
