import { render } from '@testing-library/react'
import { encode } from 'uqr'
import { describe, expect, it } from 'vitest'

import CodigoQr from './CodigoQr.jsx'

describe('CodigoQr', () => {
  it('es una imagen con su etiqueta y mide lo pedido', () => {
    const { container } = render(<CodigoQr texto="https://x.test/c/abc" tamano={200} />)
    const svg = container.querySelector('svg')
    expect(svg).toHaveAttribute('role', 'img')
    expect(svg).toHaveAttribute('aria-label', 'Código QR del enlace del catálogo')
    expect(svg).toHaveAttribute('width', '200')
  })

  it('dibuja exactamente las celdas oscuras de encode(texto)', () => {
    const texto = 'https://x.test/c/abc'
    const { data } = encode(texto)
    const { container } = render(<CodigoQr texto={texto} tamano={200} />)
    const svg = container.querySelector('svg')
    const margen = 4
    expect(svg.getAttribute('viewBox')).toBe(`0 0 ${data.length + 2 * margen} ${data.length + 2 * margen}`)
    const dibujadas = [...svg.querySelector('path').getAttribute('d').matchAll(/M(\d+),(\d+)h1v1h-1z/g)]
      .map((m) => `${Number(m[1]) - margen},${Number(m[2]) - margen}`)
    const esperadas = data.flatMap((fila, y) => fila.flatMap((c, x) => (c ? [`${x},${y}`] : [])))
    expect(dibujadas.sort()).toEqual(esperadas.sort())
  })

  it('textos distintos dan dibujos distintos', () => {
    const a = render(<CodigoQr texto="https://x.test/c/aaa" tamano={100} />).container.innerHTML
    const b = render(<CodigoQr texto="https://x.test/c/bbb" tamano={100} />).container.innerHTML
    expect(a).not.toBe(b)
  })
})
