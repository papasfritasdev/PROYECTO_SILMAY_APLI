package ec.silmay.app.presentation.pin

import ec.silmay.app.domain.model.AppMessage
import ec.silmay.app.domain.model.AppResult
import ec.silmay.app.domain.seguridad.GestorSesionSegura
import ec.silmay.app.domain.seguridad.ResultadoPin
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

@OptIn(ExperimentalCoroutinesApi::class)
class PinViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val gestor: GestorSesionSegura = mockk()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun PinViewModel.teclear(pin: String) = pin.forEach(::digito)

    @Test
    fun `el teclado admite como maximo 6 digitos y borrar quita el ultimo`() {
        val vm = PinViewModel(gestor)
        vm.iniciar(ModoPin.INGRESAR, 5)
        vm.teclear("12345678")
        assertEquals("123456", vm.uiState.value.digitos)
        vm.borrar()
        assertEquals("12345", vm.uiState.value.digitos)
        vm.teclear("")
        assertTrue(vm.uiState.value.puedeContinuar)
    }

    @Test
    fun `ingresar con PIN incorrecto muestra MSG_32 e intentos, y el bloqueo termina`() = runTest {
        coEvery { gestor.verificarPin("1111") } returns ResultadoPin.Incorrecto(4)
        coEvery { gestor.verificarPin("2222") } returns ResultadoPin.Bloqueado
        val vm = PinViewModel(gestor)
        vm.iniciar(ModoPin.INGRESAR, 5)
        vm.teclear("123")
        assertFalse(vm.uiState.value.puedeContinuar)
        vm.borrar(); vm.borrar(); vm.borrar()
        vm.teclear("1111")
        vm.continuar()
        advanceUntilIdle()
        assertEquals(AppMessage.MSG_32, vm.uiState.value.error)
        assertEquals(4, vm.uiState.value.intentosRestantes)
        assertEquals("", vm.uiState.value.digitos)
        vm.teclear("2222")
        vm.continuar()
        advanceUntilIdle()
        assertEquals(DesenlacePin.BLOQUEADO, vm.uiState.value.desenlace)
    }

    @Test
    fun `crear valida el formato antes de confirmar y repite si no coincide`() = runTest {
        coEvery { gestor.configurarPin("4729", "4728") } returns AppResult.Error(AppMessage.MSG_31)
        coEvery { gestor.configurarPin("4729", "4729") } returns AppResult.Success(Unit)
        val vm = PinViewModel(gestor)
        vm.iniciar(ModoPin.CREAR, null)

        vm.teclear("1234")
        vm.continuar()
        assertEquals(AppMessage.MSG_30, vm.uiState.value.error)
        assertFalse(vm.uiState.value.confirmando)

        vm.teclear("4729"); vm.continuar()
        assertTrue(vm.uiState.value.confirmando)
        assertNull(vm.uiState.value.error)
        vm.teclear("4728"); vm.continuar()
        advanceUntilIdle()
        assertEquals(AppMessage.MSG_31, vm.uiState.value.error)
        assertFalse(vm.uiState.value.confirmando)

        vm.teclear("4729"); vm.continuar()
        vm.teclear("4729"); vm.continuar()
        advanceUntilIdle()
        assertEquals(DesenlacePin.CONFIGURADO, vm.uiState.value.desenlace)
        coVerify(exactly = 1) { gestor.configurarPin("4729", "4729") }
    }

    @Test
    fun `PIN correcto entrega el desenlace`() = runTest {
        coEvery { gestor.verificarPin("4729") } returns ResultadoPin.Correcto
        val vm = PinViewModel(gestor)
        vm.iniciar(ModoPin.INGRESAR, 5)
        vm.teclear("4729"); vm.continuar()
        advanceUntilIdle()
        assertEquals(DesenlacePin.CORRECTO, vm.uiState.value.desenlace)
    }
}
