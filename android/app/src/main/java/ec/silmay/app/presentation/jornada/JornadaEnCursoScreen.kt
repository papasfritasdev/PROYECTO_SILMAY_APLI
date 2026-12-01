package ec.silmay.app.presentation.jornada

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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ec.silmay.app.R
import ec.silmay.app.domain.model.AppMessage
import ec.silmay.app.domain.model.CalculadoraJornada
import ec.silmay.app.domain.model.Deduccion
import ec.silmay.app.domain.model.MotivoRevision
import ec.silmay.app.domain.model.SeveridadFalla
import ec.silmay.app.presentation.comun.Formatos
import ec.silmay.app.ui.componentes.BotonPrimario
import ec.silmay.app.ui.componentes.BotonSecundario
import ec.silmay.app.ui.componentes.CampoCalculado
import ec.silmay.app.ui.componentes.CampoNumerico
import ec.silmay.app.ui.componentes.CampoSeleccion
import ec.silmay.app.ui.componentes.CampoTexto
import ec.silmay.app.ui.componentes.DialogoConfirmacion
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
import kotlinx.coroutines.delay

/**
 * Jornada en curso (HU-04, HU-05, HU-18): resumen, pausas con hora del sistema
 * ("Pausar" / "Reanudar") y cierre en dos pasos con el cálculo del sistema.
 */
