package ec.silmay.app.domain.usecase

import ec.silmay.app.domain.model.AppMessage
import ec.silmay.app.domain.model.AppResult
import ec.silmay.app.domain.model.CalculadoraJornada
import ec.silmay.app.domain.model.Deduccion
import ec.silmay.app.domain.model.ItemCatalogo
import ec.silmay.app.domain.model.Jornada
import ec.silmay.app.domain.model.MotivoRevision
import ec.silmay.app.domain.model.SeveridadFalla
import ec.silmay.app.domain.repository.JornadaRepository
import ec.silmay.app.domain.sync.GeneradorUuid
import ec.silmay.app.domain.tiempo.CalculoTiempoConfiable
import ec.silmay.app.domain.tiempo.MarcaTiempo
import ec.silmay.app.domain.tiempo.RelojConfiable

/** Parámetros para registrar una pausa o novedad en la jornada abierta (HU-05, HU-18). */
data class PausarJornadaParams(
    val jornadaUuid: String,
    val motivo: ItemCatalogo,
    val severidad: SeveridadFalla? = null,
    val descripcion: String? = null
)

/**
 * Reglas comunes de las pausas: la duración la calcula el sistema con la hora confiable.
 * Puro Kotlin.
 */
object ReglasPausa {
    /** El motivo del catálogo decide si es falla (no el operador). */
    fun esFalla(motivo: ItemCatalogo): Boolean =
        motivo.esFalla || motivo.id in ItemCatalogo.IDS_MOTIVOS_FALLA

    /**
     * Cierra la pausa en [finMillis]. Si dura menos de la unidad mínima de reporte
     * (0,1 h) se descarta: no hay tiempo improductivo que restar.
     */
    fun cerrar(pausa: Deduccion, finMillis: Long): Deduccion? {
        val inicio = pausa.inicioMillis ?: return null
        val fin = maxOf(finMillis, inicio)
        val duracion = CalculadoraJornada.horasEntre(inicio, fin)
        return if (duracion <= 0.0) null else pausa.copy(finMillis = fin, duracionHoras = duracion)
    }

    /** Cierra la pausa en curso (si la hay) y devuelve la lista final de deducciones. */
    fun cerrarPausaEnCurso(deducciones: List<Deduccion>, finMillis: Long): List<Deduccion> =
        deducciones.mapNotNull { if (it.enCurso) cerrar(it, finMillis) else it }

    fun conMotivoReloj(jornada: Jornada, marca: MarcaTiempo): List<String> =
        if (marca.sospechoso || CalculoTiempoConfiable.perdioReferencia(jornada.controlTiempo, marca)) {
            (jornada.motivosRevision + MotivoRevision.RELOJ_SOSPECHOSO.codigo).distinct()
        } else {
            jornada.motivosRevision
        }
}

/**
 * Caso de Uso: "Pausar" la jornada abierta registrando motivo y, si es falla, severidad y
 * descripción (HU-05 CA1–CA3, HU-18). La pausa se persiste de inmediato en la jornada
 * (no se pierde si se cierra la app) con la hora confiable como inicio.
 *
 * Puro Kotlin (Clean Architecture estricta).
 */
class PausarJornadaUseCase(
    private val jornadaRepository: JornadaRepository,
    private val generadorUuid: GeneradorUuid,
    private val reloj: RelojConfiable
) {
    suspend operator fun invoke(params: PausarJornadaParams): AppResult<Jornada> {
        val jornada = jornadaAbierta(jornadaRepository, params.jornadaUuid)
            ?: return AppResult.Error(AppMessage.MSG_18)
        if (jornada.pausaEnCurso != null) return AppResult.Error(AppMessage.MSG_25)

        val esFalla = ReglasPausa.esFalla(params.motivo)
        val descripcion = params.descripcion?.trim()?.ifEmpty { null }
        if (esFalla) {
            if (params.severidad == null) return AppResult.Error(AppMessage.MSG_24)
            if ((descripcion?.length ?: 0) < 10) return AppResult.Error(AppMessage.MSG_06)
        }

        val marca = reloj.marcar()
        val pausa = Deduccion(
            id = generadorUuid.nuevo(),
            motivo = params.motivo.id,
            duracionHoras = 0.0,
            esFalla = esFalla,
            severidad = if (esFalla) params.severidad else null,
            descripcion = descripcion,
            inicioMillis = maxOf(marca.millis, jornada.horaInicioMillis)
        )
        val motivos = ReglasPausa.conMotivoReloj(jornada, marca)
        val actualizada = jornada.copy(
            deducciones = jornada.deducciones + pausa,
            tieneFallaCritica = jornada.tieneFallaCritica || (esFalla && params.severidad == SeveridadFalla.CRITICA),
            motivosRevision = motivos,
            requiereRevision = motivos.isNotEmpty(),
            revisionCliente = jornada.revisionCliente + 1
        )
        return guardar(jornadaRepository, actualizada)
    }
}

/**
 * Caso de Uso: "Reanudar" el trabajo cerrando la pausa en curso con la hora confiable;
 * el sistema calcula su duración (HU-18: el operador no digita horas restadas).
 *
 * Puro Kotlin (Clean Architecture estricta).
 */
class ReanudarJornadaUseCase(
    private val jornadaRepository: JornadaRepository,
    private val reloj: RelojConfiable
) {
    suspend operator fun invoke(jornadaUuid: String): AppResult<Jornada> {
        val jornada = jornadaAbierta(jornadaRepository, jornadaUuid)
            ?: return AppResult.Error(AppMessage.MSG_18)
        if (jornada.pausaEnCurso == null) return AppResult.Error(AppMessage.MSG_18)

        val marca = reloj.marcar()
        val motivos = ReglasPausa.conMotivoReloj(jornada, marca)
        val actualizada = jornada.copy(
            deducciones = ReglasPausa.cerrarPausaEnCurso(jornada.deducciones, marca.millis),
            motivosRevision = motivos,
            requiereRevision = motivos.isNotEmpty(),
            revisionCliente = jornada.revisionCliente + 1
        )
        return guardar(jornadaRepository, actualizada)
    }
}

internal suspend fun jornadaAbierta(repositorio: JornadaRepository, uuid: String): Jornada? =
    (repositorio.obtenerJornadaPorUuid(uuid) as? AppResult.Success)?.data?.takeIf { it.estaAbierta }

internal suspend fun guardar(repositorio: JornadaRepository, jornada: Jornada): AppResult<Jornada> =
    when (val guardado = repositorio.guardarJornada(jornada)) {
        is AppResult.Success -> AppResult.Success(jornada)
        is AppResult.Error -> AppResult.Error(guardado.message, guardado.throwable)
    }
