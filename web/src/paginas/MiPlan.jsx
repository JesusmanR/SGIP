import { useEffect, useRef, useState } from 'react'
import Aviso from '../componentes/comun/Aviso.jsx'
import EncabezadoPagina from '../componentes/comun/EncabezadoPagina.jsx'
import EstadoCarga from '../componentes/comun/EstadoCarga.jsx'
import EstadoError from '../componentes/comun/EstadoError.jsx'
import EstadoVacio from '../componentes/comun/EstadoVacio.jsx'
import Icono from '../componentes/comun/Icono.jsx'
import InsigniaEstado from '../componentes/comun/InsigniaEstado.jsx'
import TarjetaSeccion from '../componentes/comun/TarjetaSeccion.jsx'
import { useDatos } from '../hooks/useDatos.js'
import { useEmpresaActual } from '../hooks/useEmpresaActual.js'
import { PLANES } from '../landing/planes.js'
import { api } from '../servicios/api.js'
import { apiPrueba } from '../servicios/api/prueba.js'
import { invalidarEmpresaActual } from '../servicios/empresaActual.js'
import { ahoraISO, fechaDia } from '../servicios/fechas.js'
import { NUMERO, PESOS } from '../servicios/formato.js'
import { nombreDePlan } from '../servicios/plan.js'
import { leerSesion } from '../servicios/sesion.js'
import '../estilos/mi-plan.css'

/** El servidor manda la hora de Bogotá (con o sin desplazamiento): el día son sus diez primeros caracteres. */
const diaDe = (iso) => fechaDia(typeof iso === 'string' ? iso.slice(0, 10) : null)

// En prueba, vigente o vencida, el negocio aún no ha contratado nada: elige plan. Ya activo, pide otro.
const SOLICITAR = {
  boton: 'Solicitar este plan',
  insignia: 'Plan solicitado',
  descripcion: 'Pide el plan que necesitas. Lo activamos cuando lo confirmemos; mientras tanto sigues con el actual.',
  pedido: (plan, en) => `Solicitaste el plan ${nombreDePlan(plan)} el ${diaDe(en)}. Quedará activo cuando lo confirmemos.`,
}
const ELEGIR = {
  boton: 'Elegir este plan',
  insignia: 'Plan elegido',
  descripcion: 'Elige el plan con el que quieres seguir. Puedes cambiarlo hasta que lo activemos.',
  pedido: (plan, en) => `Elegiste el plan ${nombreDePlan(plan)} el ${diaDe(en)}. Te escribiremos para el pago y activarlo.`,
}

/**
 * Mientras dura la prueba gratuita la empresa tiene todo el plan Pro; la fecha de fin la da el estado de la prueba.
 * Invita a elegir solo si falta: con un plan ya elegido no lo repite.
 */
function AvisoDePrueba({ actual, porElegir, elegido }) {
  const { datos } = useDatos(() => apiPrueba.estado(), [])
  const hasta = datos?.venceEn ? diaDe(datos.venceEn) : null
  if (porElegir) {
    return (
      <Aviso tipo="info">
        Tienes todo el plan Pro {hasta ? `hasta el ${hasta}` : 'durante tu prueba gratuita'}.
        {!elegido && ' Elige con cuál quieres seguir.'}
      </Aviso>
    )
  }
  return (
    <Aviso tipo="info">
      {hasta ? `Tienes todo el plan Pro hasta ${hasta}.` : 'Tienes todo el plan Pro durante tu prueba gratuita.'}
      {' '}Al terminar, tu plan será {nombreDePlan(actual)}.
    </Aviso>
  )
}

/** Una de las tres tarjetas: lo que incluye el plan y, si no es el actual, el botón para pedirlo o elegirlo. */
function TarjetaDePlan({ plan, actual, solicitado, textos, enviando, alSolicitar }) {
  const esActual = plan.codigo === actual
  const esSolicitado = plan.codigo === solicitado
  return (
    <article
      className={`mi-plan-tarjeta${esActual ? ' mi-plan-tarjeta--actual' : ''}`}
      aria-label={`Plan ${plan.nombre}`}
    >
      <h3>{plan.nombre}</h3>
      <p className="mi-plan-precio">
        <span className="mi-plan-precio-valor">{PESOS.format(plan.precio)}</span> al mes, sin IVA
      </p>
      <p className="mi-plan-descripcion">{plan.descripcion}</p>
      <ul className="mi-plan-lista">
        {plan.caracteristicas.map((c) => (
          <li key={c}><Icono nombre="check" tamano={16} />{c}</li>
        ))}
      </ul>
      <div className="mi-plan-pie">
        {esActual && <InsigniaEstado tono="exito">Tu plan actual</InsigniaEstado>}
        {!esActual && esSolicitado && <InsigniaEstado tono="info">{textos.insignia}</InsigniaEstado>}
        {!esActual && !esSolicitado && (
          <button
            type="button" className="boton secundario" disabled={enviando}
            onClick={() => alSolicitar(plan.codigo)}>
            {enviando ? 'Enviando…' : textos.boton}
            {' '}<span className="oculto-visualmente">(plan {plan.nombre})</span>
          </button>
        )}
      </div>
    </article>
  )
}

/**
 * «Mi plan»: el plan de la empresa, lo que lleva usado frente a sus límites y los tres planes para pedir otro.
 * Con la empresa en prueba (`porElegir`) los tres se eligen, también el guardado: todavía no hay un plan contratado.
 * Solo el administrador llega aquí. Pedir un plan no cobra nada: deja una solicitud que la plataforma atiende;
 * el servidor sigue haciendo cumplir el plan que rige, no el que se pidió.
 */
