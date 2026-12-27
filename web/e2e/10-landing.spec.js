import AxeBuilder from '@axe-core/playwright'
import { test, expect } from './soporte/fixtures.js'
import { sinDesbordeHorizontal } from './soporte/pantalla.js'

/**
 * Grupo 10 · La landing pública. Sin sesión, la dirección principal muestra la
 * vitrina de SGIP: su h1, el camino a «Iniciar sesión», el menú plegado del
 * celular y axe sin fallos serios en claro y en oscuro.
 */

const ETIQUETAS_WCAG = ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa']

/** Las violaciones serias o críticas, resumidas (mismo patrón que 08-accesibilidad). */
async function violaciones(page) {
  const { violations } = await new AxeBuilder({ page }).withTags(ETIQUETAS_WCAG).analyze()
  return violations
    .filter((v) => v.impact === 'serious' || v.impact === 'critical')
    .map((v) => `${v.id} (${v.impact}): ${v.nodes.slice(0, 3).map((n) => n.target.join(' ')).join(' | ')}`)
}

const TITULO = /Tu inventario en orden\./

// Sin la entrada animada de la vitrina: axe mide el contraste de lo que ya está quieto.
test.use({ reducedMotion: 'reduce' })

test('sin sesión, / muestra la landing con su h1', async ({ page }) => {
  await page.goto('/')
  await expect(page).toHaveURL(/\/$/)
  await expect(page.getByRole('heading', { level: 1, name: TITULO })).toBeVisible()
  await expect(page.getByRole('heading', { level: 1 })).toHaveCount(1)
  await sinDesbordeHorizontal(page)
})

test('«Iniciar sesión» lleva al acceso', async ({ page }) => {
  await page.goto('/')
  const menu = page.getByRole('button', { name: 'Menú', exact: true })
  if (await menu.isVisible()) await menu.click()
  await page.getByRole('link', { name: 'Iniciar sesión' }).first().click()
  await expect(page).toHaveURL(/\/acceso$/)
  await expect(page.getByRole('heading', { name: 'Inicia sesión en tu cuenta' })).toBeVisible()
})

test('el botón de tema de la landing cambia a oscuro y se recuerda', async ({ page }) => {
  await page.goto('/')
  const captura = page.getByRole('img', { name: /panel de SGIP/i })
  await page.getByRole('button', { name: 'Activar modo oscuro' }).click()
  await expect(page.locator('html')).toHaveAttribute('data-tema', 'oscuro')
  await expect(captura).toHaveAttribute('src', '/landing/panel-oscuro.png')
  await page.reload()
  await expect(page.locator('html')).toHaveAttribute('data-tema', 'oscuro')
  await expect(page.getByRole('button', { name: 'Activar modo claro' })).toBeVisible()
})

test('la marca de las pantallas de acceso lleva a la landing', async ({ page }) => {
  await page.goto('/acceso')
  await page.getByRole('link', { name: 'SGIP, ir a la página principal' }).locator('visible=true').click()
  await expect(page).toHaveURL(/\/$/)
  await expect(page.getByRole('heading', { level: 1, name: TITULO })).toBeVisible()
})

test.describe('en el celular (390 px)', () => {
  test.use({ viewport: { width: 390, height: 844 } })

  test('el botón de tema se ve sin abrir «Menú», a su izquierda, y sin desbordar', async ({ page }) => {
    await page.goto('/')
    const menu = page.getByRole('button', { name: 'Menú', exact: true })
    const tema = page.getByRole('button', { name: /^Activar modo/ })
    await expect(menu).toHaveAttribute('aria-expanded', 'false')
    await expect(tema).toBeInViewport()
    await expect(menu).toBeInViewport()
    // El Tab sigue el orden en que se ven: tema y después «Menú».
    await tema.focus()
    await page.keyboard.press('Tab')
    await expect(menu).toBeFocused()
    const [a, b] = [await tema.boundingBox(), await menu.boundingBox()]
    expect(a.x + a.width).toBeLessThanOrEqual(b.x)
    await sinDesbordeHorizontal(page)
  })

  test('el menú superior se abre con «Menú» y lleva a los planes', async ({ page }) => {
    await page.goto('/')
    const boton = page.getByRole('button', { name: 'Menú', exact: true })
    const planes = page.getByRole('navigation', { name: 'Principal' }).getByRole('link', { name: 'Planes' })
    await expect(boton).toBeVisible()
    await expect(boton).toHaveAttribute('aria-expanded', 'false')
    await expect(planes).toBeHidden()
    await boton.click()
    await expect(boton).toHaveAttribute('aria-expanded', 'true')
    await expect(planes).toBeVisible()
    await planes.click()
    await expect(boton).toHaveAttribute('aria-expanded', 'false')
    await expect(page.getByRole('heading', { level: 2, name: 'Empieza gratis. Crece a tu ritmo.' })).toBeInViewport()
    await sinDesbordeHorizontal(page)
  })
})

test.describe('al cambiar de página', () => {
  // Ventana baja: así /registro no cabe entero y heredar el desplazamiento se notaría.
  test.use({ viewport: { width: 390, height: 500 } })

  test('desde el final de la landing, crear cuenta abre /registro arriba del todo', async ({ page }) => {
    await page.goto('/')
    await expect(page.getByRole('heading', { level: 1, name: TITULO })).toBeVisible()
    await page.evaluate(() => window.scrollTo(0, document.body.scrollHeight))
    // El «Comenzar gratis» del cierre, el último de la página.
    const crear = page.getByRole('link', { name: 'Comenzar gratis' }).last()
    await crear.scrollIntoViewIfNeeded()
    expect(await page.evaluate(() => window.scrollY)).toBeGreaterThan(0)
    await crear.click()
    await expect(page).toHaveURL(/\/registro$/)
    await expect(page.getByRole('heading', { level: 1, name: 'Crea tu cuenta gratis' })).toBeVisible()
    expect(await page.evaluate(() => document.documentElement.scrollHeight > window.innerHeight)).toBe(true)
    await expect.poll(() => page.evaluate(() => window.scrollY)).toBe(0)
  })
})

test('axe sin violaciones serias en la landing (claro)', async ({ page }) => {
  await page.goto('/')
  await expect(page.getByRole('heading', { level: 1, name: TITULO })).toBeVisible()
  await page.waitForLoadState('networkidle')
  expect(await violaciones(page)).toEqual([])
})

test.describe('modo oscuro', () => {
  test.use({ colorScheme: 'dark' })

  test('axe sin violaciones serias en la landing (oscuro)', async ({ page }) => {
    await page.goto('/')
    await expect(page.getByRole('heading', { level: 1, name: TITULO })).toBeVisible()
    await page.waitForLoadState('networkidle')
    await expect(page.locator('html')).toHaveAttribute('data-tema', 'oscuro')
    expect(await violaciones(page)).toEqual([])
  })
})
