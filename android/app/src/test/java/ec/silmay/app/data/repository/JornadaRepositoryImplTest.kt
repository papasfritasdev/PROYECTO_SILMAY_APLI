package ec.silmay.app.data.repository

import com.google.android.gms.tasks.Tasks
import com.google.firebase.Timestamp
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.Source
import ec.silmay.app.domain.model.AppResult
import ec.silmay.app.domain.model.ColeccionOperativa
import ec.silmay.app.domain.model.Deduccion
import ec.silmay.app.domain.model.EscrituraIndice
import ec.silmay.app.domain.model.EstadoJornada
import ec.silmay.app.domain.model.Jornada
import ec.silmay.app.domain.model.MetadatosControl
import ec.silmay.app.domain.model.SeveridadFalla
import ec.silmay.app.domain.repository.RegistroOperativoRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Date

class JornadaRepositoryImplTest {

    private lateinit var firestore: FirebaseFirestore
    private lateinit var registroOperativoRepository: RegistroOperativoRepository
    private lateinit var repo: JornadaRepositoryImpl

    private val jornadaPrueba = Jornada(
        uuid = "jornada-uuid-1",
        maquinaId = "EX-01",
        lugarId = "frente-1",
        horaInicioMillis = 1_700_000_000_000L,
        horaSalidaMillis = 1_700_028_800_000L,
        horometroInicial = 1000.0,
        horometroFinal = 1008.0,
        horasBrutas = 8.0,
        horasRestadas = 1.0,
        horasEfectivas = 7.0,
        deltaHorometro = 8.0,
        observaciones = "Turno regular",
        estado = EstadoJornada.CERRADA,
        tieneFallaCritica = false,
        notificadaFalla = false,
        procesada = false,
        deducciones = listOf(
            Deduccion(id = "d1", motivo = "almuerzo", duracionHoras = 1.0)
        ),
        userId = "usr-1",
        deviceId = "dev-1",
        zona = "cantera-banos",
        createdAtClientMillis = 1_700_000_000_000L
    )

    @Before
    fun setUp() {
        firestore = mockk()
        registroOperativoRepository = mockk()
        repo = JornadaRepositoryImpl(firestore, registroOperativoRepository)
    }

    @Test
    fun `guardarJornada serializa metadatos y datos y delega en registroOperativoRepository`() = runTest {
        val slotColeccion = slot<ColeccionOperativa>()
        val slotMetadatos = slot<MetadatosControl>()
        val slotDatos = slot<Map<String, Any?>>()

        coEvery {
            registroOperativoRepository.guardarConIndices(
                capture(slotColeccion),
                capture(slotMetadatos),
                capture(slotDatos),
                emptyList()
            )
        } returns AppResult.Success("jornada-uuid-1")

        val resultado = repo.guardarJornada(jornadaPrueba)

        assertTrue(resultado is AppResult.Success)
        assertEquals("jornada-uuid-1", (resultado as AppResult.Success).data)
        assertEquals(ColeccionOperativa.JORNADAS, slotColeccion.captured)
        assertEquals("jornada-uuid-1", slotMetadatos.captured.uuid)
        assertEquals("usr-1", slotMetadatos.captured.userId)
        assertEquals("cantera-banos", slotMetadatos.captured.zona)

        val datos = slotDatos.captured
        assertEquals("EX-01", datos["maquinaId"])
        assertEquals("frente-1", datos["lugarId"])
        assertEquals(1000.0, datos["horometroInicial"])
        assertEquals(1008.0, datos["horometroFinal"])
        assertEquals("cerrada", datos["estado"])
    }

