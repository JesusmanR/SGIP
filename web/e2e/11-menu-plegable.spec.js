import AxeBuilder from '@axe-core/playwright'
import { test, expect } from './soporte/fixtures.js'
import { Api } from './soporte/api.js'
import { CUENTAS } from './soporte/cuentas.js'

/**
 * Grupo 11 · Menú lateral plegable (escritorio). En 1440 px: plegar, navegar por un enlace con su
 * nombre accesible, recargar y seguir plegado, desplegar; y axe sin fallos serios con el menú plegado.
 */
test.use({ viewport: { width: 1440, height: 900 } })

const ETIQUETAS_WCAG = ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa']

test('el menú se pliega, navega, recuerda la preferencia al recargar y se despliega', async ({ page, entrar, request }) => {
  await entrar(page, await Api.entrar(request, CUENTAS.administrador.correo, CUENTAS.administrador.clave), '/panel')
  const menu = page.locator('#menu-principal')
  const ancho = async () => (await menu.boundingBox()).width

  await expect(page.getByRole('button', { name: 'Contraer menú' })).toHaveAttribute('aria-expanded', 'true')
  expect(await ancho()).toBeGreaterThan(200)

  await page.getByRole('button', { name: 'Contraer menú' }).click()
  await expect(page.getByRole('button', { name: 'Expandir menú' })).toHaveAttribute('aria-expanded', 'false')
  await expect.poll(ancho).toBeLessThan(100)

  // Plegado, el enlace sigue teniendo su nombre accesible aunque no se vea el rótulo.
  await page.getByRole('navigation', { name: 'Principal' }).getByRole('link', { name: 'Catálogo', exact: true }).click()
  await expect(page).toHaveURL(/\/catalogo/)
  await expect(page.locator('main h1').first()).toBeVisible()

  await page.reload()
  await expect(page.getByRole('button', { name: 'Expandir menú' })).toBeVisible()
  await expect.poll(ancho).toBeLessThan(100)

  await page.getByRole('button', { name: 'Expandir menú' }).click()
  await expect(page.getByRole('button', { name: 'Contraer menú' })).toHaveAttribute('aria-expanded', 'true')
  await expect.poll(ancho).toBeGreaterThan(200)
})

test('plegado, axe no encuentra violaciones serias', async ({ page, entrar, request }) => {
  await entrar(page, await Api.entrar(request, CUENTAS.administrador.correo, CUENTAS.administrador.clave), '/panel')
  await page.getByRole('button', { name: 'Contraer menú' }).click()
  await expect.poll(async () => (await page.locator('#menu-principal').boundingBox()).width).toBeLessThan(100)
  await expect(page.locator('main h1').first()).toBeVisible()
  await page.waitForLoadState('networkidle')
  const { violations } = await new AxeBuilder({ page }).withTags(ETIQUETAS_WCAG).analyze()
  const serias = violations
    .filter((v) => v.impact === 'serious' || v.impact === 'critical')
    .map((v) => `${v.id} (${v.impact}): ${v.nodes.slice(0, 3).map((n) => n.target.join(' ')).join(' | ')}`)
  expect(serias).toEqual([])
})
