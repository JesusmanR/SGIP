import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { describe, expect, it } from 'vitest'
import AnilloInventario, { partesDelInventario } from './AnilloInventario.jsx'

const montar = (cifras) => render(<MemoryRouter><AnilloInventario cifras={cifras} /></MemoryRouter>)
const cifras = (referenciasActivas, enExistenciaCritica, agotadas) => ({ referenciasActivas, enExistenciaCritica, agotadas })
const normal = (t) => t.replace(/\s/g, ' ')

describe('partesDelInventario', () => {
  it('con {10, 2, 1} da 7 / 2 / 1 y 70 / 20 / 10 %', () => {
    const p = partesDelInventario(cifras(10, 2, 1))
    expect(p.map((x) => x.cantidad)).toEqual([7, 2, 1])
    expect(p.map((x) => x.porcentaje)).toEqual([70, 20, 10])
  })
  it('la suma de los porcentajes es exactamente 100 (mayor resto)', () => {
    for (const c of [cifras(3, 0, 0), cifras(3, 1, 1), cifras(7, 2, 2), cifras(9, 3, 3), cifras(11, 3, 5), cifras(13, 4, 4), cifras(1, 0, 0)]) {
      expect(partesDelInventario(c).reduce((s, x) => s + x.porcentaje, 0), JSON.stringify(c)).toBe(100)
    }
  })
  it('con todo en cero no hay partes con porcentaje ni NaN', () => {
    const p = partesDelInventario(cifras(0, 0, 0))
    expect(p.every((x) => x.cantidad === 0 && x.porcentaje === 0)).toBe(true)
  })
  it('con cifras incoherentes disponible se acota a 0', () => {
    const p = partesDelInventario(cifras(5, 4, 3))
    expect(p[0].cantidad).toBe(0)
    expect(p.every((x) => x.cantidad >= 0 && Number.isFinite(x.porcentaje))).toBe(true)
    expect(p.reduce((s, x) => s + x.porcentaje, 0)).toBe(100)
  })
})

describe('AnilloInventario', () => {
  it('título, descripción, leyenda con texto y porcentaje, centro y enlace', () => {
    const { container } = montar(cifras(10, 2, 1))
    expect(screen.getByRole('heading', { level: 2, name: 'Estado del inventario' })).toBeInTheDocument()
    expect(screen.getByText('Referencias según su existencia')).toBeInTheDocument()
    expect(normal(container.querySelector('.anillo-leyenda').textContent)).toMatch(/Disponible.*70 %.*Existencia baja.*20 %.*Agotado.*10 %/)
    expect(container.querySelector('.anillo-centro strong').textContent).toBe('10')
    expect(container.querySelector('.anillo-centro span').textContent).toBe('Referencias')
    expect(screen.getByRole('link', { name: /Ver inventario completo/ })).toHaveAttribute('href', '/catalogo')
  })

  it('el SVG es una imagen con las tres cifras en su aria-label y tres arcos', () => {
    const { container } = montar(cifras(10, 2, 1))
    const img = screen.getByRole('img')
    expect(img.tagName.toLowerCase()).toBe('svg')
    const etiqueta = img.getAttribute('aria-label')
    expect(etiqueta).toMatch(/Disponible 7/)
    expect(etiqueta).toMatch(/Existencia baja 2/)
    expect(etiqueta).toMatch(/Agotado 1/)
    expect(container.querySelectorAll('.anillo-arco')).toHaveLength(3)
  })

  it('sin referencias: mensaje, sin arcos ni NaN', () => {
    const { container } = montar(cifras(0, 0, 0))
    expect(screen.getByText('Aún no hay referencias')).toHaveClass('grafica-vacio')
    expect(container.querySelectorAll('.anillo-arco')).toHaveLength(0)
    expect(container.textContent).not.toMatch(/NaN/)
  })

  it('con cifras incoherentes no hay negativos ni NaN y disponible queda en 0', () => {
    const { container } = montar(cifras(5, 4, 3))
    expect(container.textContent).not.toMatch(/NaN|-\d/)
    expect(screen.getByRole('img').getAttribute('aria-label')).toMatch(/Disponible 0/)
  })

  it('una parte en cero no dibuja arco pero sí aparece en la leyenda', () => {
    const { container } = montar(cifras(10, 0, 0))
    expect(container.querySelectorAll('.anillo-arco')).toHaveLength(1)
    expect(normal(container.querySelector('.anillo-leyenda').textContent)).toMatch(/Agotado.*0 %/)
  })
  it('una parte diminuta (1 de 1000) sigue teniendo un arco visible', () => {
    const { container } = montar(cifras(1000, 0, 1))
    const agotado = container.querySelector('.anillo-arco-agotado')
    expect(agotado).not.toBeNull()
    expect(parseFloat(agotado.getAttribute('stroke-dasharray'))).toBeGreaterThanOrEqual(1.5)
  })

  it('sin cifras (null) muestra el estado vacío sin romperse', () => {
    montar(null)
    expect(screen.getByText('Aún no hay referencias')).toBeInTheDocument()
  })
})
