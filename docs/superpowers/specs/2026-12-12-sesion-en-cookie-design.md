# La sesión del navegador en una cookie httpOnly — diseño

Fecha: 2026-12-12 · Rama: `feat/sesion-en-cookie` · Tamaño: proyecto (toca ingreso, filtro, front y e2e) · ADR nuevo: ADR-0037.

Decisiones marcadas *(decisión del orquestador)*: el usuario pidió avanzar sin preguntas de alcance (2026-11-25) y
continuar el desarrollo (2026-12-12); este cambio estaba en la hoja de ruta tras RF-16 y RF-18.

## 1. Intención

Hoy el token de sesión vive en `sessionStorage` (`web/src/servicios/sesion.js`) y viaja en `Authorization: Bearer`.
El propio código lo anota como límite: cualquier guion que logre ejecutarse en la página (XSS) puede leer el token y
usarlo desde otro equipo. La defensa es una cookie `HttpOnly`: el navegador la envía sola y JavaScript no la puede
leer.

## 2. Objetivos, no objetivos y antiobjetivos

- **Objetivo:** el front ya no guarda ni envía el token; el navegador se autentica con una cookie `HttpOnly`.
- **No objetivos:** cambiar la duración de la sesión, la tabla de sesiones, el PIN, la recuperación de clave o el
  ingreso de la plataforma; CORS (front y API siguen en un único origen, por el proxy de Vite).
- **Antiobjetivos:**
  - **A1.** Abrir una puerta CSRF: que otra página haga que el navegador del cajero mande una petición autenticada.
  - **A2.** Que una pestaña muestre a un usuario y actúe como otro (dos ingresos en el mismo navegador comparten la
    cookie).
  - **A3.** Romper a los clientes que no son navegador (pruebas e2e por API, MockMvc) o el paquete de entrega.
  - **A4.** Que cerrar sesión deje la cookie viva.

## 3. Enfoques

| Enfoque | Veredicto |
|---|---|
| **A. Cookie `HttpOnly` + cabecera `X-SGIP-Usuario` obligatoria con la cookie; `Bearer` sigue para clientes que no son navegador** | **Elegido** *(decisión del orquestador)*: la cabecera propia no la puede poner otra página sin CORS (que no está habilitado), así que cierra A1; y como lleva el usuario de la pestaña, el servidor detecta A2 |
| B. Cookie + token CSRF de Spring (`CookieCsrfTokenRepository`, doble envío) | Descartado: más piezas (otra cookie legible por JS, manejo del token en cada envío) y no resuelve A2 |
| C. Dejarlo como está, documentado | Descartado: es el pendiente de seguridad anotado en `sesion.js` |

## 4. Diseño

### 4.1 Servidor

- **Ingreso** (`POST /api/v1/auth/login`): además de la respuesta de hoy, emite
  `Set-Cookie: sgip_sesion=<token>; HttpOnly; SameSite=Strict; Path=/api`, sin `Max-Age` (cookie de sesión del
  navegador: muere al cerrarlo; la caducidad real sigue siendo la de la tabla de sesiones, RNF-09).
  `Secure` se controla con la propiedad `sgip.sesion.cookie-segura` (por omisión `false`, porque el paquete local
  corre en `http://localhost`; en el servidor con HTTPS va en `true`, y queda anotado en el manual técnico).
  La respuesta JSON sigue trayendo el token para los clientes que no son navegador *(decisión del orquestador:
  quitarlo obligaría a rehacer las ayudas e2e y no protege más contra XSS, porque el front deja de guardarlo; el
  riesgo residual de un guion que intercepte el propio ingreso queda escrito en el ADR)*.
- **Filtro** (`FiltroSesion`): orden de lectura:
  1. `Authorization: Bearer` → como hoy (sin cabecera extra: un sitio ajeno no puede poner esa cabecera).
  2. Si no, la cookie `sgip_sesion` → **solo vale si la petición trae `X-SGIP-Usuario` igual al `usuarioId` de esa
     sesión**. Falta o no coincide → la petición queda sin autenticar (la cadena responde 401, como hoy con un token
     malo). El filtro sigue sin rechazar por sí mismo.
  - La ruta del contador de prueba (`/api/v1/empresa/prueba`) mantiene su regla de no alargar la sesión, venga por
    cookie o por cabecera.
