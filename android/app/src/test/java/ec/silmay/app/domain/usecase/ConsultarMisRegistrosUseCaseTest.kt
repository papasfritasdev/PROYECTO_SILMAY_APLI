package ec.silmay.app.domain.usecase

import ec.silmay.app.domain.model.AppMessage
import ec.silmay.app.domain.model.AppResult
import ec.silmay.app.domain.model.ColeccionOperativa
import ec.silmay.app.domain.model.EstadoEnvio
import ec.silmay.app.domain.model.RegistroPropio
import ec.silmay.app.domain.model.RegistroRechazado
import ec.silmay.app.domain.repository.AuthRepository
import ec.silmay.app.domain.repository.MisRegistrosRepository
import ec.silmay.app.domain.repository.SincronizacionRepository
import ec.silmay.app.domain.tiempo.DiaOperativo
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class ConsultarMisRegistrosUseCaseTest {

    private val auth: AuthRepository = mockk()
    private val repo: MisRegistrosRepository = mockk()
    private val sync: SincronizacionRepository = mockk()
    private val pendientes = MutableStateFlow(setOf("a"))
    private val rechazos = MutableStateFlow<List<RegistroRechazado>>(emptyList())
    private val reloj = RelojProgramado()
    private val registro = RegistroPropio(ColeccionOperativa.GASTOS, "a", Fixtures.INICIO, "combustible", montoUSD = 5.0)

    private fun caso() = ConsultarMisRegistrosUseCase(auth, repo, sync, reloj)

    @Test
    fun `consulta los ultimos 7 dias operativos y se recalcula al cambiar la bitacora`() = runTest {
        coEvery { auth.obtenerSesionActual() } returns Fixtures.sesion
        every { sync.observarPendientesIds("op-42") } returns pendientes
        every { sync.observarRechazados("op-42") } returns rechazos
        coEvery { repo.listar("op-42", any(), any()) } returns AppResult.Success(listOf(registro))

        val emisiones = mutableListOf<EstadoEnvio>()
        val trabajo = launch {
            caso()().take(2).toList().forEach { emisiones += (it as AppResult.Success).data.single().estado }
        }
        testScheduler.advanceUntilIdle()
        pendientes.value = emptySet()
        trabajo.join()

        assertEquals(listOf(EstadoEnvio.PENDIENTE, EstadoEnvio.SINCRONIZADO), emisiones)
        val hoy = DiaOperativo.de(Fixtures.INICIO)
        val desde = DiaOperativo.de(hoy.desdeMillis - 6 * 86_400_000L).desdeMillis
        coVerify { repo.listar("op-42", desde, hoy.hastaMillis) }
    }

    @Test
    fun `sin sesion o con error de lectura informa MSG_18`() = runTest {
        coEvery { auth.obtenerSesionActual() } returns null
        assertEquals(AppResult.Error(AppMessage.MSG_18), caso()().first())

        coEvery { auth.obtenerSesionActual() } returns Fixtures.sesion
        every { sync.observarPendientesIds("op-42") } returns pendientes
        every { sync.observarRechazados("op-42") } returns rechazos
        coEvery { repo.listar(any(), any(), any()) } returns AppResult.Error(AppMessage.MSG_18)
        assertEquals(AppMessage.MSG_18, (caso()().first() as AppResult.Error).message)
    }
}
