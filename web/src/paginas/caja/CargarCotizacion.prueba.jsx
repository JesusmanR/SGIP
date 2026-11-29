import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { api } from '../../servicios/api.js'
import { productoPorCodigo, registrarVenta } from '../../servicios/api/caja.js'
import { PINTURA, TORNILLO, entrar, errorApi, pesos, prepararApi } from './ayuda.js'
import Caja from './Caja.jsx'

vi.mock('../../servicios/api/caja.js')
vi.mock('../../servicios/api.js', async (original) => ({
  ...(await original()),
  api: { cotizacionPorNumero: vi.fn() },
}))

const linea = (producto, cantidad, precioUnitario, extra = {}) => ({
  productoId: producto.id, codigo: producto.codigo, nombre: producto.nombre, cantidad, precioUnitario,
  tarifaIva: 0.19, valorIva: 0, precioHoy: null, disponible: true, ...extra,
})
const cotizacion = (extra = {}) => ({
  id: 12, numero: 'COT-00000012', estado: 'VIGENTE', fechaVencimiento: '2026-12-10', clienteId: 7,
  clienteNombre: 'Ana Pérez', clienteIdentificacion: '1020304050',
  lineas: [linea(TORNILLO, 3, 8000), linea(PINTURA, 2, 15000)], ...extra,
})
const vencida = () => cotizacion({
  estado: 'VENCIDA', fechaVencimiento: '2026-11-20',
  lineas: [
    linea(TORNILLO, 3, 8000, { precioHoy: 10000 }),
    linea(PINTURA, 2, 15000, { precioHoy: null, disponible: false }),
  ],
})

beforeEach(() => {
  vi.resetAllMocks()
  prepararApi()
  entrar('ADMINISTRADOR')
})
afterEach(() => vi.restoreAllMocks())

async function abrirCaja() {
  render(<MemoryRouter><Caja /></MemoryRouter>)
  await screen.findByLabelText(/buscar producto/i)
}
async function cargar(detalle, numero = '12') {
  api.cotizacionPorNumero.mockResolvedValue(detalle)
  await userEvent.click(screen.getByRole('button', { name: /^cargar cotización$/i }))
  await userEvent.type(screen.getByLabelText(/número de la cotización/i), numero)
  await userEvent.click(screen.getByRole('button', { name: /^cargar$/i }))
}
const total = () => screen.getByTestId('total-a-cobrar')

