package ec.silmay.app.domain.tiempo

import kotlin.math.abs

/** Origen de la hora registrada (HU-18 CA3). */
enum class FuenteTiempo(val valor: String) {
    /** Hora del servidor proyectada con el reloj monotónico del equipo: no manipulable. */
    SERVIDOR("servidor"),

    /** Sin referencia del servidor desde el último arranque: reloj del dispositivo. */
    DISPOSITIVO("dispositivo")
}

/**
 * Hora con la que el sistema sella un evento (inicio, pausa, cierre, despacho) y la
 * evidencia de cómo se obtuvo (`controlTiempo` en Firestore, HU-18 CA3).
 *
 * @param millis hora asignada al evento (epoch ms).
 * @param elapsedRealtimeMs reloj monotónico del equipo en ese instante (no se altera al
 *        cambiar la hora del teléfono; se reinicia al apagarlo).
 * @param desfaseMs diferencia reloj del dispositivo − hora confiable; `null` sin referencia.
 * @param sospechoso el reloj del dispositivo fue adelantado o atrasado manualmente.
 */
data class MarcaTiempo(
    val millis: Long,
    val elapsedRealtimeMs: Long,
    val fuente: FuenteTiempo,
    val desfaseMs: Long?,
    val sospechoso: Boolean
)

/**
 * Última hora conocida del servidor, anclada al reloj monotónico del equipo: se obtiene
 * del `iat` del token de Firebase al iniciar sesión o al recuperar la red.
 * Solo es válida mientras no se reinicie el equipo ([numeroArranque]).
 */
data class AnclaTiempo(
    val servidorMillis: Long,
    val elapsedRealtimeMs: Long,
    val numeroArranque: Int
)

/** Fuente de hora confiable para sellar registros. Puro Kotlin; la implementa la capa de datos. */
fun interface RelojConfiable {
    fun marcar(): MarcaTiempo
}

/**
 * Cálculo puro de la hora confiable (HU-18 CA3):
 * - Con ancla del mismo arranque: hora = servidor + tiempo monotónico transcurrido. Si el
 *   reloj del teléfono difiere más de [TOLERANCIA_DESFASE_MS], el registro se marca como
 *   sospechoso, pero la hora guardada es la confiable (el operador no puede alterarla).
 * - Sin ancla válida: se usa el reloj del dispositivo y se marca sospechoso si retrocede
 *   respecto de la última marca emitida (la hora fue atrasada para registrar "en el pasado").
 */
object CalculoTiempoConfiable {
    const val TOLERANCIA_DESFASE_MS = 5 * 60_000L
    const val TOLERANCIA_RETROCESO_MS = 60_000L

    fun calcular(
        relojDispositivoMs: Long,
        elapsedRealtimeMs: Long,
        numeroArranque: Int,
        ancla: AnclaTiempo?,
        ultimaMarcaMs: Long?
    ): MarcaTiempo {
        val anclaValida = ancla != null &&
            ancla.numeroArranque == numeroArranque &&
            elapsedRealtimeMs >= ancla.elapsedRealtimeMs

        if (anclaValida) {
            val confiable = ancla!!.servidorMillis + (elapsedRealtimeMs - ancla.elapsedRealtimeMs)
            val desfase = relojDispositivoMs - confiable
            return MarcaTiempo(
                millis = confiable,
                elapsedRealtimeMs = elapsedRealtimeMs,
                fuente = FuenteTiempo.SERVIDOR,
                desfaseMs = desfase,
                sospechoso = abs(desfase) > TOLERANCIA_DESFASE_MS
            )
        }

        val retrocedio = ultimaMarcaMs != null && relojDispositivoMs < ultimaMarcaMs - TOLERANCIA_RETROCESO_MS
        return MarcaTiempo(
            millis = relojDispositivoMs,
            elapsedRealtimeMs = elapsedRealtimeMs,
            fuente = FuenteTiempo.DISPOSITIVO,
            desfaseMs = null,
            sospechoso = retrocedio
        )
    }
}
