# SGIP — guía para el instructor

SGIP (Sistema de Gestión de Inventario de Productos) es el proyecto final del programa Tecnología en
Análisis y Desarrollo de Software (SENA). Esta carpeta trae el sistema completo, listo para encender con
doble clic, y todo su código para abrirlo en VS Code.

## Qué necesita el computador

- Windows 10 u 11.
- **MySQL Server 8.0.16 o superior** instalado (probado con 9.7). **MariaDB no sirve** (es la que trae XAMPP):
  si el computador solo tiene XAMPP, hay que instalar MySQL Server aparte; los dos pueden convivir. Solo se usa el programa `mysqld`: SGIP
  crea **su propia base aparte**, en el puerto **3307**. No pide tu contraseña de MySQL, no usa tu
  servicio ni tu puerto 3306 y no toca tus bases.
- **Node.js 18 o superior** (solo para servir la pantalla; no se instala nada con npm).
- **Java no hace falta**: el paquete trae su propio Java 25 mínimo en `entrega\java\`.
- No necesita internet.

## Antes de la primera vez

Si el zip llegó por correo o por internet, Windows lo marca como «de otro equipo». Para evitar avisos:
clic derecho sobre el `.zip` > **Propiedades** > marca **Desbloquear** > Aceptar. Después, clic derecho >
**Extraer todo**. La carpeta puede llevar espacios o tildes en la ruta (por ejemplo `Escritorio\Proyecto Final`),
pero **mejor fuera de OneDrive** u otra carpeta sincronizada (en muchos equipos el Escritorio y Documentos están en
OneDrive): la sincronización puede dañar la base mientras se usa. Lo más seguro es una carpeta como `C:\SGIP`. Si
el lanzador detecta OneDrive, lo avisa en amarillo.

## Encender y apagar

| Para | Haz doble clic en | Qué pasa |
|---|---|---|
| Encender | `INICIAR-SGIP.cmd` | La primera vez crea la base y carga la tienda de ejemplo (1 a 3 minutos). Después enciende la base, el back y el front, y abre el navegador en <http://127.0.0.1:5173>. |
| Apagar | `DETENER-SGIP.cmd` | Apaga los tres programas que encendió SGIP, y nada más. |

- La ventana negra muestra cada paso y termina con «Listo». Se puede cerrar: SGIP sigue encendido.
- Las veces siguientes, `INICIAR-SGIP.cmd` reutiliza los datos (no vuelve a cargar nada) y tarda menos.
- Si se abre dos veces, la segunda solo abre el navegador (o, si la primera aún está encendiendo, espera a que
  esa termine).
- Desde VS Code: **Terminal > Ejecutar tarea > «Iniciar SGIP»** o **«Detener SGIP»** (hacen lo mismo).

## Usuarios de ejemplo

| Rol | Correo | Clave |
|---|---|---|
| Administrador de la tienda | `admin@muestra.com` | `Admin-Muestra-26` |
| Vendedor (cajero) | `vendedor@muestra.com` | `Vende-Muestra-26` |
| Plataforma (administra las empresas) | `plataforma@muestra.com` | `Plata-Muestra-26` |

- **PIN del administrador**: `4829`. La caja lo pide cuando un vendedor intenta algo que necesita permiso
  (un descuento, o vender algo agotado como encargo). El administrador se autoriza a sí mismo.
- Ninguna cuenta obliga a cambiar la clave al entrar.
- Estas claves y el PIN se ponen solo la primera vez que se enciende SGIP; después nada se repone solo
  (como en producción): si cambias una clave, esa clave sigue valiendo al reiniciar. Si un administrador
  queda bloqueado por intentos fallidos, lo desbloquea la cuenta de plataforma; si se bloquea el PIN de la caja, espera unos
  minutos y se libera solo. Para volver a empezar de
  fábrica, apaga SGIP y borra la carpeta `datos-sgip` (se pierde lo que hayas escrito).
- La tienda de ejemplo es «Black Steel Parts» (Bucaramanga): vende equipos de cómputo y celulares, con
  productos, clientes, proveedores e inventario. Los precios están en pesos colombianos.

## Ver la base de datos (MySQL Workbench)

Con SGIP encendido, crea una conexión nueva en Workbench:

| Campo | Valor |
|---|---|
| Hostname | `127.0.0.1` |
| Port | `3307` |
| Username | `root` |
| Password | (vacía) |

La base se llama `sgip`. La tabla `flyway_schema_history` muestra las migraciones que aplicó el back.
Este `root` sin clave solo existe en la base propia de SGIP (dentro de `datos-sgip\mysql\`) y solo
escucha en `127.0.0.1`: no se puede entrar desde otro computador.

## Cómo está armado: tres programas que se comunican

```
 Navegador ──HTTP──▶ front (node, 127.0.0.1:5173) ──/api/v1/...──▶ back (java, 127.0.0.1:8080) ──JDBC──▶ base (mysqld, 127.0.0.1:3307)
