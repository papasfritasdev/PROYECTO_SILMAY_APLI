package ec.silmay.app.presentation.jornada

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import ec.silmay.app.domain.model.AppMessage
import ec.silmay.app.domain.model.AppResult
import ec.silmay.app.domain.model.ItemCatalogo
import ec.silmay.app.domain.model.Jornada
import ec.silmay.app.domain.model.Maquinaria
import ec.silmay.app.domain.model.SeveridadFalla
import ec.silmay.app.domain.model.TipoCatalogo
import ec.silmay.app.domain.repository.AuthRepository
import ec.silmay.app.domain.repository.CatalogoRepository
import ec.silmay.app.domain.repository.JornadaRepository
import ec.silmay.app.domain.usecase.CerrarJornadaParams
import ec.silmay.app.domain.usecase.CerrarJornadaUseCase
import ec.silmay.app.domain.usecase.IniciarJornadaParams
import ec.silmay.app.domain.usecase.IniciarJornadaUseCase
import ec.silmay.app.domain.usecase.ObtenerHorometroReferenciaUseCase
import ec.silmay.app.domain.usecase.PausarJornadaParams
import ec.silmay.app.domain.usecase.PausarJornadaUseCase
import ec.silmay.app.domain.usecase.ReanudarJornadaUseCase
import ec.silmay.app.domain.usecase.ReglasPausa
import ec.silmay.app.domain.usecase.ResumenCierre
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class JornadaUiState(
    val cargando: Boolean = true,
    val procesando: Boolean = false,
    val jornadaActiva: Jornada? = null,
    val maquinas: List<Maquinaria> = emptyList(),
    val lugares: List<ItemCatalogo> = emptyList(),
    val motivos: List<ItemCatalogo> = emptyList(),
    // Apertura (HU-18 CA1): sin preselección; el horómetro lo propone el sistema.
    val maquinaSeleccionada: Maquinaria? = null,
    val lugarSeleccionado: ItemCatalogo? = null,
    val horometroReferencia: Double? = null,
    val declararOtroHorometro: Boolean = false,
    val horometroDeclarado: String = "",
    val motivoAjuste: String = "",
    // Pausas (HU-05, HU-18)
    val mostrarDialogoPausa: Boolean = false,
    val motivoPausa: ItemCatalogo? = null,
    val severidadPausa: SeveridadFalla? = null,
    val descripcionPausa: String = "",
    // Cierre: el resumen calculado se confirma antes de sellar.
    val horometroFinal: String = "",
    val observaciones: String = "",
    val resumenCierre: ResumenCierre? = null,
    /** DEF-02: justificación si el motor marcó más horas que la jornada. */
    val motivoExceso: String = "",
    val errorMensaje: AppMessage? = null,
    val camposFaltantes: Boolean = false
) {
    val pausaEsFalla: Boolean get() = motivoPausa?.let(ReglasPausa::esFalla) ?: false

    fun nombreLugar(id: String): String = lugares.firstOrNull { it.id == id }?.nombre ?: id
    fun nombreMotivo(id: String): String = motivos.firstOrNull { it.id == id }?.nombre ?: id
}

/**
 * ViewModel de la jornada (HU-04, HU-05, HU-18): apertura sin datos digitados libremente,
 * pausas con hora del sistema persistidas al instante y cierre en dos pasos (revisar el
 * cálculo del sistema y luego sellar).
 */
