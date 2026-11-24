package ec.silmay.app.data.mapper

import ec.silmay.app.domain.tiempo.FuenteTiempo
import ec.silmay.app.domain.tiempo.MarcaTiempo

/**
 * `controlTiempo` en Firestore (HU-18 CA3): evidencia de cómo se obtuvo la hora de un
 * evento. La hora en sí vive en el campo del evento (`horaInicio`, `horaSalida`,
 * `fechaHora`), así que aquí no se duplica.
 */
object ControlTiempoMapper {
    const val FUENTE = "fuente"
    const val ELAPSED = "elapsedRealtimeMs"
    const val DESFASE = "desfaseMs"
    const val SOSPECHOSO = "sospechoso"

    fun aMapa(marca: MarcaTiempo?): Map<String, Any?>? = marca?.let {
        mapOf(
            FUENTE to it.fuente.valor,
            ELAPSED to it.elapsedRealtimeMs,
            DESFASE to it.desfaseMs,
            SOSPECHOSO to it.sospechoso
        )
    }

    fun desdeMapa(mapa: Any?, millis: Long?): MarcaTiempo? {
        val datos = mapa as? Map<*, *> ?: return null
        if (millis == null) return null
        return MarcaTiempo(
            millis = millis,
            elapsedRealtimeMs = (datos[ELAPSED] as? Number)?.toLong() ?: 0L,
            fuente = FuenteTiempo.entries.firstOrNull { it.valor == datos[FUENTE] } ?: FuenteTiempo.DISPOSITIVO,
            desfaseMs = (datos[DESFASE] as? Number)?.toLong(),
            sospechoso = datos[SOSPECHOSO] as? Boolean ?: false
        )
    }
}