describe('caja: cargar cotización', () => {
  it('el botón abre el diálogo con el foco en el campo y llama con el número escrito', async () => {
    await abrirCaja()
    api.cotizacionPorNumero.mockResolvedValue(cotizacion())
    await userEvent.click(screen.getByRole('button', { name: /^cargar cotización$/i }))
    expect(screen.getByRole('dialog', { name: /cargar cotización/i })).toBeInTheDocument()
    expect(screen.getByLabelText(/número de la cotización/i)).toHaveFocus()
    await userEvent.type(screen.getByLabelText(/número de la cotización/i), '12')
    await userEvent.click(screen.getByRole('button', { name: /^cargar$/i }))
    expect(api.cotizacionPorNumero).toHaveBeenCalledWith('12')
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
  })

  it('vigente: carrito con precios congelados, cliente bloqueado y aviso de vigente', async () => {
    await abrirCaja()
    await cargar(cotizacion())
    expect(await screen.findByText('Cotización COT-00000012 vigente hasta el 10 dic.')).toBeInTheDocument()
    expect(screen.getByLabelText('Cantidad de Tornillo M6')).toHaveValue('3')
    // 3 × 8000 y 2 × 15000, más 19 % de IVA: el precio de hoy (10 000) no se usa.
    expect(total()).toHaveTextContent(pesos(64260))
    expect(screen.getByText('Ana Pérez')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /consumidor final/i })).toBeDisabled()
    expect(screen.getByRole('button', { name: /identificar cliente/i })).toBeDisabled()
  })

  it('vencida: precios de hoy, aviso de vencida y la línea no disponible se omite con su aviso', async () => {
    await abrirCaja()
    await cargar(vencida())
    expect(await screen.findByText(/Esta cotización venció el 20 nov; se cobra con los precios de hoy\./)).toBeInTheDocument()
    expect(screen.getByText('Pintura blanca ya no está disponible y no se cargó.')).toBeInTheDocument()
    expect(screen.queryByLabelText('Cantidad de Pintura blanca')).not.toBeInTheDocument()
    expect(total()).toHaveTextContent(pesos(35700)) // 3 × 10 000 con IVA
  })

  it('convertida: muestra el error y el carrito no cambia', async () => {
    await abrirCaja()
    await cargar(cotizacion({ estado: 'CONVERTIDA' }))
    expect(await screen.findByText('La cotización COT-00000012 ya se convirtió en venta.')).toBeInTheDocument()
    expect(screen.getByRole('dialog')).toBeInTheDocument()
    expect(screen.queryByLabelText('Cantidad de Tornillo M6')).not.toBeInTheDocument()
  })

  it('anulada: muestra el error y no carga nada', async () => {
    await abrirCaja()
    await cargar(cotizacion({ estado: 'ANULADA' }))
    expect(await screen.findByText('La cotización COT-00000012 está anulada.')).toBeInTheDocument()
    expect(screen.queryByLabelText('Cantidad de Tornillo M6')).not.toBeInTheDocument()
  })

  it('un error del servidor se muestra tal cual', async () => {
    await abrirCaja()
    api.cotizacionPorNumero.mockRejectedValue(errorApi(404, 'No encontramos esa cotización.'))
    await userEvent.click(screen.getByRole('button', { name: /^cargar cotización$/i }))
    await userEvent.type(screen.getByLabelText(/número de la cotización/i), '99')
    await userEvent.click(screen.getByRole('button', { name: /^cargar$/i }))
    expect(await screen.findByText('No encontramos esa cotización.')).toBeInTheDocument()
  })

  it('cantidad: no sube por encima de lo cotizado, pero sí baja y se quita', async () => {
    await abrirCaja()
    await cargar(cotizacion())
    const cantidad = await screen.findByLabelText('Cantidad de Tornillo M6')
    await userEvent.clear(cantidad)
    await userEvent.type(cantidad, '9')
    expect(cantidad).toHaveValue('3')
    await userEvent.clear(cantidad)
    await userEvent.type(cantidad, '2')
    expect(cantidad).toHaveValue('2')
    await userEvent.click(screen.getByRole('button', { name: 'Quitar Pintura blanca' }))
    expect(screen.queryByLabelText('Cantidad de Pintura blanca')).not.toBeInTheDocument()
  })

  it('cobrar: la solicitud lleva la cotización con precios congelados y ningún precio', async () => {
    await abrirCaja()
    await cargar(cotizacion())
    await screen.findByLabelText('Cantidad de Tornillo M6')
    await userEvent.click(screen.getByRole('button', { name: /agregar pago/i }))
    await userEvent.click(screen.getByRole('button', { name: /^cobrar$/i }))
    await waitFor(() => expect(registrarVenta).toHaveBeenCalled())
    const cuerpo = registrarVenta.mock.calls[0][0]
    expect(cuerpo.cotizacion).toEqual({ id: 12, preciosCongelados: true })
    expect(cuerpo.clienteId).toBe(7)
    expect(JSON.stringify(cuerpo)).not.toMatch(/"precio(Unitario|Hoy)?":/)
  })

  it('cobrar una vencida manda preciosCongelados falso', async () => {
    await abrirCaja()
    await cargar(vencida())
    await screen.findByText(/venció el 20 nov/)
    await userEvent.click(screen.getByRole('button', { name: /agregar pago/i }))
    await userEvent.click(screen.getByRole('button', { name: /^cobrar$/i }))
    await waitFor(() => expect(registrarVenta).toHaveBeenCalled())
    expect(registrarVenta.mock.calls[0][0].cotizacion).toEqual({ id: 12, preciosCongelados: false })
  })

  it('un fallo de red y el reintento mandan la misma clave y el mismo bloque', async () => {
    await abrirCaja()
    await cargar(cotizacion())
    await screen.findByLabelText('Cantidad de Tornillo M6')
    await userEvent.click(screen.getByRole('button', { name: /agregar pago/i }))
    registrarVenta.mockRejectedValueOnce(new TypeError('red'))
    await userEvent.click(screen.getByRole('button', { name: /^cobrar$/i }))
    await userEvent.click(await screen.findByRole('button', { name: /reintentar el cobro/i }))
    await waitFor(() => expect(registrarVenta).toHaveBeenCalledTimes(2))
    const [a, b] = registrarVenta.mock.calls.map((c) => c[0])
    expect(b.claveIdempotencia).toBe(a.claveIdempotencia)
    expect(b.cotizacion).toEqual({ id: 12, preciosCongelados: true })
  })

  it('409 «venció mientras la cobrabas»: se muestra y «Volver a cargar» la pide otra vez como vencida', async () => {
    await abrirCaja()
    await cargar(cotizacion())
    await screen.findByLabelText('Cantidad de Tornillo M6')
    await userEvent.click(screen.getByRole('button', { name: /agregar pago/i }))
    registrarVenta.mockRejectedValueOnce(errorApi(409, 'La cotización venció mientras la cobrabas; vuelve a cargarla.'))
    await userEvent.click(screen.getByRole('button', { name: /^cobrar$/i }))
    expect(await screen.findByText('La cotización venció mientras la cobrabas; vuelve a cargarla.')).toBeInTheDocument()
    api.cotizacionPorNumero.mockClear()
    api.cotizacionPorNumero.mockResolvedValue(vencida())
    await userEvent.click(screen.getByRole('button', { name: /volver a cargar/i }))
    expect(api.cotizacionPorNumero).toHaveBeenCalledWith('COT-00000012')
    expect(await screen.findByText(/Esta cotización venció el 20 nov/)).toBeInTheDocument()
    expect(total()).toHaveTextContent(pesos(35700))
  })

  it('«Quitar cotización» desbloquea el cliente y vuelve a los precios de hoy', async () => {
    await abrirCaja()
    await cargar(cotizacion())
    await screen.findByLabelText('Cantidad de Tornillo M6')
    vi.mocked(productoPorCodigo).mockImplementation(async (c) => [TORNILLO, PINTURA].find((p) => p.codigo === c) ?? null)
    await userEvent.click(screen.getByRole('button', { name: /quitar cotización/i }))
    await waitFor(() => expect(total()).toHaveTextContent(pesos(3 * 10000 * 1.19 + 2 * 20000 * 1.19)))
    expect(screen.getByRole('button', { name: /identificar cliente/i })).toBeEnabled()
    expect(screen.queryByText(/vigente hasta/)).not.toBeInTheDocument()
    // La cantidad ya no tiene tope.
    const cantidad = screen.getByLabelText('Cantidad de Tornillo M6')
    await userEvent.clear(cantidad)
    await userEvent.type(cantidad, '9')
    expect(cantidad).toHaveValue('9')
    await userEvent.click(screen.getByRole('button', { name: /agregar pago/i }))
    await userEvent.click(screen.getByRole('button', { name: /^cobrar$/i }))
    await waitFor(() => expect(registrarVenta).toHaveBeenCalled())
    expect(registrarVenta.mock.calls[0][0].cotizacion).toBeUndefined()
  })
})
