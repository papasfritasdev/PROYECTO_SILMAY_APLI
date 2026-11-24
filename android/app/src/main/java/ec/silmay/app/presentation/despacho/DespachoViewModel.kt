package ec.silmay.app.presentation.despacho

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import ec.silmay.app.domain.model.AppMessage
import ec.silmay.app.domain.model.AppResult
import ec.silmay.app.domain.model.ItemCatalogo
import ec.silmay.app.domain.model.Jornada
import ec.silmay.app.domain.model.Maquinaria
import ec.silmay.app.domain.model.MetodoCobro
import ec.silmay.app.domain.model.TipoCatalogo
import ec.silmay.app.domain.model.UnidadMedida
import ec.silmay.app.domain.repository.AuthRepository
import ec.silmay.app.domain.repository.CatalogoRepository
import ec.silmay.app.domain.repository.JornadaRepository
import ec.silmay.app.domain.usecase.CotizacionDespacho
import ec.silmay.app.domain.usecase.CotizadorDespacho
import ec.silmay.app.domain.usecase.RegistrarDespachoParams
import ec.silmay.app.domain.usecase.RegistrarDespachoUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DespachoUiState(
    val cargando: Boolean = true,
    val procesando: Boolean = false,
    val jornadaActiva: Jornada? = null,
    val materiales: List<ItemCatalogo> = emptyList(),
    val clientes: List<ItemCatalogo> = emptyList(),
    val volquetas: List<Maquinaria> = emptyList(),
    val lugares: List<ItemCatalogo> = emptyList(),
    // HU-18: todas las selecciones empiezan vacías.
    val material: ItemCatalogo? = null,
    val unidad: UnidadMedida? = null,
    val cantidad: String = "",
    val cliente: ItemCatalogo? = null,
    val volqueta: Maquinaria? = null,
    val metodoCobro: MetodoCobro? = null,
    val lugar: ItemCatalogo? = null,
    val aplicarDescuento: Boolean = false,
    val descuento: String = "",
    val motivoDescuento: String = "",
    /** Valores que calcula el sistema (vista previa). */
    val cotizacion: CotizacionDespacho? = null,
    /** Por qué no se puede calcular aún (p. ej. material sin precio, MSG-21). */
    val errorCotizacion: AppMessage? = null,
    val errorMensaje: AppMessage? = null,
    val camposFaltantes: Boolean = false,
    /** Se incrementa con cada despacho guardado (dispara el aviso en pantalla). */
    val guardados: Int = 0
) {
    val lugarHeredado: ItemCatalogo? get() = jornadaActiva?.let { j ->
        lugares.firstOrNull { it.id == j.lugarId } ?: ItemCatalogo(j.lugarId, j.lugarId)
    }
}

/**
 * ViewModel del despacho (HU-03, HU-18): sin preselecciones, valor calculado por el sistema
 * con el precio de catálogo y descuento solo con motivo.
 */
