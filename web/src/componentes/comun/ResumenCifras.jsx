import '../../estilos/comun.css'
import Icono from './Icono.jsx'

const CLASE_DE_TONO = { exito: 'exito', aviso: 'aviso-texto', peligro: 'peligro-cifra' }

/**
 * Fila de tarjetas de cifra: rótulo, valor y, si hay, un pie. El tono (exito, aviso, peligro)
 * colorea el valor; el rótulo escrito va siempre al lado, así que el color nunca va solo.
 * Cada cifra puede llevar `icono` (nombre de Icono) y `tonoIcono` (morado|verde|naranja|azul): una ficha
 * decorativa; `tono` sigue siendo solo el color del valor.
 * Solo se pinta lo que sale de la API o de datos ya cargados.
 */
// Un cero se distingue de un valor ausente: se usa para dar estilo apagado a las cifras en cero.
const esCero = (valor) => valor === 0 || valor === '0'

const TONOS_ICONO = new Set(['morado', 'verde', 'naranja', 'azul'])

export default function ResumenCifras({ cifras, etiqueta, className, ...resto }) {
  return (
    <section className={['tarjetas-cifra', className].filter(Boolean).join(' ')} aria-label={etiqueta} {...resto}>
      {cifras.map((c, i) => (
        <article key={typeof c.rotulo === 'string' ? c.rotulo : i} className={['tarjeta', 'cifra', c.icono && 'cifra--con-icono'].filter(Boolean).join(' ')}>
          {c.icono && (
            <span className={`cifra-icono cifra-icono--${TONOS_ICONO.has(c.tonoIcono) ? c.tonoIcono : 'morado'}`} aria-hidden="true">
              <Icono nombre={c.icono} tamano={18} />
            </span>
          )}
          <span className="cifra-rotulo">{c.rotulo}</span>
          <span className={['cifra-valor', (esCero(c.valor) ? undefined : CLASE_DE_TONO[c.tono])].filter(Boolean).join(' ')}>{c.valor}</span>
          {c.pie && <span className="cifra-pie">{c.pie}</span>}
        </article>
      ))}
    </section>
  )
}
