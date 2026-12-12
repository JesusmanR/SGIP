import { render, screen, within, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import GraficoVentas from './GraficoVentas.jsx'
import { PESOS } from '../servicios/formato.js'

const MESES = ['jul', 'ago', 'sep', 'oct', 'nov', 'dic']
const normal = (t) => t.replace(/\s/g, ' ')
const serie = (netos) => netos.map((neto, i) => ({ clave: `2026-${String(i + 7).padStart(2, '0')}`, etiqueta: MESES[i], neto }))

describe('GraficoVentas', () => {
  it('mientras carga muestra un esqueleto ocupado', () => {
    const { container } = render(<GraficoVentas cargar={() => new Promise(() => {})} />)
    expect(container.querySelector('[aria-busy="true"]')).not.toBeNull()
    expect(container.querySelector('svg')).toBeNull()
  })

  it('con datos: título, total, 6 etiquetas de mes y la tabla accesible', async () => {
    const netos = [100000, 200000, 150000, 300000, 250000, 400000]
    const { container } = render(<GraficoVentas cargar={() => Promise.resolve(serie(netos))} />)
    expect(await screen.findByRole('heading', { level: 2, name: 'Rendimiento de ventas' })).toBeInTheDocument()
    expect(screen.getByText('Ventas netas de los últimos 6 meses')).toBeInTheDocument()
    expect(screen.getByText('$ 1,4 M')).toBeInTheDocument()
    expect(screen.getAllByText(normal(PESOS.format(1400000))).length).toBeGreaterThan(0)
    const etiquetas = [...container.querySelectorAll('.grafico-ventas-mes')].map((e) => e.textContent)
    expect(etiquetas).toEqual(MESES)
    const tabla = screen.getByRole('table', { name: /ventas por mes/i })
    const filas = within(tabla).getAllByRole('row').slice(1)
    expect(filas).toHaveLength(6)
    expect(within(filas[5]).getByText(normal(PESOS.format(400000)))).toBeInTheDocument()
    expect(container.querySelectorAll('svg title')).toHaveLength(6)
    expect(container.querySelector('svg')).toHaveAttribute('viewBox')
  })

  it('con todo en 0 dice que no hay ventas y no dibuja la línea', async () => {
    const { container } = render(<GraficoVentas cargar={() => Promise.resolve(serie([0, 0, 0, 0, 0, 0]))} />)
    expect(await screen.findByText('Todavía no hay ventas en estos meses')).toBeInTheDocument()
    expect(container.querySelector('path')).toBeNull()
  })

  it('si cargar falla ofrece Reintentar, que vuelve a pedir', async () => {
    const cargar = vi.fn().mockRejectedValueOnce(new Error('x')).mockResolvedValue(serie([1, 2, 3, 4, 5, 6]))
    render(<GraficoVentas cargar={cargar} />)
    expect(await screen.findByText(/No se pudo cargar/)).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Reintentar' }))
    await waitFor(() => expect(cargar).toHaveBeenCalledTimes(2))
    expect(await screen.findByRole('table', { name: /ventas por mes/i })).toBeInTheDocument()
  })

  it('con un neto negativo el eje incluye el 0 y la línea no se sale del viewBox', async () => {
    const { container } = render(<GraficoVentas cargar={() => Promise.resolve(serie([-50000, 100000, 0, 200000, 50000, 80000]))} />)
    await screen.findByRole('table', { name: /ventas por mes/i })
    const alto = Number(container.querySelector('svg').getAttribute('viewBox').split(/\s+/)[3])
    expect(container.querySelector('.grafico-ventas-cero')).not.toBeNull()
    const trazos = [...container.querySelectorAll('path.grafico-ventas-linea, path.grafico-ventas-area')]
    expect(trazos.length).toBe(2)
    for (const p of trazos) {
      const ys = [...p.getAttribute('d').matchAll(/[-\d.]+\s+([-\d.]+)/g)].map((m) => Number(m[1]))
      expect(ys.length).toBeGreaterThan(5)
      for (const y of ys) {
        expect(y).toBeGreaterThanOrEqual(0)
        expect(y).toBeLessThanOrEqual(alto)
      }
    }
  })
})
