package ec.silmay.app.domain.repository

import ec.silmay.app.domain.model.AppResult
import ec.silmay.app.domain.model.RegistroPropio

/** Registros propios guardados en este equipo, incluidos los aún no enviados (HU-20). */
interface MisRegistrosRepository {
    suspend fun listar(userId: String, desdeMillis: Long, hastaMillis: Long): AppResult<List<RegistroPropio>>
}
