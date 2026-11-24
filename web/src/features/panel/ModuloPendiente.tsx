import type { ModuloWeb } from '../../domain/navigation/modulosPorRol';
import { Icono } from '../../ui/Icono';
import { ETIQUETA_MODULO, ICONO_MODULO } from './etiquetas';

/** Marcador de módulos que se implementan en historias posteriores (estado vacío, guía §5). */
export function ModuloPendiente({ modulo }: { readonly modulo: ModuloWeb }) {
  return (
    <section>
      <div className="encabezado-seccion">
        <h2>{ETIQUETA_MODULO[modulo]}</h2>
      </div>
      <div className="vacio">
        <span className="vacio__icono">
          <Icono nombre={ICONO_MODULO[modulo]} tamano={40} />
        </span>
        <h3>Disponible en próximos sprints</h3>
        <p>Este módulo forma parte del plan de la plataforma y se habilitará en una próxima entrega.</p>
      </div>
    </section>
  );
}
