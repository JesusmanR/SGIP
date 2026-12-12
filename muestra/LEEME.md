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
