package ec.silmay.app.domain.repository

import ec.silmay.app.domain.model.AppResult
import ec.silmay.app.domain.model.Jornada

/**
 * Contrato de Dominio para la persistencia y consulta local de jornadas (HU-04).
 * Cero dependencias de Android SDK o Firebase SDK (Clean Architecture estricta).
 */
interface JornadaRepository {
    /**
     * Guarda o actualiza una jornada en disco de forma local-primero.
     * Retorna el UUID de la jornada persistida.
     */
    suspend fun guardarJornada(jornada: Jornada): AppResult<String>

    /**
     * Obtiene la jornada en estado 'abierta' perteneciente al usuario especificado.
     * Si no existe ninguna jornada abierta, retorna `null`.
     */
    suspend fun obtenerJornadaAbierta(userId: String): AppResult<Jornada?>

    /**
     * Obtiene una jornada específica por su UUID único.
     */
    suspend fun obtenerJornadaPorUuid(uuid: String): AppResult<Jornada?>

    /**
     * Horómetro acumulado de la máquina según el servidor (`maquinaria.horometroActual`,
     * que actualiza `procesarJornada`), leído de la caché local.
     */
    suspend fun obtenerUltimoHorometroMaquina(maquinaId: String): AppResult<Double?>

    /**
     * Mayor horómetro final de las jornadas cerradas de este usuario para la máquina, aunque
     * aún no se hayan sincronizado (HU-18 CA1). `null` si no hay ninguna.
     */
    suspend fun obtenerUltimoHorometroFinalLocal(userId: String, maquinaId: String): AppResult<Double?>
}
