package ec.silmay.app.presentation.despacho

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import ec.silmay.app.R
import ec.silmay.app.domain.model.MetodoCobro
import ec.silmay.app.domain.model.UnidadMedida
import ec.silmay.app.presentation.comun.Formatos
import ec.silmay.app.ui.componentes.BotonPrimario
import ec.silmay.app.ui.componentes.CampoCalculado
import ec.silmay.app.ui.componentes.CampoNumerico
import ec.silmay.app.ui.componentes.CampoSeleccion
import ec.silmay.app.ui.componentes.CampoTexto
import ec.silmay.app.ui.componentes.FilaInterruptor
import ec.silmay.app.ui.componentes.IconosSilmay
import ec.silmay.app.ui.componentes.IndicadorCarga
import ec.silmay.app.ui.componentes.MensajeEstado
import ec.silmay.app.ui.componentes.SelectorOpciones
import ec.silmay.app.ui.componentes.SilmayScaffold
import ec.silmay.app.ui.componentes.TarjetaSeccion
import ec.silmay.app.ui.componentes.TipoMensaje
import ec.silmay.app.ui.theme.DimensionesSilmay

/**
 * Registro de despacho (HU-03, HU-18): selecciones de catálogo sin preselección, valor
 * calculado por el sistema (cantidad × precio de catálogo) y descuento solo con motivo.
 * Aviso háptico ante errores (HU-03 CA2).
 */
@Composable
fun DespachoScreen(
    viewModel: DespachoViewModel,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier
) {
    val estado by viewModel.uiState.collectAsState()
    val haptica = LocalHapticFeedback.current
    val avisos = remember { SnackbarHostState() }
    val exito = stringResource(R.string.despacho_guardado_exitoso)
    val obligatorio = stringResource(R.string.msg_24)
    fun falta(vacio: Boolean) = obligatorio.takeIf { estado.camposFaltantes && vacio }

    LaunchedEffect(estado.guardados) {
        if (estado.guardados > 0) avisos.showSnackbar(exito)
    }

    SilmayScaffold(
        titulo = stringResource(R.string.despacho_titulo),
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
            if (estado.cargando || estado.procesando) IndicadorCarga()
            estado.errorMensaje?.let { MensajeEstado(it.texto, TipoMensaje.ERROR) }

            TarjetaSeccion {
                CampoSeleccion(
                    etiqueta = stringResource(R.string.despacho_material),
                    opciones = estado.materiales,
                    seleccionado = estado.material,
                    textoDe = { it.nombre },
                    onSeleccion = viewModel::alSeleccionarMaterial,
                    error = falta(estado.material == null)
                )
                SelectorOpciones(
                    etiqueta = stringResource(R.string.despacho_unidad),
                    opciones = UnidadMedida.entries,
                    seleccionado = estado.unidad,
                    textoDe = { stringResource(if (it == UnidadMedida.M3) R.string.unidad_m3 else R.string.unidad_viajes) },
                    onSeleccion = viewModel::alSeleccionarUnidad,
                    error = falta(estado.unidad == null)
                )
                if (estado.unidad != null) {
                    val viajes = estado.unidad == UnidadMedida.VIAJES
                    CampoNumerico(
                        etiqueta = stringResource(R.string.despacho_cantidad),
                        valor = estado.cantidad,
                        onCambio = viewModel::alCambiarCantidad,
                        decimales = if (viajes) 0 else 1,
                        paso = if (viajes) 1.0 else 0.5,
                        sufijo = stringResource(if (viajes) R.string.unidad_viajes else R.string.unidad_m3),
                        error = falta(estado.cantidad.isBlank())
                    )
                }
            }

            TarjetaSeccion {
                CampoSeleccion(
                    etiqueta = stringResource(R.string.despacho_cliente),
                    opciones = estado.clientes,
                    seleccionado = estado.cliente,
                    textoDe = { it.nombre },
                    onSeleccion = viewModel::alSeleccionarCliente,
                    error = falta(estado.cliente == null)
                )
                val sinPlaca = stringResource(R.string.despacho_sin_placa)
                CampoSeleccion(
                    etiqueta = stringResource(R.string.despacho_volqueta),
                    opciones = estado.volquetas,
                    seleccionado = estado.volqueta,
                    textoDe = { stringResource(R.string.despacho_volqueta_opcion, it.codigoInterno, it.placa ?: sinPlaca) },
                    onSeleccion = viewModel::alSeleccionarVolqueta,
                    error = falta(estado.volqueta == null)
                )
                val heredado = estado.lugarHeredado
                if (heredado != null) {
                    CampoCalculado(stringResource(R.string.despacho_lugar), heredado.nombre)
                } else {
                    CampoSeleccion(
                        etiqueta = stringResource(R.string.despacho_lugar),
                        opciones = estado.lugares,
                        seleccionado = estado.lugar,
                        textoDe = { it.nombre },
                        onSeleccion = viewModel::alSeleccionarLugar,
                        error = falta(estado.lugar == null)
                    )
                }
                SelectorOpciones(
                    etiqueta = stringResource(R.string.despacho_metodo_cobro),
                    opciones = MetodoCobro.entries,
                    seleccionado = estado.metodoCobro,
                    textoDe = {
                        stringResource(
                            when (it) {
                                MetodoCobro.EFECTIVO -> R.string.cobro_efectivo
                                MetodoCobro.TRANSFERENCIA -> R.string.cobro_transferencia
                                MetodoCobro.CREDITO -> R.string.cobro_credito
                            }
                        )
                    },
                    onSeleccion = viewModel::alSeleccionarMetodoCobro,
                    error = falta(estado.metodoCobro == null)
                )
            }

            // Valor calculado por el sistema (HU-18 CA5)
            TarjetaSeccion {
                estado.errorCotizacion?.let { MensajeEstado(it.texto, TipoMensaje.ADVERTENCIA) }
                estado.cotizacion?.let { c ->
                    CampoCalculado(stringResource(R.string.despacho_precio_unitario), Formatos.usd(c.precioUnitarioUSD.toDouble()))
                    CampoCalculado(stringResource(R.string.despacho_valor_catalogo), Formatos.usd(c.valorCatalogoUSD.toDouble()))
                }
                FilaInterruptor(
                    texto = stringResource(R.string.despacho_aplicar_descuento),
                    marcado = estado.aplicarDescuento,
                    onCambio = viewModel::alCambiarAplicarDescuento
                )
                if (estado.aplicarDescuento) {
                    CampoNumerico(
                        etiqueta = stringResource(R.string.despacho_descuento),
                        valor = estado.descuento,
                        onCambio = viewModel::alCambiarDescuento,
                        decimales = 2,
                        sufijo = stringResource(R.string.sufijo_usd)
                    )
                    CampoTexto(
                        etiqueta = stringResource(R.string.despacho_motivo_descuento),
                        valor = estado.motivoDescuento,
                        onCambio = viewModel::alCambiarMotivoDescuento,
                        unaLinea = false
                    )
                }
                estado.cotizacion?.let { c ->
                    CampoCalculado(stringResource(R.string.despacho_total), Formatos.usd(c.valorTotalUSD.toDouble()))
                }
            }

            BotonPrimario(
                texto = stringResource(R.string.despacho_btn_guardar),
                onClick = { viewModel.guardarDespacho { haptica.performHapticFeedback(HapticFeedbackType.LongPress) } },
                icono = IconosSilmay.Despacho,
                cargando = estado.procesando,
                habilitado = !estado.cargando
            )
        }
    }
}
