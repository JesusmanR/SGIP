/**
 * Página «Informes» (RF-57, RF-58, RF-59, RF-69): cuatro pestañas con sus filtros en la URL.
 * La API va simulada; lo que se comprueba es lo que lee quien administra.
 */
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, useLocation } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import Informes from './Informes.jsx'
import { api, ErrorApi } from '../../servicios/api.js'
import { guardarSesion } from '../../servicios/sesion.js'
import { PESOS } from '../../servicios/formato.js'

/** Lo que se lee en pantalla: el DOM normaliza el espacio duro del peso a uno normal. */
const enPesos = (n) => PESOS.format(n).replace(/\s+/g, ' ')

vi.mock('../../servicios/api.js', () => ({
  api: { informe: vi.fn(), descargarInforme: vi.fn(), categorias: vi.fn(), salir: vi.fn() },
  ErrorApi: class extends Error {
    constructor(estado, detalle) { super(detalle); this.estado = estado }
  },
}))

const INVENTARIO = {
  totales: {
    referencias: 3, unidades: 40, valorAlCosto: 1500000, valorAPrecio: 2100000, sinPrecio: 2,
    referenciasNegativas: 1, unidadesBajoCero: 4, valorPendienteAlCosto: 80000,
  },
  filas: [
    { productoId: 1, codigo: 'DC-7', nombre: 'Disco de corte 7"', categoria: 'Abrasivos', activo: true,
      existencia: 30, costo: 40000, precio: 70000, valorAlCosto: 1200000, valorAPrecio: 2100000 },
    { productoId: 2, codigo: 'VI-1', nombre: 'Varilla vieja', categoria: 'Ferretería', activo: false,
      existencia: 10, costo: 30000, precio: null, valorAlCosto: 300000, valorAPrecio: null },
    { productoId: 3, codigo: 'NE-9', nombre: 'Tubo en negativo', categoria: 'Ferretería', activo: false,
      existencia: -4, costo: 20000, precio: null, valorAlCosto: 0, valorAPrecio: null },
  ],
  totalFilas: 3,
}

const SIN_MOVIMIENTO = {
  periodo: { desde: '2026-08-28', hasta: '2026-11-26' },
  referencias: 2, capital: 900000,
  filas: [
    { productoId: 1, codigo: 'AB-1', nombre: 'Abrazadera', existencia: 10, costo: 60000, capital: 600000,
      ultimaVenta: '2026-03-04T15:30:00' },
    { productoId: 2, codigo: 'AB-2', nombre: 'Anclaje', existencia: 5, costo: 60000, capital: 300000, ultimaVenta: null },
  ],
  totalFilas: 2,
}

const VENTAS = {
  periodo: { desde: '2026-11-01', hasta: '2026-11-26' }, agrupar: 'producto',
  totales: {
    vendidas: 120, devueltas: 2, subtotal: 18000000, descuentos: 310000, iva: 3499000, inc: 731000,
    vendido: 21920000, devoluciones: 95000, neto: 21825000,
  },
  filas: [
    { id: 1, nombre: 'Disco corte 7"', vendidas: 120, devueltas: 2, subtotal: 1440000, descuentos: 12000,
      iva: 271320, inc: 0, vendido: 1699320, devoluciones: 28560, neto: 1670760 },
  ],
  totalFilas: 1,
}
const VENTAS_POR_VENDEDOR = {
  ...VENTAS, agrupar: 'vendedor',
  filas: [{ ...VENTAS.filas[0], id: 7, nombre: 'Luis Pérez' }],
}
const VENTAS_VACIO = {
  ...VENTAS,
  totales: { vendidas: 0, devueltas: 0, subtotal: 0, descuentos: 0, iva: 0, inc: 0, vendido: 0, devoluciones: 0, neto: 0 },
  filas: [], totalFilas: 0,
}

const PENDIENTES = {
  estado: 'PENDIENTE', encargos: 3, unidadesPorReponer: 9, unidadesBajoCero: 7,
  filas: [
    { ventaId: 5, venta: 'V-0005', fecha: '2026-11-20T14:05:00', cliente: 'Taller Díaz', codigo: 'TU-2',
      producto: 'Tubo 2"', unidades: 3, entregaEstimada: '2026-12-02', vendedor: 'Luis Pérez', autorizo: null },
  ],
  totalFilas: 1,
}

function Ubicacion() {
  const { pathname, search } = useLocation()
  return <span data-testid="ubicacion">{pathname}{search}</span>
}

function montar(ruta = '/informes') {
  return render(<MemoryRouter initialEntries={[ruta]}><Informes /><Ubicacion /></MemoryRouter>)
}
const ubicacion = () => screen.getByTestId('ubicacion').textContent
const buscarEnUrl = () => new URLSearchParams(ubicacion().split('?')[1] ?? '')