export default function MiPlan() {
  const { empresa, cargando, error } = useEmpresaActual(leerSesion()?.rol ?? null)
  const [enviando, setEnviando] = useState(false)
  const [enviada, setEnviada] = useState(null)
  const [fallo, setFallo] = useState(null)
  const enCurso = useRef(false)
  const aviso = useRef(null)
  const alerta = useRef(null)

  // Al enviarse o fallar, el foco va al mensaje: quien usa lector o teclado se entera sin buscarlo.
  useEffect(() => { if (enviada) aviso.current?.focus() }, [enviada])
  useEffect(() => { if (fallo) alerta.current?.focus() }, [fallo])

  /** Pide el plan: evita el doble envío, llama al servidor (que refresca la empresa guardada) y anuncia el resultado. */
  async function solicitar(codigo) {
    if (enCurso.current) return
    enCurso.current = true
    setEnviando(true)
    setFallo(null)
    try {
      await api.solicitarPlan(codigo)
      // La hora de Bogotá, no la UTC: pasadas las 7 p. m. el día UTC ya es el siguiente.
      setEnviada({ plan: codigo, en: ahoraISO(), empresa })
    } catch (e) {
      setFallo(e.message || 'No se pudo enviar la solicitud.')
    } finally {
      enCurso.current = false
      setEnviando(false)
    }
  }

  const miPlan = empresa?.miPlan ?? null
  let cuerpo
  if (!empresa && cargando) cuerpo = <EstadoCarga mensaje="Cargando tu plan…" />
  else if (!empresa) cuerpo = <EstadoError error={error} alReintentar={invalidarEmpresaActual} />
  else if (!miPlan) cuerpo = <EstadoVacio titulo="No pudimos leer tu plan" detalle="Vuelve a intentarlo en un momento." />
  else {
    const { actual, efectivo, enPrueba, limites, uso } = miPlan
    const porElegir = miPlan.porElegir === true
    const textos = porElegir ? ELEGIR : SOLICITAR
    // Lo que dice el servidor manda: lo enviado hace un momento solo vale para la empresa con la que se envió. Al
    // volver a cargarla se olvida; si no, tras activarse el plan seguiría diciendo que está pendiente.
    const delServidor = miPlan.solicitado && { plan: miPlan.solicitado, en: miPlan.solicitadoEn }
    const pedido = enviada?.empresa === empresa ? enviada : delServidor
    // Con la prueba vencida no se puede trabajar: los avisos de uso hablan del plan guardado, no de seguir.
    const vencida = porElegir && !enPrueba
    cuerpo = (
      <>
        {fallo && (
          <div tabIndex={-1} ref={alerta} className="aviso-foco">
            <Aviso tipo="peligro">{fallo}</Aviso>
          </div>
        )}

        <TarjetaSeccion titulo="Tu plan">
          {!porElegir && <p className="mi-plan-actual">Tu plan actual es {nombreDePlan(actual)}.</p>}
          {enPrueba && <AvisoDePrueba actual={actual} porElegir={porElegir} elegido={Boolean(pedido)} />}
          {vencida && (
            <Aviso tipo="aviso">
              Tu prueba terminó.{!pedido && ' Elige un plan para volver a registrar ventas y cambios.'}
            </Aviso>
          )}
          {pedido && (
            <div tabIndex={-1} ref={aviso} className="aviso-foco">
              <Aviso tipo="info">{textos.pedido(pedido.plan, pedido.en)}</Aviso>
            </div>
          )}
        </TarjetaSeccion>

        <TarjetaSeccion
          titulo="Lo que usas"
          descripcion={`Cuenta a las personas y los productos activos, contra lo que permite el plan ${nombreDePlan(efectivo)}.`}
        >
          <ul className="mi-plan-uso">
            <li>{NUMERO.format(uso.usuarios)} de {NUMERO.format(limites.usuarios)} usuarios</li>
            <li>
              {limites.productos == null
                ? `${NUMERO.format(uso.productos)} productos, sin límite`
                : `${NUMERO.format(uso.productos)} de ${NUMERO.format(limites.productos)} productos`}
            </li>
          </ul>
          {uso.usuarios > limites.usuarios && (
            <Aviso tipo="aviso">
              {vencida
                ? `Tienes más usuarios activos de los que permite el plan ${nombreDePlan(actual)}. Con ese plan no podrás crear más hasta desactivar alguno.`
                : 'Tienes más usuarios activos de los que permite tu plan. Puedes seguir trabajando, pero no crear más hasta desactivar alguno o mejorar tu plan.'}
            </Aviso>
          )}
          {limites.productos != null && uso.productos > limites.productos && (
            <Aviso tipo="aviso">
              {vencida
                ? `Tienes más productos de los que permite el plan ${nombreDePlan(actual)}. Con ese plan no podrás crear más.`
                : 'Tienes más productos de los que permite tu plan. Puedes seguir trabajando, pero no crear más hasta mejorar tu plan.'}
            </Aviso>
          )}
        </TarjetaSeccion>

        <TarjetaSeccion titulo="Planes" descripcion={textos.descripcion}>
          <div className="mi-plan-rejilla">
            {PLANES.map((plan) => (
              <TarjetaDePlan
                key={plan.codigo}
                plan={plan}
                actual={porElegir ? null : actual}
                textos={textos}
                solicitado={pedido?.plan ?? null}
                enviando={enviando}
                alSolicitar={solicitar}
              />
            ))}
          </div>
        </TarjetaSeccion>
      </>
    )
  }

  return (
    <div className="contenido mi-plan">
      <EncabezadoPagina titulo="Mi plan" subtitulo="Tu plan, lo que llevas usado y los planes que puedes pedir." />
      {cuerpo}
    </div>
  )
}
