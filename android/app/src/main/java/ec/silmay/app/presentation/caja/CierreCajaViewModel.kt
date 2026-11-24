package ec.silmay.app.presentation.caja

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import ec.silmay.app.domain.model.AppMessage
import ec.silmay.app.domain.model.AppResult
import ec.silmay.app.domain.usecase.CerrarCajaParams
import ec.silmay.app.domain.usecase.CerrarCajaUseCase
import ec.silmay.app.domain.usecase.ConsultarCajaDelDiaUseCase
import ec.silmay.app.domain.usecase.EstadoCajaDia
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode
import javax.inject.Inject

data class CierreCajaUiState(
    val cargando: Boolean = true,
    val procesando: Boolean = false,
    val estado: EstadoCajaDia? = null,
    val efectivoContado: String = "",
    val entregado: String = "",
    val motivoDiferencia: String = "",
    val confirmando: Boolean = false,
    val errorMensaje: AppMessage? = null
) {
    /** Diferencia en vivo contado − esperado (lo calcula el sistema, no el operador). */
    val diferencia: BigDecimal?
        get() {
            val contado = efectivoContado.toBigDecimalOrNull() ?: return null
            return estado?.resumen?.diferencia(contado.setScale(2, RoundingMode.HALF_UP))
        }

    val requiereMotivo: Boolean get() = diferencia?.abs()?.let { it >= BigDecimal("0.01") } ?: false
}

/** ViewModel del cierre de caja diario (HU-19). */
@HiltViewModel
class CierreCajaViewModel @Inject constructor(
    private val consultarCaja: ConsultarCajaDelDiaUseCase,
    private val cerrarCaja: CerrarCajaUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow(CierreCajaUiState())
    val uiState: StateFlow<CierreCajaUiState> = _uiState.asStateFlow()

    init {
        cargar()
    }

    fun cargar() {
        viewModelScope.launch {
            _uiState.update { it.copy(cargando = true, errorMensaje = null) }
            when (val r = consultarCaja()) {
                is AppResult.Success -> _uiState.update { it.copy(cargando = false, estado = r.data) }
                is AppResult.Error -> _uiState.update { it.copy(cargando = false, errorMensaje = r.message) }
            }
        }
    }

    fun alCambiarEfectivoContado(valor: String) = _uiState.update { it.copy(efectivoContado = valor, errorMensaje = null) }
    fun alCambiarEntregado(valor: String) = _uiState.update { it.copy(entregado = valor, errorMensaje = null) }
    fun alCambiarMotivo(valor: String) = _uiState.update { it.copy(motivoDiferencia = valor, errorMensaje = null) }

    /** Paso 1: validar lo mínimo y mostrar la confirmación con el cuadre. */
    fun revisar() {
        val e = _uiState.value
        when {
            e.efectivoContado.toDoubleOrNull() == null -> _uiState.update { it.copy(errorMensaje = AppMessage.MSG_07) }
            e.requiereMotivo && e.motivoDiferencia.isBlank() -> _uiState.update { it.copy(errorMensaje = AppMessage.MSG_27) }
            else -> _uiState.update { it.copy(confirmando = true, errorMensaje = null) }
        }
    }

    fun cancelar() = _uiState.update { it.copy(confirmando = false) }

    /** Paso 2: cerrar. El sistema recalcula el cuadre con los datos del momento. */
    fun confirmar() {
        val e = _uiState.value
        viewModelScope.launch {
            _uiState.update { it.copy(procesando = true, errorMensaje = null) }
            val resultado = cerrarCaja(
                CerrarCajaParams(
                    efectivoContadoUSD = e.efectivoContado.toDoubleOrNull(),
                    entregadoUSD = e.entregado.toDoubleOrNull() ?: 0.0,
                    motivoDiferencia = e.motivoDiferencia
                )
            )
            when (resultado) {
                is AppResult.Success -> {
                    _uiState.update { it.copy(procesando = false, confirmando = false) }
                    cargar()
                }
                is AppResult.Error -> _uiState.update {
                    it.copy(procesando = false, confirmando = false, errorMensaje = resultado.message)
                }
            }
        }
    }
}
