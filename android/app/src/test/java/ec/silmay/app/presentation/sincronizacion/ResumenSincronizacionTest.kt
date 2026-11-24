package ec.silmay.app.presentation.sincronizacion

import ec.silmay.app.domain.model.EstadoSincronizacion
import ec.silmay.app.ui.componentes.sumarPaso
import org.junit.Assert.assertEquals
import org.junit.Test

/** HU-08 / HU-20: qué comunica la barra de sincronización y el paso de los campos −/+. */
class ResumenSincronizacionTest {

    @Test
    fun `los rechazados tienen prioridad aunque no haya red`() {
        assertEquals(
            TonoSincronizacion.RECHAZADOS,
            tonoSincronizacion(online = false, EstadoSincronizacion(pendientes = 3, rechazados = 1))
        )
    }

    @Test
    fun `sin red se informa aunque no haya pendientes`() {
        assertEquals(TonoSincronizacion.SIN_RED, tonoSincronizacion(false, EstadoSincronizacion()))
        assertEquals(TonoSincronizacion.SIN_RED, tonoSincronizacion(false, EstadoSincronizacion(pendientes = 4)))
    }

    @Test
    fun `con red distingue enviando de al dia`() {
        assertEquals(TonoSincronizacion.ENVIANDO, tonoSincronizacion(true, EstadoSincronizacion(pendientes = 2)))
        assertEquals(TonoSincronizacion.AL_DIA, tonoSincronizacion(true, EstadoSincronizacion()))
    }

    @Test
    fun `el paso suma o resta sin bajar de cero y respeta los decimales`() {
        assertEquals("1250.6", sumarPaso("1250.5", 0.1, 1))
        assertEquals("0.0", sumarPaso("0.05", -0.1, 1))
        assertEquals("0.5", sumarPaso("", 0.5, 1))
        assertEquals("3", sumarPaso("2", 1.0, 0))
        // Sin errores de coma flotante (0.1 + 0.2).
        assertEquals("0.3", sumarPaso("0.1", 0.2, 1))
    }
}
