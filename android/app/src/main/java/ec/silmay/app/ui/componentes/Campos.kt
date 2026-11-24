package ec.silmay.app.ui.componentes

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import ec.silmay.app.R
import ec.silmay.app.presentation.comun.Formatos
import ec.silmay.app.ui.theme.DimensionesSilmay
import ec.silmay.app.ui.theme.EstilosSilmay
import ec.silmay.app.ui.theme.PaletaSilmay
import java.math.BigDecimal
import java.math.RoundingMode

private val FormaCampo = RoundedCornerShape(DimensionesSilmay.RadioControl)

@Composable
private fun coloresCampo() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = PaletaSilmay.Basalto900,
    unfocusedBorderColor = PaletaSilmay.Pizarra600,
    errorBorderColor = PaletaSilmay.Peligro700,
    focusedContainerColor = PaletaSilmay.Blanco,
    unfocusedContainerColor = PaletaSilmay.Blanco,
    errorContainerColor = PaletaSilmay.Blanco,
    cursorColor = PaletaSilmay.Basalto900,
    errorSupportingTextColor = PaletaSilmay.Peligro700
)

/** Etiqueta encima del campo (no flotante, guía §5): siempre visible aunque haya valor. */
@Composable
internal fun EtiquetaCampo(texto: String) {
    Text(
        text = texto,
        style = MaterialTheme.typography.titleSmall,
        color = PaletaSilmay.Basalto900,
        modifier = Modifier.padding(bottom = 6.dp)
    )
}

@Composable
internal fun TextoApoyo(ayuda: String?, error: String?) {
    when {
        error != null -> Text(error, color = PaletaSilmay.Peligro700, style = MaterialTheme.typography.bodySmall)
        ayuda != null -> Text(ayuda, color = PaletaSilmay.Pizarra600, style = MaterialTheme.typography.bodySmall)
    }
}

/**
 * Campo de texto libre: etiqueta encima, 18 sp y alto mínimo de 56 dp. Con
 * [esContrasena] oculta el texto y ofrece un botón de 48 dp para mostrarlo.
 */
@Composable
fun CampoTexto(
    etiqueta: String,
    valor: String,
    onCambio: (String) -> Unit,
    modifier: Modifier = Modifier,
    ayuda: String? = null,
    error: String? = null,
    unaLinea: Boolean = true,
    teclado: KeyboardType = KeyboardType.Text,
    habilitado: Boolean = true,
    esContrasena: Boolean = false,
    opcionesTeclado: KeyboardOptions = KeyboardOptions(keyboardType = teclado),
    accionesTeclado: KeyboardActions = KeyboardActions.Default
) {
    var visible by remember { mutableStateOf(false) }
    Column(modifier.fillMaxWidth()) {
        EtiquetaCampo(etiqueta)
        OutlinedTextField(
            value = valor,
            onValueChange = onCambio,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = DimensionesSilmay.ObjetivoPrimario)
                .semantics { contentDescription = etiqueta },
            textStyle = MaterialTheme.typography.bodyLarge,
            enabled = habilitado,
            singleLine = unaLinea,
            minLines = if (unaLinea) 1 else 3,
            isError = error != null,
            supportingText = if (ayuda != null || error != null) {
                { TextoApoyo(ayuda, error) }
            } else {
                null
            },
            visualTransformation = if (esContrasena && !visible) {
                PasswordVisualTransformation()
            } else {
                VisualTransformation.None
            },
            trailingIcon = if (esContrasena) {
                {
                    IconButton(
                        onClick = { visible = !visible },
                        modifier = Modifier.size(DimensionesSilmay.ObjetivoMinimo)
                    ) {
                        Icon(
                            painterResource(if (visible) R.drawable.ic_ms_visibility_off else R.drawable.ic_ms_visibility),
                            contentDescription = stringResource(
                                if (visible) R.string.accion_ocultar_contrasena else R.string.accion_mostrar_contrasena
                            )
                        )
                    }
                }
            } else {
                null
            },
            keyboardOptions = opcionesTeclado,
            keyboardActions = accionesTeclado,
            shape = FormaCampo,
            colors = coloresCampo()
        )
    }
}

/**
 * Campo numérico para captura con guantes: botones −/+ de 56 dp a los lados cuando hay
 * [paso]. Acepta coma o punto y guarda siempre punto, con [decimales] como máximo, para
 * que `toDoubleOrNull()` funcione con cualquier teclado.
 */
@Composable
fun CampoNumerico(
    etiqueta: String,
    valor: String,
    onCambio: (String) -> Unit,
    modifier: Modifier = Modifier,
    decimales: Int = 1,
    paso: Double? = null,
    sufijo: String? = null,
    ayuda: String? = null,
    error: String? = null
) {
    val alCambiar: (String) -> Unit = { texto ->
        Formatos.normalizarEntradaDecimal(texto, decimales)?.let(onCambio)
    }
    Column(modifier.fillMaxWidth()) {
        EtiquetaCampo(etiqueta)
        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(DimensionesSilmay.SeparacionMinima)
        ) {
            if (paso != null) {
                BotonPaso(R.drawable.ic_ms_remove, stringResource(R.string.accion_disminuir, etiqueta)) {
                    onCambio(sumarPaso(valor, -paso, decimales))
                }
            }
            OutlinedTextField(
                value = valor,
                onValueChange = alCambiar,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = DimensionesSilmay.ObjetivoPrimario)
                    .semantics { contentDescription = etiqueta },
                textStyle = EstilosSilmay.CifraMediana,
                singleLine = true,
                isError = error != null,
                suffix = sufijo?.let { { Text(it, style = MaterialTheme.typography.bodyLarge) } },
                supportingText = if (ayuda != null || error != null) {
                    { TextoApoyo(ayuda, error) }
                } else {
                    null
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (decimales > 0) KeyboardType.Decimal else KeyboardType.Number
                ),
                shape = FormaCampo,
                colors = coloresCampo()
            )
            if (paso != null) {
                BotonPaso(R.drawable.ic_ms_add, stringResource(R.string.accion_aumentar, etiqueta)) {
                    onCambio(sumarPaso(valor, paso, decimales))
                }
            }
        }
    }
}

