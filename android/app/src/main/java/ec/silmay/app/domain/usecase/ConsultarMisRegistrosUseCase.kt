package ec.silmay.app.domain.usecase

import ec.silmay.app.domain.model.AppMessage
import ec.silmay.app.domain.model.AppResult
import ec.silmay.app.domain.model.ClasificadorRegistros
import ec.silmay.app.domain.model.EntradaRegistro
import ec.silmay.app.domain.model.RegistroRechazado
import ec.silmay.app.domain.repository.AuthRepository
import ec.silmay.app.domain.repository.MisRegistrosRepository
import ec.silmay.app.domain.repository.SincronizacionRepository
import ec.silmay.app.domain.tiempo.DiaOperativo
import ec.silmay.app.domain.tiempo.RelojConfiable
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.mapLatest

/**
 * "Mis registros" (HU-20, HU-08 CA3): lo capturado en este equipo durante los últimos
 * [DIAS] días operativos, con su estado de envío. Se recalcula cada vez que cambia la
 * bitácora (un envío confirmado, un registro nuevo o un rechazo).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ConsultarMisRegistrosUseCase(
    private val authRepository: AuthRepository,
    private val misRegistros: MisRegistrosRepository,
    private val sincronizacion: SincronizacionRepository,
    private val reloj: RelojConfiable
) {
    companion object {
        const val DIAS = 7
    }

    operator fun invoke(): Flow<AppResult<List<EntradaRegistro>>> = flow {
        val sesion = authRepository.obtenerSesionActual()
        if (sesion == null) {
            emit(AppResult.Error(AppMessage.MSG_18))
            return@flow
        }
        emitAll(
            combine(
                sincronizacion.observarPendientesIds(sesion.uid),
                sincronizacion.observarRechazados(sesion.uid)
            ) { pendientes, rechazos -> pendientes to rechazos }
                .mapLatest { (pendientes, rechazos) -> consultar(sesion.uid, pendientes, rechazos) }
        )
    }

    private suspend fun consultar(
        uid: String,
        pendientes: Set<String>,
        rechazos: List<RegistroRechazado>
    ): AppResult<List<EntradaRegistro>> {
        val hoy = DiaOperativo.de(reloj.marcar().millis)
        val desde = DiaOperativo.de(hoy.desdeMillis - (DIAS - 1) * 86_400_000L).desdeMillis
        return when (val r = misRegistros.listar(uid, desde, hoy.hastaMillis)) {
            is AppResult.Success -> AppResult.Success(ClasificadorRegistros.clasificar(r.data, pendientes, rechazos))
            is AppResult.Error -> r
        }
    }
}
