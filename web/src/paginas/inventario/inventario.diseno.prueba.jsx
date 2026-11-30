/**
 * El diseño nuevo de Inventario (Figma 16): cabecera común, insignia de tipo de movimiento,
 * tarjetas de sección en los pasos de ingreso y ajuste, cifras del cuadre y lo que Figma
 * muestra y la API no respalda (exportar, filtros de tipo y fecha), que no se pinta.
 */
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ErrorApi } from '../../servicios/api.js'
import { apiInventario } from '../../servicios/api/inventario.js'
import Inventario from './index.jsx'

vi.mock('../../servicios/api/inventario.js', () => ({
  apiInventario: {
    movimientos: vi.fn(), kardex: vi.fn(), cuadre: vi.fn(), producto: vi.fn(),
    buscarProductos: vi.fn(), ingresar: vi.fn(), ajustar: vi.fn(),
  },
}))

const base = {
  productoId: 5, codigo: 'AUD-001', producto: 'Auriculares Nova', recepcionId: null,
  usuarioId: 1, usuario: 'Luis Gómez', documento: null, motivo: null, fecha: '2026-10-21T10:42:00',
}
const MOVIMIENTOS = [
  { ...base, movimientoId: 4, tipo: 'INGRESO', cantidad: 24, existenciaAnterior: 9, existenciaPosterior: 33 },
  { ...base, movimientoId: 3, tipo: 'EGRESO', cantidad: 2, existenciaAnterior: 33, existenciaPosterior: 31 },
  { ...base, movimientoId: 2, tipo: 'AJUSTE', cantidad: 3, existenciaAnterior: 31, existenciaPosterior: 28 },
  { ...base, movimientoId: 1, tipo: 'DEVOLUCION', cantidad: 1, existenciaAnterior: 28, existenciaPosterior: 29 },
]
const PRODUCTO = { productoId: 5, codigo: 'AUD-001', nombre: 'Auriculares Nova', existencia: 33 }

function montar(ruta = '/inventario') {
  return render(
    <MemoryRouter initialEntries={[ruta]}>
      <Routes><Route path="/inventario/*" element={<Inventario />} /></Routes>
    </MemoryRouter>,
  )
}

beforeEach(() => {
  Object.values(apiInventario).forEach((f) => f.mockReset())
  apiInventario.buscarProductos.mockResolvedValue([PRODUCTO])
})

describe('cabecera común', () => {
  it.each([
    ['movimientos', '/inventario', /movimientos de inventario/i],
    ['historial', '/inventario/productos/5', /auriculares nova/i],
    ['ingreso', '/inventario/ingresos/nuevo', /registrar ingreso/i],
    ['ajuste', '/inventario/ajustes/nuevo', /ajustar existencia/i],
  ])('%s: un solo h1 dentro del encabezado de página, con la etiqueta de la sección', async (_n, ruta, titulo) => {
    apiInventario.movimientos.mockResolvedValue(MOVIMIENTOS)
    apiInventario.producto.mockResolvedValue(PRODUCTO)
    apiInventario.kardex.mockResolvedValue(MOVIMIENTOS)
    apiInventario.cuadre.mockResolvedValue({ productoId: 5, existencia: 33, sumaDeMovimientos: 33, cuadra: true })
    const { container } = montar(ruta)
    const h1 = await screen.findByRole('heading', { level: 1, name: titulo })
    expect(screen.getAllByRole('heading', { level: 1 })).toHaveLength(1)
    expect(h1.closest('header.encabezado-pagina')).not.toBeNull()
    expect(container.querySelector('.etiqueta-pagina')).toHaveTextContent('Inventario')
  })
})

describe('movimientos: tipo con InsigniaEstado', () => {
  it('cada tipo es una insignia con su tono y el texto, y ya no hay píldora propia', async () => {
    apiInventario.movimientos.mockResolvedValue(MOVIMIENTOS)
    const { container } = montar()
    const tabla = await screen.findByRole('table', { name: /movimientos/i })
    const tono = { Ingreso: 'exito', Salida: 'aviso', Ajuste: 'neutro', 'Devolución': 'info' }
    for (const [texto, t] of Object.entries(tono)) {
      expect(within(tabla).getByText(texto)).toHaveClass('insignia', `insignia--${t}`)
    }
    expect(container.querySelector('.tipo-movimiento')).toBeNull()
  })

  it('la barra de filtros es la común y no pinta lo que la API no respalda', async () => {
    apiInventario.movimientos.mockResolvedValue(MOVIMIENTOS)
    const { container } = montar()
    await screen.findByRole('table', { name: /movimientos/i })
    expect(container.querySelector('.barra-filtros')).not.toBeNull()
    expect(screen.queryByRole('button', { name: /exportar/i })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /tipo y fecha/i })).not.toBeInTheDocument()
    expect(screen.queryByText(/exportar/i)).not.toBeInTheDocument()
  })

  it('sin movimientos y con error reintentable conservan su estado', async () => {
    apiInventario.movimientos.mockResolvedValueOnce([])
    const a = montar()
    expect(await screen.findByText(/todavía no hay movimientos/i)).toBeInTheDocument()
    a.unmount()
    apiInventario.movimientos.mockRejectedValueOnce(new ErrorApi(500, 'Falló.')).mockResolvedValueOnce(MOVIMIENTOS)
    montar()
    await userEvent.click(await screen.findByRole('button', { name: /reintentar/i }))
    expect(await screen.findByRole('table', { name: /movimientos/i })).toBeInTheDocument()
  })
})