@Composable
fun JornadaEnCursoScreen(
    viewModel: JornadaViewModel,
    onVolver: () -> Unit,
    modifier: Modifier = Modifier
) {
    val estado by viewModel.uiState.collectAsState()
    val jornada = estado.jornadaActiva ?: return

    // Reloj de la pantalla para las horas transcurridas (solo visual).
    var ahora by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            ahora = System.currentTimeMillis()
            delay(30_000L)
        }
    }

    SilmayScaffold(
        titulo = stringResource(R.string.jornada_titulo_en_curso),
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

            // Resumen de la jornada
            TarjetaSeccion(titulo = "${jornada.maquinaId} · ${estado.nombreLugar(jornada.lugarId)}") {
                Text(
                    stringResource(
                        R.string.jornada_resumen_inicio,
                        Formatos.hora(jornada.horaInicioMillis),
                        Formatos.unDecimal(CalculadoraJornada.horasEntre(jornada.horaInicioMillis, maxOf(ahora, jornada.horaInicioMillis)))
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = PaletaSilmay.Pizarra600
                )
                Text(
                    stringResource(R.string.jornada_resumen_horometro, Formatos.unDecimal(jornada.horometroInicial)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = PaletaSilmay.Pizarra600
                )
            }

            // Pausas y novedades
            TarjetaSeccion(titulo = stringResource(R.string.jornada_seccion_pausas)) {
                val pausa = jornada.pausaEnCurso
                if (pausa != null) {
                    MensajeEstado(
                        stringResource(
                            R.string.jornada_pausa_en_curso,
                            estado.nombreMotivo(pausa.motivo),
                            Formatos.hora(pausa.inicioMillis ?: jornada.horaInicioMillis)
                        ),
                        TipoMensaje.ADVERTENCIA
                    )
                    BotonPrimario(
                        texto = stringResource(R.string.jornada_btn_reanudar),
                        onClick = viewModel::reanudar,
                        icono = IconosSilmay.Reanudar,
                        cargando = estado.procesando
                    )
                } else {
                    BotonSecundario(
                        texto = stringResource(R.string.jornada_btn_pausar),
                        onClick = viewModel::abrirDialogoPausa,
                        icono = IconosSilmay.Pausa,
                        habilitado = !estado.procesando
                    )
                }
                val cerradas = jornada.deducciones.filterNot { it.enCurso }
                if (cerradas.isEmpty() && pausa == null) {
                    Text(
                        stringResource(R.string.jornada_sin_pausas),
                        style = MaterialTheme.typography.bodyMedium,
                        color = PaletaSilmay.Pizarra600
                    )
                }
                cerradas.forEach { FilaPausa(it, estado.nombreMotivo(it.motivo)) }
            }

            // Cierre (solo sin pausa en curso: la pausa se cerraría a la hora de salida)
            TarjetaSeccion(titulo = stringResource(R.string.jornada_seccion_cierre)) {
                CampoNumerico(
                    etiqueta = stringResource(R.string.jornada_horometro_final),
                    valor = estado.horometroFinal,
                    onCambio = viewModel::alCambiarHorometroFinal,
                    decimales = 1,
                    paso = 0.1,
                    sufijo = stringResource(R.string.unidad_horas),
                    error = stringResource(R.string.msg_24).takeIf { estado.camposFaltantes && estado.horometroFinal.isBlank() }
                )
                CampoTexto(
                    etiqueta = stringResource(R.string.jornada_observaciones),
                    valor = estado.observaciones,
                    onCambio = viewModel::alCambiarObservaciones,
                    unaLinea = false
                )
                BotonPrimario(
                    texto = stringResource(R.string.jornada_btn_revisar_cierre),
                    onClick = viewModel::revisarCierre,
                    icono = IconosSilmay.Horometro,
                    cargando = estado.procesando && estado.resumenCierre == null
                )
            }
        }
    }

    if (estado.mostrarDialogoPausa) DialogoPausa(estado, viewModel)
    estado.resumenCierre?.let { resumen ->
        DialogoConfirmacion(
            titulo = stringResource(R.string.jornada_dialogo_cierre_titulo),
            textoConfirmar = stringResource(R.string.jornada_btn_sellar),
            onConfirmar = { viewModel.confirmarCierre(onVolver) },
            onCancelar = viewModel::cancelarCierre,
            cargando = estado.procesando
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val h = stringResource(R.string.unidad_horas)
                Text(
                    stringResource(R.string.campo_calculado),
                    style = MaterialTheme.typography.labelMedium,
                    color = PaletaSilmay.Pizarra600
                )
                CampoCalculado(stringResource(R.string.jornada_hora_salida), Formatos.hora(resumen.horaSalidaMillis), compacto = true)
                CampoCalculado(stringResource(R.string.jornada_horas_brutas), Formatos.unDecimal(resumen.calculo.horasBrutas), unidad = h, compacto = true)
                CampoCalculado(stringResource(R.string.jornada_horas_restadas), Formatos.unDecimal(resumen.calculo.horasRestadas), unidad = h, compacto = true)
                CampoCalculado(stringResource(R.string.jornada_horas_efectivas), Formatos.unDecimal(resumen.calculo.horasEfectivas), unidad = h, compacto = true)
                CampoCalculado(stringResource(R.string.jornada_delta_horometro), Formatos.unDecimal(resumen.calculo.deltaHorometro), unidad = h, compacto = true)
                if (resumen.requiereRevision) {
                    MensajeEstado(
                        stringResource(R.string.jornada_cierre_revision, textoMotivos(resumen.motivosRevision)),
                        TipoMensaje.ADVERTENCIA
                    )
                }
                if (resumen.exigeMotivoExceso) {
                    CampoTexto(
                        etiqueta = stringResource(R.string.jornada_motivo_exceso),
                        valor = estado.motivoExceso,
                        onCambio = viewModel::alCambiarMotivoExceso,
                        ayuda = stringResource(R.string.jornada_motivo_exceso_ayuda),
                        error = stringResource(R.string.msg_37).takeIf { estado.errorMensaje == AppMessage.MSG_37 },
                        unaLinea = false
                    )
                }
                Text(
                    stringResource(R.string.jornada_cierre_irreversible),
                    style = MaterialTheme.typography.bodyMedium,
                    color = PaletaSilmay.Pizarra600
                )
            }
        }
    }
}