function respuestaSegun(nombre, filtros) {
  if (nombre === 'inventario-valorizado') return Promise.resolve(INVENTARIO)
  if (nombre === 'sin-movimiento') return Promise.resolve(SIN_MOVIMIENTO)
  if (nombre === 'ventas-netas') return Promise.resolve(filtros.agrupar === 'vendedor' ? VENTAS_POR_VENDEDOR : VENTAS)
  return Promise.resolve(PENDIENTES)
}

beforeEach(() => {
  sessionStorage.clear()
  guardarSesion({ token: 'abc', nombre: 'Ana', rol: 'ADMINISTRADOR' })
  api.informe.mockImplementation(respuestaSegun)
  api.categorias.mockResolvedValue([{ id: 1, nombre: 'Abrasivos' }, { id: 2, nombre: 'Ferretería' }])
  api.descargarInforme.mockResolvedValue(undefined)
})
afterEach(() => vi.clearAllMocks())

describe('pestañas', () => {
  it('muestra las cuatro con roles de pestaña y empieza en el inventario valorizado', async () => {
    montar()
    const lista = screen.getByRole('tablist', { name: /informes/i })
    const pestanas = within(lista).getAllByRole('tab')
    expect(pestanas.map((p) => p.textContent)).toEqual([
      'Inventario valorizado', 'Sin movimiento', 'Ventas netas', 'Pendientes de reposición',
    ])
    expect(screen.getByRole('tab', { name: 'Inventario valorizado' })).toHaveAttribute('aria-selected', 'true')
    await waitFor(() => expect(api.informe).toHaveBeenCalledWith('inventario-valorizado', expect.anything()))
    expect(await screen.findByText('Disco de corte 7"')).toBeInTheDocument()
  })

  it('cada pestaña cambia ?informe= y pide su informe', async () => {
    const teclado = userEvent.setup()
    montar()
    await screen.findByText('Disco de corte 7"')
    await teclado.click(screen.getByRole('tab', { name: 'Ventas netas' }))
    expect(buscarEnUrl().get('informe')).toBe('ventas-netas')
    expect(await screen.findByText('Disco corte 7"')).toBeInTheDocument()
    await teclado.click(screen.getByRole('tab', { name: 'Sin movimiento' }))
    expect(buscarEnUrl().get('informe')).toBe('sin-movimiento')
    await teclado.click(screen.getByRole('tab', { name: 'Pendientes de reposición' }))
    expect(buscarEnUrl().get('informe')).toBe('pendientes-reposicion')
    expect(await screen.findByText('Tubo 2"')).toBeInTheDocument()
    await teclado.click(screen.getByRole('tab', { name: 'Inventario valorizado' }))
    expect(buscarEnUrl().get('informe')).toBe('inventario-valorizado')
  })

  it('las flechas pasan a la pestaña vecina y solo la activa entra con Tab', async () => {
    const teclado = userEvent.setup()
    montar()
    await screen.findByText('Disco de corte 7"')
    screen.getByRole('tab', { name: 'Inventario valorizado' }).focus()
    await teclado.keyboard('{ArrowRight}')
    expect(screen.getByRole('tab', { name: 'Sin movimiento' })).toHaveFocus()
    expect(screen.getByRole('tab', { name: 'Sin movimiento' })).toHaveAttribute('aria-selected', 'true')
    expect(screen.getByRole('tab', { name: 'Ventas netas' })).toHaveAttribute('tabindex', '-1')
  })

  it('cambiar de pestaña deja atrás los filtros de la anterior', async () => {
    const teclado = userEvent.setup()
    montar('/informes?informe=ventas-netas&desde=2026-11-01&agrupar=vendedor&pagina=1')
    await screen.findByText('Luis Pérez')
    await teclado.click(screen.getByRole('tab', { name: 'Sin movimiento' }))
    expect(ubicacion()).toBe('/informes?informe=sin-movimiento')
  })

  it('un ?informe= desconocido cae en el inventario', async () => {
    montar('/informes?informe=otro')
    expect(screen.getByRole('tab', { name: 'Inventario valorizado' })).toHaveAttribute('aria-selected', 'true')
    await waitFor(() => expect(api.informe).toHaveBeenCalledWith('inventario-valorizado', expect.anything()))
  })
})

