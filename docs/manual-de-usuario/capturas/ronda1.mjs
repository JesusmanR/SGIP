// Ronda 1: formulario de alta con la sección de precio, diálogo de categorías, galería y devolución del administrador sin turno.
import { chromium, abrir, ir, foto } from './comun.mjs'
const nav = await chromium.launch()
const espera = (ms = 600) => new Promise((r) => setTimeout(r, ms))
async function paso(n, f) { try { await f() } catch (e) { console.log('FALLO', n, e.message.split('\n')[0]) } }
const a = await abrir(nav, 'admin'); const page = a.page
await paso('alta', async () => {
  await ir(page, '/catalogo')
  await page.getByRole('button', { name: 'Nuevo producto' }).click(); await espera(800)
  await page.getByLabel('Nombre', { exact: true }).fill('Teclado mecánico')
  await page.getByLabel('Código', { exact: true }).fill('TEC-001')
  await page.getByLabel('Costo').fill('150000')
  await page.getByLabel('% de ganancia de contado').fill('30'); await espera(300)
  await page.getByLabel('Usar otro precio a crédito').check(); await espera(300)
  await page.getByText('Precio de venta', { exact: true }).first().scrollIntoViewIfNeeded()
  await espera(300)
  await foto(page, 'catalogo-nuevo-producto', { pantalla: 'catalogo-nuevo-producto' })
})
await paso('categorias', async () => {
  await ir(page, '/catalogo')
  await page.getByRole('button', { name: 'Categorías' }).click(); await espera(800)
  await foto(page, 'categorias')
})
await paso('galeria', async () => {
  await ir(page, '/catalogo')
  await page.getByRole('button', { name: /imágenes de/ }).first().click(); await espera(800)
  await foto(page, 'catalogo-galeria')
})
await paso('devolucion', async () => {
  await ir(page, '/caja/devoluciones')
  await page.getByLabel('Consecutivo de la venta').fill('V-00000002')
  await page.getByRole('button', { name: 'Buscar venta' }).click(); await espera(1200)
  await page.getByRole('button', { name: 'Anular toda la venta' }).click(); await espera(500)
  await page.getByLabel('Motivo de la devolución').fill('El cliente se arrepintió'); await espera(400)
  await foto(page, 'devolucion-sin-turno', { pantalla: 'devolucion' })
})
await nav.close()
