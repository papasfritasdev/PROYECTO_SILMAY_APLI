import { NavLink, Outlet } from 'react-router-dom';
import { modulosPorRol } from '../../domain/navigation/modulosPorRol';
import { useAuth } from '../../hooks/AuthContext';
import { Icono } from '../../ui/Icono';
import { LogoSilmay } from '../../ui/Logo';
import { ETIQUETA_MODULO, ETIQUETA_ROL, ICONO_MODULO } from './etiquetas';

/**
 * Panel principal (HU-01b CA1, HU-20): menú lateral grafito con el logotipo y solo los
 * módulos autorizados para el rol; contenido sobre fondo arena con ancho de lectura.
 */
export function PanelLayout() {
  const { estado, cerrarSesion } = useAuth();
  if (estado.tipo !== 'autenticada') return null;
  const { sesion } = estado;

  return (
    <div className="panel">
      <aside className="panel__lateral">
        <div className="panel__marca">
          <LogoSilmay />
        </div>

        <nav className="panel__menu" aria-label="Módulos">
          <NavLink to="/" end>
            <Icono nombre="inicio" />
            Inicio
          </NavLink>
          {modulosPorRol(sesion.rol).map((modulo) => (
            <NavLink key={modulo} to={`/${modulo}`}>
              <Icono nombre={ICONO_MODULO[modulo]} />
              {ETIQUETA_MODULO[modulo]}
            </NavLink>
          ))}
        </nav>

        <div className="panel__usuario">
          <span className="panel__nombre">{sesion.nombres}</span>
          <span className="etiqueta-rol">{ETIQUETA_ROL[sesion.rol]}</span>
          <button type="button" className="boton" onClick={() => void cerrarSesion()}>
            <Icono nombre="salir" />
            Cerrar sesión
          </button>
        </div>
      </aside>

      <main className="panel__contenido">
        <div className="panel__pagina">
          <Outlet />
        </div>
      </main>
    </div>
  );
}
