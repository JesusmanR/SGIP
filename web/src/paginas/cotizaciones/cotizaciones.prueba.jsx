import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { ErrorApi, api } from '../../servicios/api.js'
import { guardarSesion } from '../../servicios/sesion.js'
import { ANA, GASEOSA, PINTURA, TORNILLO, errorApi, pesos, prepararApi } from '../caja/ayuda.js'
import Rutas from './Rutas.jsx'

vi.mock('../../servicios/api/caja.js')

const FILA_VIGENTE = {
  id: 12, numero: 'COT-00000012', fechaEmision: '2026-11-25', clienteNombre: 'Ferretería Ruiz',
  total: 1250000, fechaVencimiento: '2026-12-02', estado: 'VIGENTE',
}
const FILA_VENCIDA = {
  id: 11, numero: 'COT-00000011', fechaEmision: '2026-11-20', clienteNombre: 'Consumidor final',
  total: 89000, fechaVencimiento: '2026-11-27', estado: 'VENCIDA',
}
const pagina = (elementos, extra = {}) => ({ elementos, pagina: 0, tamano: 20, total: elementos.length, ...extra })

const linea = (extra = {}) => ({
  productoId: 30, codigo: 'TOR-6', nombre: 'Tornillo M6', cantidad: 10, precioUnitario: 10000, tarifaIva: 0.19,
  tratamientoIva: 'GRAVADO', subtotal: 100000, valorIva: 19000, precioHoy: null, disponible: true, ...extra,
})
const DETALLE = {
  id: 12, numero: 'COT-00000012', estado: 'VIGENTE', fechaEmision: '2026-11-25', fechaVencimiento: '2026-12-02',
  vigenciaDias: 5, clienteId: 7, clienteNombre: 'Ana Pérez', clienteIdentificacion: '1020304050', usuarioId: 2,
  creadaPor: 'Marta Ruiz', lineas: [linea()], subtotal: 100000, iva: 19000, total: 119000,
  observaciones: 'Entrega en bodega', ventaId: null, motivoAnulacion: null,
}

let ubicacion
function Lugar() {
  ubicacion = useLocation()
  return null
}

function montar(ruta = '/cotizaciones') {
  return render(
    <MemoryRouter initialEntries={[ruta]}>
      <Lugar />
      <Routes><Route path="/cotizaciones/*" element={<Rutas />} /></Routes>
    </MemoryRouter>,
  )
}

beforeEach(() => {
  vi.resetAllMocks()
  prepararApi()
  guardarSesion({ token: 't', nombre: 'Marta Ruiz', rol: 'ADMINISTRADOR', usuarioId: 2 })
  vi.spyOn(api, 'cotizaciones').mockResolvedValue(pagina([FILA_VIGENTE, FILA_VENCIDA]))
  vi.spyOn(api, 'cotizacion').mockResolvedValue(DETALLE)
  vi.spyOn(api, 'crearCotizacion').mockResolvedValue(DETALLE)
  vi.spyOn(api, 'anularCotizacion').mockResolvedValue({ ...DETALLE, estado: 'ANULADA', motivoAnulacion: 'Error de precio' })
  vi.spyOn(api, 'descargarCotizacionPdf').mockResolvedValue(undefined)
})
afterEach(() => vi.restoreAllMocks())