- **Cerrar sesión** (`POST /api/v1/auth/logout`): cierra la sesión de la cookie o del `Bearer` y **siempre** responde
  con `Set-Cookie: sgip_sesion=; Max-Age=0; Path=/api; HttpOnly; SameSite=Strict` (A4). Sigue respondiendo 204 en
  todos los casos.
- **Cambiar la clave** (`POST /api/v1/auth/clave`): hoy saca el token actual de la cabecera para conservar esa sesión;
  ahora lo saca de la cabecera **o** de la cookie, con la misma regla del paso 2.
- Las descargas y las imágenes (`imagenAutenticada`, `descargar`) ya usan `fetch`: con la cookie ya no necesitan la
  cabecera `Authorization`, pero sí `X-SGIP-Usuario`.

### 4.2 Front

- `sesion.js` guarda lo mismo que hoy **menos el token** (usuario, rol, empresa, bandera de cambio de clave). Una
  sesión guardada con token (de una versión anterior) se lee sin él.
- `api.js` (`pedir`, `subir`, `descargar`, `imagenAutenticada`) deja de poner `Authorization` y pone
  `X-SGIP-Usuario: <usuarioId>` cuando hay sesión. `fetch` a la misma origen ya envía la cookie
  (`credentials: 'same-origin'`, que es el valor por omisión; se escribe explícito).
- Un 401 hace lo de hoy: borra la sesión local y lleva al ingreso. Eso cubre A2: si en otra pestaña entró otro usuario,
  esta pestaña recibe 401 en su siguiente petición y vuelve al ingreso.
- Salir llama a `logout` como hoy.

### 4.3 Comportamiento que cambia para el usuario *(decisión del orquestador)*

- **Un navegador, una sesión.** Hoy dos pestañas del mismo navegador pueden tener usuarios distintos; después, el
  último ingreso manda y la otra pestaña vuelve al ingreso en su siguiente acción («Tu sesión terminó…», el texto de
  hoy para un 401). Para dos usuarios a la vez en un equipo: dos navegadores o una ventana privada.
- **Cerrar la pestaña** ya no basta para que la cookie muera; muere al cerrar el navegador, al salir o al caducar por
  inactividad. La pestaña nueva igual pide ingresar, porque no tiene los datos locales; el ingreso nuevo reemplaza la
  cookie. El manual del vendedor dirá «Salir» al terminar el turno (ya lo dice como buena práctica).

## 5. Pruebas (TDD)

- **MockMvc / filtro (sin base):** cookie + `X-SGIP-Usuario` correcto → autenticado; cookie sin la cabecera → 401;
  cookie con otro usuario → 401; `Bearer` sin cabecera extra → autenticado (como hoy); ingreso → `Set-Cookie` con
  `HttpOnly`, `SameSite=Strict`, `Path=/api` y sin `Secure` por omisión (con la propiedad en `true`, con `Secure`);
  salir → `Set-Cookie` con `Max-Age=0` también sin sesión; cambiar la clave con cookie conserva esa sesión.
- **Front (Vitest):** `guardarSesion` no guarda el token aunque venga; `pedir` manda `X-SGIP-Usuario` y no manda
  `Authorization`; `imagenAutenticada` y `descargar` igual; una sesión vieja con token se lee sin él.
- **E2E (Chrome):** tras entrar por la pantalla, `sessionStorage` no contiene el token y `document.cookie` no muestra
  `sgip_sesion` (es `HttpOnly`), y la navegación normal funciona; salir y volver atrás no deja ver datos; ingresar con
  otro usuario en una segunda pestaña hace que la primera vuelva al ingreso en su siguiente acción. Las ayudas e2e
  por API (`web/e2e/soporte/api.js`) siguen usando `Bearer`.

## 6. Documentación

ADR-0037 (por qué cookie + cabecera propia y no token CSRF; riesgo residual; `Secure` en producción), `docs/api.md`
(ingreso, salir, la cabecera `X-SGIP-Usuario`), `docs/manual-tecnico.md` (seguridad y la propiedad
`sgip.sesion.cookie-segura`), el manual del vendedor (un navegador, una sesión). Se quita la nota de límite de
`sesion.js`.

## 7. Lo que queda al implementador

Nombres internos, dónde se arma la cookie (una sola clase para ingreso y salida), y cómo MockMvc pone la cookie.
