package ec.silmay.app.domain.usecase

import ec.silmay.app.domain.model.AppResult
import ec.silmay.app.domain.repository.JornadaRepository

/**
 * Horómetro de referencia de una máquina (HU-18 CA1): el mayor entre el acumulado del
 * servidor (`maquinaria.horometroActual`, que actualiza `procesarJornada`) y el último
 * cierre local del operador aún no sincronizado. El horómetro no retrocede, así que el
 * valor válido para la nueva jornada es el máximo conocido.
 *
 * Puro Kotlin (Clean Architecture estricta).
 */
class ObtenerHorometroReferenciaUseCase(
    private val jornadaRepository: JornadaRepository
) {
    /** `null` si la máquina no existe en la caché ni tiene cierres locales. */
    suspend operator fun invoke(userId: String, maquinaId: String): Double? {
        val servidor = (jornadaRepository.obtenerUltimoHorometroMaquina(maquinaId) as? AppResult.Success)?.data
        val local = (jornadaRepository.obtenerUltimoHorometroFinalLocal(userId, maquinaId) as? AppResult.Success)?.data
        return listOfNotNull(servidor, local).maxOrNull()
    }

    /**
     * Horómetro oficial de la máquina (`maquinaria.horometroActual`), sin cierres locales.
     * Es el piso de la apertura (DEF-02): permite corregir a la baja un cierre local mal
     * digitado sin dejar que el horómetro retroceda respecto del valor oficial.
     */
    suspend fun oficial(maquinaId: String): Double? =
        (jornadaRepository.obtenerUltimoHorometroMaquina(maquinaId) as? AppResult.Success)?.data

}
