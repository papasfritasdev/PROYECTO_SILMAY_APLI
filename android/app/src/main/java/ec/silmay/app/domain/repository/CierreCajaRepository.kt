package ec.silmay.app.domain.repository

import ec.silmay.app.domain.model.AppResult
import ec.silmay.app.domain.model.CierreCaja

/** Persistencia offline-first de los cierres de caja (HU-19). */
interface CierreCajaRepository {
    suspend fun guardarCierre(cierre: CierreCaja): AppResult<String>

    /** Cierre del usuario para la fecha `AAAA-MM-DD`, o `null` si la caja sigue abierta. */
    suspend fun obtenerCierre(userId: String, fecha: String): AppResult<CierreCaja?>

    /** Último cierre anterior a [fecha] (su saldo final es el saldo inicial del día). */
    suspend fun obtenerUltimoCierreAntesDe(userId: String, fecha: String): AppResult<CierreCaja?>
}