@Composable
private fun FilaPausa(pausa: Deduccion, nombreMotivo: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            painterResource(if (pausa.esFalla) IconosSilmay.Falla else IconosSilmay.Pausa),
            contentDescription = null,
            tint = if (pausa.esFalla) PaletaSilmay.Peligro700 else PaletaSilmay.Pizarra600,
            modifier = Modifier.size(DimensionesSilmay.Icono)
        )
        Column(Modifier.weight(1f)) {
            Text(
                if (pausa.esFalla && pausa.severidad != null) {
                    "$nombreMotivo · ${stringResource(R.string.jornada_falla, textoSeveridad(pausa.severidad).lowercase())}"
                } else {
                    nombreMotivo
                },
                style = MaterialTheme.typography.titleSmall
            )
            Text(
                stringResource(
                    R.string.jornada_pausa_detalle,
                    pausa.inicioMillis?.let(Formatos::hora) ?: "—",
                    pausa.finMillis?.let(Formatos::hora) ?: "—",
                    Formatos.unDecimal(pausa.duracionHoras)
                ),
                style = EstilosSilmay.Cifra.copy(fontSize = MaterialTheme.typography.bodyMedium.fontSize),
                color = PaletaSilmay.Pizarra600
            )
        }
    }
}

@Composable
private fun DialogoPausa(estado: JornadaUiState, viewModel: JornadaViewModel) {
    DialogoConfirmacion(
        titulo = stringResource(R.string.jornada_dialogo_pausa_titulo),
        textoConfirmar = stringResource(R.string.jornada_btn_confirmar_pausa),
        onConfirmar = viewModel::confirmarPausa,
        onCancelar = viewModel::cerrarDialogoPausa,
        irreversible = false,
        cargando = estado.procesando
    ) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(DimensionesSilmay.EspacioCampos)
        ) {
            estado.errorMensaje?.let { MensajeEstado(it.texto, TipoMensaje.ERROR) }
            Text(
                stringResource(R.string.jornada_dialogo_pausa_ayuda),
                style = MaterialTheme.typography.bodyMedium,
                color = PaletaSilmay.Pizarra600
            )
            CampoSeleccion(
                etiqueta = stringResource(R.string.jornada_motivo),
                opciones = estado.motivos,
                seleccionado = estado.motivoPausa,
                textoDe = { it.nombre },
                onSeleccion = viewModel::alSeleccionarMotivoPausa
            )
            if (estado.pausaEsFalla) {
                SelectorOpciones(
                    etiqueta = stringResource(R.string.jornada_severidad),
                    opciones = SeveridadFalla.entries,
                    seleccionado = estado.severidadPausa,
                    textoDe = { textoSeveridad(it) },
                    onSeleccion = viewModel::alSeleccionarSeveridad
                )
                CampoTexto(
                    etiqueta = stringResource(R.string.jornada_descripcion_falla),
                    valor = estado.descripcionPausa,
                    onCambio = viewModel::alCambiarDescripcionPausa,
                    ayuda = stringResource(R.string.jornada_descripcion_ayuda, estado.descripcionPausa.trim().length),
                    unaLinea = false
                )
            }
        }
    }
}

@Composable
private fun textoSeveridad(severidad: SeveridadFalla): String = stringResource(
    when (severidad) {
        SeveridadFalla.LEVE -> R.string.severidad_leve
        SeveridadFalla.MODERADA -> R.string.severidad_moderada
        SeveridadFalla.CRITICA -> R.string.severidad_critica
    }
)

@Composable
private fun textoMotivos(codigos: List<String>): String = codigos.mapNotNull { codigo ->
    when (codigo) {
        MotivoRevision.RELOJ_SOSPECHOSO.codigo -> stringResource(R.string.revision_reloj)
        MotivoRevision.HOROMETRO_AJUSTADO.codigo -> stringResource(R.string.revision_horometro_ajustado)
        MotivoRevision.DELTA_SUPERA_JORNADA.codigo -> stringResource(R.string.revision_delta_supera)
        MotivoRevision.DELTA_INFERIOR_A_EFECTIVAS.codigo -> stringResource(R.string.revision_delta_inferior)
        else -> null
    }
}.joinToString("; ")
