package ec.silmay.app.data.repository

import ec.silmay.app.data.sync.BitacoraPendientes
import ec.silmay.app.domain.model.RegistroRechazado
import ec.silmay.app.domain.repository.SincronizacionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Implementación del contrato de sincronización basada en la bitácora local en disco
 * (HU-07, HU-08). Consulta y observa los registros pendientes de confirmación en el
 * servidor y los rechazados por las Security Rules.
 */
class SincronizacionRepositoryImpl(
    private val bitacora: BitacoraPendientes
) : SincronizacionRepository {

    override suspend fun contarPendientes(userId: String): Int =
        bitacora.listar().count { it.userId == userId }

    override fun observarPendientes(userId: String): Flow<Int> =
        bitacora.observar().map { lista -> lista.count { it.userId == userId } }

    override fun observarRechazados(userId: String): Flow<List<RegistroRechazado>> =
        bitacora.observarRechazados().map { lista -> lista.filter { it.userId == userId } }
}
