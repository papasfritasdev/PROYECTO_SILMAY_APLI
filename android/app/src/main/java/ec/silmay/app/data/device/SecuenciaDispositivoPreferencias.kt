package ec.silmay.app.data.device

import android.content.SharedPreferences
import androidx.core.content.edit
import ec.silmay.app.domain.repository.SecuenciaDispositivoRepository

/**
 * Correlativo del dispositivo persistido en disco (HU-18 CA4). Es por instalación (igual
 * que `deviceId`) y nunca se reinicia al cambiar de usuario, para que la web detecte
 * huecos por `deviceId`. `commit()` síncrono: un cierre forzado no puede repetir números.
 */
class SecuenciaDispositivoPreferencias(
    private val preferencias: SharedPreferences
) : SecuenciaDispositivoRepository {

    companion object {
        const val CLAVE = "secuenciaDispositivo"
    }

    @Synchronized
    override fun reservar(): Long {
        val siguiente = preferencias.getLong(CLAVE, 0L) + 1
        preferencias.edit(commit = true) { putLong(CLAVE, siguiente) }
        return siguiente
    }

    @Synchronized
    override fun liberar(secuencia: Long) {
        if (preferencias.getLong(CLAVE, 0L) == secuencia) {
            preferencias.edit(commit = true) { putLong(CLAVE, secuencia - 1) }
        }
    }
}
