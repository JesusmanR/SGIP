// Pantallas que se capturan sin interacción: entrar, ir a la ruta, foto.
import { chromium, abrir, ir, foto } from './comun.mjs'

const nav = await chromium.launch()

// Sin sesión
{
  const { page, contexto } = await abrir(nav, null)
  await ir(page, '/acceso'); await foto(page, 'acceso', { pantalla: 'acceso' })
  await ir(page, '/recuperar-clave'); await foto(page, 'recuperar-clave-1', { pantalla: 'recuperar-clave' })
  await contexto.close()
}

// Administrador (nombre de imagen, ruta, nombre en pantallas-actuales)
const admin = [
  ['panel', '/panel', 'panel'],
  ['catalogo', '/catalogo', 'catalogo'],
  ['importar-precios', '/importar', 'importar-precios'],
  ['reglas-ganancia', '/precios', 'reglas-ganancia'],
  ['impuestos', '/impuestos', 'impuestos'],
  ['proveedores', '/proveedores', 'proveedores'],
  ['ordenes-compra', '/compras', 'ordenes-compra'],
  ['inventario', '/inventario', 'inventario'],
  ['clientes', '/clientes', 'clientes'],
  ['caja-sin-turno', '/caja', 'caja-sin-turno'],
  ['devoluciones', '/caja/devoluciones', 'devoluciones'],
  ['domicilios', '/caja/domicilios', 'domicilios'],
  ['encargos', '/caja/encargos', 'encargos'],
  ['turnos-caja', '/caja/turnos', 'turnos-caja'],
  ['medios-pago', '/caja/medios-pago', 'medios-pago'],
  ['cotizaciones', '/cotizaciones', 'cotizaciones'],
  ['informes-inventario', '/informes', 'informes'],
  ['usuarios', '/usuarios', 'usuarios'],
  ['mi-empresa', '/empresa', 'mi-empresa'],
]
{
  const { page, contexto } = await abrir(nav, 'admin')
  for (const [n, r, p] of admin) { await ir(page, r); await foto(page, n, { pantalla: p }) }
  await contexto.close()
}
{
  const { page, contexto } = await abrir(nav, 'plataforma')
  await ir(page, '/plataforma/empresas'); await foto(page, 'plataforma-empresas', { pantalla: 'plataforma-empresas' })
  await ir(page, '/plataforma/tributario'); await foto(page, 'plataforma-tributario', { pantalla: 'plataforma-tributario' })
  await contexto.close()
}
// Celular 390
{
  const { page, contexto } = await abrir(nav, null, true)
  await ir(page, '/acceso'); await foto(page, 'movil-acceso', { pantalla: 'acceso', movil: true })
  await contexto.close()
}
{
  const { page, contexto } = await abrir(nav, 'vendedor', true)
  await ir(page, '/caja'); await foto(page, 'movil-caja-sin-turno', { pantalla: 'caja-sin-turno', movil: true })
  await ir(page, '/catalogo'); await foto(page, 'movil-catalogo', { pantalla: 'catalogo', movil: true })
  await ir(page, '/cotizaciones'); await foto(page, 'movil-cotizaciones', { pantalla: 'cotizaciones', movil: true })
  await ir(page, '/clientes'); await foto(page, 'movil-clientes', { pantalla: 'clientes', movil: true })
  await contexto.close()
}
await nav.close()
