package ec.silmay.app.data.repository

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import ec.silmay.app.data.mapper.ControlTiempoMapper
import ec.silmay.app.domain.model.AppMessage
import ec.silmay.app.domain.model.AppResult
import ec.silmay.app.domain.model.ColeccionOperativa
import ec.silmay.app.domain.model.Despacho
import ec.silmay.app.domain.model.EstadoValidacion
import ec.silmay.app.domain.model.MetadatosControl
import ec.silmay.app.domain.model.MetodoCobro
import ec.silmay.app.domain.model.UnidadMedida
import ec.silmay.app.domain.repository.DespachoRepository
import ec.silmay.app.domain.repository.RegistroOperativoRepository
import kotlinx.coroutines.tasks.await
import java.util.Date
import kotlin.coroutines.cancellation.CancellationException

/**
 * Implementación de DespachoRepository con estrategia Offline-First (HU-03, HU-18).
 * Persiste localmente mediante [RegistroOperativoRepository] en ≤ 2,0 s (RNF-01) y lee de
 * la caché de Firestore (Source.CACHE) para permitir listar registros en modo avión.
 */
class DespachoRepositoryImpl(
    private val firestore: FirebaseFirestore,
    private val registroOperativoRepository: RegistroOperativoRepository
) : DespachoRepository {

    override suspend fun guardarDespacho(despacho: Despacho): AppResult<String> {
        val metadatos = MetadatosControl(
            uuid = despacho.uuid,
            createdAtClientMillis = despacho.createdAtClientMillis,
            userId = despacho.userId,
            deviceId = despacho.deviceId,
            zona = despacho.zona
        )
        return registroOperativoRepository.guardar(ColeccionOperativa.DESPACHOS, metadatos, aDocumento(despacho))
    }

    override suspend fun listarDespachosPorUsuario(userId: String): AppResult<List<Despacho>> = consultar {
        val query = firestore.collection(ColeccionOperativa.DESPACHOS.valor).whereEqualTo("userId", userId)
        val snapshot = try {
            query.get(Source.CACHE).await()
        } catch (_: Exception) {
            query.get(Source.DEFAULT).await()
        }
        snapshot.documents.filter { it.exists() }.map(::mapearDespacho)
    }

    override suspend fun obtenerDespachoPorUuid(uuid: String): AppResult<Despacho?> = consultar {
        val docRef = firestore.collection(ColeccionOperativa.DESPACHOS.valor).document(uuid)
        val doc = try {
            docRef.get(Source.CACHE).await()
        } catch (_: Exception) {
            docRef.get(Source.DEFAULT).await()
        }
        if (doc.exists()) mapearDespacho(doc) else null
    }

    /**
     * Servidor primero (DEF-04): tras reinstalar la app, la caché no tiene los despachos del
     * día ya subidos. Los capturados sin red se incluyen igual (escrituras pendientes).
     */
    override suspend fun listarDespachos(userId: String, desdeMillis: Long, hastaMillis: Long): AppResult<List<Despacho>> =
        consultar {
            firestore.collection(ColeccionOperativa.DESPACHOS.valor)
                .whereEqualTo("userId", userId)
                .whereGreaterThanOrEqualTo("fechaHora", Timestamp(Date(desdeMillis)))
                .whereLessThan("fechaHora", Timestamp(Date(hastaMillis)))
                .leerServidorPrimero()
                .documents.filter { it.exists() }.map(::mapearDespacho)
        }

    private suspend fun <T> consultar(bloque: suspend () -> T): AppResult<T> = try {
        AppResult.Success(bloque())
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

        /** Campos de negocio del despacho (docs/firebase-schema.md §2.3). */
        fun aDocumento(despacho: Despacho): Map<String, Any?> = mapOf(
            "materialId" to despacho.materialId,
            "unidadMedida" to despacho.unidadMedida.valor,
            "cantidad" to despacho.cantidad,
            "clienteId" to despacho.clienteId,
            "volquetaId" to despacho.volquetaId,
            "lugarId" to despacho.lugarId,
            "metodoCobro" to despacho.metodoCobro.valor,
            "valorUSD" to despacho.valorUSD,
            "fechaHora" to Timestamp(Date(despacho.fechaHoraMillis)),
            "estadoValidacion" to despacho.estadoValidacion.valor,
            "validadoPor" to despacho.validadoPor,
            "fechaValidacion" to despacho.fechaValidacionMillis?.let { Timestamp(Date(it)) },
            "comentarioValidacion" to despacho.comentarioValidacion,
            // HU-18: control sistémico
            "precioUnitarioUSD" to despacho.precioUnitarioUSD,
            "valorCatalogoUSD" to despacho.valorCatalogoUSD,
            "descuentoUSD" to despacho.descuentoUSD,
            "motivoDescuento" to despacho.motivoDescuento,
            "secuenciaDispositivo" to despacho.secuenciaDispositivo,
            "controlTiempo" to ControlTiempoMapper.aMapa(despacho.controlTiempo)
        )

        fun mapearDespacho(doc: DocumentSnapshot): Despacho {
            val fechaHoraMillis = millis(doc.get("fechaHora")) ?: 0L
            return Despacho(
                uuid = doc.getString("uuid") ?: doc.id,
                materialId = doc.getString("materialId") ?: "",
                unidadMedida = UnidadMedida.desdeValor(doc.getString("unidadMedida")),
                cantidad = doc.getDouble("cantidad") ?: 0.0,
                clienteId = doc.getString("clienteId") ?: "",
                volquetaId = doc.getString("volquetaId") ?: "",
                lugarId = doc.getString("lugarId") ?: "",
                metodoCobro = MetodoCobro.desdeValor(doc.getString("metodoCobro")),
                valorUSD = doc.getDouble("valorUSD") ?: 0.0,
                fechaHoraMillis = fechaHoraMillis,
                estadoValidacion = EstadoValidacion.desdeValor(doc.getString("estadoValidacion")),
                validadoPor = doc.getString("validadoPor"),
                fechaValidacionMillis = millis(doc.get("fechaValidacion")),
                comentarioValidacion = doc.getString("comentarioValidacion"),
                userId = doc.getString("userId") ?: "",
                deviceId = doc.getString("deviceId") ?: "",
                zona = doc.getString("zona") ?: "",
                createdAtClientMillis = millis(doc.get("createdAtClient")) ?: fechaHoraMillis,
                precioUnitarioUSD = doc.getDouble("precioUnitarioUSD") ?: 0.0,
                valorCatalogoUSD = doc.getDouble("valorCatalogoUSD") ?: 0.0,
                descuentoUSD = doc.getDouble("descuentoUSD") ?: 0.0,
                motivoDescuento = doc.getString("motivoDescuento"),
                secuenciaDispositivo = doc.getLong("secuenciaDispositivo") ?: 0L,
                controlTiempo = ControlTiempoMapper.desdeMapa(doc.get("controlTiempo"), fechaHoraMillis)
            )
        }
    }
}
