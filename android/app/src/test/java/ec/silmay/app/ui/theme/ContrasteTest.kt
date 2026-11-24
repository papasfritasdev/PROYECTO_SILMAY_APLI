package ec.silmay.app.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * HU-20 / guía de estilo §2: los pares texto–fondo que usa la interfaz cumplen WCAG AA
 * (≥ 4,5:1) y los bordes de controles ≥ 3:1, para lectura a pleno sol.
 */
class ContrasteTest {

    private fun aa(texto: Color, fondo: Color, nombre: String) {
        val r = razonContraste(texto, fondo)
        assertTrue("$nombre: ${"%.2f".format(r)}:1 < 4,5:1", r >= 4.5)
    }

    @Test
    fun `la formula reproduce los extremos y valores de referencia WCAG`() {
        assertEquals(21.0, razonContraste(Color.Black, Color.White), 0.01)
        assertEquals(1.0, razonContraste(PaletaSilmay.Arena50, PaletaSilmay.Arena50), 0.001)
        // Valor calculado en la guía de estilo para basalto sobre blanco.
        assertEquals(17.99, razonContraste(PaletaSilmay.Basalto900, PaletaSilmay.Blanco), 0.05)
    }

    @Test
    fun `textos principales y secundarios sobre las superficies`() {
        aa(PaletaSilmay.Basalto900, PaletaSilmay.Blanco, "texto en tarjetas")
        aa(PaletaSilmay.Basalto900, PaletaSilmay.Arena50, "texto en fondo")
        aa(PaletaSilmay.Basalto900, PaletaSilmay.Arena100, "texto en superficie variante")
        aa(PaletaSilmay.Pizarra600, PaletaSilmay.Blanco, "secundario en tarjetas")
        aa(PaletaSilmay.Pizarra600, PaletaSilmay.Arena50, "secundario en fondo / campo calculado")
        aa(PaletaSilmay.Pizarra600, PaletaSilmay.Arena100, "botón deshabilitado y barra sin señal")
    }

    @Test
    fun `barra superior, login y acento ambar`() {
        aa(PaletaSilmay.Blanco, PaletaSilmay.Basalto900, "título en barra superior")
        aa(PaletaSilmay.Piedra300, PaletaSilmay.Basalto900, "subtítulo del login")
        aa(PaletaSilmay.Basalto900, PaletaSilmay.Ambar500, "texto del botón primario")
        aa(PaletaSilmay.Basalto900, PaletaSilmay.Ambar100, "icono sobre círculo de módulo")
        aa(PaletaSilmay.Blanco, PaletaSilmay.Peligro700, "botón de peligro")
    }

    @Test
    fun `estados semanticos sobre su fondo`() {
        listOf(
            "éxito" to EstadosSilmay.Exito,
            "atención" to EstadosSilmay.Atencion,
            "peligro" to EstadosSilmay.Peligro,
            "información" to EstadosSilmay.Info,
            "neutro" to EstadosSilmay.Neutro
        ).forEach { (nombre, c) -> aa(c.contenido, c.fondo, nombre) }
    }

    @Test
    fun `bordes de campos superan 3 a 1 y el ambar no sirve como texto sobre blanco`() {
        assertTrue(razonContraste(PaletaSilmay.Pizarra600, PaletaSilmay.Blanco) >= 3.0)
        assertTrue(razonContraste(PaletaSilmay.Peligro700, PaletaSilmay.Blanco) >= 3.0)
        // Regla de la guía: el ámbar nunca se usa como texto sobre fondo claro.
        assertTrue(razonContraste(PaletaSilmay.Ambar500, PaletaSilmay.Blanco) < 3.0)
    }

    @Test
    fun `el esquema Material usa los pares verificados`() {
        assertEquals(PaletaSilmay.Ambar500, EsquemaExterior.primary)
        assertEquals(PaletaSilmay.Basalto900, EsquemaExterior.onPrimary)
        assertEquals(PaletaSilmay.Arena50, EsquemaExterior.background)
        assertEquals(PaletaSilmay.Basalto900, EsquemaExterior.onSurface)
        aa(EsquemaExterior.onErrorContainer, EsquemaExterior.errorContainer, "error container")
        aa(EsquemaExterior.onSurfaceVariant, EsquemaExterior.surfaceVariant, "surface variant")
        aa(EsquemaExterior.onTertiaryContainer, EsquemaExterior.tertiaryContainer, "tertiary container")
    }
}
