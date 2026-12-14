/**
 * El menú plegable es solo de escritorio: sus reglas viven dentro de `@media not all and (max-width: 48rem)`
 * (el celular sigue con el cajón), sin colores sueltos y sin animación con movimiento reducido.
 */
import { readFileSync } from 'node:fs'
import { describe, expect, it } from 'vitest'

const css = readFileSync('src/estilos/armazon.css', 'utf8').replace(/\/\*[\s\S]*?\*\//g, '')

function bloque(condicion) {
  const i = css.indexOf(`@media ${condicion}`)
  let nivel = 0
  for (let j = css.indexOf('{', i); j < css.length; j++) {
    if (css[j] === '{') nivel++
    else if (css[j] === '}' && --nivel === 0) return css.slice(css.indexOf('{', i) + 1, j)
  }
  return ''
}

describe('menú plegable (armazon.css)', () => {
  const escritorio = bloque('not all and (max-width: 48rem)')

  it('toda regla de «.plegado» y «.menu-plegado» está en la @media de escritorio', () => {
    expect(escritorio).toMatch(/\.menu-lateral\.plegado/)
    expect(escritorio).toMatch(/\.armazon\.menu-plegado\s*\{[^}]*var\(--ancho-menu-plegado\)/)
    const fuera = css.replace(escritorio, '')
    expect(fuera).not.toMatch(/\.plegado|\.menu-plegado\s*\{/)
  })

  it('el ancho plegado es 4,75 rem y el botón solo se ve en escritorio', () => {
    expect(css).toMatch(/--ancho-menu-plegado:\s*4\.75rem/)
    expect(css).toMatch(/\.menu-plegar\s*\{[^}]*display:\s*none/)
    expect(escritorio).toMatch(/\.menu-plegar\s*\{\s*display:\s*grid/)
  })

  it('los rótulos se ocultan a la vista, no con display:none', () => {
    const regla = /\.menu-lateral\.plegado \.menu-rotulo\s*\{([^}]*)\}/.exec(escritorio)?.[1] ?? ''
    expect(regla).toMatch(/clip-path:\s*inset\(50%\)/)
    expect(regla).not.toMatch(/display:\s*none|visibility:\s*hidden/)
  })

  it('sin movimiento reducido no hay transición del ancho', () => {
    expect(bloque('(prefers-reduced-motion: reduce)')).toMatch(/\.armazon[^{]*\{\s*transition:\s*none/)
  })

  it('no usa colores literales en las reglas nuevas', () => {
    expect(escritorio).not.toMatch(/#[0-9a-f]{3,8}\b|rgba?\(/i)
  })

  it('el riel plegado oculta la barra del nav (sigue desplazándose) y el menú abierto usa barra fina', () => {
    const plegado = /\.menu-lateral\.plegado nav\s*\{([^}]*)\}/.exec(escritorio)?.[1] ?? ''
    expect(plegado).toMatch(/scrollbar-width:\s*none/)
    expect(plegado).not.toMatch(/overflow(-y)?:\s*hidden/)
    expect(escritorio).toMatch(/\.menu-lateral\.plegado nav::-webkit-scrollbar\s*\{\s*display:\s*none/)
    const abierto = /\.menu-lateral nav\s*\{([^}]*)\}/.exec(css)?.[1] ?? ''
    expect(abierto).toMatch(/scrollbar-width:\s*thin/)
  })
})
