package ec.silmay.app.presentation.registros

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ec.silmay.app.R
import ec.silmay.app.domain.model.ColeccionOperativa
import ec.silmay.app.domain.model.EntradaRegistro
import ec.silmay.app.domain.model.EstadoEnvio
import ec.silmay.app.domain.model.RegistroPropio
import ec.silmay.app.domain.model.RegistroRechazado
import ec.silmay.app.domain.model.RubroGasto
import ec.silmay.app.domain.model.UnidadMedida
import ec.silmay.app.domain.usecase.ConsultarMisRegistrosUseCase
import ec.silmay.app.presentation.comun.Formatos
import ec.silmay.app.presentation.gastos.textoRubro
import ec.silmay.app.ui.componentes.BotonSecundario
import ec.silmay.app.ui.componentes.DialogoConfirmacion
import ec.silmay.app.ui.componentes.EstadoRegistro
import ec.silmay.app.ui.componentes.EstadoVacio
import ec.silmay.app.ui.componentes.EtiquetaEstado
import ec.silmay.app.ui.componentes.IconosSilmay
import ec.silmay.app.ui.componentes.IndicadorCarga
import ec.silmay.app.ui.componentes.MensajeEstado
import ec.silmay.app.ui.componentes.SelectorOpciones
import ec.silmay.app.ui.componentes.SilmayScaffold
import ec.silmay.app.ui.componentes.TipoMensaje
import ec.silmay.app.ui.theme.DimensionesSilmay
import ec.silmay.app.ui.theme.PaletaSilmay
import java.time.LocalDate

private val EstadoEnvio.etiqueta: EstadoRegistro
    get() = when (this) {
        EstadoEnvio.PENDIENTE -> EstadoRegistro.PENDIENTE
        EstadoEnvio.SINCRONIZADO -> EstadoRegistro.SINCRONIZADO
        EstadoEnvio.RECHAZADO -> EstadoRegistro.RECHAZADO
    }

private val ColeccionOperativa.icono: Int
    get() = when (this) {
        ColeccionOperativa.JORNADAS -> IconosSilmay.Maquinaria
        ColeccionOperativa.DESPACHOS -> IconosSilmay.Despacho
        ColeccionOperativa.GASTOS -> IconosSilmay.Gastos
        ColeccionOperativa.CIERRES_CAJA -> IconosSilmay.Caja
    }

private val ColeccionOperativa.nombre: Int
    get() = when (this) {
        ColeccionOperativa.JORNADAS -> R.string.registros_tipo_jornada
        ColeccionOperativa.DESPACHOS -> R.string.registros_tipo_despacho
        ColeccionOperativa.GASTOS -> R.string.registros_tipo_gasto
        ColeccionOperativa.CIERRES_CAJA -> R.string.registros_tipo_cierre
    }

/** Filtros: todos o un estado concreto. */
private enum class Filtro(val estado: EstadoEnvio?) { TODOS(null), PENDIENTES(EstadoEnvio.PENDIENTE), RECHAZADOS(EstadoEnvio.RECHAZADO), ENVIADOS(EstadoEnvio.SINCRONIZADO) }

/**
 * "Mis registros" (HU-20, HU-08 CA3): lo capturado en este equipo en los últimos días con
 * su estado de envío. Los rechazados se explican y, ya revisados, se pueden quitar de la lista.
 */
