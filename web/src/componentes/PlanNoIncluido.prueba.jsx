import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { describe, expect, it } from 'vitest'
import PlanNoIncluido from './PlanNoIncluido.jsx'

const ver = (props) => render(<MemoryRouter><PlanNoIncluido {...props} /></MemoryRouter>)

describe('PlanNoIncluido', () => {
  it('dice desde qué plan está disponible y lleva al administrador a Mi plan', () => {
    ver({ funcion: 'IMPORTAR_PRECIOS', rol: 'ADMINISTRADOR' })
    expect(screen.getByRole('heading', { name: 'Disponible en el plan Crece' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Ver planes' })).toHaveAttribute('href', '/mi-plan')
  })

  it('las órdenes de compra piden el plan Pro', () => {
    ver({ funcion: 'ORDENES_COMPRA', rol: 'ADMINISTRADOR' })
    expect(screen.getByRole('heading', { name: 'Disponible en el plan Pro' })).toBeInTheDocument()
  })

  it('el catálogo QR pide el plan Pro y explica qué hace', () => {
    ver({ funcion: 'CATALOGO_QR', rol: 'ADMINISTRADOR' })
    expect(screen.getByRole('heading', { name: 'Disponible en el plan Pro' })).toBeInTheDocument()
    expect(screen.getByText(/código qr/i)).toBeInTheDocument()
  })

  it('otro rol no ve «Ver planes»: se le pide hablar con su administrador', () => {
    ver({ funcion: 'INFORMES', rol: 'VENDEDOR' })
    expect(screen.queryByRole('link', { name: 'Ver planes' })).not.toBeInTheDocument()
    expect(screen.getByText('Pídele a tu administrador que mejore el plan.')).toBeInTheDocument()
  })

  it('no usa clases sin hoja de estilos', () => {
    const { container } = ver({ funcion: 'INFORMES', rol: 'ADMINISTRADOR' })
    expect(container.querySelector('.plan-no-incluido')).toBeNull()
  })
})
