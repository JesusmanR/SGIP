// Capturas del administrador, la plataforma y el celular que necesitan un clic o dos.
import { chromium, abrir, ir, foto } from './comun.mjs'
const nav = await chromium.launch()
const espera = (ms = 600) => nav && new Promise((r) => setTimeout(r, ms))
async function paso(nombre, fn) {
  try { await fn() } catch (e) { console.log('FALLO', nombre, e.message.split('\n')[0]) }
}
const a = await abrir(nav, 'admin'); const page = a.page
await paso('informes', async () => {
  await ir(page, '/informes')
  for (const [pestana, nombre] of [['Inventario valorizado', 'informes-inventario'], ['Sin movimiento', 'informes-sin-movimiento'], ['Ventas netas', 'informes-ventas-netas'], ['Pendientes de reposición', 'informes-pendientes']]) {
    await page.getByRole('tab', { name: pestana }).click().catch(() => page.getByText(pestana, { exact: true }).first().click())
    await page.waitForLoadState('networkidle'); await espera(800)
    await foto(page, nombre, nombre === 'informes-inventario' ? { pantalla: 'informes' } : {})
  }
})
await paso('producto-nuevo', async () => {
  await ir(page, '/catalogo')
  await page.getByRole('button', { name: 'Nuevo producto' }).click().catch(() => page.getByText('Nuevo producto').first().click())
  await espera(800); await foto(page, 'catalogo-nuevo-producto', { pantalla: 'catalogo-nuevo-producto' })
})
await paso('editar-producto', async () => {
  await ir(page, '/catalogo')
  await page.getByRole('button', { name: /Editar/ }).first().click().catch(() => page.getByText('Editar').first().click())
  await espera(800); await foto(page, 'catalogo-editar-producto')
})
await paso('usuario-nuevo', async () => {
  await ir(page, '/usuarios')
  await page.getByText(/Nuevo usuario|Crear usuario/).first().click(); await espera(800)
  await foto(page, 'usuarios-nuevo', { pantalla: 'usuarios-nuevo' })
})
await paso('proveedor-nuevo', async () => {
  await ir(page, '/proveedores')
  await page.getByText(/Nuevo proveedor/).first().click(); await espera(800)
  await foto(page, 'proveedores-nuevo')
})
await paso('regla-nueva', async () => {
  await ir(page, '/precios')
  await page.getByText(/Nueva regla/).first().click(); await espera(800)
  await foto(page, 'reglas-ganancia-nueva')
})
await paso('compra-nueva', async () => {
  await ir(page, '/compras')
  await page.getByText(/Nueva orden/).first().click(); await espera(800)
  await foto(page, 'ordenes-compra-nueva')
})
await paso('cliente-editar', async () => {
  await ir(page, '/clientes')
  await page.getByText(/Editar/).first().click(); await espera(800)
  await foto(page, 'clientes-editar')
})
await paso('devolucion', async () => {
  await ir(page, '/caja/devoluciones')
  await page.getByLabel('Consecutivo de la venta').fill('V-00000002')
  await page.getByRole('button', { name: 'Buscar venta' }).click(); await espera(1200)
  await foto(page, 'devolucion-venta')
  await page.getByRole('button', { name: 'Anular toda la venta' }).click(); await espera(500)
  await page.getByLabel('Motivo de la devolución').fill('El cliente se arrepintió')
  await espera(500); await foto(page, 'devolucion-sin-turno')
  console.log((await page.locator('main').last().innerText()).slice(-900))
})
await paso('importar-plantilla', async () => {
  await ir(page, '/importar')
  console.log((await page.locator('main').last().innerText()).slice(0, 900))
})
await a.contexto.close()
const m = await abrir(nav, 'vendedor', true); const pm = m.page
await paso('movil', async () => {
  await ir(pm, '/caja')
  await pm.getByRole('button', { name: 'Menú' }).click(); await espera(500)
  await foto(pm, 'movil-menu', { pantalla: 'menu', movil: true })
})
await m.contexto.close()
const p = await abrir(nav, 'plataforma'); const pp = p.page
await paso('empresa-ficha', async () => {
  await ir(pp, '/plataforma/empresas')
  await pp.getByRole('link').filter({ hasText: /Black|muestra|Steel/i }).first().click(); await espera(1200)
  await foto(pp, 'plataforma-ficha-empresa', { pantalla: 'plataforma-ficha-empresa' })
})
await p.contexto.close()
await nav.close()
