package ec.silmay.app.data.sync

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/**
 * Sincronización en segundo plano sin abrir la app (HT-13, RNF-09, ADR-0004).
 * WorkManager lo ejecuta solo con red (restricción `CONNECTED`), respeta Doze y los
 * reinicios del dispositivo, y reintenta con backoff exponencial. La lógica vive en
 * [EjecutorSincronizacion].
 */
@HiltWorker
class SincronizacionWorker @AssistedInject constructor(
    @Assisted contexto: Context,
    @Assisted parametros: WorkerParameters,
    private val ejecutor: EjecutorSincronizacion
) : CoroutineWorker(contexto, parametros) {

    override suspend fun doWork(): Result =
        when (ejecutor.ejecutar()) {
            ResultadoSincronizacion.COMPLETADA -> Result.success()
            ResultadoSincronizacion.REINTENTAR -> Result.retry()
        }
}
