# Muestra (MVP) del 21 de noviembre: short design

**Status:** the user approved approach A on 2026-11-19. This document records the design so it can be approved.

## Intent

On 2026-11-21 the user shows SGIP to a professor and to potential clients. The goal is to show three things:
- that it works,
- its new design,
- the work done so far.

The app runs on the user's own computer. It goes online at the end of the project, ideally on 2026-12-10.

## Goals

1. **A demo copy** in the `demo/muestra-2026-11-21` branch and the `C:/dev/SGIP-muestra` folder. It combines:
   - `develop`, with the new frame already merged;
   - the caja backend (`feature/caja`, tasks 1–8, plus 9 if it is closed by the cut-off);
   - the caja screens (`feature/caja-pantallas`, task 12 plus the open and close turno screens of task 13).
2. **The full sale flow works:**
   - log in as a vendedor;
   - open the turno with a base;
   - search for and scan products;
   - add the client;
   - collect a mixed payment;
   - print the 80 mm receipt.
   The admin sees the catalogue, prices, purchases, inventory and the panel. All of this uses the new design.
3. **A demo starter that does not touch the user's database.** One file, `arrancar-muestra.cmd`, does the following:
   - starts its own MySQL, isolated in its own folder and port, with no credentials from the user;
   - applies the migrations;
   - loads demo data (the V8 store, plus users with known demo passwords);
   - starts the backend and the web;
   - opens the browser.
   A companion file, `detener-muestra.cmd`, shuts everything down. The demo passwords live only in the demo guide: they are local test values.
4. **A demo guide and script** (`docs/muestra/GUIA.md`). It covers how to start the app, which users to log in with, and the order of what to show, in 5–7 minutes.
5. **A «trabajo recorrido» page.** It is a page with a private link that the user can share with the professor and the clients. It covers:
   - the % of requirements done (61 %);
   - what was built, by module;
   - the timeline;
   - the key decisions (ADRs);
   - the quality numbers (tests, reviews, CI);
   - what comes before 2026-12-10.
6. **I check it myself in the browser**, at desktop and phone widths, before I hand it over.

## Non-goals

- Merging the demo copy into `develop`. The real integration of the caja follows its own plan: task 14 and the final review.
- Returns, closing the till with its cash count, quotes, reports and electronic invoicing.
- Deploying online.

## Anti-goals

- **Touching or reading the user's database or credentials.**
- **Showing a screen that fails in the middle of the demo.** Anything that is not ready gets hidden from the menu in the demo copy, never shown half-done.

## Approaches considered

- **A (chosen):** a separate demo copy with the caja working. Highest impact. The risk is that the turno screen is not ready in time; for that, there is a cut-off on the 20th at night.
- **B (fallback):** `develop` with the new frame, without the caja. Almost no risk, but it does not show selling.
- Rejected: an early real integration on `feature/caja`. The task 9 agent is writing on that branch, and the rule is one writer per branch.

## Builder's calls

- The changes needed to integrate (contract items (a)–(e) and conflicts) are made on the demo branch. Each one is logged in the ledger so it is done properly in the real integration.
- The demo starter is based on the isolated-mysqld pattern the agents already use: a random free port between 34000 and 34999, and its own data folder under `C:/dev/SGIP-muestra/.muestra-datos`, which is git-ignored.

## Deadline

- Demo copy ready and checked: 2026-11-20 at night.
- If it is not stable by then, fall back to approach B.
