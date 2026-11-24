package ec.silmay.app.domain.model

/**
 * Resumen del estado de sincronización del usuario para la barra de estado visible en
 * todas las pantallas (HU-08 CA1/CA3, HU-20).
 *
 * @param pendientes escrituras guardadas en el dispositivo aún no verificadas en el servidor.
 * @param rechazados registros que las Security Rules rechazaron (requieren atención).
 * @param ultimaSincronizacionMillis último momento en que el servidor confirmó registros
 *        de este dispositivo; `null` si aún no hubo ninguno.
 * Puro Kotlin.
 */
data class EstadoSincronizacion(
    val pendientes: Int = 0,
    val rechazados: Int = 0,
    val ultimaSincronizacionMillis: Long? = null
)
