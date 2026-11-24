package ec.silmay.app.presentation.sesion

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import ec.silmay.app.domain.model.AppMessage
import ec.silmay.app.domain.model.EstadoSincronizacion
import ec.silmay.app.domain.seguridad.AccesoSesion
import ec.silmay.app.domain.seguridad.EstadoSesionLocal
import ec.silmay.app.domain.seguridad.GestorSesionSegura
import ec.silmay.app.domain.model.UsuarioSesion
import ec.silmay.app.domain.repository.NetworkMonitor
import ec.silmay.app.domain.repository.SincronizacionRepository
import ec.silmay.app.domain.usecase.CerrarSesionResultado
import ec.silmay.app.domain.usecase.CerrarSesionUseCase
import ec.silmay.app.domain.usecase.ObtenerSesionActualUseCase
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Estado global de sesión de la app móvil (M7, HU-17). */
sealed interface SesionUiState {
    data object Verificando : SesionUiState
    data object SinSesion : SesionUiState

    /** HU-17: hace falta correo y contraseña (PIN bloqueado, sesión revocada o sin PIN). */
    data class RequiereContrasena(val aviso: AppMessage) : SesionUiState

    /** HU-17 CA2: sesión persistida que se reabre con el PIN local. */
    data class SolicitarPin(val sesion: UsuarioSesion, val intentosRestantes: Int) : SesionUiState

    /** D-6: tras un login con red se define el PIN del dispositivo. */
    data class ConfigurarPin(val sesion: UsuarioSesion) : SesionUiState

    /**
     * HU-17 CA3: el servidor informó la baja; captura bloqueada y pendientes conservados.
     * Solo se conoce el uid: Firebase pudo haber cerrado ya la sesión del SDK.
     */
    data class CuentaDesactivada(val uid: String) : SesionUiState

    data class Autenticada(val sesion: UsuarioSesion) : SesionUiState
}

