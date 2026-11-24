package ec.silmay.app.ui.componentes

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import ec.silmay.app.ui.theme.DimensionesSilmay
import ec.silmay.app.ui.theme.PaletaSilmay

/**
 * Tarjeta de módulo del menú (guía §5): blanca, radio de 16 dp, icono de 32 dp sobre
 * círculo ámbar claro, título y estado. [destacada] la resalta con borde ámbar.
 */
@Composable
fun TarjetaModulo(
    titulo: String,
    detalle: String,
    @DrawableRes icono: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    destacada: Boolean = false
) {
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().heightIn(min = 88.dp),
        shape = RoundedCornerShape(DimensionesSilmay.RadioTarjeta),
        colors = CardDefaults.cardColors(containerColor = PaletaSilmay.Blanco),
        border = BorderStroke(
            if (destacada) 2.dp else 1.dp,
            if (destacada) PaletaSilmay.Ambar500 else PaletaSilmay.Piedra300
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                modifier = Modifier.size(56.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(shape = CircleShape, color = PaletaSilmay.Ambar100, modifier = Modifier.size(56.dp)) {}
                Icon(
                    painterResource(icono),
                    contentDescription = null,
                    tint = PaletaSilmay.Basalto900,
                    modifier = Modifier.size(DimensionesSilmay.IconoModulo)
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(titulo, style = MaterialTheme.typography.titleLarge, color = PaletaSilmay.Basalto900)
                Text(detalle, style = MaterialTheme.typography.bodyMedium, color = PaletaSilmay.Pizarra600)
            }
        }
    }
}

/** Tarjeta contenedora de una sección de formulario o resumen. */
@Composable
fun TarjetaSeccion(
    modifier: Modifier = Modifier,
    titulo: String? = null,
    contenido: @Composable () -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(DimensionesSilmay.RadioTarjeta),
        color = PaletaSilmay.Blanco,
        border = BorderStroke(1.dp, PaletaSilmay.Piedra300)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(DimensionesSilmay.EspacioCampos)
        ) {
            if (titulo != null) {
                Text(titulo, style = MaterialTheme.typography.titleLarge, color = PaletaSilmay.Basalto900)
            }
            contenido()
        }
    }
}
