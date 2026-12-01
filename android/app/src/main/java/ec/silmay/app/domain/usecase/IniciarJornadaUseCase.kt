package ec.silmay.app.domain.usecase

import ec.silmay.app.domain.model.AppMessage
import ec.silmay.app.domain.model.AppResult
import ec.silmay.app.domain.model.CalculadoraJornada
import ec.silmay.app.domain.model.EstadoJornada
import ec.silmay.app.domain.model.Jornada
import ec.silmay.app.domain.model.MotivoRevision
import ec.silmay.app.domain.seguridad.GuardiaCaptura
import ec.silmay.app.domain.repository.AuthRepository
import ec.silmay.app.domain.repository.CatalogoRepository
import ec.silmay.app.domain.repository.DispositivoRepository
import ec.silmay.app.domain.repository.JornadaRepository
import ec.silmay.app.domain.repository.SecuenciaDispositivoRepository
import ec.silmay.app.domain.sync.GeneradorUuid
import ec.silmay.app.domain.tiempo.RelojConfiable
import kotlin.math.abs

/**
 * Parámetros para la apertura de una jornada (HU-04 CA1, HU-18 CA1/CA3).
 *
 * La hora de inicio no es un parámetro: la fija el sistema con la hora confiable.
 * [horometroDeclarado] solo se envía si el tablero muestra un valor distinto al de
 * referencia, y entonces exige [motivoAjuste].
 */
data class IniciarJornadaParams(
    val maquinaId: String,
    val lugarId: String,
    val horometroDeclarado: Double? = null,
    val motivoAjuste: String? = null
)

/**
 * Caso de Uso: apertura de jornada sin discrecionalidad del operador (HU-04, HU-18).
 *
 * - Una sola jornada abierta por operador (MSG-14).
 * - Horómetro inicial = horómetro de referencia de la máquina; un valor distinto requiere
 *   motivo (MSG-20) y deja la jornada marcada para revisión. El horómetro no retrocede
 *   (MSG-35) ni puede saltar más de `topeAjusteHorometroHoras` sobre la referencia (MSG-36, DEF-02).
 * - Hora de inicio confiable; si el reloj del teléfono fue alterado se marca para revisión.
 * - UUID v4, correlativo del dispositivo y metadatos de control.
 *
 * Puro Kotlin (Clean Architecture estricta).
 */
class IniciarJornadaUseCase(
    private val authRepository: AuthRepository,
    private val dispositivoRepository: DispositivoRepository,
    private val jornadaRepository: JornadaRepository,
    private val obtenerHorometroReferencia: ObtenerHorometroReferenciaUseCase,
    private val secuencia: SecuenciaDispositivoRepository,
    private val generadorUuid: GeneradorUuid,
    private val reloj: RelojConfiable,
    private val catalogoRepository: CatalogoRepository,
    /** HU-17 CA1/CA3: sesión caducada o cuenta dada de baja bloquean la captura nueva. */
    private val guardia: GuardiaCaptura
) {
    companion object {
        /** Diferencia por debajo de la cual el horómetro declarado equivale al de referencia. */
        const val TOLERANCIA_HOROMETRO = 0.05
    }

    suspend operator fun invoke(params: IniciarJornadaParams): AppResult<Jornada> {
        val sesion = authRepository.obtenerSesionActual()
            ?: return AppResult.Error(AppMessage.MSG_18)
        if (!sesion.estado || !sesion.rol.habilitadoEnMovil) {
            return AppResult.Error(AppMessage.MSG_13)
        }
        guardia.verificar()?.let { return AppResult.Error(it) }
        if (params.maquinaId.isBlank() || params.lugarId.isBlank()) {
            return AppResult.Error(AppMessage.MSG_24)
        }

        // HU-04 CA4: una sola jornada abierta. Si no se puede verificar, no se arriesga.
        when (val abierta = jornadaRepository.obtenerJornadaAbierta(sesion.uid)) {
            is AppResult.Error -> return AppResult.Error(AppMessage.MSG_18, abierta.throwable)
            is AppResult.Success -> if (abierta.data != null) return AppResult.Error(AppMessage.MSG_14)
        }

        // HU-18 CA1: el horómetro inicial lo propone el sistema.
        val referencia = obtenerHorometroReferencia(sesion.uid, params.maquinaId.trim())
            ?: return AppResult.Error(AppMessage.MSG_18)
        val declarado = params.horometroDeclarado
        if (declarado != null && declarado < 0.0) return AppResult.Error(AppMessage.MSG_24)
        val ajustado = declarado != null && abs(declarado - referencia) > TOLERANCIA_HOROMETRO
        // DEF-02: no se baja del horómetro oficial; entre el oficial y un cierre local
        // mayor (posible error de digitación) se acepta con motivo.
        val piso = obtenerHorometroReferencia.oficial(params.maquinaId.trim()) ?: referencia
        if (ajustado && declarado!! < piso - TOLERANCIA_HOROMETRO) return AppResult.Error(AppMessage.MSG_35)
        if (ajustado && declarado!! > referencia + catalogoRepository.obtenerParametros().topeAjusteHorometroHoras + TOLERANCIA_HOROMETRO) {
            return AppResult.Error(AppMessage.MSG_36)
        }
        val motivoAjuste = params.motivoAjuste?.trim().orEmpty()
        if (ajustado && motivoAjuste.isEmpty()) return AppResult.Error(AppMessage.MSG_20)
        val horometroInicial = if (ajustado) CalculadoraJornada.redondearUnDecimal(declarado!!) else referencia

        val marca = reloj.marcar()
        val motivosRevision = buildList {
            if (ajustado) add(MotivoRevision.HOROMETRO_AJUSTADO.codigo)
            if (marca.sospechoso) add(MotivoRevision.RELOJ_SOSPECHOSO.codigo)
        }
        val numero = secuencia.reservar()

        val nuevaJornada = Jornada(
            uuid = generadorUuid.nuevo(),
            maquinaId = params.maquinaId.trim(),
            lugarId = params.lugarId.trim(),
            horaInicioMillis = marca.millis,
            horometroInicial = horometroInicial,
            estado = EstadoJornada.ABIERTA,
            userId = sesion.uid,
            deviceId = dispositivoRepository.obtenerDeviceId(),
            zona = sesion.zonaAsignada,
            createdAtClientMillis = marca.millis,
            secuenciaDispositivo = numero,
            controlTiempo = marca,
            horometroReferencia = referencia,
            horometroAjustado = ajustado,
            motivoAjusteHorometro = motivoAjuste.ifEmpty { null },
            requiereRevision = motivosRevision.isNotEmpty(),
            motivosRevision = motivosRevision
        )

        return when (val guardado = jornadaRepository.guardarJornada(nuevaJornada)) {
            is AppResult.Success -> AppResult.Success(nuevaJornada)
            is AppResult.Error -> {
                secuencia.liberar(numero)
                AppResult.Error(guardado.message, guardado.throwable)
            }
        }
    }
}
