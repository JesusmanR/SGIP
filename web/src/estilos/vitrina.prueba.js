/** La cabecera de la vitrina y su contenido comparten el mismo ancho máximo, para alinear en escritorio. */
import { readFileSync } from 'node:fs'
import { describe, expect, it } from 'vitest'

const css = readFileSync('src/estilos/vitrina.css', 'utf8').replace(/\/\*[\s\S]*?\*\//g, '')
const regla = (selector) => css.match(new RegExp(`(?:^|\\n)\\s*${selector.replace('.', '\\.')}\\s*\\{([^}]*)\\}`))?.[1] ?? ''

describe('vitrina.css', () => {
  it('la cabecera y el contenido usan el mismo ancho máximo', () => {
    expect(regla('.vitrina-cabecera-interior')).toMatch(/max-width:\s*var\(--ancho-vitrina\)/)
    expect(regla('.vitrina-principal')).toMatch(/max-width:\s*var\(--ancho-vitrina\)/)
    expect(regla('.vitrina-cabecera-interior')).toMatch(/margin:\s*0 auto/)
  })

  it('la cabecera mide su ancho igual que el contenido: caja con borde y el mismo relleno lateral', () => {
    // Con el mismo max-width pero el relleno fuera de la caja, el nombre del negocio queda un relleno más a la izquierda.
    expect(regla('.vitrina-cabecera-interior')).toMatch(/box-sizing:\s*border-box/)
    expect(regla('.vitrina-cabecera-interior')).toMatch(/padding:\s*0 var\(--espacio-4\)/)
    expect(regla('.vitrina-principal')).toMatch(/padding:\s*var\(--espacio-4\)/)
    expect(regla('.vitrina-cabecera')).toMatch(/padding:\s*var\(--espacio-3\) 0;/)
  })
})
