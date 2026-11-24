package ec.silmay.app.presentation.sincronizacion

import androidx.compose.runtime.compositionLocalOf
import ec.silmay.app.domain.model.EstadoSincronizacion

/** Situación que comunica la barra de sincronización (HU-08 CA1/CA3, guía §5). */
enum class TonoSincronizacion {
    /** Hay registros rechazados: requiere la atención del usuario. Tiene prioridad. */
    RECHAZADOS,

    /** Sin conexión: lo capturado queda guardado en el teléfono. */
    SIN_RED,

    /** Con conexión y registros por enviar o verificar. */
    ENVIANDO,

    /** Todo lo capturado está confirmado por el servidor. */
    AL_DIA
}

fun tonoSincronizacion(online: Boolean, estado: EstadoSincronizacion): TonoSincronizacion = when {
    estado.rechazados > 0 -> TonoSincronizacion.RECHAZADOS
    !online -> TonoSincronizacion.SIN_RED
    estado.pendientes > 0 -> TonoSincronizacion.ENVIANDO
    else -> TonoSincronizacion.AL_DIA
}

/** Datos que la barra necesita en cualquier pantalla de la sesión autenticada. */
data class DatosBarraSincronizacion(
    val online: Boolean,
    val estado: EstadoSincronizacion,
    /** HU-20: con rechazados, tocar la barra abre "Mis registros" en lugar de sincronizar. */
    val onVerRegistros: (() -> Unit)? = null,
    val onSincronizar: () -> Unit
) {
    val tono: TonoSincronizacion get() = tonoSincronizacion(online, estado)
}

/** Provisto por el grafo de navegación cuando hay sesión; `null` en el login. */
val LocalBarraSincronizacion = compositionLocalOf<DatosBarraSincronizacion?> { null }