describe('lista de cotizaciones', () => {
  it('listaMuestraNumeroClienteTotalVenceYEstado', async () => {
    montar()
    expect(screen.getByRole('heading', { level: 1, name: /cotizaciones/i })).toBeInTheDocument()
    const fila = (await screen.findByRole('link', { name: 'COT-00000012' })).closest('tr')
    expect(within(fila).getByText('Ferretería Ruiz')).toBeInTheDocument()
    expect(within(fila).getByText(pesos(1250000))).toBeInTheDocument()
    expect(within(fila).getByText('2 dic 2026')).toBeInTheDocument()
    expect(within(fila).getByText('Vigente')).toBeInTheDocument()
    const otra = screen.getByRole('link', { name: 'COT-00000011' }).closest('tr')
    expect(within(otra).getByText('Vencida')).toBeInTheDocument()
    expect(api.cotizaciones).toHaveBeenCalledWith({ estado: '', q: '', pagina: 0 })
  })

  it('listaFiltroDeEstadoYBusquedaVanEnLaUrl', async () => {
    montar('/cotizaciones?estado=VENCIDA&q=ruiz&pagina=1')
    await screen.findByRole('link', { name: 'COT-00000012' })
    expect(api.cotizaciones).toHaveBeenCalledWith({ estado: 'VENCIDA', q: 'ruiz', pagina: 1 })
    expect(screen.getByLabelText('Estado')).toHaveValue('VENCIDA')
    expect(screen.getByLabelText(/buscar número o cliente/i)).toHaveValue('ruiz')

    await userEvent.selectOptions(screen.getByLabelText('Estado'), 'ANULADA')
    await waitFor(() => expect(ubicacion.search).toContain('estado=ANULADA'))
    expect(new URLSearchParams(ubicacion.search).get('pagina')).toBeNull()

    const caja = screen.getByLabelText(/buscar número o cliente/i)
    await userEvent.clear(caja)
    await userEvent.type(caja, 'pérez{Enter}')
    await waitFor(() => expect(new URLSearchParams(ubicacion.search).get('q')).toBe('pérez'))
    await waitFor(() => expect(api.cotizaciones).toHaveBeenLastCalledWith({ estado: 'ANULADA', q: 'pérez', pagina: 0 }))
  })

  it('listaVaciaDiceTodaviaNoHayYOfreceLaNueva', async () => {
    api.cotizaciones.mockResolvedValue(pagina([]))
    montar()
    expect(await screen.findByText('Todavía no hay cotizaciones.')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('link', { name: 'Nueva cotización' }))
    expect(ubicacion.pathname).toBe('/cotizaciones/nueva')
  })

  it('listaVaciaConFiltroDiceQueNingunaCoincide', async () => {
    api.cotizaciones.mockResolvedValue(pagina([]))
    montar('/cotizaciones?estado=ANULADA')
    expect(await screen.findByText(/ninguna cotización coincide/i)).toBeInTheDocument()
    expect(screen.queryByText('Todavía no hay cotizaciones.')).not.toBeInTheDocument()
  })

  it('listaConErrorMuestraElMensajeYReintenta', async () => {
    api.cotizaciones.mockRejectedValueOnce(errorApi(500, 'La base no responde.'))
    montar()
    expect(await screen.findByText('La base no responde.')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: /reintentar/i }))
    expect(await screen.findByRole('link', { name: 'COT-00000012' })).toBeInTheDocument()
  })

  it('listaUnaPaginaFueraDeRangoVuelveALaPrimeraSinDecirQueNoHayCotizaciones', async () => {
    api.cotizaciones.mockImplementation(async ({ pagina: p }) =>
      (p === 0 ? pagina([FILA_VIGENTE], { total: 45 }) : pagina([], { pagina: p, total: 45 })))
    montar('/cotizaciones?pagina=99')
    expect(await screen.findByRole('link', { name: 'COT-00000012' })).toBeInTheDocument()
    expect(screen.queryByText('Todavía no hay cotizaciones.')).not.toBeInTheDocument()
    expect(new URLSearchParams(ubicacion.search).get('pagina')).toBeNull()
    expect(api.cotizaciones).toHaveBeenLastCalledWith({ estado: '', q: '', pagina: 0 })
  })

  it('listaSoloAnunciaElContadorYLosMensajesNoLaTablaEntera', async () => {
    montar()
    const tabla = await screen.findByRole('table', { name: 'Cotizaciones' })
    expect(tabla.closest('[aria-live]')).toBeNull()
    expect(screen.getByRole('status')).toHaveTextContent('2 cotizaciones')
  })

  it('listaSinPermisoMuestraElEstadoSinPermiso', async () => {
    api.cotizaciones.mockRejectedValue(errorApi(403, 'Acceso denegado.'))
    montar()
    expect(await screen.findByText('No tienes permiso para ver esto')).toBeInTheDocument()
  })

  it('listaPaginaConAnteriorYSiguiente', async () => {
    api.cotizaciones.mockResolvedValue(pagina([FILA_VIGENTE], { total: 45 }))
    montar()
    expect(await screen.findByText('Página 1 de 3')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Anterior' })).toBeDisabled()
    await userEvent.click(screen.getByRole('button', { name: 'Siguiente' }))
    await waitFor(() => expect(new URLSearchParams(ubicacion.search).get('pagina')).toBe('1'))
  })
})

