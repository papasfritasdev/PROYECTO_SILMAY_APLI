package ec.silmay.app.domain.usecase

import ec.silmay.app.domain.model.AppMessage
import ec.silmay.app.domain.model.AppResult
import ec.silmay.app.domain.model.Despacho
import ec.silmay.app.domain.model.EstadoValidacion
import ec.silmay.app.domain.model.ItemCatalogo
import ec.silmay.app.domain.model.MetodoCobro
import ec.silmay.app.domain.model.TipoCatalogo
import ec.silmay.app.domain.model.UnidadMedida
import ec.silmay.app.domain.seguridad.GuardiaCaptura
import ec.silmay.app.domain.repository.AuthRepository
import ec.silmay.app.domain.repository.CierreCajaRepository
import ec.silmay.app.domain.repository.CatalogoRepository
import ec.silmay.app.domain.repository.DespachoRepository
import ec.silmay.app.domain.repository.DispositivoRepository
import ec.silmay.app.domain.repository.JornadaRepository
import ec.silmay.app.domain.repository.SecuenciaDispositivoRepository
import ec.silmay.app.domain.sync.GeneradorUuid
import ec.silmay.app.domain.tiempo.RelojConfiable
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Parámetros del despacho (HU-03, HU-18). Las selecciones son anulables porque el
 * formulario no preselecciona nada: una selección faltante es MSG-24. No hay "valorUSD":
 * el valor lo calcula el sistema con el precio de catálogo.
 */
data class RegistrarDespachoParams(
    val materialId: String?,
    val unidadMedida: UnidadMedida?,
    val cantidad: Double?,
    val clienteId: String?,
    val volquetaId: String?,
    val metodoCobro: MetodoCobro?,
    val lugarId: String? = null,
    val descuentoUSD: Double = 0.0,
    val motivoDescuento: String? = null
)

/** Valores calculados por el sistema para un despacho (USD, 2 decimales). */
data class CotizacionDespacho(
    val precioUnitarioUSD: BigDecimal,
    val valorCatalogoUSD: BigDecimal,
    val descuentoUSD: BigDecimal,
    val valorTotalUSD: BigDecimal
)

/**
 * Cálculo del valor de un despacho (HU-18 CA5, business-formulas §5: USD con 2 decimales
 * y BigDecimal). Lo usan la vista previa del formulario y el caso de uso.
 * Puro Kotlin.
 */
object CotizadorDespacho {

    private fun usd(valor: BigDecimal): BigDecimal = valor.setScale(2, RoundingMode.HALF_UP)

    /**
     * Valores del despacho sin exigir el motivo del descuento (vista previa del formulario).
     * Errores: MSG-24 cantidad, MSG-26 viajes no enteros, MSG-21 sin precio, MSG-23 descuento.
     */
    fun calcular(
        material: ItemCatalogo,
        unidad: UnidadMedida,
        cantidad: Double,
        descuento: Double
    ): AppResult<CotizacionDespacho> {
        if (cantidad <= 0.0) return AppResult.Error(AppMessage.MSG_24)
        if (unidad == UnidadMedida.VIAJES && cantidad % 1.0 != 0.0) return AppResult.Error(AppMessage.MSG_26)

        val precio = material.precioPara(unidad) ?: return AppResult.Error(AppMessage.MSG_21)
        val precioUnitario = usd(BigDecimal.valueOf(precio))
        val valorCatalogo = usd(precioUnitario.multiply(BigDecimal.valueOf(cantidad)))
        val montoDescuento = usd(BigDecimal.valueOf(descuento))

        if (montoDescuento.signum() < 0 || montoDescuento >= valorCatalogo) {
            return AppResult.Error(AppMessage.MSG_23)
        }
        val total = valorCatalogo.subtract(montoDescuento)
        // Con descuento < valor de catálogo el total siempre es > 0; MSG-07 por defensa.
        if (total.signum() <= 0) return AppResult.Error(AppMessage.MSG_07)

        return AppResult.Success(CotizacionDespacho(precioUnitario, valorCatalogo, montoDescuento, total))
    }

    /** Cotización definitiva: además exige motivo si hay descuento (MSG-22). */
    fun cotizar(
        material: ItemCatalogo,
        unidad: UnidadMedida,
        cantidad: Double,
        descuento: Double,
        motivoDescuento: String?
    ): AppResult<CotizacionDespacho> {
        val calculo = calcular(material, unidad, cantidad, descuento)
        if (calculo is AppResult.Success && calculo.data.descuentoUSD.signum() > 0 && motivoDescuento.isNullOrBlank()) {
            return AppResult.Error(AppMessage.MSG_22)
        }
        return calculo
    }
}

