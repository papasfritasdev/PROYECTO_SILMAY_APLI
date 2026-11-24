package ec.silmay.app.data.sync

import android.content.SharedPreferences
import androidx.core.content.edit
import ec.silmay.app.domain.model.MetadatosControl
import ec.silmay.app.domain.model.RegistroRechazado
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val SEPARADOR = "|"

/**
 * Escritura hecha en este dispositivo cuya aceptación por el servidor aún no se verificó.
 * [revision] es la `revisionCliente` escrita (HT-13): 1 para un alta, > 1 para una
 * actualización del mismo documento.
 */
data class PendienteSync(
    val userId: String,
    val coleccion: String,
    val uuid: String,
    val revision: Long = MetadatosControl.REVISION_INICIAL
) {
    val esActualizacion: Boolean get() = revision > MetadatosControl.REVISION_INICIAL

    fun serializar(): String =
        listOf(userId, coleccion, uuid, revision.toString()).joinToString(SEPARADOR)

    companion object {
        /** Admite el formato de 3 campos anterior a HT-13 (equivale a la revisión inicial). */
        fun deserializar(valor: String): PendienteSync? {
            val partes = valor.split(SEPARADOR)
            if (partes.size !in 3..4 || partes.any { it.isBlank() }) return null
            val revision = if (partes.size == 4) {
                partes[3].toLongOrNull()?.takeIf { it >= MetadatosControl.REVISION_INICIAL }
                    ?: return null
            } else {
                MetadatosControl.REVISION_INICIAL
            }
            return PendienteSync(partes[0], partes[1], partes[2], revision)
        }
    }
}

internal fun RegistroRechazado.serializar(): String =
    listOf(
        userId, coleccion, uuid, revision.toString(),
        esActualizacion.toString(), detectadoEnMillis.toString()
    ).joinToString(SEPARADOR)

internal fun deserializarRechazado(valor: String): RegistroRechazado? {
    val partes = valor.split(SEPARADOR)
    if (partes.size != 6 || partes.any { it.isBlank() }) return null
    return RegistroRechazado(
        userId = partes[0],
        coleccion = partes[1],
        uuid = partes[2],
        revision = partes[3].toLongOrNull() ?: return null,
        esActualizacion = partes[4].toBooleanStrictOrNull() ?: return null,
        detectadoEnMillis = partes[5].toLongOrNull() ?: return null
    )
}

/**
 * Bitácora en disco de los registros pendientes de verificación (HT-07 §4) y de los
 * rechazados por el servidor (HU-08 CA3).
 *
 * La cola de mutaciones en sí la persiste y transmite en orden FIFO el SDK de Firestore
 * (ADR-0004); esta bitácora solo recuerda qué escrituras hay que verificar para detectar
 * rechazos PERMISSION_DENIED aunque la app se cierre o el dispositivo se reinicie antes
 * de que el servidor responda.
 */
interface BitacoraPendientes {
    fun agregar(pendiente: PendienteSync)
    fun quitar(pendiente: PendienteSync)
    fun listar(): List<PendienteSync>
    fun observar(): Flow<List<PendienteSync>>

    /** Retira el pendiente y lo registra como rechazado en una sola escritura atómica. */
    fun marcarRechazado(pendiente: PendienteSync, detectadoEnMillis: Long)
    fun listarRechazados(): List<RegistroRechazado>
    fun observarRechazados(): Flow<List<RegistroRechazado>>

    /** Quita un rechazo ya revisado por el usuario (HU-20). */
    fun descartarRechazado(rechazo: RegistroRechazado)

    /** Momento en que el servidor confirmó por última vez escrituras de este dispositivo. */
    fun registrarSincronizacion(momentoMillis: Long)
    fun observarUltimaSincronizacion(): Flow<Long?>
}

