import { render } from '@testing-library/react'
import { describe, expect, it, vi } from 'vitest'

import Icono, { NOMBRES_ICONO } from './Icono.jsx'

const OBLIGATORIOS = [
  'grid', 'box', 'catalog', 'users', 'invoice', 'search', 'trend', 'truck', 'swap',
  'settings', 'shield', 'plus', 'arrow', 'menu', 'close', 'logout', 'download',
  'check', 'more', 'cart', 'cash', 'return', 'clock', 'chart', 'upload', 'tag',
  'percent', 'card', 'building', 'user', 'sun', 'moon',
]

describe('Icono', () => {
  it.each(NOMBRES_ICONO)('dibuja %s como un svg decorativo con el trazo del sistema', (nombre) => {
    const { container } = render(<Icono nombre={nombre} />)
    const svg = container.querySelector('svg')
    expect(svg).not.toBeNull()
    expect(svg.getAttribute('viewBox')).toBe('0 0 24 24')
    expect(svg.getAttribute('stroke-width')).toBe('1.8')
    expect(svg.getAttribute('aria-hidden')).toBe('true')
    expect(svg.getAttribute('focusable')).toBe('false')
    expect(svg.querySelector('path, circle, rect, polyline')).not.toBeNull()
  })

  it('el tamano se aplica a ancho y alto', () => {
    const { container } = render(<Icono nombre="grid" tamano={17} />)
    const svg = container.querySelector('svg')
    expect(svg.getAttribute('width')).toBe('17')
    expect(svg.getAttribute('height')).toBe('17')
  })

  it('el tamano por defecto es 20 y la clase se propaga', () => {
    const { container } = render(<Icono nombre="grid" className="x" />)
    const svg = container.querySelector('svg')
    expect(svg.getAttribute('width')).toBe('20')
    expect(svg.getAttribute('class')).toBe('x')
  })

  it('un nombre desconocido lanza un error claro', () => {
    vi.spyOn(console, 'error').mockImplementation(() => {})
    expect(() => render(<Icono nombre="nada" />)).toThrow('Icono desconocido: nada')
  })

  it('en producción un nombre desconocido no dibuja nada en vez de tumbar la pantalla', () => {
    vi.stubEnv('DEV', false)
    try {
      const { container } = render(<Icono nombre="nada" />)
      expect(container.firstChild).toBeNull()
    } finally {
      vi.unstubAllEnvs()
    }
  })

  it.each(OBLIGATORIOS)('el catálogo incluye %s', (n) => {
    expect(NOMBRES_ICONO).toContain(n)
  })

  it('no incluye la campana', () => {
    expect(NOMBRES_ICONO).not.toContain('bell')
  })
})