    @Test
    fun `obtenerJornadaAbierta consulta y deserializa la jornada en cache`() = runTest {
        val colJornadas: CollectionReference = mockk()
        val queryUser: Query = mockk()
        val queryEstado: Query = mockk()
        val snapshot: QuerySnapshot = mockk()
        val doc = instantanea(
            "jornada-abierta-uuid",
            mapOf(
                "uuid" to "jornada-abierta-uuid", "maquinaId" to "EX-01", "lugarId" to "frente-1",
                "horaInicio" to Timestamp(Date(1_700_000_000_000L)), "horaSalida" to null,
                "horometroInicial" to 1000.0, "horasRestadas" to 0.0, "estado" to "abierta",
                "tieneFallaCritica" to false, "notificadaFalla" to false, "procesada" to false,
                "deducciones" to listOf(
                    mapOf(
                        "id" to "p1", "motivo" to "almuerzo", "duracionHoras" to 0.0, "esFalla" to false,
                        "inicio" to Timestamp(Date(1_700_000_600_000L)), "fin" to null
                    )
                ),
                "userId" to "usr-1", "deviceId" to "dev-1", "zona" to "cantera-banos",
                "createdAtClient" to Timestamp(Date(1_700_000_000_000L)),
                "revisionCliente" to 2L, "secuenciaDispositivo" to 5L,
                "controlTiempo" to mapOf("fuente" to "servidor", "elapsedRealtimeMs" to 1L, "desfaseMs" to 0L, "sospechoso" to false),
                "horometroReferencia" to 1000.0, "horometroAjustado" to false,
                "requiereRevision" to true, "motivosRevision" to listOf("reloj-sospechoso")
            )
        )

        every { firestore.collection(ColeccionOperativa.JORNADAS.valor) } returns colJornadas
        every { colJornadas.whereEqualTo("userId", "usr-1") } returns queryUser
        every { queryUser.whereEqualTo("estado", "abierta") } returns queryEstado
        every { queryEstado.get(Source.CACHE) } returns Tasks.forResult(snapshot)
        every { snapshot.documents } returns listOf(doc)

        val resultado = repo.obtenerJornadaAbierta("usr-1")

        assertTrue(resultado is AppResult.Success)
        val jornada = (resultado as AppResult.Success).data
        assertNotNull(jornada)
        assertEquals("jornada-abierta-uuid", jornada?.uuid)
        assertEquals(EstadoJornada.ABIERTA, jornada?.estado)
        assertTrue(jornada?.estaAbierta == true)
        assertEquals(2L, jornada?.revisionCliente)
        // HU-18: la pausa en curso y los controles se leen del documento
        assertEquals(1_700_000_600_000L, jornada?.pausaEnCurso?.inicioMillis)
        assertEquals(5L, jornada?.secuenciaDispositivo)
        assertEquals(1_700_000_000_000L, jornada?.controlTiempo?.millis)
        assertEquals(listOf("reloj-sospechoso"), jornada?.motivosRevision)
    }

    private fun indicesAlGuardar(jornada: Jornada): List<EscrituraIndice> {
        val indices = slot<List<EscrituraIndice>>()
        coEvery { registroOperativoRepository.guardarConIndices(any(), any(), any(), capture(indices)) } returns
            AppResult.Success(jornada.uuid)
        kotlinx.coroutines.runBlocking { repo.guardarJornada(jornada) }
        return indices.captured
    }

    @Test
    fun `DEF-05 - la apertura reserva el indice, el cierre lo libera y la pausa no lo toca`() {
        val abierta = jornadaPrueba.copy(estado = EstadoJornada.ABIERTA, revisionCliente = 1)
        assertEquals(
            listOf(EscrituraIndice("jornadaAbierta", "usr-1", mapOf("jornadaId" to "jornada-uuid-1", "userId" to "usr-1"))),
            indicesAlGuardar(abierta)
        )
        assertEquals(emptyList<EscrituraIndice>(), indicesAlGuardar(abierta.copy(revisionCliente = 2)))
        assertEquals(
            listOf(EscrituraIndice("jornadaAbierta", "usr-1", null)),
            indicesAlGuardar(jornadaPrueba.copy(revisionCliente = 3))
        )
    }

    @Test
    fun `DEF-05 - obtenerJornadaAbierta prefiere el servidor (cache vacia tras reinstalar)`() = runTest {
        val colJornadas: CollectionReference = mockk()
        val queryUser: Query = mockk()
        val queryEstado: Query = mockk()
        val vacio: QuerySnapshot = mockk()
        val delServidor: QuerySnapshot = mockk()
        val doc = instantanea(
            "j-servidor",
            mapOf(
                "uuid" to "j-servidor", "maquinaId" to "EX-01", "lugarId" to "frente-1",
                "horaInicio" to Timestamp(Date(1_700_000_000_000L)), "horometroInicial" to 1000.0,
                "estado" to "abierta", "userId" to "usr-1"
            )
        )
        every { firestore.collection(ColeccionOperativa.JORNADAS.valor) } returns colJornadas
        every { colJornadas.whereEqualTo("userId", "usr-1") } returns queryUser
        every { queryUser.whereEqualTo("estado", "abierta") } returns queryEstado
        every { queryEstado.get(Source.CACHE) } returns Tasks.forResult(vacio)
        every { queryEstado.get(Source.SERVER) } returns Tasks.forResult(delServidor)
        every { vacio.documents } returns emptyList()
        every { delServidor.documents } returns listOf(doc)

        val jornada = (repo.obtenerJornadaAbierta("usr-1") as AppResult.Success).data

        assertEquals("j-servidor", jornada?.uuid)
    }

    @Test
    fun `DEF-05 - sin red obtenerJornadaAbierta usa la cache`() = runTest {
        val colJornadas: CollectionReference = mockk()
        val queryUser: Query = mockk()
        val queryEstado: Query = mockk()
        val vacio: QuerySnapshot = mockk()
        every { firestore.collection(ColeccionOperativa.JORNADAS.valor) } returns colJornadas
        every { colJornadas.whereEqualTo("userId", "usr-1") } returns queryUser
        every { queryUser.whereEqualTo("estado", "abierta") } returns queryEstado
        every { queryEstado.get(Source.SERVER) } returns Tasks.forException(IllegalStateException("offline"))
        every { queryEstado.get(Source.CACHE) } returns Tasks.forResult(vacio)
        every { vacio.documents } returns emptyList()

        assertNull((repo.obtenerJornadaAbierta("usr-1") as AppResult.Success).data)
        io.mockk.verify { queryEstado.get(Source.CACHE) }
    }

