import { describe, expect, it } from 'vitest'

import {
  costoEnPesos, diaCorto, fechaCorta, fraccionComoPorcentaje, haceCuanto, porcentaje,
} from './formato.js'

const DURO = String.fromCharCode(160)

describe('fechaCorta', () => {
  it('escribe día, mes de tres letras, año y hora, con el mismo mes que fechaDia', () => {
    expect(fechaCorta('2026-09-18T09:14:00')).toBe('18 sep 2026, 9:14 a. m.')
    expect(fechaCorta('2026-11-06T21:05:00')).toBe('6 nov 2026, 9:05 p. m.')
  })

  it('las doce de la noche y del mediodía no son las cero', () => {
    expect(fechaCorta('2026-01-01T00:07:00')).toBe('1 ene 2026, 12:07 a. m.')
    expect(fechaCorta('2026-01-01T12:00:00')).toBe('1 ene 2026, 12:00 p. m.')
  })

  it('sin fecha o con una que no es, dice «—»', () => {
    expect(fechaCorta(null)).toBe('—')
    expect(fechaCorta('no')).toBe('—')
  })
})

describe('diaCorto', () => {
  it('es el día del eje del gráfico con el mismo mes escrito', () => {
    expect(diaCorto('2026-09-08')).toBe('8 sep')
    expect(diaCorto('2026-12-31')).toBe('31 dic')
    expect(diaCorto(null)).toBe('')
  })
})

describe('porcentaje', () => {
  it('lleva dos decimales y el espacio duro antes del signo', () => {
    expect(porcentaje(20)).toBe(`20,00${DURO}%`)
    expect(porcentaje(33.333)).toBe(`33,33${DURO}%`)
    expect(porcentaje(-10)).toBe(`-10,00${DURO}%`)
  })

  it('el cero es un dato y lo ausente es «—»', () => {
    expect(porcentaje(0)).toBe(`0,00${DURO}%`)
    expect(porcentaje(null)).toBe('—')
    expect(porcentaje(undefined)).toBe('—')
    expect(porcentaje('abc')).toBe('—')
  })

  it('puede llevar otros decimales y el signo de las subidas', () => {
    expect(porcentaje(12.34, { decimales: 1 })).toBe(`12,3${DURO}%`)
    expect(porcentaje(12.34, { decimales: 1, conSigno: true })).toBe(`+12,3${DURO}%`)
    expect(porcentaje(-5, { decimales: 1, conSigno: true })).toBe(`-5,0${DURO}%`)
    expect(porcentaje(0, { decimales: 1, conSigno: true })).toBe(`0,0${DURO}%`)
  })
})

describe('fraccionComoPorcentaje', () => {
  it('pasa 0,19 a 19,00 % sin los ruidos de la coma flotante', () => {
    expect(fraccionComoPorcentaje(0.19)).toBe(`19,00${DURO}%`)
    expect(fraccionComoPorcentaje('0.0414')).toBe(`4,14${DURO}%`)
    expect(fraccionComoPorcentaje(0)).toBe(`0,00${DURO}%`)
  })
})

describe('costoEnPesos', () => {
  it('un costo entero va sin centavos', () => {
    expect(costoEnPesos(2520000)).toBe(`$${DURO}2.520.000`)
    expect(costoEnPesos('1500')).toBe(`$${DURO}1.500`)
  })

  it('un costo con centavos los conserva', () => {
    expect(costoEnPesos(1234.5)).toBe(`$${DURO}1.234,50`)
    expect(costoEnPesos('99.99')).toBe(`$${DURO}99,99`)
  })
})

describe('haceCuanto', () => {
  // «fecha» del servidor: LocalDateTime de Bogotá sin zona. Aquí «ahora» son las 10:00 del 12 dic en Bogotá.
  const ahora = new Date('2026-12-12T15:00:00Z')

  it('menos de un minuto es «Hace un momento» (también si el reloj va un poco atrasado)', () => {
    expect(haceCuanto('2026-12-12T09:59:30', ahora)).toBe('Hace un momento')
    expect(haceCuanto('2026-12-12T10:00:20', ahora)).toBe('Hace un momento')
  })

  it('minutos', () => {
    expect(haceCuanto('2026-12-12T09:48:00', ahora)).toBe('Hace 12 min')
    expect(haceCuanto('2026-12-12T09:59:00', ahora)).toBe('Hace 1 min')
  })

  it('horas del mismo día de Bogotá', () => {
    expect(haceCuanto('2026-12-12T07:00:00', ahora)).toBe('Hace 3 h')
    expect(haceCuanto('2026-12-12T09:00:00', ahora)).toBe('Hace 1 h')
  })

  it('el día anterior de Bogotá es «Ayer»', () => {
    expect(haceCuanto('2026-12-11T23:30:00', ahora)).toBe('Ayer')
    expect(haceCuanto('2026-12-11T00:00:00', ahora)).toBe('Ayer')
  })

  it('desde 2 días usa la fecha corta', () => {
    expect(haceCuanto('2026-12-10T09:14:00', ahora)).toBe(fechaCorta('2026-12-10T09:14:00'))
  })

  it('usa la hora de Bogotá: a las 00:10 una venta de las 23:50 son 20 min, no «Ayer»', () => {
    const pasadaMedianoche = new Date('2026-12-12T05:10:00Z') // 00:10 en Bogotá
    expect(haceCuanto('2026-12-11T23:50:00', pasadaMedianoche)).toBe('Hace 20 min')
  })

  it('sin fecha o con una fecha inválida da «—»', () => {
    expect(haceCuanto(null, ahora)).toBe('—')
    expect(haceCuanto('no es fecha', ahora)).toBe('—')
  })
})
