package ec.silmay.app.presentation.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import ec.silmay.app.R
import ec.silmay.app.presentation.caja.CierreCajaScreen
import ec.silmay.app.presentation.caja.CierreCajaViewModel
import ec.silmay.app.presentation.despacho.DespachoScreen
import ec.silmay.app.presentation.despacho.DespachoViewModel
import ec.silmay.app.presentation.gastos.GastosScreen
import ec.silmay.app.presentation.gastos.GastosViewModel
import ec.silmay.app.presentation.jornada.AperturaJornadaScreen
import ec.silmay.app.presentation.jornada.JornadaEnCursoScreen
import ec.silmay.app.presentation.jornada.JornadaViewModel
import ec.silmay.app.presentation.login.LoginScreen
import ec.silmay.app.presentation.login.LoginViewModel
import ec.silmay.app.presentation.menu.MenuPrincipalScreen
import ec.silmay.app.presentation.sesion.SesionUiState
import ec.silmay.app.presentation.sesion.SesionViewModel
import ec.silmay.app.presentation.sincronizacion.DatosBarraSincronizacion
import ec.silmay.app.presentation.sincronizacion.LocalBarraSincronizacion

object Rutas {
    const val LOGIN = "login"
    const val MENU = "menu"
    const val JORNADA = "jornada"
    const val DESPACHO = "despacho"
    const val GASTOS = "gastos"
    const val CAJA = "caja"
}

/**
 * Grafo de navegación raíz. La sesión (SesionViewModel) es la única fuente de verdad:
 * cualquier cambio de estado redirige a la ruta correspondiente limpiando el back stack.
 */
@Composable
fun SilmayNavHost(
    sesionViewModel: SesionViewModel = hiltViewModel(),
    navController: NavHostController = rememberNavController()
) {
    val estado by sesionViewModel.uiState.collectAsState()

    if (estado is SesionUiState.Verificando) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val rutaInicial = if (estado is SesionUiState.Autenticada) Rutas.MENU else Rutas.LOGIN

    LaunchedEffect(estado) {
        val destino = if (estado is SesionUiState.Autenticada) Rutas.MENU else Rutas.LOGIN
        if (navController.currentDestination?.route != destino) {
            navController.navigate(destino) {
                popUpTo(navController.graph.id) { inclusive = true }
                launchSingleTop = true
            }
        }
    }

    // Barra de sincronización común a todas las pantallas de la sesión (HU-08, HU-20).
    val esOnline by sesionViewModel.esOnline.collectAsState()
    val estadoSync by sesionViewModel.estadoSincronizacion.collectAsState()
    val datosBarra = if (estado is SesionUiState.Autenticada) {
        DatosBarraSincronizacion(esOnline, estadoSync, sesionViewModel::forzarSincronizacion)
    } else {
        null
    }

    CompositionLocalProvider(LocalBarraSincronizacion provides datosBarra) {
        GrafoSilmay(navController, rutaInicial, estado, sesionViewModel)
    }
}

@Composable
private fun GrafoSilmay(
    navController: NavHostController,
    rutaInicial: String,
    estado: SesionUiState,
    sesionViewModel: SesionViewModel
) {
    NavHost(navController = navController, startDestination = rutaInicial) {
        composable(Rutas.LOGIN) {
            val loginViewModel: LoginViewModel = hiltViewModel()
            LoginScreen(
                viewModel = loginViewModel,
                onLoginSuccess = sesionViewModel::onLoginExitoso
            )
        }
        composable(Rutas.MENU) {
            val sesion = (estado as? SesionUiState.Autenticada)?.sesion
            val alertaPendientes by sesionViewModel.alertaPendientes.collectAsState()
            if (sesion != null) {
                MenuPrincipalScreen(
                    sesion = sesion,
                    alertaPendientes = alertaPendientes,
                    onDescartarAlertaPendientes = sesionViewModel::limpiarAlertaPendientes,
                    onCerrarSesion = sesionViewModel::cerrarSesion,
                    onModuloClick = { moduloId ->
                        when (moduloId) {
                            R.string.menu_modulo_jornada -> navController.navigate(Rutas.JORNADA)
                            R.string.menu_modulo_despachos -> navController.navigate(Rutas.DESPACHO)
                            R.string.menu_modulo_gastos -> navController.navigate(Rutas.GASTOS)
                            R.string.menu_modulo_caja -> navController.navigate(Rutas.CAJA)
                        }
                    }
                )
            }
        }
        composable(Rutas.JORNADA) {
            val jornadaViewModel: JornadaViewModel = hiltViewModel()
            val jState by jornadaViewModel.uiState.collectAsState()
            if (jState.jornadaActiva == null) {
                AperturaJornadaScreen(
                    viewModel = jornadaViewModel,
                    onVolver = { navController.popBackStack() }
                )
            } else {
                JornadaEnCursoScreen(
                    viewModel = jornadaViewModel,
                    onVolver = { navController.popBackStack() }
                )
            }
        }
        composable(Rutas.CAJA) {
            val cajaViewModel: CierreCajaViewModel = hiltViewModel()
            CierreCajaScreen(viewModel = cajaViewModel, onVolver = { navController.popBackStack() })
        }
        composable(Rutas.GASTOS) {
            val gastosViewModel: GastosViewModel = hiltViewModel()
            GastosScreen(viewModel = gastosViewModel, onVolver = { navController.popBackStack() })
        }
        composable(Rutas.DESPACHO) {
            val despachoViewModel: DespachoViewModel = hiltViewModel()
            DespachoScreen(
                viewModel = despachoViewModel,
                onVolver = { navController.popBackStack() }
            )
        }
    }
}
