# Muestra del 21 de noviembre: implementation plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** a local demo copy of SGIP, with the caja working and the new design. It starts with a double click on its own isolated database and is checked in a browser, ready by the night of 2026-11-20.

**Architecture:**
- Integration branch `demo/muestra-2026-11-21`, cut from `develop` after the new frame is merged into it. It merges `feature/caja` and `feature/caja-pantallas`.
- Windows scripts that start an isolated `mysqld`, the backend (Spring Boot, Flyway) and the web (Vite).
- Plus a guide and a «trabajo recorrido» page published as an Artifact.

**Tech Stack:** Java 25 / Spring Boot 4 / MySQL 9.7 / Flyway; React 18.3.1 / Vite; Windows `.cmd` + Git Bash.

**Spec:** `docs/superpowers/specs/2026-11-19-muestra-mvp-design.md`. Draft in `.superpowers/sdd/muestra-mvp/`; it is committed into the demo branch in Task 1.

## Global Constraints

- Never read, touch or ask for the user's database or credentials. Do not read `application.yml` or `.env`. Configure the demo through environment variables or `--spring.*` arguments.
- Demo database:
  - its own `mysqld` with `--initialize-insecure`;
  - only on 127.0.0.1;
  - a random free port between 34000 and 34999;
  - data in `C:/dev/SGIP-muestra/.muestra-datos/`, which is git-ignored.
- The demo copy is never merged into `develop`. Every integration change is logged in the ledger, so it can be done properly in the real integration.
- Anything that is not finished is hidden from the menu in the demo copy, never shown half-done.
- Colors only from `tokens.css`. New design: memory `sgip-diseno-nuevo-figma`.
- TDD and conventional commits. Never `--no-verify`, never `push --force`. `git add` with explicit paths.
- Do not commit: `docs/informe/*`, `SGIP_*.docx`, `SGIP_*.pdf`, `docs/mockups/svg/Logo-*`.

## Review Focus

1. A port already in use, or a previous run that is still alive. The starter picks another free port, or reports it in plain words; it does not crash.
2. Starting twice without stopping. The second start detects the demo is already running and only opens the browser.
3. Missing Java, Node or `mysqld` on PATH. The script says what is missing, in plain Spanish.
4. The first start (empty data folder) and later starts (data already loaded). Both work, and the data is not loaded twice.
5. Stop: no process is left listening on the demo ports.

---

### Task 1: Demo integration branch

**Files:**
- Create the worktree `C:/dev/SGIP-muestra` on branch `demo/muestra-2026-11-21`, from `develop` (with the frame merged in).
- Merge `feature/caja` (HEAD at the moment of the cut) and `feature/caja-pantallas` (at least `b7e20e5`, turno open and close).
- Modify only what the integration needs. Known contract items:
  - (c) VENDEDOR → `/caja`: already in b7e20e5, verify it;
  - (d) a ProblemDetail `type` `urn:sgip:caja:clave-en-uso` for `ClaveDeIdempotenciaEnUso`, in `ManejadorErrores`;
  - (e) contra entrega with `pagos: []`;
  - (b) the IVA of a producto nuevo: the preview uses 0. Check what task 8 charges. If it differs, hide «Producto nuevo» in the demo copy.
- Add the spec and this plan under `docs/superpowers/`.

**Interfaces:**
- Produces: a branch where `./mvnw -B test` (full, isolated DB), `npm test`, lint and build are green.
- Hidden from the menu: everything task 13 has not finished at the time of the cut.

- [ ] Step 1: Write a red test for (d): `ManejadorErroresTest` expects `type = urn:sgip:caja:clave-en-uso` and a 409.
- [ ] Step 2: Write a red web test that the menu does not show unfinished sections in the demo copy.
- [ ] Step 3: Resolve the merges and the contract items until both are green.
- [ ] Step 4: Verify:
  - `cd backend && ./mvnw -B test`, with the isolated mysqld, following `reglas-implementador.md`;
  - `cd web && npm test && npm run lint && npm run build`.
  Expected: everything green.
- [ ] Step 5: Commit, and log each integration change in the ledger.

### Task 2: Demo starter and stopper

**Files:**
- Create `muestra/arrancar-muestra.cmd`, `muestra/detener-muestra.cmd`, `muestra/lib/muestra.sh` (the logic in Git Bash) and `muestra/datos/usuarios_muestra.sql`.
- Create `muestra/verificar_muestra.sh`, the end-to-end test.
- Add `.muestra-datos/` to `.gitignore`.

**Interfaces:**
- `arrancar-muestra.cmd`:
  1. checks for Java, Node and `mysqld`;
  2. initializes `.muestra-datos/` the first time;
  3. starts `mysqld` on a free port and saves the port and PIDs in `.muestra-datos/estado`;
  4. starts the backend against `jdbc:mysql://127.0.0.1:<puerto>/sgip`, so Flyway creates the schema;
  5. loads the demo data once (the V8 store, plus `usuarios_muestra.sql`);
  6. starts Vite;
  7. opens the browser.
- `detener-muestra.cmd` stops everything recorded in `estado`.
- Demo users, with test values that are local only and recorded in `muestra/GUIA.md`:
  - an administrator of the demo company;
  - a vendedor;
  - a platform user;
  - an admin PIN.

- [ ] Step 1: Write the red test `verificar_muestra.sh`. It runs the stopper, then the starter. Then it:
  - waits for the backend to report healthy;
  - logs in as the vendedor;
  - opens the turno with base 0;
  - registers a cash sale of one product from the catalogue (expects 201);
  - stops everything and checks that no port stays listening.
  Then it runs the starter a second time and expects the data to stay the same, with no duplicates.
- [ ] Step 2: Implement the scripts until `verificar_muestra.sh` passes.
- [ ] Step 3: Commit.

### Task 3: Guide and demo script

**Files:** create `muestra/GUIA.md`.

Contents, in plain Spanish for a non-technical person:
- what needs to be installed;
- double-click to start and how to stop;
- the users and passwords;
- a 5–7 minute script:
  1. admin: panel → catálogo → precios → compras/inventario;
  2. vendedor: abrir turno → vender with the scanner/search → cliente → mixed cobro → receipt → cerrar turno;
- what to do if something fails.

- [ ] Step 1: Write it. Following it literally from a clean start must work; that check is done in Task 4.
- [ ] Step 2: Commit.

### Task 4: Browser check (orchestrator)

- [ ] Step 1: Start the demo by following the guide.
- [ ] Step 2: Use Chrome at 1440 px and 390 px to walk through the guide's whole script. Compare against the reference screens: 04, 08, 28, 29 and 30.
- [ ] Step 3: Send any failures to the Task 1 implementer, in the same branch. Repeat until the full script works with no errors in the console.

### Task 5: «Trabajo recorrido» page (orchestrator)

- [ ] Step 1: Load `artifact-design` (and `dataviz` for the progress chart).
- [ ] Step 2: Write the page with:
  - the % of requirements: 61 %, and its breakdown from `.superpowers/sdd/estado-requisitos-2026-11-19.md`;
  - modules done, in progress and planned before 2026-12-10, and those for phase 2 (DIAN and offline);
  - a timeline;
  - key decisions (ADRs);
  - quality: number of tests, reviews, CI;
  - screenshots from Task 4.
- [ ] Step 3: Publish it as a private Artifact and give the user the link.
