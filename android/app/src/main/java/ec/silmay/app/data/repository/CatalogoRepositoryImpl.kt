package ec.silmay.app.data.repository

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.Source
import ec.silmay.app.domain.model.AppMessage
import ec.silmay.app.domain.model.AppResult
import ec.silmay.app.domain.model.ItemCatalogo
import ec.silmay.app.domain.model.Maquinaria
import ec.silmay.app.domain.model.ParametrosSistema
import ec.silmay.app.domain.model.TipoCatalogo
import ec.silmay.app.domain.repository.CatalogoRepository
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException

/**
 * Implementación de CatalogoRepository con estrategia Offline-First (HU-07 CA2, CA4).
 *
 * Las pantallas leen de la caché de Firestore (Source.CACHE) para responder al instante
 * en campo (RNF-12); si la caché está vacía recurren a Source.DEFAULT. La caché se
 * mantiene al día con [actualizarDesdeServidor], que se ejecuta tras el login y al
 * recuperar la red (corrige HU-07 CA2/CA4 del Sprint 3: antes solo se leía del
 * servidor si la caché estaba vacía, así que los cambios del administrador no llegaban).
 */
class CatalogoRepositoryImpl @Inject constructor(
    private val firestore: FirebaseFirestore
) : CatalogoRepository {

    private fun itemsDe(tipo: TipoCatalogo) =
        firestore.collection("catalogos").document(tipo.valor).collection("items")

    override suspend fun obtenerItems(
        tipo: TipoCatalogo,
        soloActivos: Boolean
    ): AppResult<List<ItemCatalogo>> = consultar {
        val coleccion = itemsDe(tipo)
        val query = if (soloActivos) coleccion.whereEqualTo("activo", true) else coleccion
        leerPreferenteCache(query).documents.mapNotNull(::mapearItem)
    }

    override suspend fun obtenerMaquinaria(soloOperativas: Boolean): AppResult<List<Maquinaria>> = consultar {
        val coleccion = firestore.collection("maquinaria")
        val query = if (soloOperativas) coleccion.whereEqualTo("estado", "operativa") else coleccion
        leerPreferenteCache(query).documents.map(::mapearMaquinaria)
    }

    override suspend fun obtenerMaquinariaPorCodigo(codigoInterno: String): AppResult<Maquinaria?> = consultar {
        val docRef = firestore.collection("maquinaria").document(codigoInterno)
        val doc = try {
            docRef.get(Source.CACHE).await()
        } catch (_: Exception) {
            docRef.get(Source.DEFAULT).await()
        }
        if (doc.exists()) mapearMaquinaria(doc) else null
    }

    override suspend fun obtenerParametros(): ParametrosSistema = try {
        val doc = firestore.collection("parametros").document("sistema").get(Source.CACHE).await()
        ParametrosSistema(
            toleranciaHorometroHoras = doc.getDouble("toleranciaHorometroHoras")?.takeIf { it > 0.0 }
                ?: ParametrosSistema.TOLERANCIA_HOROMETRO_POR_DEFECTO,
            horasCaducidadSesionOffline = doc.getLong("horasCaducidadSesionOffline")?.takeIf { it in 1L..720L }
                ?: ParametrosSistema.HORAS_CADUCIDAD_POR_DEFECTO,
            topeAjusteHorometroHoras = doc.getDouble("topeAjusteHorometroHoras")?.takeIf { it > 0.0 }
                ?: ParametrosSistema.TOPE_AJUSTE_HOROMETRO_POR_DEFECTO
        )
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        // Sin caché del documento (primer arranque sin red): valores por defecto.
        ParametrosSistema()
    }

    override suspend fun actualizarDesdeServidor(): Boolean = try {
        // Todos los ítems (también los dados de baja) para que la caché refleje las bajas.
        TipoCatalogo.entries.forEach { itemsDe(it).get(Source.SERVER).await() }
        firestore.collection("maquinaria").get(Source.SERVER).await()
        firestore.collection("parametros").document("sistema").get(Source.SERVER).await()
        true
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }

    private suspend fun leerPreferenteCache(query: Query): QuerySnapshot = try {
        val cache = query.get(Source.CACHE).await()
        if (cache.documents.isEmpty()) query.get(Source.DEFAULT).await() else cache
    } catch (_: Exception) {
        query.get(Source.DEFAULT).await()
    }

    private suspend fun <T> consultar(bloque: suspend () -> T): AppResult<T> = try {
        AppResult.Success(bloque())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        AppResult.Error(AppMessage.MSG_18, e)
    }

    companion object {
        fun mapearItem(doc: DocumentSnapshot): ItemCatalogo? {
            val nombre = doc.getString("nombre") ?: return null
            return ItemCatalogo(
                id = doc.id,
                nombre = nombre,
                activo = doc.getBoolean("activo") ?: true,
                esFalla = doc.getBoolean("esFalla") ?: (doc.id in ItemCatalogo.IDS_MOTIVOS_FALLA),
                precioM3USD = doc.getDouble("precioM3USD"),
                precioViajeUSD = doc.getDouble("precioViajeUSD")
            )
        }

        fun mapearMaquinaria(doc: DocumentSnapshot): Maquinaria {
            val horometroBase = doc.getDouble("horometroBase") ?: 0.0
            val intervalo = doc.getDouble("intervaloMantenimiento") ?: 250.0
            return Maquinaria(
                codigoInterno = doc.getString("codigoInterno") ?: doc.id,
                placa = doc.getString("placa"),
                marca = doc.getString("marca") ?: "",
                modelo = doc.getString("modelo") ?: "",
                tipoEquipo = doc.getString("tipoEquipo") ?: "",
                horometroBase = horometroBase,
                horometroActual = doc.getDouble("horometroActual") ?: horometroBase,
                intervaloMantenimiento = intervalo,
                proximoMantenimientoHoras = doc.getDouble("proximoMantenimientoHoras") ?: (horometroBase + intervalo),
                estado = doc.getString("estado") ?: "operativa"
            )
        }
    }
}