@HiltViewModel
class DespachoViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val catalogoRepository: CatalogoRepository,
    private val jornadaRepository: JornadaRepository,
    private val registrarDespachoUseCase: RegistrarDespachoUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow(DespachoUiState())
    val uiState: StateFlow<DespachoUiState> = _uiState.asStateFlow()

    init {
        cargarCatalogos()
    }

    fun cargarCatalogos() {
        viewModelScope.launch {
            _uiState.update { it.copy(cargando = true, errorMensaje = null) }
            val sesion = authRepository.obtenerSesionActual()
            if (sesion == null) {
                _uiState.update { it.copy(cargando = false, errorMensaje = AppMessage.MSG_18) }
                return@launch
            }
            val jornada = (jornadaRepository.obtenerJornadaAbierta(sesion.uid) as? AppResult.Success)?.data
            suspend fun items(tipo: TipoCatalogo) =
                (catalogoRepository.obtenerItems(tipo) as? AppResult.Success)?.data.orEmpty()
            val volquetas = (catalogoRepository.obtenerMaquinaria(soloOperativas = true) as? AppResult.Success)
                ?.data.orEmpty().filter { it.esVolqueta }
            _uiState.update {
                it.copy(
                    cargando = false,
                    jornadaActiva = jornada,
                    materiales = items(TipoCatalogo.MATERIALES),
                    clientes = items(TipoCatalogo.CLIENTES),
                    lugares = items(TipoCatalogo.LUGARES),
                    volquetas = volquetas
                )
            }
        }
    }

    fun alSeleccionarMaterial(item: ItemCatalogo) = actualizar { it.copy(material = item) }

    fun alSeleccionarUnidad(unidad: UnidadMedida) = actualizar { it.copy(unidad = unidad, cantidad = "") }

    fun alCambiarCantidad(valor: String) = actualizar { it.copy(cantidad = valor) }

    fun alSeleccionarCliente(item: ItemCatalogo) = actualizar { it.copy(cliente = item) }

    fun alSeleccionarVolqueta(item: Maquinaria) = actualizar { it.copy(volqueta = item) }

    fun alSeleccionarMetodoCobro(metodo: MetodoCobro) = actualizar { it.copy(metodoCobro = metodo) }

    fun alSeleccionarLugar(item: ItemCatalogo) = actualizar { it.copy(lugar = item) }

    fun alCambiarAplicarDescuento(valor: Boolean) =
        actualizar { it.copy(aplicarDescuento = valor, descuento = "", motivoDescuento = "") }

    fun alCambiarDescuento(valor: String) = actualizar { it.copy(descuento = valor) }

    fun alCambiarMotivoDescuento(valor: String) = actualizar { it.copy(motivoDescuento = valor) }

    fun limpiarMensaje() = _uiState.update { it.copy(errorMensaje = null, camposFaltantes = false) }

    /** Aplica un cambio del formulario y recalcula la vista previa del valor. */
    private fun actualizar(cambio: (DespachoUiState) -> DespachoUiState) =
        _uiState.update { recotizar(cambio(it).copy(errorMensaje = null)) }

    private fun recotizar(estado: DespachoUiState): DespachoUiState {
        val material = estado.material
        val unidad = estado.unidad
        val cantidad = estado.cantidad.toDoubleOrNull()
        if (material == null || unidad == null || cantidad == null || cantidad <= 0.0) {
            // Sin datos suficientes solo se informa la falta de precio (útil al elegir material).
            val sinPrecio = material != null && unidad != null && material.precioPara(unidad) == null
            return estado.copy(cotizacion = null, errorCotizacion = if (sinPrecio) AppMessage.MSG_21 else null)
        }
        val descuento = if (estado.aplicarDescuento) estado.descuento.toDoubleOrNull() ?: 0.0 else 0.0
        return when (val r = CotizadorDespacho.calcular(material, unidad, cantidad, descuento)) {
            is AppResult.Success -> estado.copy(cotizacion = r.data, errorCotizacion = null)
            is AppResult.Error -> estado.copy(cotizacion = null, errorCotizacion = r.message)
        }
    }

    fun guardarDespacho(alertaHaptica: () -> Unit = {}) {
        val estado = _uiState.value
        val lugarId = estado.lugarHeredado?.id ?: estado.lugar?.id
        val cantidad = estado.cantidad.toDoubleOrNull()
        if (estado.material == null || estado.unidad == null || cantidad == null || estado.cliente == null ||
            estado.volqueta == null || estado.metodoCobro == null || lugarId == null
        ) {
            _uiState.update { it.copy(errorMensaje = AppMessage.MSG_24, camposFaltantes = true) }
            alertaHaptica()
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(procesando = true, errorMensaje = null, camposFaltantes = false) }
            val params = RegistrarDespachoParams(
                materialId = estado.material.id,
                unidadMedida = estado.unidad,
                cantidad = cantidad,
                clienteId = estado.cliente.id,
                volquetaId = estado.volqueta.codigoInterno,
                metodoCobro = estado.metodoCobro,
                lugarId = lugarId,
                descuentoUSD = if (estado.aplicarDescuento) estado.descuento.toDoubleOrNull() ?: 0.0 else 0.0,
                motivoDescuento = estado.motivoDescuento.takeIf { estado.aplicarDescuento }
            )
            when (val resultado = registrarDespachoUseCase(params)) {
                // HU-18: tras guardar se limpia todo (sin arrastrar selecciones al siguiente
                // despacho), salvo el frente, que es el del turno.
                is AppResult.Success -> _uiState.update {
                    DespachoUiState(
                        cargando = false,
                        jornadaActiva = it.jornadaActiva,
                        materiales = it.materiales,
                        clientes = it.clientes,
                        volquetas = it.volquetas,
                        lugares = it.lugares,
                        lugar = it.lugar,
                        guardados = it.guardados + 1
                    )
                }
                is AppResult.Error -> {
                    // CA3: los datos digitados se conservan para reintentar.
                    _uiState.update { it.copy(procesando = false, errorMensaje = resultado.message) }
                    alertaHaptica()
                }
            }
        }
    }
}
