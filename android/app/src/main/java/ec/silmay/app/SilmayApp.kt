package ec.silmay.app

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import dagger.hilt.android.HiltAndroidApp
import ec.silmay.app.data.sync.ConciliadorSincronizacion
import ec.silmay.app.data.sync.ProgramadorSincronizacion
import javax.inject.Inject

@HiltAndroidApp
class SilmayApp : Application(), Configuration.Provider {

    @Inject
    lateinit var conciliador: ConciliadorSincronizacion

    @Inject
    lateinit var programador: ProgramadorSincronizacion

    @Inject
    lateinit var fabricaWorkers: HiltWorkerFactory

    // WorkManager se inicializa bajo demanda con la fábrica de Hilt (el inicializador por
    // defecto se retira en el manifiesto), para inyectar dependencias en los workers.
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(fabricaWorkers)
            .build()

    override fun onCreate() {
        super.onCreate()
        // HT-07: verifica la cola pendiente de sesiones anteriores en cuanto haya sesión.
        conciliador.iniciar()
        // HT-13: red de seguridad periódica para sincronizar con la app cerrada.
        programador.programarPeriodica()
    }
}
