import { useState } from 'react'
import { Link } from 'react-router'
import EncabezadoPagina from '../../componentes/comun/EncabezadoPagina.jsx'
import Aviso from '../../componentes/comun/Aviso.jsx'
import Campo from '../../componentes/comun/Campo.jsx'
import EstadoCarga from '../../componentes/comun/EstadoCarga.jsx'
import EstadoError from '../../componentes/comun/EstadoError.jsx'
import EstadoSinPermiso from '../../componentes/comun/EstadoSinPermiso.jsx'
import TarjetaSeccion from '../../componentes/comun/TarjetaSeccion.jsx'
import { useDatos } from '../../hooks/useDatos.js'
import { cerrarTurno, resumenDelTurno } from '../../servicios/api/caja.js'
import { PESOS } from '../../servicios/formato.js'
import '../../estilos/caja.css'
import { nombreDeMedio, textoDeDiferencia } from './formatoCaja.js'

const ENTERO = /^\d{1,12}$/

function Fila({ rotulo, valor }) {
  return <div><dt>{rotulo}</dt><dd className="cifra">{PESOS.format(valor)}</dd></div>
}

/** Los totales del turno: el cajón y lo cobrado por cada medio de pago. */
/** Resumen de lo que debería haber: base, ventas por medio de pago y efectivo esperado en el cajón. */
function ResumenDelTurno({ turno }) {
  const medios = Object.entries(turno.porMedio ?? {})
  return (
    <TarjetaSeccion numero="01" titulo="Resumen del turno" descripcion="Lo que el sistema espera encontrar al cerrar.">
      <dl className="caja-desglose">
        <Fila rotulo="Base de efectivo" valor={turno.baseEfectivo} />
        <Fila rotulo="Efectivo esperado" valor={turno.efectivoEsperado} />
      </dl>
      <h3 className="caja-subtitulo-lista">Cobrado por medio de pago</h3>
      {medios.length === 0
        ? <p className="nota">En este turno no se cobró nada.</p>
        : (
          <dl className="caja-desglose">
            {medios.map(([tipo, monto]) => <Fila key={tipo} rotulo={nombreDeMedio(tipo)} valor={monto} />)}
          </dl>
        )}
    </TarjetaSeccion>
  )
}

/** Pantalla final tras cerrar: efectivo contado, diferencia y observación. */
function Cerrado({ turno }) {
  return (
    <TarjetaSeccion titulo="Turno cerrado" className="caja-cerrado">
      <dl className="caja-desglose">
        <Fila rotulo="Efectivo esperado" valor={turno.efectivoEsperado} />
        <Fila rotulo="Efectivo contado" valor={turno.efectivoContado} />
      </dl>
      <p className="caja-diferencia" role="status">{textoDeDiferencia(turno.diferencia, { cuadra: 'El efectivo cuadra' })}</p>
      {turno.observacion && <p className="nota">Observación: {turno.observacion}</p>}
      <Link to="/caja" className="boton enlace-boton">Volver a la caja</Link>
    </TarjetaSeccion>
  )
}

/**
 * Cerrar el turno (RF-45): el cajero cuenta el efectivo del cajón y el sistema le dice cuánto
 * sobra o falta frente a lo que esperaba. Si hay diferencia, explicarla es obligatorio.
 */
