import EstadoVacio from '../../componentes/comun/EstadoVacio.jsx'
import {
  BarraDeFiltros, Cifras, FiltroFecha, Nota, PeriodoUsado, Resultado, TablaPaginada, entreFechas, pesos, unidades,
  useInforme,
} from './piezas.jsx'
import '../../estilos/informes.css'

// Informe de ventas netas por periodo, agrupadas por producto o por vendedor.
export const NOMBRE = 'ventas-netas'

/**
 * Las columnas cambian según se agrupe por producto o por vendedor. La de «Impuesto al consumo» va solo si
 * el período tiene INC (`conInc`, de los totales del período: no cambia de una página a otra).
 */
function columnasDe(agrupar, conInc) {
  return [
    { clave: 'nombre', titulo: agrupar === 'vendedor' ? 'Vendedor' : 'Producto', principal: true },
    { clave: 'vendidas', titulo: 'Vendidas', numerica: true, render: (f) => unidades(f.vendidas) },
    { clave: 'devueltas', titulo: 'Devueltas', numerica: true, render: (f) => unidades(f.devueltas) },
    { clave: 'subtotal', titulo: 'Subtotal', numerica: true, render: (f) => pesos(f.subtotal) },
    { clave: 'descuentos', titulo: 'Desc.', numerica: true, render: (f) => pesos(f.descuentos) },
    { clave: 'iva', titulo: 'IVA', numerica: true, render: (f) => pesos(f.iva) },
    ...(conInc ? [{ clave: 'inc', titulo: 'Impuesto al consumo', numerica: true, render: (f) => pesos(f.inc ?? 0) }] : []),
    { clave: 'devoluciones', titulo: 'Devol.', numerica: true, render: (f) => pesos(f.devoluciones) },
    { clave: 'neto', titulo: 'Neto', numerica: true, render: (f) => pesos(f.neto) },
  ]
}

/**
 * Ventas netas (RF-59): lo vendido menos lo devuelto, con impuestos, por producto o por vendedor. El servidor
 * separa el impuesto: `iva` es solo el de las líneas IVA e `inc` el impuesto al consumo; lo vendido suma los dos.
 * La columna y la cifra de INC salen solo si el período tiene INC, como en el Excel: sin INC, todo queda como antes.
 */
export default function InformeVentas({ filtros, pagina, alCambiar, alCambiarPagina }) {
  const consulta = useInforme(NOMBRE, filtros, pagina)
  const agrupar = filtros.agrupar === 'vendedor' ? 'vendedor' : 'producto'

  return (
    <>
      <BarraDeFiltros informe={NOMBRE} filtrosDeDescarga={filtros} error={consulta.error}>
        <FiltroFecha id="desde" etiqueta="Desde" valor={filtros.desde} alCambiar={alCambiar} />
        <FiltroFecha id="hasta" etiqueta="Hasta" valor={filtros.hasta} alCambiar={alCambiar} />
        <div className="campo">
          <label htmlFor="informe-agrupar"><span>Agrupar por</span></label>
          <select id="informe-agrupar" value={agrupar} onChange={(e) => alCambiar({ agrupar: e.target.value })}>
            <option value="producto">Producto</option>
            <option value="vendedor">Vendedor</option>
          </select>
        </div>
      </BarraDeFiltros>
      <Resultado consulta={consulta}>
        {(datos) => {
          const t = datos.totales
          const conInc = Number(t.inc) > 0
          return (
            <>
              <PeriodoUsado periodo={datos.periodo} />
              <Cifras etiqueta="Cifras de ventas netas" items={[
                { rotulo: 'Vendido (con impuestos)', icono: 'cart', tonoIcono: 'morado', valor: pesos(t.vendido) },
                { rotulo: 'Devoluciones', icono: 'return', tonoIcono: 'naranja', valor: pesos(t.devoluciones) },
                { rotulo: 'Ingreso neto', icono: 'cash', tonoIcono: 'verde', valor: pesos(t.neto) },
                { rotulo: 'Descuentos', icono: 'percent', tonoIcono: 'azul', valor: pesos(t.descuentos) },
                { rotulo: 'IVA incluido', icono: 'tag', tonoIcono: 'morado', valor: pesos(t.iva) },
                ...(conInc ? [{ rotulo: 'Impuesto al consumo', icono: 'invoice', tonoIcono: 'morado', valor: pesos(t.inc) }] : []),
              ]} />
              {datos.totalFilas === 0 ? (
                <EstadoVacio titulo={`No hubo ventas entre ${entreFechas(datos.periodo)}.`}
                             detalle="Prueba con otro período." />
              ) : (
                <>
                  <TablaPaginada etiqueta="Ventas netas" columnas={columnasDe(datos.agrupar, conInc)} datos={datos}
                                 pagina={consulta.paginaMostrada} alCambiarPagina={alCambiarPagina} />
                  <Nota>
                    Todo va con impuestos incluidos. Un neto negativo aparece cuando se devuelve algo que se vendió en otro período.
                  </Nota>
                </>
              )}
            </>
          )
        }}
      </Resultado>
    </>
  )
}
