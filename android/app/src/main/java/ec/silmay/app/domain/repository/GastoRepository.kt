package ec.silmay.app.domain.repository

import ec.silmay.app.domain.model.AppResult
import ec.silmay.app.domain.model.Gasto
import kotlinx.coroutines.flow.Flow

/**
 * Contrato de Dominio para gastos de campo (HU-06). Escritura local-primero con UUID v4
 * (`set()`); lectura desde la caché local para operar sin red.
 */
interface GastoRepository {
    suspend fun guardarGasto(gasto: Gasto): AppResult<String>

    /** Gastos del usuario con `fechaHora` en `[desdeMillis, hastaMillis)`, en vivo (HU-06 CA3). */
    fun observarGastos(userId: String, desdeMillis: Long, hastaMillis: Long): Flow<List<Gasto>>

    /** Consulta puntual del mismo rango (cierre de caja, HU-19). */
    suspend fun listarGastos(userId: String, desdeMillis: Long, hastaMillis: Long): AppResult<List<Gasto>>
}
