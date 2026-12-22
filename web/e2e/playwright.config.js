import { defineConfig, devices } from '@playwright/test'

/**
 * Recorrido de punta a punta de SGIP contra una pila YA ARRANCADA (la muestra
 * local: muestra/arrancar-muestra.cmd). Esta configuración no arranca ningún
 * servidor y no tiene dirección por omisión: sin SGIP_E2E_URL no corre, para
 * que nunca escriba datos en una web que no sea la que se quiso probar (el
 * puerto 5173 lo toma quien llegue primero).
 *
 *   SGIP_E2E_URL=http://127.0.0.1:5173 npm run e2e
 *
 * NUNCA debe apuntar a C:/dev/SGIP-muestra (la muestra de la presentación) ni a una base con datos
 * reales: cada corrida deja usuarios, empresas y ventas que no se pueden borrar. preparar-global.js
 * se niega a correr si la dirección no es la web de la muestra de ESTE worktree (el puerto de
 * .muestra-datos/estado en la raíz del repositorio), salvo SGIP_E2E_CONFIRMO=si.
 *
 * Solo Chromium (Chrome): es el navegador en que se usa SGIP, por decisión del usuario.
 */
const URL_BASE = process.env.SGIP_E2E_URL

const ESCRITORIO = { viewport: { width: 1366, height: 768 } }
const MOVIL = {
  viewport: { width: 390, height: 844 }, deviceScaleFactor: 3, isMobile: true, hasTouch: true,
}


export default defineConfig({
  testDir: '.',
  testMatch: '**/*.spec.js',
  globalSetup: './soporte/preparar-global.js',
  outputDir: '../test-results',
  // Cada prueba crea sus propios datos con un prefijo de la corrida, así que el orden no importa.
  fullyParallel: true,
  // La pila corre en el mismo equipo (MySQL, Java y Vite): más de dos a la vez la ahogan.
  workers: Number(process.env.SGIP_E2E_WORKERS ?? 2),
  retries: 0,
  timeout: 90_000,
  expect: { timeout: 10_000 },
  reporter: [['list'], ['html', { outputFolder: '../playwright-report', open: 'never' }]],
  use: {
    baseURL: URL_BASE,
    locale: 'es-CO',
    timezoneId: 'America/Bogota',
    actionTimeout: 15_000,
    navigationTimeout: 30_000,
    trace: 'retain-on-failure',
    screenshot: 'only-on-failure',
    // Sin el service worker de SGIP (web instalable, ADR-0040): las navegaciones pasarían por él y los
    // specs que interceptan con page.route podrían cambiar de resultado. Solo 15-instalable lo permite.
    serviceWorkers: 'block',
  },
  projects: [
    { name: 'chromium-escritorio', use: { ...devices['Desktop Chrome'], ...ESCRITORIO } },
    { name: 'chromium-movil', use: { ...devices['Desktop Chrome'], ...MOVIL } },
  ],
})
