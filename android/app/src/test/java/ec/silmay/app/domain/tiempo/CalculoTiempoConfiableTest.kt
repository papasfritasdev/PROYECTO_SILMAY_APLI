package ec.silmay.app.domain.tiempo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** HU-18 CA3: hora confiable a partir del ancla del servidor y del reloj monotónico. */
class CalculoTiempoConfiableTest {

    private val servidor = 1_765_000_000_000L
    private val ancla = AnclaTiempo(servidorMillis = servidor, elapsedRealtimeMs = 10_000L, numeroArranque = 3)

    @Test
    fun `con ancla del mismo arranque usa la hora del servidor proyectada`() {
        val marca = CalculoTiempoConfiable.calcular(
            relojDispositivoMs = servidor + 60_000L + 2_000L, // teléfono 2 s adelantado
            elapsedRealtimeMs = 70_000L, // 60 s después del ancla
            numeroArranque = 3,
            ancla = ancla,
            ultimaMarcaMs = null
        )
        assertEquals(servidor + 60_000L, marca.millis)
        assertEquals(FuenteTiempo.SERVIDOR, marca.fuente)
        assertEquals(2_000L, marca.desfaseMs)
        assertFalse(marca.sospechoso)
    }

    @Test
    fun `reloj del telefono atrasado una hora - se guarda la hora real y se marca sospechoso`() {
        val marca = CalculoTiempoConfiable.calcular(
            relojDispositivoMs = servidor + 60_000L - 3_600_000L,
            elapsedRealtimeMs = 70_000L,
            numeroArranque = 3,
            ancla = ancla,
            ultimaMarcaMs = null
        )
        assertEquals(servidor + 60_000L, marca.millis)
        assertEquals(-3_600_000L, marca.desfaseMs)
        assertTrue(marca.sospechoso)
    }

    @Test
    fun `tras reiniciar el equipo el ancla deja de valer y se usa el reloj del dispositivo`() {
        val marca = CalculoTiempoConfiable.calcular(
            relojDispositivoMs = servidor + 5_000_000L,
            elapsedRealtimeMs = 70_000L,
            numeroArranque = 4,
            ancla = ancla,
            ultimaMarcaMs = servidor
        )
        assertEquals(servidor + 5_000_000L, marca.millis)
        assertEquals(FuenteTiempo.DISPOSITIVO, marca.fuente)
        assertNull(marca.desfaseMs)
        assertFalse(marca.sospechoso)
    }

    @Test
    fun `sin ancla, un reloj que retrocede respecto de la ultima marca es sospechoso`() {
        val atras = CalculoTiempoConfiable.calcular(servidor - 3_600_000L, 1L, 1, null, ultimaMarcaMs = servidor)
        assertTrue(atras.sospechoso)
        // Retrocesos menores a 1 minuto (ajuste NTP) no se marcan.
        val ajuste = CalculoTiempoConfiable.calcular(servidor - 30_000L, 1L, 1, null, ultimaMarcaMs = servidor)
        assertFalse(ajuste.sospechoso)
    }

    @Test
    fun `un elapsed menor que el del ancla (reinicio no detectado) invalida el ancla`() {
        val marca = CalculoTiempoConfiable.calcular(servidor, 5_000L, 3, ancla, null)
        assertEquals(FuenteTiempo.DISPOSITIVO, marca.fuente)
    }
}
