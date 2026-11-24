package ec.silmay.app.domain.model

import ec.silmay.app.domain.tiempo.MarcaTiempo

/** Rubros de egreso de campo (docs/firebase-schema.md §2.4; valores literales del esquema). */
enum class RubroGasto(val valor: String) {
    COMBUSTIBLE("combustible"),
    VIATICOS("viáticos"),
    REPUESTOS("repuestos"),
    OTROS("otros");

    companion object {
        fun desdeValor(valor: String?): RubroGasto =
            entries.find { it.valor == valor } ?: OTROS
    }
}

/**
 * Egreso de campo (HU-06, docs/firebase-schema.md §2.4). Colección: gastos.
 *
 * Sprint 4: [metodoPago] permite cuadrar la caja (solo los pagos en efectivo salen del
 * fondo del operador, HU-19) y el comprobante es obligatorio (rendición exacta).
 * Puro Kotlin (Clean Architecture).
 */
data class Gasto(
    val uuid: String,
    val rubro: RubroGasto,
    val descripcion: String?,
    val montoUSD: Double,
    val numeroComprobante: String,
    val unidadId: String,
    val metodoPago: MetodoCobro,
    val fechaHoraMillis: Long,
    val estadoValidacion: EstadoValidacion = EstadoValidacion.PENDIENTE,
    // Metadatos de control obligatorios (docs/firebase-schema.md §1)
    val userId: String,
    val deviceId: String,
    val zona: String,
    val createdAtClientMillis: Long,
    // Control sistémico (HU-18)
    val secuenciaDispositivo: Long = 0,
    val controlTiempo: MarcaTiempo? = null,
    /** Escritura aún no confirmada por el servidor (solo lectura local, no se persiste). */
    val pendienteSincronizacion: Boolean = false
)
