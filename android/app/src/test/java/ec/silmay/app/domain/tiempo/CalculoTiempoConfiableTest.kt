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
            ultimaMarca = null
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
            ultimaMarca = null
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
            ultimaMarca = UltimaMarca(servidor)
        )
        assertEquals(servidor + 5_000_000L, marca.millis)
        assertEquals(FuenteTiempo.DISPOSITIVO, marca.fuente)
        assertNull(marca.desfaseMs)
        assertFalse(marca.sospechoso)
    }

    @Test
    fun `sin ancla, un reloj que retrocede respecto de la ultima marca es sospechoso`() {
        val atras = CalculoTiempoConfiable.calcular(servidor - 3_600_000L, 1L, 1, null, ultimaMarca = UltimaMarca(servidor))
        assertTrue(atras.sospechoso)
        // Retrocesos menores a 1 minuto (ajuste NTP) no se marcan.
        val ajuste = CalculoTiempoConfiable.calcular(servidor - 30_000L, 1L, 1, null, ultimaMarca = UltimaMarca(servidor))
        assertFalse(ajuste.sospechoso)
    }

    @Test
    fun `un elapsed menor que el del ancla (reinicio no detectado) invalida el ancla`() {
        val marca = CalculoTiempoConfiable.calcular(servidor, 5_000L, 3, ancla, null)
        assertEquals(FuenteTiempo.DISPOSITIVO, marca.fuente)
    }

    @Test
    fun `DEF-03 - sin ancla, un adelanto del reloj en el mismo arranque es sospechoso`() {
        val previa = UltimaMarca(millis = servidor, elapsedRealtimeMs = 100_000L, numeroArranque = 4)
        // Pasaron 10 min de reloj monotónico, pero el teléfono marca 5 h 10 min más.
        val marca = CalculoTiempoConfiable.calcular(
            relojDispositivoMs = servidor + 5 * 3_600_000L + 600_000L,
            elapsedRealtimeMs = 700_000L,
            numeroArranque = 4,
            ancla = null,
            ultimaMarca = previa
        )
        assertEquals(FuenteTiempo.DISPOSITIVO, marca.fuente)
        assertTrue(marca.sospechoso)
        assertTrue(marca.adelantado)
    }

    @Test
    fun `DEF-03 - sin ancla, un reloj que avanza al ritmo del monotonico no es sospechoso`() {
        val previa = UltimaMarca(millis = servidor, elapsedRealtimeMs = 100_000L, numeroArranque = 4)
        // 3 h sin red y sin tocar el reloj (2 min de deriva, dentro de la tolerancia).
        val marca = CalculoTiempoConfiable.calcular(
            relojDispositivoMs = servidor + 3 * 3_600_000L + 120_000L,
            elapsedRealtimeMs = 100_000L + 3 * 3_600_000L,
            numeroArranque = 4,
            ancla = null,
            ultimaMarca = previa
        )
        assertFalse(marca.sospechoso)
        assertFalse(marca.adelantado)
    }

    @Test
    fun `DEF-03 - tras un reinicio o con una marca antigua sin monotonico no se puede comparar el avance`() {
        val otroArranque = UltimaMarca(millis = servidor, elapsedRealtimeMs = 100_000L, numeroArranque = 3)
        val adelantado = servidor + 5 * 3_600_000L
        assertFalse(CalculoTiempoConfiable.calcular(adelantado, 200_000L, 4, null, otroArranque).sospechoso)
        val sinElapsed = UltimaMarca(millis = servidor)
        assertFalse(CalculoTiempoConfiable.calcular(adelantado, 200_000L, 4, null, sinElapsed).sospechoso)
    }

    @Test
    fun `DEF-03 - un retroceso no cuenta como adelanto`() {
        val previa = UltimaMarca(millis = servidor, elapsedRealtimeMs = 100_000L, numeroArranque = 4)
        val marca = CalculoTiempoConfiable.calcular(servidor - 3_600_000L, 200_000L, 4, null, previa)
        assertTrue(marca.sospechoso)
        assertFalse(marca.adelantado)
    }

    @Test
    fun `DEF-03 - pierde la referencia si la jornada se abrio con el servidor y la marca es del dispositivo`() {
        val conServidor = MarcaTiempo(servidor, 1L, FuenteTiempo.SERVIDOR, 0L, false)
        val conDispositivo = MarcaTiempo(servidor, 1L, FuenteTiempo.DISPOSITIVO, null, false)
        assertTrue(CalculoTiempoConfiable.perdioReferencia(conServidor, conDispositivo))
        assertFalse(CalculoTiempoConfiable.perdioReferencia(conServidor, conServidor))
        assertFalse(CalculoTiempoConfiable.perdioReferencia(conDispositivo, conDispositivo))
        assertFalse(CalculoTiempoConfiable.perdioReferencia(null, conDispositivo))
    }
}
