# Marca como enlace y tema en la landing: plan de implementación

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** La «S» y el nombre SGIP llevan a la página principal en toda la app, y la landing tiene botón de modo oscuro.

**Architecture:** `MarcaSgip` gana la prop `destino` (vale `'/'` por defecto; con `#…` se pinta un `<a>`, si no un `<Link>`). La landing reutiliza `BotonTema`, y un hook `useTemaOscuro()` hace que las capturas sigan al tema en vivo.

**Tech Stack:** React 18, react-router, Vitest + Testing Library, Playwright (Chrome).

**Spec:** `docs/superpowers/specs/2026-12-24-marca-enlace-tema-design.md`

## Global Constraints

- Colores solo de `web/src/estilos/tokens.css`. Nada de hex nuevos en CSS.
- Sin dependencias nuevas. TDD: primero el test en rojo.
- Nombre accesible del enlace: exactamente `SGIP, ir a la página principal`.
- Skill `impeccable` (modo Operate) para cualquier cambio visual.
- Comandos, desde `web/`:
  - `node node_modules/vitest/vitest.mjs run`
  - `npm run lint`
  - `npm run build`
  - Nunca `npm install` ni `npm ci`: `node_modules` es un enlace.

## Review Focus

- **Menú plegado:** el enlace de la marca sigue teniendo nombre accesible y foco visible aunque el texto «SGIP» quede
  oculto.
- **Cajero con sesión:** al hacer clic en la marca va a su inicio (`/caja`), no a la landing ni a `/panel`. Esto
  depende de `IrAlInicio` y no se debe duplicar esa lógica.
- **Celular de 390 px:** el botón de tema se ve sin abrir «Menú» y no tapa ni empuja fuera de pantalla el botón
  «Menú».
- **Captura y póster:** al alternar el tema cambian a `panel-oscuro.png` o `panel-claro.png` sin recargar.
- **`PanelDeMarca` (fondo oscuro):** el foco del enlace se ve sobre `--chrome`.

---

### Task 1: Marca como enlace y botón de tema en la landing

**Files:**
- Modify: `web/src/componentes/comun/MarcaSgip.jsx`
- Modify: `web/src/estilos/comun.css` (estilo de `.marca-sgip` como enlace: color heredado, sin subrayado, foco visible, hover discreto)
- Modify: `web/src/landing/Landing.jsx`: `Marca` pasa `destino="#inicio"` y se quita el `<a className="landing-enlace-marca">` que la envolvía, o se ajusta su CSS. Se agrega `<BotonTema />` en la cabecera, y los dos `useState(temaOscuro)` pasan a `useTemaOscuro()`.
- Create: `web/src/hooks/useTemaOscuro.js`: devuelve un booleano que observa `data-tema` de `document.documentElement` con un `MutationObserver` y lo desconecta al desmontar.
- Modify: `web/src/estilos/landing.css` y, si hace falta, el import del estilo de `.boton-tema` (hoy está en `armazon.css:154`). Se puede mover a `comun.css` si la landing no debe cargar `armazon.css`.
- Test: `web/src/componentes/comun/MarcaSgip.prueba.jsx`, `web/src/landing/Landing.prueba.jsx`, `web/src/hooks/useTemaOscuro.prueba.js`, `web/e2e/10-landing.spec.js`, más una prueba del menú: la que ya cubre `MenuLateral`, o una nueva.

**Interfaces:**
- Produce: `MarcaSgip({ variante, sobreOscuro = false, destino = '/' })` y `useTemaOscuro(): boolean`.

