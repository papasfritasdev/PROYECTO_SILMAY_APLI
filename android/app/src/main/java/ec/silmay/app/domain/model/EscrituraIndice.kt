package ec.silmay.app.domain.model

/**
 * Escritura que acompaña a un registro operativo en el mismo lote atómico (DEF-04, DEF-05).
 *
 * Los índices de unicidad (`jornadaAbierta/{userId}`, `cierresCajaDia/{userId}_{fecha}`)
 * tienen un ID determinista: las Security Rules rechazan el lote completo si otro equipo
 * ya reservó el mismo índice, y el registro conserva su UUID v4.
 *
 * @param datos contenido del índice, o `null` para borrarlo (liberar la reserva).
 */
data class EscrituraIndice(
    val coleccion: String,
    val id: String,
    val datos: Map<String, Any?>?
) {
    companion object {
        const val JORNADA_ABIERTA = "jornadaAbierta"
        const val CIERRES_CAJA_DIA = "cierresCajaDia"

        fun idCierreCajaDia(userId: String, fecha: String): String = "${userId}_$fecha"
    }
}
