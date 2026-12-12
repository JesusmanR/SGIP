import { fireEvent, render } from '@testing-library/react'
import { describe, expect, it } from 'vitest'

import MiniaturaProducto from './MiniaturaProducto.jsx'

const tonoDe = (el) => [...el.classList].find((c) => /^miniatura-producto--(morado|verde|naranja|azul)$/.test(c))

describe('MiniaturaProducto', () => {
  it('con imagenUrl dibuja una imagen decorativa (alt vacío)', () => {
    const { container } = render(<MiniaturaProducto nombre="Tornillo" imagenUrl="/img/1.png" semilla="1" />)
    const img = container.querySelector('img')
    expect(img).not.toBeNull()
    expect(img).toHaveAttribute('alt', '')
    expect(img).toHaveAttribute('src', '/img/1.png')
  })

  it('sin imagen dibuja la ficha con el ícono box', () => {
    const { container } = render(<MiniaturaProducto nombre="Tornillo" semilla="1" />)
    expect(container.querySelector('img')).toBeNull()
    expect(container.querySelector('.miniatura-producto svg')).not.toBeNull()
    expect(container.querySelector('.miniatura-producto')).toHaveAttribute('aria-hidden', 'true')
  })

  it('el tono depende solo de la semilla: la misma semilla da siempre el mismo tono', () => {
    const a = render(<MiniaturaProducto nombre="A" semilla="abc-123" />).container.firstChild
    const b = render(<MiniaturaProducto nombre="Otro nombre" semilla="abc-123" />).container.firstChild
    expect(tonoDe(a)).toBeDefined()
    expect(tonoDe(a)).toBe(tonoDe(b))
  })

  it('semillas distintas llegan a más de un tono', () => {
    const tonos = new Set(['1', '2', '3', '4', '5', '6', '7', '8'].map((s) => tonoDe(render(<MiniaturaProducto nombre="x" semilla={s} />).container.firstChild)))
    expect(tonos.size).toBeGreaterThan(1)
  })

  it('si la imagen falla al cargar, cae a la ficha', () => {
    const { container } = render(<MiniaturaProducto nombre="Tornillo" imagenUrl="/roto.png" semilla="1" />)
    fireEvent.error(container.querySelector('img'))
    expect(container.querySelector('img')).toBeNull()
    expect(container.querySelector('.miniatura-producto svg')).not.toBeNull()
  })

  it('si después llega otra imagenUrl, vuelve a intentar con la nueva', () => {
    const { container, rerender } = render(<MiniaturaProducto imagenUrl="/roto.png" semilla="1" />)
    fireEvent.error(container.querySelector('img'))
    rerender(<MiniaturaProducto imagenUrl="/buena.png" semilla="1" />)
    expect(container.querySelector('img')).toHaveAttribute('src', '/buena.png')
  })

  it('el tamaño pone su clase y md es el de fábrica', () => {
    expect(render(<MiniaturaProducto nombre="x" semilla="1" />).container.firstChild).toHaveClass('miniatura-producto--md')
    expect(render(<MiniaturaProducto nombre="x" semilla="1" tamano="lg" />).container.firstChild).toHaveClass('miniatura-producto--lg')
  })
})
