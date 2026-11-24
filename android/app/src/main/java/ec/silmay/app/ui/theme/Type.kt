package ec.silmay.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import ec.silmay.app.R

/**
 * Tipografía (guía §3): Barlow Semi Condensed para títulos y cifras grandes, Inter para
 * texto e interfaz. Ambas van empaquetadas en res/font (funcionan sin red); licencias OFL
 * en assets/licencias.
 */
val BarlowSemiCondensed = FontFamily(
    Font(R.font.barlow_semicondensed_medium, FontWeight.Medium),
    Font(R.font.barlow_semicondensed_semibold, FontWeight.SemiBold),
    Font(R.font.barlow_semicondensed_bold, FontWeight.Bold)
)

@OptIn(ExperimentalTextApi::class)
private fun interConPeso(peso: Int) = Font(
    R.font.inter_variable,
    FontWeight(peso),
    variationSettings = FontVariation.Settings(FontVariation.weight(peso))
)

val Inter = FontFamily(interConPeso(400), interConPeso(500), interConPeso(600), interConPeso(700))

/** Cifras tabulares: columnas alineadas en horómetros, horas y montos. */
private const val CIFRAS_TABULARES = "tnum"

private fun estiloBarlow(tamano: Int, alto: Int, peso: FontWeight = FontWeight.SemiBold) = TextStyle(
    fontFamily = BarlowSemiCondensed,
    fontWeight = peso,
    fontSize = tamano.sp,
    lineHeight = alto.sp
)

private fun estiloInter(tamano: Int, alto: Int, peso: FontWeight = FontWeight.Normal) = TextStyle(
    fontFamily = Inter,
    fontWeight = peso,
    fontSize = tamano.sp,
    lineHeight = alto.sp,
    letterSpacing = 0.sp
)

/** Escala móvil (guía §3): nunca menos de 14 sp en información operativa. */
val Typography = Typography(
    displaySmall = estiloBarlow(36, 44),
    headlineMedium = estiloBarlow(28, 36),
    headlineSmall = estiloBarlow(24, 32),
    titleLarge = estiloBarlow(22, 28),
    titleMedium = estiloInter(18, 26, FontWeight.SemiBold),
    titleSmall = estiloInter(16, 24, FontWeight.SemiBold),
    bodyLarge = estiloInter(18, 26),
    bodyMedium = estiloInter(16, 24),
    bodySmall = estiloInter(14, 20),
    labelLarge = estiloInter(16, 24, FontWeight.SemiBold),
    labelMedium = estiloInter(14, 20, FontWeight.Medium),
    labelSmall = estiloInter(12, 16, FontWeight.Medium)
)

/** Estilos fuera de la escala Material. */
object EstilosSilmay {
    /** Valor numérico protagonista (horómetro, horas, USD). */
    val Cifra = TextStyle(
        fontFamily = Inter,
        fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        fontFeatureSettings = CIFRAS_TABULARES
    )
    val CifraMediana = Cifra.copy(fontSize = 20.sp, lineHeight = 26.sp)
    val Logotipo = TextStyle(
        fontFamily = BarlowSemiCondensed,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        letterSpacing = 1.5.sp
    )
}
