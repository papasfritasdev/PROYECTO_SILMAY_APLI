import type { EstadoMaquina, TipoEquipo } from '../../domain/model/Maquina';
import type { ModuloWeb } from '../../domain/navigation/modulosPorRol';
import type { Rol } from '../../domain/model/Rol';
import type { NombreIcono } from '../../ui/Icono';

/** Etiquetas de interfaz (no son mensajes de validación: no pertenecen al catálogo MSG-XX). */
export const ETIQUETA_MODULO: Readonly<Record<ModuloWeb, string>> = {
  monitoreo: 'Monitoreo operativo',
  validacion: 'Validación contable',
  reporteria: 'Reportería',
  alertas: 'Alertas',
  usuarios: 'Usuarios',
  maquinaria: 'Maquinaria y volquetas',
  catalogos: 'Catálogos y parámetros'
};

export const DETALLE_MODULO: Readonly<Record<ModuloWeb, string>> = {
  monitoreo: 'Jornadas, despachos y gastos de campo',
  validacion: 'Revisión de registros y cierres de caja',
  reporteria: 'Consolidados y exportaciones',
  alertas: 'Fallas y mantenimientos próximos',
  usuarios: 'Cuentas, roles y zonas',
  maquinaria: 'Flota, horómetros y mantenimiento',
  catalogos: 'Materiales, clientes, precios y parámetros'
};

export const ICONO_MODULO: Readonly<Record<ModuloWeb, NombreIcono>> = {
  monitoreo: 'monitoreo',
  validacion: 'validacion',
  reporteria: 'reporteria',
  alertas: 'alertas',
  usuarios: 'usuarios',
  maquinaria: 'maquinaria',
  catalogos: 'catalogos'
};

export const ETIQUETA_ROL: Readonly<Record<Rol, string>> = {
  operador: 'Operador',
  supervisor: 'Supervisor',
  contador: 'Contador',
  admin: 'Administrador'
};

export const ETIQUETA_TIPO_EQUIPO: Readonly<Record<TipoEquipo, string>> = {
  excavadora: 'Excavadora',
  cargadora: 'Cargadora',
  retroexcavadora: 'Retroexcavadora',
  'tractocamión': 'Tractocamión',
  volqueta: 'Volqueta'
};

export const ETIQUETA_ESTADO_MAQUINA: Readonly<Record<EstadoMaquina, string>> = {
  operativa: 'Operativa',
  requiere_mantenimiento: 'Requiere mantenimiento',
  inactiva: 'Inactiva'
};
