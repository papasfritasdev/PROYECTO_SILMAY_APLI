package ec.silmay.app.domain.usecase

import ec.silmay.app.domain.model.AppMessage
import ec.silmay.app.domain.model.AppResult
import ec.silmay.app.domain.model.Deduccion
import ec.silmay.app.domain.model.EstadoJornada
import ec.silmay.app.domain.model.Jornada
import ec.silmay.app.domain.model.MotivoRevision
import ec.silmay.app.domain.model.ParametrosSistema
import ec.silmay.app.domain.model.SeveridadFalla
import ec.silmay.app.domain.repository.CatalogoRepository
import ec.silmay.app.domain.repository.JornadaRepository
import ec.silmay.app.domain.tiempo.FuenteTiempo
import ec.silmay.app.domain.usecase.Fixtures.HORA
import ec.silmay.app.domain.usecase.Fixtures.INICIO
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** HU-04 CA2/CA3 + HU-18 CA2/CA3: cierre con hora del sistema y coherencia del horómetro. */
class CerrarJornadaUseCaseTest {

    private val jornadaRepository: JornadaRepository = mockk()
    private val catalogoRepository: CatalogoRepository = mockk()
    private val reloj = RelojProgramado(millis = INICIO + 8 * HORA)
    private val guardada = slot<Jornada>()
    private lateinit var useCase: CerrarJornadaUseCase

    private fun conJornada(jornada: Jornada) {
        coEvery { jornadaRepository.obtenerJornadaPorUuid("jornada-1") } returns AppResult.Success(jornada)
    }

    private val conAlmuerzo = Fixtures.jornadaAbierta(revision = 3).copy(
        deducciones = listOf(
            Deduccion("p1", "almuerzo", 1.0, inicioMillis = INICIO + 4 * HORA, finMillis = INICIO + 5 * HORA)
        )
    )

    @Before
    fun setUp() {
        conJornada(conAlmuerzo)
        coEvery { catalogoRepository.obtenerParametros() } returns ParametrosSistema()
        coEvery { jornadaRepository.guardarJornada(capture(guardada)) } returns AppResult.Success("jornada-1")
        useCase = CerrarJornadaUseCase(jornadaRepository, catalogoRepository, reloj)
    }

    @Test
    fun `cierre exitoso con hora del sistema, metricas oficiales y revision + 1`() = runTest {
        val cerrada = (useCase(CerrarJornadaParams("jornada-1", 1007.5, " Sin novedades ")) as AppResult.Success).data

        assertEquals(EstadoJornada.CERRADA, cerrada.estado)
        assertEquals(INICIO + 8 * HORA, cerrada.horaSalidaMillis)
        assertEquals(8.0, cerrada.horasBrutas!!, 0.0)
        assertEquals(1.0, cerrada.horasRestadas, 0.0)
        assertEquals(7.0, cerrada.horasEfectivas!!, 0.0)
        assertEquals(7.5, cerrada.deltaHorometro!!, 0.0)
        assertEquals("Sin novedades", cerrada.observaciones)
        assertEquals(4L, cerrada.revisionCliente)
        assertEquals(INICIO + 8 * HORA, cerrada.controlTiempoCierre!!.millis)
        assertFalse(cerrada.requiereRevision)
        coVerify(exactly = 1) { jornadaRepository.guardarJornada(any()) }
    }

    @Test
    fun `previsualizar calcula lo mismo sin guardar`() = runTest {
        val resumen = (useCase.previsualizar(CerrarJornadaParams("jornada-1", 1007.5)) as AppResult.Success).data

        assertEquals(7.0, resumen.calculo.horasEfectivas, 0.0)
        assertFalse(resumen.requiereRevision)
        coVerify(exactly = 0) { jornadaRepository.guardarJornada(any()) }
    }

    @Test
    fun `una pausa en curso se cierra a la hora de salida`() = runTest {
        conJornada(
            Fixtures.jornadaAbierta().copy(
                deducciones = listOf(Deduccion("p1", "traslado", 0.0, inicioMillis = INICIO + 7 * HORA))
            )
        )

        val cerrada = (useCase(CerrarJornadaParams("jornada-1", 1007.5)) as AppResult.Success).data

        assertEquals(1.0, cerrada.deducciones.single().duracionHoras, 0.0)
        assertEquals(INICIO + 8 * HORA, cerrada.deducciones.single().finMillis)
        assertEquals(7.0, cerrada.horasEfectivas!!, 0.0)
    }

    @Test
    fun `CA2 - delta incoherente no bloquea pero marca revision`() = runTest {
        val cerrada = (useCase(CerrarJornadaParams("jornada-1", 1012.0, motivoExceso = " Traslado con motor ")) as AppResult.Success).data // Δ 12 > 8 + 1
        assertTrue(cerrada.requiereRevision)
        assertEquals(listOf(MotivoRevision.DELTA_SUPERA_JORNADA.codigo), cerrada.motivosRevision)
        assertEquals("Traslado con motor", cerrada.motivoExcesoHorometro)

        val bajo = (useCase(CerrarJornadaParams("jornada-1", 1003.0)) as AppResult.Success).data // Δ 3 < 7 - 1
        assertEquals(listOf(MotivoRevision.DELTA_INFERIOR_A_EFECTIVAS.codigo), bajo.motivosRevision)
    }

