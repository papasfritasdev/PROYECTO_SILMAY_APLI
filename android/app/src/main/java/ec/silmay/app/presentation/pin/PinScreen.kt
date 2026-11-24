package ec.silmay.app.presentation.pin

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ec.silmay.app.R
import ec.silmay.app.domain.seguridad.PoliticaPin
import ec.silmay.app.ui.componentes.BotonPrimario
import ec.silmay.app.ui.componentes.BotonTexto
import ec.silmay.app.ui.componentes.LogoSilmay
import ec.silmay.app.ui.componentes.MensajeEstado
import ec.silmay.app.ui.componentes.TarjetaSeccion
import ec.silmay.app.ui.componentes.TipoMensaje
import ec.silmay.app.ui.theme.DimensionesSilmay
import ec.silmay.app.ui.theme.PaletaSilmay

/**
 * PIN local (HU-17 CA2, D-6). Teclado propio con teclas de 64 dp para usarlo con guantes y
 * sin el teclado del sistema (que podría aprender o sugerir los dígitos).
 */
@Composable
fun PinScreen(
    viewModel: PinViewModel,
    modo: ModoPin,
    nombreUsuario: String,
    intentosRestantes: Int?,
    onDesenlace: (DesenlacePin) -> Unit,
    onUsarContrasena: () -> Unit,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(modo) { viewModel.iniciar(modo, intentosRestantes) }
    val e by viewModel.uiState.collectAsState()
    LaunchedEffect(e.desenlace) { e.desenlace?.let(onDesenlace) }

    val titulo = when {
        modo == ModoPin.INGRESAR -> R.string.pin_titulo_ingresar
        e.confirmando -> R.string.pin_titulo_confirmar
        else -> R.string.pin_titulo_crear
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(PaletaSilmay.Basalto900)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = DimensionesSilmay.MargenPantalla, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LogoSilmay(colorTexto = PaletaSilmay.Blanco, tamanoMarca = 32.dp)
            Text(nombreUsuario, style = MaterialTheme.typography.bodyMedium, color = PaletaSilmay.Piedra300)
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
                    stringResource(titulo),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.semantics { heading() }
                )
                if (modo == ModoPin.CREAR && !e.confirmando) {
                    Text(stringResource(R.string.pin_ayuda_crear), style = MaterialTheme.typography.bodyMedium, color = PaletaSilmay.Pizarra600)
                }
                Puntos(e.digitos.length)
                e.error?.let { MensajeEstado(it.texto, TipoMensaje.ERROR) }
                if (modo == ModoPin.INGRESAR) {
                    e.intentosRestantes?.takeIf { it < PoliticaPin.MAX_INTENTOS }?.let {
                        Text(
                            stringResource(R.string.pin_intentos_restantes, it),
                            style = MaterialTheme.typography.bodyMedium,
                            color = PaletaSilmay.Pizarra600
                        )
                    }
                }
                Teclado(onDigito = viewModel::digito, onBorrar = viewModel::borrar, habilitado = !e.procesando)
                BotonPrimario(
                    texto = stringResource(
                        when {
                            modo == ModoPin.INGRESAR -> R.string.pin_btn_ingresar
                            e.confirmando -> R.string.pin_btn_guardar
                            else -> R.string.pin_btn_continuar
                        }
                    ),
                    onClick = viewModel::continuar,
                    habilitado = e.puedeContinuar,
                    cargando = e.procesando
                )
                if (modo == ModoPin.INGRESAR) {
                    BotonTexto(texto = stringResource(R.string.pin_usar_contrasena), onClick = onUsarContrasena)
                }
            }
        }
    }
}

@Composable
private fun Puntos(cantidad: Int) {
    val descripcion = pluralStringResource(R.plurals.pin_digitos_ingresados, cantidad, cantidad)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .semantics { contentDescription = descripcion },
        horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally)
    ) {
        repeat(PoliticaPin.MAX_DIGITOS) { i ->
            val lleno = i < cantidad
            Box(
                Modifier
                    .size(18.dp)
                    .background(if (lleno) PaletaSilmay.Basalto900 else PaletaSilmay.Blanco, CircleShape)
                    .border(2.dp, if (i < PoliticaPin.MIN_DIGITOS || lleno) PaletaSilmay.Basalto900 else PaletaSilmay.Piedra300, CircleShape)
            )
        }
    }
}

@Composable
private fun Teclado(onDigito: (Char) -> Unit, onBorrar: () -> Unit, habilitado: Boolean) {
    val filas = listOf("123", "456", "789")
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        filas.forEach { fila ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                fila.forEach { d -> Tecla(d.toString(), { onDigito(d) }, habilitado, Modifier.weight(1f)) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f))
            Tecla("0", { onDigito('0') }, habilitado, Modifier.weight(1f))
            Tecla(stringResource(R.string.pin_borrar), onBorrar, habilitado, Modifier.weight(1f), pequeno = true)
        }
    }
}

@Composable
private fun Tecla(texto: String, onClick: () -> Unit, habilitado: Boolean, modifier: Modifier, pequeno: Boolean = false) {
    OutlinedButton(
        onClick = onClick,
        enabled = habilitado,
        modifier = modifier.heightIn(min = 64.dp)
    ) {
        Text(
            texto,
            style = if (pequeno) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineSmall,
            color = PaletaSilmay.Basalto900
        )
    }
}
