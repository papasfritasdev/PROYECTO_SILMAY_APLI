package ec.silmay.app.ui.componentes

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ec.silmay.app.R
import ec.silmay.app.ui.theme.EstilosSilmay
import ec.silmay.app.ui.theme.PaletaSilmay

/**
 * Logotipo provisional tipográfico (guía §8): "SILMAY" en Barlow Semi Condensed Bold con
 * un talud estilizado en ámbar. Se sustituirá si SILMAY aporta un logotipo oficial.
 */
@Composable
fun LogoSilmay(
    modifier: Modifier = Modifier,
    colorTexto: Color = PaletaSilmay.Basalto900,
    tamanoMarca: Dp = 28.dp
) {
    val descripcion = stringResource(R.string.logo_descripcion)
    Row(
        modifier = modifier.clearAndSetSemantics { contentDescription = descripcion },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        MarcaTalud(Modifier.size(tamanoMarca))
        Text(text = "SILMAY", style = EstilosSilmay.Logotipo, color = colorTexto)
    }
}

/** Talud de extracción: perfil escalonado de un frente de cantera. */
@Composable
fun MarcaTalud(modifier: Modifier = Modifier, color: Color = PaletaSilmay.Ambar500) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val perfil = Path().apply {
            moveTo(0f, h)
            lineTo(w * 0.22f, h * 0.58f)
            lineTo(w * 0.38f, h * 0.58f)
            lineTo(w * 0.58f, h * 0.18f)
            lineTo(w * 0.72f, h * 0.18f)
            lineTo(w, h)
            close()
        }
        drawPath(perfil, color)
        // Banco inferior: línea base del frente.
        drawLine(color, Offset(0f, h), Offset(w, h), strokeWidth = h * 0.08f)
    }
}
