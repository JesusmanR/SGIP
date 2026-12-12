import { useRef, useState } from 'react'
import Aviso from '../../componentes/comun/Aviso.jsx'
import Campo from '../../componentes/comun/Campo.jsx'
import '../../estilos/caja.css'
import Dialogo from './Dialogo.jsx'

/**
 * Cobrar una cotización en la caja. Sin cotización cargada muestra «Cargar cotización», que abre un
 * diálogo para escribir el número; con una cargada, su aviso (vigente o vencida, y las líneas que no
 * entraron) y «Quitar cotización». Qué hacer con el carrito lo decide la caja: `alCargar(numero)` devuelve
 * el texto del error o null si la cotización quedó cargada.
 */
export default function CargarCotizacion({ cotizacion, hayLineas, alCargar, alCancelar, alQuitar, quitando }) {
  const [abierto, setAbierto] = useState(false)
  const [numero, setNumero] = useState('')
  const [error, setError] = useState(null)
  const [cargando, setCargando] = useState(false)
  // Cada envío lleva su número: cerrar el diálogo lo invalida, y una respuesta tardía no hace nada.
  const intento = useRef(0)

  /** Abre el cuadro para escribir el número de cotización. */
  function abrir() {
    setNumero('')
    setError(null)
    setAbierto(true)
  }

  /** Cierra el cuadro y deja sin efecto una carga que aún esté en vuelo (sube el contador `intento`). */
  function cerrar() {
    intento.current += 1
    alCancelar?.()
    setCargando(false)
    setAbierto(false)
  }

  /** Carga la cotización: valida el número, la pide a la pantalla de la caja (`alCargar`) y muestra su error si lo hay; si responde tarde, se ignora. */
  async function enviar(evento) {
    evento.preventDefault()
    const texto = numero.trim()
    if (!texto) {
      setError('Escribe el número de la cotización.')
      return
    }
    const mio = ++intento.current
    setCargando(true)
    setError(null)
    const fallo = await alCargar(texto)
    if (mio !== intento.current) return
    setCargando(false)
    if (fallo) setError(fallo)
    else setAbierto(false)
  }

  return (
    <div className="caja-cotizacion">
      <div className="caja-acciones">
        {cotizacion ? (
          <button type="button" className="boton secundario" disabled={quitando} onClick={alQuitar}>Quitar cotización</button>
        ) : (
          <button type="button" className="boton secundario" disabled={hayLineas} onClick={abrir}>Cargar cotización</button>
        )}
        {!cotizacion && hayLineas && <span className="nota">Vacía el carrito para cargar una cotización.</span>}
      </div>
      <div aria-live="polite">
        {cotizacion && <Aviso tipo="info"><span>{cotizacion.texto}</span></Aviso>}
        {cotizacion?.avisos.map((texto) => <Aviso key={texto} tipo="aviso"><span>{texto}</span></Aviso>)}
      </div>

      {abierto && (
        <Dialogo titulo="Cargar cotización" alCerrar={cerrar}>
          <form onSubmit={enviar} noValidate>
            <Campo etiqueta="Número de la cotización" ayuda="Por ejemplo 12 o COT-00000012.">
              <input
                type="text" autoComplete="off" value={numero} maxLength={20}
                onChange={(e) => setNumero(e.target.value)}
              />
            </Campo>
            <div aria-live="polite">{error && <Aviso tipo="peligro"><span>{error}</span></Aviso>}</div>
            <div className="caja-acciones">
              <button type="submit" className="boton" disabled={cargando}>Cargar</button>
              <button type="button" className="boton secundario" onClick={cerrar}>Cancelar</button>
            </div>
          </form>
        </Dialogo>
      )}
    </div>
  )
}
