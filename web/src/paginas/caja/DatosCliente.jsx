import { useId, useState } from 'react'
import Aviso from '../../componentes/comun/Aviso.jsx'
import FormularioCliente, { TIPOS_DOCUMENTO } from '../../componentes/clientes/FormularioCliente.jsx'
import Icono from '../../componentes/comun/Icono.jsx'
import Campo from '../../componentes/comun/Campo.jsx'
import TarjetaSeccion from '../../componentes/comun/TarjetaSeccion.jsx'
import { actualizarCliente, clientePorIdentificacion, crearCliente } from '../../servicios/api/caja.js'
import { useMiPlan } from '../../hooks/useMiPlan.js'
import { incluye, nombreDePlan, planMinimo } from '../../servicios/plan.js'
import '../../estilos/caja.css'
import { domicilioVacio } from './venta.js'

/** Campos de entrega de un domicilio (teléfono, dirección, ciudad, quién recibe, contra entrega). */
function DatosDeDomicilio({ domicilio, cliente, alCambiar }) {
  const cambiar = (campo) => (e) => alCambiar({ ...domicilio, [campo]: e.target.value })
  return (
    <div className="caja-domicilio">
      {!cliente && <p className="nota">Sin factura: se entrega a nombre de quien recibe.</p>}
      <div className="rejilla">
        <Campo etiqueta="Teléfono">
          <input type="text" inputMode="tel" value={domicilio.telefono} onChange={cambiar('telefono')} maxLength={20} autoComplete="off" />
        </Campo>
        <Campo etiqueta="Dirección">
          <input type="text" value={domicilio.direccion} onChange={cambiar('direccion')} maxLength={200} autoComplete="off" />
        </Campo>
        <Campo etiqueta="Ciudad">
          <input type="text" value={domicilio.ciudad} onChange={cambiar('ciudad')} maxLength={80} autoComplete="off" />
        </Campo>
        <Campo etiqueta="¿Quién recibe?">
          <input type="text" value={domicilio.recibe} onChange={cambiar('recibe')} maxLength={120} autoComplete="off" />
        </Campo>
      </div>
      <label className="casilla">
        <input
          type="checkbox" checked={domicilio.contraEntrega}
          onChange={(e) => alCambiar({ ...domicilio, contraEntrega: e.target.checked })}
        />
        ¿Paga contra entrega?
      </label>
    </div>
  )
}

/**
 * El cliente de la venta y, si hace falta, su domicilio. «Consumidor final» es lo
 * normal y está siempre a la vista; identificar a alguien pide su documento y, si
 * no existe, nombre, correo y su autorización para tratar los datos.
 * Todo esto vive solo en el estado de la pantalla.
 */
