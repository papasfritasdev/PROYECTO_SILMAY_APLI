package ec.silmay.app.presentation.caja

import ec.silmay.app.domain.model.AppMessage
import ec.silmay.app.domain.model.AppResult
import ec.silmay.app.domain.model.CierreCaja
import ec.silmay.app.domain.model.ResumenCaja
import ec.silmay.app.domain.model.TotalesCaja
import ec.silmay.app.domain.usecase.CerrarCajaParams
import ec.silmay.app.domain.usecase.CerrarCajaUseCase
import ec.silmay.app.domain.usecase.ConsultarCajaDelDiaUseCase
import ec.silmay.app.domain.usecase.EstadoCajaDia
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.math.BigDecimal

/** HU-19: diferencia en vivo, motivo obligatorio y confirmación en dos pasos. */
@OptIn(ExperimentalCoroutinesApi::class)
class CierreCajaViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val consultar: ConsultarCajaDelDiaUseCase = mockk()
    private val cerrar: CerrarCajaUseCase = mockk()
    private val resumen = ResumenCaja(
        "2026-12-11", BigDecimal("20.00"),
        TotalesCaja(cobradoEfectivo = BigDecimal("180.00"), gastosEfectivo = BigDecimal("45.50")),
        listOf("d1"), listOf("g1")
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        coEvery { consultar() } returns AppResult.Success(EstadoCajaDia(resumen, null))
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `la diferencia se calcula en vivo y un descuadre exige motivo antes de confirmar`() = runTest {
        val vm = CierreCajaViewModel(consultar, cerrar)
        advanceUntilIdle()

        vm.alCambiarEfectivoContado("154.50")
        assertEquals(BigDecimal("0.00"), vm.uiState.value.diferencia)
        assertFalse(vm.uiState.value.requiereMotivo)

        vm.alCambiarEfectivoContado("150")
        assertEquals(BigDecimal("-4.50"), vm.uiState.value.diferencia)
        assertTrue(vm.uiState.value.requiereMotivo)
        vm.revisar()
        assertEquals(AppMessage.MSG_27, vm.uiState.value.errorMensaje)
        assertFalse(vm.uiState.value.confirmando)

        vm.alCambiarMotivo("Vuelto")
        vm.revisar()
        assertTrue(vm.uiState.value.confirmando)
    }

    @Test
    fun `confirmar cierra y recarga el estado del dia`() = runTest {
        coEvery { cerrar(any()) } returns AppResult.Success(mockk<CierreCaja>())
        val vm = CierreCajaViewModel(consultar, cerrar)
        advanceUntilIdle()
        vm.alCambiarEfectivoContado("154.5")
        vm.alCambiarEntregado("150")
        vm.revisar()
        vm.confirmar()
        advanceUntilIdle()
        coVerify { cerrar(CerrarCajaParams(154.5, 150.0, "")) }
        coVerify(exactly = 2) { consultar() }
        assertFalse(vm.uiState.value.confirmando)
    }

    @Test
    fun `sin efectivo contado no avanza (MSG_07)`() = runTest {
        val vm = CierreCajaViewModel(consultar, cerrar)
        advanceUntilIdle()
        vm.revisar()
        assertEquals(AppMessage.MSG_07, vm.uiState.value.errorMensaje)
    }
}