/**
 * Caso de Uso: registro de venta y despacho de pétreos (HU-03, HU-18).
 *
 * - Sin preselecciones: material, unidad, cantidad, cliente, volqueta y método de cobro son
 *   obligatorios (MSG-24).
 * - Valor = cantidad × precio de catálogo; descuento solo con motivo (MSG-21/22/23/26).
 * - Lugar heredado de la jornada activa (HU-03 CA1).
 * - Hora confiable, correlativo del dispositivo, UUID v4 y metadatos (CA4).
 * - Control de almacenamiento lleno (MSG-04) sin descartar lo digitado (CA3).
 *
 * Puro Kotlin (Clean Architecture estricta).
 */
class RegistrarDespachoUseCase(
    private val authRepository: AuthRepository,
    private val dispositivoRepository: DispositivoRepository,
    private val jornadaRepository: JornadaRepository,
    private val despachoRepository: DespachoRepository,
    private val catalogoRepository: CatalogoRepository,
    private val cierreCajaRepository: CierreCajaRepository,
    private val secuencia: SecuenciaDispositivoRepository,
    private val generadorUuid: GeneradorUuid,
    private val reloj: RelojConfiable,
    /** HU-17 CA1/CA3: sesión caducada o cuenta dada de baja bloquean la captura nueva. */
    private val guardia: GuardiaCaptura
) {
    suspend operator fun invoke(params: RegistrarDespachoParams): AppResult<Despacho> {
        val sesion = authRepository.obtenerSesionActual()
            ?: return AppResult.Error(AppMessage.MSG_18)
        if (!sesion.estado || !sesion.rol.habilitadoEnMovil) {
            return AppResult.Error(AppMessage.MSG_13)
        }
        guardia.verificar()?.let { return AppResult.Error(it) }

        val materialId = params.materialId?.trim().orEmpty()
        val clienteId = params.clienteId?.trim().orEmpty()
        val volquetaId = params.volquetaId?.trim().orEmpty()
        val unidad = params.unidadMedida
        val cantidad = params.cantidad
        val metodoCobro = params.metodoCobro
        if (materialId.isEmpty() || clienteId.isEmpty() || volquetaId.isEmpty() ||
            unidad == null || cantidad == null || metodoCobro == null
        ) {
            return AppResult.Error(AppMessage.MSG_24)
        }

        // HU-03 CA1: el lugar se hereda de la jornada activa.
        val lugarId = params.lugarId?.trim()?.ifEmpty { null }
            ?: (jornadaRepository.obtenerJornadaAbierta(sesion.uid) as? AppResult.Success)?.data?.lugarId
            ?: return AppResult.Error(AppMessage.MSG_24)

        val materiales = (catalogoRepository.obtenerItems(TipoCatalogo.MATERIALES) as? AppResult.Success)?.data
            ?: return AppResult.Error(AppMessage.MSG_18)
        val material = materiales.firstOrNull { it.id == materialId }
            ?: return AppResult.Error(AppMessage.MSG_24)

        val cotizacion = when (
            val resultado = CotizadorDespacho.cotizar(
                material, unidad, cantidad, params.descuentoUSD, params.motivoDescuento
            )
        ) {
            is AppResult.Success -> resultado.data
            is AppResult.Error -> return resultado
        }

        val marca = reloj.marcar()
        // HU-19 CA3: con la caja del día cerrada no se registran más movimientos.
        if (cajaCerrada(cierreCajaRepository, sesion.uid, marca.millis)) return AppResult.Error(AppMessage.MSG_28)
        val numero = secuencia.reservar()
        val despacho = Despacho(
            uuid = generadorUuid.nuevo(),
            materialId = materialId,
            unidadMedida = unidad,
            cantidad = cantidad,
            clienteId = clienteId,
            volquetaId = volquetaId,
            lugarId = lugarId,
            metodoCobro = metodoCobro,
            valorUSD = cotizacion.valorTotalUSD.toDouble(),
            fechaHoraMillis = marca.millis,
            estadoValidacion = EstadoValidacion.PENDIENTE,
            userId = sesion.uid,
            deviceId = dispositivoRepository.obtenerDeviceId(),
            zona = sesion.zonaAsignada,
            createdAtClientMillis = marca.millis,
            precioUnitarioUSD = cotizacion.precioUnitarioUSD.toDouble(),
            valorCatalogoUSD = cotizacion.valorCatalogoUSD.toDouble(),
            descuentoUSD = cotizacion.descuentoUSD.toDouble(),
            motivoDescuento = params.motivoDescuento?.trim()?.ifEmpty { null }
                ?.takeIf { cotizacion.descuentoUSD.signum() > 0 },
            secuenciaDispositivo = numero,
            controlTiempo = marca
        )

        return when (val guardado = despachoRepository.guardarDespacho(despacho)) {
            is AppResult.Success -> AppResult.Success(despacho)
            is AppResult.Error -> {
                secuencia.liberar(numero)
                AppResult.Error(guardado.message, guardado.throwable)
            }
        }
    }
}
