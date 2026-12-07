import { expect } from '@playwright/test'

/** En pantallas angostas el menú es un cajón tras el botón «Menú»; en las anchas ya está a la vista. */
export async function abrirMenu(page) {
  const boton = page.getByRole('button', { name: 'Menú', exact: true })
  // isVisible() no espera: justo tras entrar el armazón puede no estar pintado aún y el menú quedaba cerrado.
  // Primero se espera a que haya botón (teléfono) o menú (escritorio).
  await expect(boton.or(page.getByRole('navigation', { name: 'Principal' })).first()).toBeVisible()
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

/**
 * Deja la captura de un hallazgo en la carpeta del informe (SGIP_E2E_CAPTURAS)
 * y, siempre, adjunta al resultado de la prueba.
 */
export async function capturarHallazgo(page, info, nombre) {
  const imagen = await page.screenshot()
  await info.attach(nombre, { body: imagen, contentType: 'image/png' })
  const carpeta = process.env.SGIP_E2E_CAPTURAS
  if (carpeta) {
    const { writeFile, mkdir } = await import('node:fs/promises')
    await mkdir(carpeta, { recursive: true })
    await writeFile(`${carpeta}/${nombre}-${info.project.name}.png`, imagen)
  }
}
