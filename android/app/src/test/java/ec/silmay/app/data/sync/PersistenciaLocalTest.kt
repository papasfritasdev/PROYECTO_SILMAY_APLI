package ec.silmay.app.data.sync

import ec.silmay.app.data.device.DispositivoRepositoryImpl
import ec.silmay.app.domain.sync.UuidV4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** deviceId estable y bitácora de pendientes en disco (HT-07 §2 y §4). */
class PersistenciaLocalTest {

    @Test
    fun `deviceId se genera una vez como UUID v4 y se reutiliza`() {
        val prefs = PreferenciasEnMemoria()
        val repo = DispositivoRepositoryImpl(prefs)

        val primero = repo.obtenerDeviceId()

        assertTrue(UuidV4.esValido(primero))
        assertEquals(primero, repo.obtenerDeviceId())
        // Persistido: otra instancia (reinicio de la app) lee el mismo valor.
        assertEquals(primero, DispositivoRepositoryImpl(prefs).obtenerDeviceId())
        assertEquals(1, prefs.commits)
    }

    @Test
    fun `instalaciones distintas obtienen deviceId distintos`() {
        assertNotEquals(
            DispositivoRepositoryImpl(PreferenciasEnMemoria()).obtenerDeviceId(),
            DispositivoRepositoryImpl(PreferenciasEnMemoria()).obtenerDeviceId()
        )
    }

    @Test
    fun `bitacora persiste, lista y retira pendientes con commit sincrono`() {
        val prefs = PreferenciasEnMemoria()
        val a = PendienteSync("uid-1", "gastos", "11111111-1111-4111-8111-111111111111")
        val b = PendienteSync("uid-1", "jornadas", "22222222-2222-4222-a222-222222222222")

        BitacoraPendientesPreferencias(prefs).apply {
            agregar(a)
            agregar(b)
            agregar(a) // idempotente
        }
        val reabierta = BitacoraPendientesPreferencias(prefs)
        assertEquals(setOf(a, b), reabierta.listar().toSet())

        reabierta.quitar(a)
        assertEquals(listOf(b), BitacoraPendientesPreferencias(prefs).listar())
        assertEquals(4, prefs.commits)
    }

    @Test
    fun `entradas corruptas de la bitacora se ignoran`() {
        val prefs = PreferenciasEnMemoria()
        prefs.valores[BitacoraPendientesPreferencias.CLAVE_PENDIENTES] =
            setOf("basura", "a||c", PendienteSync("u", "gastos", "x").serializar())

        assertEquals(listOf(PendienteSync("u", "gastos", "x")), BitacoraPendientesPreferencias(prefs).listar())
        assertNull(PendienteSync.deserializar("u|gastos"))
        assertNull(PendienteSync.deserializar("u|gastos|x|0"))
        assertNull(PendienteSync.deserializar("u|gastos|x|dos"))
        assertNull(PendienteSync.deserializar("u|gastos|x|2|extra"))
    }

    @Test
    fun `HT-13 el formato con revision se serializa y el anterior se lee como revision 1`() {
        val actualizacion = PendienteSync("u", "jornadas", "x", 2)
        assertEquals("u|jornadas|x|2", actualizacion.serializar())
        assertEquals(actualizacion, PendienteSync.deserializar("u|jornadas|x|2"))
        assertTrue(actualizacion.esActualizacion)
        assertEquals(PendienteSync("u", "jornadas", "x", 1), PendienteSync.deserializar("u|jornadas|x"))
    }

    @Test
    fun `HT-13 alta y cierre del mismo documento son pendientes distintos`() {
        val bitacora = BitacoraPendientesPreferencias(PreferenciasEnMemoria())
        val alta = PendienteSync("u", "jornadas", "x", 1)
        val cierre = PendienteSync("u", "jornadas", "x", 2)
        bitacora.agregar(alta)
        bitacora.agregar(cierre)

        bitacora.quitar(alta)

        assertEquals(listOf(cierre), bitacora.listar())
    }

    @Test
    fun `HT-13 quitar retira tambien una entrada guardada con el formato anterior`() {
        val prefs = PreferenciasEnMemoria()
        prefs.valores[BitacoraPendientesPreferencias.CLAVE_PENDIENTES] = setOf("u|gastos|x")
        val bitacora = BitacoraPendientesPreferencias(prefs)

        bitacora.quitar(PendienteSync("u", "gastos", "x"))

        assertTrue(bitacora.listar().isEmpty())
    }

    @Test
    fun `HU-08 CA3 marcarRechazado retira el pendiente y lo conserva como rechazado en un solo commit`() {
        val prefs = PreferenciasEnMemoria()
        val bitacora = BitacoraPendientesPreferencias(prefs)
        val cierre = PendienteSync("u", "jornadas", "x", 2)
        bitacora.agregar(cierre)
        val commitsAntes = prefs.commits

        bitacora.marcarRechazado(cierre, detectadoEnMillis = 500L)

        assertEquals(commitsAntes + 1, prefs.commits)
        assertTrue(bitacora.listar().isEmpty())
        val rechazados = BitacoraPendientesPreferencias(prefs).listarRechazados()
        assertEquals(
            listOf(ec.silmay.app.domain.model.RegistroRechazado("u", "jornadas", "x", 2, true, 500L)),
            rechazados
        )
    }

    @Test
    fun `rechazados se listan del mas reciente al mas antiguo e ignoran entradas corruptas`() {
        val prefs = PreferenciasEnMemoria()
        val bitacora = BitacoraPendientesPreferencias(prefs)
        bitacora.marcarRechazado(PendienteSync("u", "gastos", "a"), 100L)
        bitacora.marcarRechazado(PendienteSync("u", "gastos", "b"), 300L)
        prefs.valores[BitacoraPendientesPreferencias.CLAVE_RECHAZADOS] =
            (prefs.valores[BitacoraPendientesPreferencias.CLAVE_RECHAZADOS] as Set<*>).map { it as String }.toSet() +
                "basura|x"

        assertEquals(listOf("b", "a"), BitacoraPendientesPreferencias(prefs).listarRechazados().map { it.uuid })
    }

    @Test
    fun `la hora de la ultima sincronizacion se persiste y se publica`() = runTest {
        val prefs = PreferenciasEnMemoria()
        val bitacora = BitacoraPendientesPreferencias(prefs)
        assertNull(bitacora.observarUltimaSincronizacion().first())

        bitacora.registrarSincronizacion(42L)

        assertEquals(42L, bitacora.observarUltimaSincronizacion().first())
        // Persistido: una instancia nueva (reinicio de la app) lee el mismo valor.
        assertEquals(42L, BitacoraPendientesPreferencias(prefs).observarUltimaSincronizacion().first())
    }

    @Test
    fun `HU-20 descartar un rechazo revisado lo quita solo a el y persiste`() {
        val prefs = PreferenciasEnMemoria()
        val bitacora = BitacoraPendientesPreferencias(prefs)
        bitacora.marcarRechazado(PendienteSync("u", "gastos", "a"), 100L)
        bitacora.marcarRechazado(PendienteSync("u", "gastos", "b"), 300L)
        val a = bitacora.listarRechazados().single { it.uuid == "a" }

        bitacora.descartarRechazado(a)

        assertEquals(listOf("b"), BitacoraPendientesPreferencias(prefs).listarRechazados().map { it.uuid })
    }
}
