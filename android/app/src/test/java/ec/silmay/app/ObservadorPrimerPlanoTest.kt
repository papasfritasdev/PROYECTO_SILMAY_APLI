package ec.silmay.app

import android.app.Activity
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Test

/** OBS-08: la app avisa una sola vez al entrar y al salir del primer plano. */
class ObservadorPrimerPlanoTest {

    private val avisos = mutableListOf<Boolean>()
    private val observador = ObservadorPrimerPlano { avisos += it }
    private val principal: Activity = mockk()
    private val recreada: Activity = mockk()

    @Test
    fun `avisa al entrar y al salir, y un giro de pantalla no repite el aviso`() {
        observador.onActivityStarted(principal)
        // Giro: la actividad nueva inicia antes de que la anterior se detenga.
        observador.onActivityStarted(recreada)
        observador.onActivityStopped(principal)
        assertEquals(listOf(true), avisos)

        observador.onActivityStopped(recreada)
        assertEquals(listOf(true, false), avisos)

        observador.onActivityStarted(recreada)
        assertEquals(listOf(true, false, true), avisos)
    }

    @Test
    fun `un stop sin start previo no deja el contador en negativo`() {
        observador.onActivityStopped(principal)
        observador.onActivityStarted(principal)
        assertEquals(listOf(true), avisos)
    }
}
