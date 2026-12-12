# ADR-0037 · La sesión del navegador va en una cookie httpOnly

Estado: aceptada · 2026-12-12

## Contexto

El token de sesión vivía en `sessionStorage` y viajaba en `Authorization: Bearer`. Cualquier guion que lograra
ejecutarse en la página (XSS) podía leerlo y usarlo desde otro equipo. El diseño está en
`docs/superpowers/specs/2026-12-12-sesion-en-cookie-design.md` (con su «Revisión 2», que manda donde choca).

## Decisión

**Cookie `sgip_sesion` más cabecera propia `X-SGIP-Usuario`.**

- `POST /api/v1/auth/login` emite `Set-Cookie: sgip_sesion=<token>; HttpOnly; SameSite=Strict; Path=/api`, sin
  `Max-Age` (cookie de sesión del navegador). La caducidad real sigue siendo la de la tabla `sesiones` (30 minutos
  sin uso). `Secure` lo fija la propiedad `sgip.sesion.cookie-segura` (por omisión `false`, porque el paquete local
  corre en `http://localhost`); en producción, con HTTPS, va en `true`.
- `FiltroSesion` lee **una sola fuente por petición**. Si viene `Authorization: Bearer` (el esquema se reconoce sin
  distinguir mayúsculas, RFC 9110), se usa solo esa cabecera y **nunca se cae a la cookie**, aunque el token no valga.
  Si no, la cookie vale **solo** con `X-SGIP-Usuario` igual al dueño de esa sesión (solo dígitos). Falta o no
  coincide: la petición queda sin autenticar y la cadena responde 401. El token resuelto queda en el atributo de
  petición `sgip.token`; `cambiarClave` y `salir` leen solo ese atributo (si falta en `cambiarClave`, es un error de
  programación: `IllegalStateException`).
- `POST /api/v1/auth/logout` es **público**: responde siempre 204 y siempre borra la cookie (`Max-Age=0`, mismos
  atributos). Cierra la fila de la sesión solo si el filtro resolvió un token válido.
- El front guarda la sesión **sin el token** y manda `X-SGIP-Usuario`, nunca `Authorization`. En las rutas públicas
  (ingreso y recuperación) no manda la cabecera, para que una cookie viva, propia o ajena, no influya.
- Los clientes que no son navegador (pruebas e2e por API, `curl` del paquete) siguen con `Bearer`.

## Modelo de amenazas y límites

- **Qué protege y qué no.** Impide que un guion **se lleve** la sesión a otro equipo. **No** impide que la **use**
  desde la propia página mientras la pestaña vive: puede poner `X-SGIP-Usuario`, que es un marcador anti-CSRF, no un
  secreto.
- **Anti-CSRF.** Depende de **no habilitar CORS** y de `SameSite=Strict`: una página ajena no puede poner una
  cabecera propia en una petición hacia nuestro origen sin una autorización CORS. No hay token CSRF de Spring: sería
  otra cookie legible por JavaScript y no resolvería la mezcla de usuarios. Habilitar CORS o quitar `SameSite=Strict`
  reabre la puerta y exige un ADR nuevo.
- **El JSON del ingreso aún trae el token.** Se mantiene para los clientes que no son navegador; el front lo descarta
  al guardar. Un guion que interceptara la respuesta del propio ingreso (antes de guardarla) lo vería: riesgo
  residual aceptado.
- **Los puertos comparten cookies (R5).** Dos instancias de SGIP en `localhost` con puertos distintos comparten
  `sgip_sesion`, y la regla de un navegador, una sesión, aplica entre ellas. En el servidor hay un solo origen. El
  «origen único» depende de que `servidor-entrega.mjs` y el proxy de Vite reenvíen `Cookie` y `Set-Cookie` tal cual
  (hay pruebas, también con dos `Set-Cookie`).
- **Un navegador, una sesión.** Dos ingresos en el mismo navegador comparten la cookie: el último manda y la otra
  pestaña, que aún guarda al usuario anterior, recibe 401 en su siguiente petición (`X-SGIP-Usuario` no coincide) y
  vuelve al ingreso, en silencio, como con cualquier 401. Para dos usuarios a la vez: dos navegadores o una ventana
  privada.
- **Salir sin red (R9).** Si `salir` falla, la sesión local se borra igual y la cookie vive hasta que caduque por
  inactividad (30 minutos). No tiene arreglo desde JavaScript: es `HttpOnly`.
- **Salir desde una pestaña vieja.** Si otro usuario entró después en el mismo navegador, el `logout` de la pestaña
  vieja borra la cookie del otro y no cierra su fila en la tabla (la fila caduca por inactividad). Molesta, no
  expone nada.
- **Un POST de otro sitio a `logout`** no lleva la cookie (`SameSite=Strict`), así que no cierra ninguna sesión; a lo
  sumo borra la cookie local del navegador, que equivale a pedir ingresar de nuevo.
- **Imágenes y descargas (R7, R8).** `imagenAutenticada` y `descargar` usan `fetch` con `X-SGIP-Usuario` y no cierran la
  sesión ante un 401. Ningún `<a href>`, `<img src>` ni `window.open` puede apuntar a `/api`: no llevarían la
  cabecera y darían 401.

## Alternativas descartadas

- **Cookie más token CSRF de Spring (doble envío):** más piezas, otra cookie legible por JavaScript, y no detecta la
  mezcla de usuarios entre pestañas.
- **Dejar el token en `sessionStorage`, documentado:** es el pendiente de seguridad que se quería cerrar.
- **Quitar el token del JSON del ingreso:** obligaría a rehacer las ayudas e2e por API y no protege más, porque el
  front ya no lo guarda.

## Consecuencias

- Cerrar la pestaña ya no basta para que la cookie muera: muere al cerrar el navegador, al salir o al caducar. La
  pestaña nueva igual pide ingresar, porque no tiene la sesión local. El manual del vendedor dice «Salir» al terminar
  el turno.
- En producción hay que poner `sgip.sesion.cookie-segura=true` (y servir por HTTPS).
- Las ayudas e2e de pantalla ponen la cookie en el contexto de Chrome y guardan la sesión sin token.
