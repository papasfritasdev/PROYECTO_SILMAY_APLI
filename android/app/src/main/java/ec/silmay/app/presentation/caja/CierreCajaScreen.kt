package ec.silmay.app.presentation.caja

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ec.silmay.app.R
import ec.silmay.app.domain.model.CierreCaja
import ec.silmay.app.domain.model.ResumenCaja
import ec.silmay.app.presentation.comun.Formatos
import ec.silmay.app.ui.componentes.BotonPrimario
import ec.silmay.app.ui.componentes.CampoCalculado
import ec.silmay.app.ui.componentes.CampoNumerico
import ec.silmay.app.ui.componentes.CampoTexto
import ec.silmay.app.ui.componentes.DialogoConfirmacion
import ec.silmay.app.ui.componentes.IconosSilmay
import ec.silmay.app.ui.componentes.IndicadorCarga
import ec.silmay.app.ui.componentes.MensajeEstado
import ec.silmay.app.ui.componentes.SilmayScaffold
import ec.silmay.app.ui.componentes.TarjetaSeccion
import ec.silmay.app.ui.componentes.TipoMensaje
import ec.silmay.app.ui.theme.DimensionesSilmay
import ec.silmay.app.ui.theme.PaletaSilmay
import java.math.BigDecimal

private fun usd(v: BigDecimal) = Formatos.usd(v.toDouble())

/**
 * Cierre de caja diario (HU-19): lo registrado lo totaliza el sistema; el operador solo
 * declara el efectivo contado (y lo entregado). La diferencia se calcula en vivo y, si
 * existe, exige motivo. El cierre es irreversible y bloquea nuevos movimientos del día.
 */
@Composable
fun CierreCajaScreen(
    viewModel: CierreCajaViewModel,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier
) {
    val e by viewModel.uiState.collectAsState()
    val estado = e.estado

    SilmayScaffold(
        titulo = stringResource(R.string.caja_titulo),
        onVolver = onVolver,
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
            e.errorMensaje?.let { MensajeEstado(it.texto, TipoMensaje.ERROR) }
            if (estado == null) return@Column

            Text(
                stringResource(R.string.caja_fecha, Formatos.fecha(java.time.LocalDate.parse(estado.resumen.fecha).atStartOfDay(Formatos.ZONA_OFICIAL).toInstant().toEpochMilli())),
                style = MaterialTheme.typography.titleMedium,
                color = PaletaSilmay.Pizarra600
            )

            val cierre = estado.cierre
            if (cierre != null) {
                CajaCerrada(cierre)
                return@Column
            }

            Registrado(estado.resumen)

            TarjetaSeccion(titulo = stringResource(R.string.caja_seccion_efectivo)) {
                CampoCalculado(stringResource(R.string.caja_esperado), usd(estado.resumen.efectivoEsperado))
                CampoNumerico(
                    etiqueta = stringResource(R.string.caja_contado),
                    valor = e.efectivoContado,
                    onCambio = viewModel::alCambiarEfectivoContado,
                    decimales = 2,
                    sufijo = stringResource(R.string.sufijo_usd)
                )
                e.diferencia?.let { dif ->
                    CampoCalculado(stringResource(R.string.caja_diferencia), usd(dif))
                    if (e.requiereMotivo) {
                        MensajeEstado(stringResource(R.string.caja_diferencia_aviso), TipoMensaje.ADVERTENCIA)
                        CampoTexto(
                            etiqueta = stringResource(R.string.caja_motivo),
                            valor = e.motivoDiferencia,
                            onCambio = viewModel::alCambiarMotivo,
                            unaLinea = false
                        )
                    }
                }
                CampoNumerico(
                    etiqueta = stringResource(R.string.caja_entregado),
                    valor = e.entregado,
                    onCambio = viewModel::alCambiarEntregado,
                    decimales = 2,
                    sufijo = stringResource(R.string.sufijo_usd),
                    ayuda = stringResource(R.string.caja_entregado_ayuda)
                )
            }

            BotonPrimario(
                texto = stringResource(R.string.caja_btn_revisar),
                onClick = viewModel::revisar,
                icono = IconosSilmay.Caja,
                cargando = e.procesando,
                habilitado = !e.cargando
            )
        }
    }

    if (e.confirmando && estado != null) {
        val contado = e.efectivoContado.toBigDecimalOrNull() ?: BigDecimal.ZERO
        val entregado = e.entregado.toBigDecimalOrNull() ?: BigDecimal.ZERO
        DialogoConfirmacion(
            titulo = stringResource(R.string.caja_dialogo_titulo),
            textoConfirmar = stringResource(R.string.caja_btn_cerrar),
            onConfirmar = viewModel::confirmar,
            onCancelar = viewModel::cancelar,
            cargando = e.procesando
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CampoCalculado(stringResource(R.string.caja_esperado), usd(estado.resumen.efectivoEsperado), compacto = true)
                CampoCalculado(stringResource(R.string.caja_contado), usd(contado), compacto = true, declarado = true)
                e.diferencia?.let { CampoCalculado(stringResource(R.string.caja_diferencia), usd(it), compacto = true) }
                CampoCalculado(stringResource(R.string.caja_saldo_final), usd(contado - entregado), compacto = true)
                Text(stringResource(R.string.caja_irreversible), style = MaterialTheme.typography.bodyMedium, color = PaletaSilmay.Pizarra600)
            }
        }
    }
}

