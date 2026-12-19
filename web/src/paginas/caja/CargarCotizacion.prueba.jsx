import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { api } from '../../servicios/api.js'
import { productoPorCodigo, registrarVenta } from '../../servicios/api/caja.js'
import { hoyISO, sumarDias } from '../../servicios/fechas.js'
import { PINTURA, TORNILLO, enLaTabla, entrar, errorApi, pesos, prepararApi } from './ayuda.js'
import Caja from './Caja.jsx'

vi.mock('../../servicios/api/caja.js')
vi.mock('../../servicios/api.js', async (original) => ({
  ...(await original()),
  api: { cotizacionPorNumero: vi.fn() },
}))

// Lo de hoy de cada línea lo trae el detalle (existencia, precio sin IVA, tarifa y tratamiento): sin una petición por línea.
const linea = (producto, cantidad, precioUnitario, extra = {}) => ({
  productoId: producto.id, codigo: producto.codigo, nombre: producto.nombre, cantidad, precioUnitario,
  tarifaIva: 0.19, tratamientoIva: 'GRAVADO', valorIva: 0, precioHoy: null, disponible: true,
  existenciaHoy: producto.existencia, precioContadoHoy: producto.precio, tarifaIvaHoy: producto.tarifaIva,
  tratamientoIvaHoy: 'GRAVADO', ...extra,
})
const cotizacion = (extra = {}) => ({
  id: 12, numero: 'COT-00000012', estado: 'VIGENTE', fechaVencimiento: '2026-12-10', clienteId: 7,
  clienteNombre: 'Ana Pérez', clienteIdentificacion: '1020304050',
  lineas: [linea(TORNILLO, 3, 8000), linea(PINTURA, 2, 15000)], ...extra,
})
// El ticket del resumen repite «Quitar <producto>»: se usa el de la tabla, cuando aparece.
const botonQuitarDeLaTabla = async (nombre) => within(await screen.findByRole('table', { name: 'Productos de la venta' }))
  .findByRole('button', { name: `Quitar ${nombre}` })
