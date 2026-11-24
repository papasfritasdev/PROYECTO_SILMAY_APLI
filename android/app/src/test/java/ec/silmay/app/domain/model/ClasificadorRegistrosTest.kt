package ec.silmay.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** HU-20 "Mis registros": estado de envío de cada registro según la bitácora. */
class ClasificadorRegistrosTest {

    private fun reg(uuid: String, fecha: Long, tipo: ColeccionOperativa = ColeccionOperativa.GASTOS) =
        RegistroPropio(tipo, uuid, fecha, "combustible", montoUSD = 10.0)

    private fun rechazo(uuid: String, en: Long, coleccion: String = "gastos", actualizacion: Boolean = false) =
        RegistroRechazado("u", coleccion, uuid, if (actualizacion) 2 else 1, actualizacion, en)

    @Test
    fun `pendiente, sincronizado y rechazado de una actualizacion con sus datos`() {
        val cierreRechazado = rechazo("j", 50, "jornadas", actualizacion = true)
        val entradas = ClasificadorRegistros.clasificar(
            registros = listOf(reg("a", 10), reg("b", 30), reg("j", 20, ColeccionOperativa.JORNADAS)),
            pendientes = setOf("a"),
            rechazos = listOf(cierreRechazado)
        )
        // Más reciente primero.
        assertEquals(listOf("b", "j", "a"), entradas.map { (it as EntradaRegistro.Guardado).registro.uuid })
        assertEquals(
            listOf(EstadoEnvio.SINCRONIZADO, EstadoEnvio.RECHAZADO, EstadoEnvio.PENDIENTE),
            entradas.map { it.estado }
        )
        assertEquals(cierreRechazado, (entradas[1] as EntradaRegistro.Guardado).rechazo)
    }

    @Test
    fun `un alta rechazada ya no esta en el equipo y se lista con la constancia de la bitacora`() {
        val alta = rechazo("x", 40)
        val entradas = ClasificadorRegistros.clasificar(listOf(reg("a", 10)), emptySet(), listOf(alta))
        assertEquals(EntradaRegistro.RechazoSinDatos(alta), entradas.first())
        assertEquals(40L, entradas.first().fechaMillis)
    }

    @Test
    fun `el rechazo prevalece sobre pendiente y el conteo cubre todos los estados`() {
        val entradas = ClasificadorRegistros.clasificar(listOf(reg("a", 10)), setOf("a"), listOf(rechazo("a", 20)))
        assertEquals(EstadoEnvio.RECHAZADO, entradas.single().estado)
        val conteo = ClasificadorRegistros.contar(entradas)
        assertEquals(mapOf(EstadoEnvio.PENDIENTE to 0, EstadoEnvio.SINCRONIZADO to 0, EstadoEnvio.RECHAZADO to 1), conteo)
        assertTrue(ClasificadorRegistros.clasificar(emptyList(), emptySet(), emptyList()).isEmpty())
    }
}