@Composable
private fun Registrado(resumen: ResumenCaja) {
    val t = resumen.totales
    TarjetaSeccion(titulo = stringResource(R.string.caja_registrado)) {
        Text(
            stringResource(R.string.campo_calculado) + " · " +
                pluralStringResource(R.plurals.caja_despachos, t.cantidadDespachos, t.cantidadDespachos) + " · " +
                pluralStringResource(R.plurals.caja_gastos, t.cantidadGastos, t.cantidadGastos),
            style = MaterialTheme.typography.bodyMedium,
            color = PaletaSilmay.Pizarra600
        )
        // Una sola leyenda para la lista: las etiquetas largas no se parten.
        CampoCalculado(stringResource(R.string.caja_saldo_inicial), usd(resumen.saldoInicial), compacto = true)
        CampoCalculado(stringResource(R.string.caja_cobrado_efectivo), usd(t.cobradoEfectivo), compacto = true)
        CampoCalculado(stringResource(R.string.caja_cobrado_transferencia), usd(t.cobradoTransferencia), compacto = true)
        CampoCalculado(stringResource(R.string.caja_cobrado_credito), usd(t.cobradoCredito), compacto = true)
        CampoCalculado(stringResource(R.string.caja_gastos_efectivo), usd(t.gastosEfectivo), compacto = true)
        CampoCalculado(stringResource(R.string.caja_gastos_otros), usd(t.gastosTransferencia + t.gastosCredito), compacto = true)
    }
}

@Composable
private fun CajaCerrada(cierre: CierreCaja) {
    MensajeEstado(stringResource(R.string.caja_cerrada), TipoMensaje.EXITO)
    TarjetaSeccion {
        CampoCalculado(stringResource(R.string.caja_esperado), usd(cierre.efectivoEsperadoUSD))
        CampoCalculado(stringResource(R.string.caja_contado), usd(cierre.efectivoContadoUSD), declarado = true)
        CampoCalculado(stringResource(R.string.caja_diferencia), usd(cierre.diferenciaUSD))
        cierre.motivoDiferencia?.let {
            Text(stringResource(R.string.caja_motivo_valor, it), style = MaterialTheme.typography.bodyMedium)
        }
        CampoCalculado(stringResource(R.string.caja_entregado), usd(cierre.entregadoUSD), declarado = true)
        CampoCalculado(stringResource(R.string.caja_saldo_final), usd(cierre.saldoFinalUSD))
        // Validación contable (no confundir con el estado de sincronización).
        MensajeEstado(stringResource(R.string.caja_pendiente_validacion), TipoMensaje.INFORMACION)
    }
}