export default function CierreTurno() {
  const turno = useDatos(() => resumenDelTurno())
  const [contado, setContado] = useState('')
  const [observacion, setObservacion] = useState('')
  const [motivoContado, setMotivoContado] = useState(null)
  const [motivoObservacion, setMotivoObservacion] = useState(null)
  const [fallo, setFallo] = useState(null)
  const [enviando, setEnviando] = useState(false)
  const [cerrado, setCerrado] = useState(null)

  const resumen = turno.datos
  const valido = ENTERO.test(contado.trim())
  // Diferencia entre lo contado y lo esperado (positiva sobra, negativa falta); con diferencia, la observación es obligatoria.
  const diferencia = resumen && valido ? Number(contado.trim()) - Number(resumen.efectivoEsperado) : null

  /** Cierra el turno: 1. valida el efectivo contado, 2. exige explicación si hay diferencia, 3. manda el cierre y muestra el resultado. */
  async function enviar(evento) {
    evento.preventDefault()
    setFallo(null)
    const texto = contado.trim()
    if (texto === '') return setMotivoContado('Escribe el efectivo que contaste; si no hay, escribe 0.')
    if (!ENTERO.test(texto)) return setMotivoContado('Escribe el efectivo contado en pesos enteros, sin puntos ni comas.')
    setMotivoContado(null)
    if (diferencia !== 0 && observacion.trim() === '') {
      return setMotivoObservacion('Explica la diferencia: por qué sobra o falta efectivo.')
    }
    setMotivoObservacion(null)
    setEnviando(true)
    try {
      setCerrado(await cerrarTurno({ efectivoContado: Number(texto), observacion: observacion.trim() || null }))
    } catch (error) {
      setFallo(error.message || 'No se pudo cerrar el turno.')
      setEnviando(false)
    }
  }

  // Qué mostrar: cierre hecho, cargando, sin permiso, sin turno abierto, error o el formulario de cierre.
  let cuerpo
  if (cerrado) cuerpo = <Cerrado turno={cerrado} />
  else if (turno.cargando) cuerpo = <EstadoCarga />
  else if (turno.sinPermiso) cuerpo = <EstadoSinPermiso />
  // Un 404 o un resumen vacío (204) quieren decir lo mismo: no hay turno abierto.
  else if (turno.error?.estado === 404 || (!turno.error && !resumen)) {
    cuerpo = (
      <>
        <Aviso tipo="aviso">No hay un turno abierto. Ábrelo desde la caja para poder venderle.</Aviso>
        <Link to="/caja" className="boton enlace-boton">Volver a la caja</Link>
      </>
    )
  } else if (turno.error) cuerpo = <EstadoError error={turno.error} alReintentar={turno.recargar} />
  else {
    cuerpo = (
      <div className="caja-secciones">
        <ResumenDelTurno turno={resumen} />
        <TarjetaSeccion numero="02" titulo="Cuenta el efectivo" descripcion="Cuenta lo que hay en el cajón, con la base incluida.">
          {fallo && <Aviso tipo="peligro">{fallo}</Aviso>}
          <form onSubmit={enviar} noValidate>
            <Campo etiqueta="Efectivo contado" motivo={motivoContado ?? undefined}>
              <input type="text" inputMode="numeric" autoComplete="off" value={contado} onChange={(e) => setContado(e.target.value)} />
            </Campo>
            <p className="caja-diferencia" role="status" aria-label="Diferencia">
              {diferencia === null ? '' : textoDeDiferencia(diferencia, { cuadra: 'El efectivo cuadra' })}
            </p>
            <Campo
              etiqueta="Observación" motivo={motivoObservacion ?? undefined}
              ayuda={`${diferencia ? 'Obligatoria cuando hay diferencia.' : 'Opcional si el efectivo cuadra.'} Hasta 200 caracteres.`}
            >
              <textarea rows={3} maxLength={200} value={observacion} onChange={(e) => setObservacion(e.target.value)} />
            </Campo>
            <div className="caja-acciones">
              <button type="submit" className="boton" disabled={enviando}>{enviando ? 'Cerrando…' : 'Cerrar turno'}</button>
              <Link to="/caja" className="boton secundario enlace-boton">Cancelar</Link>
            </div>
          </form>
        </TarjetaSeccion>
      </div>
    )
  }

  return (
    <div className="contenido seccion-caja caja-angosta" aria-busy={turno.cargando || undefined}>
      <EncabezadoPagina
        etiqueta="Caja"
        titulo="Cerrar turno"
        subtitulo={resumen?.cajero ? `Turno de ${resumen.cajero}` : 'Cuenta el efectivo y cierra el turno.'}
      />
      {cuerpo}
    </div>
  )
}
