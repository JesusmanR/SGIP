# Muestra local de SGIP

Un doble clic en `arrancar-muestra.cmd` levanta todo en tu computador: su propia
base de datos (aparte de la tuya), el sistema y la pantalla, y abre el navegador.
Para apagar todo, doble clic en `detener-muestra.cmd`.

- La primera vez tarda varios minutos (prepara la base y el programa). Espera.
- Los datos viven en la carpeta `.muestra-datos/` (no se sube a Git). Para
  empezar de cero: apaga la muestra y borra esa carpeta.
- Si lo abres dos veces, la segunda solo abre el navegador.
- Si algo falla, el mensaje dice qué mirar en `.muestra-datos/registros/`.
- Después de actualizar el código (git), el primer arranque vuelve a preparar
  la pantalla y el programa: tarda varios minutos y necesita internet.

El guion para presentar (qué enseñar y qué decir, con el diseño nuevo, las
cotizaciones, los informes y la nota del descuento) está en `GUIA.md`.

Necesita Java 25, Node 24, MySQL Server 9.7 (solo el programa; no usa tu base)
y Git para Windows.

## Usuarios (claves de prueba, solo locales)

| Quién | Correo | Clave |
|---|---|---|
| Administrador | admin@muestra.com | Admin-Muestra-26 |
| Vendedor | vendedor@muestra.com | Vende-Muestra-26 |
| Plataforma | plataforma@muestra.com | Plata-Muestra-26 |

PIN del administrador (lo pide la caja para autorizar descuentos y encargos): 4829.

Ninguno obliga a cambiar la clave al entrar. La empresa de la muestra queda
en estado ACTIVA, así que la prueba gratuita no la afecta.

Estos usuarios se ponen solo la primera vez que se arranca la muestra. Después
nada se repone solo: si alguien cambia una clave, esa clave sigue valiendo, y
si un administrador queda bloqueado, lo desbloquea la cuenta de plataforma.
Para volver a la muestra de fábrica, apaga la muestra y borra la carpeta
`.muestra-datos` (se pierde lo que se haya escrito).

## Activar «Iniciar sesión con Google» (opcional)

Sin estos pasos la muestra funciona igual, solo que no aparece el botón de
Google. Para que aparezca, Google tiene que darte un «ID de cliente»: es como
la placa de tu aplicación. **No es secreto.** Google también te muestra un
«secreto del cliente»: **SGIP no lo usa; no lo copies ni lo compartas.**

### 1. Crear el ID de cliente (una sola vez)

Entra a <https://console.cloud.google.com> con tu cuenta de Gmail. Los nombres
de los menús pueden cambiar un poco.

1. Arriba, en el selector de proyectos, elige **Proyecto nuevo**, ponle un
   nombre (por ejemplo «SGIP») y créalo. Déjalo seleccionado.
2. Abre el menú **Google Auth Platform** (la pantalla de consentimiento, lo que
   Google le muestra a quien entra). Pulsa **Comenzar** y llena: nombre de la
   aplicación («SGIP»), tu correo de asistencia, público **Externo** y tu
   correo de contacto. Acepta las condiciones y guarda.
3. En **Clientes**, pulsa **Crear cliente** y elige el tipo **Aplicación web**.
4. En **Orígenes autorizados de JavaScript** agrega estas dos direcciones, tal
   cual, sin barra al final:
   - `http://localhost`
   - `http://localhost:5173`
5. No llenes «URI de redireccionamiento». Pulsa **Crear**.
   Google puede tardar desde unos minutos hasta unas horas en aplicar una
   dirección nueva. Si el botón falla justo después, espera y vuelve a probar.
6. Copia el **ID de cliente**: termina en `.apps.googleusercontent.com`.

Si tu aplicación queda en estado «Prueba» (en **Público**), igual debería dejar
entrar con cualquier Gmail, porque SGIP solo pide el nombre y el correo. Si
Google lo impide, agrega tu correo en **Usuarios de prueba**.

### 2. Ponerlo en la muestra

1. Si nunca la has encendido, enciéndela una vez para que se cree la carpeta
   `.muestra-datos`. Queda en la carpeta principal del proyecto, al lado de las
   carpetas `muestra`, `web` y `backend`. **No está dentro de `muestra`:** desde
   `arrancar-muestra.cmd` hay que subir una carpeta para verla.
2. Con el Bloc de notas, crea dentro de esa carpeta un archivo llamado
   `google-cliente-id.txt` y pega el ID de cliente en la primera línea. Cuida
   que no quede como `google-cliente-id.txt.txt`.
3. Apaga la muestra (`detener-muestra.cmd`) y vuelve a encenderla. Abrirla dos
   veces no basta.

Desde ese momento la muestra se abre en `http://localhost:5173` (y no en
`127.0.0.1`). Ten en cuenta:

- El botón solo funciona en esa dirección. Si otro programa está usando el
  puerto 5173, la muestra toma otro número y **el botón de Google no
  funcionará**: cierra ese programa y vuelve a encender.
- Si habías instalado SGIP como aplicación (botón «Instalar SGIP»), ese ícono
  abre la dirección vieja. Instálalo de nuevo desde `localhost`.
- Hace falta internet.
- Con Google se entra a los negocios **creados con Google**. Un correo que ya
  tiene cuenta con contraseña sigue entrando con su contraseña, y los
  vendedores también.
- Si borras `.muestra-datos` para empezar de cero, se borra también este
  archivo.

## Para quien mantiene esto

- Lógica: `lib/muestra.sh`. Usuarios: `datos/usuarios_muestra.sql`.
- Prueba de punta a punta: `bash muestra/verificar_muestra.sh`.
- Esas mismas claves están como valores por defecto en `lib/muestra.sh`
  (la prueba las necesita para entrar).

### Si los textos salen con letras raras («M├│viles»)

Hasta la corrección H-2, `database/aplicar.sh` cargaba los archivos SQL con
el cliente `mysql` sin indicarle la codificación. En Windows el cliente usa
la de la consola (cp850), así que algunas tildes se guardaron mal: «Móviles»
quedó como «M├│viles» en Impuestos, reglas de IVA, retenciones, medios de
pago, roles y parámetros. La corrección ya está en el código, pero **la
muestra que ya existe conserva los textos viejos**: la tienda de ejemplo se
carga una sola vez (marca `.muestra-datos/esquema.cargado`) y nunca se
reescribe sola.

Para corregirla hay que recrear los datos de la muestra:

1. Apagar la muestra: `detener-muestra.cmd`.
2. Borrar la carpeta `.muestra-datos` de esa copia de la muestra.
3. Arrancar de nuevo con `arrancar-muestra.cmd`: vuelve a cargar todo,
   ahora en UTF-8, y vuelve a poner los usuarios de fábrica.

Ojo: se pierde cualquier dato que se haya escrito en la muestra (ventas,
productos nuevos, cambios de configuración). Si esa copia no tiene nada que
guardar, no hay problema.

Para comprobar una base, con la muestra en marcha o con cualquier base de
desarrollo: `bash database/verificar_codificacion.sh -u root -p`. La prueba
de punta a punta de la muestra (`verificar_muestra.sh`) también lo hace.
