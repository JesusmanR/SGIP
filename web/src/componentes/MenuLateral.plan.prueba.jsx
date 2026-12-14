import { readFileSync } from 'node:fs'
import { render, screen, within } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('../servicios/api.js', () => ({ api: { empresa: vi.fn() } }))
vi.mock('../servicios/logo.js', () => ({ obtenerLogo: vi.fn(async () => null) }))

import MenuLateral from './MenuLateral.jsx'
import { api } from '../servicios/api.js'
import { vaciarEmpresaActual } from '../servicios/empresaActual.js'
import { guardarSesion } from '../servicios/sesion.js'

const EMPRESA = { nombreComercial: 'Tienda', razonSocial: 'Tienda S.A.S.', logoUrl: null, plan: null }
const PLAN = (actual, funciones) => ({ miPlan: { actual, efectivo: actual, enPrueba: false, funciones } })
const EMPRENDE_Y_CRECE = { ...EMPRESA, ...PLAN('CRECE', ['INFORMES', 'DOMICILIOS', 'ENCARGOS']) }
const TODAS = ['IMPORTAR_PRECIOS', 'INFORMES', 'DOMICILIOS', 'ENCARGOS', 'ORDENES_COMPRA', 'CATALOGO_QR']

function dibujar(rol = 'ADMINISTRADOR', props = {}) {
  guardarSesion({ usuarioId: 1, nombre: 'Ana', rol })
  return render(
    <MemoryRouter><MenuLateral id="m" rol={rol} abierto nombre="Ana" alSalir={() => {}} {...props} /></MemoryRouter>,
  )
}

beforeEach(() => {
  sessionStorage.clear()
  vaciarEmpresaActual()
  api.empresa.mockReset()
})

describe('menú lateral y el plan', () => {
  it('con plan Emprende las secciones no incluidas llevan candado y «no incluida en tu plan»', async () => {
    api.empresa.mockResolvedValue({ ...EMPRESA, ...PLAN('EMPRENDE', []) })
    dibujar()
    expect(await screen.findByRole('link', { name: /importar precios.*no incluida en tu plan/i })).toBeInTheDocument()
    for (const n of [/informes/, /domicilios/, /encargos/, /órdenes de compra/]) {
      expect(screen.getByRole('link', { name: new RegExp(`${n.source}.*no incluida en tu plan`, 'i') })).toBeInTheDocument()
    }
    // Lo que no depende del plan no lleva candado.
    expect(screen.getByRole('link', { name: 'Catálogo' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Mi plan' })).toBeInTheDocument()
  })

  it('con Pro no hay ningún candado', async () => {
    api.empresa.mockResolvedValue({ ...EMPRESA, ...PLAN('PRO', TODAS) })
    dibujar()
    await screen.findByRole('link', { name: 'Importar precios' })
    expect(screen.queryByText(/no incluida en tu plan/i)).not.toBeInTheDocument()
  })

  it('sin miPlan (respuesta vieja) no hay candados', async () => {
    api.empresa.mockResolvedValue(EMPRESA)
    dibujar()
    await screen.findByRole('link', { name: 'Importar precios' })
    expect(screen.queryByText(/no incluida en tu plan/i)).not.toBeInTheDocument()
  })

  it('si falla la petición de la empresa no hay candados', async () => {
    api.empresa.mockRejectedValue(new Error('caído'))
    dibujar()
    await screen.findByRole('link', { name: 'Importar precios' })
    expect(screen.queryByText(/no incluida en tu plan/i)).not.toBeInTheDocument()
  })

  it('el rol manda primero: un vendedor no ve Importar ni Informes aunque falten en el plan', async () => {
    api.empresa.mockResolvedValue({ ...EMPRESA, ...PLAN('EMPRENDE', []) })
    dibujar('VENDEDOR')
    expect(await screen.findByRole('link', { name: /domicilios.*no incluida en tu plan/i })).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: /importar/i })).not.toBeInTheDocument()
    expect(screen.queryByRole('link', { name: /informes/i })).not.toBeInTheDocument()
  })

  it('plegado, el candado sigue en el enlace de lo no incluido (y solo ahí) y el lector oye el aviso', async () => {
    api.empresa.mockResolvedValue({ ...EMPRENDE_Y_CRECE })
    dibujar('ADMINISTRADOR', { plegado: true })
    const importar = await screen.findByRole('link', { name: /importar precios.*no incluida en tu plan/i })
    expect(importar.querySelector('svg.menu-candado')).toHaveAttribute('aria-hidden', 'true')
    const informes = screen.getByRole('link', { name: /^informes/i })
    expect(informes.querySelector('.menu-candado')).toBeNull()
    expect(within(importar).getByText('no incluida en tu plan')).toBeInTheDocument()
  })

  it('plegado, el candado se superpone al ícono: el CSS no lo oculta', () => {
    const css = readFileSync('src/estilos/armazon.css', 'utf8').replace(/\/\*[\s\S]*?\*\//g, '')
    expect(css).not.toMatch(/\.plegado[^{]*\.menu-candado[^{]*\{[^}]*display:\s*none/)
    expect(css).toMatch(/\.plegado[^{]*\.menu-candado[^{]*\{[^}]*position:\s*absolute/)
  })
})
