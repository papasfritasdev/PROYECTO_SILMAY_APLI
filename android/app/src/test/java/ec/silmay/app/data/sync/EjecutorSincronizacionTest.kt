package ec.silmay.app.data.sync

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/** HT-13: lógica del worker de sincronización en segundo plano. */
class EjecutorSincronizacionTest {

    private val conciliador: ConciliadorSincronizacion = mockk()

    private fun ejecutor(tiempoMaximoMs: Long = 1_000L) =
        EjecutorSincronizacion(conciliador, tiempoMaximoRondaMs = tiempoMaximoMs, maximoRondas = 3)

    @Test
    fun `sin pendientes (o sin sesion) termina sin conciliar`() = runTest {
        every { conciliador.hayPendientesDelUsuarioActivo() } returns false

        assertEquals(ResultadoSincronizacion.COMPLETADA, ejecutor().ejecutar())
        coVerify(exactly = 0) { conciliador.conciliar() }
    }

    @Test
    fun `concilia y termina cuando ya no quedan pendientes`() = runTest {
        every { conciliador.hayPendientesDelUsuarioActivo() } returnsMany listOf(true, false)
        coEvery { conciliador.conciliar() } returns false

        assertEquals(ResultadoSincronizacion.COMPLETADA, ejecutor().ejecutar())
        coVerify(exactly = 1) { conciliador.conciliar() }
    }

    @Test
    fun `pendientes agregados durante la conciliacion se procesan en otra ronda`() = runTest {
        every { conciliador.hayPendientesDelUsuarioActivo() } returnsMany listOf(true, true, false)
        coEvery { conciliador.conciliar() } returns false

        assertEquals(ResultadoSincronizacion.COMPLETADA, ejecutor().ejecutar())
        coVerify(exactly = 2) { conciliador.conciliar() }
    }

    @Test
    fun `si quedan indeterminados pide reintento con backoff`() = runTest {
        every { conciliador.hayPendientesDelUsuarioActivo() } returns true
        coEvery { conciliador.conciliar() } returns true

        assertEquals(ResultadoSincronizacion.REINTENTAR, ejecutor().ejecutar())
        coVerify(exactly = 1) { conciliador.conciliar() }
    }

    @Test
    fun `si la cola no se vacia dentro del limite pide reintento`() = runTest {
        every { conciliador.hayPendientesDelUsuarioActivo() } returns true
        coEvery { conciliador.conciliar() } coAnswers { awaitCancellation() }

        assertEquals(ResultadoSincronizacion.REINTENTAR, ejecutor(tiempoMaximoMs = 500L).ejecutar())
    }

    @Test
    fun `un error inesperado pide reintento`() = runTest {
        every { conciliador.hayPendientesDelUsuarioActivo() } returns true
        coEvery { conciliador.conciliar() } throws IllegalStateException("cliente terminado")

        assertEquals(ResultadoSincronizacion.REINTENTAR, ejecutor().ejecutar())
    }

    @Test
    fun `si siguen llegando pendientes tras el maximo de rondas pide reintento`() = runTest {
        every { conciliador.hayPendientesDelUsuarioActivo() } returns true
        coEvery { conciliador.conciliar() } returns false

        assertEquals(ResultadoSincronizacion.REINTENTAR, ejecutor().ejecutar())
        coVerify(exactly = 3) { conciliador.conciliar() }
    }
}
