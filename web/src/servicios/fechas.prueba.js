import { describe, expect, it } from 'vitest'

import { ahoraISO, estadoDeVigencia, fechaDia, hoyISO, sumarDias, textoDeVigencia } from './fechas.js'

describe('fechas de vigencia', () => {
  it('hoy es el día de Bogotá (UTC-5), sin importar la zona del navegador', () => {
    // 23:30 en Bogotá = 04:30 UTC del día siguiente: sigue siendo el día de Bogotá.
    expect(hoyISO(new Date(Date.UTC(2026, 10, 7, 4, 30)))).toBe('2026-11-06')
    // 00:05 en Bogotá = 05:05 UTC: ya es el día nuevo.
    expect(hoyISO(new Date(Date.UTC(2026, 10, 7, 5, 5)))).toBe('2026-11-07')
    // 04:59 UTC todavía es el día anterior; 05:00 UTC cruza la medianoche de Bogotá.
    expect(hoyISO(new Date(Date.UTC(2026, 0, 1, 4, 59)))).toBe('2025-12-31')
    expect(hoyISO(new Date(Date.UTC(2026, 0, 1, 5, 0)))).toBe('2026-01-01')
    // Medianoche UTC son las 7 de la noche del día anterior en Bogotá.
    expect(hoyISO(new Date(Date.UTC(2026, 10, 7, 0, 0)))).toBe('2026-11-06')
  })

  it('ahoraISO da fecha y hora de Bogotá', () => {
    expect(ahoraISO(new Date(Date.UTC(2026, 10, 7, 4, 30)))).toBe('2026-11-06T23:30')
    expect(ahoraISO(new Date(Date.UTC(2026, 10, 7, 5, 5)))).toBe('2026-11-07T00:05')
  })

  it('suma y resta días cruzando mes y año', () => {
    expect(sumarDias('2026-11-06', -1)).toBe('2026-11-05')
    expect(sumarDias('2026-03-01', -1)).toBe('2026-02-28')
    expect(sumarDias('2026-12-31', 1)).toBe('2027-01-01')
  })

  it('escribe el día sin correrlo por la zona horaria', () => {
    expect(fechaDia('2026-11-06')).toBe('6 nov 2026')
    expect(fechaDia('2026-01-01')).toBe('1 ene 2026')
    expect(fechaDia(null)).toBe('—')
    expect(fechaDia('no')).toBe('—')
  })

  it('dice si una regla rige, va a empezar o ya terminó', () => {
    expect(estadoDeVigencia({ vigente: true, vigenteDesde: '2026-01-01' }, '2026-11-06')).toBe('rige')
    expect(estadoDeVigencia({ vigente: false, vigenteDesde: '2026-12-01' }, '2026-11-06')).toBe('proxima')
    expect(estadoDeVigencia({ vigente: false, vigenteDesde: '2026-01-01' }, '2026-11-06')).toBe('cerrada')
  })

  it('escribe la vigencia con o sin fin', () => {
    expect(textoDeVigencia({ vigenteDesde: '2026-01-01', vigenteHasta: null })).toBe('Desde el 1 ene 2026')
    expect(textoDeVigencia({ vigenteDesde: '2026-01-01', vigenteHasta: '2026-06-30' }))
      .toBe('Del 1 ene 2026 al 30 jun 2026')
  })
})
