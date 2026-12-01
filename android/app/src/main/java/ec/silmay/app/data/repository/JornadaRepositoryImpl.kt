package ec.silmay.app.data.repository

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import ec.silmay.app.data.mapper.ControlTiempoMapper
import ec.silmay.app.domain.model.AppMessage
import ec.silmay.app.domain.model.AppResult
import ec.silmay.app.domain.model.ColeccionOperativa
import ec.silmay.app.domain.model.Coordenadas
import ec.silmay.app.domain.model.Deduccion
import ec.silmay.app.domain.model.EscrituraIndice
import ec.silmay.app.domain.model.EstadoJornada
import ec.silmay.app.domain.model.Jornada
import ec.silmay.app.domain.model.MetadatosControl
import ec.silmay.app.domain.model.SeveridadFalla
import ec.silmay.app.domain.repository.JornadaRepository
import ec.silmay.app.domain.repository.RegistroOperativoRepository
import kotlinx.coroutines.tasks.await
import java.util.Date
import kotlin.coroutines.cancellation.CancellationException

/**
 * Implementación de JornadaRepository para persistencia y consulta offline-first (HU-04, HU-18).
 * Escribe mediante [RegistroOperativoRepository] (UUID v4 + `set()`) y lee de la caché
 * de Firestore (Source.CACHE) para disponibilidad plena en modo avión (RNF-12).
 */