const vencida = () => cotizacion({
  estado: 'VENCIDA', fechaVencimiento: '2026-11-20',
  lineas: [
    linea(TORNILLO, 3, 8000, { precioHoy: 10000 }),
    linea(PINTURA, 2, 15000, { precioHoy: null, disponible: false, existenciaHoy: null, precioContadoHoy: null }),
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
const buscador = () => screen.getByLabelText(/buscar producto/i)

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
    await userEvent.click(enLaTabla().getByRole('button', { name: 'Quitar Pintura blanca' }))
    expect(screen.queryByLabelText('Cantidad de Pintura blanca')).not.toBeInTheDocument()
  })

  it('el ticket del resumen muestra las líneas cotizadas y quitar desde él funciona igual que en la tabla', async () => {
    await abrirCaja()
    await cargar(cotizacion())
    await screen.findByLabelText('Cantidad de Pintura blanca')
    const ticket = within(screen.getByRole('region', { name: /^Lo que lleva/ }))
    expect(ticket.getByRole('heading', { name: 'Lo que lleva (2)' })).toBeInTheDocument()
    expect(ticket.getAllByRole('listitem')[0]).toHaveTextContent(`3 × ${pesos(8000)}`)
    await userEvent.click(ticket.getByRole('button', { name: 'Quitar Pintura blanca' }))
    expect(screen.queryByLabelText('Cantidad de Pintura blanca')).not.toBeInTheDocument()
    expect(ticket.getByRole('heading', { name: 'Lo que lleva (1)' })).toBeInTheDocument()
    expect(screen.getByTestId('total-a-cobrar')).toHaveTextContent(pesos(3 * 8000 * 1.19))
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

  it('cobrar con un clic una cotización cargada: sin «Agregar pago», con su cotización y un pago por el total', async () => {
    await abrirCaja()
    await cargar(cotizacion())
    await screen.findByLabelText('Cantidad de Tornillo M6')
    await userEvent.click(screen.getByRole('button', { name: /^cobrar$/i }))
    await waitFor(() => expect(registrarVenta).toHaveBeenCalledTimes(1))
    const cuerpo = registrarVenta.mock.calls[0][0]
    expect(cuerpo.cotizacion).toEqual({ id: 12, preciosCongelados: true })
    expect(cuerpo.pagos).toHaveLength(1)
    expect(cuerpo.pagos[0]).toEqual(expect.objectContaining({ medioId: 1 }))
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
    productoPorCodigo.mockClear()
    await userEvent.click(screen.getByRole('button', { name: /quitar cotización/i }))
    await waitFor(() => expect(total()).toHaveTextContent(pesos(3 * 10000 * 1.19 + 2 * 20000 * 1.19)))
    expect(screen.getByRole('button', { name: /identificar cliente/i })).toBeEnabled()
    expect(screen.queryByText(/vigente hasta/)).not.toBeInTheDocument()
    expect(productoPorCodigo).not.toHaveBeenCalled() // una sola relectura del detalle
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

async function autorizar() {
  const dialogo = await screen.findByRole('dialog', { name: /autorización del administrador/i })
  await screen.findByRole('option', { name: 'Laura Pérez' })
  await userEvent.selectOptions(within(dialogo).getByLabelText(/^administrador$/i), 'Laura Pérez')
  await userEvent.type(within(dialogo).getByLabelText(/^pin$/i), '1234')
  await userEvent.click(within(dialogo).getByRole('button', { name: /autorizar y cobrar/i }))
}

describe('caja: cargar cotización, ronda 1', () => {
  it('la existencia es la real de hoy: falta, encargo con PIN y el bloque cotizacion viajan juntos', async () => {
    entrar('VENDEDOR')
    await abrirCaja()
    await cargar(cotizacion({ lineas: [linea(PINTURA, 5, 15000)] })) // hoy hay 3
    expect(await screen.findByText(/Hay 3 en existencia; faltan 2\./)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /^cobrar$/i })).toBeDisabled()
    await userEvent.click(screen.getByRole('button', { name: /vender como encargo/i }))
    fireEvent.change(screen.getByLabelText(/entrega estimada de pintura blanca/i), { target: { value: sumarDias(hoyISO(), 3) } })
    await userEvent.type(screen.getByLabelText(/motivo del encargo/i), 'Llega el lunes')
    await userEvent.click(screen.getByRole('button', { name: /agregar pago/i }))
    await userEvent.click(screen.getByRole('button', { name: /^cobrar$/i }))
    await autorizar()
    await waitFor(() => expect(registrarVenta).toHaveBeenCalledTimes(1))
    const s = registrarVenta.mock.calls[0][0]
    expect(s.autorizacion).toEqual({ administradorId: 3, pin: '1234' })
    expect(s.cotizacion).toEqual({ id: 12, preciosCongelados: true })
    expect(s.lineas[0]).toMatchObject({ productoId: 31, cantidad: 5 })
    expect(s.lineas[0].entregaEstimada).toBeTruthy()
    expect(s.motivoEncargo).toBe('Llega el lunes')
  })

  it('un descuento en una cotización pide el PIN y viaja con el bloque cotizacion', async () => {
    entrar('VENDEDOR')
    await abrirCaja()
    await cargar(cotizacion())
    await userEvent.type(await screen.findByLabelText('Descuento de Tornillo M6'), '10')
    await userEvent.click(screen.getByRole('button', { name: /agregar pago/i }))
    await userEvent.click(screen.getByRole('button', { name: /^cobrar$/i }))
    await autorizar()
    await waitFor(() => expect(registrarVenta).toHaveBeenCalledTimes(1))
    const s = registrarVenta.mock.calls[0][0]
    expect(s.lineas.find((l) => l.productoId === 30).descuento).toEqual({ tipo: 'PORCENTAJE', valor: 10 })
    expect(s.autorizacion).toEqual({ administradorId: 3, pin: '1234' })
    expect(s.cotizacion).toEqual({ id: 12, preciosCongelados: true })
  })

  it('un producto que hoy ya no está activo no se carga, con su aviso', async () => {
    await abrirCaja()
    await cargar(cotizacion({ lineas: [linea(TORNILLO, 3, 8000), linea(PINTURA, 2, 15000, { disponible: false, existenciaHoy: null, precioContadoHoy: null })] }))
    expect(await screen.findByText('Pintura blanca ya no está disponible y no se cargó.')).toBeInTheDocument()
    expect(screen.getByLabelText('Cantidad de Tornillo M6')).toBeInTheDocument()
    expect(screen.queryByLabelText('Cantidad de Pintura blanca')).not.toBeInTheDocument()
  })

  it('vencida: el precio y la tarifa de IVA son los de hoy', async () => {
    await abrirCaja()
    await cargar(cotizacion({
      estado: 'VENCIDA', fechaVencimiento: '2026-11-20',
      lineas: [linea(TORNILLO, 3, 8000, { precioHoy: 10000, tarifaIvaHoy: 0.05 })],
    }))
    await screen.findByText(/venció el 20 nov/)
    expect(total()).toHaveTextContent(pesos(31500)) // 3 × 10 000 + 5 %
  })

  it('consumidor final: sin cliente identificado, bloqueado y sin marca en «Identificar cliente»', async () => {
    await abrirCaja()
    await cargar(cotizacion({ clienteId: 1, clienteNombre: 'Consumidor final', clienteIdentificacion: '222222222222', consumidorFinal: true }))
    await screen.findByLabelText('Cantidad de Tornillo M6')
    expect(screen.getByRole('button', { name: /identificar cliente/i })).toHaveAttribute('aria-pressed', 'false')
    expect(screen.getByRole('button', { name: /^consumidor final$/i })).toHaveAttribute('aria-pressed', 'true')
    expect(screen.getByRole('button', { name: /identificar cliente/i })).toBeDisabled()
    await userEvent.click(screen.getByLabelText('Domicilio'))
    expect(screen.getByText('Sin factura: se entrega a nombre de quien recibe.')).toBeInTheDocument()
    await userEvent.click(screen.getByLabelText('Domicilio'))
    await userEvent.click(screen.getByRole('button', { name: /agregar pago/i }))
    await userEvent.click(screen.getByRole('button', { name: /^cobrar$/i }))
    await waitFor(() => expect(registrarVenta).toHaveBeenCalled())
    expect(registrarVenta.mock.calls[0][0].clienteId).toBeUndefined()
  })

  it('un producto de la cotización agregado por el buscador entra con el precio congelado y el tope', async () => {
    await abrirCaja()
    await cargar(cotizacion())
    await userEvent.click(await botonQuitarDeLaTabla('Tornillo M6'))
    await userEvent.type(buscador(), `${TORNILLO.codigoBarras}{Enter}`)
    await screen.findByLabelText('Cantidad de Tornillo M6')
    expect(screen.getByText(/cotizadas: 3/i)).toBeInTheDocument()
    expect(total()).toHaveTextContent(pesos(8000 * 1.19 + 30000 * 1.19)) // 8 000 congelado, no 10 000
    for (let i = 0; i < 4; i += 1) await userEvent.type(buscador(), `${TORNILLO.codigoBarras}{Enter}`)
    await waitFor(() => expect(screen.getByLabelText('Cantidad de Tornillo M6')).toHaveValue('3'))
  })

  it('quitar la cotización con un producto que hoy ya no se puede cobrar lo quita con aviso', async () => {
    await abrirCaja()
    await cargar(cotizacion())
    await screen.findByLabelText('Cantidad de Tornillo M6')
    api.cotizacionPorNumero.mockResolvedValue(cotizacion({
      lineas: [linea(TORNILLO, 3, 8000), linea(PINTURA, 2, 15000, { existenciaHoy: null, precioContadoHoy: null })],
    }))
    await userEvent.click(screen.getByRole('button', { name: /quitar cotización/i }))
    expect(await screen.findByText(/Pintura blanca ya no está disponible y se quitó/)).toBeInTheDocument()
    expect(screen.queryByLabelText('Cantidad de Pintura blanca')).not.toBeInTheDocument()
    expect(screen.queryByText(/vigente hasta/)).not.toBeInTheDocument()
  })

  it('quitar la cotización sin red no toca el carrito ni la cotización', async () => {
    await abrirCaja()
    await cargar(cotizacion())
    await screen.findByLabelText('Cantidad de Tornillo M6')
    api.cotizacionPorNumero.mockRejectedValue(new TypeError('red'))
    await userEvent.click(screen.getByRole('button', { name: /quitar cotización/i }))
    expect(await screen.findByText(/no se pudieron consultar los precios de hoy/i)).toBeInTheDocument()
    expect(screen.getByText('Cotización COT-00000012 vigente hasta el 10 dic.')).toBeInTheDocument()
    expect(total()).toHaveTextContent(pesos(64260))
  })

  it('quitar la cotización conserva el descuento de cada línea', async () => {
    await abrirCaja()
    await cargar(cotizacion())
    await userEvent.type(await screen.findByLabelText('Descuento de Tornillo M6'), '10')
    await userEvent.click(screen.getByRole('button', { name: /quitar cotización/i }))
    await waitFor(() => expect(screen.queryByText(/vigente hasta/)).not.toBeInTheDocument())
    expect(screen.getByLabelText('Descuento de Tornillo M6')).toHaveValue('10')
  })
})

describe('caja: cargar cotización, ronda 2', () => {
  const pendiente = () => {
    let resolver
    const promesa = new Promise((r) => { resolver = r })
    return { promesa, resolver }
  }
  async function pedirSinResolver(numero) {
    await userEvent.click(screen.getByRole('button', { name: /^cargar cotización$/i }))
    await userEvent.type(screen.getByLabelText(/número de la cotización/i), numero)
    await userEvent.click(screen.getByRole('button', { name: /^cargar$/i }))
  }

  it('cerrar el diálogo con la consulta pendiente: al llegar la respuesta el carrito sigue intacto', async () => {
    await abrirCaja()
    const { promesa, resolver } = pendiente()
    api.cotizacionPorNumero.mockReturnValue(promesa)
    await pedirSinResolver('12')
    await userEvent.click(screen.getByRole('button', { name: /^cancelar$/i }))
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    resolver(cotizacion())
    await new Promise((r) => { setTimeout(r, 30) })
    expect(screen.queryByLabelText('Cantidad de Tornillo M6')).not.toBeInTheDocument()
    expect(screen.queryByText(/vigente hasta/)).not.toBeInTheDocument()
  })

  it('dos cargas seguidas: solo cuenta la última abierta', async () => {
    await abrirCaja()
    const primera = pendiente()
    api.cotizacionPorNumero.mockReturnValueOnce(primera.promesa)
    await pedirSinResolver('12')
    await userEvent.click(screen.getByRole('button', { name: /^cancelar$/i }))
    api.cotizacionPorNumero.mockResolvedValueOnce(cotizacion({ id: 13, numero: 'COT-00000013', lineas: [linea(PINTURA, 1, 15000)] }))
    await pedirSinResolver('13')
    expect(await screen.findByText('Cotización COT-00000013 vigente hasta el 10 dic.')).toBeInTheDocument()
    primera.resolver(cotizacion())
    await new Promise((r) => { setTimeout(r, 30) })
    expect(screen.getByText('Cotización COT-00000013 vigente hasta el 10 dic.')).toBeInTheDocument()
    expect(screen.queryByLabelText('Cantidad de Tornillo M6')).not.toBeInTheDocument()
    expect(screen.getByLabelText('Cantidad de Pintura blanca')).toBeInTheDocument()
  })

  it('vigente: un producto que hoy no tiene precio se carga con el congelado', async () => {
    await abrirCaja()
    await cargar(cotizacion({ lineas: [linea(TORNILLO, 3, 8000, { precioContadoHoy: null })] }))
    await screen.findByLabelText('Cantidad de Tornillo M6')
    expect(total()).toHaveTextContent(pesos(3 * 8000 * 1.19))
  })

  it('un error del servidor al pedir la cotización se muestra distinto a un fallo de red', async () => {
    await abrirCaja()
    api.cotizacionPorNumero.mockRejectedValue(errorApi(500, 'Fallo del servidor.'))
    await userEvent.click(screen.getByRole('button', { name: /^cargar cotización$/i }))
    await userEvent.type(screen.getByLabelText(/número de la cotización/i), '12')
    await userEvent.click(screen.getByRole('button', { name: /^cargar$/i }))
    expect(await screen.findByText('Fallo del servidor.')).toBeInTheDocument()
    expect(screen.queryByText(/revisa la conexión/i)).not.toBeInTheDocument()
  })

  it('un fallo de red al pedir la cotización dice que se revise la conexión', async () => {
    await abrirCaja()
    api.cotizacionPorNumero.mockRejectedValue(new TypeError('Failed to fetch'))
    await userEvent.click(screen.getByRole('button', { name: /^cargar cotización$/i }))
    await userEvent.type(screen.getByLabelText(/número de la cotización/i), '12')
    await userEvent.click(screen.getByRole('button', { name: /^cargar$/i }))
    expect(await screen.findByText(/revisa la conexión/i)).toBeInTheDocument()
  })

  it('cargar no pide los productos uno a uno: todo sale del detalle', async () => {
    await abrirCaja()
    const lineas = Array.from({ length: 14 }, (_, i) => ({
      ...linea(TORNILLO, 1, 1000), productoId: 100 + i, codigo: `P-${i}`, nombre: `Producto ${i}`,
    }))
    productoPorCodigo.mockClear()
    await cargar(cotizacion({ lineas }))
    await screen.findByLabelText('Cantidad de Producto 13')
    expect(productoPorCodigo).not.toHaveBeenCalled()
  })

  it('con una cotización vigente, re-escanear un producto cotizado sin precio hoy entra con el congelado', async () => {
    await abrirCaja()
    await cargar(cotizacion())
    await userEvent.click(await botonQuitarDeLaTabla('Tornillo M6'))
    vi.mocked(productoPorCodigo).mockImplementation(async (c) => (
      c === TORNILLO.codigoBarras
        ? { ...TORNILLO, precio: null, vendible: false, motivoNoVendible: 'Este producto no tiene precio de venta.' }
        : null))
    await userEvent.type(buscador(), `${TORNILLO.codigoBarras}{Enter}`)
    await screen.findByLabelText('Cantidad de Tornillo M6')
    expect(screen.getByText(/cotizadas: 3/i)).toBeInTheDocument()
    expect(total()).toHaveTextContent(pesos(8000 * 1.19 + 30000 * 1.19))
  })

  it('quitar la cotización conserva el encargo y su fecha de entrega', async () => {
    entrar('ADMINISTRADOR')
    await abrirCaja()
    await cargar(cotizacion({ lineas: [linea(PINTURA, 5, 15000)] }))
    await userEvent.click(await screen.findByRole('button', { name: /vender como encargo/i }))
    const fecha = sumarDias(hoyISO(), 4)
    fireEvent.change(screen.getByLabelText(/entrega estimada de pintura blanca/i), { target: { value: fecha } })
    await userEvent.click(screen.getByRole('button', { name: /quitar cotización/i }))
    await waitFor(() => expect(screen.queryByText(/vigente hasta/)).not.toBeInTheDocument())
    expect(screen.getByLabelText(/entrega estimada de pintura blanca/i)).toHaveValue(fecha)
    expect(screen.getByRole('button', { name: /ya no es encargo/i })).toBeInTheDocument()
  })

  it('un escaneo en vuelo al cargar la cotización entra con el mapa de la cotización', async () => {
    await abrirCaja()
    const escaneo = pendiente()
    vi.mocked(productoPorCodigo).mockImplementation(async (c) => {
      if (c === TORNILLO.codigoBarras) return escaneo.promesa
      return [TORNILLO, PINTURA].find((p) => p.codigo === c) ?? null
    })
    await userEvent.type(buscador(), `${TORNILLO.codigoBarras}{Enter}`)
    await cargar(cotizacion({ lineas: [linea(TORNILLO, 3, 8000), linea(PINTURA, 1, 15000)] }))
    await userEvent.click(await botonQuitarDeLaTabla('Tornillo M6'))
    escaneo.resolver(TORNILLO)
    await screen.findByLabelText('Cantidad de Tornillo M6')
    expect(screen.getByText(/cotizadas: 3/i)).toBeInTheDocument()
    expect(total()).toHaveTextContent(pesos(8000 * 1.19 + 15000 * 1.19))
  })
})
