package ec.silmay.app.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Paleta "Roca, acero y señalización" (docs/propuestas/guia-estilo-silmay.md §2, aprobada
 * el 23/11/2026). El ámbar es el único acento y nunca se usa como color de texto sobre
 * fondos claros (1,8:1). Los contrastes de los pares de uso se verifican en ContrasteTest.
 */
object PaletaSilmay {
    val Basalto900 = Color(0xFF14171A)
    val Grafito800 = Color(0xFF1C2126)
    val Acero700 = Color(0xFF24303C)
    val Pizarra600 = Color(0xFF4A525C)
    val Piedra300 = Color(0xFFC9C4BA)
    val Arena100 = Color(0xFFECE9E3)
    val Arena50 = Color(0xFFF4F2EE)
    val Blanco = Color(0xFFFFFFFF)

    val Ambar500 = Color(0xFFF2B705)
    val Ambar100 = Color(0xFFFFF1C2)
    val AzulAcero600 = Color(0xFF1F4E79)

    val Exito700 = Color(0xFF1B6B3A)
    val ExitoFondo = Color(0xFFE3F1E7)
    val Atencion800 = Color(0xFF7A4B00)
    val AtencionFondo = Color(0xFFFFF4D6)
    val Peligro700 = Color(0xFFA8321E)
    val PeligroFondo = Color(0xFFFBE4DF)
    val InfoFondo = Color(0xFFE3ECF5)
}

/** Colores semánticos de estado: siempre acompañados de icono y texto (guía §2.2). */
data class ColoresEstado(val contenido: Color, val fondo: Color)

object EstadosSilmay {
    val Exito = ColoresEstado(PaletaSilmay.Exito700, PaletaSilmay.ExitoFondo)
    val Atencion = ColoresEstado(PaletaSilmay.Atencion800, PaletaSilmay.AtencionFondo)
    val Peligro = ColoresEstado(PaletaSilmay.Peligro700, PaletaSilmay.PeligroFondo)
    val Info = ColoresEstado(PaletaSilmay.AzulAcero600, PaletaSilmay.InfoFondo)
    val Neutro = ColoresEstado(PaletaSilmay.Pizarra600, PaletaSilmay.Arena100)
}
