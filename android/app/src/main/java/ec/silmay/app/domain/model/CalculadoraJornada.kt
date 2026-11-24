package ec.silmay.app.domain.model

import kotlin.math.round

/**
 * Resultado del cálculo aritmético y validación de cierre de jornada (RF-09, docs/business-formulas.md §1).
 */
data class CalculoCierreJornada(
    val horasBrutas: Double,
    val horasRestadas: Double,
    val horasEfectivas: Double,
    val deltaHorometro: Double,
    val tieneFallaCritica: Boolean
)

/**
 * Lógica matemática pura para el cálculo de horas y desgaste mecánico de maquinaria.
 * Implementa las fórmulas oficiales y los mensajes del catálogo. Puro Kotlin.
 *
 * Sprint 4 (HU-18): se elimina el piso artificial de 0,1 h del Sprint 3 (alteraba las
 * horas facturadas); una jornada de menos de 0,1 h se rechaza con MSG-19.
 */
object CalculadoraJornada {

    private const val MILISEGUNDOS_POR_HORA = 3_600_000.0

    /** Mínima unidad de reporte (1 decimal de hora = 6 minutos). */
    const val DURACION_MINIMA_HORAS = 0.1

    /** Redondeo a 1 decimal (empates al par); `procesarJornada` usa el mismo criterio. */
    fun redondearUnDecimal(valor: Double): Double =
        round(valor * 10.0) / 10.0

    /** Horas entre dos instantes con 1 decimal. */
    fun horasEntre(desdeMillis: Long, hastaMillis: Long): Double =
        redondearUnDecimal((hastaMillis - desdeMillis) / MILISEGUNDOS_POR_HORA)

    /**
     * Valida y calcula las métricas obligatorias para el cierre de una jornada de trabajo.
     * Retorna [AppResult.Success] con las métricas o [AppResult.Error] con el mensaje canónico.
     * Las deducciones deben venir cerradas y con duración > 0 (las genera el sistema).
     */
    fun calcularCierre(
        horaInicioMillis: Long,
        horaSalidaMillis: Long,
        horometroInicial: Double,
        horometroFinal: Double,
        deducciones: List<Deduccion>
    ): AppResult<CalculoCierreJornada> {
        // 1. Regla: horaSalida > horaInicio (MSG-11)
        if (horaSalidaMillis <= horaInicioMillis) {
            return AppResult.Error(AppMessage.MSG_11)
        }

        // 2. Regla: horometroFinal > horometroInicial (MSG-05)
        if (horometroFinal <= horometroInicial) {
            return AppResult.Error(AppMessage.MSG_05)
        }

        // 3. Regla: deducción por falla técnica exige descripción >= 10 caracteres (MSG-06)
        if (deducciones.any { it.esFalla && (it.descripcion?.trim()?.length ?: 0) < 10 }) {
            return AppResult.Error(AppMessage.MSG_06)
        }

        // 4. Regla 4 de business-formulas §1.2: cada deducción > 0 (y ninguna en curso).
        if (deducciones.any { it.enCurso || it.duracionHoras <= 0.0 }) {
            return AppResult.Error(AppMessage.MSG_12)
        }

        // 5. Duración mínima (MSG-19: 6 minutos) sobre la duración real, antes de redondear:
        //    si se comparara la ya redondeada, 3 minutos pasarían como 0,1 h.
        if ((horaSalidaMillis - horaInicioMillis) / MILISEGUNDOS_POR_HORA < DURACION_MINIMA_HORAS) {
            return AppResult.Error(AppMessage.MSG_19)
        }
        val horasBrutas = horasEntre(horaInicioMillis, horaSalidaMillis)

        // 6. Horas Restadas < Horas Brutas (MSG-12)
        val horasRestadas = redondearUnDecimal(deducciones.sumOf { it.duracionHoras })
        if (horasRestadas >= horasBrutas && deducciones.isNotEmpty()) {
            return AppResult.Error(AppMessage.MSG_12)
        }

        // 7. Horas Efectivas = Horas Brutas - Horas Restadas
        val horasEfectivas = redondearUnDecimal(horasBrutas - horasRestadas)

        // 8. Delta Horómetro = Horómetro Final - Horómetro Inicial
        val deltaHorometro = redondearUnDecimal(horometroFinal - horometroInicial)

        // 9. Detección de Falla Crítica
        val tieneFallaCritica = deducciones.any { it.esFalla && it.severidad == SeveridadFalla.CRITICA }

        return AppResult.Success(
            CalculoCierreJornada(
                horasBrutas = horasBrutas,
                horasRestadas = horasRestadas,
                horasEfectivas = horasEfectivas,
                deltaHorometro = deltaHorometro,
                tieneFallaCritica = tieneFallaCritica
            )
        )
    }

    /**
     * Coherencia entre el desgaste del motor y el tiempo declarado (HU-18 CA2).
     * El motor puede estar apagado en pausas (almuerzo, falla) o encendido (traslado), así
     * que el Δ horómetro debe caer entre las horas efectivas y las brutas, con [tolerancia].
     * No bloquea el cierre: lo marca para revisión.
     */
    fun evaluarCoherenciaHorometro(calculo: CalculoCierreJornada, tolerancia: Double): List<MotivoRevision> =
        buildList {
            val margen = tolerancia + 1e-9
            if (calculo.deltaHorometro > calculo.horasBrutas + margen) add(MotivoRevision.DELTA_SUPERA_JORNADA)
            if (calculo.deltaHorometro < calculo.horasEfectivas - margen) add(MotivoRevision.DELTA_INFERIOR_A_EFECTIVAS)
        }
}
