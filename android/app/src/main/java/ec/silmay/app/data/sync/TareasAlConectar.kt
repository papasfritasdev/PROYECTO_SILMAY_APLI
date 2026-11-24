package ec.silmay.app.data.sync

import com.google.firebase.auth.FirebaseAuth
import ec.silmay.app.domain.repository.NetworkMonitor
import kotlinx.coroutines.CoroutineScope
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
    private val intervaloMinimoMs: Long = INTERVALO_MINIMO_MS
) {
    companion object {
        const val INTERVALO_MINIMO_MS = 10 * 60_000L
    }

    private val iniciado = AtomicBoolean(false)
    private val exclusion = Mutex()
    private var ultimaEjecucionMs: Long? = null
    private var ultimoUsuario: String? = null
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
                if (online) ejecutar(forzar = false)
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
        }
        true
    }
}
