package ec.silmay.app.domain.model

import ec.silmay.app.domain.tiempo.MarcaTiempo
import java.math.BigDecimal
import java.math.RoundingMode

/** USD exactos a 2 decimales (business-formulas §5). */
internal fun usd(valor: Double): BigDecimal = BigDecimal.valueOf(valor).setScale(2, RoundingMode.HALF_UP)

private val CERO: BigDecimal = BigDecimal.ZERO.setScale(2)

/**
 * Lo que el sistema registró en el día, por método (HU-19 CA1). Solo los despachos en
 * efectivo entran a la caja y solo los gastos en efectivo salen de ella.
 */
data class TotalesCaja(
    val cobradoEfectivo: BigDecimal = CERO,
    val cobradoTransferencia: BigDecimal = CERO,
    val cobradoCredito: BigDecimal = CERO,
    val gastosEfectivo: BigDecimal = CERO,
    val gastosTransferencia: BigDecimal = CERO,
    val gastosCredito: BigDecimal = CERO,
    val cantidadDespachos: Int = 0,
    val cantidadGastos: Int = 0
) {
    val totalCobrado: BigDecimal get() = cobradoEfectivo + cobradoTransferencia + cobradoCredito
    val totalGastos: BigDecimal get() = gastosEfectivo + gastosTransferencia + gastosCredito

    companion object {
        fun de(despachos: List<Despacho>, gastos: List<Gasto>): TotalesCaja {
            fun cobrado(m: MetodoCobro) = despachos.filter { it.metodoCobro == m }.fold(CERO) { a, d -> a + usd(d.valorUSD) }
            fun gastado(m: MetodoCobro) = gastos.filter { it.metodoPago == m }.fold(CERO) { a, g -> a + usd(g.montoUSD) }
            return TotalesCaja(
                cobradoEfectivo = cobrado(MetodoCobro.EFECTIVO),
                cobradoTransferencia = cobrado(MetodoCobro.TRANSFERENCIA),
                cobradoCredito = cobrado(MetodoCobro.CREDITO),
                gastosEfectivo = gastado(MetodoCobro.EFECTIVO),
                gastosTransferencia = gastado(MetodoCobro.TRANSFERENCIA),
                gastosCredito = gastado(MetodoCobro.CREDITO),
                cantidadDespachos = despachos.size,
                cantidadGastos = gastos.size
            )
        }
    }
}

/**
 * Cuadre del día calculado por el sistema antes de cerrar (HU-19).
 * `efectivoEsperado = saldoInicial + cobrado en efectivo − gastos en efectivo`.
 */
data class ResumenCaja(
    val fecha: String,
    val saldoInicial: BigDecimal,
    val totales: TotalesCaja,
    val despachosIds: List<String>,
    val gastosIds: List<String>
) {
    val efectivoEsperado: BigDecimal get() = saldoInicial + totales.cobradoEfectivo - totales.gastosEfectivo

    fun diferencia(efectivoContado: BigDecimal): BigDecimal = efectivoContado.setScale(2, RoundingMode.HALF_UP) - efectivoEsperado
}

/**
 * Cierre de caja diario del operador (HU-19, colección `cierresCaja`). Congela lo que se
 * cuadró (IDs de despachos y gastos) y deja la diferencia, con su motivo, para el contador.
 * `saldoFinal = efectivoContado − entregado` es el saldo inicial del siguiente cierre.
 * Puro Kotlin.
 */
data class CierreCaja(
    val uuid: String,
    val fecha: String,
    val saldoInicialUSD: BigDecimal,
    val totales: TotalesCaja,
    val efectivoEsperadoUSD: BigDecimal,
    val efectivoContadoUSD: BigDecimal,
    val diferenciaUSD: BigDecimal,
    val motivoDiferencia: String?,
    val entregadoUSD: BigDecimal,
    val saldoFinalUSD: BigDecimal,
    val despachosIds: List<String>,
    val gastosIds: List<String>,
    val estadoValidacion: EstadoValidacion = EstadoValidacion.PENDIENTE,
    val userId: String,
    val deviceId: String,
    val zona: String,
    val createdAtClientMillis: Long,
    val secuenciaDispositivo: Long,
    val controlTiempo: MarcaTiempo?
)
