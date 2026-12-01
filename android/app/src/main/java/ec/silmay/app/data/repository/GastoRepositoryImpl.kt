package ec.silmay.app.data.repository

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import ec.silmay.app.data.mapper.ControlTiempoMapper
import ec.silmay.app.domain.model.AppMessage
import ec.silmay.app.domain.model.AppResult
import ec.silmay.app.domain.model.ColeccionOperativa
import ec.silmay.app.domain.model.EstadoValidacion
import ec.silmay.app.domain.model.Gasto
import ec.silmay.app.domain.model.MetadatosControl
import ec.silmay.app.domain.model.MetodoCobro
import ec.silmay.app.domain.model.RubroGasto
import ec.silmay.app.domain.repository.GastoRepository
import ec.silmay.app.domain.repository.RegistroOperativoRepository
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.Date
import kotlin.coroutines.cancellation.CancellationException

/**
 * Gastos de campo offline-first (HU-06): escritura con [RegistroOperativoRepository]
 * (UUID v4 + `set()`) y lectura de la caché local, incluidas las escrituras pendientes.
 */
class GastoRepositoryImpl(
    private val firestore: FirebaseFirestore,
    private val registroOperativoRepository: RegistroOperativoRepository
) : GastoRepository {

    override suspend fun guardarGasto(gasto: Gasto): AppResult<String> {
        val metadatos = MetadatosControl(
            uuid = gasto.uuid,
            createdAtClientMillis = gasto.createdAtClientMillis,
            userId = gasto.userId,
            deviceId = gasto.deviceId,
            zona = gasto.zona
        )
        return registroOperativoRepository.guardar(ColeccionOperativa.GASTOS, metadatos, aDocumento(gasto))
    }

    private fun consulta(userId: String, desdeMillis: Long, hastaMillis: Long): Query =
        firestore.collection(ColeccionOperativa.GASTOS.valor)
            .whereEqualTo("userId", userId)
            .whereGreaterThanOrEqualTo("fechaHora", Timestamp(Date(desdeMillis)))
            .whereLessThan("fechaHora", Timestamp(Date(hastaMillis)))

    /**
     * Escucha en vivo con `MetadataChanges.INCLUDE`: el totalizador se actualiza al guardar
     * (escritura local) y al confirmarla el servidor (cambia el estado del registro).
     */
    override fun observarGastos(userId: String, desdeMillis: Long, hastaMillis: Long): Flow<List<Gasto>> =
        callbackFlow {
            val registro = consulta(userId, desdeMillis, hastaMillis)
                .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                    if (error != null || snapshot == null) {
                        // Sin datos visibles (p. ej. índice en construcción): la lista no se corta.
                        trySend(emptyList())
                        return@addSnapshotListener
                    }
                    trySend(snapshot.documents.filter { it.exists() }.map(::mapearGasto).sortedByDescending { it.fechaHoraMillis })
                }
            awaitClose { registro.remove() }
        }

    override suspend fun listarGastos(userId: String, desdeMillis: Long, hastaMillis: Long): AppResult<List<Gasto>> =
        try {
            AppResult.Success(
                // Servidor primero (DEF-04); incluye los gastos aún sin enviar.
                consulta(userId, desdeMillis, hastaMillis).leerServidorPrimero()
                    .documents.filter { it.exists() }.map(::mapearGasto)
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppResult.Error(AppMessage.MSG_18, e)
        }

    companion object {
        private fun millis(valor: Any?): Long? = when (valor) {
            is Timestamp -> valor.toDate().time
            is Number -> valor.toLong()
            else -> null
        }

        /** Campos de negocio del gasto (docs/firebase-schema.md §2.4). */
        fun aDocumento(gasto: Gasto): Map<String, Any?> = mapOf(
            "rubro" to gasto.rubro.valor,
            "descripcion" to gasto.descripcion,
            "montoUSD" to gasto.montoUSD,
            "numeroComprobante" to gasto.numeroComprobante,
            "unidadId" to gasto.unidadId,
            "metodoPago" to gasto.metodoPago.valor,
            "fechaHora" to Timestamp(Date(gasto.fechaHoraMillis)),
            "estadoValidacion" to gasto.estadoValidacion.valor,
            "validadoPor" to null,
            "fechaValidacion" to null,
            "comentarioValidacion" to null,
            "secuenciaDispositivo" to gasto.secuenciaDispositivo,
            "controlTiempo" to ControlTiempoMapper.aMapa(gasto.controlTiempo)
        )

        fun mapearGasto(doc: DocumentSnapshot): Gasto {
            val fechaHoraMillis = millis(doc.get("fechaHora")) ?: 0L
            return Gasto(
                uuid = doc.getString("uuid") ?: doc.id,
                rubro = RubroGasto.desdeValor(doc.getString("rubro")),
                descripcion = doc.getString("descripcion"),
                montoUSD = doc.getDouble("montoUSD") ?: 0.0,
                numeroComprobante = doc.getString("numeroComprobante") ?: "",
                unidadId = doc.getString("unidadId") ?: "",
                metodoPago = MetodoCobro.desdeValor(doc.getString("metodoPago")),
                fechaHoraMillis = fechaHoraMillis,
                estadoValidacion = EstadoValidacion.desdeValor(doc.getString("estadoValidacion")),
                userId = doc.getString("userId") ?: "",
                deviceId = doc.getString("deviceId") ?: "",
                zona = doc.getString("zona") ?: "",
                createdAtClientMillis = millis(doc.get("createdAtClient")) ?: fechaHoraMillis,
                secuenciaDispositivo = doc.getLong("secuenciaDispositivo") ?: 0L,
                controlTiempo = ControlTiempoMapper.desdeMapa(doc.get("controlTiempo"), fechaHoraMillis),
                pendienteSincronizacion = doc.metadata.hasPendingWrites()
            )
        }
    }
}
