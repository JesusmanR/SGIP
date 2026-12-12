import { describe, expect, it } from 'vitest'

import { saludoSegunHora } from './saludo.js'

// Bogotá es UTC-5: la hora de Bogotá `h:m` es `h+5:m` en UTC.
const aBogota = (h, m) => new Date(Date.UTC(2026, 11, 12, h + 5, m))

describe('saludoSegunHora', () => {
  it.each([
    [5, 0, 'Buenos días'],
    [11, 59, 'Buenos días'],
    [12, 0, 'Buenas tardes'],
    [18, 59, 'Buenas tardes'],
    [19, 0, 'Buenas noches'],
    [23, 30, 'Buenas noches'],
    [0, 0, 'Buenas noches'],
    [4, 59, 'Buenas noches'],
  ])('a las %i:%i dice «%s»', (h, m, esperado) => {
    expect(saludoSegunHora(aBogota(h, m), 'Ana')).toBe(`${esperado}, Ana`)
  })

  it('usa la hora de Bogotá y no la del equipo', () => {
    // 15:00 UTC son las 10:00 en Bogotá.
    expect(saludoSegunHora(new Date('2026-12-12T15:00:00Z'))).toBe('Buenos días')
    // 04:30 UTC son las 23:30 del día anterior en Bogotá.
    expect(saludoSegunHora(new Date('2026-12-12T04:30:00Z'))).toBe('Buenas noches')
  })

  it('usa solo el primer nombre', () => {
    expect(saludoSegunHora(aBogota(9, 0), 'Ana María Ruiz')).toBe('Buenos días, Ana')
    expect(saludoSegunHora(aBogota(9, 0), '  Ana  ')).toBe('Buenos días, Ana')
  })

  it('sin nombre no deja coma', () => {
    expect(saludoSegunHora(aBogota(14, 0))).toBe('Buenas tardes')
    expect(saludoSegunHora(aBogota(14, 0), '')).toBe('Buenas tardes')
    expect(saludoSegunHora(aBogota(14, 0), '   ')).toBe('Buenas tardes')
    expect(saludoSegunHora(aBogota(14, 0), null)).toBe('Buenas tardes')
  })
})
