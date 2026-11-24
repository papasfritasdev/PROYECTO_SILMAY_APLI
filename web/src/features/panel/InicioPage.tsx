import { Link } from 'react-router-dom';
import { modulosPorRol } from '../../domain/navigation/modulosPorRol';
import { useAuth } from '../../hooks/AuthContext';
import { Icono } from '../../ui/Icono';
import { DETALLE_MODULO, ETIQUETA_MODULO, ETIQUETA_ROL, ICONO_MODULO } from './etiquetas';

/** Inicio (HU-20): saludo y accesos directos a los módulos del rol. */
export function InicioPage() {
  const { estado } = useAuth();
  if (estado.tipo !== 'autenticada') return null;
  const { sesion } = estado;

  return (
    <section>
      <h2>Bienvenido, {sesion.nombres}</h2>
      <p className="inicio__saludo">
        Perfil: {ETIQUETA_ROL[sesion.rol]} · {sesion.email}
      </p>
      <div className="modulos">
        {modulosPorRol(sesion.rol).map((modulo) => (
          <Link key={modulo} to={`/${modulo}`} className="tarjeta-modulo">
            <span className="tarjeta-modulo__icono">
              <Icono nombre={ICONO_MODULO[modulo]} tamano={26} />
            </span>
            <span className="tarjeta-modulo__titulo">{ETIQUETA_MODULO[modulo]}</span>
            <span className="tarjeta-modulo__detalle">{DETALLE_MODULO[modulo]}</span>
          </Link>
        ))}
      </div>
    </section>
  );
}