    @Test
    fun `DEF-02 - un delta que supera la jornada exige motivo (MSG_37) y no guarda`() = runTest {
        val resumen = (useCase.previsualizar(CerrarJornadaParams("jornada-1", 1100.0)) as AppResult.Success).data
        assertTrue(resumen.exigeMotivoExceso)

        for (motivo in listOf(null, "   ")) {
            val resultado = useCase(CerrarJornadaParams("jornada-1", 1100.0, motivoExceso = motivo))
            assertEquals(AppMessage.MSG_37, (resultado as AppResult.Error).message)
        }
        coVerify(exactly = 0) { jornadaRepository.guardarJornada(any()) }
    }

    @Test
    fun `DEF-02 - un motivo de exceso sin exceso no se guarda`() = runTest {
        val cerrada = (useCase(CerrarJornadaParams("jornada-1", 1007.5, motivoExceso = "no aplica")) as AppResult.Success).data
        assertEquals(null, cerrada.motivoExcesoHorometro)
    }

    @Test
    fun `la tolerancia de coherencia se lee de parametros del sistema`() = runTest {
        coEvery { catalogoRepository.obtenerParametros() } returns ParametrosSistema(toleranciaHorometroHoras = 5.0)
        val cerrada = (useCase(CerrarJornadaParams("jornada-1", 1012.0)) as AppResult.Success).data
        assertFalse(cerrada.requiereRevision)
    }

    @Test
    fun `conserva los motivos de apertura y agrega reloj alterado al cerrar`() = runTest {
        conJornada(conAlmuerzo.copy(requiereRevision = true, motivosRevision = listOf(MotivoRevision.HOROMETRO_AJUSTADO.codigo)))
        reloj.sospechoso = true

        val cerrada = (useCase(CerrarJornadaParams("jornada-1", 1007.5)) as AppResult.Success).data

        assertEquals(
            listOf(MotivoRevision.HOROMETRO_AJUSTADO.codigo, MotivoRevision.RELOJ_SOSPECHOSO.codigo),
            cerrada.motivosRevision
        )
    }

    @Test
    fun `DEF-03 - abierta con hora del servidor y cerrada sin ella (reinicio sin red) queda en revision`() = runTest {
        conJornada(conAlmuerzo.copy(controlTiempo = Fixtures.marca(INICIO)))
        reloj.fuente = FuenteTiempo.DISPOSITIVO

        val cerrada = (useCase(CerrarJornadaParams("jornada-1", 1007.5)) as AppResult.Success).data

        assertTrue(cerrada.requiereRevision)
        assertEquals(listOf(MotivoRevision.RELOJ_SOSPECHOSO.codigo), cerrada.motivosRevision)
    }

    @Test
    fun `DEF-03 - abierta y cerrada con el reloj del dispositivo coherente no se marca`() = runTest {
        conJornada(conAlmuerzo.copy(controlTiempo = Fixtures.marca(INICIO, fuente = FuenteTiempo.DISPOSITIVO)))
        reloj.fuente = FuenteTiempo.DISPOSITIVO

        val cerrada = (useCase(CerrarJornadaParams("jornada-1", 1007.5)) as AppResult.Success).data

        assertFalse(cerrada.requiereRevision)
    }

    @Test
    fun `MSG_05, MSG_19 y jornada ya cerrada`() = runTest {
        assertEquals(AppMessage.MSG_05, (useCase(CerrarJornadaParams("jornada-1", 999.0)) as AppResult.Error).message)

        conJornada(Fixtures.jornadaAbierta())
        reloj.millis = INICIO + 2 * 60_000L
        assertEquals(AppMessage.MSG_19, (useCase(CerrarJornadaParams("jornada-1", 1000.1)) as AppResult.Error).message)

        conJornada(conAlmuerzo.copy(estado = EstadoJornada.CERRADA))
        assertEquals(AppMessage.MSG_18, (useCase(CerrarJornadaParams("jornada-1", 1007.5)) as AppResult.Error).message)
        coVerify(exactly = 0) { jornadaRepository.guardarJornada(any()) }
    }

    @Test
    fun `falla critica registrada en una pausa queda en la jornada cerrada`() = runTest {
        conJornada(
            Fixtures.jornadaAbierta().copy(
                deducciones = listOf(
                    Deduccion(
                        "p1", "falla-mecanica", 1.0, esFalla = true, severidad = SeveridadFalla.CRITICA,
                        descripcion = "Rotura de manguera hidráulica",
                        inicioMillis = INICIO + 2 * HORA, finMillis = INICIO + 3 * HORA
                    )
                )
            )
        )
        val cerrada = (useCase(CerrarJornadaParams("jornada-1", 1007.0)) as AppResult.Success).data
        assertTrue(cerrada.tieneFallaCritica)
    }
}
