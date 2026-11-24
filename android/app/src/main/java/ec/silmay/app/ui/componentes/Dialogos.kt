package ec.silmay.app.ui.componentes

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import ec.silmay.app.R
import ec.silmay.app.ui.theme.PaletaSilmay

/**
 * Confirmación de una acción irreversible (guía §5): muestra el resumen en [contenido] y
 * la acción final en rojo si [irreversible]. Cancelar siempre está disponible.
 */
@Composable
fun DialogoConfirmacion(
    titulo: String,
    textoConfirmar: String,
    onConfirmar: () -> Unit,
    onCancelar: () -> Unit,
    irreversible: Boolean = true,
    cargando: Boolean = false,
    textoCancelar: String = stringResource(R.string.accion_cancelar),
    contenido: @Composable () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!cargando) onCancelar() },
        containerColor = PaletaSilmay.Blanco,
        title = { Text(titulo, style = MaterialTheme.typography.headlineSmall) },
        text = contenido,
        confirmButton = {
            if (irreversible) {
                BotonPeligro(texto = textoConfirmar, onClick = onConfirmar, cargando = cargando)
            } else {
                BotonTexto(texto = textoConfirmar, onClick = onConfirmar)
            }
        },
        dismissButton = {
            BotonTexto(texto = textoCancelar, onClick = onCancelar)
        }
    )
}

/** Aviso informativo con una sola acción de cierre. */
@Composable
fun DialogoAviso(
    titulo: String,
    mensaje: String,
    textoAceptar: String,
    onAceptar: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onAceptar,
        containerColor = PaletaSilmay.Blanco,
        title = { Text(titulo, style = MaterialTheme.typography.headlineSmall) },
        text = { Text(mensaje, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = { BotonTexto(texto = textoAceptar, onClick = onAceptar) }
    )
}