/**
 * ViewModel de sesión a nivel de Activity (HU-01a CA1).
 * Al arrancar recupera la sesión persistida en disco para que la app sea operable
 * sin conexión tras el primer inicio de sesión (sync-protocol §5).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SesionViewModel @Inject constructor(
    private val obtenerSesionActual: ObtenerSesionActualUseCase,
    private val cerrarSesionUseCase: CerrarSesionUseCase,
    private val networkMonitor: NetworkMonitor,
    private val sincronizacionRepository: SincronizacionRepository,
    private val gestorSesion: GestorSesionSegura
) : ViewModel() {

    private val _uiState = MutableStateFlow<SesionUiState>(SesionUiState.Verificando)
    val uiState: StateFlow<SesionUiState> = _uiState.asStateFlow()

    private val _alertaPendientes = MutableStateFlow<Int?>(null)
    val alertaPendientes: StateFlow<Int?> = _alertaPendientes.asStateFlow()

    val esOnline: StateFlow<Boolean> = networkMonitor.esOnline
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), networkMonitor.estaConectado())

    /**
     * Estado de sincronización del usuario autenticado (barra de estado, HU-08/HU-20).
     * Un único flujo que cambia de usuario con la sesión: al cerrar sesión o entrar con
     * otra cuenta ya no se mezclan los contadores del usuario anterior.
     */
    val estadoSincronizacion: StateFlow<EstadoSincronizacion> = _uiState
        .map {
            when (it) {
                is SesionUiState.Autenticada -> it.sesion.uid
                // Con la cuenta dada de baja los pendientes se siguen mostrando (CA3).
                is SesionUiState.CuentaDesactivada -> it.uid
                else -> null
            }
        }
        .distinctUntilChanged()
        .flatMapLatest { uid ->
            if (uid == null) flowOf(EstadoSincronizacion()) else sincronizacionRepository.observarEstado(uid)
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, EstadoSincronizacion())

    fun limpiarAlertaPendientes() {
        _alertaPendientes.value = null
    }

    init {
        viewModelScope.launch {
            val sesion = obtenerSesionActual()
            _uiState.value = if (sesion == null) sinUsuarioFirebase() else alReabrir(sesion)
            // Una baja informada mientras se resolvía el arranque no se pierde.
            aplicarEstadoLocal(gestorSesion.estado.value)
        }
        // CA3: la revalidación con red (en segundo plano) puede informar la baja o la revocación.
        viewModelScope.launch {
            gestorSesion.estado.collect(::aplicarEstadoLocal)
        }
    }

    private fun aplicarEstadoLocal(local: EstadoSesionLocal?) {
        val actual = _uiState.value
        val uid = uidDe(actual) ?: return
        if (local == null || local.uid != uid) return
        _uiState.value = when {
            local.cuentaDesactivada -> SesionUiState.CuentaDesactivada(uid)
            local.requiereContrasena -> SesionUiState.RequiereContrasena(AppMessage.MSG_34)
            // Reactivada por la administración: se vuelve a validar con correo y contraseña.
            actual is SesionUiState.CuentaDesactivada -> SesionUiState.RequiereContrasena(AppMessage.MSG_34)
            else -> actual
        }
    }

    private fun uidDe(estado: SesionUiState): String? = when (estado) {
        is SesionUiState.Autenticada -> estado.sesion.uid
        is SesionUiState.SolicitarPin -> estado.sesion.uid
        is SesionUiState.CuentaDesactivada -> estado.uid
        else -> null
    }

    private suspend fun alReabrir(sesion: UsuarioSesion): SesionUiState =
        when (val acceso = gestorSesion.accesoAlReabrir(sesion.uid)) {
            is AccesoSesion.SolicitarPin -> SesionUiState.SolicitarPin(sesion, acceso.intentosRestantes)
            is AccesoSesion.RequiereContrasena -> SesionUiState.RequiereContrasena(acceso.motivo)
            AccesoSesion.CuentaDesactivada -> SesionUiState.CuentaDesactivada(sesion.uid)
        }

    /**
     * Sin usuario de Firebase. Un logout voluntario borra el estado local; si sigue ahí con
     * PIN, la sesión la terminó el servidor (CA3): se informa en lugar de un login vacío.
     */
    private suspend fun sinUsuarioFirebase(): SesionUiState {
        val local = gestorSesion.estadoLocal()
        return when {
            local == null || !local.tienePin -> SesionUiState.SinSesion
            local.cuentaDesactivada -> SesionUiState.CuentaDesactivada(local.uid)
            else -> SesionUiState.RequiereContrasena(AppMessage.MSG_34)
        }
    }

    /** Login con correo y contraseña confirmado por el servidor: a continuación se define el PIN. */
    fun onLoginExitoso(sesion: UsuarioSesion) {
        viewModelScope.launch {
            gestorSesion.registrarLoginExitoso(sesion.uid)
            _uiState.value = SesionUiState.ConfigurarPin(sesion)
        }
    }

    fun onPinConfigurado() {
        (_uiState.value as? SesionUiState.ConfigurarPin)?.let { _uiState.value = SesionUiState.Autenticada(it.sesion) }
    }

    fun onPinCorrecto() {
        (_uiState.value as? SesionUiState.SolicitarPin)?.let { _uiState.value = SesionUiState.Autenticada(it.sesion) }
    }

    /** "Olvidé mi PIN": se vuelve al login con red, que permite definir uno nuevo. */
    fun onUsarContrasena() {
        _uiState.value = SesionUiState.RequiereContrasena(AppMessage.MSG_34)
    }

    fun onPinBloqueado() {
        _uiState.value = SesionUiState.RequiereContrasena(AppMessage.MSG_33)
    }

    fun forzarSincronizacion() {
        sincronizacionRepository.solicitarSincronizacion()
    }

    fun cerrarSesion() {
        viewModelScope.launch {
            when (val resultado = cerrarSesionUseCase()) {
                is CerrarSesionResultado.Exito -> {
                    gestorSesion.olvidar()
                    _uiState.value = SesionUiState.SinSesion
                }
                is CerrarSesionResultado.BloqueadoPorPendientes -> {
                    _alertaPendientes.value = resultado.cantidadPendientes
                }
                is CerrarSesionResultado.Error -> {
                    // Si ocurre un error inesperado, no alteramos la sesión local para proteger al usuario.
                }
            }
        }
    }
}
