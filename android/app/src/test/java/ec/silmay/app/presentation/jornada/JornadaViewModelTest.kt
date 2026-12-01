package ec.silmay.app.presentation.jornada

import ec.silmay.app.domain.model.AppMessage
import ec.silmay.app.domain.model.AppResult
import ec.silmay.app.domain.model.CalculoCierreJornada
import ec.silmay.app.domain.model.EstadoJornada
import ec.silmay.app.domain.model.MotivoRevision
import ec.silmay.app.domain.model.ItemCatalogo
import ec.silmay.app.domain.model.Jornada
import ec.silmay.app.domain.model.Maquinaria
import ec.silmay.app.domain.model.Rol
import ec.silmay.app.domain.model.SeveridadFalla
import ec.silmay.app.domain.model.TipoCatalogo
import ec.silmay.app.domain.model.UsuarioSesion
import ec.silmay.app.domain.repository.AuthRepository
import ec.silmay.app.domain.repository.CatalogoRepository
import ec.silmay.app.domain.repository.JornadaRepository
import ec.silmay.app.domain.usecase.CerrarJornadaParams
import ec.silmay.app.domain.usecase.CerrarJornadaUseCase
import ec.silmay.app.domain.usecase.IniciarJornadaParams
import ec.silmay.app.domain.usecase.IniciarJornadaUseCase
import ec.silmay.app.domain.usecase.ObtenerHorometroReferenciaUseCase
import ec.silmay.app.domain.usecase.PausarJornadaParams
import ec.silmay.app.domain.usecase.PausarJornadaUseCase
import ec.silmay.app.domain.usecase.ReanudarJornadaUseCase
import ec.silmay.app.domain.usecase.ResumenCierre
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** HU-04/HU-05/HU-18: flujo de la jornada en el ViewModel. */
@OptIn(ExperimentalCoroutinesApi::class)
class JornadaViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val auth: AuthRepository = mockk()
    private val catalogo: CatalogoRepository = mockk()
    private val jornadas: JornadaRepository = mockk()
    private val referencia: ObtenerHorometroReferenciaUseCase = mockk()
    private val iniciar: IniciarJornadaUseCase = mockk()
    private val pausar: PausarJornadaUseCase = mockk()
    private val reanudar: ReanudarJornadaUseCase = mockk()
    private val cerrar: CerrarJornadaUseCase = mockk()

    private val sesion = UsuarioSesion("op-1", "op@silmay.ec", "Carlos", "0922879580", Rol.OPERADOR, "cantera-banos", true)
    private val excavadora = Maquinaria("EX-01", null, "CAT", "320", "excavadora", horometroActual = 1000.0)
    private val volqueta = Maquinaria("VOL-01", "PBA-1234", "Hino", "500", "volqueta")
    private val frente = ItemCatalogo("frente-1", "Frente 1")
    private val almuerzo = ItemCatalogo("almuerzo", "Almuerzo")
    private val abierta = Jornada(
        uuid = "j-1", maquinaId = "EX-01", lugarId = "frente-1", horaInicioMillis = 1L,
        horometroInicial = 1000.0, userId = "op-1", deviceId = "d", zona = "z", createdAtClientMillis = 1L
    )

    private fun vm() = JornadaViewModel(auth, catalogo, jornadas, referencia, iniciar, pausar, reanudar, cerrar)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        coEvery { auth.obtenerSesionActual() } returns sesion
        coEvery { jornadas.obtenerJornadaAbierta("op-1") } returns AppResult.Success(null)
        coEvery { catalogo.obtenerMaquinaria(true) } returns AppResult.Success(listOf(excavadora, volqueta))
        coEvery { catalogo.obtenerItems(TipoCatalogo.LUGARES, true) } returns AppResult.Success(listOf(frente))
        coEvery { catalogo.obtenerItems(TipoCatalogo.MOTIVOS, true) } returns AppResult.Success(listOf(almuerzo))
        coEvery { referencia("op-1", "EX-01") } returns 1007.5
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `carga catalogos sin preseleccionar y excluye volquetas de la jornada`() = runTest {
        val vm = vm()
        advanceUntilIdle()
        val estado = vm.uiState.value
        assertFalse(estado.cargando)
        assertEquals(listOf(excavadora), estado.maquinas)
        assertNull(estado.maquinaSeleccionada)
        assertNull(estado.lugarSeleccionado)
    }

    @Test
    fun `al elegir maquina muestra el horometro de referencia del sistema`() = runTest {
        val vm = vm()
        advanceUntilIdle()
        vm.alSeleccionarMaquina(excavadora)
        advanceUntilIdle()
        assertEquals(1007.5, vm.uiState.value.horometroReferencia!!, 0.0)
    }

    @Test
    fun `iniciar sin selecciones marca campos faltantes con MSG_24 sin llamar al caso de uso`() = runTest {
        val vm = vm()
        advanceUntilIdle()
        vm.iniciarJornada()
        assertEquals(AppMessage.MSG_24, vm.uiState.value.errorMensaje)
        assertTrue(vm.uiState.value.camposFaltantes)
        coVerify(exactly = 0) { iniciar(any()) }
    }

    @Test
    fun `iniciar envia el horometro declarado solo si se activo el ajuste`() = runTest {
        coEvery { iniciar(any()) } returns AppResult.Success(abierta)
        val vm = vm()
        advanceUntilIdle()
        vm.alSeleccionarMaquina(excavadora)
        vm.alSeleccionarLugar(frente)
        vm.iniciarJornada()
        advanceUntilIdle()
        coVerify { iniciar(IniciarJornadaParams("EX-01", "frente-1", null, "")) }
        assertEquals(abierta, vm.uiState.value.jornadaActiva)

        vm.alCambiarDeclararOtroHorometro(true)
        vm.alCambiarHorometroDeclarado("1012.0")
        vm.alCambiarMotivoAjuste("Cambio de tablero")
        vm.iniciarJornada()
        advanceUntilIdle()
        coVerify { iniciar(IniciarJornadaParams("EX-01", "frente-1", 1012.0, "Cambio de tablero")) }
    }

    @Test
    fun `un error del caso de uso se muestra sin perder lo digitado`() = runTest {
        coEvery { iniciar(any()) } returns AppResult.Error(AppMessage.MSG_20)
        val vm = vm()
        advanceUntilIdle()
        vm.alSeleccionarMaquina(excavadora)
        vm.alSeleccionarLugar(frente)
        vm.alCambiarDeclararOtroHorometro(true)
        vm.alCambiarHorometroDeclarado("1012.0")
        vm.iniciarJornada()
        advanceUntilIdle()
        assertEquals(AppMessage.MSG_20, vm.uiState.value.errorMensaje)
        assertEquals("1012.0", vm.uiState.value.horometroDeclarado)
    }

    @Test
    fun `pausar exige motivo y al confirmar cierra el dialogo con la jornada actualizada`() = runTest {
        coEvery { jornadas.obtenerJornadaAbierta("op-1") } returns AppResult.Success(abierta)
        val enPausa = abierta.copy(revisionCliente = 2)
        coEvery { pausar(any()) } returns AppResult.Success(enPausa)
        val vm = vm()
        advanceUntilIdle()

        vm.abrirDialogoPausa()
        vm.confirmarPausa()
        assertEquals(AppMessage.MSG_24, vm.uiState.value.errorMensaje)

        vm.alSeleccionarMotivoPausa(almuerzo)
        vm.alSeleccionarSeveridad(SeveridadFalla.LEVE)
        vm.confirmarPausa()
        advanceUntilIdle()
        coVerify { pausar(PausarJornadaParams("j-1", almuerzo, SeveridadFalla.LEVE, "")) }
        assertFalse(vm.uiState.value.mostrarDialogoPausa)
        assertEquals(enPausa, vm.uiState.value.jornadaActiva)
    }

    @Test
    fun `reanudar actualiza la jornada`() = runTest {
        coEvery { jornadas.obtenerJornadaAbierta("op-1") } returns AppResult.Success(abierta)
        val reanudada = abierta.copy(revisionCliente = 3)
        coEvery { reanudar("j-1") } returns AppResult.Success(reanudada)
        val vm = vm()
        advanceUntilIdle()
        vm.reanudar()
        advanceUntilIdle()
        assertEquals(reanudada, vm.uiState.value.jornadaActiva)
    }

    @Test
    fun `cierre en dos pasos - revisar muestra el calculo y confirmar sella`() = runTest {
        coEvery { jornadas.obtenerJornadaAbierta("op-1") } returns AppResult.Success(abierta)
        val resumen = ResumenCierre(CalculoCierreJornada(8.0, 1.0, 7.0, 7.5, false), 2L, emptyList())
        coEvery { cerrar.previsualizar(CerrarJornadaParams("j-1", 1007.5, "", "")) } returns AppResult.Success(resumen)
        coEvery { cerrar(CerrarJornadaParams("j-1", 1007.5, "", "")) } returns
            AppResult.Success(abierta.copy(estado = EstadoJornada.CERRADA))
        val vm = vm()
        advanceUntilIdle()

        vm.revisarCierre()
        assertEquals(AppMessage.MSG_24, vm.uiState.value.errorMensaje) // sin horómetro final

        vm.alCambiarHorometroFinal("1007.5")
        vm.revisarCierre()
        advanceUntilIdle()
        assertEquals(resumen, vm.uiState.value.resumenCierre)
        coVerify(exactly = 0) { cerrar(any()) }

        var volvio = false
        vm.confirmarCierre { volvio = true }
        advanceUntilIdle()
        assertTrue(volvio)
        assertNull(vm.uiState.value.jornadaActiva)
        assertNull(vm.uiState.value.resumenCierre)
    }

    @Test
    fun `un error al previsualizar el cierre se muestra (MSG_19)`() = runTest {
        coEvery { jornadas.obtenerJornadaAbierta("op-1") } returns AppResult.Success(abierta)
        coEvery { cerrar.previsualizar(any()) } returns AppResult.Error(AppMessage.MSG_19)
        val vm = vm()
        advanceUntilIdle()
        vm.alCambiarHorometroFinal("1000.1")
        vm.revisarCierre()
        advanceUntilIdle()
        assertEquals(AppMessage.MSG_19, vm.uiState.value.errorMensaje)
        assertNull(vm.uiState.value.resumenCierre)
    }

    @Test
    fun `DEF-02 - sin motivo del exceso (MSG_37) el dialogo sigue abierto y luego sella con el motivo`() = runTest {
        coEvery { jornadas.obtenerJornadaAbierta("op-1") } returns AppResult.Success(abierta)
        val resumen = ResumenCierre(
            CalculoCierreJornada(8.0, 0.0, 8.0, 100.0, false), 2L,
            listOf(MotivoRevision.DELTA_SUPERA_JORNADA.codigo)
        )
        coEvery { cerrar.previsualizar(any()) } returns AppResult.Success(resumen)
        coEvery { cerrar(CerrarJornadaParams("j-1", 1100.0, "", "")) } returns AppResult.Error(AppMessage.MSG_37)
        coEvery { cerrar(CerrarJornadaParams("j-1", 1100.0, "", "Traslado")) } returns
            AppResult.Success(abierta.copy(estado = EstadoJornada.CERRADA))
        val vm = vm()
        advanceUntilIdle()
        vm.alCambiarHorometroFinal("1100")
        vm.revisarCierre()
        advanceUntilIdle()

        vm.confirmarCierre {}
        advanceUntilIdle()
        assertEquals(AppMessage.MSG_37, vm.uiState.value.errorMensaje)
        assertEquals(resumen, vm.uiState.value.resumenCierre)

        vm.alCambiarMotivoExceso("Traslado")
        var volvio = false
        vm.confirmarCierre { volvio = true }
        advanceUntilIdle()
        assertTrue(volvio)
        assertEquals("", vm.uiState.value.motivoExceso)
    }

    @Test
    fun `cancelar la confirmacion no cierra la jornada`() = runTest {
        coEvery { jornadas.obtenerJornadaAbierta("op-1") } returns AppResult.Success(abierta)
        coEvery { cerrar.previsualizar(any()) } returns
            AppResult.Success(ResumenCierre(CalculoCierreJornada(8.0, 0.0, 8.0, 8.0, false), 2L, emptyList()))
        val vm = vm()
        advanceUntilIdle()
        vm.alCambiarHorometroFinal("1008")
        vm.revisarCierre()
        advanceUntilIdle()
        vm.cancelarCierre()
        assertNull(vm.uiState.value.resumenCierre)
        assertEquals(abierta, vm.uiState.value.jornadaActiva)
        coVerify(exactly = 0) { cerrar(any()) }
    }
}