@HiltViewModel
class JornadaViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val catalogoRepository: CatalogoRepository,
    private val jornadaRepository: JornadaRepository,
    private val obtenerHorometroReferencia: ObtenerHorometroReferenciaUseCase,
    private val iniciarJornadaUseCase: IniciarJornadaUseCase,
    private val pausarJornadaUseCase: PausarJornadaUseCase,
    private val reanudarJornadaUseCase: ReanudarJornadaUseCase,
    private val cerrarJornadaUseCase: CerrarJornadaUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow(JornadaUiState())
    val uiState: StateFlow<JornadaUiState> = _uiState.asStateFlow()

    init {
        cargarDatos()
    }

    fun cargarDatos() {
        viewModelScope.launch {
            _uiState.update { it.copy(cargando = true, errorMensaje = null) }
            val sesion = authRepository.obtenerSesionActual()
            if (sesion == null) {
                _uiState.update { it.copy(cargando = false, errorMensaje = AppMessage.MSG_18) }
                return@launch
            }
            val abierta = (jornadaRepository.obtenerJornadaAbierta(sesion.uid) as? AppResult.Success)?.data
            val maquinas = (catalogoRepository.obtenerMaquinaria(soloOperativas = true) as? AppResult.Success)
                ?.data.orEmpty().filterNot { it.esVolqueta }
            val lugares = (catalogoRepository.obtenerItems(TipoCatalogo.LUGARES) as? AppResult.Success)?.data.orEmpty()
            val motivos = (catalogoRepository.obtenerItems(TipoCatalogo.MOTIVOS) as? AppResult.Success)?.data.orEmpty()
            _uiState.update {
                it.copy(cargando = false, jornadaActiva = abierta, maquinas = maquinas, lugares = lugares, motivos = motivos)
            }
        }
    }

    // ---------------------------------------------------------------- apertura

    fun alSeleccionarMaquina(maquina: Maquinaria) {
        _uiState.update {
            it.copy(
                maquinaSeleccionada = maquina, horometroReferencia = null,
                declararOtroHorometro = false, horometroDeclarado = "", motivoAjuste = "", errorMensaje = null
            )
        }
        viewModelScope.launch {
            val uid = authRepository.obtenerSesionActual()?.uid ?: return@launch
            val referencia = obtenerHorometroReferencia(uid, maquina.codigoInterno)
            _uiState.update { if (it.maquinaSeleccionada == maquina) it.copy(horometroReferencia = referencia) else it }
        }
    }

    // Al corregir el formulario se retira la banda de error; los campos aún vacíos conservan
    // su marca individual (camposFaltantes) hasta el siguiente intento.
    fun alSeleccionarLugar(lugar: ItemCatalogo) =
        _uiState.update { it.copy(lugarSeleccionado = lugar, errorMensaje = null) }

    fun alCambiarDeclararOtroHorometro(valor: Boolean) = _uiState.update {
        it.copy(declararOtroHorometro = valor, horometroDeclarado = "", motivoAjuste = "", errorMensaje = null)
    }

    fun alCambiarHorometroDeclarado(valor: String) =
        _uiState.update { it.copy(horometroDeclarado = valor, errorMensaje = null) }

    fun alCambiarMotivoAjuste(valor: String) = _uiState.update { it.copy(motivoAjuste = valor, errorMensaje = null) }

    fun iniciarJornada() {
        val estado = _uiState.value
        val maquina = estado.maquinaSeleccionada
        val lugar = estado.lugarSeleccionado
        val declarado = if (estado.declararOtroHorometro) estado.horometroDeclarado.toDoubleOrNull() else null
        if (maquina == null || lugar == null || (estado.declararOtroHorometro && declarado == null)) {
            _uiState.update { it.copy(errorMensaje = AppMessage.MSG_24, camposFaltantes = true) }
            return
        }
        ejecutar {
            iniciarJornadaUseCase(
                IniciarJornadaParams(maquina.codigoInterno, lugar.id, declarado, estado.motivoAjuste)
            )
        }
    }

    // ---------------------------------------------------------------- pausas

    fun abrirDialogoPausa() = _uiState.update {
        it.copy(mostrarDialogoPausa = true, motivoPausa = null, severidadPausa = null, descripcionPausa = "", errorMensaje = null)
    }

    fun cerrarDialogoPausa() = _uiState.update { it.copy(mostrarDialogoPausa = false) }

    fun alSeleccionarMotivoPausa(motivo: ItemCatalogo) =
        _uiState.update { it.copy(motivoPausa = motivo, errorMensaje = null) }

    fun alSeleccionarSeveridad(severidad: SeveridadFalla) =
        _uiState.update { it.copy(severidadPausa = severidad, errorMensaje = null) }

    fun alCambiarDescripcionPausa(valor: String) = _uiState.update { it.copy(descripcionPausa = valor, errorMensaje = null) }

    fun confirmarPausa() {
        val estado = _uiState.value
        val jornada = estado.jornadaActiva ?: return
        val motivo = estado.motivoPausa ?: run {
            _uiState.update { it.copy(errorMensaje = AppMessage.MSG_24, camposFaltantes = true) }
            return
        }
        ejecutar(alExito = { it.copy(mostrarDialogoPausa = false) }) {
            pausarJornadaUseCase(
                PausarJornadaParams(jornada.uuid, motivo, estado.severidadPausa, estado.descripcionPausa)
            )
        }
    }

    fun reanudar() {
        val jornada = _uiState.value.jornadaActiva ?: return
        ejecutar { reanudarJornadaUseCase(jornada.uuid) }
    }

    // ---------------------------------------------------------------- cierre

    fun alCambiarHorometroFinal(valor: String) = _uiState.update { it.copy(horometroFinal = valor, errorMensaje = null) }

    fun alCambiarObservaciones(valor: String) = _uiState.update { it.copy(observaciones = valor, errorMensaje = null) }

    fun alCambiarMotivoExceso(valor: String) = _uiState.update { it.copy(motivoExceso = valor, errorMensaje = null) }

    private fun parametrosCierre(): CerrarJornadaParams? {
        val estado = _uiState.value
        val jornada = estado.jornadaActiva ?: return null
        val horometro = estado.horometroFinal.toDoubleOrNull() ?: return null
        return CerrarJornadaParams(jornada.uuid, horometro, estado.observaciones, estado.motivoExceso)
    }

    /** Paso 1: el sistema calcula el cierre y lo muestra para confirmar. */
    fun revisarCierre() {
        val params = parametrosCierre() ?: run {
            _uiState.update { it.copy(errorMensaje = AppMessage.MSG_24, camposFaltantes = true) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(procesando = true, errorMensaje = null) }
            when (val resultado = cerrarJornadaUseCase.previsualizar(params)) {
                is AppResult.Success -> _uiState.update { it.copy(procesando = false, resumenCierre = resultado.data) }
                is AppResult.Error -> _uiState.update { it.copy(procesando = false, errorMensaje = resultado.message) }
            }
        }
    }

    fun cancelarCierre() = _uiState.update { it.copy(resumenCierre = null, motivoExceso = "", errorMensaje = null) }

    /** Paso 2: sellar. La hora de salida se toma de nuevo al confirmar. */
    fun confirmarCierre(onExito: () -> Unit) {
        val params = parametrosCierre() ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(procesando = true, errorMensaje = null) }
            when (val resultado = cerrarJornadaUseCase(params)) {
                is AppResult.Success -> {
                    _uiState.update {
                        it.copy(
                            procesando = false, resumenCierre = null, jornadaActiva = null,
                            horometroFinal = "", observaciones = "", motivoExceso = ""
                        )
                    }
                    onExito()
                }
                // MSG-37 se corrige en el mismo diálogo (falta el motivo del exceso).
                is AppResult.Error -> _uiState.update {
                    val mantenerDialogo = resultado.message == AppMessage.MSG_37
                    it.copy(
                        procesando = false,
                        resumenCierre = it.resumenCierre.takeIf { mantenerDialogo },
                        errorMensaje = resultado.message
                    )
                }
            }
        }
    }

    fun limpiarMensaje() = _uiState.update { it.copy(errorMensaje = null, camposFaltantes = false) }

    /** Ejecuta una operación que devuelve la jornada actualizada (abrir, pausar, reanudar). */
    private fun ejecutar(
        alExito: (JornadaUiState) -> JornadaUiState = { it },
        operacion: suspend () -> AppResult<Jornada>
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(procesando = true, errorMensaje = null, camposFaltantes = false) }
            when (val resultado = operacion()) {
                is AppResult.Success -> _uiState.update {
                    alExito(it.copy(procesando = false, jornadaActiva = resultado.data))
                }
                is AppResult.Error -> _uiState.update { it.copy(procesando = false, errorMensaje = resultado.message) }
            }
        }
    }
}