@Composable
fun MisRegistrosScreen(
    viewModel: MisRegistrosViewModel,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier
) {
    val e by viewModel.uiState.collectAsState()

    SilmayScaffold(
        titulo = stringResource(R.string.registros_titulo),
        onVolver = onVolver,
        modifier = modifier.fillMaxSize()
    ) { relleno ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(relleno),
            contentPadding = PaddingValues(DimensionesSilmay.MargenPantalla),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(
                    stringResource(R.string.registros_alcance, ConsultarMisRegistrosUseCase.DIAS),
                    style = MaterialTheme.typography.bodyMedium,
                    color = PaletaSilmay.Pizarra600
                )
            }
            item {
                val conteo = e.conteo
                SelectorOpciones(
                    etiqueta = stringResource(R.string.registros_filtro),
                    opciones = Filtro.entries,
                    seleccionado = Filtro.entries.first { it.estado == e.filtro },
                    textoDe = { f ->
                        when (f) {
                            Filtro.TODOS -> stringResource(R.string.registros_filtro_todos, e.entradas.size)
                            Filtro.PENDIENTES -> stringResource(R.string.registros_filtro_pendientes, conteo.getValue(EstadoEnvio.PENDIENTE))
                            Filtro.RECHAZADOS -> stringResource(R.string.registros_filtro_rechazados, conteo.getValue(EstadoEnvio.RECHAZADO))
                            Filtro.ENVIADOS -> stringResource(R.string.registros_filtro_enviados, conteo.getValue(EstadoEnvio.SINCRONIZADO))
                        }
                    },
                    onSeleccion = { viewModel.filtrar(it.estado) }
                )
            }
            if (e.cargando) item { IndicadorCarga() }
            e.error?.let { item { MensajeEstado(it.texto, TipoMensaje.ERROR) } }
            if (!e.cargando && e.visibles.isEmpty()) {
                item {
                    EstadoVacio(
                        icono = IconosSilmay.Registros,
                        titulo = stringResource(R.string.registros_vacio_titulo),
                        mensaje = stringResource(R.string.registros_vacio_mensaje)
                    )
                }
            }
            if (e.conteo.getValue(EstadoEnvio.PENDIENTE) > 0) {
                item {
                    BotonSecundario(
                        texto = stringResource(R.string.registros_enviar_ahora),
                        onClick = viewModel::sincronizar,
                        icono = IconosSilmay.Enviando
                    )
                }
            }
            items(e.visibles, key = { clave(it) }) { entrada ->
                when (entrada) {
                    is EntradaRegistro.Guardado -> TarjetaRegistro(entrada.registro, entrada.estado, entrada.rechazo, viewModel::pedirDescartar)
                    is EntradaRegistro.RechazoSinDatos -> TarjetaRechazoSinDatos(entrada.rechazo, viewModel::pedirDescartar)
                }
            }
        }
    }

    e.rechazoADescartar?.let {
        DialogoConfirmacion(
            titulo = stringResource(R.string.registros_descartar_titulo),
            textoConfirmar = stringResource(R.string.registros_descartar_confirmar),
            onConfirmar = viewModel::confirmarDescartar,
            onCancelar = viewModel::cancelarDescartar,
            irreversible = false
        ) {
            Text(stringResource(R.string.registros_descartar_mensaje), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

private fun clave(e: EntradaRegistro): String = when (e) {
    is EntradaRegistro.Guardado -> "g-" + e.registro.uuid
    is EntradaRegistro.RechazoSinDatos -> "r-" + e.rechazo.uuid + "-" + e.rechazo.revision
}

@Composable
private fun Marco(estado: EstadoEnvio, contenido: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(DimensionesSilmay.RadioControl),
        color = PaletaSilmay.Blanco,
        border = BorderStroke(
            if (estado == EstadoEnvio.RECHAZADO) 2.dp else DimensionesSilmay.BordeCampo,
            if (estado == EstadoEnvio.RECHAZADO) estado.etiqueta.colores.contenido else PaletaSilmay.Piedra300
        )
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { contenido() }
    }
}

@Composable
private fun Encabezado(tipo: ColeccionOperativa, titulo: String, fechaMillis: Long, estado: EstadoEnvio) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(painterResource(tipo.icono), contentDescription = null, tint = PaletaSilmay.Basalto900, modifier = Modifier.size(28.dp))
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(tipo.nombre) + " · " + titulo,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                Formatos.fecha(fechaMillis) + " " + Formatos.hora(fechaMillis),
                style = MaterialTheme.typography.bodyMedium,
                color = PaletaSilmay.Pizarra600
            )
        }
    }
    EtiquetaEstado(estado.etiqueta)
}

@Composable
private fun TarjetaRegistro(
    r: RegistroPropio,
    estado: EstadoEnvio,
    rechazo: RegistroRechazado?,
    onDescartar: (RegistroRechazado) -> Unit
) {
    Marco(estado) {
        Encabezado(r.tipo, titulo(r), r.fechaMillis, estado)
        detalle(r)?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
        if (rechazo != null) Rechazo(rechazo, onDescartar)
    }
}

@Composable
private fun TarjetaRechazoSinDatos(rechazo: RegistroRechazado, onDescartar: (RegistroRechazado) -> Unit) {
    val tipo = ColeccionOperativa.desdeValor(rechazo.coleccion) ?: ColeccionOperativa.JORNADAS
    Marco(EstadoEnvio.RECHAZADO) {
        Encabezado(tipo, rechazo.uuid.take(8).uppercase(), rechazo.detectadoEnMillis, EstadoEnvio.RECHAZADO)
        Rechazo(rechazo, onDescartar)
    }
}

@Composable
private fun Rechazo(rechazo: RegistroRechazado, onDescartar: (RegistroRechazado) -> Unit) {
    MensajeEstado(
        stringResource(if (rechazo.esActualizacion) R.string.registros_rechazo_actualizacion else R.string.registros_rechazo_alta),
        TipoMensaje.ERROR
    )
    BotonSecundario(texto = stringResource(R.string.registros_descartar), onClick = { onDescartar(rechazo) })
}

@Composable
private fun titulo(r: RegistroPropio): String = when (r.tipo) {
    ColeccionOperativa.GASTOS -> textoRubro(RubroGasto.desdeValor(r.etiqueta))
    // El cierre se identifica por su día operativo (AAAA-MM-DD).
    ColeccionOperativa.CIERRES_CAJA -> runCatching {
        Formatos.fecha(LocalDate.parse(r.etiqueta).atStartOfDay(Formatos.ZONA_OFICIAL).toInstant().toEpochMilli())
    }.getOrDefault(r.etiqueta)
    else -> r.etiqueta
}

@Composable
private fun detalle(r: RegistroPropio): String? = when (r.tipo) {
    ColeccionOperativa.JORNADAS ->
        if (r.abierta) stringResource(R.string.registros_jornada_abierta)
        else r.horas?.let { stringResource(R.string.registros_jornada_horas, Formatos.unDecimal(it)) }
    ColeccionOperativa.DESPACHOS -> {
        val unidad = stringResource(if (r.unidad == UnidadMedida.VIAJES) R.string.unidad_viajes else R.string.unidad_m3)
        val cantidad = r.cantidad?.let { Formatos.unDecimal(it) + " " + unidad }
        listOfNotNull(cantidad, r.montoUSD?.let(Formatos::usd)).joinToString(" · ").ifEmpty { null }
    }
    ColeccionOperativa.GASTOS -> r.montoUSD?.let(Formatos::usd)
    ColeccionOperativa.CIERRES_CAJA -> r.montoUSD?.let { stringResource(R.string.registros_cierre_diferencia, Formatos.usd(it)) }
}
