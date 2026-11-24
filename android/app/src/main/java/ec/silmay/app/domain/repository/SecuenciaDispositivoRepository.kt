package ec.silmay.app.domain.repository

/**
 * Correlativo de registros del dispositivo (HU-18 CA4): cada documento operativo nuevo
 * lleva el siguiente número y la web detecta huecos (registros omitidos o perdidos).
 */
interface SecuenciaDispositivoRepository {
    /** Reserva y persiste el siguiente número (1, 2, 3…). Seguro ante llamadas concurrentes. */
    fun reservar(): Long

    /**
     * Devuelve [secuencia] si fue la última reservada y el registro no llegó a guardarse
     * (p. ej. disco lleno), para no dejar un hueco falso.
     */
    fun liberar(secuencia: Long)
}
