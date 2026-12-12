import { render, screen, within } from '@testing-library/react'
import { createRef } from 'react'
import { describe, expect, it } from 'vitest'

import Avatar from './Avatar.jsx'
import ResumenCifras from './ResumenCifras.jsx'
import TarjetaSeccion from './TarjetaSeccion.jsx'

describe('TarjetaSeccion', () => {
  it('tarjetaSeccionReenviaRefYAtributosSinPerderNombreNiClase', () => {
    const ref = createRef()
    render(
      <TarjetaSeccion titulo="Datos" tabIndex={-1} ref={ref} className="extra" aria-labelledby="otro" data-x="1">x</TarjetaSeccion>,
    )
    const region = screen.getByRole('region', { name: 'Datos' })
    expect(ref.current).toBe(region)
    expect(region).toHaveAttribute('tabindex', '-1')
    expect(region).toHaveAttribute('data-x', '1')
    expect(region).toHaveClass('tarjeta-seccion', 'extra')
    region.focus()
    expect(region).toHaveFocus()
  })

  it('tarjetaSeccionNumeroOcultoYTituloEtiquetaLaSeccion', () => {
    render(<TarjetaSeccion numero="02" titulo="Productos" descripcion="Agrega lo que se vende"><p>cuerpo</p></TarjetaSeccion>)
    const region = screen.getByRole('region', { name: 'Productos' })
    expect(within(region).getByText('02')).toHaveAttribute('aria-hidden', 'true')
    expect(within(region).getByRole('heading', { level: 2, name: 'Productos' })).toBeInTheDocument()
    expect(within(region).getByText('Agrega lo que se vende')).toBeInTheDocument()
    expect(within(region).getByText('cuerpo')).toBeInTheDocument()
  })

  it('sin número no pinta el recuadro del número', () => {
    const { container } = render(<TarjetaSeccion titulo="Resumen">x</TarjetaSeccion>)
    expect(container.querySelector('.tarjeta-seccion-numero')).toBeNull()
  })

  it('tarjetaSeccionPintaAcciones', () => {
    render(<TarjetaSeccion titulo="Medios" acciones={<button>Nuevo medio</button>}>x</TarjetaSeccion>)
    expect(within(screen.getByRole('region', { name: 'Medios' })).getByRole('button', { name: 'Nuevo medio' })).toBeInTheDocument()
  })
})

describe('ResumenCifras', () => {
  it('resumenCifrasPintaRotuloValorYPie', () => {
    const { container } = render(<ResumenCifras etiqueta="Indicadores" cifras={[
      { rotulo: 'Agotadas', valor: '3', pie: 'Sin unidades', tono: 'peligro' },
      { rotulo: 'Referencias', valor: '10', pie: 'activas' },
      { rotulo: 'Sin pie', valor: '1' },
    ]} />)
    expect(screen.getByRole('region', { name: 'Indicadores' })).toBeInTheDocument()
    expect(container.querySelectorAll('.tarjeta.cifra')).toHaveLength(3)
    expect(screen.getByText('Agotadas')).toHaveClass('cifra-rotulo')
    expect(screen.getByText('3')).toHaveClass('cifra-valor', 'peligro-cifra')
    expect(screen.getByText('Sin unidades')).toHaveClass('cifra-pie')
    expect(screen.getByText('10').className).not.toMatch(/peligro-cifra|aviso-texto|exito/)
    expect(container.querySelectorAll('.cifra-pie')).toHaveLength(2)
  })

  it.each([['exito', 'exito'], ['aviso', 'aviso-texto'], ['peligro', 'peligro-cifra']])('el tono %s pone la clase %s', (tono, clase) => {
    render(<ResumenCifras cifras={[{ rotulo: 'R', valor: 'V', tono }]} />)
    expect(screen.getByText('V')).toHaveClass('cifra-valor', clase)
  })

  it('con icono dibuja la ficha svg dentro de un contenedor con la clase del tono', () => {
    const { container } = render(<ResumenCifras cifras={[{ rotulo: 'R', valor: '1', icono: 'box', tonoIcono: 'verde' }]} />)
    const ficha = container.querySelector('.cifra-icono')
    expect(ficha).toHaveClass('cifra-icono--verde')
    expect(ficha).toHaveAttribute('aria-hidden', 'true')
    expect(ficha.querySelector('svg')).not.toBeNull()
  })

  it('sin tonoIcono la ficha es morada, y el tono del valor no la cambia', () => {
    const { container } = render(<ResumenCifras cifras={[{ rotulo: 'R', valor: '1', icono: 'box', tono: 'peligro' }]} />)
    expect(container.querySelector('.cifra-icono')).toHaveClass('cifra-icono--morado')
    expect(screen.getByText('1')).toHaveClass('peligro-cifra')
  })

  it('un tonoIcono desconocido cae a morado', () => {
    const { container } = render(<ResumenCifras cifras={[{ rotulo: 'R', valor: '1', icono: 'box', tonoIcono: 'fucsia' }]} />)
    expect(container.querySelector('.cifra-icono')).toHaveClass('cifra-icono--morado')
  })

  it('sin icono no hay ficha', () => {
    const { container } = render(<ResumenCifras cifras={[{ rotulo: 'R', valor: '1' }]} />)
    expect(container.querySelector('.cifra-icono')).toBeNull()
  })

  it.each([['0'], [0]])('un valor en cero (%j) no se pinta con el color del tono', (valor) => {
    render(<ResumenCifras cifras={[{ rotulo: 'R', valor, tono: 'exito' }]} />)
    expect(screen.getByText('0').className).not.toMatch(/exito|aviso-texto|peligro-cifra/)
  })
})

describe('Avatar', () => {
  it.each([['Ana María Ruiz', 'AM'], ['Ferretería', 'FE'], ['  luis  ', 'LU'], ['x', 'X']])('avatarIniciales: %s da %s', (nombre, iniciales) => {
    render(<Avatar nombre={nombre} />)
    const el = screen.getByText(iniciales)
    expect(el).toHaveAttribute('aria-hidden', 'true')
    expect(el).toHaveClass('avatar')
  })
})
