package ec.silmay.app.domain.model

/**
 * Coordenadas geográficas capturadas puntualmente (docs/firebase-schema.md §2.2).
 */
data class Coordenadas(
    val lat: Double,
    val lng: Double
)

/**
 * Tiempo improductivo o novedad mecánica durante el turno (docs/firebase-schema.md §2.2).
 *
 * HU-18: la duración no la digita el operador. Se registra con "Pausar" ([inicioMillis])
 * y "Reanudar" ([finMillis]) usando la hora confiable, y el sistema calcula
 * [duracionHoras]. Una pausa en curso tiene `finMillis == null` y duración 0.
 * Puro Kotlin (Clean Architecture).
 */
data class Deduccion(
    val id: String,
    val motivo: String,
    val duracionHoras: Double,
    val esFalla: Boolean = false,
    val severidad: SeveridadFalla? = null,
    val descripcion: String? = null,
    val coordenadas: Coordenadas? = null,
    val inicioMillis: Long? = null,
    val finMillis: Long? = null
) {
    val enCurso: Boolean get() = inicioMillis != null && finMillis == null
}
