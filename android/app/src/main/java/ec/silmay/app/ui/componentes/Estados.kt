package ec.silmay.app.ui.componentes

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ec.silmay.app.R
import ec.silmay.app.ui.theme.ColoresEstado
import ec.silmay.app.ui.theme.DimensionesSilmay
import ec.silmay.app.ui.theme.EstadosSilmay
import ec.silmay.app.ui.theme.PaletaSilmay

/** Estado de un registro operativo frente a la sincronización y la validación (HU-08). */
enum class EstadoRegistro(val textoRes: Int, @param:DrawableRes val icono: Int, val colores: ColoresEstado) {
    PENDIENTE(R.string.estado_pendiente, R.drawable.ic_ms_cloud_upload, EstadosSilmay.Atencion),
    SINCRONIZADO(R.string.estado_sincronizado, R.drawable.ic_ms_cloud_done, EstadosSilmay.Exito),
    RECHAZADO(R.string.estado_rechazado, R.drawable.ic_ms_sync_problem, EstadosSilmay.Peligro),
    OBSERVADO(R.string.estado_observado, R.drawable.ic_ms_visibility, EstadosSilmay.Info)
}

/** Etiqueta de estado: icono + texto, nunca solo color (guía §2.2). */
@Composable
fun EtiquetaEstado(estado: EstadoRegistro, modifier: Modifier = Modifier) {
    Surface(modifier = modifier, shape = RoundedCornerShape(8.dp), color = estado.colores.fondo) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                painterResource(estado.icono),
                contentDescription = null,
                tint = estado.colores.contenido,
                modifier = Modifier.size(18.dp)
            )
            Text(
                stringResource(estado.textoRes),
                style = MaterialTheme.typography.labelMedium,
                color = estado.colores.contenido
            )
        }
    }
}

/** Tipo de mensaje en banda (errores del catálogo MSG, avisos, confirmaciones). */
enum class TipoMensaje(@param:DrawableRes val icono: Int, val colores: ColoresEstado) {
    ERROR(R.drawable.ic_ms_error, EstadosSilmay.Peligro),
    ADVERTENCIA(R.drawable.ic_ms_warning, EstadosSilmay.Atencion),
    EXITO(R.drawable.ic_ms_check_circle, EstadosSilmay.Exito),
    INFORMACION(R.drawable.ic_ms_visibility, EstadosSilmay.Info)
}

/** Banda de mensaje con icono; se anuncia a lectores de pantalla al aparecer. */
@Composable
fun MensajeEstado(texto: String, tipo: TipoMensaje, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite },
        shape = RoundedCornerShape(DimensionesSilmay.RadioControl),
        color = tipo.colores.fondo
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                painterResource(tipo.icono),
                contentDescription = null,
                tint = tipo.colores.contenido,
                modifier = Modifier.size(DimensionesSilmay.Icono)
            )
            Text(texto, style = MaterialTheme.typography.bodyMedium, color = tipo.colores.contenido)
        }
    }
}

/** Estado vacío o de error a pantalla completa, con una acción para salir de él. */
@Composable
fun EstadoVacio(
    @DrawableRes icono: Int,
    titulo: String,
    mensaje: String,
    modifier: Modifier = Modifier,
    textoAccion: String? = null,
    onAccion: (() -> Unit)? = null
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(vertical = 32.dp, horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            painterResource(icono),
            contentDescription = null,
            tint = PaletaSilmay.Pizarra600,
            modifier = Modifier.size(48.dp)
        )
        Text(titulo, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text(
            mensaje,
            style = MaterialTheme.typography.bodyMedium,
            color = PaletaSilmay.Pizarra600,
            textAlign = TextAlign.Center
        )
        if (textoAccion != null && onAccion != null) {
            BotonSecundario(
                texto = textoAccion,
                onClick = onAccion,
                icono = R.drawable.ic_ms_refresh,
                modifier = Modifier.widthIn(max = 320.dp)
            )
        }
    }
}

/** Carga en curso: indicador lineal que no bloquea la lectura de la pantalla. */
@Composable
fun IndicadorCarga(modifier: Modifier = Modifier) {
    LinearProgressIndicator(
        modifier = modifier.fillMaxWidth(),
        color = PaletaSilmay.Ambar500,
        trackColor = PaletaSilmay.Arena100
    )
}
