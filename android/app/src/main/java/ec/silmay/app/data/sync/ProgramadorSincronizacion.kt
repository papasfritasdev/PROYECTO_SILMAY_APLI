package ec.silmay.app.data.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

/** Programa la sincronización en segundo plano (HT-13). */
interface ProgramadorSincronizacion {
    /** Tras cada guardado: envía y concilia en cuanto haya red, aunque se cierre la app. */
    fun programarInmediata()

    /** Red de seguridad periódica (cada 15 min con red) para lo que quede pendiente. */
    fun programarPeriodica()
}

class ProgramadorSincronizacionWorkManager(
    private val contexto: Context
) : ProgramadorSincronizacion {

    companion object {
        const val TRABAJO_INMEDIATO = "silmay-sync-inmediata"
        const val TRABAJO_PERIODICO = "silmay-sync-periodica"
        const val BACKOFF_INICIAL_S = 30L
        const val PERIODO_MIN = 15L
    }

    private val conRed = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()

    override fun programarInmediata() {
        val solicitud = OneTimeWorkRequestBuilder<SincronizacionWorker>()
            .setConstraints(conRed)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_INICIAL_S, TimeUnit.SECONDS)
            .build()
        // KEEP: si ya hay uno encolado o corriendo, ese recorre la bitácora por rondas e
        // incluye este guardado; no se acumulan trabajos por cada registro.
        WorkManager.getInstance(contexto)
            .enqueueUniqueWork(TRABAJO_INMEDIATO, ExistingWorkPolicy.KEEP, solicitud)
    }

    override fun programarPeriodica() {
        val solicitud = PeriodicWorkRequestBuilder<SincronizacionWorker>(PERIODO_MIN, TimeUnit.MINUTES)
            .setConstraints(conRed)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_INICIAL_S, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(contexto)
            .enqueueUniquePeriodicWork(TRABAJO_PERIODICO, ExistingPeriodicWorkPolicy.KEEP, solicitud)
    }
}
