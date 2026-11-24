package ec.silmay.app.ui.componentes

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ec.silmay.app.ui.theme.DimensionesSilmay
import ec.silmay.app.ui.theme.PaletaSilmay

/**
 * Selección única entre pocas opciones (unidad, método de cobro, severidad) con botones de
 * 56 dp. Sin preselección: si [seleccionado] es `null` ninguna aparece marcada (HU-18).
 */
@Composable
fun <T> SelectorOpciones(
    etiqueta: String,
    opciones: List<T>,
    seleccionado: T?,
    textoDe: @Composable (T) -> String,
    onSeleccion: (T) -> Unit,
    modifier: Modifier = Modifier,
    error: String? = null
) {
    // Distribución según el texto real: todas en una fila si caben; si no, en 2 columnas; y
    // si tampoco, apiladas a ancho completo. Nunca se parte una palabra como "Modera-da".
    val textos = opciones.map { textoDe(it) }
    val estilo = MaterialTheme.typography.labelLarge
    val medidor = rememberTextMeasurer()
    val densidad = LocalDensity.current
    Column(modifier.fillMaxWidth()) {
        EtiquetaCampo(etiqueta)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val separacion = DimensionesSilmay.SeparacionMinima
            val anchoNecesario = with(densidad) {
                textos.maxOfOrNull { medidor.measure(it, estilo).size.width }?.toDp() ?: 0.dp
            }
            fun caben(columnas: Int) =
                anchoNecesario <= (maxWidth - separacion * (columnas - 1)) / columnas - RELLENO_OPCION * 2
            val columnas = when {
                caben(opciones.size) -> opciones.size
                opciones.size > 2 && caben(2) -> 2
                else -> 1
            }
            Column(
                modifier = Modifier.fillMaxWidth().selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(separacion)
            ) {
                opciones.indices.chunked(columnas).forEach { fila ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(separacion)) {
                        fila.forEach { i ->
                            OpcionSelector(textos[i], opciones[i] == seleccionado, error != null, Modifier.weight(1f)) {
                                onSeleccion(opciones[i])
                            }
                        }
                        // La última fila incompleta conserva el ancho de columna.
                        repeat(columnas - fila.size) { Box(Modifier.weight(1f)) }
                    }
                }
            }
        }
        if (error != null) {
            Box(Modifier.padding(top = 4.dp, start = 4.dp)) { TextoApoyo(null, error) }
        }
    }
}

private val RELLENO_OPCION = 8.dp

@Composable
private fun OpcionSelector(texto: String, marcado: Boolean, conError: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        modifier = modifier
            .heightIn(min = DimensionesSilmay.ObjetivoPrimario)
            .selectable(selected = marcado, role = Role.RadioButton, onClick = onClick),
        shape = RoundedCornerShape(DimensionesSilmay.RadioControl),
        color = if (marcado) PaletaSilmay.Ambar100 else PaletaSilmay.Blanco,
        border = BorderStroke(
            if (marcado) 2.dp else DimensionesSilmay.BordeCampo,
            when {
                marcado -> PaletaSilmay.Basalto900
                conError -> PaletaSilmay.Peligro700
                else -> PaletaSilmay.Pizarra600
            }
        )
    ) {
        Box(Modifier.padding(horizontal = RELLENO_OPCION, vertical = 14.dp), contentAlignment = Alignment.Center) {
            Text(
                text = texto,
                style = MaterialTheme.typography.labelLarge,
                color = PaletaSilmay.Basalto900,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/** Fila con interruptor: toda la fila (≥ 56 dp) cambia el valor, apta para guantes. */
@Composable
fun FilaInterruptor(
    texto: String,
    marcado: Boolean,
    onCambio: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = DimensionesSilmay.ObjetivoPrimario)
            .toggleable(value = marcado, role = Role.Switch, onValueChange = onCambio),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            texto,
            style = MaterialTheme.typography.bodyLarge,
            color = PaletaSilmay.Basalto900,
            modifier = Modifier.weight(1f).padding(end = 12.dp)
        )
        Switch(
            checked = marcado,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = PaletaSilmay.Basalto900,
                checkedTrackColor = PaletaSilmay.Ambar500,
                uncheckedThumbColor = PaletaSilmay.Pizarra600,
                uncheckedTrackColor = PaletaSilmay.Arena100,
                uncheckedBorderColor = PaletaSilmay.Pizarra600
            )
        )
    }
}