class BitacoraPendientesPreferencias(
    private val preferencias: SharedPreferences
) : BitacoraPendientes {

    companion object {
        const val CLAVE_PENDIENTES = "pendientes"
        const val CLAVE_RECHAZADOS = "rechazados"
        const val CLAVE_ULTIMA_SINCRONIZACION = "ultimaSincronizacion"
    }

    private val _pendientesFlow = MutableStateFlow<List<PendienteSync>>(emptyList())
    private val _rechazadosFlow = MutableStateFlow<List<RegistroRechazado>>(emptyList())
    private val _ultimaSincronizacionFlow = MutableStateFlow<Long?>(null)

    init {
        publicar()
    }

    override fun observar(): Flow<List<PendienteSync>> = _pendientesFlow.asStateFlow()

    override fun observarRechazados(): Flow<List<RegistroRechazado>> =
        _rechazadosFlow.asStateFlow()

    override fun observarUltimaSincronizacion(): Flow<Long?> = _ultimaSincronizacionFlow.asStateFlow()

    @Synchronized
    override fun registrarSincronizacion(momentoMillis: Long) {
        preferencias.edit(commit = true) { putLong(CLAVE_ULTIMA_SINCRONIZACION, momentoMillis) }
        publicar()
    }

    @Synchronized
    override fun agregar(pendiente: PendienteSync) {
        preferencias.edit(commit = true) {
            putStringSet(CLAVE_PENDIENTES, leer(CLAVE_PENDIENTES) + pendiente.serializar())
        }
        publicar()
    }

    @Synchronized
    override fun quitar(pendiente: PendienteSync) {
        preferencias.edit(commit = true) {
            putStringSet(CLAVE_PENDIENTES, sinPendiente(pendiente))
        }
        publicar()
    }

    @Synchronized
    override fun marcarRechazado(pendiente: PendienteSync, detectadoEnMillis: Long) {
        val rechazado = RegistroRechazado(
            userId = pendiente.userId,
            coleccion = pendiente.coleccion,
            uuid = pendiente.uuid,
            revision = pendiente.revision,
            esActualizacion = pendiente.esActualizacion,
            detectadoEnMillis = detectadoEnMillis
        )
        preferencias.edit(commit = true) {
            putStringSet(CLAVE_PENDIENTES, sinPendiente(pendiente))
            putStringSet(CLAVE_RECHAZADOS, leer(CLAVE_RECHAZADOS) + rechazado.serializar())
        }
        publicar()
    }

    @Synchronized
    override fun descartarRechazado(rechazo: RegistroRechazado) {
        preferencias.edit(commit = true) {
            putStringSet(
                CLAVE_RECHAZADOS,
                leer(CLAVE_RECHAZADOS).filterNot { deserializarRechazado(it) == rechazo }.toSet()
            )
        }
        publicar()
    }

    @Synchronized
    override fun listar(): List<PendienteSync> =
        leer(CLAVE_PENDIENTES).mapNotNull { PendienteSync.deserializar(it) }

    @Synchronized
    override fun listarRechazados(): List<RegistroRechazado> =
        leer(CLAVE_RECHAZADOS).mapNotNull { deserializarRechazado(it) }
            .sortedByDescending { it.detectadoEnMillis }

    /** Quita la entrada aunque se haya guardado con el formato anterior a HT-13. */
    private fun sinPendiente(pendiente: PendienteSync): Set<String> =
        leer(CLAVE_PENDIENTES).filterNot { PendienteSync.deserializar(it) == pendiente }.toSet()

    private fun publicar() {
        _pendientesFlow.value = listar()
        _rechazadosFlow.value = listarRechazados()
        _ultimaSincronizacionFlow.value = preferencias
            .getLong(CLAVE_ULTIMA_SINCRONIZACION, -1L)
            .takeIf { it >= 0L }
    }

    // getStringSet devuelve una instancia interna que no debe modificarse: siempre se copia.
    // Las escrituras usan commit() síncrono para sobrevivir a un cierre forzado inmediato.
    private fun leer(clave: String): Set<String> =
        preferencias.getStringSet(clave, emptySet())?.toSet() ?: emptySet()
}
