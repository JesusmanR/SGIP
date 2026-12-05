import { expect } from '@playwright/test'
import { PIN_ADMINISTRADOR } from './cuentas.js'

/** El administrador de la muestra, el que autoriza con su PIN en el diálogo de la caja. */
export const AUTORIZA = 'Administrador de la muestra'

/** Precio de contado sin IVA que el backend calcula con la regla del producto (costo + %), redondeado al peso. */
export const precioDe = (costo, porcentaje = 20) => Math.round(costo * (1 + porcentaje / 100))

export async function abrirTurno(page, base = 100000) {
  await page.goto('/caja')
  await page.getByLabel('Base de efectivo').fill(String(base))
  await page.getByRole('button', { name: 'Abrir turno' }).click()
  await expect(page.getByRole('link', { name: 'Cerrar turno' })).toBeVisible()
}

/** Como un lector de código: escribe el código y Enter; espera la fila del carrito. */
export async function escanear(page, producto) {
  const buscador = page.getByLabel('Buscar producto o escanear código')
  await buscador.fill(producto.codigo)
  await buscador.press('Enter')
  await expect(filaDe(page, producto)).toBeVisible()
}

export function filaDe(page, producto) {
  return page.getByRole('table', { name: 'Productos de la venta' }).getByRole('row').filter({ hasText: producto.nombre })
}

export function totalACobrar(page) {
  return page.getByRole('region', { name: 'Resumen de la venta' }).getByText('Total a cobrar').locator('xpath=following-sibling::p[1]')
}

export async function agregarPago(page, { medio = 'Efectivo', monto, recibido, referencia } = {}) {
  await page.getByLabel('Medio de pago').selectOption(medio)
  if (monto !== undefined) await page.getByRole('textbox', { name: 'Monto' }).fill(String(monto))
  // Transferencia pide «Referencia»; tarjeta, «N.º de aprobación».
  if (referencia !== undefined) await page.getByRole('textbox', { name: /^(Referencia|N\.º de aprobación)$/ }).fill(referencia)
  if (recibido !== undefined) await page.getByRole('textbox', { name: 'Recibido' }).fill(String(recibido))
  await page.getByRole('button', { name: 'Agregar pago' }).click()
}

/**
 * Si la caja pide la autorización del administrador, la da con el PIN de la muestra.
 * Primero espera lo que llegue antes: el diálogo del PIN o `exito` (lo que se ve cuando no hacía
 * falta autorizar). Sin esa espera, mirar el diálogo justo después del clic es una carrera.
 */
export async function autorizarSiLaPide(page, exito, textoBoton = /Autorizar/) {
  const dialogo = page.getByRole('dialog')
  await dialogo.or(exito).first().waitFor()
  if (await dialogo.isVisible()) {
    await dialogo.getByLabel('Administrador').selectOption({ label: AUTORIZA })
    await dialogo.getByLabel('PIN').fill(PIN_ADMINISTRADOR)
    await dialogo.getByRole('button', { name: textoBoton }).click()
  }
}

/** Un cliente propio de la prueba, creado por el backend (la pantalla de clientes tiene su propia prueba). */
export async function crearCliente(api, prefijo) {
  const identificacion = String(1000000000 + Math.floor(Math.random() * 899999999))
  const cliente = await api.post('/caja/clientes', {
    nombre: `Cliente ${prefijo}`, tipoDocumento: 'CC', identificacion, correo: `${prefijo.toLowerCase()}@cliente.e2e.co`,
    telefono: '3109876543', direccion: 'Calle 1 # 2-3', ciudad: 'Bogotá', autorizacionDatos: true,
  })
  return { ...cliente, identificacion }
}

export async function identificarCliente(page, cliente) {
  await page.getByRole('button', { name: 'Identificar cliente' }).click()
  await page.getByLabel('Tipo de documento').selectOption('CC')
  await page.getByLabel('Identificación').fill(cliente.identificacion)
  await page.getByRole('button', { name: 'Buscar cliente' }).click()
  await page.getByRole('button', { name: 'Usar este cliente' }).click()
}

/** El consecutivo que muestra el recibo en pantalla. */
export async function consecutivoDelRecibo(page) {
  const texto = await page.getByRole('article', { name: 'Recibo de venta' }).getByText(/^Venta /).first().innerText()
  return texto.replace(/^Venta\s+/, '').trim()
}

/** Pulsa «Cobrar», autoriza si hace falta y espera el recibo. Devuelve el consecutivo de la venta. */
export async function cobrar(page) {
  await page.getByRole('button', { name: 'Cobrar', exact: true }).click()
  const registrada = page.getByRole('heading', { name: 'Venta registrada' })
  await autorizarSiLaPide(page, registrada)
  await expect(registrada).toBeVisible()
  return consecutivoDelRecibo(page)
}
