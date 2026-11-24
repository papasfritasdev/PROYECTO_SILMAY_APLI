package ec.silmay.app.presentation.jornada

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import ec.silmay.app.R
import ec.silmay.app.presentation.comun.Formatos
import ec.silmay.app.ui.componentes.BotonPrimario
import ec.silmay.app.ui.componentes.BotonSecundario
import ec.silmay.app.ui.componentes.CampoCalculado
import ec.silmay.app.ui.componentes.CampoNumerico
import ec.silmay.app.ui.componentes.CampoSeleccion
import ec.silmay.app.ui.componentes.CampoTexto
import ec.silmay.app.ui.componentes.FilaInterruptor
import ec.silmay.app.ui.componentes.IconosSilmay
import ec.silmay.app.ui.componentes.IndicadorCarga
import ec.silmay.app.ui.componentes.MensajeEstado
import ec.silmay.app.ui.componentes.SilmayScaffold
import ec.silmay.app.ui.componentes.TarjetaSeccion
import ec.silmay.app.ui.componentes.TipoMensaje
import ec.silmay.app.ui.theme.DimensionesSilmay

/**
 * Apertura de jornada (HU-04 CA1, HU-18 CA1/CA3): máquina y frente desde catálogo sin
 * preselección; hora y horómetro los propone el sistema. Declarar otro horómetro exige
 * motivo y deja la jornada marcada para revisión.
 */
@Composable
fun AperturaJornadaScreen(
    viewModel: JornadaViewModel,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier
) {
    val estado by viewModel.uiState.collectAsState()
    val obligatorio = stringResource(R.string.msg_24)

    SilmayScaffold(
        titulo = stringResource(R.string.jornada_titulo_apertura),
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
            if (estado.cargando || estado.procesando) IndicadorCarga()
            estado.errorMensaje?.let { MensajeEstado(it.texto, TipoMensaje.ERROR) }

            TarjetaSeccion {
                CampoSeleccion(
                    etiqueta = stringResource(R.string.jornada_maquina),
                    opciones = estado.maquinas,
                    seleccionado = estado.maquinaSeleccionada,
                    textoDe = { stringResource(R.string.jornada_maquina_opcion, it.codigoInterno, it.marca, it.modelo) },
                    onSeleccion = viewModel::alSeleccionarMaquina,
                    error = obligatorio.takeIf { estado.camposFaltantes && estado.maquinaSeleccionada == null }
                )
                CampoSeleccion(
                    etiqueta = stringResource(R.string.jornada_lugar),
                    opciones = estado.lugares,
                    seleccionado = estado.lugarSeleccionado,
                    textoDe = { it.nombre },
                    onSeleccion = viewModel::alSeleccionarLugar,
                    error = obligatorio.takeIf { estado.camposFaltantes && estado.lugarSeleccionado == null }
                )
            }

            estado.horometroReferencia?.let { referencia ->
                TarjetaSeccion {
                    CampoCalculado(
                        etiqueta = stringResource(R.string.jornada_horometro_inicial),
                        valor = Formatos.unDecimal(referencia),
                        unidad = stringResource(R.string.unidad_horas)
                    )
                    FilaInterruptor(
                        texto = stringResource(R.string.jornada_otro_horometro),
                        marcado = estado.declararOtroHorometro,
                        onCambio = viewModel::alCambiarDeclararOtroHorometro
                    )
                    if (estado.declararOtroHorometro) {
                        CampoNumerico(
                            etiqueta = stringResource(R.string.jornada_horometro_tablero),
                            valor = estado.horometroDeclarado,
                            onCambio = viewModel::alCambiarHorometroDeclarado,
                            decimales = 1,
                            paso = 0.1,
                            sufijo = stringResource(R.string.unidad_horas)
                        )
                        CampoTexto(
                            etiqueta = stringResource(R.string.jornada_motivo_ajuste),
                            valor = estado.motivoAjuste,
                            onCambio = viewModel::alCambiarMotivoAjuste,
                            ayuda = stringResource(R.string.jornada_motivo_ajuste_ayuda),
                            unaLinea = false
                        )
                    }
                }
            }

            BotonPrimario(
                texto = stringResource(R.string.jornada_btn_iniciar),
                onClick = viewModel::iniciarJornada,
                icono = IconosSilmay.Reanudar,
                cargando = estado.procesando,
                habilitado = !estado.cargando
            )
            BotonSecundario(
                texto = stringResource(R.string.accion_cancelar),
                onClick = onVolver
            )
        }
    }
}
