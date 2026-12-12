// Cargar una cotización en la caja, cobrarla y cerrar el turno.
import { chromium, abrir, ir, foto } from './comun.mjs'
const nav = await chromium.launch()
const { page } = await abrir(nav, 'vendedor')
const texto = async () => (await page.locator('main').last().innerText()).slice(0, 3000)
const espera = (ms = 600) => page.waitForTimeout(ms)
try {
  await ir(page, '/caja')
  await page.getByRole('button', { name: 'Nueva venta' }).click().catch(() => {})
  if (process.argv[2] !== 'cierre') {
  await page.getByRole('button', { name: 'Cargar cotización' }).click(); await espera()
  await page.getByLabel('Número de la cotización').fill('1')
  await foto(page, 'caja-cargar-cotizacion')
  await page.getByRole('button', { name: 'Cargar', exact: true }).click(); await espera(1500)
  await foto(page, 'caja-cotizacion-cargada')
  await page.getByLabel('Medio de pago').selectOption({ label: 'Transferencia' })
  await page.getByLabel('Monto').fill('1428000')
  await page.getByLabel('Referencia').fill('TR-778812')
  await page.getByRole('button', { name: 'Agregar pago' }).click(); await espera()
  await page.getByRole('button', { name: 'Cobrar', exact: true }).click(); await espera(1500)
  await page.getByRole('button', { name: 'Nueva venta' }).click(); await espera()
  }
  await page.getByText('Cerrar turno', { exact: true }).first().click(); await espera(1200)
  await foto(page, 'cierre-turno-resumen', { pantalla: 'cierre-turno' })
  await page.getByLabel('Efectivo contado').fill('1860000'); await espera()
  await foto(page, 'cierre-turno-diferencia')
  console.log((await texto()).slice(-500))
  await page.getByLabel('Efectivo contado').fill('1868500'); await espera()
  await foto(page, 'cierre-turno-cuadra')
  await page.getByRole('button', { name: 'Cerrar turno' }).click(); await espera(1500)
  await foto(page, 'cierre-turno-final')
  console.log(await texto())
} catch (e) { console.log('ERROR', e.message); await page.screenshot({ path: 'error.png' }); console.log(await texto()) }
await nav.close()
