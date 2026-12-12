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

  it('el dibujo se oculta a los lectores de pantalla: la tabla es su versión accesible', async () => {
    const { container } = render(<GraficoVentas cargar={() => Promise.resolve(serie([1, 2, 3, 4, 5, 6]))} />)
    await screen.findByRole('table', { name: /ventas por mes/i })
    expect(container.querySelector('svg')).toHaveAttribute('aria-hidden', 'true')
  })

  it('el vacío y el error usan las clases compartidas de las gráficas', async () => {
    const vacio = render(<GraficoVentas cargar={() => Promise.resolve(serie([0, 0, 0, 0, 0, 0]))} />)
    await screen.findByText('Todavía no hay ventas en estos meses')
    expect(vacio.container.querySelector('.grafica-vacio')).not.toBeNull()
    vacio.unmount()
    const fallo = render(<GraficoVentas cargar={() => Promise.reject(new Error('x'))} />)
    await screen.findByRole('alert')
    expect(fallo.container.querySelector('.grafica-error')).not.toBeNull()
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
    const cero = container.querySelector('.grafico-ventas-cero')
    expect(cero).not.toBeNull()
    // min = -50.000, max = 200.000: el 0 queda a 50/250 de la altura desde abajo; el máximo, en lo más alto.
    expect(Number(cero.getAttribute('y1'))).toBeCloseTo(alto * (200000 / 250000), 1)
    const ysPuntos = [...container.querySelectorAll('.grafico-ventas-punto')].map((p) => Number(p.getAttribute('d').split(' ')[1].replace('h0', '')))
    expect(Math.min(...ysPuntos)).toBe(0)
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

  it('con todos los meses negativos el 0 queda arriba, dentro del viewBox', async () => {
    const { container } = render(<GraficoVentas cargar={() => Promise.resolve(serie([-10, -20, -30, -5, -15, -40]))} />)
    await screen.findByRole('table', { name: /ventas por mes/i })
    const alto = Number(container.querySelector('svg').getAttribute('viewBox').split(/\s+/)[3])
    expect(Number(container.querySelector('.grafico-ventas-cero').getAttribute('y1'))).toBe(0)
    for (const p of container.querySelectorAll('path.grafico-ventas-linea, path.grafico-ventas-area')) {
      for (const m of p.getAttribute('d').matchAll(/[-\d.]+\s+([-\d.]+)/g)) {
        expect(Number(m[1])).toBeGreaterThanOrEqual(0)
        expect(Number(m[1])).toBeLessThanOrEqual(alto)
      }
    }
  })

  it('con un solo mes con ventas dibuja la línea y la deja en el viewBox', async () => {
    const { container } = render(<GraficoVentas cargar={() => Promise.resolve(serie([0, 0, 0, 0, 0, 90000]))} />)
    await screen.findByRole('table', { name: /ventas por mes/i })
    expect(container.querySelector('path.grafico-ventas-linea')).not.toBeNull()
    expect(container.querySelectorAll('svg title')).toHaveLength(6)
  })

  it('cada etiqueta de mes cae bajo su punto: primera y última pegadas a los bordes', async () => {
    const { container } = render(<GraficoVentas cargar={() => Promise.resolve(serie([1, 2, 3, 4, 5, 6]))} />)
    await screen.findByRole('table', { name: /ventas por mes/i })
    const lefts = [...container.querySelectorAll('.grafico-ventas-mes')].map((e) => e.style.left)
    expect(lefts).toEqual(['0%', '20%', '40%', '60%', '80%', '100%'])
    expect(container.querySelector('.grafico-ventas-mes--primero')).not.toBeNull()
    expect(container.querySelector('.grafico-ventas-mes--ultimo')).not.toBeNull()
  })
})
