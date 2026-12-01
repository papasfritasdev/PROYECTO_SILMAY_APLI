package ec.silmay.app.domain.usecase

import ec.silmay.app.domain.model.AppMessage
import ec.silmay.app.domain.model.AppResult
import ec.silmay.app.domain.model.EstadoJornada
import ec.silmay.app.domain.model.Jornada
import ec.silmay.app.domain.model.MotivoRevision
import ec.silmay.app.domain.model.ParametrosSistema
import ec.silmay.app.domain.model.Rol
import ec.silmay.app.domain.repository.AuthRepository
import ec.silmay.app.domain.repository.CatalogoRepository
import ec.silmay.app.domain.repository.DispositivoRepository
import ec.silmay.app.domain.repository.JornadaRepository
import ec.silmay.app.domain.sync.GeneradorUuid
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** HU-04 CA1/CA4 + HU-18 CA1/CA3/CA4: apertura sin discrecionalidad. */
class IniciarJornadaUseCaseTest {
    private var bloqueoCaptura: ec.silmay.app.domain.model.AppMessage? = null
    private val guardia = ec.silmay.app.domain.seguridad.GuardiaCaptura { bloqueoCaptura }

    private val authRepository: AuthRepository = mockk()
    private val dispositivoRepository: DispositivoRepository = mockk()
    private val jornadaRepository: JornadaRepository = mockk()
    private val catalogoRepository: CatalogoRepository = mockk()
    private val reloj = RelojProgramado()
    private val secuencia = SecuenciaEnMemoria(actual = 41)
    private val guardada = slot<Jornada>()
    private lateinit var useCase: IniciarJornadaUseCase

    @Before
    fun setUp() {
        coEvery { authRepository.obtenerSesionActual() } returns Fixtures.sesion
        every { dispositivoRepository.obtenerDeviceId() } returns "dev-1"
        coEvery { jornadaRepository.obtenerJornadaAbierta("op-42") } returns AppResult.Success(null)
        coEvery { jornadaRepository.obtenerUltimoHorometroMaquina("EX-01") } returns AppResult.Success(1000.0)
        coEvery { jornadaRepository.obtenerUltimoHorometroFinalLocal("op-42", "EX-01") } returns AppResult.Success(null)
        coEvery { jornadaRepository.guardarJornada(capture(guardada)) } returns AppResult.Success("uuid-1")
        coEvery { catalogoRepository.obtenerParametros() } returns ParametrosSistema()
        useCase = IniciarJornadaUseCase(
            authRepository, dispositivoRepository, jornadaRepository,
            ObtenerHorometroReferenciaUseCase(jornadaRepository), secuencia,
            GeneradorUuid { "uuid-1" }, reloj, catalogoRepository, guardia
        )
    }

    @Test
    fun `CA1 - abre con el horometro de referencia, hora confiable y correlativo`() = runTest {
        val resultado = useCase(IniciarJornadaParams("EX-01", "frente-1"))

        val jornada = (resultado as AppResult.Success).data
        assertEquals(EstadoJornada.ABIERTA, jornada.estado)
        assertEquals(1000.0, jornada.horometroInicial, 0.0)
        assertEquals(1000.0, jornada.horometroReferencia!!, 0.0)
        assertFalse(jornada.horometroAjustado)
        assertEquals(Fixtures.INICIO, jornada.horaInicioMillis)
        assertEquals(Fixtures.INICIO, jornada.controlTiempo!!.millis)
        assertEquals(42L, jornada.secuenciaDispositivo)
        assertEquals(1L, jornada.revisionCliente)
        assertFalse(jornada.requiereRevision)
        assertEquals("uuid-1", guardada.captured.uuid)
    }

