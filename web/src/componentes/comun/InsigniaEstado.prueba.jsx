import { readFileSync } from 'node:fs'
import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'

import EstadoOrden from '../../paginas/compras/EstadoOrden.jsx'
import EstadoCotizacion from '../../paginas/cotizaciones/EstadoCotizacion.jsx'
import EstadoEmpresa from '../../paginas/plataforma-empresas/EstadoEmpresa.jsx'
import EstadoUsuario from '../../paginas/usuarios/EstadoUsuario.jsx'
import InsigniaEstado from './InsigniaEstado.jsx'

const TONOS = ['exito', 'aviso', 'info', 'neutro', 'peligro', 'apagado']

describe('InsigniaEstado', () => {
  it.each(TONOS)('insigniaPintaElTonoYElTexto: el tono %s da su clase y el texto visible', (tono) => {
    render(<InsigniaEstado tono={tono} title="ayuda">Texto {tono}</InsigniaEstado>)
    const el = screen.getByText(`Texto ${tono}`)
    expect(el).toHaveClass('insignia', `insignia--${tono}`)
    expect(el).toHaveAttribute('title', 'ayuda')
  })

  it('sin tono es neutro y sin bloque no lleva la clase de bloque', () => {
    render(<InsigniaEstado>Algo</InsigniaEstado>)
    expect(screen.getByText('Algo')).toHaveClass('insignia--neutro')
    expect(screen.getByText('Algo')).not.toHaveClass('insignia--bloque')
  })

  it('lleva un punto decorativo delante del texto y conserva el texto', () => {
    render(<InsigniaEstado tono="exito">Activo</InsigniaEstado>)
    const el = screen.getByText('Activo')
    const punto = el.querySelector('.insignia-punto')
    expect(punto).not.toBeNull()
    expect(punto).toHaveAttribute('aria-hidden', 'true')
    expect(el.firstChild).toBe(punto)
    expect(el).toHaveTextContent('Activo')
  })

  it('bloque agrega la clase de bloque', () => {
    render(<InsigniaEstado tono="aviso" bloque>Umbral</InsigniaEstado>)
    expect(screen.getByText('Umbral')).toHaveClass('insignia--aviso', 'insignia--bloque')
  })
})

describe('los tonos se definen una sola vez, con contraste de 4,5:1', () => {
  const tokens = readFileSync('src/estilos/tokens.css', 'utf8')
  const comun = readFileSync('src/estilos/comun.css', 'utf8').replace(/\/\*[\s\S]*?\*\//g, '')
  const valor = (v) => tokens.match(new RegExp(String.raw`${v}:\s*(#[0-9A-Fa-f]{6})`))[1]
  const luz = (hex) => {
    const c = [1, 3, 5].map((i) => parseInt(hex.slice(i, i + 2), 16) / 255)
      .map((x) => (x <= 0.03928 ? x / 12.92 : ((x + 0.055) / 1.055) ** 2.4))
    return 0.2126 * c[0] + 0.7152 * c[1] + 0.0722 * c[2]
  }
  const razon = (a, b) => {
    const [x, y] = [luz(a), luz(b)].sort((m, n) => n - m)
    return (x + 0.05) / (y + 0.05)
  }

  it.each(TONOS)('%s: una regla en comun.css y texto legible sobre su fondo', (tono) => {
    const reglas = [...comun.matchAll(new RegExp(String.raw`\.insignia--${tono}\s*\{([^}]*)\}`, 'g'))]
    expect(reglas).toHaveLength(1)
    const cuerpo = reglas[0][1]
    const fondo = cuerpo.match(/background:\s*var\((--[\w-]+)\)/)[1]
    const texto = cuerpo.match(/(?<![-\w])color:\s*var\((--[\w-]+)\)/)[1]
    expect(razon(valor(texto), valor(fondo))).toBeGreaterThanOrEqual(4.5)
  })

  it('el borde de apagado se distingue del fondo de la pantalla (3:1)', () => {
    const cuerpo = comun.match(new RegExp(String.raw`\.insignia--apagado\s*\{([^}]*)\}`))[1]
    const borde = cuerpo.match(/border:\s*1px solid var\((--[\w-]+)\)/)[1]
    expect(razon(valor(borde), valor('--lienzo'))).toBeGreaterThanOrEqual(3)
  })

  it('ninguna hoja de pantalla vuelve a definir colores de insignia', () => {
    for (const hoja of ['base', 'compras', 'cotizaciones', 'usuarios', 'plataforma-empresas', 'precios', 'impuestos', 'inventario']) {
      const css = readFileSync(`src/estilos/${hoja}.css`, 'utf8').replace(/\/\*[\s\S]*?\*\//g, '')
      expect(css, hoja).not.toMatch(/\.insignia[.\s{,]|\.estado-(abierta|parcial|recibida|anulada|usuario|empresa|regla|cuadre)|\.cotizacion-estado--/)
    }
  })
})

describe('cada dominio conserva su mapa estado a rótulo y tono', () => {
  it.each([
    ['ABIERTA', 'Pendiente', 'aviso'],
    ['PARCIAL', 'Recibida en parte', 'info'],
    ['RECIBIDA', 'Recibida', 'exito'],
    ['ANULADA', 'Anulada', 'peligro'],
  ])('orden %s', (estado, rotulo, tono) => {
    render(<EstadoOrden estado={estado} />)
    expect(screen.getByText(rotulo)).toHaveClass('insignia', `insignia--${tono}`)
  })

  it.each([
    ['VIGENTE', 'Vigente', 'exito'],
    ['VENCIDA', 'Vencida', 'apagado'],
    ['CONVERTIDA', 'Convertida', 'apagado'],
    ['ANULADA', 'Anulada', 'peligro'],
  ])('cotización %s', (estado, rotulo, tono) => {
    render(<EstadoCotizacion estado={estado} />)
    expect(screen.getByText(rotulo)).toHaveClass('insignia', `insignia--${tono}`)
  })

  it.each([
    ['PRUEBA', 'En prueba', 'aviso'],
    ['ACTIVA', 'Activa', 'exito'],
    ['DESACTIVADA', 'Desactivada', 'apagado'],
    ['RARO', 'RARO', 'apagado'],
  ])('empresa %s', (estado, rotulo, tono) => {
    render(<EstadoEmpresa estado={estado} />)
    expect(screen.getByText(rotulo)).toHaveClass('insignia', `insignia--${tono}`)
  })

  it('estadoUsuarioMuestraVariasInsignias: bloqueado y con cambio de clave pendiente se leen por texto', () => {
    render(<EstadoUsuario usuario={{ activo: true, bloqueado: true, cambioClaveRequerido: true }} />)
    expect(screen.getByText('Activo')).toHaveClass('insignia--exito')
    expect(screen.getByText('Bloqueado')).toHaveClass('insignia--peligro')
    expect(screen.getByText('Debe cambiar la contraseña')).toHaveClass('insignia--aviso')
  })

  it('usuario inactivo y sin otras condiciones: una sola insignia apagada', () => {
    render(<EstadoUsuario usuario={{ activo: false, bloqueado: false, cambioClaveRequerido: false }} />)
    expect(screen.getByText('Inactivo')).toHaveClass('insignia--apagado')
    expect(screen.queryByText('Bloqueado')).toBeNull()
  })
})
