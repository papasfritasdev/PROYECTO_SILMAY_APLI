package ec.silmay.app.domain.usecase

import ec.silmay.app.domain.model.AppMessage
import ec.silmay.app.domain.model.AppResult
import ec.silmay.app.domain.model.EstadoValidacion
import ec.silmay.app.domain.model.Gasto
import ec.silmay.app.domain.model.MetodoCobro
import ec.silmay.app.domain.model.RubroGasto
import ec.silmay.app.domain.seguridad.GuardiaCaptura
import ec.silmay.app.domain.repository.AuthRepository
import ec.silmay.app.domain.repository.CierreCajaRepository
import ec.silmay.app.domain.repository.DispositivoRepository
import ec.silmay.app.domain.repository.GastoRepository
import ec.silmay.app.domain.repository.SecuenciaDispositivoRepository
import ec.silmay.app.domain.sync.GeneradorUuid
import ec.silmay.app.domain.tiempo.RelojConfiable
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Parámetros del gasto (HU-06). Anulables porque el formulario no preselecciona nada.
 * No hay fecha: la fija el sistema con la hora confiable (HU-18).
 */
data class RegistrarGastoParams(
    val rubro: RubroGasto?,
    val montoUSD: Double?,
    val numeroComprobante: String?,
    val unidadId: String?,
    val metodoPago: MetodoCobro?,
    val descripcion: String? = null
)

/**
 * Caso de Uso: registro de gasto diario de campo (HU-06, RF-14, HU-18).
 *
 * - Rubro, monto, comprobante, unidad y método de pago obligatorios (MSG-24).
 * - Monto > 0 y en USD con 2 decimales (MSG-07, business-formulas §5).
 * - Rubro "otros" exige descripción (CA4).
 * - Hora confiable, correlativo del dispositivo, UUID v4 y `estadoValidacion: 'pendiente'`.
 *
 * Puro Kotlin (Clean Architecture estricta).
 */
class RegistrarGastoUseCase(
    private val authRepository: AuthRepository,
    private val dispositivoRepository: DispositivoRepository,
    private val gastoRepository: GastoRepository,
    private val cierreCajaRepository: CierreCajaRepository,
    private val secuencia: SecuenciaDispositivoRepository,
    private val generadorUuid: GeneradorUuid,
    private val reloj: RelojConfiable,
    /** HU-17 CA1/CA3: sesión caducada o cuenta dada de baja bloquean la captura nueva. */
    private val guardia: GuardiaCaptura
) {
    suspend operator fun invoke(params: RegistrarGastoParams): AppResult<Gasto> {
        val sesion = authRepository.obtenerSesionActual()
            ?: return AppResult.Error(AppMessage.MSG_18)
        if (!sesion.estado || !sesion.rol.habilitadoEnMovil) {
            return AppResult.Error(AppMessage.MSG_13)
        }
        guardia.verificar()?.let { return AppResult.Error(it) }

        val rubro = params.rubro
        val comprobante = params.numeroComprobante?.trim().orEmpty()
        val unidadId = params.unidadId?.trim().orEmpty()
        val metodo = params.metodoPago
        val descripcion = params.descripcion?.trim()?.ifEmpty { null }
        if (rubro == null || comprobante.isEmpty() || unidadId.isEmpty() || metodo == null) {
            return AppResult.Error(AppMessage.MSG_24)
        }
        // CA4: el rubro "otros" exige detallar la naturaleza del egreso.
        if (rubro == RubroGasto.OTROS && descripcion == null) return AppResult.Error(AppMessage.MSG_24)

        // CA2: monto válido (> 0) en USD con 2 decimales.
        val monto = params.montoUSD
            ?.takeIf { it.isFinite() }
            ?.let { BigDecimal.valueOf(it).setScale(2, RoundingMode.HALF_UP) }
        if (monto == null || monto.signum() <= 0) return AppResult.Error(AppMessage.MSG_07)

        val marca = reloj.marcar()
        // HU-19 CA3: con la caja del día cerrada no se registran más movimientos.
        if (cajaCerrada(cierreCajaRepository, sesion.uid, marca.millis)) return AppResult.Error(AppMessage.MSG_28)
        val numero = secuencia.reservar()
        val gasto = Gasto(
            uuid = generadorUuid.nuevo(),
            rubro = rubro,
            descripcion = descripcion,
            montoUSD = monto.toDouble(),
            numeroComprobante = comprobante,
            unidadId = unidadId,
            metodoPago = metodo,
            fechaHoraMillis = marca.millis,
            estadoValidacion = EstadoValidacion.PENDIENTE,
            userId = sesion.uid,
            deviceId = dispositivoRepository.obtenerDeviceId(),
            zona = sesion.zonaAsignada,
            createdAtClientMillis = marca.millis,
            secuenciaDispositivo = numero,
            controlTiempo = marca
        )
        return when (val guardado = gastoRepository.guardarGasto(gasto)) {
            is AppResult.Success -> AppResult.Success(gasto)
            is AppResult.Error -> {
                secuencia.liberar(numero)
                AppResult.Error(guardado.message, guardado.throwable)
            }
        }
    }
}

/** Totales del día de gastos (HU-06 CA3), en USD exactos con BigDecimal. */
data class ResumenGastos(
    val total: BigDecimal,
    val porMetodo: Map<MetodoCobro, BigDecimal>,
    val porRubro: Map<RubroGasto, BigDecimal>,
    val cantidad: Int
) {
    companion object {
        fun de(gastos: List<Gasto>): ResumenGastos {
            fun suma(lista: List<Gasto>) =
                lista.fold(BigDecimal.ZERO.setScale(2)) { acc, g -> acc + BigDecimal.valueOf(g.montoUSD).setScale(2, RoundingMode.HALF_UP) }
            return ResumenGastos(
                total = suma(gastos),
                porMetodo = gastos.groupBy { it.metodoPago }.mapValues { suma(it.value) },
                porRubro = gastos.groupBy { it.rubro }.mapValues { suma(it.value) },
                cantidad = gastos.size
            )
        }
    }
}