describe('filtros en la URL', () => {
  it('al cargar la página restaura los filtros de la URL y los pide así', async () => {
    montar('/informes?informe=ventas-netas&desde=2026-11-03&hasta=2026-11-20&agrupar=vendedor')
    expect(await screen.findByText('Luis Pérez')).toBeInTheDocument()
    expect(api.informe).toHaveBeenCalledWith('ventas-netas', expect.objectContaining({
      desde: '2026-11-03', hasta: '2026-11-20', agrupar: 'vendedor',
    }))
    expect(screen.getByLabelText('Desde')).toHaveValue('2026-11-03')
    expect(screen.getByLabelText('Hasta')).toHaveValue('2026-11-20')
    expect(screen.getByLabelText('Agrupar por')).toHaveValue('vendedor')
  })

  it('cambiar una fecha la deja en la URL y vuelve a pedir', async () => {
    montar('/informes?informe=ventas-netas')
    await screen.findByText('Disco corte 7"')
    fireEvent.change(screen.getByLabelText('Desde'), { target: { value: '2026-11-05' } })
    expect(buscarEnUrl().get('desde')).toBe('2026-11-05')
    await waitFor(() => expect(api.informe).toHaveBeenLastCalledWith('ventas-netas',
      expect.objectContaining({ desde: '2026-11-05' })))
  })

  it('el inventario filtra por categoría y por búsqueda, y ambas quedan en la URL', async () => {
    const teclado = userEvent.setup()
    montar()
    await screen.findByText('Disco de corte 7"')
    await screen.findByRole('option', { name: 'Ferretería' })
    await teclado.selectOptions(screen.getByLabelText('Categoría'), 'Ferretería')
    expect(buscarEnUrl().get('categoriaId')).toBe('2')
    await teclado.type(screen.getByLabelText('Buscar'), 'tubo{Enter}')
    expect(buscarEnUrl().get('q')).toBe('tubo')
    await waitFor(() => expect(api.informe).toHaveBeenLastCalledWith('inventario-valorizado',
      expect.objectContaining({ categoriaId: '2', q: 'tubo' })))
  })

  it('«Agrupar por» cambia las columnas entre Producto y Vendedor', async () => {
    const teclado = userEvent.setup()
    montar('/informes?informe=ventas-netas')
    const tabla = await screen.findByRole('table')
    expect(within(tabla).getByRole('columnheader', { name: 'Producto' })).toBeInTheDocument()
    await teclado.selectOptions(screen.getByLabelText('Agrupar por'), 'Vendedor')
    expect(buscarEnUrl().get('agrupar')).toBe('vendedor')
    expect(await screen.findByText('Luis Pérez')).toBeInTheDocument()
    expect(within(screen.getByRole('table')).getByRole('columnheader', { name: 'Vendedor' })).toBeInTheDocument()
    expect(within(screen.getByRole('table')).queryByRole('columnheader', { name: 'Producto' })).not.toBeInTheDocument()
  })

  it('los filtros nuevos vuelven a la primera página', async () => {
    montar('/informes?informe=ventas-netas&pagina=2')
    await screen.findByText('Disco corte 7"')
    fireEvent.change(screen.getByLabelText('Hasta'), { target: { value: '2026-11-10' } })
    expect(buscarEnUrl().has('pagina')).toBe(false)
  })
})

