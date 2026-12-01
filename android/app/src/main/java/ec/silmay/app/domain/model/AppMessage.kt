package ec.silmay.app.domain.model

/**
 * Catálogo Oficial de Mensajes del Sistema SILMAY (UI y Validaciones).
 * Correspondencia exacta con docs/messages-catalog.md (MSG-01 a MSG-28).
 * Puro Kotlin (Cero dependencias de Android SDK / UI).
 */
enum class AppMessage(val codigo: String, val texto: String) {
    MSG_01("MSG-01", "Credenciales no válidas. Revise su usuario o contraseña."),
    MSG_02("MSG-02", "Se requiere conexión a Internet para el registro inicial de su cuenta en este dispositivo."),
    MSG_03("MSG-03", "Cuenta deshabilitada. Contacte con la administración de SILMAY."),
    MSG_04("MSG-04", "Memoria insuficiente en el dispositivo para guardar el registro."),
    MSG_05("MSG-05", "El horómetro final no puede ser menor al horómetro inicial. Por favor verifique el tablero de la máquina."),
    MSG_06("MSG-06", "La descripción de la novedad debe tener al menos 10 caracteres."),
    MSG_07("MSG-07", "Ingrese un valor monetario válido."),
    MSG_08("MSG-08", "No se encontraron despachos ni movimientos operativos registrados en el período seleccionado."),
    MSG_09("MSG-09", "Ya existe una unidad de maquinaria registrada con ese código/placa."),
    MSG_10("MSG-10", "No existen movimientos que coincidan con los filtros seleccionados."),
    MSG_11("MSG-11", "La hora de salida debe ser posterior a la hora de inicio de la jornada."),
    MSG_12("MSG-12", "Las horas restadas no pueden superar la duración de la jornada."),
    MSG_13("MSG-13", "Esta plataforma no está habilitada para su rol."),
    MSG_14("MSG-14", "Tiene una jornada abierta. Finalícela antes de iniciar otra."),
    MSG_15("MSG-15", "Registre un comentario para marcar el registro como Observado."),
    MSG_16("MSG-16", "Ya existe un registro con ese valor en el catálogo."),
    MSG_17("MSG-17", "Ya existe un usuario registrado con ese correo o cédula."),
    MSG_18("MSG-18", "No se pudo completar la operación. Intente nuevamente."),
    MSG_19("MSG-19", "La jornada debe durar al menos 6 minutos para poder cerrarse."),
    MSG_20("MSG-20", "Indique el motivo por el que el horómetro difiere del último registrado para esta máquina."),
    MSG_21("MSG-21", "El material seleccionado no tiene precio registrado en el catálogo. Contacte con la administración."),
    MSG_22("MSG-22", "Indique el motivo del descuento aplicado."),
    MSG_23("MSG-23", "El descuento no puede ser negativo ni igualar o superar el valor del despacho."),
    MSG_24("MSG-24", "Complete todos los campos obligatorios para continuar."),
    MSG_25("MSG-25", "Ya hay una pausa en curso. Reanude el trabajo antes de registrar otra."),
    MSG_26("MSG-26", "La cantidad en viajes debe ser un número entero."),
    MSG_27("MSG-27", "Indique el motivo de la diferencia entre el efectivo contado y el esperado."),
    MSG_28("MSG-28", "La caja de este día ya fue cerrada. No se pueden registrar más cobros ni gastos con esta fecha."),
    MSG_29("MSG-29", "Su sesión sin conexión caducó. Conéctese a Internet para seguir registrando; sus registros pendientes se seguirán enviando."),
    MSG_30("MSG-30", "El PIN debe tener de 4 a 6 dígitos y no ser una secuencia simple (como 1111 o 1234)."),
    MSG_31("MSG-31", "Los PIN ingresados no coinciden."),
    MSG_32("MSG-32", "PIN incorrecto."),
    MSG_33("MSG-33", "PIN bloqueado tras 5 intentos fallidos. Inicie sesión con su correo y contraseña (requiere conexión)."),
    MSG_34("MSG-34", "Por seguridad, inicie sesión con su correo y contraseña (requiere conexión)."),
    MSG_35("MSG-35", "El horómetro no puede ser menor que el último registrado para esta máquina."),
    MSG_36("MSG-36", "El horómetro supera el máximo permitido sobre el último registrado. Verifique el tablero o comuníquese con su supervisor."),
    MSG_37("MSG-37", "El motor marcó más horas que la jornada. Indique el motivo; el exceso quedará retenido hasta que se revise.");

    companion object {
        fun desdeCodigo(codigo: String): AppMessage? =
            entries.find { it.codigo.equals(codigo, ignoreCase = true) }
    }
}
