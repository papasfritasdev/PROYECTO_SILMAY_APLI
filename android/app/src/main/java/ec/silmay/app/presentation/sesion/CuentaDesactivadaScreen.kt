package ec.silmay.app.presentation.sesion

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import ec.silmay.app.R
import ec.silmay.app.domain.model.AppMessage
import ec.silmay.app.ui.componentes.BotonSecundario
import ec.silmay.app.ui.componentes.IconosSilmay
import ec.silmay.app.ui.componentes.MensajeEstado
import ec.silmay.app.ui.componentes.SilmayScaffold
import ec.silmay.app.ui.componentes.TarjetaSeccion
import ec.silmay.app.ui.componentes.TipoMensaje
import ec.silmay.app.ui.theme.DimensionesSilmay
import ec.silmay.app.ui.theme.PaletaSilmay

/**
 * HU-17 CA3: la cuenta fue dada de baja. La captura queda bloqueada (MSG-03) y la sesión no
 * se cierra sola, para no perder los registros pendientes que aún guarda el equipo.
 */
@Composable
fun CuentaDesactivadaScreen(
    pendientes: Int,
    onIniciarSesion: () -> Unit,
    modifier: Modifier = Modifier
) {
    SilmayScaffold(titulo = stringResource(R.string.desactivada_titulo), modifier = modifier.fillMaxSize()) { relleno ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(relleno)
                .verticalScroll(rememberScrollState())
                .padding(DimensionesSilmay.MargenPantalla),
            verticalArrangement = Arrangement.spacedBy(DimensionesSilmay.EspacioCampos)
        ) {
            MensajeEstado(AppMessage.MSG_03.texto, TipoMensaje.ERROR)
            TarjetaSeccion {
                Text(
                    if (pendientes > 0) pluralStringResource(R.plurals.desactivada_pendientes, pendientes, pendientes)
                    else stringResource(R.string.desactivada_sin_pendientes),
                    style = MaterialTheme.typography.bodyLarge
                )
                Text(stringResource(R.string.desactivada_indicacion), style = MaterialTheme.typography.bodyMedium, color = PaletaSilmay.Pizarra600)
            }
            // Sin "Cerrar sesión": borraría el estado local de esta cuenta. Si la administración
            // la reactiva, el login con red retoma el envío de los pendientes.
            BotonSecundario(texto = stringResource(R.string.desactivada_reingresar), onClick = onIniciarSesion, icono = IconosSilmay.Usuario)
        }
    }
}
