package ec.silmay.app.domain.usecase

import ec.silmay.app.domain.model.AppMessage
import ec.silmay.app.domain.model.AppResult
import ec.silmay.app.domain.model.Deduccion
import ec.silmay.app.domain.model.Jornada
import ec.silmay.app.domain.model.MotivoRevision
import ec.silmay.app.domain.model.SeveridadFalla
import ec.silmay.app.domain.repository.JornadaRepository
import ec.silmay.app.domain.sync.GeneradorUuid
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** HU-05 + HU-18: pausas con hora del sistema; la duración no la digita el operador. */
class PausasJornadaUseCaseTest {

    private val jornadaRepository: JornadaRepository = mockk()
    private val reloj = RelojProgramado(millis = INICIO + 4 * HORA)
    private val guardada = slot<Jornada>()
    private lateinit var pausar: PausarJornadaUseCase
    private lateinit var reanudar: ReanudarJornadaUseCase

    private fun conJornada(jornada: Jornada) {
        coEvery { jornadaRepository.obtenerJornadaPorUuid("jornada-1") } returns AppResult.Success(jornada)
    }

    @Before
    fun setUp() {
        conJornada(Fixtures.jornadaAbierta())
        coEvery { jornadaRepository.guardarJornada(capture(guardada)) } returns AppResult.Success("jornada-1")
        pausar = PausarJornadaUseCase(jornadaRepository, GeneradorUuid { "pausa-1" }, reloj)
        reanudar = ReanudarJornadaUseCase(jornadaRepository, reloj)
    }

    @Test
    fun `pausar persiste de inmediato la pausa en curso con la hora confiable`() = runTest {
        val jornada = (pausar(PausarJornadaParams("jornada-1", Fixtures.almuerzo)) as AppResult.Success).data

        val pausa = jornada.pausaEnCurso!!
        assertEquals("almuerzo", pausa.motivo) // se guarda el ID del catálogo, no el nombre
        assertEquals(INICIO + 4 * HORA, pausa.inicioMillis)
        assertNull(pausa.finMillis)
        assertFalse(pausa.esFalla)
        assertEquals(2L, jornada.revisionCliente)
        coVerify(exactly = 1) { jornadaRepository.guardarJornada(any()) }
    }

    @Test
    fun `la falla la determina el catalogo y exige severidad y descripcion`() = runTest {
        assertEquals(
            AppMessage.MSG_24,
            (pausar(PausarJornadaParams("jornada-1", Fixtures.fallaMecanica, descripcion = "Fuga en el cilindro")) as AppResult.Error).message
        )
        assertEquals(
            AppMessage.MSG_06,
            (pausar(PausarJornadaParams("jornada-1", Fixtures.fallaMecanica, SeveridadFalla.LEVE, "Fuga")) as AppResult.Error).message
        )
        val jornada = (pausar(
            PausarJornadaParams("jornada-1", Fixtures.fallaPorCatalogo, SeveridadFalla.CRITICA, "Cortocircuito en tablero")
        ) as AppResult.Success).data
        assertTrue(jornada.pausaEnCurso!!.esFalla)
        assertTrue(jornada.tieneFallaCritica)
    }

    @Test
    fun `un motivo que no es falla ignora severidad`() = runTest {
        val jornada = (pausar(PausarJornadaParams("jornada-1", Fixtures.almuerzo, SeveridadFalla.CRITICA)) as AppResult.Success).data
        assertNull(jornada.pausaEnCurso!!.severidad)
        assertFalse(jornada.tieneFallaCritica)
    }

    @Test
    fun `no se puede pausar dos veces (MSG_25)`() = runTest {
        val enPausa = Fixtures.jornadaAbierta().copy(
            deducciones = listOf(Deduccion("p0", "almuerzo", 0.0, inicioMillis = INICIO + HORA))
        )
        conJornada(enPausa)
        assertEquals(AppMessage.MSG_25, (pausar(PausarJornadaParams("jornada-1", Fixtures.traslado)) as AppResult.Error).message)
    }

    @Test
    fun `reanudar cierra la pausa y el sistema calcula la duracion`() = runTest {
        conJornada(
            Fixtures.jornadaAbierta(revision = 2).copy(
                deducciones = listOf(Deduccion("p0", "almuerzo", 0.0, inicioMillis = INICIO + 3 * HORA))
            )
        )
        reloj.millis = INICIO + 3 * HORA + 45 * 60_000L

        val jornada = (reanudar("jornada-1") as AppResult.Success).data

        val pausa = jornada.deducciones.single()
        assertEquals(0.8, pausa.duracionHoras, 0.0) // 45 min = 0,75 h -> 0,8
        assertEquals(INICIO + 3 * HORA + 45 * 60_000L, pausa.finMillis)
        assertNull(jornada.pausaEnCurso)
        assertEquals(3L, jornada.revisionCliente)
    }

    @Test
    fun `una pausa de menos de 3 minutos se descarta al reanudar`() = runTest {
        conJornada(
            Fixtures.jornadaAbierta().copy(
                deducciones = listOf(Deduccion("p0", "almuerzo", 0.0, inicioMillis = INICIO + HORA))
            )
        )
        reloj.millis = INICIO + HORA + 2 * 60_000L

        val jornada = (reanudar("jornada-1") as AppResult.Success).data

        assertTrue(jornada.deducciones.isEmpty())
    }

    @Test
    fun `reanudar sin pausa o sobre jornada cerrada es MSG_18`() = runTest {
        assertEquals(AppMessage.MSG_18, (reanudar("jornada-1") as AppResult.Error).message)
        conJornada(Fixtures.jornadaAbierta().copy(estado = ec.silmay.app.domain.model.EstadoJornada.CERRADA))
        assertEquals(AppMessage.MSG_18, (pausar(PausarJornadaParams("jornada-1", Fixtures.almuerzo)) as AppResult.Error).message)
    }

    @Test
    fun `reloj alterado al pausar marca la jornada para revision`() = runTest {
        reloj.sospechoso = true
        val jornada = (pausar(PausarJornadaParams("jornada-1", Fixtures.almuerzo)) as AppResult.Success).data
        assertTrue(jornada.requiereRevision)
        assertEquals(listOf(MotivoRevision.RELOJ_SOSPECHOSO.codigo), jornada.motivosRevision)
    }

    @Test
    fun `DEF-03 - pausar sin la hora del servidor en una jornada abierta con ella marca revision`() = runTest {
        conJornada(Fixtures.jornadaAbierta().copy(controlTiempo = Fixtures.marca(INICIO)))
        reloj.fuente = FuenteTiempo.DISPOSITIVO
        val jornada = (pausar(PausarJornadaParams("jornada-1", Fixtures.almuerzo)) as AppResult.Success).data
        assertEquals(listOf(MotivoRevision.RELOJ_SOSPECHOSO.codigo), jornada.motivosRevision)
    }
}
