import { describe, expect, it, vi } from 'vitest'

import { cargarVentasPorMes, mesesHastaHoy } from './ventasPorMes.js'

// Mediodía en Bogotá (17:00 UTC) del día indicado.
const dia = (a, m, d) => new Date(Date.UTC(a, m - 1, d, 17))

describe('mesesHastaHoy', () => {
  it('da los últimos 6 meses, del más viejo al más nuevo, y el último termina hoy', () => {
    const meses = mesesHastaHoy(6, dia(2026, 12, 12))
    expect(meses.map((x) => x.clave)).toEqual(['2026-07', '2026-08', '2026-09', '2026-10', '2026-11', '2026-12'])
    expect(meses.map((x) => x.etiqueta)).toEqual(['jul', 'ago', 'sep', 'oct', 'nov', 'dic'])
    expect(meses[0]).toMatchObject({ desde: '2026-07-01', hasta: '2026-07-31' })
    expect(meses[5]).toMatchObject({ desde: '2026-12-01', hasta: '2026-12-12' })
  })

  it('el día 1 el mes actual va de hoy a hoy y febrero termina el último día real', () => {
    const meses = mesesHastaHoy(6, dia(2026, 3, 1))
    expect(meses[4]).toMatchObject({ clave: '2026-02', desde: '2026-02-01', hasta: '2026-02-28' })
    expect(meses[5]).toMatchObject({ clave: '2026-03', desde: '2026-03-01', hasta: '2026-03-01' })
  })

  it('en año bisiesto febrero termina el 29', () => {
    const meses = mesesHastaHoy(2, dia(2028, 3, 10))
    expect(meses[0]).toMatchObject({ clave: '2028-02', hasta: '2028-02-29' })
  })

  it('cruza el año', () => {
    const meses = mesesHastaHoy(6, dia(2027, 1, 5))
    expect(meses.map((x) => x.clave)).toEqual(['2026-08', '2026-09', '2026-10', '2026-11', '2026-12', '2027-01'])
    expect(meses[4]).toMatchObject({ desde: '2026-12-01', hasta: '2026-12-31' })
    expect(meses[5]).toMatchObject({ desde: '2027-01-01', hasta: '2027-01-05' })
  })

  it('usa el día de Bogotá y no el del equipo', () => {
    // 02:00 UTC del 1 de enero son las 21:00 del 31 de diciembre en Bogotá.
    const meses = mesesHastaHoy(1, new Date('2027-01-01T02:00:00Z'))
    expect(meses[0]).toMatchObject({ clave: '2026-12', hasta: '2026-12-31' })
  })
})

describe('cargarVentasPorMes', () => {
  it('pide 6 veces ventas-netas con el rango de cada mes y devuelve el neto en orden', async () => {
    const pedir = vi.fn(async (_nombre, filtros) => ({ totales: { neto: Number(filtros.desde.slice(5, 7)) * 100 } }))
    const serie = await cargarVentasPorMes(dia(2026, 12, 12), pedir)
    expect(pedir).toHaveBeenCalledTimes(6)
    expect(pedir).toHaveBeenNthCalledWith(1, 'ventas-netas', { desde: '2026-07-01', hasta: '2026-07-31', tamano: 1 })
    expect(pedir).toHaveBeenNthCalledWith(6, 'ventas-netas', { desde: '2026-12-01', hasta: '2026-12-12', tamano: 1 })
    expect(serie).toEqual([
      { clave: '2026-07', etiqueta: 'jul', neto: 700 },
      { clave: '2026-08', etiqueta: 'ago', neto: 800 },
      { clave: '2026-09', etiqueta: 'sep', neto: 900 },
      { clave: '2026-10', etiqueta: 'oct', neto: 1000 },
      { clave: '2026-11', etiqueta: 'nov', neto: 1100 },
      { clave: '2026-12', etiqueta: 'dic', neto: 1200 },
    ])
  })

  it('lanza las 6 llamadas en paralelo, sin esperar a la anterior', async () => {
    const pedir = vi.fn(() => new Promise(() => {}))
    cargarVentasPorMes(dia(2026, 12, 12), pedir)
    expect(pedir).toHaveBeenCalledTimes(6)
  })

  it('el neto llega como número aunque el servidor lo mande como texto o falte', async () => {
    const respuestas = [{ totales: { neto: '1500.50' } }, { totales: {} }, {}, { totales: { neto: 0 } }, { totales: { neto: -20 } }, { totales: { neto: 7 } }]
    let i = 0
    const serie = await cargarVentasPorMes(dia(2026, 12, 12), async () => respuestas[i++])
    expect(serie.map((x) => x.neto)).toEqual([1500.5, 0, 0, 0, -20, 7])
  })

  it('si una llamada falla, se rechaza', async () => {
    let i = 0
    const pedir = vi.fn(async () => {
      if (++i === 3) throw new Error('caído')
      return { totales: { neto: 1 } }
    })
    await expect(cargarVentasPorMes(dia(2026, 12, 12), pedir)).rejects.toThrow('caído')
  })
})
