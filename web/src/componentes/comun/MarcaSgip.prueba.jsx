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

  it('cada variante conserva la clase de su sitio, que es la que le da el tamaño y la letra', () => {
    const clase = (variante) => render(<MarcaSgip variante={variante} />).container.firstChild
    expect(clase('menu')).toHaveClass('marca-sgip', 'marca')
    expect(clase('landing')).toHaveClass('marca-sgip', 'landing-marca')
    expect(clase('acceso')).toHaveClass('marca-sgip', 'acceso-logo')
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
