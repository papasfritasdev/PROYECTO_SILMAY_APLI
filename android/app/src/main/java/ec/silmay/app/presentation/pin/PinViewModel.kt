package ec.silmay.app.presentation.pin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import ec.silmay.app.domain.model.AppMessage
import ec.silmay.app.domain.model.AppResult
import ec.silmay.app.domain.seguridad.GestorSesionSegura
import ec.silmay.app.domain.seguridad.PoliticaPin
import ec.silmay.app.domain.seguridad.ResultadoPin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class ModoPin { INGRESAR, CREAR }

/** Resultado que la pantalla entrega a la sesión de la app. */
enum class DesenlacePin { CORRECTO, BLOQUEADO, CONFIGURADO }

data class PinUiState(
    val modo: ModoPin = ModoPin.INGRESAR,
    val digitos: String = "",
    /** En CREAR: el PIN del primer paso mientras se confirma. */
    val primerPin: String? = null,
    val intentosRestantes: Int? = null,
    val procesando: Boolean = false,
    val error: AppMessage? = null,
    val desenlace: DesenlacePin? = null
) {
    val confirmando: Boolean get() = modo == ModoPin.CREAR && primerPin != null
    val puedeContinuar: Boolean get() = !procesando && digitos.length >= PoliticaPin.MIN_DIGITOS
}

/** HU-17 CA2 y D-6: ingreso y definición del PIN local. */
@HiltViewModel
class PinViewModel @Inject constructor(
    private val gestor: GestorSesionSegura
) : ViewModel() {

    private val _uiState = MutableStateFlow(PinUiState())
    val uiState: StateFlow<PinUiState> = _uiState.asStateFlow()

    fun iniciar(modo: ModoPin, intentosRestantes: Int?) {
        if (_uiState.value.modo != modo || _uiState.value.intentosRestantes == null) {
            _uiState.value = PinUiState(modo = modo, intentosRestantes = intentosRestantes)
        }
    }

    fun digito(d: Char) = _uiState.update {
        if (it.procesando || it.digitos.length >= PoliticaPin.MAX_DIGITOS) it
        else it.copy(digitos = it.digitos + d, error = null)
    }

    fun borrar() = _uiState.update { it.copy(digitos = it.digitos.dropLast(1), error = null) }

    fun continuar() {
        val e = _uiState.value
        if (!e.puedeContinuar) return
        when {
            e.modo == ModoPin.INGRESAR -> verificar(e.digitos)
            e.primerPin == null -> {
                // Se valida antes de pedir la confirmación para no hacerla en vano.
                if (!PoliticaPin.esValido(e.digitos)) {
                    _uiState.update { it.copy(digitos = "", error = AppMessage.MSG_30) }
                } else {
                    _uiState.update { it.copy(primerPin = it.digitos, digitos = "", error = null) }
                }
            }
            else -> configurar(e.primerPin, e.digitos)
        }
    }

    private fun verificar(pin: String) {
        _uiState.update { it.copy(procesando = true) }
        viewModelScope.launch {
            val r = gestor.verificarPin(pin)
            _uiState.update {
                when (r) {
                    ResultadoPin.Correcto -> it.copy(procesando = false, desenlace = DesenlacePin.CORRECTO)
                    ResultadoPin.Bloqueado -> it.copy(procesando = false, digitos = "", desenlace = DesenlacePin.BLOQUEADO)
                    is ResultadoPin.Incorrecto -> it.copy(
                        procesando = false, digitos = "", error = AppMessage.MSG_32, intentosRestantes = r.intentosRestantes
                    )
                }
            }
        }
    }

    private fun configurar(pin: String, confirmacion: String) {
        _uiState.update { it.copy(procesando = true) }
        viewModelScope.launch {
            val r = gestor.configurarPin(pin, confirmacion)
            _uiState.update {
                when (r) {
                    is AppResult.Success -> it.copy(procesando = false, desenlace = DesenlacePin.CONFIGURADO)
                    // Si no coinciden se repite desde el primer paso.
                    is AppResult.Error -> it.copy(procesando = false, digitos = "", primerPin = null, error = r.message)
                }
            }
        }
    }
}
