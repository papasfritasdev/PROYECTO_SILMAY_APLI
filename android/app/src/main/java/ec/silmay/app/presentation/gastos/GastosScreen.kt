package ec.silmay.app.presentation.gastos

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.unit.dp
import ec.silmay.app.R
import ec.silmay.app.domain.model.Gasto
import ec.silmay.app.domain.model.MetodoCobro
import ec.silmay.app.domain.model.RubroGasto
import ec.silmay.app.presentation.comun.Formatos
import ec.silmay.app.ui.componentes.BotonPrimario
import ec.silmay.app.ui.componentes.CampoNumerico
import ec.silmay.app.ui.componentes.CampoSeleccion
import ec.silmay.app.ui.componentes.CampoTexto
import ec.silmay.app.ui.componentes.EstadoRegistro
import ec.silmay.app.ui.componentes.EtiquetaEstado
import ec.silmay.app.ui.componentes.IconosSilmay
import ec.silmay.app.ui.componentes.IndicadorCarga
import ec.silmay.app.ui.componentes.MensajeEstado
import ec.silmay.app.ui.componentes.SelectorOpciones
import ec.silmay.app.ui.componentes.SilmayScaffold
import ec.silmay.app.ui.componentes.TarjetaSeccion
import ec.silmay.app.ui.componentes.TipoMensaje
import ec.silmay.app.ui.theme.DimensionesSilmay
import ec.silmay.app.ui.theme.EstilosSilmay
import ec.silmay.app.ui.theme.PaletaSilmay

/**
 * Gastos del día (HU-06): totalizador en vivo (CA3), formulario sin preselecciones con
 * comprobante y método de pago, y la lista del día con su estado de sincronización.
 */
@Composable
fun GastosScreen(
    viewModel: GastosViewModel,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier
) {
    val e by viewModel.uiState.collectAsState()
    val haptica = LocalHapticFeedback.current
    val avisos = remember { SnackbarHostState() }
    val exito = stringResource(R.string.gastos_guardado)
    val obligatorio = stringResource(R.string.msg_24)
    fun falta(vacio: Boolean) = obligatorio.takeIf { e.camposFaltantes && vacio }

    LaunchedEffect(e.guardados) { if (e.guardados > 0) avisos.showSnackbar(exito) }

    SilmayScaffold(
        titulo = stringResource(R.string.gastos_titulo),
        onVolver = onVolver,
        snackbarHost = { SnackbarHost(avisos) },
        modifier = modifier.fillMaxSize()
    ) { relleno ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(relleno)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(DimensionesSilmay.MargenPantalla),
            verticalArrangement = Arrangement.spacedBy(DimensionesSilmay.EspacioCampos)
        ) {
            if (e.cargando || e.procesando) IndicadorCarga()

            // CA3: totalizador del día
            TarjetaSeccion {
                Text(stringResource(R.string.gastos_total_hoy), style = MaterialTheme.typography.titleSmall, color = PaletaSilmay.Pizarra600)
                Text(Formatos.usd(e.resumen.total.toDouble()), style = EstilosSilmay.Cifra, color = PaletaSilmay.Basalto900)
                e.resumen.porMetodo.forEach { (metodo, monto) ->
                    Text(
                        stringResource(R.string.gastos_por_metodo, textoMetodo(metodo), Formatos.usd(monto.toDouble())),
                        style = MaterialTheme.typography.bodyMedium,
                        color = PaletaSilmay.Pizarra600
                    )
                }
            }

            e.errorMensaje?.let { MensajeEstado(it.texto, TipoMensaje.ERROR) }

            TarjetaSeccion(titulo = stringResource(R.string.gastos_nuevo)) {
                SelectorOpciones(
                    etiqueta = stringResource(R.string.gastos_rubro),
                    opciones = RubroGasto.entries,
                    seleccionado = e.rubro,
                    textoDe = { textoRubro(it) },
                    onSeleccion = viewModel::alSeleccionarRubro,
                    error = falta(e.rubro == null)
                )
                CampoNumerico(
                    etiqueta = stringResource(R.string.gastos_monto),
                    valor = e.monto,
                    onCambio = viewModel::alCambiarMonto,
                    decimales = 2,
                    sufijo = stringResource(R.string.sufijo_usd)
                )
                SelectorOpciones(
                    etiqueta = stringResource(R.string.gastos_metodo_pago),
                    opciones = MetodoCobro.entries,
                    seleccionado = e.metodoPago,
                    textoDe = { textoMetodo(it) },
                    onSeleccion = viewModel::alSeleccionarMetodo,
                    error = falta(e.metodoPago == null)
                )
                CampoTexto(
                    etiqueta = stringResource(R.string.gastos_comprobante),
                    valor = e.comprobante,
                    onCambio = viewModel::alCambiarComprobante,
                    ayuda = stringResource(R.string.gastos_comprobante_ayuda),
                    error = falta(e.comprobante.isBlank())
                )
                CampoSeleccion(
                    etiqueta = stringResource(R.string.gastos_unidad),
                    opciones = e.unidades,
                    seleccionado = e.unidad,
                    textoDe = { "${it.codigoInterno} · ${it.marca} ${it.modelo}" },
                    onSeleccion = viewModel::alSeleccionarUnidad,
                    error = falta(e.unidad == null)
                )
                CampoTexto(
                    etiqueta = stringResource(R.string.gastos_descripcion),
                    valor = e.descripcion,
                    onCambio = viewModel::alCambiarDescripcion,
                    ayuda = stringResource(R.string.gastos_descripcion_otros),
                    error = falta(e.rubro == RubroGasto.OTROS && e.descripcion.isBlank()),
                    unaLinea = false
                )
                BotonPrimario(
                    texto = stringResource(R.string.gastos_btn_guardar),
                    onClick = { viewModel.guardar { haptica.performHapticFeedback(HapticFeedbackType.LongPress) } },
                    icono = IconosSilmay.Gastos,
                    cargando = e.procesando,
                    habilitado = !e.cargando
                )
            }

            Text(
                stringResource(R.string.gastos_lista_titulo),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() }
            )
            if (e.gastosHoy.isEmpty()) {
                Text(stringResource(R.string.gastos_sin_registros), style = MaterialTheme.typography.bodyMedium, color = PaletaSilmay.Pizarra600)
            }
            e.gastosHoy.forEach { FilaGasto(it) }
        }
    }
}

