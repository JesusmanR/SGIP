import { render, screen, within, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import ActividadReciente from './ActividadReciente.jsx'

const mov = (id, extra = {}) => ({
  movimientoId: id, producto: 'Auriculares Nova Pro', tipo: 'INGRESO',
  existenciaAnterior: 10, existenciaPosterior: 34, fecha: '2026-12-12T09:48:00', ...extra,
})
const montar = (cargar) => render(<MemoryRouter><ActividadReciente cargar={cargar} /></MemoryRouter>)

describe('ActividadReciente', () => {
  beforeEach(() => {
    vi.useFakeTimers({ toFake: ['Date'] })
    vi.setSystemTime(new Date('2026-12-12T15:00:00Z')) // 10:00 en Bogotá
  })
  afterEach(() => vi.useRealTimers())

  it('«Ver todos» tiene un nombre accesible que dice qué lista abre', async () => {
    montar(() => Promise.resolve([mov(1)]))
    expect(await screen.findByRole('link', { name: 'Ver todos los movimientos' })).toHaveAttribute('href', '/inventario')
  })

  it('el vacío y el error usan las clases compartidas de las gráficas', async () => {
    const vacio = montar(() => Promise.resolve([]))
    await screen.findByText('Todavía no hay movimientos')
    expect(vacio.container.querySelector('.grafica-vacio')).not.toBeNull()
    vacio.unmount()
    const fallo = montar(() => Promise.reject(new Error('x')))
    await screen.findByRole('alert')
    expect(fallo.container.querySelector('.grafica-error')).not.toBeNull()
  })

  it('por omisión pide exactamente 8 movimientos', async () => {
    vi.resetModules()
    vi.doMock('../servicios/api/inventario.js', () => ({ apiInventario: { movimientos: vi.fn().mockResolvedValue([]) } }))
    const { default: Componente } = await import('./ActividadReciente.jsx')
    const { apiInventario } = await import('../servicios/api/inventario.js')
    render(<MemoryRouter><Componente /></MemoryRouter>)
    await screen.findByText('Todavía no hay movimientos')
    expect(apiInventario.movimientos).toHaveBeenCalledWith(8)
    vi.doUnmock('../servicios/api/inventario.js')
  })

  it('pinta título, producto con unidades, hora relativa y enlace a /inventario', async () => {
    const { container } = montar(() => Promise.resolve([mov(1)]))
    expect(await screen.findByRole('heading', { level: 2, name: 'Actividad reciente' })).toBeInTheDocument()
    expect(screen.getByText('Últimos movimientos registrados')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /ver todos/i })).toHaveAttribute('href', '/inventario')
    const item = screen.getAllByRole('listitem')[0]
    expect(within(item).getByText('Ingreso')).toBeInTheDocument()
    expect(within(item).getByText('Auriculares Nova Pro')).toHaveAttribute('title', 'Auriculares Nova Pro')
    expect(within(item).getByText('+24 unidades')).toBeInTheDocument()
    const hora = within(item).getByText('Hace 12 min')
    expect(hora.tagName).toBe('TIME')
    expect(hora).toHaveAttribute('dateTime', '2026-12-12T09:48:00')
    expect(container.querySelector('.actividad-icono--verde')).toHaveAttribute('aria-hidden', 'true')
  })

  it('usa el singular con una sola unidad y el signo menos en salidas', async () => {
    montar(() => Promise.resolve([
      mov(1, { existenciaAnterior: 5, existenciaPosterior: 6 }),
      mov(2, { tipo: 'EGRESO', existenciaAnterior: 9, existenciaPosterior: 6 }),
    ]))
    expect(await screen.findByText('+1 unidad')).toBeInTheDocument()
    expect(screen.getByText('-3 unidades')).toBeInTheDocument()
  })

  it('con variación 0 o -1 el texto de unidades es correcto', async () => {
    montar(() => Promise.resolve([
      mov(1, { tipo: 'AJUSTE', existenciaAnterior: 5, existenciaPosterior: 5 }),
      mov(2, { tipo: 'EGRESO', existenciaAnterior: 5, existenciaPosterior: 4 }),
    ]))
    expect(await screen.findByText('0 unidades')).toBeInTheDocument()
    expect(screen.getByText('-1 unidad')).toBeInTheDocument()
  })

  it('si llegan más de 8 solo muestra 8', async () => {
    montar(() => Promise.resolve(Array.from({ length: 12 }, (_, i) => mov(i + 1))))
    expect(await screen.findAllByRole('listitem')).toHaveLength(8)
  })

  it('cada tipo lleva su tono', async () => {
    const { container } = montar(() => Promise.resolve(['INGRESO', 'EGRESO', 'DEVOLUCION', 'AJUSTE'].map((t, i) => mov(i + 1, { tipo: t }))))
    await screen.findAllByRole('listitem')
    const tonos = [...container.querySelectorAll('.actividad-icono')].map((e) => [...e.classList].find((c) => c.startsWith('actividad-icono--')))
    expect(tonos).toEqual(['actividad-icono--verde', 'actividad-icono--naranja', 'actividad-icono--azul', 'actividad-icono--morado'])
  })

  it('con la lista vacía dice que no hay movimientos', async () => {
    montar(() => Promise.resolve([]))
    expect(await screen.findByText('Todavía no hay movimientos')).toBeInTheDocument()
    expect(screen.queryByRole('list')).toBeNull()
  })

  it('si cargar falla ofrece Reintentar, que vuelve a pedir', async () => {
    const cargar = vi.fn().mockRejectedValueOnce(new Error('x')).mockResolvedValue([mov(1)])
    montar(cargar)
    expect(await screen.findByText(/No se pudo cargar/)).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Reintentar' }))
    await waitFor(() => expect(cargar).toHaveBeenCalledTimes(2))
    expect(await screen.findByText('Ingreso')).toBeInTheDocument()
  })

  it('un tipo desconocido cae en la ficha morada con el texto crudo', async () => {
    const { container } = montar(() => Promise.resolve([mov(1, { tipo: 'RARO' })]))
    expect(await screen.findByText('RARO')).toBeInTheDocument()
    expect(container.querySelector('.actividad-icono--morado')).not.toBeNull()
  })

  it('mientras carga está ocupado', () => {
    const { container } = montar(() => new Promise(() => {}))
    expect(container.querySelector('[aria-busy="true"]')).not.toBeNull()
    expect(screen.getByRole('status')).toHaveTextContent(/Cargando/)
  })
})