    @Test
    fun `CA1 - la referencia es el maximo entre servidor y cierre local no sincronizado`() = runTest {
        coEvery { jornadaRepository.obtenerUltimoHorometroFinalLocal("op-42", "EX-01") } returns AppResult.Success(1007.5)

        val jornada = (useCase(IniciarJornadaParams("EX-01", "frente-1")) as AppResult.Success).data

        assertEquals(1007.5, jornada.horometroInicial, 0.0)
    }

    @Test
    fun `CA1 - declarar el mismo valor no cuenta como ajuste`() = runTest {
        val jornada = (useCase(IniciarJornadaParams("EX-01", "frente-1", horometroDeclarado = 1000.04)) as AppResult.Success).data
        assertFalse(jornada.horometroAjustado)
        assertEquals(1000.0, jornada.horometroInicial, 0.0)
    }

    @Test
    fun `CA1 - un horometro distinto sin motivo se rechaza con MSG_20 y no consume correlativo`() = runTest {
        val resultado = useCase(IniciarJornadaParams("EX-01", "frente-1", horometroDeclarado = 1012.0))

        assertEquals(AppMessage.MSG_20, (resultado as AppResult.Error).message)
        assertEquals(41L, secuencia.actual)
        coVerify(exactly = 0) { jornadaRepository.guardarJornada(any()) }
    }

    @Test
    fun `CA1 - un horometro distinto con motivo se acepta y queda marcado para revision`() = runTest {
        val jornada = (useCase(
            IniciarJornadaParams("EX-01", "frente-1", horometroDeclarado = 1012.04, motivoAjuste = "  Cambio de tablero  ")
        ) as AppResult.Success).data

        assertEquals(1012.0, jornada.horometroInicial, 0.0)
        assertTrue(jornada.horometroAjustado)
        assertEquals("Cambio de tablero", jornada.motivoAjusteHorometro)
        assertTrue(jornada.requiereRevision)
        assertEquals(listOf(MotivoRevision.HOROMETRO_AJUSTADO.codigo), jornada.motivosRevision)
    }

    @Test
    fun `DEF-02 - el horometro no retrocede (MSG_35) aunque haya motivo`() = runTest {
        val resultado = useCase(
            IniciarJornadaParams("EX-01", "frente-1", horometroDeclarado = 990.0, motivoAjuste = "Tablero cambiado")
        )
        assertEquals(AppMessage.MSG_35, (resultado as AppResult.Error).message)
        assertEquals(41L, secuencia.actual)
        coVerify(exactly = 0) { jornadaRepository.guardarJornada(any()) }
    }

    @Test
    fun `DEF-02 - un cierre local mal digitado se puede corregir a la baja hasta el oficial`() = runTest {
        coEvery { jornadaRepository.obtenerUltimoHorometroFinalLocal("op-42", "EX-01") } returns AppResult.Success(1100.0)

        val corregida = useCase(
            IniciarJornadaParams("EX-01", "frente-1", horometroDeclarado = 1008.0, motivoAjuste = "Error al digitar ayer")
        )
        assertEquals(1008.0, (corregida as AppResult.Success).data.horometroInicial, 0.0)
        assertTrue(corregida.data.horometroAjustado)

        val bajoOficial = useCase(
            IniciarJornadaParams("EX-01", "frente-1", horometroDeclarado = 999.0, motivoAjuste = "Error al digitar ayer")
        )
        assertEquals(AppMessage.MSG_35, (bajoOficial as AppResult.Error).message)
    }

    @Test
    fun `DEF-02 - un salto mayor al tope configurable se rechaza con MSG_36`() = runTest {
        val sobreTope = useCase(
            IniciarJornadaParams("EX-01", "frente-1", horometroDeclarado = 1024.1, motivoAjuste = "Trabajo sin registrar")
        )
        assertEquals(AppMessage.MSG_36, (sobreTope as AppResult.Error).message)

        val enTope = useCase(
            IniciarJornadaParams("EX-01", "frente-1", horometroDeclarado = 1024.0, motivoAjuste = "Trabajo sin registrar")
        )
        assertEquals(1024.0, (enTope as AppResult.Success).data.horometroInicial, 0.0)

        coEvery { catalogoRepository.obtenerParametros() } returns ParametrosSistema(topeAjusteHorometroHoras = 2.0)
        val conTopeBajo = useCase(
            IniciarJornadaParams("EX-01", "frente-1", horometroDeclarado = 1003.0, motivoAjuste = "Trabajo sin registrar")
        )
        assertEquals(AppMessage.MSG_36, (conTopeBajo as AppResult.Error).message)
    }

