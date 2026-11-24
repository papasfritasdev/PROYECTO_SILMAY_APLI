package ec.silmay.app.data.repository

import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import ec.silmay.app.domain.model.AppMessage
import ec.silmay.app.domain.model.ColeccionOperativa
import ec.silmay.app.domain.model.AppResult
import ec.silmay.app.domain.model.EstadoJornada
import ec.silmay.app.domain.model.RegistroPropio
import ec.silmay.app.domain.model.TipoCatalogo
import ec.silmay.app.domain.repository.CatalogoRepository
import ec.silmay.app.domain.repository.MisRegistrosRepository
import ec.silmay.app.domain.tiempo.DiaOperativo
import kotlinx.coroutines.tasks.await
import java.util.Date
import kotlin.coroutines.cancellation.CancellationException

/**
 * Registros propios desde la caché local del SDK (HU-20): lo guardado en este equipo,
 * incluidas las escrituras aún no enviadas. Funciona sin red.
 */
class MisRegistrosRepositoryImpl(
    private val firestore: FirebaseFirestore,
    private val catalogoRepository: CatalogoRepository
) : MisRegistrosRepository {

    override suspend fun listar(userId: String, desdeMillis: Long, hastaMillis: Long): AppResult<List<RegistroPropio>> = try {
        val desde = Timestamp(Date(desdeMillis))
        val hasta = Timestamp(Date(hastaMillis))
        val materiales = (catalogoRepository.obtenerItems(TipoCatalogo.MATERIALES, soloActivos = false) as? AppResult.Success)
            ?.data?.associate { it.id to it.nombre }.orEmpty()

        fun enRango(coleccion: ColeccionOperativa, campo: String) =
            firestore.collection(coleccion.valor)
                .whereEqualTo("userId", userId)
                .whereGreaterThanOrEqualTo(campo, desde)
                .whereLessThan(campo, hasta)

        val jornadas = enRango(ColeccionOperativa.JORNADAS, "horaInicio").get(Source.CACHE).await()
            .documents.filter { it.exists() }.map(JornadaRepositoryImpl::mapearJornada)
            .map {
                RegistroPropio(
                    tipo = ColeccionOperativa.JORNADAS,
                    uuid = it.uuid,
                    fechaMillis = it.horaInicioMillis,
                    etiqueta = it.maquinaId,
                    horas = it.horasEfectivas,
                    abierta = it.estado == EstadoJornada.ABIERTA
                )
            }
        val despachos = enRango(ColeccionOperativa.DESPACHOS, "fechaHora").get(Source.CACHE).await()
            .documents.filter { it.exists() }.map(DespachoRepositoryImpl::mapearDespacho)
            .map {
                RegistroPropio(
                    tipo = ColeccionOperativa.DESPACHOS,
                    uuid = it.uuid,
                    fechaMillis = it.fechaHoraMillis,
                    etiqueta = materiales[it.materialId] ?: it.materialId,
                    cantidad = it.cantidad,
                    unidad = it.unidadMedida,
                    montoUSD = it.valorUSD
                )
            }
        val gastos = enRango(ColeccionOperativa.GASTOS, "fechaHora").get(Source.CACHE).await()
            .documents.filter { it.exists() }.map(GastoRepositoryImpl::mapearGasto)
            .map {
                RegistroPropio(
                    tipo = ColeccionOperativa.GASTOS,
                    uuid = it.uuid,
                    fechaMillis = it.fechaHoraMillis,
                    etiqueta = it.rubro.valor,
                    montoUSD = it.montoUSD
                )
            }
        // Los cierres se identifican por día operativo (texto AAAA-MM-DD).
        val cierres = firestore.collection(ColeccionOperativa.CIERRES_CAJA.valor)
            .whereEqualTo("userId", userId)
            .whereGreaterThanOrEqualTo("fecha", DiaOperativo.de(desdeMillis).clave)
            .whereLessThanOrEqualTo("fecha", DiaOperativo.de(hastaMillis - 1).clave)
            .get(Source.CACHE).await()
            .documents.filter { it.exists() }.map(CierreCajaRepositoryImpl::mapearCierre)
            .map {
                RegistroPropio(
                    tipo = ColeccionOperativa.CIERRES_CAJA,
                    uuid = it.uuid,
                    fechaMillis = it.createdAtClientMillis,
                    etiqueta = it.fecha,
                    montoUSD = it.diferenciaUSD.toDouble()
                )
            }
        AppResult.Success(jornadas + despachos + gastos + cierres)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        AppResult.Error(AppMessage.MSG_18, e)
    }
}
