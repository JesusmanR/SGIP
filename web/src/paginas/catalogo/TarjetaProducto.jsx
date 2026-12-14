import InsigniaEstado from '../../componentes/comun/InsigniaEstado.jsx'
import SubirImagen from '../../componentes/SubirImagen.jsx'
import { costoEnPesos, porcentaje } from '../../servicios/formato.js'
import AvisosProducto from './AvisosProducto.jsx'
import PrecioAnotado from './PrecioAnotado.jsx'
import { ESTADOS, TONO_DE_STOCK, impuestoDelProducto } from './ayudas.js'
import '../../estilos/catalogo.css'

/**
 * Un producto como tarjeta: lo mismo que su fila de la tabla, ni más ni menos.
 * Las acciones son las de hoy (editar, galería, imagen) y las del administrador
 * siguen siendo solo suyas.
 */
// Un producto como tarjeta (vista de celular o elegida): muestra lo mismo que una fila de la tabla y delega las acciones (editar, galería, subir imagen) en Catalogo.jsx.
export default function TarjetaProducto({
  producto: p, esAdmin, reservadoId, alEditar, alAbrirGaleria, alSubir, alFallar,
}) {
  return (
    <li className="tarjeta-producto">
      <div className="tarjeta-producto-imagen">
        <SubirImagen
          src={p.imagenPrincipalId ? `/api/v1/imagenes/${p.imagenPrincipalId}/miniatura` : null}
          alt={`Imagen de ${p.nombre}`}
          puedeEditar={esAdmin}
          onFallo={alFallar}
          multiple
          ayuda={`Subir imágenes de ${p.nombre}. Puedes elegir varias; la primera será la principal.`}
          onSubir={(archivos) => alSubir(p, archivos)}
        />
      </div>

      <div className="tarjeta-producto-cabeza celda-producto">
        <span className="producto-nombre">
          {p.nombre}{p.presentacion ? ` · ${p.presentacion}` : ''}
        </span>
        <AvisosProducto producto={p} esAdmin={esAdmin} reservadoId={reservadoId} />
        <span className="sub-linea">
          Cód. {p.codigo}
          {p.sku && p.sku !== p.codigo ? ` · SKU ${p.sku}` : ''}
          {' '}<span className="tarjeta-producto-categoria">· {p.categoria}</span>
        </span>
        {(esAdmin || p.tieneImagen === 1) && (
          <button
            type="button"
            className="enlace"
            aria-label={`${p.tieneImagen === 1 ? 'Ver' : 'Añadir'} imágenes de ${p.nombre}`}
            onClick={() => alAbrirGaleria(p)}
          >
            {p.tieneImagen === 1 ? 'ver imágenes' : 'añadir imágenes'}
          </button>
        )}
      </div>

      <InsigniaEstado tono={TONO_DE_STOCK[p.estadoStock]}>
        {ESTADOS[p.estadoStock] ?? p.estadoStock}
      </InsigniaEstado>

      <dl className="tarjeta-producto-datos">
        <div className="tarjeta-producto-precio">
          <dt>Contado</dt>
          <dd>
            <PrecioAnotado
              precio={p.precioContado}
              total={p.totalContado}
              cerca={p.cercaUmbral}
              base={p.baseContado}
              impuesto={impuestoDelProducto(p)}
            />
          </dd>
        </div>
        <div className="tarjeta-producto-precio">
          <dt>Crédito</dt>
          <dd>
            <PrecioAnotado
              precio={p.precioCredito}
              total={p.totalCredito}
              cerca={p.cercaUmbralCredito}
              base={p.baseCredito}
              impuesto={impuestoDelProducto(p)}
              cruza={p.cruzaUmbralEnCredito === 1}
            />
          </dd>
        </div>
        <div>
          <dt>Existencias</dt>
          <dd>
            {p.existencia}
            {p.existenciaMinima != null && <span className="sub-linea">mín. {p.existenciaMinima}</span>}
          </dd>
        </div>
        {esAdmin && (
          <>
            <div>
              <dt>Costo</dt>
              <dd>{costoEnPesos(p.costo)}</dd>
            </div>
            <div>
              <dt>Ganancia</dt>
              <dd>
                {p.precioContado == null ? 'Falta el precio de venta' : porcentaje(p.margenContado)}
                {p.margenCredito != null && Number(p.margenCredito) !== Number(p.margenContado) && (
                  <span className="sub-linea">a crédito {porcentaje(p.margenCredito)}</span>
                )}
              </dd>
            </div>
          </>
        )}
      </dl>

      {esAdmin && (
        <div className="tarjeta-producto-acciones">
          <button
            type="button"
            className="boton secundario"
            aria-label={`Editar ${p.nombre}`}
            onClick={() => alEditar(p)}
          >
            Editar
          </button>
        </div>
      )}
    </li>
  )
}
