package ec.silmay.app.ui.componentes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ec.silmay.app.R
import ec.silmay.app.presentation.comun.Formatos
import ec.silmay.app.presentation.sincronizacion.DatosBarraSincronizacion
import ec.silmay.app.presentation.sincronizacion.TonoSincronizacion
import ec.silmay.app.ui.theme.ColoresEstado
import ec.silmay.app.ui.theme.DimensionesSilmay
import ec.silmay.app.ui.theme.EstadosSilmay

/**
 * Barra de sincronización fija bajo la barra superior de todas las pantallas de la sesión
 * (HU-08 CA1/CA3, guía §5): icono + texto, 48 dp de alto, se toca para sincronizar ya.
 * Ejemplos: "Sin señal · 4 pendientes · último envío 14:05", "Todo sincronizado".
 */
@Composable
fun BarraSincronizacion(datos: DatosBarraSincronizacion, modifier: Modifier = Modifier) {
    val estado = datos.estado
    val (icono, colores) = when (datos.tono) {
        TonoSincronizacion.RECHAZADOS -> R.drawable.ic_ms_sync_problem to EstadosSilmay.Peligro
        TonoSincronizacion.SIN_RED -> R.drawable.ic_ms_cloud_off to EstadosSilmay.Neutro
        TonoSincronizacion.ENVIANDO -> R.drawable.ic_ms_cloud_upload to EstadosSilmay.Atencion
        TonoSincronizacion.AL_DIA -> R.drawable.ic_ms_cloud_done to EstadosSilmay.Exito
    }

    val partes = buildList {
        when (datos.tono) {
            TonoSincronizacion.RECHAZADOS -> {
                add(pluralStringResource(R.plurals.sync_rechazados, estado.rechazados, estado.rechazados))
                add(stringResource(R.string.sync_revise_registros))
            }
            TonoSincronizacion.SIN_RED -> {
                add(stringResource(R.string.sync_sin_senal))
                add(
                    if (estado.pendientes > 0) {
                        pluralStringResource(R.plurals.sync_pendientes, estado.pendientes, estado.pendientes)
                    } else {
                        stringResource(R.string.sync_sin_pendientes)
                    }
                )
            }
            TonoSincronizacion.ENVIANDO -> {
                add(stringResource(R.string.sync_enviando))
                add(pluralStringResource(R.plurals.sync_pendientes, estado.pendientes, estado.pendientes))
            }
            TonoSincronizacion.AL_DIA -> add(stringResource(R.string.sync_todo_sincronizado))
        }
        estado.ultimaSincronizacionMillis?.let {
            add(stringResource(R.string.sync_ultimo_envio, Formatos.hora(it)))
        }
    }

    val verRegistros = datos.onVerRegistros.takeIf { datos.tono == TonoSincronizacion.RECHAZADOS }
    ContenidoBarra(
        texto = partes.joinToString(" · "),
        icono = icono,
        colores = colores,
        etiquetaAccion = stringResource(if (verRegistros != null) R.string.sync_accion_registros else R.string.sync_accion),
        onClick = verRegistros ?: datos.onSincronizar,
        modifier = modifier
    )
}

@Composable
private fun ContenidoBarra(
    texto: String,
    icono: Int,
    colores: ColoresEstado,
    etiquetaAccion: String,
    onClick: () -> Unit,
    modifier: Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = DimensionesSilmay.ObjetivoMinimo)
            .clickable(onClickLabel = etiquetaAccion, role = Role.Button, onClick = onClick)
            .semantics { liveRegion = LiveRegionMode.Polite },
        color = colores.fondo
    ) {
        Row(
            modifier = Modifier.padding(horizontal = DimensionesSilmay.MargenPantalla, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                painterResource(icono),
                contentDescription = null,
                tint = colores.contenido,
                modifier = Modifier.size(DimensionesSilmay.Icono)
            )
            Text(
                text = texto,
                style = MaterialTheme.typography.labelMedium,
                color = colores.contenido,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
