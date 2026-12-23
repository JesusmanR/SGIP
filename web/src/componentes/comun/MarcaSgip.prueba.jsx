import { readFileSync } from 'node:fs'
import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'

import MarcaSgip from './MarcaSgip.jsx'

describe('MarcaSgip', () => {
  it.each(['menu', 'acceso', 'landing'])('en %s pinta la «S» decorativa y el nombre «SGIP» a la vista', (variante) => {
    const { container } = render(<MarcaSgip variante={variante} />)
    const s = container.querySelector('img[src="/marca/sgip-s.svg"]')
    expect(s).not.toBeNull()
    expect(s).toHaveAttribute('alt', '')
    expect(s).toHaveClass('marca-sgip__s')
    expect(screen.getByText('SGIP')).toBeVisible()
  })

  it.each(['menu', 'acceso', 'landing'])('la variante %s lleva su clase, que fija el tamaño de la «S»', (variante) => {
    const raiz = render(<MarcaSgip variante={variante} />).container.firstChild
    expect(raiz).toHaveClass('marca-sgip', `marca-sgip--${variante}`)
  })

  it('en el acceso es un párrafo, como el rótulo que reemplaza; en el menú y la landing va en línea', () => {
    expect(render(<MarcaSgip variante="acceso" />).container.firstChild.tagName).toBe('P')
    expect(render(<MarcaSgip variante="menu" />).container.firstChild.tagName).toBe('SPAN')
    expect(render(<MarcaSgip variante="landing" />).container.firstChild.tagName).toBe('SPAN')
  })

  it('en el menú el nombre es un rótulo más: se oculta a la vista con el menú plegado', () => {
    render(<MarcaSgip variante="menu" />)
    expect(screen.getByText('SGIP')).toHaveClass('menu-rotulo')
  })

  it('sobre el fondo oscuro usa el ícono de la app, la «S» clara sobre el cuadrado morado', () => {
    const { container } = render(<MarcaSgip variante="acceso" sobreOscuro />)
    expect(container.querySelector('img[src="/marca/sgip-s.svg"]')).toBeNull()
    const s = container.querySelector('img[src="/icono.svg"]')
    expect(s).toHaveAttribute('alt', '')
    expect(s).toHaveClass('marca-sgip__s')
    expect(screen.getByText('SGIP')).toBeVisible()
  })
})

describe('MarcaSgip en comun.css', () => {
  const comun = readFileSync('src/estilos/comun.css', 'utf8').replace(/\/\*[\s\S]*?\*\//g, '')
  const cuerpo = (selector) => comun.match(new RegExp(`${selector.replace(/[.]/g, '\\.')}\\s*\\{([^}]*)\\}`))?.[1] ?? ''

  // Ancho y alto fijos por clase: landing.css pone height:auto a sus imágenes, y la clase gana.
  it.each([['menu', 31], ['acceso', 40], ['landing', 32]])('en %s la «S» mide %i px de ancho y de alto', (variante, lado) => {
    const c = cuerpo(`.marca-sgip--${variante} .marca-sgip__s`)
    expect(c).toMatch(new RegExp(`width:\\s*${lado}px`))
    expect(c).toMatch(new RegExp(`height:\\s*${lado}px`))
  })

  it('la «S» no se encoge ni pinta fondo, y la separa del nombre un token de espacio', () => {
    expect(cuerpo('.marca-sgip__s')).toMatch(/flex:\s*none/)
    expect(comun).not.toMatch(/marca-sgip[^{]*\{[^}]*background/)
    expect(cuerpo('.marca-sgip')).toMatch(/gap:\s*var\(--espacio-2\)/)
  })
})
