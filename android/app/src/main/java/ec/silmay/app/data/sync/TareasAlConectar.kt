package ec.silmay.app.data.sync

import com.google.firebase.auth.FirebaseAuth
import ec.silmay.app.domain.repository.NetworkMonitor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.cancellation.CancellationException

/**
 * Tareas que requieren red y se ejecutan al iniciar sesión o al recuperar la conexión:
 *
 * 1. Renovar el ancla de hora del servidor (HU-18 CA3) con el `iat` de un token recién
 *    emitido por Firebase Auth.
 * 2. Actualizar desde el servidor catálogos, maquinaria y parámetros (HU-07 CA2/CA4).
 * 3. Revalidar la cuenta con el servidor (HU-17): renueva el plazo de la sesión offline o
 *    detecta la baja o la revocación.
 *
 * Se limita a una ejecución cada [intervaloMinimoMs] salvo al entrar un usuario nuevo,
 * para no consumir datos ni batería en redes intermitentes (RNF-04).
 *
 * OBS-08: la revalidación de la cuenta (paso 3) también corre sola, sin esperar a perder
 * y recuperar la red: al volver la app a primer plano (como mucho una vez por
 * [intervaloRevalidacionMs]), cada [intervaloMinimoMs] mientras la app esté visible y de
 * inmediato cuando el servidor rechaza una escritura (una baja se ve primero así).
 */
class TareasAlConectar(
    private val auth: FirebaseAuth,
    private val networkMonitor: NetworkMonitor,
    private val alcance: CoroutineScope,
    private val obtenerHoraServidorMs: suspend () -> Long?,
    private val registrarAnclaHora: (Long) -> Unit,
    private val actualizarCatalogos: suspend () -> Boolean,
    private val revalidarSesion: suspend (uid: String) -> Unit,
    /** El SDK de Auth cerró la sesión de [uid] sin que la app lo pidiera (o por un logout). */
    private val alPerderSesion: suspend (uid: String) -> Unit = {},
    private val relojMonotonicoMs: () -> Long,
    private val intervaloMinimoMs: Long = INTERVALO_MINIMO_MS,
    private val intervaloRevalidacionMs: Long = INTERVALO_REVALIDACION_MS
) {
    companion object {
        const val INTERVALO_MINIMO_MS = 10 * 60_000L
        const val INTERVALO_REVALIDACION_MS = 60_000L
    }

    private val iniciado = AtomicBoolean(false)
    private val exclusion = Mutex()
    private var ultimaEjecucionMs: Long? = null
    private var ultimoUsuario: String? = null
    private var ultimaRevalidacionMs: Long? = null
    private var usuarioRevalidado: String? = null
    private var periodica: Job? = null
    @Volatile
    private var uidObservado: String? = null

    fun iniciar() {
        if (!iniciado.compareAndSet(false, true)) return
        auth.addAuthStateListener { sesion ->
            val uid = sesion.currentUser?.uid
            val anterior = uidObservado
            uidObservado = uid
            // HU-17 CA3: Firebase cierra la sesión al recibir USER_DISABLED o un token revocado.
            if (uid == null && anterior != null) {
                alcance.launch { alPerderSesion(anterior) }
            }
            if (uid != null && uid != ultimoUsuario) {
                alcance.launch { ejecutar(forzar = true) }
            }
        }
        alcance.launch {
            networkMonitor.esOnline.collect { online ->
                // Dentro del intervalo del ciclo completo, al menos se revalida la cuenta (OBS-08).
                if (online && !ejecutar(forzar = false)) revalidarCuenta(forzar = false)
            }
        }
    }

    /** @return `true` si se ejecutaron las tareas (no se omitieron por el intervalo). */
    suspend fun ejecutar(forzar: Boolean): Boolean = exclusion.withLock {
        val uid = auth.currentUser?.uid ?: return@withLock false
        if (!networkMonitor.estaConectado()) return@withLock false
        val ahora = relojMonotonicoMs()
        val ultima = ultimaEjecucionMs
        val usuarioNuevo = uid != ultimoUsuario
        if (!forzar && !usuarioNuevo && ultima != null && ahora - ultima < intervaloMinimoMs) {
            return@withLock false
        }

        var exito = true
        // Primero la revalidación: si la cuenta fue deshabilitada, el primer token forzado
        // falla y Firebase cierra la sesión; aquí se captura el motivo exacto (baja o revocación).
        try {
            revalidarSesion(uid)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            exito = false
        }
        try {
            obtenerHoraServidorMs()?.let(registrarAnclaHora) ?: run { exito = false }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            exito = false
        }
        if (!actualizarCatalogos()) exito = false

        // Solo un ciclo completo cuenta para el intervalo: si falló, se reintenta al reconectar.
        if (exito) {
            ultimaEjecucionMs = ahora
            ultimoUsuario = uid
            ultimaRevalidacionMs = ahora
            usuarioRevalidado = uid
        }
        true
    }

    /**
     * OBS-08: solo la revalidación de la cuenta. Sin [forzar], se omite si ya se revalidó
     * hace menos de [intervaloRevalidacionMs].
     *
     * @return `true` si se consultó al servidor.
     */
    suspend fun revalidarCuenta(forzar: Boolean): Boolean = exclusion.withLock {
        val uid = auth.currentUser?.uid ?: return@withLock false
        if (!networkMonitor.estaConectado()) return@withLock false
        val ahora = relojMonotonicoMs()
        val ultima = ultimaRevalidacionMs
        if (!forzar && uid == usuarioRevalidado && ultima != null && ahora - ultima < intervaloRevalidacionMs) {
            return@withLock false
        }
        try {
            revalidarSesion(uid)
            ultimaRevalidacionMs = ahora
            usuarioRevalidado = uid
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Sin respuesta del servidor: se reintenta en la próxima oportunidad.
        }
        true
    }

    /**
     * OBS-08: la app pasó a primer plano ([visible] `true`) o dejó de verse. Mientras se
     * ve, revalida al entrar y repite el ciclo completo cada [intervaloMinimoMs].
     */
    @Synchronized
    fun alCambiarVisibilidad(visible: Boolean) {
        periodica?.cancel()
        periodica = null
        if (!visible) return
        periodica = alcance.launch {
            revalidarCuenta(forzar = false)
            while (isActive) {
                delay(intervaloMinimoMs)
                ejecutar(forzar = false)
            }
        }
    }

    /** OBS-08: el servidor rechazó una escritura; puede ser una baja o una revocación. */
    fun alRechazarEscritura() {
        alcance.launch { revalidarCuenta(forzar = true) }
    }
}
