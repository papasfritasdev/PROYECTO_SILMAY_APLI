package ec.silmay.app.domain.tiempo

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Día operativo en la zona oficial America/Guayaquil (RNF-24): define el "día" del
 * totalizador de gastos (HU-06 CA3) y del cierre de caja (HU-19), sin depender de la
 * zona horaria configurada en el teléfono.
 * Puro Kotlin (solo JDK).
 */
data class DiaOperativo(val fecha: LocalDate) {
    val desdeMillis: Long get() = fecha.atStartOfDay(ZONA).toInstant().toEpochMilli()

    /** Exclusivo: inicio del día siguiente. */
    val hastaMillis: Long get() = fecha.plusDays(1).atStartOfDay(ZONA).toInstant().toEpochMilli()

    /** Identificador `AAAA-MM-DD` (p. ej. para el ID del cierre de caja). */
    val clave: String get() = fecha.toString()

    fun contiene(millis: Long): Boolean = millis in desdeMillis until hastaMillis

    companion object {
        val ZONA: ZoneId = ZoneId.of("America/Guayaquil")

        fun de(millis: Long): DiaOperativo = DiaOperativo(Instant.ofEpochMilli(millis).atZone(ZONA).toLocalDate())
    }
}
