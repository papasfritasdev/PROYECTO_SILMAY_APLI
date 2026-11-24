package ec.silmay.app.presentation.gastos

import ec.silmay.app.domain.model.AppMessage
import ec.silmay.app.domain.model.AppResult
import ec.silmay.app.domain.model.Gasto
import ec.silmay.app.domain.model.Maquinaria
import ec.silmay.app.domain.model.MetodoCobro
import ec.silmay.app.domain.model.Rol
import ec.silmay.app.domain.model.RubroGasto
import ec.silmay.app.domain.model.UsuarioSesion
import ec.silmay.app.domain.repository.AuthRepository
import ec.silmay.app.domain.repository.CatalogoRepository
import ec.silmay.app.domain.repository.GastoRepository
import ec.silmay.app.domain.tiempo.DiaOperativo
import ec.silmay.app.domain.tiempo.FuenteTiempo
import ec.silmay.app.domain.tiempo.MarcaTiempo
import ec.silmay.app.domain.usecase.RegistrarGastoParams
import ec.silmay.app.domain.usecase.RegistrarGastoUseCase
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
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

/** HU-06: totalizador del día en vivo y formulario sin preselecciones. */
@OptIn(ExperimentalCoroutinesApi::class)
class GastosViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val auth: AuthRepository = mockk()
    private val catalogo: CatalogoRepository = mockk()
    private val repo: GastoRepository = mockk()
    private val registrar: RegistrarGastoUseCase = mockk()
    private val ahora = 1_765_480_000_000L
    private val gastosHoy = MutableStateFlow<List<Gasto>>(emptyList())
    private val excavadora = Maquinaria("EX-01", null, "CAT", "320", "excavadora")

    private fun gasto(monto: Double) = Gasto(
        "g", RubroGasto.COMBUSTIBLE, null, monto, "c", "EX-01", MetodoCobro.EFECTIVO, ahora,
        userId = "op-1", deviceId = "d", zona = "z", createdAtClientMillis = ahora
    )

    private fun vm() = GastosViewModel(auth, catalogo, repo, registrar) {
        MarcaTiempo(ahora, 1L, FuenteTiempo.SERVIDOR, 0L, false)
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        coEvery { auth.obtenerSesionActual() } returns UsuarioSesion("op-1", "e", "n", "c", Rol.OPERADOR, "z", true)
        coEvery { catalogo.obtenerMaquinaria(true) } returns AppResult.Success(listOf(excavadora))
        val dia = DiaOperativo.de(ahora)
        every { repo.observarGastos("op-1", dia.desdeMillis, dia.hastaMillis) } returns gastosHoy
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `CA3 - el total del dia se actualiza en vivo con los gastos del dia operativo`() = runTest {
        val vm = vm()
        advanceUntilIdle()
        assertEquals(BigDecimal("0.00"), vm.uiState.value.resumen.total)

        gastosHoy.value = listOf(gasto(10.25), gasto(4.75))
        advanceUntilIdle()
        assertEquals(BigDecimal("15.00"), vm.uiState.value.resumen.total)
        assertEquals(2, vm.uiState.value.gastosHoy.size)
    }

    @Test
    fun `envia lo digitado y limpia el formulario tras guardar`() = runTest {
        coEvery { registrar(any()) } returns AppResult.Success(gasto(45.5))
        val vm = vm()
        advanceUntilIdle()
        vm.alSeleccionarRubro(RubroGasto.COMBUSTIBLE)
        vm.alCambiarMonto("45.5")
        vm.alSeleccionarMetodo(MetodoCobro.EFECTIVO)
        vm.alCambiarComprobante("001")
        vm.alSeleccionarUnidad(excavadora)
        vm.guardar()
        advanceUntilIdle()

        coVerify { registrar(RegistrarGastoParams(RubroGasto.COMBUSTIBLE, 45.5, "001", "EX-01", MetodoCobro.EFECTIVO, "")) }
        assertNull(vm.uiState.value.rubro)
        assertEquals("", vm.uiState.value.monto)
        assertEquals(1, vm.uiState.value.guardados)
    }

    @Test
    fun `un error marca faltantes (MSG_24), conserva lo digitado y vibra`() = runTest {
        coEvery { registrar(any()) } returns AppResult.Error(AppMessage.MSG_24)
        val vm = vm()
        advanceUntilIdle()
        vm.alCambiarMonto("12")
        var vibro = false
        vm.guardar { vibro = true }
        advanceUntilIdle()
        assertTrue(vibro)
        assertTrue(vm.uiState.value.camposFaltantes)
        assertEquals("12", vm.uiState.value.monto)
    }
}
