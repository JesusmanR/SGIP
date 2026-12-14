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
})
