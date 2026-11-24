package ec.silmay.app.presentation.comun

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

/** RNF-24: formatos de presentación (zona America/Guayaquil, coma decimal, HH:mm). */
class FormatosTest {

    private val nbsp = ' '

    @Test
    fun `la hora se muestra en America Guayaquil (UTC-5) en formato 24 h`() {
        val millis = ZonedDateTime.of(2026, 12, 11, 19, 5, 0, 0, ZoneId.of("UTC")).toInstant().toEpochMilli()
        assertEquals("14:05", Formatos.hora(millis))
        assertEquals("11/12/2026", Formatos.fecha(millis))
    }

    @Test
    fun `cifras con un decimal y montos en USD con dos`() {
        assertEquals("1${nbsp}234,5", Formatos.unDecimal(1234.46))
        assertEquals("0,1", Formatos.unDecimal(0.05))
        assertEquals("USD 1${nbsp}250,00", Formatos.usd(1250.0))
        assertEquals("USD 12,35", Formatos.usd(12.345))
    }

    @Test
    fun `la entrada decimal acepta coma o punto y guarda punto`() {
        assertEquals("12.5", Formatos.normalizarEntradaDecimal("12,5", 1))
        assertEquals("12.", Formatos.normalizarEntradaDecimal("12.", 2))
        assertEquals("", Formatos.normalizarEntradaDecimal("", 1))
        assertEquals("7", Formatos.normalizarEntradaDecimal("7", 0))
    }

    @Test
    fun `la entrada decimal rechaza letras, signos, dos separadores y decimales de mas`() {
        assertNull(Formatos.normalizarEntradaDecimal("-3", 1))
        assertNull(Formatos.normalizarEntradaDecimal("1a", 1))
        assertNull(Formatos.normalizarEntradaDecimal("1.2.3", 2))
        assertNull(Formatos.normalizarEntradaDecimal("1.25", 1))
        assertNull(Formatos.normalizarEntradaDecimal("1.5", 0))
    }
}
