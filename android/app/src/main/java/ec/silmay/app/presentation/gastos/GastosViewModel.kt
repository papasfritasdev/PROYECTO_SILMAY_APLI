package ec.silmay.app.presentation.gastos

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import ec.silmay.app.domain.model.AppMessage
import ec.silmay.app.domain.model.AppResult
import ec.silmay.app.domain.model.Gasto
import ec.silmay.app.domain.model.Maquinaria
import ec.silmay.app.domain.model.MetodoCobro
import ec.silmay.app.domain.model.RubroGasto
import ec.silmay.app.domain.repository.AuthRepository
import ec.silmay.app.domain.repository.CatalogoRepository
import ec.silmay.app.domain.repository.GastoRepository
import ec.silmay.app.domain.tiempo.DiaOperativo
import ec.silmay.app.domain.tiempo.RelojConfiable
import ec.silmay.app.domain.usecase.RegistrarGastoParams
import ec.silmay.app.domain.usecase.RegistrarGastoUseCase
import ec.silmay.app.domain.usecase.ResumenGastos
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class GastosUiState(
    val cargando: Boolean = true,
    val procesando: Boolean = false,
    val unidades: List<Maquinaria> = emptyList(),
    // Sin preselección (HU-18)
    val rubro: RubroGasto? = null,
    val monto: String = "",
    val metodoPago: MetodoCobro? = null,
    val comprobante: String = "",
    val unidad: Maquinaria? = null,
    val descripcion: String = "",
    // Totalizador del día (HU-06 CA3)
    val gastosHoy: List<Gasto> = emptyList(),
    val resumen: ResumenGastos = ResumenGastos.de(emptyList()),
    val errorMensaje: AppMessage? = null,
    val camposFaltantes: Boolean = false,
    val guardados: Int = 0
)

/**
 * ViewModel de gastos diarios (HU-06): formulario sin preselecciones y totalizador del día
 * en vivo (se actualiza al guardar sin red y al confirmar el servidor).
 */
@HiltViewModel
class GastosViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val catalogoRepository: CatalogoRepository,
    private val gastoRepository: GastoRepository,
    private val registrarGasto: RegistrarGastoUseCase,
    private val reloj: RelojConfiable
) : ViewModel() {

    private val _uiState = MutableStateFlow(GastosUiState())
    val uiState: StateFlow<GastosUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val sesion = authRepository.obtenerSesionActual()
            if (sesion == null) {
                _uiState.update { it.copy(cargando = false, errorMensaje = AppMessage.MSG_18) }
                return@launch
            }
            val unidades = (catalogoRepository.obtenerMaquinaria(soloOperativas = true) as? AppResult.Success)?.data.orEmpty()
            _uiState.update { it.copy(cargando = false, unidades = unidades) }

            val hoy = DiaOperativo.de(reloj.marcar().millis)
            gastoRepository.observarGastos(sesion.uid, hoy.desdeMillis, hoy.hastaMillis).collect { gastos ->
                _uiState.update { it.copy(gastosHoy = gastos, resumen = ResumenGastos.de(gastos)) }
            }
        }
    }

    fun alSeleccionarRubro(valor: RubroGasto) = _uiState.update { it.copy(rubro = valor, errorMensaje = null) }
    fun alCambiarMonto(valor: String) = _uiState.update { it.copy(monto = valor, errorMensaje = null) }
    fun alSeleccionarMetodo(valor: MetodoCobro) = _uiState.update { it.copy(metodoPago = valor, errorMensaje = null) }
    fun alCambiarComprobante(valor: String) = _uiState.update { it.copy(comprobante = valor, errorMensaje = null) }
    fun alSeleccionarUnidad(valor: Maquinaria) = _uiState.update { it.copy(unidad = valor, errorMensaje = null) }
    fun alCambiarDescripcion(valor: String) = _uiState.update { it.copy(descripcion = valor, errorMensaje = null) }

    fun guardar(alertaHaptica: () -> Unit = {}) {
        val e = _uiState.value
        viewModelScope.launch {
            _uiState.update { it.copy(procesando = true, errorMensaje = null, camposFaltantes = false) }
            val resultado = registrarGasto(
                RegistrarGastoParams(
                    rubro = e.rubro,
                    montoUSD = e.monto.toDoubleOrNull(),
                    numeroComprobante = e.comprobante,
                    unidadId = e.unidad?.codigoInterno,
                    metodoPago = e.metodoPago,
                    descripcion = e.descripcion
                )
            )
            when (resultado) {
                // Tras guardar se limpia el formulario (sin arrastrar selecciones).
                is AppResult.Success -> _uiState.update {
                    it.copy(
                        procesando = false, rubro = null, monto = "", metodoPago = null, comprobante = "",
                        unidad = null, descripcion = "", guardados = it.guardados + 1
                    )
                }
                is AppResult.Error -> {
                    _uiState.update {
                        it.copy(
                            procesando = false,
                            errorMensaje = resultado.message,
                            camposFaltantes = resultado.message == AppMessage.MSG_24
                        )
                    }
                    alertaHaptica()
                }
            }
        }
    }
}
