package ec.silmay.app.domain.model

import ec.silmay.app.domain.tiempo.MarcaTiempo

/**
 * Entidad de dominio que representa un turno de maquinaria pesada (docs/firebase-schema.md §2.2).
 * Colección: jornadas
 * Puro Kotlin (Clean Architecture).
 */
data class Jornada(
    val uuid: String,
    val maquinaId: String,
    val lugarId: String,
    val horaInicioMillis: Long,
    val horaSalidaMillis: Long? = null,
    val horometroInicial: Double,
    val horometroFinal: Double? = null,
    val horasBrutas: Double? = null,
    val horasRestadas: Double = 0.0,
    val horasEfectivas: Double? = null,
    val deltaHorometro: Double? = null,
    val observaciones: String? = null,
    val estado: EstadoJornada = EstadoJornada.ABIERTA,
    val tieneFallaCritica: Boolean = false,
    val notificadaFalla: Boolean = false,
    val procesada: Boolean = false,
    val deducciones: List<Deduccion> = emptyList(),
    // Metadatos de control obligatorios (docs/firebase-schema.md §1)
    val userId: String,
    val deviceId: String,
    val zona: String,
    val createdAtClientMillis: Long,
    /** Número de escrituras del móvil sobre esta jornada (HT-13): 1 al abrirla, +1 por cambio. */
    val revisionCliente: Long = MetadatosControl.REVISION_INICIAL,
    // Control sistémico (HU-18)
    /** Correlativo del dispositivo asignado al crear el registro (CA4). */
    val secuenciaDispositivo: Long = 0,
    /** Cómo se obtuvo la hora de inicio (CA3). */
    val controlTiempo: MarcaTiempo? = null,
    /** Cómo se obtuvo la hora de salida (CA3). */
    val controlTiempoCierre: MarcaTiempo? = null,
    /** Último horómetro conocido de la máquina al abrir (CA1). */
    val horometroReferencia: Double? = null,
    /** El operador declaró un horómetro distinto al de referencia (CA1). */
    val horometroAjustado: Boolean = false,
    val motivoAjusteHorometro: String? = null,
    /** El cierre quedó marcado para revisión (CA2/CA3). */
    val requiereRevision: Boolean = false,
    val motivosRevision: List<String> = emptyList(),
    /** DEF-02: justificación obligatoria cuando el Δ horómetro supera la jornada. */
    val motivoExcesoHorometro: String? = null
) {
    val estaAbierta: Boolean get() = estado == EstadoJornada.ABIERTA
    val estaCerrada: Boolean get() = estado == EstadoJornada.CERRADA
    val pausaEnCurso: Deduccion? get() = deducciones.firstOrNull { it.enCurso }
}
