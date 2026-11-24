package ec.silmay.app.presentation.despacho

import ec.silmay.app.domain.model.AppMessage
import ec.silmay.app.domain.model.AppResult
import ec.silmay.app.domain.model.Despacho
import ec.silmay.app.domain.model.ItemCatalogo
import ec.silmay.app.domain.model.Jornada
import ec.silmay.app.domain.model.Maquinaria
import ec.silmay.app.domain.model.MetodoCobro
import ec.silmay.app.domain.model.Rol
import ec.silmay.app.domain.model.TipoCatalogo
import ec.silmay.app.domain.model.UnidadMedida
import ec.silmay.app.domain.model.UsuarioSesion
import ec.silmay.app.domain.repository.AuthRepository
import ec.silmay.app.domain.repository.CatalogoRepository
import ec.silmay.app.domain.repository.JornadaRepository
import ec.silmay.app.domain.usecase.RegistrarDespachoParams
import ec.silmay.app.domain.usecase.RegistrarDespachoUseCase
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.math.BigDecimal

/** HU-03 + HU-18: despacho sin preselecciones con valor calculado por el sistema. */
@OptIn(ExperimentalCoroutinesApi::class)
class DespachoViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val auth: AuthRepository = mockk()
    private val catalogo: CatalogoRepository = mockk()
    private val jornadas: JornadaRepository = mockk()
    private val registrar: RegistrarDespachoUseCase = mockk()

    private val sesion = UsuarioSesion("op-1", "op@silmay.ec", "Carlos", "0922879580", Rol.OPERADOR, "cantera-banos", true)
    private val arena = ItemCatalogo("arena-fina", "Arena fina", precioM3USD = 15.0, precioViajeUSD = 120.0)
    private val ripio = ItemCatalogo("ripio", "Ripio")
    private val cliente = ItemCatalogo("cliente-1", "Constructora Demo")
    private val frente = ItemCatalogo("frente-1", "Frente 1")
    private val volqueta = Maquinaria("VOL-03", "PBA-1234", "Hino", "500", "volqueta")
    private val excavadora = Maquinaria("EX-01", null, "CAT", "320", "excavadora")
    private val jornada = Jornada(
        uuid = "j-1", maquinaId = "EX-01", lugarId = "frente-1", horaInicioMillis = 1L,
        horometroInicial = 1000.0, userId = "op-1", deviceId = "d", zona = "z", createdAtClientMillis = 1L
    )

    private fun vm() = DespachoViewModel(auth, catalogo, jornadas, registrar)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        coEvery { auth.obtenerSesionActual() } returns sesion
        coEvery { jornadas.obtenerJornadaAbierta("op-1") } returns AppResult.Success(jornada)
        coEvery { catalogo.obtenerItems(TipoCatalogo.MATERIALES, true) } returns AppResult.Success(listOf(arena, ripio))
        coEvery { catalogo.obtenerItems(TipoCatalogo.CLIENTES, true) } returns AppResult.Success(listOf(cliente))
        coEvery { catalogo.obtenerItems(TipoCatalogo.LUGARES, true) } returns AppResult.Success(listOf(frente))
        coEvery { catalogo.obtenerMaquinaria(true) } returns AppResult.Success(listOf(volqueta, excavadora))
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun completar(vm: DespachoViewModel) {
        vm.alSeleccionarMaterial(arena)
        vm.alSeleccionarUnidad(UnidadMedida.M3)
        vm.alCambiarCantidad("12.5")
        vm.alSeleccionarCliente(cliente)
        vm.alSeleccionarVolqueta(volqueta)
        vm.alSeleccionarMetodoCobro(MetodoCobro.TRANSFERENCIA)
    }

    @Test
    fun `carga catalogos sin preseleccionar nada y hereda el frente de la jornada`() = runTest {
        val vm = vm()
        advanceUntilIdle()
        val e = vm.uiState.value
        assertNull(e.material); assertNull(e.unidad); assertNull(e.cliente); assertNull(e.volqueta); assertNull(e.metodoCobro)
        assertEquals(listOf(volqueta), e.volquetas)
        assertEquals(frente, e.lugarHeredado)
    }

    @Test
    fun `el valor lo calcula el sistema en vivo con el precio de catalogo`() = runTest {
        val vm = vm()
        advanceUntilIdle()
        completar(vm)
        assertEquals(BigDecimal("187.50"), vm.uiState.value.cotizacion!!.valorTotalUSD)

        vm.alCambiarAplicarDescuento(true)
        vm.alCambiarDescuento("7.5")
        assertEquals(BigDecimal("180.00"), vm.uiState.value.cotizacion!!.valorTotalUSD)
    }

    @Test
    fun `material sin precio se avisa con MSG_21 apenas se elige la unidad`() = runTest {
        val vm = vm()
        advanceUntilIdle()
        vm.alSeleccionarMaterial(ripio)
        vm.alSeleccionarUnidad(UnidadMedida.M3)
        assertEquals(AppMessage.MSG_21, vm.uiState.value.errorCotizacion)
        assertNull(vm.uiState.value.cotizacion)
    }

    @Test
    fun `guardar sin completar marca faltantes, avisa con haptica y no llama al caso de uso`() = runTest {
        val vm = vm()
        advanceUntilIdle()
        var vibro = false
        vm.guardarDespacho { vibro = true }
        assertTrue(vibro)
        assertEquals(AppMessage.MSG_24, vm.uiState.value.errorMensaje)
        assertTrue(vm.uiState.value.camposFaltantes)
        coVerify(exactly = 0) { registrar(any()) }
    }

    @Test
    fun `guardar envia las selecciones y limpia el formulario sin arrastrar valores`() = runTest {
        coEvery { registrar(any()) } returns AppResult.Success(mockk<Despacho>())
        val vm = vm()
        advanceUntilIdle()
        completar(vm)
        vm.guardarDespacho()
        advanceUntilIdle()

        coVerify {
            registrar(
                RegistrarDespachoParams(
                    "arena-fina", UnidadMedida.M3, 12.5, "cliente-1", "VOL-03",
                    MetodoCobro.TRANSFERENCIA, "frente-1", 0.0, null
                )
            )
        }
        val e = vm.uiState.value
        assertEquals(1, e.guardados)
        assertNull(e.material); assertNull(e.cliente); assertNull(e.metodoCobro)
        assertEquals("", e.cantidad)
        assertEquals(frente, e.lugarHeredado)
    }

    @Test
    fun `un error al guardar conserva lo digitado y vibra (HU-03 CA3)`() = runTest {
        coEvery { registrar(any()) } returns AppResult.Error(AppMessage.MSG_04)
        val vm = vm()
        advanceUntilIdle()
        completar(vm)
        var vibro = false
        vm.guardarDespacho { vibro = true }
        advanceUntilIdle()
        assertTrue(vibro)
        assertEquals(AppMessage.MSG_04, vm.uiState.value.errorMensaje)
        assertEquals("12.5", vm.uiState.value.cantidad)
        assertEquals(arena, vm.uiState.value.material)
    }

    @Test
    fun `cambiar de unidad limpia la cantidad para no reinterpretar m3 como viajes`() = runTest {
        val vm = vm()
        advanceUntilIdle()
        completar(vm)
        vm.alSeleccionarUnidad(UnidadMedida.VIAJES)
        assertEquals("", vm.uiState.value.cantidad)
        assertNull(vm.uiState.value.cotizacion)
    }
}
