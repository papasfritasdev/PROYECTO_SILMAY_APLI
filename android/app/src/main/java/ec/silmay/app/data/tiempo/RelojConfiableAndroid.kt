package ec.silmay.app.data.tiempo

import android.content.SharedPreferences
import androidx.core.content.edit
import ec.silmay.app.domain.tiempo.AnclaTiempo
import ec.silmay.app.domain.tiempo.CalculoTiempoConfiable
import ec.silmay.app.domain.tiempo.MarcaTiempo
import ec.silmay.app.domain.tiempo.RelojConfiable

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
    }

    @Synchronized
    override fun marcar(): MarcaTiempo {
        val marca = CalculoTiempoConfiable.calcular(
            relojDispositivoMs = relojDispositivo(),
            elapsedRealtimeMs = elapsedRealtime(),
            numeroArranque = numeroArranque(),
            ancla = leerAncla(),
            ultimaMarcaMs = preferencias.getLong(ULTIMA_MARCA, -1L).takeIf { it >= 0L }
        )
        // La última marca solo avanza: una marca sospechosa "en el pasado" no la retrocede.
        val ultima = preferencias.getLong(ULTIMA_MARCA, -1L)
        if (marca.millis > ultima) {
            preferencias.edit(commit = true) { putLong(ULTIMA_MARCA, marca.millis) }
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

    fun leerAncla(): AnclaTiempo? {
        if (!preferencias.contains(ANCLA_SERVIDOR)) return null
        return AnclaTiempo(
            servidorMillis = preferencias.getLong(ANCLA_SERVIDOR, 0L),
            elapsedRealtimeMs = preferencias.getLong(ANCLA_ELAPSED, 0L),
            numeroArranque = preferencias.getInt(ANCLA_ARRANQUE, -1)
        )
    }
}
