package ec.silmay.app.domain.usecase

import ec.silmay.app.domain.model.AppMessage
import ec.silmay.app.domain.model.AppResult
import ec.silmay.app.domain.repository.JornadaRepository
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** HU-18 CA1: el horómetro de referencia es el máximo conocido (no retrocede). */
class ObtenerHorometroReferenciaUseCaseTest {

    private val repo: JornadaRepository = mockk()
    private val useCase = ObtenerHorometroReferenciaUseCase(repo)

    private fun dado(servidor: AppResult<Double?>, local: AppResult<Double?>) {
        coEvery { repo.obtenerUltimoHorometroMaquina("EX-01") } returns servidor
        coEvery { repo.obtenerUltimoHorometroFinalLocal("op", "EX-01") } returns local
    }

    @Test
    fun `toma el mayor entre servidor y cierre local`() = runTest {
        dado(AppResult.Success(1010.0), AppResult.Success(1007.5))
        assertEquals(1010.0, useCase("op", "EX-01")!!, 0.0)
        dado(AppResult.Success(1000.0), AppResult.Success(1007.5))
        assertEquals(1007.5, useCase("op", "EX-01")!!, 0.0)
    }

    @Test
    fun `tolera que una fuente falle o no tenga datos`() = runTest {
        dado(AppResult.Error(AppMessage.MSG_18), AppResult.Success(1007.5))
        assertEquals(1007.5, useCase("op", "EX-01")!!, 0.0)
        dado(AppResult.Success(null), AppResult.Success(null))
        assertNull(useCase("op", "EX-01"))
    }
}
