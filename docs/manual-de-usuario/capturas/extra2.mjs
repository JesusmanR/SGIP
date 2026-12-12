// Vista previa de la importación y devolución por tarjeta (completa lo que extra.mjs no alcanzó).
import { chromium, abrir, ir, foto } from './comun.mjs'
import { tmpdir } from 'node:os'
import path from 'node:path'
const nav = await chromium.launch()
const espera = (ms = 600) => new Promise((r) => setTimeout(r, ms))
const a = await abrir(nav, 'admin'); const page = a.page
try {
  await ir(page, '/importar')
  await page.getByLabel('Proveedor').selectOption({ label: 'Distribuidora Andina' }); await espera(500)
  await page.locator('input[type=file]').setInputFiles(path.join(tmpdir(), 'plantilla-sgip.xlsx')); await espera(2000)
  await foto(page, 'importar-precios-vista-previa', { pantalla: 'importar-precios-vista-previa' })
} catch (e) { console.log('FALLO import', e.message.split('\n')[0]) }
try {
  await ir(page, '/caja/devoluciones')
  await page.getByLabel('Consecutivo de la venta').fill('V-00000002')
  await page.getByRole('button', { name: 'Buscar venta' }).click(); await espera(1200)
  await page.getByRole('button', { name: 'Anular toda la venta' }).click(); await espera(500)
  await page.getByLabel('Motivo de la devolución').fill('El cliente se arrepintió')
  const campos = await page.locator('main input, main select').evaluateAll(l => l.map(i => (i.labels?.[0]?.innerText || i.name) + '|' + i.type))
  console.log(campos)
  await page.getByLabel('Tarjeta', { exact: false }).first().fill('1368500')
  await page.getByLabel(/aprobación/i).fill('654321')
  await espera(500); await foto(page, 'devolucion-reparto', { pantalla: 'devolucion' })
  await page.getByRole('button', { name: 'Confirmar devolución' }).click(); await espera(1500)
  await foto(page, 'devolucion-confirmada')
  console.log((await page.locator('main').last().innerText()).slice(0, 600))
} catch (e) { console.log('FALLO dev', e.message.split('\n')[0]) }
await nav.close()
