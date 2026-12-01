package ec.silmay.app.domain.model

/**
 * Parámetros globales (`parametros/sistema`, docs/firebase-schema.md §2.11).
 *
 * @param toleranciaHorometroHoras margen para la coherencia entre el Δ horómetro y las
 *        horas de la jornada (HU-18 CA2). Por defecto 1 hora.
 */
data class ParametrosSistema(
    val toleranciaHorometroHoras: Double = TOLERANCIA_HOROMETRO_POR_DEFECTO,
    /** HU-17 CA1 (D-5): horas sin validar con el servidor antes de bloquear la captura. */
    val horasCaducidadSesionOffline: Long = HORAS_CADUCIDAD_POR_DEFECTO,
    /** DEF-02: máximo que el horómetro declarado al abrir puede superar a la referencia. */
    val topeAjusteHorometroHoras: Double = TOPE_AJUSTE_HOROMETRO_POR_DEFECTO
) {
    companion object {
        const val TOLERANCIA_HOROMETRO_POR_DEFECTO = 1.0
        const val HORAS_CADUCIDAD_POR_DEFECTO = 72L
        const val TOPE_AJUSTE_HOROMETRO_POR_DEFECTO = 24.0
    }
}

/**
 * Motivos por los que un registro queda marcado para revisión (HU-18). Los mismos códigos
 * usa `procesarJornada` en `validacionServidor.motivos`.
 */
enum class MotivoRevision(val codigo: String) {
    /** El reloj del teléfono fue adelantado o atrasado al registrar (CA3). */
    RELOJ_SOSPECHOSO("reloj-sospechoso"),

    /** El operador declaró un horómetro inicial distinto al de referencia (CA1). */
    HOROMETRO_AJUSTADO("horometro-ajustado"),

    /** El motor marcó más horas que la duración de la jornada (CA2). */
    DELTA_SUPERA_JORNADA("delta-supera-jornada"),

    /** El motor marcó menos horas que las efectivas declaradas (CA2). */
    DELTA_INFERIOR_A_EFECTIVAS("delta-inferior-a-horas-efectivas")
}