describe('historial: cifras del cuadre y barra de límite', () => {
  function datos(cuadre) {
    apiInventario.producto.mockResolvedValue(PRODUCTO)
    apiInventario.kardex.mockResolvedValue(MOVIMIENTOS)
    apiInventario.cuadre.mockResolvedValue(cuadre)
  }

  it('si cuadra, las dos cifras salen del cuadre ya cargado, en tarjetas de cifra', async () => {
    datos({ productoId: 5, existencia: 33, sumaDeMovimientos: 33, cuadra: true })
    const { container } = montar('/inventario/productos/5')
    const cifras = await screen.findByRole('region', { name: /existencia frente a movimientos/i })
    expect(cifras.querySelectorAll('.tarjeta.cifra')).toHaveLength(2)
    expect(within(cifras).getByText('Existencia registrada').nextSibling).toHaveTextContent('33')
    expect(within(cifras).getByText('Suma de los movimientos').nextSibling).toHaveTextContent('33')
    expect(container.querySelector('.cuadre-cifras')).toBeNull()
    expect(container.querySelector('.barra-filtros')).not.toBeNull()
  })

  it('si no cuadra, añade «Sin explicar» con signo en texto', async () => {
    datos({ productoId: 5, existencia: 30, sumaDeMovimientos: 28, cuadra: false })
    montar('/inventario/productos/5')
    const cifras = await screen.findByRole('region', { name: /existencia frente a movimientos/i })
    expect(cifras.querySelectorAll('.tarjeta.cifra')).toHaveLength(3)
    expect(within(cifras).getByText('Sin explicar').nextSibling).toHaveTextContent('+2')
  })
})

describe('ingreso y ajuste: tarjetas de sección numeradas', () => {
  it.each([
    ['ingreso', '/inventario/ingresos/nuevo', /datos del ingreso/i, /cantidad que entra/i, '5', /revisar ingreso/i, /ingreso registrado/i],
    ['ajuste', '/inventario/ajustes/nuevo', /datos del ajuste/i, /cantidad contada/i, '30', /revisar ajuste/i, /ajuste registrado/i],
  ])('%s: datos, revisión y listo son tarjetas con su número', async (tipo, ruta, datos, campo, valor, revisar, listo) => {
    apiInventario.ingresar.mockResolvedValue({ ...MOVIMIENTOS[0], existenciaAnterior: 33, existenciaPosterior: 38 })
    apiInventario.ajustar.mockResolvedValue({ ...MOVIMIENTOS[2], existenciaAnterior: 33, existenciaPosterior: 30 })
    montar(ruta)
    await userEvent.type(screen.getByRole('textbox', { name: /^producto/i }), 'aur{Enter}')
    await userEvent.click(await screen.findByRole('button', { name: /auriculares nova/i }))

    const tarjeta = screen.getByRole('region', { name: datos })
    expect(tarjeta).toHaveClass('tarjeta-seccion')
    expect(within(tarjeta).getByText('01')).toHaveAttribute('aria-hidden', 'true')

    await userEvent.type(screen.getByLabelText(campo), valor)
    if (tipo === 'ajuste') await userEvent.type(screen.getByLabelText(/motivo del ajuste/i), 'Conteo físico')
    await userEvent.click(screen.getByRole('button', { name: revisar }))
    const revision = await screen.findByRole('region', { name: /revisa antes de confirmar/i })
    expect(revision).toHaveClass('tarjeta-seccion')
    expect(within(revision).getByText('02')).toHaveAttribute('aria-hidden', 'true')

    await userEvent.click(screen.getByRole('button', { name: /confirmar/i }))
    const fin = await screen.findByRole('region', { name: listo })
    expect(fin).toHaveClass('tarjeta-seccion')
    expect(within(fin).getByText('03')).toHaveAttribute('aria-hidden', 'true')
    await waitFor(() => expect(within(fin).getByRole('heading', { level: 2 }).contains(document.activeElement)).toBe(true))
  })
})
