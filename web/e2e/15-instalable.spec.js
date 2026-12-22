import { test, expect } from './soporte/fixtures.js'
import { Api } from './soporte/api.js'
import { CUENTAS } from './soporte/cuentas.js'

/**
 * Grupo 15 · La web instalable (ADR-0040). El manifiesto y sus íconos cargan con su tipo, el service
 * worker toma el control de la pestaña, sin red recargar muestra el aviso propio de SGIP en lugar de la
 * página de error del navegador, y nada queda en la Cache Storage.
 *
 * Los demás specs corren con los service workers bloqueados (playwright.config.js); este los permite.
 */
test.use({ serviceWorkers: 'allow' })

const SIN_CONEXION = 'No se pudo conectar con SGIP.'

/**
 * Abre «/acceso», espera a que el service worker quede activo y recarga: la pestaña queda controlada por él.
 * `ready` devuelve el registro, que no se puede pasar a la prueba; se espera dentro y no se devuelve nada.
 */
async function conServiceWorker(page) {
  await page.goto('/acceso')
  await page.evaluate(async () => { await navigator.serviceWorker.ready })
  await page.reload()
  await expect.poll(() => page.evaluate(() => navigator.serviceWorker.controller !== null)).toBe(true)
}

test('el manifiesto es válido y sus íconos cargan', async ({ request }) => {
  const respuesta = await request.get('/manifest.webmanifest')
  expect(respuesta.status()).toBe(200)
  // El tipo es lo que distingue el archivo real de la página de la app que se responde a una ruta inexistente.
  expect(respuesta.headers()['content-type']).toContain('application/manifest+json')
  const manifiesto = await respuesta.json()
  expect(manifiesto).toMatchObject({ id: '/', scope: '/', start_url: '/app', display: 'standalone', short_name: 'SGIP' })
  expect(manifiesto.icons).toHaveLength(3)
  for (const icono of manifiesto.icons) {
    const imagen = await request.get(icono.src)
    expect(imagen.status(), icono.src).toBe(200)
    expect(imagen.headers()['content-type'], icono.src).toContain('image/png')
  }
})

test('el service worker toma el control', async ({ page }) => {
  await conServiceWorker(page)
  const alcance = await page.evaluate(async () => (await navigator.serviceWorker.getRegistration())?.scope)
  expect(new URL(alcance).pathname).toBe('/')
})

test('sin red, recargar muestra el aviso', async ({ page, context }) => {
  await conServiceWorker(page)
  try {
    await context.setOffline(true)
    await page.reload()
    await expect(page.getByText(SIN_CONEXION)).toBeVisible()
    await expect(page.getByText('Revisa tu internet y vuelve a intentarlo.')).toBeVisible()
  } finally {
    await context.setOffline(false)
  }
  await page.getByRole('button', { name: 'Reintentar' }).click()
  await expect(page).toHaveURL(/\/acceso$/)
  await expect(page.getByRole('heading', { name: 'Inicia sesión en tu cuenta' })).toBeVisible()
  await expect(page.getByText(SIN_CONEXION)).toHaveCount(0)
})

test('nada de /api queda guardado', async ({ page, request, entrar }) => {
  // Primero el control, sin sesión: con sesión, «/acceso» llevaría a otra parte. Sin service worker la
  // Cache Storage también estaría vacía y la prueba no demostraría nada.
  await conServiceWorker(page)
  const sesion = await Api.entrar(request, CUENTAS.administrador.correo, CUENTAS.administrador.clave)
  await entrar(page, sesion)

  const esApi = (r) => new URL(r.url()).pathname.startsWith('/api/') && r.ok()
  await Promise.all([page.waitForResponse(esApi), page.goto('/catalogo')])
  await expect(page.getByRole('button', { name: 'Nuevo producto' })).toBeVisible()
  await Promise.all([page.waitForResponse(esApi), page.goto('/inventario')])
  await expect(page.getByRole('heading', { level: 1, name: 'Inventario' })).toBeVisible()

  expect(await page.evaluate(() => navigator.serviceWorker.controller !== null), 'la pestaña sigue controlada').toBe(true)
  expect(await page.evaluate(() => caches.keys())).toEqual([])
})
