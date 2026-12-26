import { readFileSync } from 'node:fs'
import { render as pintar, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { describe, expect, it } from 'vitest'

import MarcaSgip from './MarcaSgip.jsx'

const NOMBRE = 'SGIP, ir a la página principal'
const render = (ui) => pintar(ui, { wrapper: MemoryRouter })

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

  it.each(['menu', 'acceso', 'landing'])('en %s la raíz es el propio enlace, sin envoltorios', (variante) => {
    const { container } = render(<MarcaSgip variante={variante} />)
    expect(container.firstChild.tagName).toBe('A')
    expect(container.firstChild).toBe(screen.getByRole('link', { name: NOMBRE }))
  })

  it('por defecto es un enlace a la página principal', () => {
    render(<MarcaSgip variante="acceso" />)
    expect(screen.getByRole('link', { name: NOMBRE })).toHaveAttribute('href', '/')
  })

  it('con destino #inicio es un ancla de la misma página', () => {
    render(<MarcaSgip variante="landing" destino="#inicio" />)
    expect(screen.getByRole('link', { name: NOMBRE })).toHaveAttribute('href', '#inicio')
  })

  it('solo lleva title cuando se lo dan', () => {
    render(<MarcaSgip variante="menu" />)
    expect(screen.getByRole('link', { name: NOMBRE })).not.toHaveAttribute('title')
    render(<MarcaSgip variante="menu" titulo={NOMBRE} />)
    expect(screen.getAllByRole('link', { name: NOMBRE })[1]).toHaveAttribute('title', NOMBRE)
  })

  it('en el menú el nombre es un rótulo más: se oculta a la vista con el menú plegado', () => {
    render(<MarcaSgip variante="menu" />)
    expect(screen.getByText('SGIP')).toHaveClass('menu-rotulo')
  })

  it('sobre el fondo oscuro usa el ícono de la app, la «S» clara sobre el cuadrado morado', () => {
    const { container } = render(<MarcaSgip variante="acceso" sobreOscuro />)
    expect(container.firstChild).toHaveClass('marca-sgip--sobre-oscuro')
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

  // Plegado el nombre está oculto: el cambio de color no se ve y hace falta un fondo.
  it('con el menú plegado, al pasar el puntero se pinta el fondo de los enlaces del menú', () => {
    const armazon = readFileSync('src/estilos/armazon.css', 'utf8').replace(/\/\*[\s\S]*?\*\//g, '')
    expect(armazon).toMatch(/\.menu-lateral\.plegado \.marca-sgip--menu:hover\s*\{[^}]*background:\s*var\(--menu-hover\)/)
    expect(armazon).toMatch(/\.menu-lateral\.plegado \.marca-sgip--menu\s*\{[^}]*width:\s*var\(--toque-minimo\)/)
  })

  it('como enlace no se subraya, hereda el color y tiene las esquinas de un control', () => {
    const c = cuerpo('.marca-sgip')
    expect(c).toMatch(/text-decoration:\s*none/)
    expect(c).toMatch(/color:\s*inherit/)
    expect(c).toMatch(/border-radius:\s*var\(--radio-control\)/)
  })

  it('en el acceso ocupa su renglón, como el párrafo de antes, sin que toda la fila sea enlace', () => {
    const c = cuerpo('.marca-sgip--acceso')
    expect(c).toMatch(/width:\s*fit-content/)
  })

  it('al pasar el puntero cambia el color del nombre, con un token', () => {
    expect(cuerpo('.marca-sgip:hover .marca-sgip__nombre')).toMatch(/color:\s*var\(--acento\)/)
    expect(cuerpo('.marca-sgip--sobre-oscuro:hover .marca-sgip__nombre')).toMatch(/color:\s*var\(--acento-claro\)/)
  })

  it('sobre el fondo oscuro el anillo de foco es del color que va sobre --chrome, sin el halo claro', () => {
    const c = cuerpo('.marca-sgip--sobre-oscuro:focus-visible')
    expect(c).toMatch(/outline-color:\s*var\(--sobre-chrome\)/)
    expect(c).toMatch(/box-shadow:\s*none/)
  })

  it('en el celular o con puntero táctil el enlace mide al menos 44 px', () => {
    expect(comun).toMatch(/@media \(max-width: 48rem\), \(pointer: coarse\)\s*\{[\s\S]*?\.marca-sgip\s*\{\s*min-height:\s*var\(--toque-minimo\)/)
  })
})