```

| Capa | Programa | Puerto | Qué hace |
|---|---|---|---|
| Front | `node web\servidor-entrega.mjs` | 5173 | Sirve la pantalla (React ya construida, en `web\dist\`) y reenvía todo lo que empieza por `/api` al back. El navegador solo habla con el 5173. |
| Back | `entrega\java\bin\java.exe -jar entrega\backend\sgip.jar` | 8080 | La API REST (Spring Boot): reglas del negocio, seguridad, informes en Excel y PDF. |
| Base | `mysqld` (el instalado), con datos en `datos-sgip\mysql\` | 3307 | MySQL con el esquema de SGIP y la tienda de ejemplo. |

Para verlo: el Administrador de tareas muestra los tres procesos (`mysqld.exe`, `java.exe`, `node.exe`), y
en el navegador, con F12 > Red, se ven las llamadas a `/api/v1/...` y sus respuestas JSON. Por ejemplo,
<http://127.0.0.1:5173/api/v1/productos> sin iniciar sesión responde 401: el front lo reenvió al back y el
back exige sesión.

## Mapa de carpetas

| Carpeta | Qué es |
|---|---|
| `web\` | **Front**: React 18 + Vite. Código en `web\src\` (pantallas en `paginas\`, piezas en `componentes\`, llamadas a la API en `servicios\api.js`). Pruebas: `*.prueba.js(x)` (Vitest) y `web\e2e\` (Playwright). `web\dist\` es la pantalla ya construida que se sirve. |
| `backend\` | **Back**: Java 25 + Spring Boot 4. Código en `backend\src\main\java\co\com\bspstore\sgip\` (`api\` controladores REST, `logica\` servicios, `datos\` acceso a datos, `modelo\` entidades, `config\` seguridad). Pruebas en `backend\src\test\`. |
| `database\migrations\` | **Base**: la cadena original de migraciones SQL (V1 a V31; `V8__datos_demo.sql` es la tienda de ejemplo). Se aplicaban con `database\aplicar.sh`. |
| `backend\src\main\resources\db\migration\` | Migraciones de Flyway (V32 en adelante), que el back aplica solo al arrancar. |
| `database\entrega\` | El volcado `sgip_entrega.sql` (esquema + datos, generado con la cadena anterior) que se carga la primera vez, y `usuarios_entrega.sql` (usuarios de ejemplo, solo la primera vez). |
| `entrega\` | Lo ya compilado: `backend\sgip.jar` (el back) y `java\` (el Java mínimo que lo ejecuta). |
| `herramientas\sgip.ps1` | El lanzador (PowerShell) que usan `INICIAR-SGIP.cmd` y `DETENER-SGIP.cmd`. |
| `docs\` | Documentación: decisiones de arquitectura (`decisiones\`, ADR), diagramas, informe y maquetas. |
| `datos-sgip\` | Se crea al encender: la base propia (`mysql\`), las imágenes subidas (`archivos\`), los registros (`registros\`) y el estado (`estado.json`). |
| `muestra\`, `empaquetar\` | Herramientas del equipo de desarrollo (en bash); no se usan aquí. |
| `escritorio\`, `movil\` | Clientes de escritorio y móvil (planeados; solo su descripción). |

## Si algo falla

Cada paso escribe su registro en `datos-sgip\registros\` y el mensaje de error dice cuál mirar.

| Mensaje | Qué hacer |
|---|---|
| «Falta Node.js» / «Falta MySQL Server» | Instala lo que falta (ver «Qué necesita el computador») y vuelve a abrir `INICIAR-SGIP.cmd`. |
| «Encontré estos MySQL, pero ninguno sirve» | El mensaje dice cuáles encontró (por ejemplo MariaDB de XAMPP o un MySQL 5.7). Instala MySQL Server 8.0.16 o superior. |
| «Falta MySQL Server» y sí está instalado | Está en una carpeta poco común: añade su carpeta `bin` (la que tiene `mysqld.exe`) al PATH de Windows y vuelve a encender. |
| «SGIP necesita los puertos 3307, 8080 y 5173…» | El mensaje nombra el programa que ocupa cada puerto. Ciérralo (o termínalo desde el Administrador de tareas) y vuelve a encender. |
| «La carga de la base falló» | Mira `datos-sgip\registros\carga.log.err`. Al volver a encender, la base se crea de cero. |
| «El back se cerró solo» / «no respondió a tiempo» | Mira `datos-sgip\registros\backend.log`. |
| Windows pregunta si quieres ejecutar el archivo | Es la marca del zip descargado: responde «Ejecutar» o desbloquea el zip (ver arriba) y vuelve a extraerlo. |
| La ventana dice que «la ejecución de scripts está deshabilitada» | El equipo tiene una directiva (de la institución) que obliga a una política de ejecución de PowerShell y anula el permiso que da `INICIAR-SGIP.cmd`. Compruébalo en PowerShell con `Get-ExecutionPolicy -List` (filas `MachinePolicy` o `UserPolicy`). Pide permiso al administrador del equipo o usa otro computador. |
| Aviso amarillo de OneDrive o de caracteres en la ruta | Apaga SGIP, mueve la carpeta a `C:\SGIP` (o descomprime ahí el zip) y vuelve a encender. |
| La pantalla no abre | Abre tú <http://127.0.0.1:5173> en Chrome. |
| «Prohibido: abre SGIP en http://127.0.0.1» | Escribe la dirección como `http://127.0.0.1:5173` o `http://localhost:5173` (otros nombres se rechazan por seguridad). |

**Empezar de cero** (la tienda de ejemplo como recién instalada): `DETENER-SGIP.cmd`, borra la carpeta
`datos-sgip` y vuelve a abrir `INICIAR-SGIP.cmd`. Se pierden las ventas y los cambios hechos.

## Recuperar una clave olvidada

La pantalla de ingreso tiene «¿Olvidaste tu contraseña?». En esta entrega no hay servidor de correo
(SMTP): el código de recuperación **no llega al correo**; queda escrito en
`datos-sgip\registros\backend.log`, en una línea que empieza por `[CORREO LOCAL]`.

## Sobre este paquete

- Lo genera `empaquetar\empaquetar.sh` desde una copia limpia del repositorio (`git archive`): no lleva
  archivos de configuración local ni secretos. El back recibe su configuración por la línea de órdenes
  (ver `herramientas\sgip.ps1`).
- La prueba automática del paquete es `empaquetar\verificar_paquete.sh` (descomprime el zip en una
  carpeta con tildes y espacios, lo enciende, recorre el sistema con Playwright y lo apaga).
