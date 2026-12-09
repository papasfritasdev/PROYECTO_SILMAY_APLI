package ec.silmay.app.data.tiempo

import android.content.SharedPreferences
import androidx.core.content.edit
import ec.silmay.app.domain.tiempo.AnclaTiempo
import ec.silmay.app.domain.tiempo.CalculoTiempoConfiable
import ec.silmay.app.domain.tiempo.MarcaTiempo
import ec.silmay.app.domain.tiempo.RelojConfiable
import ec.silmay.app.domain.tiempo.UltimaMarca

/**
 * Reloj confiable de la app (HU-18 CA3). Guarda en disco el ancla de hora del servidor
 * (del `iat` del token de Firebase) y la última marca emitida, y delega el cálculo en
 * [CalculoTiempoConfiable]. Las fuentes del sistema se inyectan para poder probarlo:
 * en producción son `System.currentTimeMillis()`, `SystemClock.elapsedRealtime()` y
 * `Settings.Global.BOOT_COUNT`.
 */
class RelojConfiableAndroid(
    private val preferencias: SharedPreferences,
    private val relojDispositivo: () -> Long,
    private val elapsedRealtime: () -> Long,
    private val numeroArranque: () -> Int
) : RelojConfiable {

    companion object {
        const val ANCLA_SERVIDOR = "anclaServidorMs"
        const val ANCLA_ELAPSED = "anclaElapsedMs"
        const val ANCLA_ARRANQUE = "anclaArranque"
        const val ULTIMA_MARCA = "ultimaMarcaMs"
        const val ULTIMA_MARCA_ELAPSED = "ultimaMarcaElapsedMs"
        const val ULTIMA_MARCA_ARRANQUE = "ultimaMarcaArranque"
    }

    @Synchronized
    override fun marcar(): MarcaTiempo {
        val arranque = numeroArranque()
        val marca = CalculoTiempoConfiable.calcular(
            relojDispositivoMs = relojDispositivo(),
            elapsedRealtimeMs = elapsedRealtime(),
            numeroArranque = arranque,
            ancla = leerAncla(),
            ultimaMarca = leerUltimaMarca()
        )
        // La última marca solo avanza: una marca sospechosa "en el pasado" no la retrocede.
        // Un adelanto tampoco la mueve (DEF-03): si no, la marca siguiente tomaría la hora
        // adelantada como base y el adelanto dejaría de detectarse.
        val ultima = preferencias.getLong(ULTIMA_MARCA, -1L)
        if (marca.millis > ultima && !marca.adelantado) {
            preferencias.edit(commit = true) {
                putLong(ULTIMA_MARCA, marca.millis)
                putLong(ULTIMA_MARCA_ELAPSED, marca.elapsedRealtimeMs)
                putInt(ULTIMA_MARCA_ARRANQUE, arranque)
            }
        }
        return marca
    }

    /** Registra la hora del servidor observada ahora (p. ej. `iat` de un token recién emitido). */
    @Synchronized
    fun registrarAncla(servidorMillis: Long) {
        preferencias.edit(commit = true) {
            putLong(ANCLA_SERVIDOR, servidorMillis)
            putLong(ANCLA_ELAPSED, elapsedRealtime())
            putInt(ANCLA_ARRANQUE, numeroArranque())
        }
    }

    fun leerUltimaMarca(): UltimaMarca? {
        val millis = preferencias.getLong(ULTIMA_MARCA, -1L).takeIf { it >= 0L } ?: return null
        return UltimaMarca(
            millis = millis,
            elapsedRealtimeMs = preferencias.getLong(ULTIMA_MARCA_ELAPSED, -1L).takeIf { it >= 0L },
            numeroArranque = preferencias.getInt(ULTIMA_MARCA_ARRANQUE, -1).takeIf { it >= 0 }
        )
    }

    fun leerAncla(): AnclaTiempo? {
        if (!preferencias.contains(ANCLA_SERVIDOR)) return null
        return AnclaTiempo(
            servidorMillis = preferencias.getLong(ANCLA_SERVIDOR, 0L),
            elapsedRealtimeMs = preferencias.getLong(ANCLA_ELAPSED, 0L),
            numeroArranque = preferencias.getInt(ANCLA_ARRANQUE, -1)
        )
    }
}
