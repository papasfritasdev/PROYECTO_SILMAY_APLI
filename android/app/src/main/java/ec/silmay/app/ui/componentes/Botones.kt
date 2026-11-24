package ec.silmay.app.ui.componentes

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ec.silmay.app.ui.theme.DimensionesSilmay
import ec.silmay.app.ui.theme.PaletaSilmay

private val FormaControl = RoundedCornerShape(DimensionesSilmay.RadioControl)
private val RellenoBoton = PaddingValues(horizontal = 20.dp, vertical = 12.dp)

/**
 * Acción primaria (guía §5): relleno ámbar con texto basalto (9,9:1), 56 dp de alto y
 * ancho completo. Una sola por pantalla.
 */
@Composable
fun BotonPrimario(
    texto: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icono: Int? = null,
    habilitado: Boolean = true,
    cargando: Boolean = false
) {
    Button(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().heightIn(min = DimensionesSilmay.ObjetivoPrimario),
        enabled = habilitado && !cargando,
        shape = FormaControl,
        contentPadding = RellenoBoton,
        colors = ButtonDefaults.buttonColors(
            containerColor = PaletaSilmay.Ambar500,
            contentColor = PaletaSilmay.Basalto900,
            disabledContainerColor = PaletaSilmay.Arena100,
            disabledContentColor = PaletaSilmay.Pizarra600
        )
    ) {
        ContenidoBoton(texto, icono, cargando, PaletaSilmay.Basalto900)
    }
}

/** Acción secundaria: contorno basalto de 1,5 dp, misma altura que la primaria. */
@Composable
fun BotonSecundario(
    texto: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icono: Int? = null,
    habilitado: Boolean = true
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().heightIn(min = DimensionesSilmay.ObjetivoPrimario),
        enabled = habilitado,
        shape = FormaControl,
        contentPadding = RellenoBoton,
        border = BorderStroke(
            DimensionesSilmay.BordeCampo,
            if (habilitado) PaletaSilmay.Basalto900 else PaletaSilmay.Piedra300
        ),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = PaletaSilmay.Basalto900,
            disabledContentColor = PaletaSilmay.Pizarra600
        )
    ) {
        ContenidoBoton(texto, icono, cargando = false, colorIndicador = PaletaSilmay.Basalto900)
    }
}

/** Confirmación de una acción irreversible o destructiva (rojo peligro, texto blanco 6,7:1). */
@Composable
fun BotonPeligro(
    texto: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icono: Int? = null,
    cargando: Boolean = false
) {
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = DimensionesSilmay.ObjetivoMinimo),
        enabled = !cargando,
        shape = FormaControl,
        contentPadding = RellenoBoton,
        colors = ButtonDefaults.buttonColors(
            containerColor = PaletaSilmay.Peligro700,
            contentColor = PaletaSilmay.Blanco
        )
    ) {
        ContenidoBoton(texto, icono, cargando, PaletaSilmay.Blanco)
    }
}

/** Acción terciaria de texto (diálogos), con objetivo táctil de 48 dp. */
@Composable
fun BotonTexto(
    texto: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = PaletaSilmay.Basalto900
) {
    TextButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = DimensionesSilmay.ObjetivoMinimo),
        shape = FormaControl,
        colors = ButtonDefaults.textButtonColors(contentColor = color)
    ) {
        Text(texto, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun RowScope.ContenidoBoton(
    texto: String,
    @DrawableRes icono: Int?,
    cargando: Boolean,
    colorIndicador: Color
) {
    if (cargando) {
        CircularProgressIndicator(
            modifier = Modifier.size(22.dp),
            color = colorIndicador,
            strokeWidth = 2.5.dp
        )
        Spacer(Modifier.width(12.dp))
    } else if (icono != null) {
        Icon(
            painter = painterResource(icono),
            contentDescription = null,
            modifier = Modifier.size(DimensionesSilmay.Icono)
        )
        Spacer(Modifier.width(10.dp))
    }
    Text(text = texto, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
}
