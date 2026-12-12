import { useEffect, useState } from 'react'
import EstadoVacio from '../../componentes/comun/EstadoVacio.jsx'
import InsigniaEstado from '../../componentes/comun/InsigniaEstado.jsx'
import { costoEnPesos } from '../../servicios/formato.js'
import {
  BarraDeFiltros, Cifras, FiltroCategoria, Nota, Resultado, TablaPaginada, pesos, unidades, useInforme,
} from './piezas.jsx'
import '../../estilos/informes.css'

// Informe «inventario valorizado» (RF-57): existencias y su valor al costo; el nombre es el de la ruta del backend.
export const NOMBRE = 'inventario-valorizado'

const COLUMNAS = [
  { clave: 'codigo', titulo: 'Código', render: (f) => <span className="informes-codigo">{f.codigo}</span> },
  {
    clave: 'nombre', titulo: 'Producto', principal: true,
    render: (f) => (
      <>
        <span>{f.nombre}</span>
        {!f.activo && <InsigniaEstado tono="apagado" className="informes-inactivo">Inactivo</InsigniaEstado>}
      </>
    ),
  },
  { clave: 'categoria', titulo: 'Categoría' },
  { clave: 'existencia', titulo: 'Existencia', numerica: true, render: (f) => unidades(f.existencia) },
  { clave: 'costo', titulo: 'Costo', numerica: true, render: (f) => costoEnPesos(f.costo) },
  { clave: 'precio', titulo: 'Precio', numerica: true, render: (f) => pesos(f.precio) },
  { clave: 'valorAlCosto', titulo: 'Valor al costo', numerica: true, render: (f) => pesos(f.valorAlCosto) },
  { clave: 'valorAPrecio', titulo: 'Valor a precio', numerica: true, render: (f) => pesos(f.valorAPrecio) },
]

/** Inventario valorizado (RF-57): lo que hay en bodega, y aparte lo vendido sin existencia. */
export default function InformeInventario({ filtros, pagina, categorias, alCambiar, alCambiarPagina }) {
  // La consulta (con filtros y página) se pide al servidor; el filtro de descarga a Excel usa los mismos filtros.
  const consulta = useInforme(NOMBRE, filtros, pagina)
  const hayFiltros = Boolean(filtros.categoriaId || filtros.q)

  return (
    <>
      <BarraDeFiltros informe={NOMBRE} filtrosDeDescarga={filtros} error={consulta.error}>
        <FiltroCategoria categorias={categorias} valor={filtros.categoriaId} alCambiar={alCambiar} />
        <BuscadorDeProducto valor={filtros.q ?? ''} alBuscar={(q) => alCambiar({ q })} />
      </BarraDeFiltros>
      <Resultado consulta={consulta}>
        {(datos) => {
          const t = datos.totales
          return (
            <>
              <section aria-labelledby="inf-bodega">
                <h2 id="inf-bodega" className="informes-subtitulo">En bodega</h2>
                <Cifras etiqueta="Cifras de lo que hay en bodega" items={[
                  { rotulo: 'Referencias', icono: 'box', tonoIcono: 'morado', valor: unidades(t.referencias) },
                  { rotulo: 'Unidades', icono: 'catalog', tonoIcono: 'azul', valor: unidades(t.unidades) },
                  { rotulo: 'Valor al costo', icono: 'cash', tonoIcono: 'verde', valor: pesos(t.valorAlCosto) },
                  {
                    rotulo: 'Valor a precio (contado)', icono: 'tag', tonoIcono: 'morado', valor: pesos(t.valorAPrecio),
                    pie: t.sinPrecio > 0 ? `${unidades(t.sinPrecio)} sin precio` : undefined,
                  },
                ]} />
                <Nota>Incluye productos inactivos con existencia; por eso el valor al costo puede ser mayor que el capital del Panel.</Nota>
              </section>
              <section aria-labelledby="inf-sin-existencia">
                <h2 id="inf-sin-existencia" className="informes-subtitulo">Vendido sin existencia</h2>
                <Cifras etiqueta="Cifras de lo vendido sin existencia" items={[
                  { rotulo: 'Referencias en negativo', icono: 'box', tonoIcono: 'naranja', valor: unidades(t.referenciasNegativas) },
                  { rotulo: 'Unidades bajo cero', icono: 'swap', tonoIcono: 'naranja', valor: unidades(t.unidadesBajoCero) },
                  { rotulo: 'Valor al costo', icono: 'cash', tonoIcono: 'verde', valor: pesos(t.valorPendienteAlCosto) },
                ]} />
                <Nota>
                  Esta sección cuenta solo productos activos, igual que el Panel, y nunca se resta de lo que hay en bodega.
                  La tabla también lista los productos inactivos en negativo, con su marca, así que puede mostrar
                  más referencias en negativo que esta sección.
                </Nota>
              </section>
              {datos.totalFilas === 0 ? (
                <EstadoVacio
                  titulo={hayFiltros ? 'Ninguna referencia coincide con esos filtros' : 'Todavía no hay existencias'}
                  detalle={hayFiltros ? undefined : 'Aquí aparecen las referencias con existencia distinta de cero.'}
                />
              ) : (
                <TablaPaginada etiqueta="Inventario valorizado" columnas={COLUMNAS} datos={datos}
                               pagina={consulta.paginaMostrada} alCambiarPagina={alCambiarPagina} />
              )}
            </>
          )
        }}
      </Resultado>
    </>
  )
}

/** Se busca al pulsar Enter o «Buscar», no en cada tecla: cada búsqueda es una consulta al servidor. */
function BuscadorDeProducto({ valor, alBuscar }) {
  const [texto, setTexto] = useState(valor)
  // La URL manda: si cambia desde fuera, el campo la sigue (sin remontarlo, para no perder el foco).
  useEffect(() => { setTexto(valor) }, [valor])
  return (
    <form className="informes-buscador" role="search" onSubmit={(e) => { e.preventDefault(); alBuscar(texto.trim()) }}>
      <div className="campo">
        <label htmlFor="informe-q"><span>Buscar</span></label>
        <input id="informe-q" type="search" value={texto} maxLength={100} placeholder="Código o nombre"
               onChange={(e) => setTexto(e.target.value)} />
      </div>
      <button type="submit" className="boton secundario">Buscar</button>
    </form>
  )
}