/** Suma un paso al valor (vacío = 0) sin bajar de cero, redondeado a [decimales]. */
internal fun sumarPaso(valor: String, paso: Double, decimales: Int): String {
    val actual = valor.toBigDecimalOrNull() ?: BigDecimal.ZERO
    val nuevo = (actual + BigDecimal.valueOf(paso)).max(BigDecimal.ZERO)
    return nuevo.setScale(decimales, RoundingMode.HALF_UP).toPlainString()
}

@Composable
private fun BotonPaso(icono: Int, descripcion: String, onClick: () -> Unit) {
    FilledTonalIconButton(
        onClick = onClick,
        modifier = Modifier.size(DimensionesSilmay.ObjetivoPrimario),
        shape = FormaCampo,
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = PaletaSilmay.Arena100,
            contentColor = PaletaSilmay.Basalto900
        )
    ) {
        Icon(painterResource(icono), contentDescription = descripcion)
    }
}

/**
 * Valor calculado por el sistema (guía §5): no editable, con candado y la leyenda
 * "Calculado por el sistema", para que el operador distinga lo que no puede alterar.
 */
@Composable
fun CampoCalculado(
    etiqueta: String,
    valor: String,
    modifier: Modifier = Modifier,
    unidad: String? = null,
    /** Solo el candado, sin la leyenda (espacios angostos como diálogos); se sigue anunciando. */
    compacto: Boolean = false,
    /**
     * Valor declarado por el operador (no calculado), mostrado en modo lectura: sin candado y
     * con la leyenda "Declarado por el operador", para no atribuirle al sistema lo que no calculó.
     */
    declarado: Boolean = false
) {
    val leyenda = stringResource(if (declarado) R.string.campo_declarado else R.string.campo_calculado)
    val textoValor = if (unidad != null) "$valor $unidad" else valor
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clearAndSetSemantics { contentDescription = "$etiqueta: $textoValor. $leyenda" },
        shape = FormaCampo,
        color = PaletaSilmay.Arena50,
        border = BorderStroke(1.dp, PaletaSilmay.Piedra300)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(Modifier.weight(1f)) {
                Text(etiqueta, style = MaterialTheme.typography.labelMedium, color = PaletaSilmay.Pizarra600)
                Text(textoValor, style = EstilosSilmay.CifraMediana, color = PaletaSilmay.Basalto900)
            }
            Column(horizontalAlignment = Alignment.End) {
                Icon(
                    painterResource(if (declarado) R.drawable.ic_ms_person else R.drawable.ic_ms_lock),
                    contentDescription = null,
                    tint = PaletaSilmay.Pizarra600,
                    modifier = Modifier.size(20.dp)
                )
                if (!compacto) {
                    Text(leyenda, style = MaterialTheme.typography.labelSmall, color = PaletaSilmay.Pizarra600)
                }
            }
        }
    }
}

/**
 * Selección desde catálogo. Sin preselección: si [seleccionado] es `null` muestra
 * "Seleccione…" y el formulario no debe permitir guardar (HU-18).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> CampoSeleccion(
    etiqueta: String,
    opciones: List<T>,
    seleccionado: T?,
    textoDe: @Composable (T) -> String,
    onSeleccion: (T) -> Unit,
    modifier: Modifier = Modifier,
    error: String? = null,
    habilitado: Boolean = true
) {
    var expandido by remember { mutableStateOf(false) }
    Column(modifier.fillMaxWidth()) {
        EtiquetaCampo(etiqueta)
        ExposedDropdownMenuBox(
            expanded = expandido && habilitado,
            onExpandedChange = { if (habilitado) expandido = it }
        ) {
            OutlinedTextField(
                value = if (seleccionado != null) textoDe(seleccionado) else stringResource(R.string.campo_seleccione),
                onValueChange = {},
                readOnly = true,
                enabled = habilitado,
                modifier = Modifier
                    .menuAnchor(MenuAnchorType.PrimaryNotEditable, habilitado)
                    .fillMaxWidth()
                    .heightIn(min = DimensionesSilmay.ObjetivoPrimario)
                    .semantics { contentDescription = etiqueta },
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = if (seleccionado == null) PaletaSilmay.Pizarra600 else PaletaSilmay.Basalto900
                ),
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandido) },
                isError = error != null,
                supportingText = error?.let { { TextoApoyo(null, it) } },
                shape = FormaCampo,
                colors = coloresCampo()
            )
            ExposedDropdownMenu(expanded = expandido && habilitado, onDismissRequest = { expandido = false }) {
                opciones.forEach { opcion ->
                    DropdownMenuItem(
                        text = { Text(textoDe(opcion), style = MaterialTheme.typography.bodyLarge) },
                        onClick = {
                            onSeleccion(opcion)
                            expandido = false
                        },
                        modifier = Modifier.heightIn(min = DimensionesSilmay.ObjetivoPrimario),
                        contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding
                    )
                }
            }
        }
    }
}