describe('cifras y textos', () => {
  it('ventas netas: las cifras grandes llevan el formato de pesos de la web', async () => {
    montar('/informes?informe=ventas-netas')
    const cifras = await screen.findByRole('region', { name: /cifras/i })
    for (const [rotulo, valor] of [
      ['Vendido (con impuestos)', 21920000], ['Devoluciones', 95000], ['Ingreso neto', 21825000],
      ['Descuentos', 310000], ['IVA incluido', 3499000], ['Impuesto al consumo', 731000],
    ]) {
      const tarjeta = within(cifras).getByText(rotulo).closest('article')
      expect(within(tarjeta).getByText(enPesos(valor))).toBeInTheDocument()
    }
  })

  it('ventas netas: la tabla trae la columna «Impuesto al consumo» después del IVA y la nota habla de impuestos', async () => {
    montar('/informes?informe=ventas-netas')
    const tabla = await screen.findByRole('table')
    const titulos = within(tabla).getAllByRole('columnheader').map((c) => c.textContent)
    expect(titulos.indexOf('Impuesto al consumo')).toBe(titulos.indexOf('IVA') + 1)
    expect(screen.queryByText('Vendido (con IVA)')).not.toBeInTheDocument()
    expect(screen.getByText(/todo va con impuestos incluidos/i)).toBeInTheDocument()
  })

  it('ventas netas sin impuesto al consumo en el período: ni columna ni indicador de INC', async () => {
    api.informe.mockResolvedValue({
      ...VENTAS,
      totales: { ...VENTAS.totales, inc: 0, iva: 4230000 },
    })
    montar('/informes?informe=ventas-netas')
    const tabla = await screen.findByRole('table')
    expect(within(tabla).queryByRole('columnheader', { name: 'Impuesto al consumo' })).not.toBeInTheDocument()
    const cifras = screen.getByRole('region', { name: /cifras/i })
    expect(within(cifras).queryByText('Impuesto al consumo')).not.toBeInTheDocument()
    expect(within(cifras).getByText('IVA incluido')).toBeInTheDocument()
    expect(within(tabla).getAllByRole('columnheader').map((c) => c.textContent)).toEqual(
      ['Producto', 'Vendidas', 'Devueltas', 'Subtotal', 'Desc.', 'IVA', 'Devol.', 'Neto'],
    )
  })

  it('ventas netas: informa el período que usó el servidor', async () => {
    montar('/informes?informe=ventas-netas')
    expect(await screen.findByText(/1 nov 2026/)).toBeInTheDocument()
    expect(screen.getByText(/26 nov 2026/)).toBeInTheDocument()
  })

  it('inventario: marca «Inactivo», deja el precio vacío en «—» y cuenta los «sin precio»', async () => {
    montar()
    const tabla = await screen.findByRole('table')
    const fila = within(tabla).getByText('Varilla vieja').closest('tr')
    expect(within(fila).getByText('Inactivo')).toBeInTheDocument()
    expect(within(fila).getAllByText('—').length).toBeGreaterThanOrEqual(2)
    expect(screen.getByText('2 sin precio')).toBeInTheDocument()
    const activa = within(tabla).getByText('Disco de corte 7"').closest('tr')
    expect(within(activa).queryByText('Inactivo')).not.toBeInTheDocument()
    expect(within(activa).getByText(enPesos(70000))).toBeInTheDocument()
  })

  it('inventario: la sección «Vendido sin existencia» va aparte y explica que cuenta solo activos', async () => {
    montar()
    const seccion = (await screen.findByRole('heading', { name: 'Vendido sin existencia' })).closest('section')
    expect(within(seccion).getByText(enPesos(80000))).toBeInTheDocument()
    expect(within(seccion).getByText(/solo.*activos/i)).toBeInTheDocument()
  })

  it('inventario: «En bodega» aclara que el valor al costo incluye inactivos y puede superar el capital del Panel', async () => {
    montar()
    const seccion = (await screen.findByRole('heading', { name: 'En bodega' })).closest('section')
    expect(within(seccion).getByText(
      'Incluye productos inactivos con existencia; por eso el valor al costo puede ser mayor que el capital del Panel.',
    )).toBeInTheDocument()
  })

  it('sin movimiento: «Nunca» cuando no hay última venta, y la fecha tal cual cuando la hay', async () => {
    montar('/informes?informe=sin-movimiento')
    const tabla = await screen.findByRole('table')
    const nunca = within(tabla).getByText('Anclaje').closest('tr')
    expect(within(nunca).getByText('Nunca')).toBeInTheDocument()
    const con = within(tabla).getByText('Abrazadera').closest('tr')
    expect(within(con).getByText(/4 mar 2026, 3:30 p\. m\./)).toBeInTheDocument()
    expect(screen.getByText(enPesos(900000))).toBeInTheDocument()
  })

  it('pendientes: filtra entre «Pendientes» y «Ya llegó» y explica que las dos cifras de faltantes pueden diferir', async () => {
    const teclado = userEvent.setup()
    montar('/informes?informe=pendientes-reposicion')
    expect(await screen.findByText('Tubo 2"')).toBeInTheDocument()
    expect(screen.getByLabelText('Estado')).toHaveValue('PENDIENTE')
    expect(screen.getByText(/pueden diferir/i)).toBeInTheDocument()
    // La hora de Bogotá se muestra sin convertir de zona.
    expect(screen.getByText(/20 nov 2026, 2:05 p\. m\./)).toBeInTheDocument()
    await teclado.selectOptions(screen.getByLabelText('Estado'), 'Ya llegó')
    expect(buscarEnUrl().get('estado')).toBe('LLEGO')
    await waitFor(() => expect(api.informe).toHaveBeenLastCalledWith('pendientes-reposicion',
      expect.objectContaining({ estado: 'LLEGO' })))
  })
})

