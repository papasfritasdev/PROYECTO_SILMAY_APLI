package ec.silmay.app.domain.model

import ec.silmay.app.domain.tiempo.MarcaTiempo

/**
 * Entidad de dominio que representa una venta y despacho de pétreos (docs/firebase-schema.md §2.3).
 * Colección: despachos
 *
 * HU-18 CA5: el valor no lo fija el operador. `valorCatalogoUSD = cantidad × precioUnitarioUSD`
 * del catálogo de materiales y `valorUSD = valorCatalogoUSD − descuentoUSD`; un descuento
 * exige motivo y queda visible para el contador.
 * Puro Kotlin (Clean Architecture).
 */
data class Despacho(
    val uuid: String,
    val materialId: String,
    val unidadMedida: UnidadMedida,
    val cantidad: Double,
    val clienteId: String,
    val volquetaId: String,
    val lugarId: String,
    val metodoCobro: MetodoCobro,
    val valorUSD: Double,
    val fechaHoraMillis: Long,
    val estadoValidacion: EstadoValidacion = EstadoValidacion.PENDIENTE,
    val validadoPor: String? = null,
    val fechaValidacionMillis: Long? = null,
    val comentarioValidacion: String? = null,
    // Metadatos de control obligatorios (docs/firebase-schema.md §1)
    val userId: String,
    val deviceId: String,
    val zona: String,
    val createdAtClientMillis: Long,
    // Control sistémico (HU-18)
    val precioUnitarioUSD: Double = 0.0,
    val valorCatalogoUSD: Double = 0.0,
    val descuentoUSD: Double = 0.0,
    val motivoDescuento: String? = null,
    val secuenciaDispositivo: Long = 0,
    val controlTiempo: MarcaTiempo? = null
)
