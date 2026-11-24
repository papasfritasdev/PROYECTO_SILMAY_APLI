package ec.silmay.app.presentation.login

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import ec.silmay.app.R
import ec.silmay.app.domain.model.AppMessage
import ec.silmay.app.domain.model.UsuarioSesion
import ec.silmay.app.ui.componentes.BotonPrimario
import ec.silmay.app.ui.componentes.CampoTexto
import ec.silmay.app.ui.componentes.LogoSilmay
import ec.silmay.app.ui.componentes.MensajeEstado
import ec.silmay.app.ui.componentes.TarjetaSeccion
import ec.silmay.app.ui.componentes.TipoMensaje
import ec.silmay.app.ui.theme.DimensionesSilmay
import ec.silmay.app.ui.theme.PaletaSilmay

/**
 * Inicio de sesión (HU-01a) con el sistema de diseño SILMAY: banda basalto con el
 * logotipo, formulario en tarjeta y mensajes del catálogo MSG-01, MSG-02, MSG-03, MSG-13.
 */
@Composable
fun LoginScreen(
    viewModel: LoginViewModel,
    onLoginSuccess: (UsuarioSesion) -> Unit,
    modifier: Modifier = Modifier,
    /** HU-17: por qué se pide correo y contraseña (PIN bloqueado, sesión revocada…). */
    aviso: AppMessage? = null
) {
    val uiState by viewModel.uiState.collectAsState()
    val focusManager = LocalFocusManager.current

    LaunchedEffect(uiState.sesionActiva) {
        uiState.sesionActiva?.let { sesion -> onLoginSuccess(sesion) }
    }

    val ingresar = {
        focusManager.clearFocus()
        if (uiState.puedeIniciarSesion) viewModel.iniciarSesion()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding()
            .verticalScroll(rememberScrollState())
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(PaletaSilmay.Basalto900)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = DimensionesSilmay.MargenPantalla, vertical = 32.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LogoSilmay(colorTexto = PaletaSilmay.Blanco, tamanoMarca = 36.dp)
            Text(
                text = stringResource(R.string.login_subtitulo),
                style = MaterialTheme.typography.bodyMedium,
                color = PaletaSilmay.Piedra300
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(DimensionesSilmay.MargenPantalla),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            TarjetaSeccion(modifier = Modifier.widthIn(max = 480.dp)) {
                Text(
                    text = stringResource(R.string.login_titulo),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.semantics { heading() }
                )
                aviso?.let { MensajeEstado(texto = it.texto, tipo = TipoMensaje.ADVERTENCIA) }
                CampoTexto(
                    etiqueta = stringResource(R.string.login_correo),
                    valor = uiState.email,
                    onCambio = viewModel::onEmailChanged,
                    habilitado = !uiState.isLoading,
                    opcionesTeclado = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next)
                )
                CampoTexto(
                    etiqueta = stringResource(R.string.login_contrasena),
                    valor = uiState.contrasena,
                    onCambio = viewModel::onContrasenaChanged,
                    habilitado = !uiState.isLoading,
                    esContrasena = true,
                    opcionesTeclado = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    accionesTeclado = KeyboardActions(onDone = { ingresar() })
                )
                uiState.mensajeError?.let { error ->
                    MensajeEstado(texto = error.texto, tipo = TipoMensaje.ERROR)
                }
                BotonPrimario(
                    texto = stringResource(R.string.login_boton),
                    onClick = ingresar,
                    habilitado = uiState.puedeIniciarSesion,
                    cargando = uiState.isLoading
                )
            }
        }
    }
}