const buscador = () => screen.getByLabelText(/buscar producto/i)
async function agregar(producto) {
  await userEvent.type(buscador(), `${producto.codigoBarras}{Enter}`)
  await screen.findByLabelText(`Cantidad de ${producto.nombre}`)
}
async function usarAna() {
  await userEvent.click(screen.getByRole('button', { name: /identificar cliente/i }))
  await userEvent.type(screen.getByLabelText('Identificación'), '1020304050')
  await userEvent.click(screen.getByRole('button', { name: /buscar cliente/i }))
  await userEvent.click(await screen.findByRole('button', { name: /usar este cliente/i }))
}

describe('nueva cotización', () => {
  it('nuevaBuscaClienteAgregaDosProductosYRecalculaAlCambiarLaCantidad', async () => {
    montar('/cotizaciones/nueva')
    expect(screen.getByRole('heading', { level: 1, name: /nueva cotización/i })).toBeInTheDocument()
    await usarAna()
    expect(screen.getByText('Ana Pérez')).toBeInTheDocument()
    // La cotización no tiene domicilio.
    expect(screen.queryByLabelText(/domicilio/i)).not.toBeInTheDocument()

    await agregar(TORNILLO)
    await agregar(PINTURA)
    // 1 × 10 000 + 1 × 20 000 más IVA 19 %.
    expect(screen.getByTestId('total-cotizacion')).toHaveTextContent(pesos(35700))
    const cantidad = screen.getByLabelText('Cantidad de Tornillo M6')
    await userEvent.clear(cantidad)
    await userEvent.type(cantidad, '10')
    expect(screen.getByTestId('total-cotizacion')).toHaveTextContent(pesos(142800))
    expect(screen.getByText(/aproximados/i)).toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: 'Quitar Pintura blanca' }))
    expect(screen.getByTestId('total-cotizacion')).toHaveTextContent(pesos(119000))
  })

  it('con impuesto al consumo: el resumen separa «IVA» e «Impuesto al consumo»; las columnas hablan de impuestos', async () => {
    montar('/cotizaciones/nueva')
    await agregar(TORNILLO)
    const resumen = screen.getByRole('region', { name: /^resumen$/i })
    expect(within(resumen).queryByText(/impuesto al consumo/i)).not.toBeInTheDocument()
    await agregar(GASEOSA)
    // 10 000 con IVA 19 % (1 900) y 10 000 con INC 8 % (800).
    expect(within(resumen).getByText(/^IVA$/).closest('div')).toHaveTextContent(pesos(1900))
    expect(within(resumen).getByText(/^Impuesto al consumo$/).closest('div')).toHaveTextContent(pesos(800))
    expect(screen.getByTestId('total-cotizacion')).toHaveTextContent(pesos(22700))
    expect(screen.getByRole('columnheader', { name: 'Precio (sin impuestos)' })).toBeInTheDocument()
    expect(screen.getByRole('columnheader', { name: 'Total con impuestos' })).toBeInTheDocument()
  })

  it('el buscador busca mientras se escribe, pero no ofrece la cuadrícula de productos de la caja', async () => {
    const { productosPorTexto } = await import('../../servicios/api/caja.js')
    montar('/cotizaciones/nueva')
    await screen.findByLabelText(/buscar producto/i)
    await new Promise((r) => setTimeout(r, 30))
    expect(productosPorTexto).not.toHaveBeenCalledWith('')
    expect(screen.queryByRole('list', { name: /para empezar a vender/i })).not.toBeInTheDocument()
    await userEvent.type(screen.getByLabelText(/buscar producto/i), 'pintura')
    expect(await screen.findByRole('list', { name: /coincidencias con lo escrito/i })).toBeInTheDocument()
  })

  it('las líneas usan el mismo carrito compacto que la caja (contenedor y clases por celda)', async () => {
    montar('/cotizaciones/nueva')
    await agregar(TORNILLO)
    const fila = screen.getByRole('row', { name: /tornillo m6/i })
    expect(fila.closest('.caja-carrito')).not.toBeNull()
    const clases = [...fila.children].map((c) => [...c.classList].find((x) => x.startsWith('caja-linea-')))
    expect(clases).toEqual(['caja-linea-producto', 'caja-linea-cantidad', 'caja-linea-precio', 'caja-linea-total', 'caja-linea-quitar'])
  })

  // Misma causa que H-1 de la caja: una tarjeta contenedora hija directa de un <fieldset> puede quedar sin pintar.
  it('las tarjetas no son hijas directas del fieldset que se apaga al guardar', async () => {
    montar('/cotizaciones/nueva')
    const tarjetas = screen.getAllByRole('region').filter((r) => r.classList.contains('tarjeta-seccion'))
    expect(tarjetas.length).toBeGreaterThanOrEqual(2)
    for (const tarjeta of tarjetas) expect(tarjeta.parentElement.tagName).not.toBe('FIELDSET')
    expect(tarjetas[0].closest('fieldset.caja-congelable')).not.toBeNull()
  })

  it('nuevaGuardaSinPreciosYVaAlDetalleDondeSeVeCuandoVence', async () => {
    montar('/cotizaciones/nueva')
    await userEvent.click(screen.getByRole('button', { name: /^consumidor final$/i }))
    await agregar(TORNILLO)
    await userEvent.clear(screen.getByLabelText('Cantidad de Tornillo M6'))
    await userEvent.type(screen.getByLabelText('Cantidad de Tornillo M6'), '4')
    await userEvent.type(screen.getByLabelText(/observaciones/i), '  Entrega en bodega ')
    await userEvent.click(screen.getByRole('button', { name: 'Guardar cotización' }))

    expect(api.crearCotizacion).toHaveBeenCalledWith({
      clienteId: null, lineas: [{ productoId: 30, cantidad: 4 }], observaciones: 'Entrega en bodega',
    })
    await waitFor(() => expect(ubicacion.pathname).toBe('/cotizaciones/12'))
    expect(await screen.findByText(/Vence: 2 dic 2026/)).toBeInTheDocument()
  })

  it('nuevaConClienteIdentificadoMandaSuId', async () => {
    montar('/cotizaciones/nueva')
    await usarAna()
    await agregar(TORNILLO)
    await userEvent.click(screen.getByRole('button', { name: 'Guardar cotización' }))
    expect(api.crearCotizacion).toHaveBeenCalledWith({
      clienteId: ANA.id, lineas: [{ productoId: 30, cantidad: 1 }], observaciones: null,
    })
  })

  it('nuevaDobleClicEnGuardarCreaUnaSolaCotizacionYDesactivaElBoton', async () => {
    let terminar
    api.crearCotizacion.mockReturnValue(new Promise((resolver) => { terminar = resolver }))
    montar('/cotizaciones/nueva')
    await agregar(TORNILLO)
    await userEvent.dblClick(screen.getByRole('button', { name: 'Guardar cotización' }))
    expect(api.crearCotizacion).toHaveBeenCalledTimes(1)
    expect(screen.getByRole('button', { name: /guardando/i })).toBeDisabled()
    terminar(DETALLE)
    await waitFor(() => expect(ubicacion.pathname).toBe('/cotizaciones/12'))
  })

  it('nuevaSinProductosNoDejaGuardarYDiceQueFalta', () => {
    montar('/cotizaciones/nueva')
    expect(screen.getByRole('button', { name: 'Guardar cotización' })).toBeDisabled()
    expect(screen.getByText('Agrega al menos un producto.')).toBeInTheDocument()
  })

  it('nuevaConCantidadInvalidaNoDejaGuardar', async () => {
    montar('/cotizaciones/nueva')
    await agregar(TORNILLO)
    await userEvent.clear(screen.getByLabelText('Cantidad de Tornillo M6'))
    expect(screen.getByRole('button', { name: 'Guardar cotización' })).toBeDisabled()
    expect(screen.getByText(/debe ser un número entero/i)).toBeInTheDocument()
  })

  it('nuevaMuestraTalCualElErrorDelServidorYPermiteReintentar', async () => {
    const texto = 'El producto «<b>Tornillo</b>» está inactivo.'
    api.crearCotizacion.mockRejectedValueOnce(errorApi(400, texto))
    montar('/cotizaciones/nueva')
    await agregar(TORNILLO)
    await userEvent.click(screen.getByRole('button', { name: 'Guardar cotización' }))
    const aviso = await screen.findByRole('alert')
    expect(aviso).toHaveTextContent(texto)
    expect(aviso.querySelector('b')).toBeNull()
    expect(ubicacion.pathname).toBe('/cotizaciones/nueva')
    expect(screen.getByRole('button', { name: 'Guardar cotización' })).toBeEnabled()
    await userEvent.click(screen.getByRole('button', { name: 'Guardar cotización' }))
    await waitFor(() => expect(ubicacion.pathname).toBe('/cotizaciones/12'))
  })
})