    @Test
    fun `obtenerJornadaAbierta cuando no hay jornada abierta retorna null`() = runTest {
        val colJornadas: CollectionReference = mockk()
        val queryUser: Query = mockk()
        val queryEstado: Query = mockk()
        val snapshot: QuerySnapshot = mockk()

        every { firestore.collection(ColeccionOperativa.JORNADAS.valor) } returns colJornadas
        every { colJornadas.whereEqualTo("userId", "usr-1") } returns queryUser
        every { queryUser.whereEqualTo("estado", "abierta") } returns queryEstado
        every { queryEstado.get(Source.CACHE) } returns Tasks.forResult(snapshot)
        every { snapshot.documents } returns emptyList()

        val resultado = repo.obtenerJornadaAbierta("usr-1")

        assertTrue(resultado is AppResult.Success)
        assertNull((resultado as AppResult.Success).data)
    }

    @Test
    fun `obtenerUltimoHorometroMaquina retorna horometroActual`() = runTest {
        val colMaquinaria: CollectionReference = mockk()
        val docRef: DocumentReference = mockk()
        val doc: DocumentSnapshot = mockk()

        every { firestore.collection("maquinaria") } returns colMaquinaria
        every { colMaquinaria.document("EX-01") } returns docRef
        every { docRef.get(Source.CACHE) } returns Tasks.forResult(doc)
        every { doc.exists() } returns true
        every { doc.getDouble("horometroActual") } returns 1650.5

        val resultado = repo.obtenerUltimoHorometroMaquina("EX-01")

        assertTrue(resultado is AppResult.Success)
        assertEquals(1650.5, (resultado as AppResult.Success).data!!, 0.01)
    }

    // ---------------------------------------------------------------- HU-18

    @Test
    fun `el documento incluye los controles del sistema y el inicio y fin de las pausas`() {
        val conControles = jornadaPrueba.copy(
            secuenciaDispositivo = 12,
            horometroReferencia = 1000.0,
            horometroAjustado = true,
            motivoAjusteHorometro = "Cambio de tablero",
            requiereRevision = true,
            motivosRevision = listOf("horometro-ajustado"),
            controlTiempo = ec.silmay.app.domain.tiempo.MarcaTiempo(
                1_700_000_000_000L, 5L, ec.silmay.app.domain.tiempo.FuenteTiempo.SERVIDOR, 0L, false
            ),
            deducciones = listOf(
                Deduccion("d1", "almuerzo", 1.0, inicioMillis = 1_700_010_000_000L, finMillis = 1_700_013_600_000L)
            )
        )
        val doc = JornadaRepositoryImpl.aDocumento(conControles)
        assertEquals(12L, doc["secuenciaDispositivo"])
        assertEquals(true, doc["horometroAjustado"])
        assertEquals("Cambio de tablero", doc["motivoAjusteHorometro"])
        assertEquals(listOf("horometro-ajustado"), doc["motivosRevision"])
        assertEquals("servidor", (doc["controlTiempo"] as Map<*, *>)["fuente"])
        assertEquals(null, doc["controlTiempoCierre"])
        val pausa = (doc["deducciones"] as List<*>).single() as Map<*, *>
        assertEquals(Timestamp(Date(1_700_010_000_000L)), pausa["inicio"])
        assertEquals(Timestamp(Date(1_700_013_600_000L)), pausa["fin"])
    }

    @Test
    fun `ultimo horometro final local es el maximo de los cierres de esa maquina (solo cache)`() = runTest {
        val col: CollectionReference = mockk()
        val q1: Query = mockk()
        val q2: Query = mockk()
        val q3: Query = mockk()
        val snapshot: QuerySnapshot = mockk()
        every { firestore.collection(ColeccionOperativa.JORNADAS.valor) } returns col
        every { col.whereEqualTo("userId", "usr-1") } returns q1
        every { q1.whereEqualTo("maquinaId", "EX-01") } returns q2
        every { q2.whereEqualTo("estado", "cerrada") } returns q3
        every { q3.get(Source.CACHE) } returns Tasks.forResult(snapshot)
        every { snapshot.documents } returns listOf(
            instantanea("a", mapOf("horometroFinal" to 1007.5)),
            instantanea("b", mapOf("horometroFinal" to 1015.0)),
            instantanea("c", mapOf("horometroFinal" to null))
        )

        val resultado = repo.obtenerUltimoHorometroFinalLocal("usr-1", "EX-01")

        assertEquals(1015.0, (resultado as AppResult.Success).data!!, 0.0)
        io.mockk.verify(exactly = 0) { q3.get(Source.SERVER) }
    }
}