- [ ] **Step 1: Escribir las pruebas que fallan**
  - `MarcaSgip.prueba.jsx`:
    - «por defecto es un enlace a la página principal»: renderizada dentro de un `MemoryRouter` con `variante="acceso"`, `getByRole('link', { name: 'SGIP, ir a la página principal' })` tiene `href="/"`.
    - «con destino #inicio es un ancla»: `href="#inicio"`.
    - «en el menú el enlace conserva el nombre accesible».
  - `useTemaOscuro.prueba.js`: devuelve `false` con `data-tema="claro"` y pasa a `true` cuando se cambia el atributo a `oscuro` (con `act` y espera).
  - `Landing.prueba.jsx`:
    - «la cabecera tiene el botón de tema y alterna el modo»: clic en `Activar modo oscuro` deja `data-tema="oscuro"` en `<html>`, guarda `localStorage['sgip.tema']==='oscuro'`, y la captura de la portada pasa a `/landing/panel-oscuro.png` sin volver a renderizar.
    - Actualizar la prueba de marca existente («la cabecera y el pie llevan la S…») si ahora el enlace está dentro de `MarcaSgip`.
  - Menú: con sesión, el menú lateral tiene `link` «SGIP, ir a la página principal» con `href="/"`.
  - `e2e/10-landing.spec.js`:
    - «el botón de tema de la landing cambia a oscuro y se recuerda»: clic, `html` con `data-tema="oscuro"`, recargar y sigue en oscuro.
    - En el bloque de 390 px: el botón de tema es visible sin abrir el menú.

- [ ] **Step 2:** Correr las pruebas nuevas y ver que fallan por la razón correcta.
- [ ] **Step 3:** Implementar según la interfaz y el spec. Verificar a ojo en claro y en oscuro: landing a 1440 y 390 px, menú expandido y plegado, y acceso en pantalla ancha (`PanelDeMarca`).
- [ ] **Step 4:** Suite completa de Vitest, `npm run lint` y `npm run build` en verde.
- [ ] **Step 5:** Commits `test:` → `feat:`, con `git add` y rutas explícitas.

## Decisiones tras la revisión EGM (2026-12-24)

1. **El enlace es la raíz de `MarcaSgip`.**
   - El `<a>` o `<Link>` reemplaza al `p`/`span` y lleva las clases `marca-sgip marca-sgip--<variante>`. Así el `gap`
     y los tamaños siguen aplicando sin trasladar nada.
   - Se actualizan las pruebas existentes de `MarcaSgip.prueba.jsx`: la raíz pasa a ser `A` y todos los `render` se
     envuelven en `MemoryRouter`.
   - En la variante `acceso` el enlace se muestra en bloque (`display: flex`), como el `p` de hoy.
2. **Menú lateral.**
   - `MarcaSgip` recibe `titulo` (opcional). `MenuLateral` le pasa `titulo="SGIP, ir a la página principal"` cuando
     está plegado, para que coincidan el nombre accesible y el `title`, como en los demás enlaces plegados.
   - Las pruebas de `MenuLateral.prueba.jsx` que recorren «cada enlace» (líneas ~56-61 y ~216-222) se acotan a los
     enlaces de secciones, dentro de la `nav`. Se agrega una prueba propia para el enlace de la marca.
   - El foco inicial al abrir el menú en el celular sigue en el mismo botón de hoy. Si la trampa de foco enfoca «el
     primer elemento», se ajusta para que siga enfocando ese botón.
   - La marca entra al ciclo de Tab. Se actualizan las pruebas de la trampa (~241-269) para reflejarlo.
3. **`.boton-tema` se queda en `armazon.css`.** `Landing.jsx` importa `../estilos/armazon.css` de forma explícita, para
   no depender de que `App` lo cargue antes. No se toca `barra.prueba.js`.
4. **Foco sobre fondo oscuro.** Con `sobreOscuro`, el anillo de foco del enlace usa `var(--sobre-chrome)`, igual que
   `landing.css:261`. Una prueba de CSS lo fija.
5. **Lugar del botón de tema en la landing.**
   - Va fuera de `#landing-menu`, porque ese menú se oculta hasta 60rem.
   - En escritorio queda a la derecha de «Comenzar gratis».
   - En celular queda junto a «Menú», a su izquierda, y se ve sin abrir el menú.
   - Se verifica a 390 px y a 1440 px.
6. **Prueba de marca de la landing.** Se busca dentro de `banner` (cabecera) y `contentinfo` (pie) con `within`, para
   evitar la coincidencia doble del nombre nuevo.
7. **Decisión posterior del orquestador (2026-12-26): la marca del menú lleva al inicio del rol.**
   - En el menú con sesión, la marca lleva a `inicioSegunRol(leerSesion())` y no a `/`.
   - Motivo: el cajero que la toca estando en `/caja` navega a la misma ruta, react-router no vuelve a montar la Caja
     y la venta en curso se conserva.
   - Si el cajón del celular está abierto, se cierra.
   - Fuera de la app sigue llevando a `/`, y en la landing a `#inicio`.
