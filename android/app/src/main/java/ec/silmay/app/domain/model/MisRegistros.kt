package ec.silmay.app.domain.model

/** Estado de envío de un registro desde este equipo (HU-08, HU-20 "Mis registros"). */
enum class EstadoEnvio { PENDIENTE, SINCRONIZADO, RECHAZADO }

/**
 * Registro propio guardado en este equipo. Solo datos: la presentación arma los textos.
 *
 * @param etiqueta lo que lo identifica en la lista: material (despacho), máquina (jornada),
 *        rubro (gasto) o día (cierre de caja).
 * @param cantidad y [unidad] del despacho; [horas] efectivas de una jornada cerrada.
 * @param abierta jornada aún abierta.
 * @param montoUSD valor del despacho, monto del gasto o diferencia del cierre de caja.
 */
data class RegistroPropio(
    val tipo: ColeccionOperativa,
    val uuid: String,
    val fechaMillis: Long,
    val etiqueta: String,
    val cantidad: Double? = null,
    val unidad: UnidadMedida? = null,
    val horas: Double? = null,
    val abierta: Boolean = false,
    val montoUSD: Double? = null
)

/** Entrada de "Mis registros". */
sealed interface EntradaRegistro {
    val fechaMillis: Long
    val estado: EstadoEnvio

    /** [rechazo] presente cuando el servidor rechazó una actualización de este registro. */
    data class Guardado(
        val registro: RegistroPropio,
        override val estado: EstadoEnvio,
        val rechazo: RegistroRechazado? = null
    ) : EntradaRegistro {
        override val fechaMillis: Long get() = registro.fechaMillis
    }

    /**
     * Rechazo de un alta: el SDK revierte la escritura y el registro ya no está en el equipo;
     * solo queda la constancia de la bitácora (colección, ID y momento de la detección).
     */
    data class RechazoSinDatos(val rechazo: RegistroRechazado) : EntradaRegistro {
        override val fechaMillis: Long get() = rechazo.detectadoEnMillis
        override val estado: EstadoEnvio get() = EstadoEnvio.RECHAZADO
    }
}

/** Reglas puras para clasificar los registros del equipo según la bitácora de envío. */
object ClasificadorRegistros {

    /**
     * - Rechazado si su UUID figura en la bitácora de rechazos (tiene prioridad: el servidor
     *   ya respondió). Un alta rechazada ya no existe localmente y se lista con lo que se sabe.
     * - Pendiente si su escritura aún no se verificó en el servidor.
     * - Sincronizado en otro caso.
     * Orden: lo más reciente primero.
     */
    fun clasificar(
        registros: List<RegistroPropio>,
        pendientes: Set<String>,
        rechazos: List<RegistroRechazado>
    ): List<EntradaRegistro> {
        val rechazados = rechazos.associateBy { it.uuid }
        val guardados = registros.map { r ->
            val rechazo = rechazados[r.uuid]
            val estado = when {
                rechazo != null -> EstadoEnvio.RECHAZADO
                r.uuid in pendientes -> EstadoEnvio.PENDIENTE
                else -> EstadoEnvio.SINCRONIZADO
            }
            EntradaRegistro.Guardado(r, estado, rechazo)
        }
        val presentes = registros.mapTo(HashSet()) { it.uuid }
        val sinDatos = rechazos.filter { it.uuid !in presentes }.map { EntradaRegistro.RechazoSinDatos(it) }
        return (guardados + sinDatos).sortedByDescending { it.fechaMillis }
    }

    fun contar(entradas: List<EntradaRegistro>): Map<EstadoEnvio, Int> =
        EstadoEnvio.entries.associateWith { e -> entradas.count { it.estado == e } }
}
