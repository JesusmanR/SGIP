import { describe, expect, it } from 'vitest'
import { incluye, nombreDePlan, planMinimo } from './plan.js'

describe('servicios/plan', () => {
  it('nombreDePlan da el nombre legible', () => {
    expect(nombreDePlan('EMPRENDE')).toBe('Emprende')
    expect(nombreDePlan('CRECE')).toBe('Crece')
    expect(nombreDePlan('PRO')).toBe('Pro')
  })

  it('planMinimo: cuatro funciones desde Crece; las órdenes de compra y el catálogo QR solo Pro', () => {
    for (const f of ['IMPORTAR_PRECIOS', 'INFORMES', 'DOMICILIOS', 'ENCARGOS']) expect(planMinimo(f)).toBe('CRECE')
    expect(planMinimo('ORDENES_COMPRA')).toBe('PRO')
    expect(planMinimo('CATALOGO_QR')).toBe('PRO')
  })

  it('incluye mira las funciones del plan efectivo', () => {
    const miPlan = { funciones: ['INFORMES'] }
    expect(incluye(miPlan, 'INFORMES')).toBe(true)
    expect(incluye(miPlan, 'DOMICILIOS')).toBe(false)
  })

  it('sin miPlan (respuesta vieja o error) no se bloquea nada', () => {
    expect(incluye(null, 'DOMICILIOS')).toBe(true)
    expect(incluye(undefined, 'ORDENES_COMPRA')).toBe(true)
    expect(incluye({}, 'INFORMES')).toBe(true)
  })
})
