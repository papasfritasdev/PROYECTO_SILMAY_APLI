package ec.silmay.app.ui.theme

import androidx.compose.ui.graphics.Color
import kotlin.math.pow

/** Razón de contraste WCAG 2.x entre dos colores opacos (de 1:1 a 21:1). */
fun razonContraste(a: Color, b: Color): Double {
    val la = luminanciaRelativa(a)
    val lb = luminanciaRelativa(b)
    return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
}

private fun luminanciaRelativa(color: Color): Double {
    fun canal(c: Float): Double {
        val v = c.toDouble()
        return if (v <= 0.03928) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
    }
    return 0.2126 * canal(color.red) + 0.7152 * canal(color.green) + 0.0722 * canal(color.blue)
}
