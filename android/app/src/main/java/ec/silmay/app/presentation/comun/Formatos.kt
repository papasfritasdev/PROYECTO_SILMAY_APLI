package ec.silmay.app.presentation.comun

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Formatos de presentación (RNF-24, guía de estilo §3): zona America/Guayaquil, hora
 * `HH:mm`, fecha `DD/MM/AAAA`, coma decimal y espacio fijo como separador de miles
 * (`1 234,5 h`, `USD 1 250,00`).
 */
object Formatos {
    val ZONA_OFICIAL: ZoneId = ZoneId.of("America/Guayaquil")

    private val HORA = DateTimeFormatter.ofPattern("HH:mm")
    private val FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy")

    private val SIMBOLOS = DecimalFormatSymbols(Locale.ROOT).apply {
        decimalSeparator = ','
        groupingSeparator = ' '
    }

    fun hora(millis: Long, zona: ZoneId = ZONA_OFICIAL): String =
        Instant.ofEpochMilli(millis).atZone(zona).format(HORA)

    fun fecha(millis: Long, zona: ZoneId = ZONA_OFICIAL): String =
        Instant.ofEpochMilli(millis).atZone(zona).format(FECHA)

    /** Horómetros, horas y m3: 1 decimal. */
    fun unDecimal(valor: Double): String = decimal(valor, "#,##0.0")

    /** Montos en dólares: 2 decimales con prefijo USD. */
    fun usd(valor: Double): String = "USD " + decimal(valor, "#,##0.00")

    // BigDecimal.valueOf usa la representación decimal corta del double (12.345 y no
    // 12.34499…), así el redondeo HALF_UP coincide con lo que el usuario ve y digitó.
    private fun decimal(valor: Double, patron: String): String =
        DecimalFormat(patron, SIMBOLOS)
            .apply { roundingMode = RoundingMode.HALF_UP }
            .format(BigDecimal.valueOf(valor))

    /**
     * Normaliza lo que se digita en un campo numérico: solo dígitos y un separador
     * decimal, que se guarda como punto (algunos teclados en español escriben coma).
     * Devuelve `null` si la entrada no es aceptable y debe descartarse.
     */
    fun normalizarEntradaDecimal(texto: String, decimalesMaximos: Int): String? {
        val normalizado = texto.replace(',', '.')
        if (normalizado.isEmpty()) return normalizado
        if (!normalizado.all { it.isDigit() || it == '.' }) return null
        val partes = normalizado.split('.')
        if (partes.size > 2) return null
        if (decimalesMaximos == 0 && partes.size == 2) return null
        if (partes.size == 2 && partes[1].length > decimalesMaximos) return null
        return normalizado
    }
}
