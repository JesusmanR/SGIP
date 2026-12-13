import { describe, expect, it } from 'vitest'
import { PLANES } from './planes.js'

// La tabla del diseño «Planes y límites» (§1). El backend fija las mismas cifras en el enum Plan.
const TABLA = {
  EMPRENDE: { nombre: 'Emprende', usuarios: 2, productos: 1000 },
  CRECE: { nombre: 'Crece', usuarios: 5, productos: 5000 },
  PRO: { nombre: 'Pro', usuarios: 15, productos: null },
}

describe('planes de la landing y de Mi plan', () => {
  it('son tres, en orden, con el código del plan del servidor', () => {
    expect(PLANES.map((p) => p.codigo)).toEqual(['EMPRENDE', 'CRECE', 'PRO'])
  })

  it.each(Object.entries(TABLA))('%s: nombre, usuarios y productos coinciden con la tabla', (codigo, esperado) => {
    const plan = PLANES.find((p) => p.codigo === codigo)
    expect(plan.nombre).toBe(esperado.nombre)
    expect(plan.usuarios).toBe(esperado.usuarios)
    expect(plan.productos).toBe(esperado.productos)
  })

  it.each(Object.keys(TABLA))('%s: las características dicen las mismas cifras', (codigo) => {
    const plan = PLANES.find((p) => p.codigo === codigo)
    expect(plan.caracteristicas).toContain(`${plan.usuarios} usuarios`)
    const productos = plan.productos === null ? 'Productos ilimitados'
      : `Hasta ${new Intl.NumberFormat('es-CO').format(plan.productos)} productos`
    expect(plan.caracteristicas).toContain(productos)
  })
})