describe('estados', () => {
  it('ventas sin filas: «No hubo ventas entre el 1 y el 26 de noviembre.»', async () => {
    api.informe.mockResolvedValue(VENTAS_VACIO)
    montar('/informes?informe=ventas-netas')
    expect(await screen.findByText('No hubo ventas entre el 1 y el 26 de noviembre.')).toBeInTheDocument()
    expect(screen.queryByRole('table')).not.toBeInTheDocument()
  })

  it('un período que cruza de mes nombra los dos meses', async () => {
    api.informe.mockResolvedValue({ ...VENTAS_VACIO, periodo: { desde: '2026-10-28', hasta: '2026-11-26' } })
    montar('/informes?informe=ventas-netas')
    expect(await screen.findByText('No hubo ventas entre el 28 de octubre y el 26 de noviembre.')).toBeInTheDocument()
  })

  it('mientras carga muestra el estado de carga y los filtros siguen a la vista', async () => {
    api.informe.mockReturnValue(new Promise(() => {}))
    montar('/informes?informe=ventas-netas')
    expect(screen.getByRole('status')).toHaveTextContent(/cargando/i)
    expect(screen.getByLabelText('Desde')).toBeInTheDocument()
  })

  it('un 400 se muestra tal cual junto a los filtros y no borra los filtros', async () => {
    api.informe.mockRejectedValue(new ErrorApi(400, 'La fecha inicial no puede ser posterior a la final.'))
    montar('/informes?informe=ventas-netas&desde=2026-11-20&hasta=2026-11-01')
    const alerta = await screen.findByRole('alert')
    expect(alerta).toHaveTextContent('La fecha inicial no puede ser posterior a la final.')
    expect(screen.getByLabelText('Desde')).toHaveValue('2026-11-20')
    expect(screen.queryByRole('table')).not.toBeInTheDocument()
  })

  it('un 400 con marcado no se interpreta como HTML', async () => {
    api.informe.mockRejectedValue(new ErrorApi(400, '<b>negrita</b>'))
    montar('/informes?informe=ventas-netas')
    const alerta = await screen.findByRole('alert')
    expect(alerta).toHaveTextContent('<b>negrita</b>')
    expect(alerta.querySelector('b')).toBeNull()
  })

  it('otro error ofrece reintentar', async () => {
    const teclado = userEvent.setup()
    api.informe.mockRejectedValueOnce(new ErrorApi(500, 'Falló el servidor.'))
    montar('/informes?informe=pendientes-reposicion')
    expect(await screen.findByText('Falló el servidor.')).toBeInTheDocument()
    await teclado.click(screen.getByRole('button', { name: 'Reintentar' }))
    expect(await screen.findByText('Tubo 2"')).toBeInTheDocument()
  })

  it('sin permiso no pide nada', () => {
    guardarSesion({ token: 'abc', nombre: 'Luis', rol: 'VENDEDOR' })
    montar()
    expect(api.informe).not.toHaveBeenCalled()
    expect(screen.queryByRole('tablist')).not.toBeInTheDocument()
  })
})

