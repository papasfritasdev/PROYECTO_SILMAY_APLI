package ec.silmay.app.domain.usecase

import ec.silmay.app.domain.model.AppMessage
import ec.silmay.app.domain.model.AppResult
import ec.silmay.app.domain.model.CierreCaja
import ec.silmay.app.domain.model.EstadoValidacion
import ec.silmay.app.domain.model.ResumenCaja
import ec.silmay.app.domain.model.TotalesCaja
import ec.silmay.app.domain.seguridad.GuardiaCaptura
import ec.silmay.app.domain.repository.AuthRepository
import ec.silmay.app.domain.repository.CierreCajaRepository
import ec.silmay.app.domain.repository.DespachoRepository
import ec.silmay.app.domain.repository.DispositivoRepository
import ec.silmay.app.domain.repository.GastoRepository
import ec.silmay.app.domain.repository.SecuenciaDispositivoRepository
import ec.silmay.app.domain.sync.GeneradorUuid
import ec.silmay.app.domain.tiempo.DiaOperativo
import ec.silmay.app.domain.tiempo.RelojConfiable
import java.math.BigDecimal
import java.math.RoundingMode

/** Diferencia a partir de la cual se exige explicar el descuadre (1 centavo). */
private val UMBRAL_DIFERENCIA = BigDecimal("0.01")

/** Estado de la caja del día: el cuadre calculado y, si ya se cerró, el cierre. */
data class EstadoCajaDia(val resumen: ResumenCaja, val cierre: CierreCaja?) {
    val cerrada: Boolean get() = cierre != null
}

/**
 * Cuadre del día a partir de lo registrado en el dispositivo (HU-19 CA1). Incluye los
 * registros aún no sincronizados: la caja se cuadra con lo capturado, no con lo enviado.
 */
class CuadreCaja(
    private val despachoRepository: DespachoRepository,
    private val gastoRepository: GastoRepository,
    private val cierreCajaRepository: CierreCajaRepository
) {
    suspend fun calcular(userId: String, dia: DiaOperativo): AppResult<ResumenCaja> {
        val despachos = (despachoRepository.listarDespachos(userId, dia.desdeMillis, dia.hastaMillis) as? AppResult.Success)?.data
            ?: return AppResult.Error(AppMessage.MSG_18)
        val gastos = (gastoRepository.listarGastos(userId, dia.desdeMillis, dia.hastaMillis) as? AppResult.Success)?.data
            ?: return AppResult.Error(AppMessage.MSG_18)
        val anterior = when (val r = cierreCajaRepository.obtenerUltimoCierreAntesDe(userId, dia.clave)) {
            is AppResult.Success -> r.data
            is AppResult.Error -> return r
        }
        return AppResult.Success(
            ResumenCaja(
                fecha = dia.clave,
                saldoInicial = anterior?.saldoFinalUSD ?: BigDecimal.ZERO.setScale(2),
                totales = TotalesCaja.de(despachos, gastos),
                despachosIds = despachos.map { it.uuid }.sorted(),
                gastosIds = gastos.map { it.uuid }.sorted()
            )
        )
    }

}

/**
 * `true` si la caja del día operativo de [millis] ya fue cerrada (HU-19 CA3). Ante un error
 * de lectura no bloquea la operación (el contador detecta movimientos posteriores al cierre).
 */
internal suspend fun cajaCerrada(repositorio: CierreCajaRepository, userId: String, millis: Long): Boolean =
    (repositorio.obtenerCierre(userId, DiaOperativo.de(millis).clave) as? AppResult.Success)?.data != null

/** Caso de Uso: consultar el estado de la caja de hoy (día operativo con la hora confiable). */
class ConsultarCajaDelDiaUseCase(
    private val authRepository: AuthRepository,
    private val cierreCajaRepository: CierreCajaRepository,
    private val cuadre: CuadreCaja,
    private val reloj: RelojConfiable
) {
    suspend operator fun invoke(): AppResult<EstadoCajaDia> {
        val sesion = authRepository.obtenerSesionActual() ?: return AppResult.Error(AppMessage.MSG_18)
        val dia = DiaOperativo.de(reloj.marcar().millis)
        val cierre = (cierreCajaRepository.obtenerCierre(sesion.uid, dia.clave) as? AppResult.Success)?.data
        return when (val resumen = cuadre.calcular(sesion.uid, dia)) {
            is AppResult.Success -> AppResult.Success(EstadoCajaDia(resumen.data, cierre))
            is AppResult.Error -> resumen
        }
    }
}

