package ec.silmay.app.presentation.menu

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ec.silmay.app.R
import ec.silmay.app.domain.model.Rol
import ec.silmay.app.domain.model.UsuarioSesion
import ec.silmay.app.ui.componentes.BotonSecundario
import ec.silmay.app.ui.componentes.DialogoAviso
import ec.silmay.app.ui.componentes.IconosSilmay
import ec.silmay.app.ui.componentes.SilmayScaffold
import ec.silmay.app.ui.componentes.TarjetaModulo
import ec.silmay.app.ui.theme.DimensionesSilmay
import ec.silmay.app.ui.theme.PaletaSilmay

/** Módulo operativo del menú móvil (architecture.md §2: M1, M2, M3). */
data class ModuloMenu(
    @param:StringRes val titulo: Int,
    @param:StringRes val detalle: Int,
    @param:DrawableRes val icono: Int
)

/**
 * Módulos habilitados según el rol de campo. Los que aún no están implementados no se
 * muestran (guía §6); cada fase del Sprint 4 agrega el suyo.
 */
internal fun modulosPorRol(@Suppress("UNUSED_PARAMETER") rol: Rol): List<ModuloMenu> = listOf(
    ModuloMenu(R.string.menu_modulo_jornada, R.string.menu_detalle_jornada, IconosSilmay.Maquinaria),
    ModuloMenu(R.string.menu_modulo_despachos, R.string.menu_detalle_despachos, IconosSilmay.Despacho),
    ModuloMenu(R.string.menu_modulo_gastos, R.string.menu_detalle_gastos, IconosSilmay.Gastos),
    ModuloMenu(R.string.menu_modulo_caja, R.string.menu_detalle_caja, IconosSilmay.Caja),
    ModuloMenu(R.string.menu_modulo_registros, R.string.menu_detalle_registros, IconosSilmay.Registros)
)

@StringRes
private fun tituloPorRol(rol: Rol): Int = when (rol) {
    Rol.SUPERVISOR -> R.string.menu_titulo_supervisor
    else -> R.string.menu_titulo_operador
}

/**
 * Menú principal por rol tras el inicio de sesión (HU-01a CA1). El estado de
 * sincronización se muestra en la barra común de [SilmayScaffold].
 */
@Composable
fun MenuPrincipalScreen(
    sesion: UsuarioSesion,
    onCerrarSesion: () -> Unit,
    modifier: Modifier = Modifier,
    alertaPendientes: Int? = null,
    onDescartarAlertaPendientes: () -> Unit = {},
    onModuloClick: (Int) -> Unit = {}
) {
    if (alertaPendientes != null) {
        DialogoAviso(
            titulo = stringResource(R.string.alerta_pendientes_titulo),
            mensaje = stringResource(R.string.alerta_pendientes_mensaje, alertaPendientes),
            textoAceptar = stringResource(R.string.alerta_pendientes_boton),
            onAceptar = onDescartarAlertaPendientes
        )
    }

    SilmayScaffold(titulo = stringResource(tituloPorRol(sesion.rol)), modifier = modifier.fillMaxSize()) { relleno ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(relleno)
                .verticalScroll(rememberScrollState())
                .padding(DimensionesSilmay.MargenPantalla),
            verticalArrangement = Arrangement.spacedBy(DimensionesSilmay.EspacioCampos)
        ) {
            Text(sesion.nombres, style = MaterialTheme.typography.headlineSmall, color = PaletaSilmay.Basalto900)
            Text(
                text = stringResource(R.string.menu_zona, sesion.zonaAsignada),
                style = MaterialTheme.typography.bodyMedium,
                color = PaletaSilmay.Pizarra600
            )
            Spacer(Modifier.height(4.dp))

            modulosPorRol(sesion.rol).forEach { modulo ->
                TarjetaModulo(
                    titulo = stringResource(modulo.titulo),
                    detalle = stringResource(modulo.detalle),
                    icono = modulo.icono,
                    onClick = { onModuloClick(modulo.titulo) }
                )
            }

            Spacer(Modifier.height(DimensionesSilmay.EspacioSeccion))
            BotonSecundario(
                texto = stringResource(R.string.menu_cerrar_sesion),
                onClick = onCerrarSesion,
                icono = IconosSilmay.CerrarSesion
            )
        }
    }
}