class JornadaRepositoryImpl(
    private val firestore: FirebaseFirestore,
    private val registroOperativoRepository: RegistroOperativoRepository
) : JornadaRepository {

    override suspend fun guardarJornada(jornada: Jornada): AppResult<String> {
        val metadatos = MetadatosControl(
            uuid = jornada.uuid,
            createdAtClientMillis = jornada.createdAtClientMillis,
            userId = jornada.userId,
            deviceId = jornada.deviceId,
            zona = jornada.zona,
            revisionCliente = jornada.revisionCliente
        )
        return registroOperativoRepository.guardarConIndices(
            ColeccionOperativa.JORNADAS, metadatos, aDocumento(jornada), indicesDe(jornada)
        )
    }

    /**
     * DEF-05: la apertura reserva `jornadaAbierta/{userId}` y el cierre lo libera, en el
     * mismo lote. Una pausa (actualización de una jornada abierta) no lo toca.
     */
    private fun indicesDe(jornada: Jornada): List<EscrituraIndice> = when {
        jornada.estaAbierta && jornada.revisionCliente == MetadatosControl.REVISION_INICIAL -> listOf(
            EscrituraIndice(
                EscrituraIndice.JORNADA_ABIERTA, jornada.userId,
                mapOf("jornadaId" to jornada.uuid, "userId" to jornada.userId)
            )
        )
        jornada.estaCerrada && jornada.revisionCliente > MetadatosControl.REVISION_INICIAL ->
            listOf(EscrituraIndice(EscrituraIndice.JORNADA_ABIERTA, jornada.userId, null))
        else -> emptyList()
    }

    /**
     * HU-04 CA4 / DEF-05: con red se consulta el servidor, así una jornada abierta en otro
     * equipo o antes de reinstalar la app aparece y se puede continuar o cerrar.
     */
    override suspend fun obtenerJornadaAbierta(userId: String): AppResult<Jornada?> = consultar {
        firestore.collection(ColeccionOperativa.JORNADAS.valor)
            .whereEqualTo("userId", userId)
            .whereEqualTo("estado", EstadoJornada.ABIERTA.valor)
            .leerServidorPrimero()
            .documents.firstOrNull { it.exists() }?.let(::mapearJornada)
    }

    override suspend fun obtenerJornadaPorUuid(uuid: String): AppResult<Jornada?> = consultar {
        val docRef = firestore.collection(ColeccionOperativa.JORNADAS.valor).document(uuid)
        val doc = try {
            docRef.get(Source.CACHE).await()
        } catch (_: Exception) {
            docRef.get(Source.DEFAULT).await()
        }
        if (doc.exists()) mapearJornada(doc) else null
    }

    override suspend fun obtenerUltimoHorometroMaquina(maquinaId: String): AppResult<Double?> = consultar {
        val docRef = firestore.collection("maquinaria").document(maquinaId)
        val doc = try {
            docRef.get(Source.CACHE).await()
        } catch (_: Exception) {
            docRef.get(Source.DEFAULT).await()
        }
        if (doc.exists()) doc.getDouble("horometroActual") ?: doc.getDouble("horometroBase") else null
    }

    /** Solo caché: los cierres aún no sincronizados están, por definición, en el disco. */
    override suspend fun obtenerUltimoHorometroFinalLocal(userId: String, maquinaId: String): AppResult<Double?> =
        consultar {
            firestore.collection(ColeccionOperativa.JORNADAS.valor)
                .whereEqualTo("userId", userId)
                .whereEqualTo("maquinaId", maquinaId)
                .whereEqualTo("estado", EstadoJornada.CERRADA.valor)
                .get(Source.CACHE)
                .await()
                .documents
                .mapNotNull { it.getDouble("horometroFinal") }
                .maxOrNull()
        }

    private suspend fun <T> consultar(bloque: suspend () -> T): AppResult<T> = try {
        AppResult.Success(bloque())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        AppResult.Error(AppMessage.MSG_18, e)
    }

    companion object {
        private fun ts(millis: Long?): Timestamp? = millis?.let { Timestamp(Date(it)) }

        private fun millis(valor: Any?): Long? = when (valor) {
            is Timestamp -> valor.toDate().time
            is Number -> valor.toLong()
            else -> null
        }

        /** Campos de negocio de la jornada (docs/firebase-schema.md §2.2). */
        fun aDocumento(jornada: Jornada): Map<String, Any?> = mapOf(
            "maquinaId" to jornada.maquinaId,
            "lugarId" to jornada.lugarId,
            "horaInicio" to ts(jornada.horaInicioMillis),
            "horaSalida" to ts(jornada.horaSalidaMillis),
            "horometroInicial" to jornada.horometroInicial,
            "horometroFinal" to jornada.horometroFinal,
            "horasBrutas" to jornada.horasBrutas,
            "horasRestadas" to jornada.horasRestadas,
            "horasEfectivas" to jornada.horasEfectivas,
            "deltaHorometro" to jornada.deltaHorometro,
            "observaciones" to jornada.observaciones,
            "estado" to jornada.estado.valor,
            "tieneFallaCritica" to jornada.tieneFallaCritica,
            "notificadaFalla" to jornada.notificadaFalla,
            "procesada" to jornada.procesada,
            "deducciones" to jornada.deducciones.map { d ->
                mapOf(
                    "id" to d.id,
                    "motivo" to d.motivo,
                    "duracionHoras" to d.duracionHoras,
                    "esFalla" to d.esFalla,
                    "severidad" to d.severidad?.valor,
                    "descripcion" to d.descripcion,
                    "coordenadas" to d.coordenadas?.let { mapOf("lat" to it.lat, "lng" to it.lng) },
                    "inicio" to ts(d.inicioMillis),
                    "fin" to ts(d.finMillis)
                )
            },
            // HU-18: control sistémico
            "secuenciaDispositivo" to jornada.secuenciaDispositivo,
            "controlTiempo" to ControlTiempoMapper.aMapa(jornada.controlTiempo),
            "controlTiempoCierre" to ControlTiempoMapper.aMapa(jornada.controlTiempoCierre),
            "horometroReferencia" to jornada.horometroReferencia,
            "horometroAjustado" to jornada.horometroAjustado,
            "motivoAjusteHorometro" to jornada.motivoAjusteHorometro,
            "requiereRevision" to jornada.requiereRevision,
            "motivosRevision" to jornada.motivosRevision,
            "motivoExcesoHorometro" to jornada.motivoExcesoHorometro
        )

        fun mapearJornada(doc: DocumentSnapshot): Jornada {
            val horaInicioMillis = millis(doc.get("horaInicio")) ?: 0L
            val horaSalidaMillis = millis(doc.get("horaSalida"))

            val deducciones = (doc.get("deducciones") as? List<*>)?.mapNotNull { elemento ->
                val map = elemento as? Map<*, *> ?: return@mapNotNull null
                val id = map["id"] as? String ?: return@mapNotNull null
                val motivo = map["motivo"] as? String ?: return@mapNotNull null
                val coords = map["coordenadas"] as? Map<*, *>
                Deduccion(
                    id = id,
                    motivo = motivo,
                    duracionHoras = (map["duracionHoras"] as? Number)?.toDouble() ?: 0.0,
                    esFalla = map["esFalla"] as? Boolean ?: false,
                    severidad = SeveridadFalla.desdeValor(map["severidad"] as? String),
                    descripcion = map["descripcion"] as? String,
                    coordenadas = coords?.let {
                        Coordenadas(
                            (it["lat"] as? Number)?.toDouble() ?: 0.0,
                            (it["lng"] as? Number)?.toDouble() ?: 0.0
                        )
                    },
                    inicioMillis = millis(map["inicio"]),
                    finMillis = millis(map["fin"])
                )
            } ?: emptyList()

            return Jornada(
                uuid = doc.getString("uuid") ?: doc.id,
                maquinaId = doc.getString("maquinaId") ?: "",
                lugarId = doc.getString("lugarId") ?: "",
                horaInicioMillis = horaInicioMillis,
                horaSalidaMillis = horaSalidaMillis,
                horometroInicial = doc.getDouble("horometroInicial") ?: 0.0,
                horometroFinal = doc.getDouble("horometroFinal"),
                horasBrutas = doc.getDouble("horasBrutas"),
                horasRestadas = doc.getDouble("horasRestadas") ?: 0.0,
                horasEfectivas = doc.getDouble("horasEfectivas"),
                deltaHorometro = doc.getDouble("deltaHorometro"),
                observaciones = doc.getString("observaciones"),
                estado = EstadoJornada.desdeValor(doc.getString("estado")),
                tieneFallaCritica = doc.getBoolean("tieneFallaCritica") ?: false,
                notificadaFalla = doc.getBoolean("notificadaFalla") ?: false,
                procesada = doc.getBoolean("procesada") ?: false,
                deducciones = deducciones,
                userId = doc.getString("userId") ?: "",
                deviceId = doc.getString("deviceId") ?: "",
                zona = doc.getString("zona") ?: "",
                createdAtClientMillis = millis(doc.get("createdAtClient")) ?: horaInicioMillis,
                revisionCliente = doc.getLong(MetadatosControl.REVISION_CLIENTE) ?: MetadatosControl.REVISION_INICIAL,
                secuenciaDispositivo = doc.getLong("secuenciaDispositivo") ?: 0L,
                controlTiempo = ControlTiempoMapper.desdeMapa(doc.get("controlTiempo"), horaInicioMillis),
                controlTiempoCierre = ControlTiempoMapper.desdeMapa(doc.get("controlTiempoCierre"), horaSalidaMillis),
                horometroReferencia = doc.getDouble("horometroReferencia"),
                horometroAjustado = doc.getBoolean("horometroAjustado") ?: false,
                motivoAjusteHorometro = doc.getString("motivoAjusteHorometro"),
                requiereRevision = doc.getBoolean("requiereRevision") ?: false,
                motivosRevision = (doc.get("motivosRevision") as? List<*>)?.filterIsInstance<String>() ?: emptyList(),
                motivoExcesoHorometro = doc.getString("motivoExcesoHorometro")
            )
        }
    }
}