/** Parámetros del cierre: lo único que declara el operador es el efectivo contado y lo entregado. */
data class CerrarCajaParams(
    val efectivoContadoUSD: Double?,
    val entregadoUSD: Double = 0.0,
    val motivoDiferencia: String? = null
)

/**
 * Caso de Uso: cierre de caja diario (HU-19).
 *
 * - CA1: los totales los calcula el sistema; el operador solo declara el efectivo contado.
 * - CA2: una diferencia ≥ 0,01 USD exige motivo (MSG-27) y queda registrada.
 * - CA3: un día con caja cerrada no admite otro cierre (MSG-28).
 * - Lo entregado a la administración no puede superar lo contado; el resto es el saldo
 *   inicial del día siguiente.
 *
 * Puro Kotlin (Clean Architecture estricta).
 */
class CerrarCajaUseCase(
    private val authRepository: AuthRepository,
    private val dispositivoRepository: DispositivoRepository,
    private val cierreCajaRepository: CierreCajaRepository,
    private val cuadre: CuadreCaja,
    private val secuencia: SecuenciaDispositivoRepository,
    private val generadorUuid: GeneradorUuid,
    private val reloj: RelojConfiable,
    /** HU-17 CA1/CA3: sesión caducada o cuenta dada de baja bloquean la captura nueva. */
    private val guardia: GuardiaCaptura
) {
    suspend operator fun invoke(params: CerrarCajaParams): AppResult<CierreCaja> {
        val sesion = authRepository.obtenerSesionActual() ?: return AppResult.Error(AppMessage.MSG_18)
        if (!sesion.estado || !sesion.rol.habilitadoEnMovil) return AppResult.Error(AppMessage.MSG_13)
        guardia.verificar()?.let { return AppResult.Error(it) }

        val contado = params.efectivoContadoUSD?.takeIf { it.isFinite() && it >= 0.0 }
            ?.let { BigDecimal.valueOf(it).setScale(2, RoundingMode.HALF_UP) }
            ?: return AppResult.Error(AppMessage.MSG_07)
        val entregado = params.entregadoUSD.takeIf { it.isFinite() && it >= 0.0 }
            ?.let { BigDecimal.valueOf(it).setScale(2, RoundingMode.HALF_UP) }
            ?: return AppResult.Error(AppMessage.MSG_07)
        if (entregado > contado) return AppResult.Error(AppMessage.MSG_07)

        val marca = reloj.marcar()
        val dia = DiaOperativo.de(marca.millis)
        when (val existente = cierreCajaRepository.obtenerCierre(sesion.uid, dia.clave)) {
            is AppResult.Error -> return AppResult.Error(AppMessage.MSG_18, existente.throwable)
            is AppResult.Success -> if (existente.data != null) return AppResult.Error(AppMessage.MSG_28)
        }
        val resumen = when (val r = cuadre.calcular(sesion.uid, dia)) {
            is AppResult.Success -> r.data
            is AppResult.Error -> return r
        }

        val diferencia = resumen.diferencia(contado)
        val motivo = params.motivoDiferencia?.trim()?.ifEmpty { null }
        if (diferencia.abs() >= UMBRAL_DIFERENCIA && motivo == null) return AppResult.Error(AppMessage.MSG_27)

        val numero = secuencia.reservar()
        val cierre = CierreCaja(
            uuid = generadorUuid.nuevo(),
            fecha = resumen.fecha,
            saldoInicialUSD = resumen.saldoInicial,
            totales = resumen.totales,
            efectivoEsperadoUSD = resumen.efectivoEsperado,
            efectivoContadoUSD = contado,
            diferenciaUSD = diferencia,
            motivoDiferencia = if (diferencia.abs() >= UMBRAL_DIFERENCIA) motivo else null,
            entregadoUSD = entregado,
            saldoFinalUSD = contado - entregado,
            despachosIds = resumen.despachosIds,
            gastosIds = resumen.gastosIds,
            estadoValidacion = EstadoValidacion.PENDIENTE,
            userId = sesion.uid,
            deviceId = dispositivoRepository.obtenerDeviceId(),
            zona = sesion.zonaAsignada,
            createdAtClientMillis = marca.millis,
            secuenciaDispositivo = numero,
            controlTiempo = marca
        )
        return when (val guardado = cierreCajaRepository.guardarCierre(cierre)) {
            is AppResult.Success -> AppResult.Success(cierre)
            is AppResult.Error -> {
                secuencia.liberar(numero)
                AppResult.Error(guardado.message, guardado.throwable)
            }
        }
    }
}
