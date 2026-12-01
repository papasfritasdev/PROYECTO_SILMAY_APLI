/**
 * Catálogo Oficial de Mensajes del Sistema SILMAY (docs/messages-catalog.md).
 * Inmutable: cualquier texto mostrado al usuario debe provenir de aquí.
 * La prueba `messages.test.ts` verifica la correspondencia literal con el documento.
 */
export const APP_MESSAGES = {
  'MSG-01': 'Credenciales no válidas. Revise su usuario o contraseña.',
  'MSG-02': 'Se requiere conexión a Internet para el registro inicial de su cuenta en este dispositivo.',
  'MSG-03': 'Cuenta deshabilitada. Contacte con la administración de SILMAY.',
  'MSG-04': 'Memoria insuficiente en el dispositivo para guardar el registro.',
  'MSG-05':
    'El horómetro final no puede ser menor al horómetro inicial. Por favor verifique el tablero de la máquina.',
  'MSG-06': 'La descripción de la novedad debe tener al menos 10 caracteres.',
  'MSG-07': 'Ingrese un valor monetario válido.',
  'MSG-08':
    'No se encontraron despachos ni movimientos operativos registrados en el período seleccionado.',
  'MSG-09': 'Ya existe una unidad de maquinaria registrada con ese código/placa.',
  'MSG-10': 'No existen movimientos que coincidan con los filtros seleccionados.',
  'MSG-11': 'La hora de salida debe ser posterior a la hora de inicio de la jornada.',
  'MSG-12': 'Las horas restadas no pueden superar la duración de la jornada.',
  'MSG-13': 'Esta plataforma no está habilitada para su rol.',
  'MSG-14': 'Tiene una jornada abierta. Finalícela antes de iniciar otra.',
  'MSG-15': 'Registre un comentario para marcar el registro como Observado.',
  'MSG-16': 'Ya existe un registro con ese valor en el catálogo.',
  'MSG-17': 'Ya existe un usuario registrado con ese correo o cédula.',
  'MSG-18': 'No se pudo completar la operación. Intente nuevamente.',
  // Sprint 4 (móvil, HU-17/18/19): pendientes de aprobación del equipo (D-8).
  'MSG-19': 'La jornada debe durar al menos 6 minutos para poder cerrarse.',
  'MSG-20': 'Indique el motivo por el que el horómetro difiere del último registrado para esta máquina.',
  'MSG-21':
    'El material seleccionado no tiene precio registrado en el catálogo. Contacte con la administración.',
  'MSG-22': 'Indique el motivo del descuento aplicado.',
  'MSG-23': 'El descuento no puede ser negativo ni igualar o superar el valor del despacho.',
  'MSG-24': 'Complete todos los campos obligatorios para continuar.',
  'MSG-25': 'Ya hay una pausa en curso. Reanude el trabajo antes de registrar otra.',
  'MSG-26': 'La cantidad en viajes debe ser un número entero.',
  'MSG-27': 'Indique el motivo de la diferencia entre el efectivo contado y el esperado.',
  'MSG-28': 'La caja de este día ya fue cerrada. No se pueden registrar más cobros ni gastos con esta fecha.',
  'MSG-29':
    'Su sesión sin conexión caducó. Conéctese a Internet para seguir registrando; sus registros pendientes se seguirán enviando.',
  'MSG-30': 'El PIN debe tener de 4 a 6 dígitos y no ser una secuencia simple (como 1111 o 1234).',
  'MSG-31': 'Los PIN ingresados no coinciden.',
  'MSG-32': 'PIN incorrecto.',
  'MSG-33':
    'PIN bloqueado tras 5 intentos fallidos. Inicie sesión con su correo y contraseña (requiere conexión).',
  'MSG-34': 'Por seguridad, inicie sesión con su correo y contraseña (requiere conexión).',
  'MSG-35': 'El horómetro no puede ser menor que el último registrado para esta máquina.',
  'MSG-36': 'El horómetro supera el máximo permitido sobre el último registrado. Verifique el tablero o comuníquese con su supervisor.',
  'MSG-37': 'El motor marcó más horas que la jornada. Indique el motivo; el exceso quedará retenido hasta que se revise.'
} as const;

export type CodigoMensaje = keyof typeof APP_MESSAGES;

export function textoMensaje(codigo: CodigoMensaje): string {
  return APP_MESSAGES[codigo];
}
