package ec.silmay.app.presentation.registros

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import ec.silmay.app.domain.model.AppMessage
import ec.silmay.app.domain.model.AppResult
import ec.silmay.app.domain.model.ClasificadorRegistros
import ec.silmay.app.domain.model.EntradaRegistro
import ec.silmay.app.domain.model.EstadoEnvio
import ec.silmay.app.domain.model.RegistroRechazado
import ec.silmay.app.domain.repository.SincronizacionRepository
import ec.silmay.app.domain.usecase.ConsultarMisRegistrosUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class MisRegistrosUiState(
    val cargando: Boolean = true,
    val entradas: List<EntradaRegistro> = emptyList(),
    /** `null` = todos. */
    val filtro: EstadoEnvio? = null,
    val error: AppMessage? = null,
    val rechazoADescartar: RegistroRechazado? = null
) {
    val conteo: Map<EstadoEnvio, Int> get() = ClasificadorRegistros.contar(entradas)
    val visibles: List<EntradaRegistro> get() = filtro?.let { f -> entradas.filter { it.estado == f } } ?: entradas
}

/** "Mis registros" (HU-20): estado de envío de lo capturado en el equipo. */
@HiltViewModel
class MisRegistrosViewModel @Inject constructor(
    private val consultar: ConsultarMisRegistrosUseCase,
    private val sincronizacion: SincronizacionRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(MisRegistrosUiState())
    val uiState: StateFlow<MisRegistrosUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            consultar().collect { r ->
                _uiState.update {
                    when (r) {
                        is AppResult.Success -> it.copy(cargando = false, entradas = r.data, error = null)
                        is AppResult.Error -> it.copy(cargando = false, error = r.message)
                    }
                }
            }
        }
    }

    fun filtrar(estado: EstadoEnvio?) = _uiState.update { it.copy(filtro = estado) }

    fun pedirDescartar(rechazo: RegistroRechazado) = _uiState.update { it.copy(rechazoADescartar = rechazo) }

    fun cancelarDescartar() = _uiState.update { it.copy(rechazoADescartar = null) }

    /** La lista se actualiza sola: la bitácora emite y el caso de uso recalcula. */
    fun confirmarDescartar() {
        val rechazo = _uiState.value.rechazoADescartar ?: return
        sincronizacion.descartarRechazado(rechazo)
        _uiState.update { it.copy(rechazoADescartar = null) }
    }

    fun sincronizar() = sincronizacion.solicitarSincronizacion()
}
