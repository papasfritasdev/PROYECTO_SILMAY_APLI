package ec.silmay.app.data.repository

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import ec.silmay.app.data.mapper.ControlTiempoMapper
import ec.silmay.app.domain.model.AppMessage
import ec.silmay.app.domain.model.AppResult
import ec.silmay.app.domain.model.CierreCaja
import ec.silmay.app.domain.model.ColeccionOperativa
import ec.silmay.app.domain.model.EscrituraIndice
import ec.silmay.app.domain.model.EstadoValidacion
import ec.silmay.app.domain.model.MetadatosControl
import ec.silmay.app.domain.model.TotalesCaja
import ec.silmay.app.domain.repository.CierreCajaRepository
import ec.silmay.app.domain.repository.RegistroOperativoRepository
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.coroutines.cancellation.CancellationException

/**
 * Cierres de caja offline-first (HU-19): escritura con UUID v4 + `set()` mediante
 * [RegistroOperativoRepository], junto con el índice `cierresCajaDia/{userId}_{fecha}` en
 * el mismo lote (un cierre por día, DEF-04). Las lecturas consultan el servidor cuando hay
 * red y la caché local sin ella.
 */
class CierreCajaRepositoryImpl(
    private val firestore: FirebaseFirestore,
    private val registroOperativoRepository: RegistroOperativoRepository
) : CierreCajaRepository {

    override suspend fun guardarCierre(cierre: CierreCaja): AppResult<String> {
        val metadatos = MetadatosControl(
            uuid = cierre.uuid,
            createdAtClientMillis = cierre.createdAtClientMillis,
            userId = cierre.userId,
            deviceId = cierre.deviceId,
            zona = cierre.zona
        )
        val indice = EscrituraIndice(
            EscrituraIndice.CIERRES_CAJA_DIA,
            EscrituraIndice.idCierreCajaDia(cierre.userId, cierre.fecha),
            mapOf("cierreId" to cierre.uuid, "userId" to cierre.userId, "fecha" to cierre.fecha, "zona" to cierre.zona)
        )
        return registroOperativoRepository.guardarConIndices(
            ColeccionOperativa.CIERRES_CAJA, metadatos, aDocumento(cierre), listOf(indice)
        )
    }

    private fun delUsuario(userId: String): Query =
        firestore.collection(ColeccionOperativa.CIERRES_CAJA.valor).whereEqualTo("userId", userId)

    override suspend fun obtenerCierre(userId: String, fecha: String): AppResult<CierreCaja?> = consultar {
        delUsuario(userId).whereEqualTo("fecha", fecha).leerServidorPrimero()
            .documents.firstOrNull { it.exists() }?.let(::mapearCierre)
    }

    override suspend fun obtenerUltimoCierreAntesDe(userId: String, fecha: String): AppResult<CierreCaja?> = consultar {
        delUsuario(userId)
            .whereLessThan("fecha", fecha)
            .orderBy("fecha", Query.Direction.DESCENDING)
            .limit(1)
            .leerServidorPrimero()
            .documents.firstOrNull { it.exists() }?.let(::mapearCierre)
    }

    private suspend fun <T> consultar(bloque: suspend () -> T): AppResult<T> = try {
        AppResult.Success(bloque())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        AppResult.Error(AppMessage.MSG_18, e)
    }

    companion object {
        private fun d(valor: BigDecimal): Double = valor.toDouble()
        private fun usd(doc: DocumentSnapshot, campo: String): BigDecimal =
            BigDecimal.valueOf(doc.getDouble(campo) ?: 0.0).setScale(2, RoundingMode.HALF_UP)

        /** Campos de negocio del cierre (docs/firebase-schema.md §2.13). */
        fun aDocumento(c: CierreCaja): Map<String, Any?> = mapOf(
            "fecha" to c.fecha,
            "saldoInicialUSD" to d(c.saldoInicialUSD),
            "cobradoEfectivoUSD" to d(c.totales.cobradoEfectivo),
            "cobradoTransferenciaUSD" to d(c.totales.cobradoTransferencia),
            "cobradoCreditoUSD" to d(c.totales.cobradoCredito),
            "gastosEfectivoUSD" to d(c.totales.gastosEfectivo),
            "gastosTransferenciaUSD" to d(c.totales.gastosTransferencia),
            "gastosCreditoUSD" to d(c.totales.gastosCredito),
            "cantidadDespachos" to c.totales.cantidadDespachos.toLong(),
            "cantidadGastos" to c.totales.cantidadGastos.toLong(),
            "efectivoEsperadoUSD" to d(c.efectivoEsperadoUSD),
            "efectivoContadoUSD" to d(c.efectivoContadoUSD),
            "diferenciaUSD" to d(c.diferenciaUSD),
            "motivoDiferencia" to c.motivoDiferencia,
            "entregadoUSD" to d(c.entregadoUSD),
            "saldoFinalUSD" to d(c.saldoFinalUSD),
            "despachosIds" to c.despachosIds,
            "gastosIds" to c.gastosIds,
            "estadoValidacion" to c.estadoValidacion.valor,
            "validadoPor" to null,
            "fechaValidacion" to null,
            "comentarioValidacion" to null,
            "secuenciaDispositivo" to c.secuenciaDispositivo,
            "controlTiempo" to ControlTiempoMapper.aMapa(c.controlTiempo)
        )

        fun mapearCierre(doc: DocumentSnapshot): CierreCaja {
            val creado = (doc.get("createdAtClient") as? Timestamp)?.toDate()?.time ?: 0L
            return CierreCaja(
                uuid = doc.getString("uuid") ?: doc.id,
                fecha = doc.getString("fecha") ?: "",
                saldoInicialUSD = usd(doc, "saldoInicialUSD"),
                totales = TotalesCaja(
                    cobradoEfectivo = usd(doc, "cobradoEfectivoUSD"),
                    cobradoTransferencia = usd(doc, "cobradoTransferenciaUSD"),
                    cobradoCredito = usd(doc, "cobradoCreditoUSD"),
                    gastosEfectivo = usd(doc, "gastosEfectivoUSD"),
                    gastosTransferencia = usd(doc, "gastosTransferenciaUSD"),
                    gastosCredito = usd(doc, "gastosCreditoUSD"),
                    cantidadDespachos = (doc.getLong("cantidadDespachos") ?: 0L).toInt(),
                    cantidadGastos = (doc.getLong("cantidadGastos") ?: 0L).toInt()
                ),
                efectivoEsperadoUSD = usd(doc, "efectivoEsperadoUSD"),
                efectivoContadoUSD = usd(doc, "efectivoContadoUSD"),
                diferenciaUSD = usd(doc, "diferenciaUSD"),
                motivoDiferencia = doc.getString("motivoDiferencia"),
                entregadoUSD = usd(doc, "entregadoUSD"),
                saldoFinalUSD = usd(doc, "saldoFinalUSD"),
                despachosIds = (doc.get("despachosIds") as? List<*>)?.filterIsInstance<String>().orEmpty(),
                gastosIds = (doc.get("gastosIds") as? List<*>)?.filterIsInstance<String>().orEmpty(),
                estadoValidacion = EstadoValidacion.desdeValor(doc.getString("estadoValidacion")),
                userId = doc.getString("userId") ?: "",
                deviceId = doc.getString("deviceId") ?: "",
                zona = doc.getString("zona") ?: "",
                createdAtClientMillis = creado,
                secuenciaDispositivo = doc.getLong("secuenciaDispositivo") ?: 0L,
                controlTiempo = ControlTiempoMapper.desdeMapa(doc.get("controlTiempo"), creado)
            )
        }
    }
}
