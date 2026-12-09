package ec.silmay.app.domain.usecase

import ec.silmay.app.domain.model.AppMessage
import ec.silmay.app.domain.model.AppResult
import ec.silmay.app.domain.model.CalculadoraJornada
import ec.silmay.app.domain.model.CalculoCierreJornada
import ec.silmay.app.domain.model.EstadoJornada
import ec.silmay.app.domain.model.Jornada
import ec.silmay.app.domain.model.MotivoRevision
import ec.silmay.app.domain.repository.CatalogoRepository
import ec.silmay.app.domain.repository.JornadaRepository
import ec.silmay.app.domain.tiempo.CalculoTiempoConfiable
import ec.silmay.app.domain.tiempo.RelojConfiable

/**
 * Parámetros para el cierre de una jornada (HU-04 CA2/CA3, HU-18).
 * La hora de salida y las deducciones no son parámetros: las fija el sistema.
 */
data class CerrarJornadaParams(
    val jornadaUuid: String,
    val horometroFinal: Double,
    val observaciones: String? = null,
    /** DEF-02: obligatorio si el Δ horómetro supera las horas brutas + tolerancia (MSG-37). */
    val motivoExceso: String? = null
)

/** Resultado calculado por el sistema que el operador confirma antes de sellar. */
data class ResumenCierre(
    val calculo: CalculoCierreJornada,
    val horaSalidaMillis: Long,
    val motivosRevision: List<String>
) {
    val requiereRevision: Boolean get() = motivosRevision.isNotEmpty()

    /** DEF-02: el motor marcó más horas que la jornada; el cierre exige motivo. */
    val exigeMotivoExceso: Boolean get() = MotivoRevision.DELTA_SUPERA_JORNADA.codigo in motivosRevision
}

/**
 * Caso de Uso: cierre de jornada y cálculo automático de métricas (HU-04, RF-09, RF-10, HU-18).
 *
 * - Hora de salida confiable al confirmar; una pausa en curso se cierra en ese instante.
 * - Fórmulas oficiales sin pisos artificiales (MSG-05, MSG-11, MSG-12, MSG-19, MSG-06).
 * - Coherencia Δ horómetro vs horas (HU-18 CA2) y reloj alterado: no bloquean, marcan revisión.
 *   Un Δ que supera la jornada exige motivo al sellar (MSG-37); `procesarJornada` retiene
 *   el exceso sin sumarlo al horómetro de la máquina (DEF-02).
 * - Sellado `cerrada` con revisión de escritura + 1 (inmutable desde el móvil).
 *
 * Puro Kotlin (Clean Architecture estricta).
 */
class CerrarJornadaUseCase(
    private val jornadaRepository: JornadaRepository,
    private val catalogoRepository: CatalogoRepository,
    private val reloj: RelojConfiable
) {
    /** Calcula el cierre sin guardar, para mostrarlo en la confirmación. */
    suspend fun previsualizar(params: CerrarJornadaParams): AppResult<ResumenCierre> =
        when (val preparado = preparar(params)) {
            is AppResult.Success -> AppResult.Success(preparado.data.second)
            is AppResult.Error -> preparado
        }

    suspend operator fun invoke(params: CerrarJornadaParams): AppResult<Jornada> {
        val (cerrada, resumen) = when (val preparado = preparar(params)) {
            is AppResult.Success -> preparado.data
            is AppResult.Error -> return preparado
        }
        if (resumen.exigeMotivoExceso && cerrada.motivoExcesoHorometro == null) {
            return AppResult.Error(AppMessage.MSG_37)
        }
        return guardar(jornadaRepository, cerrada)
    }

    private suspend fun preparar(params: CerrarJornadaParams): AppResult<Pair<Jornada, ResumenCierre>> {
        val consulta = jornadaRepository.obtenerJornadaPorUuid(params.jornadaUuid)
        val jornada = (consulta as? AppResult.Success)?.data
            ?: return AppResult.Error(AppMessage.MSG_18)
        if (jornada.estado == EstadoJornada.CERRADA) return AppResult.Error(AppMessage.MSG_18)

        val marca = reloj.marcar()
        val horaSalida = marca.millis
        val deducciones = ReglasPausa.cerrarPausaEnCurso(jornada.deducciones, horaSalida)

        val calculo = when (
            val resultado = CalculadoraJornada.calcularCierre(
                horaInicioMillis = jornada.horaInicioMillis,
                horaSalidaMillis = horaSalida,
                horometroInicial = jornada.horometroInicial,
                horometroFinal = CalculadoraJornada.redondearUnDecimal(params.horometroFinal),
                deducciones = deducciones
            )
        ) {
            is AppResult.Success -> resultado.data
            is AppResult.Error -> return resultado
        }

        val tolerancia = catalogoRepository.obtenerParametros().toleranciaHorometroHoras
        val motivos = buildList {
            addAll(jornada.motivosRevision)
            CalculadoraJornada.evaluarCoherenciaHorometro(calculo, tolerancia).forEach { add(it.codigo) }
            // DEF-03: tras reiniciar sin red, la hora de salida sale del reloj del teléfono.
            if (marca.sospechoso || CalculoTiempoConfiable.perdioReferencia(jornada.controlTiempo, marca)) {
                add(MotivoRevision.RELOJ_SOSPECHOSO.codigo)
            }
        }.distinct()

        val cerrada = jornada.copy(
            horaSalidaMillis = horaSalida,
            horometroFinal = CalculadoraJornada.redondearUnDecimal(params.horometroFinal),
            horasBrutas = calculo.horasBrutas,
            horasRestadas = calculo.horasRestadas,
            horasEfectivas = calculo.horasEfectivas,
            deltaHorometro = calculo.deltaHorometro,
            observaciones = params.observaciones?.trim()?.ifBlank { null },
            deducciones = deducciones,
            tieneFallaCritica = calculo.tieneFallaCritica,
            estado = EstadoJornada.CERRADA,
            controlTiempoCierre = marca,
            requiereRevision = motivos.isNotEmpty(),
            motivosRevision = motivos,
            motivoExcesoHorometro = params.motivoExceso?.trim()?.ifBlank { null }
                ?.takeIf { MotivoRevision.DELTA_SUPERA_JORNADA.codigo in motivos },
            revisionCliente = jornada.revisionCliente + 1
        )
        return AppResult.Success(cerrada to ResumenCierre(calculo, horaSalida, motivos))
    }
}