describe('detalle de cotización', () => {
  it('detalleMuestraLaFichaLasLineasYLosTotalesDelServidor', async () => {
    montar('/cotizaciones/12')
    expect(await screen.findByRole('heading', { level: 1, name: /COT-00000012/ })).toBeInTheDocument()
    expect(screen.getByText('Vigente')).toBeInTheDocument()
    expect(screen.getByText(/Vence: 2 dic 2026/)).toBeInTheDocument()
    expect(screen.getByText('Ana Pérez')).toBeInTheDocument()
    expect(screen.getByText('Entrega en bodega')).toBeInTheDocument()
    expect(screen.getByText('Tornillo M6')).toBeInTheDocument()
    expect(screen.getByTestId('total-cotizacion')).toHaveTextContent(pesos(119000))
    expect(screen.getByTestId('iva-cotizacion')).toHaveTextContent(pesos(19000))
    expect(screen.queryByText(/precio de hoy/i)).not.toBeInTheDocument()
  })

  it('detalle sin impuesto al consumo: columna «IVA», sin fila de INC y precio sin impuestos', async () => {
    montar('/cotizaciones/12')
    await screen.findByText('Tornillo M6')
    expect(screen.getByRole('columnheader', { name: 'IVA' })).toBeInTheDocument()
    expect(screen.getByRole('columnheader', { name: 'Precio (sin impuestos)' })).toBeInTheDocument()
    expect(screen.queryByText(/impuesto al consumo/i)).not.toBeInTheDocument()
    expect(screen.queryByText(/INC/)).not.toBeInTheDocument()
  })

  it('detalle con impuesto al consumo: la línea INC dice «INC 8 %» y el total separa IVA e «Impuesto al consumo»', async () => {
    api.cotizacion.mockResolvedValue({
      ...DETALLE,
      lineas: [
        linea({ claseImpuesto: 'IVA', subtotal: 10000, valorIva: 1900, cantidad: 1 }),
        linea({
          productoId: 33, codigo: 'GAS-1', nombre: 'Gaseosa 400 ml', cantidad: 1, tarifaIva: 0.08,
          subtotal: 10000, valorIva: 800, claseImpuesto: 'INC',
        }),
      ],
      subtotal: 20000, iva: 1900, inc: 800, total: 22700,
    })
    montar('/cotizaciones/12')
    const fila = (await screen.findByText('Gaseosa 400 ml')).closest('tr')
    expect(within(fila).getByText('INC 8 %')).toBeInTheDocument()
    expect(within(screen.getByText('Tornillo M6').closest('tr')).getByText('19 %')).toBeInTheDocument()
    expect(screen.getByRole('columnheader', { name: 'Impuesto' })).toBeInTheDocument()
    expect(screen.getByTestId('iva-cotizacion')).toHaveTextContent(pesos(1900))
    expect(screen.getByTestId('inc-cotizacion')).toHaveTextContent(pesos(800))
    expect(screen.getByText('Impuesto al consumo', { selector: 'dt' })).toBeInTheDocument()
    expect(screen.getByTestId('total-cotizacion')).toHaveTextContent(pesos(22700))
  })

  it('una línea INC sin impuesto (interruptor apagado) no se rotula como INC', async () => {
    api.cotizacion.mockResolvedValue({
      ...DETALLE,
      lineas: [linea({ claseImpuesto: 'INC', tarifaIva: 0, valorIva: 0 })],
      iva: 0, inc: null, total: 100000,
    })
    montar('/cotizaciones/12')
    await screen.findByText('Tornillo M6')
    expect(screen.queryByText(/INC/)).not.toBeInTheDocument()
    expect(screen.getByRole('columnheader', { name: 'IVA' })).toBeInTheDocument()
  })

  it('detalleVencidoMuestraElPrecioDeHoyYLoNoDisponible', async () => {
    api.cotizacion.mockResolvedValue({
      ...DETALLE, estado: 'VENCIDA',
      lineas: [linea({ precioHoy: 11000 }), linea({ productoId: 31, nombre: 'Pintura blanca', precioHoy: null, disponible: false })],
    })
    montar('/cotizaciones/12')
    await screen.findByText('Vencida')
    expect(screen.getAllByText(pesos(11000)).length).toBeGreaterThan(0)
    expect(screen.getByText('No disponible')).toBeInTheDocument()
    expect(screen.getByText(/precios de hoy/i)).toBeInTheDocument()
  })

  it('detalleDescargarPdfLlamaALaApiYAvisaSiFalla', async () => {
    montar('/cotizaciones/12')
    await userEvent.click(await screen.findByRole('button', { name: 'Descargar PDF' }))
    expect(api.descargarCotizacionPdf).toHaveBeenCalledWith(12)

    api.descargarCotizacionPdf.mockRejectedValueOnce(new ErrorApi(500, 'No se pudo descargar la cotización.'))
    await userEvent.click(screen.getByRole('button', { name: 'Descargar PDF' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('No se pudo descargar la cotización.')
  })

  it('detalleAnularPideMotivoObligatorioYLlamaALaApi', async () => {
    montar('/cotizaciones/12')
    await userEvent.click(await screen.findByRole('button', { name: 'Anular cotización' }))
    const grupo = screen.getByRole('group', { name: /anular la cotización COT-00000012/i })
    await userEvent.click(within(grupo).getByRole('button', { name: 'Sí, anular' }))
    expect(api.anularCotizacion).not.toHaveBeenCalled()
    expect(within(grupo).getByText('Escribe el motivo de la anulación.')).toBeInTheDocument()

    await userEvent.type(within(grupo).getByLabelText(/motivo/i), '  Error de precio ')
    await userEvent.click(within(grupo).getByRole('button', { name: 'Sí, anular' }))
    expect(api.anularCotizacion).toHaveBeenCalledWith(12, 'Error de precio')
    expect(await screen.findByText('Anulada')).toBeInTheDocument()
    expect(screen.getByText(/Error de precio/)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Anular cotización' })).not.toBeInTheDocument()
  })

  it('detalleAnularMuestraElConflictoDelServidor', async () => {
    api.anularCotizacion.mockRejectedValueOnce(errorApi(409, 'Solo se anula una cotización vigente o vencida.'))
    montar('/cotizaciones/12')
    await userEvent.click(await screen.findByRole('button', { name: 'Anular cotización' }))
    await userEvent.type(screen.getByLabelText(/motivo/i), 'Ya no la quieren')
    await userEvent.click(screen.getByRole('button', { name: 'Sí, anular' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Solo se anula una cotización vigente o vencida.')
  })

  it('detalleAnularSinMotivoLlevaElFocoAlCampo', async () => {
    montar('/cotizaciones/12')
    await userEvent.click(await screen.findByRole('button', { name: 'Anular cotización' }))
    await userEvent.click(screen.getByRole('button', { name: 'Sí, anular' }))
    expect(screen.getByLabelText(/motivo/i)).toHaveFocus()
  })

  it('detalleCancelarLaAnulacionDevuelveElFocoAlBotonAnular', async () => {
    montar('/cotizaciones/12')
    await userEvent.click(await screen.findByRole('button', { name: 'Anular cotización' }))
    await userEvent.click(screen.getByRole('button', { name: 'Cancelar' }))
    expect(screen.getByRole('button', { name: 'Anular cotización' })).toHaveFocus()
  })

  it('detalleAnularMuestraElTextoDelServidorEnUn403', async () => {
    api.anularCotizacion.mockRejectedValueOnce(errorApi(403, 'Solo el administrador o quien la creó puede anularla.'))
    montar('/cotizaciones/12')
    await userEvent.click(await screen.findByRole('button', { name: 'Anular cotización' }))
    await userEvent.type(screen.getByLabelText(/motivo/i), 'Ya no la quieren')
    await userEvent.click(screen.getByRole('button', { name: 'Sí, anular' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Solo el administrador o quien la creó puede anularla.')
  })

  it('detalleSinPermisoMuestraElEstadoSinPermiso', async () => {
    api.cotizacion.mockRejectedValue(errorApi(403, 'Acceso denegado.'))
    montar('/cotizaciones/12')
    expect(await screen.findByText('No tienes permiso para ver esto')).toBeInTheDocument()
  })

  it('detalleUnFalloDeRedAlDescargarNoMuestraElTextoDelNavegador', async () => {
    api.descargarCotizacionPdf.mockRejectedValueOnce(new TypeError('Failed to fetch'))
    montar('/cotizaciones/12')
    await userEvent.click(await screen.findByRole('button', { name: 'Descargar PDF' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('No se pudo descargar la cotización.')
    expect(screen.queryByText(/failed to fetch/i)).not.toBeInTheDocument()
  })

  it('detalleCancelarLaAnulacionCierraLaConfirmacion', async () => {
    montar('/cotizaciones/12')
    await userEvent.click(await screen.findByRole('button', { name: 'Anular cotización' }))
    await userEvent.click(screen.getByRole('button', { name: 'Cancelar' }))
    expect(screen.queryByRole('group', { name: /anular/i })).not.toBeInTheDocument()
    expect(api.anularCotizacion).not.toHaveBeenCalled()
  })

  it('detalleVendedorNoVeAnularEnUnaAjenaPeroSiEnLaSuya', async () => {
    guardarSesion({ token: 't', nombre: 'Luis', rol: 'VENDEDOR', usuarioId: 9 })
    const ajena = montar('/cotizaciones/12')
    await screen.findByRole('button', { name: 'Descargar PDF' })
    expect(screen.queryByRole('button', { name: 'Anular cotización' })).not.toBeInTheDocument()
    ajena.unmount()

    api.cotizacion.mockResolvedValue({ ...DETALLE, usuarioId: 9 })
    montar('/cotizaciones/12')
    expect(await screen.findByRole('button', { name: 'Anular cotización' })).toBeInTheDocument()
  })

  it('detalleNoOfreceAnularEnUnaConvertida', async () => {
    api.cotizacion.mockResolvedValue({ ...DETALLE, estado: 'CONVERTIDA', ventaId: 40, ventaNumero: 'V-0042' })
    montar('/cotizaciones/12')
    await screen.findByText('Convertida')
    expect(screen.queryByRole('button', { name: 'Anular cotización' })).not.toBeInTheDocument()
    expect(screen.getByText('Venta V-0042')).toBeInTheDocument()
    expect(screen.queryByText(/venta n\.º 40/i)).not.toBeInTheDocument() // el identificador interno no se muestra
  })

  it('detalleInexistenteMuestraElErrorDelServidor', async () => {
    api.cotizacion.mockRejectedValue(errorApi(404, 'La cotización no existe.'))
    montar('/cotizaciones/99')
    expect(await screen.findByText('La cotización no existe.')).toBeInTheDocument()
  })
})
