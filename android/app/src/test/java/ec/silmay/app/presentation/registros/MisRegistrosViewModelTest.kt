package ec.silmay.app.presentation.registros

import ec.silmay.app.domain.model.AppResult
import ec.silmay.app.domain.model.ColeccionOperativa
import ec.silmay.app.domain.model.EntradaRegistro
import ec.silmay.app.domain.model.EstadoEnvio
import ec.silmay.app.domain.model.RegistroPropio
import ec.silmay.app.domain.model.RegistroRechazado
import ec.silmay.app.domain.repository.SincronizacionRepository
import ec.silmay.app.domain.usecase.ConsultarMisRegistrosUseCase
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MisRegistrosViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val consultar: ConsultarMisRegistrosUseCase = mockk()
    private val sync: SincronizacionRepository = mockk(relaxed = true)
    private val rechazo = RegistroRechazado("u", "gastos", "x", 1, false, 50)
    private val entradas = listOf(
        EntradaRegistro.Guardado(RegistroPropio(ColeccionOperativa.GASTOS, "a", 40, "combustible"), EstadoEnvio.PENDIENTE),
        EntradaRegistro.RechazoSinDatos(rechazo),
        EntradaRegistro.Guardado(RegistroPropio(ColeccionOperativa.DESPACHOS, "b", 30, "Arena"), EstadoEnvio.SINCRONIZADO)
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        every { consultar() } returns flowOf(AppResult.Success(entradas))
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `carga, cuenta por estado y filtra`() = runTest {
        val vm = MisRegistrosViewModel(consultar, sync)
        advanceUntilIdle()
        assertFalse(vm.uiState.value.cargando)
        assertEquals(1, vm.uiState.value.conteo[EstadoEnvio.RECHAZADO])
        vm.filtrar(EstadoEnvio.RECHAZADO)
        assertEquals(listOf<EntradaRegistro>(EntradaRegistro.RechazoSinDatos(rechazo)), vm.uiState.value.visibles)
        vm.filtrar(null)
        assertEquals(3, vm.uiState.value.visibles.size)
    }

    @Test
    fun `descartar un rechazo pide confirmacion y lo quita de la bitacora`() = runTest {
        val vm = MisRegistrosViewModel(consultar, sync)
        advanceUntilIdle()
        vm.pedirDescartar(rechazo)
        assertEquals(rechazo, vm.uiState.value.rechazoADescartar)
        vm.cancelarDescartar()
        assertNull(vm.uiState.value.rechazoADescartar)
        verify(exactly = 0) { sync.descartarRechazado(any()) }
        vm.pedirDescartar(rechazo)
        vm.confirmarDescartar()
        verify(exactly = 1) { sync.descartarRechazado(rechazo) }
        assertNull(vm.uiState.value.rechazoADescartar)
        vm.sincronizar()
        verify { sync.solicitarSincronizacion() }
    }
}
