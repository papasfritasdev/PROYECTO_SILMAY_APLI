package ec.silmay.app

import android.app.Activity
import android.app.Application
import android.os.Bundle
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import dagger.hilt.android.HiltAndroidApp
import ec.silmay.app.data.sync.ConciliadorSincronizacion
import ec.silmay.app.data.sync.ProgramadorSincronizacion
import ec.silmay.app.data.sync.TareasAlConectar
import javax.inject.Inject

@HiltAndroidApp
class SilmayApp : Application(), Configuration.Provider {

    @Inject
    lateinit var conciliador: ConciliadorSincronizacion

    @Inject
    lateinit var programador: ProgramadorSincronizacion

    @Inject
    lateinit var fabricaWorkers: HiltWorkerFactory

    @Inject
    lateinit var tareasAlConectar: TareasAlConectar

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
        // HU-18 CA3 / HU-07 CA4: hora del servidor y catálogos al día al conectar.
        tareasAlConectar.iniciar()
        // OBS-08: una baja se nota al volver a la app, cada 10 min con ella abierta y en
        // cuanto el servidor rechaza una escritura, no solo al recuperar la red.
        conciliador.alDetectarRechazo = tareasAlConectar::alRechazarEscritura
        registerActivityLifecycleCallbacks(ObservadorPrimerPlano(tareasAlConectar::alCambiarVisibilidad))
    }
}

/**
 * Cuenta las actividades iniciadas para saber si la app está en primer plano, sin depender
 * de `lifecycle-process`. Un giro de pantalla para y vuelve a iniciar la actividad, pero el
 * `onStart` de la nueva llega antes del `onStop` de la anterior, así que no se avisa dos veces.
 */
internal class ObservadorPrimerPlano(
    private val alCambiar: (visible: Boolean) -> Unit
) : Application.ActivityLifecycleCallbacks {
    private var iniciadas = 0

    override fun onActivityStarted(activity: Activity) {
        if (iniciadas++ == 0) alCambiar(true)
    }

    override fun onActivityStopped(activity: Activity) {
        if (iniciadas > 0 && --iniciadas == 0) alCambiar(false)
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    override fun onActivityResumed(activity: Activity) = Unit
    override fun onActivityPaused(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit
}
