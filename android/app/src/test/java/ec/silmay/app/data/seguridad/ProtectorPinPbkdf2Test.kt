package ec.silmay.app.data.seguridad

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.util.HexFormat

/** D-6: PBKDF2-HMAC-SHA256 con sal; vector de referencia de RFC 7914 §11. */
class ProtectorPinPbkdf2Test {

    @Test
    fun `coincide con el vector de prueba de PBKDF2-HMAC-SHA256`() {
        val salida = ProtectorPinPbkdf2(iteraciones = 1).derivar("passwd", "salt".toByteArray())
        // RFC 7914 da 64 bytes; aquí se derivan 32 (256 bits), que son su prefijo.
        val esperado = HexFormat.of().parseHex("55ac046e56e3089fec1691c22544b605f94185216dde0465e68b9d57c20dacbc")
        assertArrayEquals(esperado, salida)
    }

    @Test
    fun `cada sal es aleatoria de 16 bytes y cambia la derivacion`() {
        val p = ProtectorPinPbkdf2(iteraciones = 10)
        val a = p.nuevaSal()
        val b = p.nuevaSal()
        assertEquals(16, a.size)
        assertFalse(a.contentEquals(b))
        assertFalse(p.derivar("4729", a).contentEquals(p.derivar("4729", b)))
        assertEquals(32, p.derivar("4729", a).size)
    }
}
