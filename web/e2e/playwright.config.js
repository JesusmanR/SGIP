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
 * Solo Chromium viene instalado. Firefox y WebKit quedan listos pero apagados:
 * SGIP_E2E_NAVEGADORES=chromium,firefox,webkit los suma (antes hay que
 * instalarlos con `npx playwright install firefox webkit`).
 */
const URL_BASE = process.env.SGIP_E2E_URL

const ESCRITORIO = { viewport: { width: 1366, height: 768 } }
const MOVIL = {
  viewport: { width: 390, height: 844 }, deviceScaleFactor: 3, isMobile: true, hasTouch: true,
}

const pedidos = (process.env.SGIP_E2E_NAVEGADORES ?? 'chromium').split(',').map((n) => n.trim())
const navegadores = [
  { nombre: 'chromium', uso: devices['Desktop Chrome'] },
  { nombre: 'firefox', uso: devices['Desktop Firefox'] },
  { nombre: 'webkit', uso: devices['Desktop Safari'] },
].filter((n) => pedidos.includes(n.nombre))

// Firefox no admite isMobile: en él el móvil es solo el tamaño de la pantalla.
const movilPara = (nombre) => (nombre === 'firefox' ? { viewport: MOVIL.viewport, hasTouch: true } : MOVIL)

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
  },
  projects: navegadores.flatMap(({ nombre, uso }) => [
    { name: `${nombre}-escritorio`, use: { ...uso, ...ESCRITORIO } },
    { name: `${nombre}-movil`, use: { ...uso, ...movilPara(nombre) } },
  ]),
})
