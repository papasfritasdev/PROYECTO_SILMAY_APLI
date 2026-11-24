package ec.silmay.app.data.sync

import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.cancellation.CancellationException

/** Resultado de una ejecución de sincronización en segundo plano (HT-13). */
enum class ResultadoSincronizacion {
    /** No quedan escrituras del usuario por verificar (o no hay sesión). */
    COMPLETADA,

    /** Quedan escrituras sin resolver: WorkManager debe reintentar con backoff. */
    REINTENTAR
}

/**
 * Lógica del `SincronizacionWorker`, separada para poder probarla en la JVM (HT-13).
 *
 * Con la app cerrada, el proceso que levanta WorkManager inicializa Firestore y su cola
 * persistente de mutaciones: el SDK transmite los pendientes en orden FIFO y aquí se
 * espera a que termine y se concilian los resultados (rechazos auditados). Se repite por
 * rondas porque pueden llegar escrituras nuevas mientras se concilia.
 *
 * @param tiempoMaximoRondaMs límite por ronda; WorkManager detiene a los 10 min y una red
 *        intermitente puede dejar `waitForPendingWrites()` suspendido indefinidamente.
 */
class EjecutorSincronizacion(
    private val conciliador: ConciliadorSincronizacion,
    private val tiempoMaximoRondaMs: Long = TIEMPO_MAXIMO_RONDA_MS,
    private val maximoRondas: Int = MAXIMO_RONDAS
) {
    companion object {
        const val TIEMPO_MAXIMO_RONDA_MS = 4 * 60_000L
        const val MAXIMO_RONDAS = 3
    }

    suspend fun ejecutar(): ResultadoSincronizacion {
        repeat(maximoRondas) {
            if (!conciliador.hayPendientesDelUsuarioActivo()) {
                return ResultadoSincronizacion.COMPLETADA
            }
            val quedanIndeterminados = try {
                withTimeoutOrNull(tiempoMaximoRondaMs) { conciliador.conciliar() }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return ResultadoSincronizacion.REINTENTAR
            }
            // null = se agotó el tiempo de la ronda (sin red estable).
            if (quedanIndeterminados != false) return ResultadoSincronizacion.REINTENTAR
        }
        return if (conciliador.hayPendientesDelUsuarioActivo()) {
            ResultadoSincronizacion.REINTENTAR
        } else {
            ResultadoSincronizacion.COMPLETADA
        }
    }
}
