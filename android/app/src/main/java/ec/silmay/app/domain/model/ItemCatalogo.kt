package ec.silmay.app.domain.model

/**
 * Representa un elemento maestro de catálogo en SILMAY (docs/firebase-schema.md §2.10).
 * Colección: catalogos/{tipo}/items
 *
 * Campos por tipo (HU-18):
 * - `materiales`: [precioM3USD] y [precioViajeUSD], precio de venta por unidad.
 * - `motivos`: [esFalla] (falla mecánica, hidráulica o de neumáticos), para que la
 *   condición de falla la determine el catálogo y no el operador.
 * Puro Kotlin (Clean Architecture).
 */
data class ItemCatalogo(
    val id: String,
    val nombre: String,
    val activo: Boolean = true,
    val esFalla: Boolean = false,
    val precioM3USD: Double? = null,
    val precioViajeUSD: Double? = null
) {
    /** Precio de catálogo para la unidad; `null` si el material no tiene precio válido. */
    fun precioPara(unidad: UnidadMedida): Double? = when (unidad) {
        UnidadMedida.M3 -> precioM3USD
        UnidadMedida.VIAJES -> precioViajeUSD
    }?.takeIf { it > 0.0 }

    companion object {
        /**
         * Motivos de deducción que son fallas técnicas (HU-05 CA2, scripts/sembrar-catalogos.ts).
         * Respaldo cuando el ítem del catálogo no trae el campo `esFalla`.
         */
        val IDS_MOTIVOS_FALLA = setOf("falla-mecanica", "falla-hidraulica", "neumaticos")
    }
}
