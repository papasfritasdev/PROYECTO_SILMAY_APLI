package ec.silmay.app.domain.repository

import ec.silmay.app.domain.model.EstadoSincronizacion
import ec.silmay.app.domain.model.RegistroRechazado
import kotlinx.coroutines.flow.Flow

/**
 * Contrato de Dominio para el estado de sincronización y control de cola offline (HU-07, HU-08).
 * Permite conocer y observar los registros pendientes de subir a la nube para proteger la sesión del usuario.
 * Cero dependencias de Android SDK o Firebase SDK (Clean Architecture estricta).
 */
interface SincronizacionRepository {
    /**
     * Retorna la cantidad de registros operativos pendientes de confirmación en servidor
     * para el usuario especificado.
     */
    suspend fun contarPendientes(userId: String): Int

    /**
     * Indica si el usuario tiene registros pendientes de subir a la nube.
     */
    suspend fun tienePendientes(userId: String): Boolean = contarPendientes(userId) > 0

    /**
     * Flujo reactivo que emite en tiempo real la cantidad de registros pendientes
     * para el usuario indicado (HU-08 CA1).
     */
    fun observarPendientes(userId: String): Flow<Int>

    /**
     * Flujo reactivo de los registros del usuario que el servidor rechazó al sincronizar,
     * para mostrarlos con estado "Rechazado" (HU-08 CA3).
     */
    fun observarRechazados(userId: String): Flow<List<RegistroRechazado>>

    /** Resumen reactivo (pendientes, rechazados, último envío) para la barra de estado. */
    fun observarEstado(userId: String): Flow<EstadoSincronizacion>

    /** Pide sincronizar ya: envío en segundo plano y verificación de lo pendiente (HU-08 CA1). */
    fun solicitarSincronizacion()

    /** UUIDs del usuario cuya escritura aún no se verificó en el servidor ("Mis registros"). */
    fun observarPendientesIds(userId: String): Flow<Set<String>>

    /**
     * Quita un rechazo de la lista una vez revisado (HU-20). Ya quedó auditado en el servidor
     * (`registrarRechazo`), así que descartarlo del equipo no pierde la evidencia.
     */
    fun descartarRechazado(rechazo: RegistroRechazado)
}
