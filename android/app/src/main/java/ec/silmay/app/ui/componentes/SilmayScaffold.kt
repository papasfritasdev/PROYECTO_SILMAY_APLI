package ec.silmay.app.ui.componentes

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import ec.silmay.app.R
import ec.silmay.app.presentation.sincronizacion.LocalBarraSincronizacion
import ec.silmay.app.ui.theme.DimensionesSilmay
import ec.silmay.app.ui.theme.PaletaSilmay

/**
 * Estructura común de pantalla (guía §6): barra superior basalto con el título en Barlow
 * y, debajo, la barra de sincronización siempre que haya sesión (LocalBarraSincronizacion).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SilmayScaffold(
    titulo: String,
    modifier: Modifier = Modifier,
    onVolver: (() -> Unit)? = null,
    acciones: @Composable RowScope.() -> Unit = {},
    barraInferior: @Composable () -> Unit = {},
    snackbarHost: @Composable () -> Unit = {},
    contenido: @Composable (PaddingValues) -> Unit
) {
    val barraSync = LocalBarraSincronizacion.current
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Text(
                            text = titulo,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.semantics { heading() }
                        )
                    },
                    navigationIcon = {
                        if (onVolver != null) {
                            IconButton(
                                onClick = onVolver,
                                modifier = Modifier.size(DimensionesSilmay.ObjetivoMinimo)
                            ) {
                                Icon(
                                    painterResource(R.drawable.ic_ms_arrow_back),
                                    contentDescription = stringResource(R.string.accion_volver)
                                )
                            }
                        }
                    },
                    actions = acciones,
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = PaletaSilmay.Basalto900,
                        titleContentColor = PaletaSilmay.Blanco,
                        navigationIconContentColor = PaletaSilmay.Blanco,
                        actionIconContentColor = PaletaSilmay.Blanco
                    )
                )
                if (barraSync != null) BarraSincronizacion(barraSync)
            }
        },
        bottomBar = barraInferior,
        snackbarHost = snackbarHost,
        content = contenido
    )
}
