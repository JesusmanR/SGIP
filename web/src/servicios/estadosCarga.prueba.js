import { describe, expect, it } from 'vitest'
import { ESTADOS_CARGA, estadoDeCarga } from './estadosCarga.js'

describe('estados de una carga de precios', () => {
  it.each([
    ['CARGADA', 'Cargada, sin revisar', 'aviso'],
    ['VALIDADA', 'Validada, sin aplicar', 'aviso'],
    ['APLICADA', 'Aplicada', 'exito'],
    ['RECHAZADA', 'Descartada', 'apagado'],
  ])('%s se llama «%s» con tono %s', (estado, rotulo, tono) => {
    expect(ESTADOS_CARGA[estado]).toEqual({ rotulo, tono })
  })

  it('un estado desconocido se muestra tal cual, en tono neutro', () => {
    expect(estadoDeCarga('RARO')).toEqual({ rotulo: 'RARO', tono: 'neutro' })
  })
})
