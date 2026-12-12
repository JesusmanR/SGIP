# La sesión del navegador en una cookie httpOnly — plan de implementación

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** el navegador se autentica con la cookie `HttpOnly` `sgip_sesion` más la cabecera `X-SGIP-Usuario`; el
front ya no guarda ni envía el token; `Bearer` sigue para clientes que no son navegador.

**Architecture:** el ingreso emite la cookie; `FiltroSesion` resuelve el token de una sola fuente (Bearer, o cookie
con la cabecera del dueño) y lo deja en el atributo `sgip.token`; salir es público y siempre borra la cookie; el front
manda `X-SGIP-Usuario` en vez de `Authorization`.

**Tech Stack:** Java 25, Spring Boot 4, Spring Security; React 18, Vitest; Playwright (solo Chrome).

**Spec:** `docs/superpowers/specs/2026-12-12-sesion-en-cookie-design.md` (con la **Revisión 2**, que manda donde
choque). Léelo entero; este plan no repite sus reglas.

## Global Constraints

- Rama `feat/sesion-en-cookie`, worktree `C:/dev/SGIP-cookie`. Un solo agente escribe a la vez.
- TDD: rojo por la razón correcta → verde → refactor. Commits `test:` / `feat:` / `refactor:` / `docs:` en español.
- `git add` con rutas explícitas. Nunca `docs/informe/*`, `SGIP_*.docx|pdf`, `docs/mockups/svg/Logo-*`. Nunca
  `--no-verify` ni `push --force`. No tocar `main`.
- Valores fijos: cookie `sgip_sesion`; atributos `HttpOnly; SameSite=Strict; Path=/api`, sin `Max-Age` al emitir,
  `Max-Age=0` al borrar; `Secure` según la propiedad `sgip.sesion.cookie-segura` (por omisión `false`); cabecera
  `X-SGIP-Usuario` con el `usuarioId`; atributo de petición `sgip.token`.
- Backend sin base: `cd backend && ./mvnw -q test -DexcludedGroups=conBase`; las `@Tag("conBase")` corren en CI.
  Nunca el puerto 3306 ni `C:/dev/SGIP-muestra`; no leer `application.yml` ni `.env` (sí `application.yml.ejemplo`).
- Front: el worktree no tiene `web/node_modules`; enlace temporal desde `C:/dev/SGIP-cookie/web`:
  `cmd //c "mklink /J node_modules C:\\dev\\SGIP\\web\\node_modules"`, luego `npx vitest run` y `npx eslint src e2e`;
  al terminar `cmd //c "rmdir node_modules"` (nunca `rm -rf`). Sin `npm install`.
- Comentarios solo para el *por qué*.

## Review Focus

1. **Bearer caducado + cookie válida sin cabecera** → sin autenticar (nunca cae a la cookie) → Task 1.
2. **Salir sin sesión o con cookie ajena** → 204 y `Set-Cookie` de borrado, sin cerrar la sesión ajena → Task 1.
3. **Ingresar con la cookie viva de otro usuario** → mismo resultado que sin cookie → Task 1.
4. **Sesión guardada por una versión anterior (con token)** → se lee sin token y no se envía → Task 2.
5. **Dos pestañas, segundo ingreso** → la primera termina en `/acceso` en su siguiente acción → Task 3 (e2e).

---

### Task 1: servidor — cookie, filtro, salir y cambiar clave

**Files:**
- Modify: `backend/src/main/java/co/com/bspstore/sgip/config/FiltroSesion.java`,
  `config/ConfiguracionSeguridad.java` (salir `permitAll`), `api/AutenticacionControlador.java` (ingreso emite la
  cookie; salir y cambiar clave leen `sgip.token`), `backend/src/main/resources/application.yml.ejemplo` (la propiedad)
- Create: una clase pequeña que arme la cookie de emisión y la de borrado (nombre libre, en `config` o `api`)
- Test: las pruebas MockMvc existentes de autenticación y del filtro (añadir casos) o una clase nueva
  `api/SesionEnCookieTest.java`

**Interfaces:**
- Produces: `Set-Cookie` en ingreso y salida; acepta `Cookie: sgip_sesion` + `X-SGIP-Usuario`; `Bearer` como hoy.

- [ ] **Step 1: pruebas rojas** — spec §5 «MockMvc» y Revisión 2 R1, R3, R4, más Review Focus 1–3. Incluye: el ingreso
  sigue devolviendo el token en el JSON; con `sgip.sesion.cookie-segura=true` la cookie lleva `Secure`; la ruta del
  contador de prueba no alarga la sesión cuando llega por cookie.
- [ ] **Step 2: ver fallar** — `./mvnw -q test -Dtest='*Autenticacion*Test,*Sesion*Test,*Filtro*Test'`.
- [ ] **Step 3: implementar** según spec §4.1 y R1/R3/R4.
- [ ] **Step 4: verde** — el comando del paso 2, luego `./mvnw -q test -DexcludedGroups=conBase` y
  `./mvnw -q test-compile`.
- [ ] **Step 5: commit** — `feat: el ingreso emite una cookie httpOnly y el filtro la acepta con la cabecera del usuario`.

### Task 2: front — sin token en el navegador

**Files:**
- Modify: `web/src/servicios/sesion.js` (sin token; quitar la nota de límite), `web/src/servicios/api.js`
  (`pedir`, `subir`, `descargar`, `imagenAutenticada`: `X-SGIP-Usuario` en vez de `Authorization`,
  `credentials: 'same-origin'` explícito, sin la cabecera en `RUTAS_PUBLICAS`)
- Test: `web/src/servicios/api.prueba.js`, `web/src/servicios/sesion.prueba.js` si existe, y las que esperan
  `Authorization` o leen `sesion.token` (R10): buscar con `grep -rn "Authorization\|\.token" web/src`.

**Interfaces:**
- Consumes: Task 1 (`usuarioId` en la respuesta del ingreso, que ya existe).

- [ ] **Step 1: pruebas rojas** — spec §5 «Front», R4, Review Focus 4.
- [ ] **Step 2: ver fallar** — `npx vitest run src/servicios`.
- [ ] **Step 3: implementar** según spec §4.2.
- [ ] **Step 4: verde** — `npx vitest run` completo y `npx eslint src e2e`.
- [ ] **Step 5: commit** — `feat: el front deja de guardar y enviar el token de la sesión`.

### Task 3: e2e y documentación

**Files:**
- Modify: `web/e2e/soporte/fixtures.js`, `web/e2e/soporte/preparar-global.js` (R2); un spec e2e existente de
  ingreso (elegir el que ya prueba el ingreso por pantalla) para los casos nuevos
- Create: `docs/decisiones/ADR-0037-la-sesion-va-en-una-cookie-httponly.md`
- Modify: `docs/api.md`, `docs/manual-tecnico.md`, `docs/manual-de-usuario/03-vendedor.md`, `docs/decisiones/README.md`

- [ ] **Step 1: e2e** — spec §5 «E2E», R2, R6 y Review Focus 5. Se escriben sin correr; los corre el orquestador en
  la verificación completa del paquete. `npx eslint e2e`.
- [ ] **Step 2: documentación** — spec §6 y R5, R7, R8, R9, R10.
- [ ] **Step 3: commits** — `test(e2e): la sesión del navegador va en una cookie httpOnly` y
  `docs: ADR-0037, la sesión va en una cookie httpOnly`.