    @Test
    fun `CA3 - reloj alterado marca la jornada para revision`() = runTest {
        reloj.sospechoso = true
        val jornada = (useCase(IniciarJornadaParams("EX-01", "frente-1")) as AppResult.Success).data
        assertEquals(listOf(MotivoRevision.RELOJ_SOSPECHOSO.codigo), jornada.motivosRevision)
    }

    @Test
    fun `HU-04 CA4 - con una jornada abierta se rechaza con MSG_14`() = runTest {
        coEvery { jornadaRepository.obtenerJornadaAbierta("op-42") } returns AppResult.Success(Fixtures.jornadaAbierta())
        assertEquals(AppMessage.MSG_14, (useCase(IniciarJornadaParams("EX-01", "frente-1")) as AppResult.Error).message)
    }

    @Test
    fun `si no se puede verificar la jornada abierta no se arriesga a duplicarla`() = runTest {
        coEvery { jornadaRepository.obtenerJornadaAbierta("op-42") } returns AppResult.Error(AppMessage.MSG_18)
        assertEquals(AppMessage.MSG_18, (useCase(IniciarJornadaParams("EX-01", "frente-1")) as AppResult.Error).message)
    }

    @Test
    fun `seleccion vacia es MSG_24 y maquina desconocida es MSG_18`() = runTest {
        assertEquals(AppMessage.MSG_24, (useCase(IniciarJornadaParams("", "frente-1")) as AppResult.Error).message)
        coEvery { jornadaRepository.obtenerUltimoHorometroMaquina("X") } returns AppResult.Success(null)
        coEvery { jornadaRepository.obtenerUltimoHorometroFinalLocal("op-42", "X") } returns AppResult.Success(null)
        assertEquals(AppMessage.MSG_18, (useCase(IniciarJornadaParams("X", "frente-1")) as AppResult.Error).message)
    }

    @Test
    fun `cuenta deshabilitada o rol web no puede abrir jornada (MSG_13)`() = runTest {
        coEvery { authRepository.obtenerSesionActual() } returns Fixtures.sesion.copy(estado = false)
        assertEquals(AppMessage.MSG_13, (useCase(IniciarJornadaParams("EX-01", "frente-1")) as AppResult.Error).message)
        coEvery { authRepository.obtenerSesionActual() } returns Fixtures.sesion.copy(rol = Rol.CONTADOR)
        assertEquals(AppMessage.MSG_13, (useCase(IniciarJornadaParams("EX-01", "frente-1")) as AppResult.Error).message)
    }

    @Test
    fun `si el guardado falla se libera el correlativo y se propaga MSG_04`() = runTest {
        coEvery { jornadaRepository.guardarJornada(any()) } returns AppResult.Error(AppMessage.MSG_04)

        val resultado = useCase(IniciarJornadaParams("EX-01", "frente-1"))

        assertEquals(AppMessage.MSG_04, (resultado as AppResult.Error).message)
        assertEquals(listOf(42L), secuencia.liberadas)
        assertEquals(41L, secuencia.actual)
    }

    @Test
    fun `HU-17 CA1 - con la sesion offline caducada no se captura (MSG_29)`() = runTest {
        bloqueoCaptura = AppMessage.MSG_29
        assertEquals(AppMessage.MSG_29, (useCase(IniciarJornadaParams("EX-01", "frente-1")) as AppResult.Error).message)
    }
}
