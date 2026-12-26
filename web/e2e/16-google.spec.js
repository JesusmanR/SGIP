import { test, expect } from './soporte/fixtures.js'

/**
 * Grupo 16 · La entrada con Google (ADR-0041) sin ID de cliente, que es como corre la pila de pruebas: no aparece
 * ningún botón y la pantalla no le pide nada a Google. Con ID no se prueba aquí, porque el botón y la cuenta son de
 * Google.
 */
const CONFIGURACION = '/api/v1/auth/google'

const PANTALLAS = [
  { ruta: '/acceso', titulo: 'Inicia sesión en tu cuenta' },
  { ruta: '/registro', titulo: 'Crea tu cuenta gratis' },
]

for (const { ruta, titulo } of PANTALLAS) {
  test(`sin ID de cliente, ${ruta} no muestra el botón de Google ni habla con Google`, async ({ page }) => {
    const aGoogle = []
    page.on('request', (peticion) => {
      if (new URL(peticion.url()).hostname === 'accounts.google.com') aGoogle.push(peticion.url())
    })
    // Se espera la respuesta antes de mirar: sin ella, «no hay botón» sería cierto solo porque aún no llegó.
    const configuracion = page.waitForResponse((r) => new URL(r.url()).pathname === CONFIGURACION)
    await page.goto(ruta)
    expect(await (await configuracion).json(), 'la pila bajo prueba no debe tener ID de cliente de Google')
      .toEqual({ clienteId: null })
    await expect(page.getByRole('heading', { name: titulo })).toBeVisible()
    await page.waitForLoadState('networkidle')

    await expect(page.locator('.google-boton')).toHaveCount(0)
    await expect(page.getByRole('separator', { name: 'o', exact: true })).toHaveCount(0)
    await expect(page.locator('script[src*="accounts.google.com"]')).toHaveCount(0)
    expect(aGoogle).toEqual([])
  })
}