@Composable
private fun FilaGasto(gasto: Gasto) {
    TarjetaSeccion {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(painterResource(IconosSilmay.Gastos), contentDescription = null, tint = PaletaSilmay.Pizarra600, modifier = Modifier.size(DimensionesSilmay.Icono))
            Column(Modifier.weight(1f)) {
                Text("${textoRubro(gasto.rubro)} · ${Formatos.usd(gasto.montoUSD)}", style = MaterialTheme.typography.titleSmall)
                Text(
                    stringResource(R.string.gastos_item, Formatos.hora(gasto.fechaHoraMillis), textoMetodo(gasto.metodoPago), gasto.numeroComprobante),
                    style = MaterialTheme.typography.bodySmall,
                    color = PaletaSilmay.Pizarra600
                )
            }
        }
        EtiquetaEstado(if (gasto.pendienteSincronizacion) EstadoRegistro.PENDIENTE else EstadoRegistro.SINCRONIZADO)
    }
}

@Composable
internal fun textoRubro(rubro: RubroGasto): String = stringResource(
    when (rubro) {
        RubroGasto.COMBUSTIBLE -> R.string.rubro_combustible
        RubroGasto.VIATICOS -> R.string.rubro_viaticos
        RubroGasto.REPUESTOS -> R.string.rubro_repuestos
        RubroGasto.OTROS -> R.string.rubro_otros
    }
)

@Composable
internal fun textoMetodo(metodo: MetodoCobro): String = stringResource(
    when (metodo) {
        MetodoCobro.EFECTIVO -> R.string.cobro_efectivo
        MetodoCobro.TRANSFERENCIA -> R.string.cobro_transferencia
        MetodoCobro.CREDITO -> R.string.cobro_credito
    }
)
