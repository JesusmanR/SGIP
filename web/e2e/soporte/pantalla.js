import { expect } from '@playwright/test'

/** En pantallas angostas el menú es un cajón tras el botón «Menú»; en las anchas ya está a la vista. */
export async function abrirMenu(page) {
  const boton = page.getByRole('button', { name: 'Menú', exact: true })
  if (await boton.isVisible()) {
    await boton.click()
    await expect(page.getByRole('navigation', { name: 'Principal' })).toBeVisible()
  }
}

/** Un aviso de error de la pantalla (Aviso tipo «peligro»: role=alert). */
export function avisoDeError(page) {
  return page.locator('.aviso-estado--peligro')
}

/** El elemento queda entero dentro de la ventana a lo ancho: nada cortado por la derecha ni por la izquierda. */
export async function cabeAlAncho(page, locator) {
  const caja = await locator.boundingBox()
  const ancho = page.viewportSize().width
  expect(caja, 'el elemento debe estar pintado').not.toBeNull()
  expect(caja.x).toBeGreaterThanOrEqual(-1)
  expect(caja.x + caja.width).toBeLessThanOrEqual(ancho + 1)
}

/** La página no se desborda a lo ancho (nada de barra horizontal). */
export async function sinDesbordeHorizontal(page) {
  const { desborde, ancho } = await page.evaluate(() => ({
    desborde: document.documentElement.scrollWidth,
    ancho: document.documentElement.clientWidth,
  }))
  expect(desborde, 'el documento no debe ser más ancho que la ventana').toBeLessThanOrEqual(ancho + 1)
}