describe('paginación', () => {
  /** 120 filas en total: dos páginas de 50 y una de 20. */
  const pagina = (n) => ({
    ...VENTAS, totalFilas: 120,
    filas: Array.from({ length: n === 2 ? 20 : 50 }, (_, i) => ({ ...VENTAS.filas[0], id: n * 50 + i, nombre: `Producto ${n}-${i}` })),
  })

  it('Anterior y Siguiente cambian ?pagina= y piden esa página', async () => {
    const teclado = userEvent.setup()
    api.informe.mockImplementation((_n, f) => Promise.resolve(pagina(f.pagina ?? 0)))
    montar('/informes?informe=ventas-netas')
    await screen.findByText('Producto 0-0')
    expect(screen.getByRole('button', { name: 'Anterior' })).toBeDisabled()
    expect(screen.getByText(/Mostrando 1.50 de 120/)).toBeInTheDocument()
    await teclado.click(screen.getByRole('button', { name: 'Siguiente' }))
    expect(buscarEnUrl().get('pagina')).toBe('1')
    expect(await screen.findByText('Producto 1-0')).toBeInTheDocument()
    expect(api.informe).toHaveBeenLastCalledWith('ventas-netas', expect.objectContaining({ pagina: 1 }))
    expect(screen.getByText(/Mostrando 51.100 de 120/)).toBeInTheDocument()
    await teclado.click(screen.getByRole('button', { name: 'Siguiente' }))
    expect(await screen.findByText('Producto 2-0')).toBeInTheDocument()
    expect(screen.getByText(/Mostrando 101.120 de 120/)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Siguiente' })).toBeDisabled()
    await teclado.click(screen.getByRole('button', { name: 'Anterior' }))
    expect(await screen.findByText('Producto 1-0')).toBeInTheDocument()
  })

  it('con una sola página no pone los botones', async () => {
    montar('/informes?informe=ventas-netas')
    await screen.findByText('Disco corte 7"')
    expect(screen.queryByRole('button', { name: 'Siguiente' })).not.toBeInTheDocument()
  })
})

describe('descarga en Excel', () => {
  it('llama a descargarInforme con el informe y los filtros actuales, sin la página', async () => {
    const teclado = userEvent.setup()
    montar('/informes?informe=ventas-netas&desde=2026-11-03&hasta=2026-11-20&agrupar=vendedor&pagina=0')
    await screen.findByText('Luis Pérez')
    await teclado.click(screen.getByRole('button', { name: 'Descargar en Excel' }))
    expect(api.descargarInforme).toHaveBeenCalledTimes(1)
    expect(api.descargarInforme).toHaveBeenCalledWith('ventas-netas', {
      desde: '2026-11-03', hasta: '2026-11-20', agrupar: 'vendedor',
    })
  })

  it('se desactiva mientras descarga, y no permite una segunda descarga', async () => {
    const teclado = userEvent.setup()
    let terminar
    api.descargarInforme.mockReturnValue(new Promise((r) => { terminar = r }))
    montar('/informes?informe=pendientes-reposicion')
    await screen.findByText('Tubo 2"')
    await teclado.click(screen.getByRole('button', { name: 'Descargar en Excel' }))
    const boton = screen.getByRole('button', { name: /descargando/i })
    expect(boton).toBeDisabled()
    await teclado.click(boton)
    expect(api.descargarInforme).toHaveBeenCalledTimes(1)
    terminar()
    await waitFor(() => expect(screen.getByRole('button', { name: 'Descargar en Excel' })).toBeEnabled())
  })

  it('si falla, lo dice y deja volver a intentarlo', async () => {
    const teclado = userEvent.setup()
    api.descargarInforme.mockRejectedValueOnce(new ErrorApi(400, 'Elige un período de máximo un año.'))
    montar('/informes?informe=sin-movimiento')
    await screen.findByText('Anclaje')
    await teclado.click(screen.getByRole('button', { name: 'Descargar en Excel' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Elige un período de máximo un año.')
    expect(screen.getByRole('button', { name: 'Descargar en Excel' })).toBeEnabled()
  })
})

describe('ronda 1: valores de la URL manipulados', () => {
  const ultimaConsulta = () => api.informe.mock.calls.at(-1)

  it('agrupar desconocido, página negativa y fecha mal escrita no se envían, y la URL se corrige', async () => {
    montar('/informes?informe=ventas-netas&agrupar=xyz&pagina=-5&desde=2026-13-45')
    await screen.findByText('Disco corte 7"')
    for (const [, filtros] of api.informe.mock.calls) {
      expect(filtros.agrupar).toBeUndefined()
      expect(filtros.desde).toBeUndefined()
      expect(filtros.pagina).toBe(0)
    }
    expect(screen.getByLabelText('Agrupar por')).toHaveValue('producto')
    expect(screen.getByLabelText('Desde')).toHaveValue('')
    await waitFor(() => expect(ubicacion()).toBe('/informes?informe=ventas-netas'))
  })

  it('una página que no es un número vuelve a la primera', async () => {
    montar('/informes?informe=ventas-netas&pagina=abc')
    await screen.findByText('Disco corte 7"')
    expect(ultimaConsulta()[1].pagina).toBe(0)
    await waitFor(() => expect(ubicacion()).toBe('/informes?informe=ventas-netas'))
  })

  it('un estado desconocido en pendientes usa el de por omisión y corrige la URL', async () => {
    montar('/informes?informe=pendientes-reposicion&estado=xyz')
    await screen.findByText('Tubo 2"')
    expect(ultimaConsulta()[1].estado).toBeUndefined()
    expect(screen.getByLabelText('Estado')).toHaveValue('PENDIENTE')
    await waitFor(() => expect(ubicacion()).toBe('/informes?informe=pendientes-reposicion'))
  })

  it('una categoría que no es un número no se envía', async () => {
    montar('/informes?informe=inventario-valorizado&categoriaId=abc')
    await screen.findByText('Disco de corte 7"')
    for (const [, filtros] of api.informe.mock.calls) expect(filtros.categoriaId).toBeUndefined()
    await waitFor(() => expect(ubicacion()).toBe('/informes?informe=inventario-valorizado'))
  })

  it('una categoría que no existe no se envía ni se muestra, y la URL se corrige', async () => {
    montar('/informes?informe=sin-movimiento&categoriaId=99')
    await screen.findByText('Anclaje')
    for (const [, filtros] of api.informe.mock.calls) expect(filtros.categoriaId).toBeUndefined()
    expect(screen.getByLabelText('Categoría')).toHaveValue('')
    await waitFor(() => expect(ubicacion()).toBe('/informes?informe=sin-movimiento'))
  })

  it('una categoría que sí existe se envía una vez cargada la lista', async () => {
    montar('/informes?informe=inventario-valorizado&categoriaId=2')
    await screen.findByText('Disco de corte 7"')
    expect(ultimaConsulta()[1].categoriaId).toBe('2')
    expect(screen.getByLabelText('Categoría')).toHaveValue('2')
    expect(ubicacion()).toBe('/informes?informe=inventario-valorizado&categoriaId=2')
  })

  it('las categorías se piden una sola vez aunque se cambie de pestaña', async () => {
    const teclado = userEvent.setup()
    montar()
    await screen.findByText('Disco de corte 7"')
    await teclado.click(screen.getByRole('tab', { name: 'Sin movimiento' }))
    await screen.findByText('Anclaje')
    await screen.findByRole('option', { name: 'Ferretería' })
    await teclado.click(screen.getByRole('tab', { name: 'Inventario valorizado' }))
    await screen.findByText('Disco de corte 7"')
    expect(api.categorias).toHaveBeenCalledTimes(1)
  })
})

describe('ronda 1: paginar y filtrar conservan la tabla mientras llega lo nuevo', () => {
  const filas = (n) => Array.from({ length: n === 2 ? 20 : 50 }, (_, i) => ({ ...VENTAS.filas[0], id: n * 50 + i, nombre: `Producto ${n}-${i}` }))

  it('«Siguiente» no se desmonta, conserva el foco y la tabla anterior sigue a la vista, marcada como ocupada', async () => {
    const teclado = userEvent.setup()
    let llega
    api.informe.mockImplementation((_n, f) => {
      if (!f.pagina) return Promise.resolve({ ...VENTAS, totalFilas: 120, filas: filas(0) })
      return new Promise((r) => { llega = () => r({ ...VENTAS, totalFilas: 120, filas: filas(1) }) })
    })
    montar('/informes?informe=ventas-netas')
    await screen.findByText('Producto 0-0')
    await teclado.click(screen.getByRole('button', { name: 'Siguiente' }))
    expect(screen.getByRole('button', { name: 'Siguiente' })).toHaveFocus()
    expect(screen.getByText('Producto 0-0')).toBeInTheDocument()
    expect(screen.getByText(/Mostrando 1.50 de 120/)).toBeInTheDocument()
    expect(document.querySelector('[aria-busy="true"]')).not.toBeNull()
    llega()
    expect(await screen.findByText('Producto 1-0')).toBeInTheDocument()
    expect(document.querySelector('[aria-busy="true"]')).toBeNull()
    expect(screen.getByRole('button', { name: 'Siguiente' })).toHaveFocus()
  })

  it('dos clics seguidos en «Siguiente» no se saltan una página', async () => {
    const teclado = userEvent.setup()
    api.informe.mockImplementation((_n, f) => (f.pagina
      ? new Promise(() => {})
      : Promise.resolve({ ...VENTAS, totalFilas: 120, filas: filas(0) })))
    montar('/informes?informe=ventas-netas')
    await screen.findByText('Producto 0-0')
    await teclado.click(screen.getByRole('button', { name: 'Siguiente' }))
    await teclado.click(screen.getByRole('button', { name: 'Siguiente' }))
    expect(buscarEnUrl().get('pagina')).toBe('1')
  })

  it('un error tras una página buena no deja la tabla vieja a la vista', async () => {
    const teclado = userEvent.setup()
    api.informe.mockImplementation((_n, f) => (f.pagina
      ? Promise.reject(new ErrorApi(500, 'Falló el servidor.'))
      : Promise.resolve({ ...VENTAS, totalFilas: 120, filas: filas(0) })))
    montar('/informes?informe=ventas-netas')
    await screen.findByText('Producto 0-0')
    await teclado.click(screen.getByRole('button', { name: 'Siguiente' }))
    expect(await screen.findByText('Falló el servidor.')).toBeInTheDocument()
    expect(screen.queryByText('Producto 0-0')).not.toBeInTheDocument()
  })

  it('una respuesta tardía de una pestaña anterior no pisa la actual', async () => {
    const teclado = userEvent.setup()
    let llegaPendientes
    api.informe.mockImplementation((nombre, f) => (nombre === 'pendientes-reposicion'
      ? new Promise((r) => { llegaPendientes = () => r(PENDIENTES) })
      : respuestaSegun(nombre, f)))
    montar('/informes?informe=pendientes-reposicion')
    await waitFor(() => expect(llegaPendientes).toBeDefined())
    await teclado.click(screen.getByRole('tab', { name: 'Ventas netas' }))
    expect(await screen.findByText('Disco corte 7"')).toBeInTheDocument()
    llegaPendientes()
    await new Promise((r) => setTimeout(r, 20))
    expect(screen.queryByText('Tubo 2"')).not.toBeInTheDocument()
    expect(screen.getByText('Disco corte 7"')).toBeInTheDocument()
  })

  it('una respuesta tardía de filtros viejos no pisa la de los nuevos', async () => {
    let llegaViejo
    api.informe.mockImplementation((_n, f) => (f.agrupar === 'vendedor'
      ? Promise.resolve(VENTAS_POR_VENDEDOR)
      : new Promise((r) => { llegaViejo = () => r(VENTAS) })))
    const teclado = userEvent.setup()
    montar('/informes?informe=ventas-netas')
    await waitFor(() => expect(llegaViejo).toBeDefined())
    await teclado.selectOptions(screen.getByLabelText('Agrupar por'), 'Vendedor')
    expect(await screen.findByText('Luis Pérez')).toBeInTheDocument()
    llegaViejo()
    await new Promise((r) => setTimeout(r, 20))
    expect(screen.queryByText('Disco corte 7"')).not.toBeInTheDocument()
  })
})

describe('ronda 1: descarga', () => {
  it('un fallo de red (no del servidor) dice el mensaje fijo y no el texto del navegador', async () => {
    const teclado = userEvent.setup()
    api.descargarInforme.mockRejectedValueOnce(new TypeError('Failed to fetch'))
    montar('/informes?informe=pendientes-reposicion')
    await screen.findByText('Tubo 2"')
    await teclado.click(screen.getByRole('button', { name: 'Descargar en Excel' }))
    const alerta = await screen.findByRole('alert')
    expect(alerta).toHaveTextContent('No se pudo descargar el informe.')
    expect(alerta).not.toHaveTextContent('Failed to fetch')
  })

  it('el aviso de fallo se borra al cambiar un filtro', async () => {
    const teclado = userEvent.setup()
    api.descargarInforme.mockRejectedValueOnce(new ErrorApi(500, 'Falló la descarga.'))
    montar('/informes?informe=ventas-netas')
    await screen.findByText('Disco corte 7"')
    await teclado.click(screen.getByRole('button', { name: 'Descargar en Excel' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Falló la descarga.')
    fireEvent.change(screen.getByLabelText('Desde'), { target: { value: '2026-11-05' } })
    await waitFor(() => expect(screen.queryByRole('alert')).not.toBeInTheDocument())
  })

  it('el aviso de fallo se borra al cambiar de pestaña', async () => {
    const teclado = userEvent.setup()
    api.descargarInforme.mockRejectedValueOnce(new ErrorApi(500, 'Falló la descarga.'))
    montar('/informes?informe=ventas-netas')
    await screen.findByText('Disco corte 7"')
    await teclado.click(screen.getByRole('button', { name: 'Descargar en Excel' }))
    await screen.findByRole('alert')
    await teclado.click(screen.getByRole('tab', { name: 'Pendientes de reposición' }))
    await screen.findByText('Tubo 2"')
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('el mismo error del servidor que ya muestra la consulta no se repite por la descarga', async () => {
    const teclado = userEvent.setup()
    const detalle = 'Elige un período de máximo un año.'
    api.informe.mockRejectedValue(new ErrorApi(400, detalle))
    api.descargarInforme.mockRejectedValue(new ErrorApi(400, detalle))
    montar('/informes?informe=sin-movimiento')
    await screen.findByRole('alert')
    await teclado.click(screen.getByRole('button', { name: 'Descargar en Excel' }))
    await waitFor(() => expect(api.descargarInforme).toHaveBeenCalled())
    await new Promise((r) => setTimeout(r, 20))
    expect(screen.getAllByText(detalle)).toHaveLength(1)
  })
})

describe('ronda 1: fechas y búsqueda', () => {
  it('una fecha a medio teclear no se aplica; completa, sí', async () => {
    montar('/informes?informe=ventas-netas')
    await screen.findByText('Disco corte 7"')
    const llamadas = api.informe.mock.calls.length
    fireEvent.change(screen.getByLabelText('Desde'), { target: { value: '0002-11-05' } })
    fireEvent.blur(screen.getByLabelText('Desde'))
    expect(buscarEnUrl().has('desde')).toBe(false)
    expect(api.informe.mock.calls.length).toBe(llamadas)
    fireEvent.change(screen.getByLabelText('Desde'), { target: { value: '2026-11-05' } })
    expect(buscarEnUrl().get('desde')).toBe('2026-11-05')
  })

  it('vaciar la fecha se aplica al salir del campo, no mientras se edita', async () => {
    montar('/informes?informe=ventas-netas&desde=2026-11-05')
    await screen.findByText('Disco corte 7"')
    fireEvent.change(screen.getByLabelText('Desde'), { target: { value: '' } })
    expect(buscarEnUrl().get('desde')).toBe('2026-11-05')
    fireEvent.blur(screen.getByLabelText('Desde'))
    expect(buscarEnUrl().has('desde')).toBe(false)
  })

  it('buscar en el inventario no le quita el foco al campo', async () => {
    const teclado = userEvent.setup()
    montar()
    await screen.findByText('Disco de corte 7"')
    await teclado.type(screen.getByLabelText('Buscar'), 'tubo{Enter}')
    expect(buscarEnUrl().get('q')).toBe('tubo')
    expect(screen.getByLabelText('Buscar')).toHaveFocus()
  })
})
