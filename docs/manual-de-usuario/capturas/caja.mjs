// Flujo del vendedor en la caja: turno, venta con cliente y cobro mixto, recibo y cierre.
import { chromium, abrir, ir, foto, PIN } from './comun.mjs'
const nav = await chromium.launch()
const { page } = await abrir(nav, 'vendedor')
const texto = async () => (await page.locator('main').last().innerText()).slice(0, 2500)
const espera = (ms = 600) => page.waitForTimeout(ms)
try {
  await ir(page, '/caja')
  if (await page.getByLabel('Base de efectivo').count()) {
    await page.getByLabel('Base de efectivo').fill('0')
    await foto(page, 'caja-abrir-turno', { pantalla: 'caja-abrir-turno' })
    await page.getByRole('button', { name: 'Abrir turno' }).click()
    await page.waitForLoadState('networkidle'); await espera()
  }
  await foto(page, 'caja-vacia', { pantalla: 'caja' })
  await page.getByLabel('Buscar producto o escanear código').fill('celular')
  await page.getByRole('button', { name: 'Buscar', exact: true }).click(); await espera(800)
  await foto(page, 'caja-busqueda')
  await page.getByRole('button', { name: /^Agregar .*Celular económico/ }).click(); await espera(800)
  // Cliente nuevo
  await page.getByRole('button', { name: 'Identificar cliente' }).click(); await espera()
  await page.getByLabel('Identificación').fill('1098765432')
  await foto(page, 'caja-identificar-cliente')
  await page.getByRole('button', { name: 'Buscar cliente' }).click(); await espera(800)
  if (await page.getByLabel('Nombre completo').count()) {
    await page.getByLabel('Nombre completo').fill('Marta Rojas Prada')
    await page.getByLabel('Correo electrónico').fill('marta.rojas@correo.com')
    await page.getByLabel('El cliente autoriza el tratamiento de sus datos').check()
    await foto(page, 'caja-cliente-nuevo')
    await page.getByRole('button', { name: 'Guardar cliente' }).click(); await espera(800)
  } else {
    await page.getByRole('button', { name: 'Usar este cliente' }).click(); await espera(800)
  }
  await foto(page, 'caja-carrito', { pantalla: 'caja-venta' })
  // Cobro mixto
  await page.getByLabel('Medio de pago').selectOption({ label: 'Efectivo' })
  await page.getByLabel('Monto').fill('500000')
  await page.getByLabel('Recibido').fill('500000')
  await page.getByRole('button', { name: 'Agregar pago' }).click(); await espera()
  await page.getByLabel('Medio de pago').selectOption({ label: 'Tarjeta' })
  await page.getByLabel('Monto').fill('580000')
  await page.getByLabel('N.º de aprobación').fill('123456')
  await page.getByRole('button', { name: 'Agregar pago' }).click(); await espera()
  await page.locator('.caja-resumen, aside, main').last().scrollIntoViewIfNeeded()
  await foto(page, 'caja-cobro-mixto')
  await page.getByRole('button', { name: 'Cobrar', exact: true }).click(); await espera(1500)
  await foto(page, 'caja-recibo', { pantalla: 'caja-recibo' })
  console.log(await texto())
} catch (e) { console.log('ERROR', e.message); await page.screenshot({ path: 'error.png' }); console.log(await texto()) }
await nav.close()