export default function DatosCliente({
  cliente, alCambiarCliente, domicilio, alCambiarDomicilio, conDomicilio = true, descripcion, bloqueadoPor, numero = '01',
  seccionRef,
}) {
  const idMotivoPlan = useId()
  const domicilioDelPlan = incluye(useMiPlan(), 'DOMICILIOS')
  // `modo` es la fase del cuadro: resumen | buscar | encontrado | nuevo | corregir.
  const [modo, setModo] = useState('resumen') // resumen | buscar | encontrado | nuevo | corregir
  const [tipo, setTipo] = useState('CC')
  const [identificacion, setIdentificacion] = useState('')
  const [encontrado, setEncontrado] = useState(null)
  const [buscando, setBuscando] = useState(false)
  const [fallo, setFallo] = useState(null)

  /** Busca al cliente por tipo y número de documento: si existe, lo ofrece; si no, abre el alta (`nuevo`). */
  async function buscar(evento) {
    evento.preventDefault()
    const numero = identificacion.trim()
    if (!numero) {
      setFallo('Escribe el número de identificación.')
      return
    }
    setBuscando(true)
    setFallo(null)
    try {
      const existente = await clientePorIdentificacion(tipo, numero)
      setEncontrado(existente)
      setModo(existente ? 'encontrado' : 'nuevo')
    } catch (error) {
      setFallo(error.message || 'No se pudo buscar el cliente.')
    } finally {
      setBuscando(false)
    }
  }

  /** Pone a ese cliente en la venta y vuelve al resumen. */
  function usar(c) {
    alCambiarCliente(c)
    setModo('resumen')
    setIdentificacion('')
  }

  /**
   * Vende sin cliente identificado (consumidor final). Si el domicilio está abierto, se quitan el teléfono,
   * la dirección y la ciudad que se copiaron de la ficha anterior; lo escrito a mano se queda.
   */
  function irAConsumidorFinal() {
    if (domicilio && cliente) {
      const sinFicha = { ...domicilio }
      for (const campo of ['telefono', 'direccion', 'ciudad']) {
        if (sinFicha[campo] === (cliente[campo] ?? '')) sinFicha[campo] = ''
      }
      alCambiarDomicilio(sinFicha)
    }
    alCambiarCliente(null)
    setModo('resumen')
    setFallo(null)
  }

  /** Activa o desactiva el domicilio; al activarlo se precarga con los datos del cliente. */
  function alternarDomicilio(activo) {
    alCambiarDomicilio(activo ? domicilioVacio(cliente) : null)
  }

  return (
    <TarjetaSeccion
      numero={numero} titulo="Cliente" descripcion={descripcion ?? 'Elige quién compra y, si va a domicilio, a dónde se lleva.'}
      ref={seccionRef} tabIndex={seccionRef ? -1 : undefined}
    >
      <div className="caja-acciones" role="group" aria-label="Quién compra">
        <button type="button" className="boton secundario caja-opcion" aria-pressed={!cliente && modo === 'resumen'} onClick={irAConsumidorFinal} disabled={Boolean(bloqueadoPor)}>
          Consumidor final
        </button>
        <button
          type="button" className="boton secundario caja-opcion" aria-pressed={Boolean(cliente) || modo !== 'resumen'} disabled={Boolean(bloqueadoPor)}
          onClick={() => { setModo('buscar'); setFallo(null) }}
        >
          Identificar cliente
        </button>
      </div>

      {bloqueadoPor && <p className="nota">{bloqueadoPor}</p>}

      {cliente && modo === 'resumen' && (
        <p className="caja-cliente-actual">
          <strong>{cliente.nombre}</strong>
          <span className="sub-linea">{[cliente.tipoDocumento, cliente.identificacion].filter(Boolean).join(' ')}</span>
        </p>
      )}

      {modo === 'buscar' && (
        <form onSubmit={buscar} noValidate className="caja-formulario-cliente">
          <div className="rejilla">
            <Campo etiqueta="Tipo de documento">
              <select value={tipo} onChange={(e) => setTipo(e.target.value)}>
                {TIPOS_DOCUMENTO.map(([v, texto]) => <option key={v} value={v}>{texto}</option>)}
              </select>
            </Campo>
            <Campo etiqueta="Identificación">
              <input type="text" inputMode="numeric" value={identificacion} onChange={(e) => setIdentificacion(e.target.value)} maxLength={20} autoComplete="off" />
            </Campo>
          </div>
          {fallo && <Aviso tipo="peligro">{fallo}</Aviso>}
          <div className="caja-acciones">
            <button type="submit" className="boton" disabled={buscando}>Buscar cliente</button>
            <button type="button" className="boton secundario" onClick={() => setModo('resumen')}>Cancelar</button>
          </div>
        </form>
      )}

      {modo === 'encontrado' && encontrado && (
        <div className="caja-cliente-encontrado">
          <p className="caja-cliente-actual">
            <strong>{encontrado.nombre}</strong>
            <span className="sub-linea">{encontrado.tipoDocumento} {encontrado.identificacion}</span>
            <span className="sub-linea">{encontrado.correo}</span>
          </p>
          <div className="caja-acciones">
            <button type="button" className="boton" onClick={() => usar(encontrado)}>Usar este cliente</button>
            <button type="button" className="boton secundario" onClick={() => setModo('corregir')}>Corregir datos</button>
          </div>
        </div>
      )}

      {modo === 'nuevo' && (
        <FormularioCliente
          inicial={{ tipoDocumento: tipo, identificacion: identificacion.trim() }}
          titulo="Cliente nuevo" textoGuardar="Guardar cliente" alCancelar={() => setModo('resumen')}
          alGuardar={async (cuerpo) => usar(await crearCliente(cuerpo))}
        />
      )}

      {modo === 'corregir' && encontrado && (
        <FormularioCliente
          inicial={encontrado} titulo="Corregir datos del cliente" textoGuardar="Guardar cambios"
          alCancelar={() => setModo('encontrado')}
          alGuardar={async (cuerpo) => usar(await actualizarCliente(encontrado.id, cuerpo))}
        />
      )}

      {conDomicilio && (
        <>
          <label className="casilla caja-casilla-domicilio">
            <input
              type="checkbox" checked={Boolean(domicilio)} disabled={!domicilioDelPlan && !domicilio}
              aria-describedby={domicilioDelPlan ? undefined : idMotivoPlan}
              onChange={(e) => alternarDomicilio(e.target.checked)}
            />
            Domicilio
          </label>
          {!domicilioDelPlan && (
            <span className="caja-domicilio-plan" id={idMotivoPlan}><Icono nombre="lock" tamano={14} /> Disponible en el plan {nombreDePlan(planMinimo('DOMICILIOS'))}</span>
          )}
          {domicilio && <DatosDeDomicilio domicilio={domicilio} cliente={cliente} alCambiar={alCambiarDomicilio} />}
        </>
      )}
    </TarjetaSeccion>
  )
}
