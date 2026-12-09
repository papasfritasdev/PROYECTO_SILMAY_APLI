package ec.silmay.app.data.sync

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import ec.silmay.app.domain.model.MetadatosControl
import ec.silmay.app.domain.repository.AuditoriaRechazosRepository
import ec.silmay.app.domain.repository.NetworkMonitor
import ec.silmay.app.domain.repository.OperacionRechazada
import ec.silmay.app.domain.sync.Reloj
import ec.silmay.app.domain.sync.ResolucionPendiente
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.cancellation.CancellationException

/**
 * Verifica las escrituras de la [BitacoraPendientes] cuando el SDK terminó de vaciar su
 * cola FIFO y audita los rechazos de las Security Rules (HT-07 §4, HT-13, HU-08 CA3).
 *
 * Por qué no basta con escuchar el `Task` de `set()`: ese callback se pierde si la app se
 * cierra antes de que el servidor responda; el SDK reenvía la mutación en la siguiente
 * sesión y la descarta en silencio si es rechazada. Tras `waitForPendingWrites()` (que
 * también abarca escrituras de sesiones anteriores) se lee cada documento desde el
 * servidor:
 * - no existe, o su lectura es denegada (las reglas solo permiten leer registros propios
 *   existentes): el alta fue rechazada;
 * - existe pero su `revisionCliente` es menor que la escrita: la actualización fue
 *   rechazada (las reglas exigen revisión + 1 en cada cambio);
 * - en otro caso, se aceptó.
 *
 * Un rechazo se audita con `registrarRechazo` y queda en la bitácora como "Rechazado"
 * para mostrarlo al usuario. Se activa al iniciar o restaurar la sesión, al recuperar la
 * red, tras cada guardado y desde el `SincronizacionWorker` con la app cerrada. Un
 * [Mutex] impide dos conciliaciones simultáneas (y por tanto auditorías duplicadas).
 */
class ConciliadorSincronizacion(
    private val firestore: FirebaseFirestore,
    private val auth: FirebaseAuth,
    private val bitacora: BitacoraPendientes,
    private val auditoria: AuditoriaRechazosRepository,
    private val alcance: CoroutineScope,
    private val networkMonitor: NetworkMonitor? = null,
    private val reloj: Reloj = RelojSistema(),
    private val esPermisoDenegado: (Exception) -> Boolean = ::esPermisoDenegadoFirestore
) {
    companion object {
        const val REINTENTO_INICIAL_MS = 30_000L
        const val REINTENTO_MAXIMO_MS = 15 * 60_000L
    }

    /**
     * OBS-08: se invoca cuando una conciliación encuentra escrituras rechazadas. Un rechazo
     * suele ser la primera señal de una baja o revocación, así que la app revalida la cuenta
     * en ese momento en lugar de esperar al intervalo de [TareasAlConectar].
     */
    @Volatile
    var alDetectarRechazo: (() -> Unit)? = null

    private val solicitudes = Channel<Unit>(Channel.CONFLATED)
    private val iniciado = AtomicBoolean(false)
    private val exclusion = Mutex()

    fun iniciar() {
        if (!iniciado.compareAndSet(false, true)) return

        auth.addAuthStateListener { if (it.currentUser != null) solicitar() }

        if (networkMonitor != null) {
            alcance.launch {
                networkMonitor.esOnline.collect { online ->
                    if (online && auth.currentUser != null) {
                        solicitar()
                    }
                }
            }
        }

        alcance.launch {
            var espera = REINTENTO_INICIAL_MS
            for (solicitud in solicitudes) {
                val quedanIndeterminados = try {
                    conciliar()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    true
                }
                if (quedanIndeterminados) {
                    alcance.launch {
                        delay(espera)
                        solicitar()
                    }
                    espera = (espera * 2).coerceAtMost(REINTENTO_MAXIMO_MS)
                } else {
                    espera = REINTENTO_INICIAL_MS
                }
            }
        }
    }

    fun solicitar() {
        solicitudes.trySend(Unit)
    }

    /** `true` si el usuario activo tiene escrituras sin verificar en la bitácora. */
    fun hayPendientesDelUsuarioActivo(): Boolean {
        val uid = auth.currentUser?.uid ?: return false
        return bitacora.listar().any { it.userId == uid }
    }

    /**
     * Concilia los pendientes del usuario activo. Suspende mientras el SDK tenga
     * mutaciones sin respuesta del servidor (p. ej. sin red).
     *
     * @return `true` si quedaron pendientes sin poder resolverse.
     */
    suspend fun conciliar(): Boolean = exclusion.withLock {
        val uid = auth.currentUser?.uid ?: return@withLock false
        // La lista se toma ANTES de esperar la cola: waitForPendingWrites() solo cubre las
        // escrituras ya emitidas, así que una agregada durante la espera podría leerse del
        // servidor antes de llegar y tomarse por rechazada. Esas quedan para la siguiente ronda.
        val pendientes = bitacora.listar().filter { it.userId == uid }
        if (pendientes.isEmpty()) return@withLock false

        firestore.waitForPendingWrites().await()

        var quedanIndeterminados = false
        var confirmados = 0
        var rechazados = 0
        for (pendiente in pendientes) {
            when (resolver(pendiente)) {
                ResolucionPendiente.CONFIRMADO -> {
                    bitacora.quitar(pendiente)
                    confirmados++
                }
                ResolucionPendiente.RECHAZADO -> {
                    rechazados++
                    val operacion = if (pendiente.esActualizacion) {
                        OperacionRechazada.UPDATE
                    } else {
                        OperacionRechazada.CREATE
                    }
                    val auditado = auditoria.registrarRechazo(
                        pendiente.coleccion,
                        pendiente.uuid,
                        operacion
                    )
                    // Si la auditoría falla (p. ej. se cayó la red), se reintenta luego.
                    if (auditado) {
                        bitacora.marcarRechazado(pendiente, reloj.ahoraMillis())
                    } else {
                        quedanIndeterminados = true
                    }
                }
                ResolucionPendiente.INDETERMINADO -> quedanIndeterminados = true
            }
        }
        if (confirmados > 0) bitacora.registrarSincronizacion(reloj.ahoraMillis())
        if (rechazados > 0) alDetectarRechazo?.invoke()
        quedanIndeterminados
    }

    private suspend fun resolver(pendiente: PendienteSync): ResolucionPendiente {
        return try {
            val snapshot = firestore.collection(pendiente.coleccion)
                .document(pendiente.uuid)
                .get(Source.SERVER)
                .await()
            val existe = snapshot.exists()
            ResolucionPendiente.resolver(
                existeEnServidor = existe,
                lecturaDenegada = false,
                revisionServidor = if (existe) snapshot.getLong(MetadatosControl.REVISION_CLIENTE) else null,
                revisionEsperada = pendiente.revision
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ResolucionPendiente.resolver(
                existeEnServidor = null,
                lecturaDenegada = esPermisoDenegado(e),
                revisionEsperada = pendiente.revision
            )
        }
    }
}

/** Rechazo de Security Rules. Aislado porque `Code` no puede cargarse en la JVM de pruebas. */
fun esPermisoDenegadoFirestore(error: Exception): Boolean =
    error is FirebaseFirestoreException &&
        error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
