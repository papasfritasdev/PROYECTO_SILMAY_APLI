package ec.silmay.app.data.repository

import ec.silmay.app.data.sync.BitacoraPendientes
import ec.silmay.app.data.sync.ConciliadorSincronizacion
import ec.silmay.app.data.sync.PendienteSync
import ec.silmay.app.data.sync.ProgramadorSincronizacion
import ec.silmay.app.domain.model.EstadoSincronizacion
import ec.silmay.app.domain.model.RegistroRechazado
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SincronizacionRepositoryImplTest {

    private val bitacora: BitacoraPendientes = mockk()
    private val conciliador: ConciliadorSincronizacion = mockk(relaxed = true)
    private val programador: ProgramadorSincronizacion = mockk(relaxed = true)
    private val flow = MutableStateFlow<List<PendienteSync>>(emptyList())
    private val rechazados = MutableStateFlow<List<RegistroRechazado>>(emptyList())
    private val ultima = MutableStateFlow<Long?>(null)
    private lateinit var repo: SincronizacionRepositoryImpl

    @Before
    fun setUp() {
        every { bitacora.observar() } returns flow
        every { bitacora.observarRechazados() } returns rechazados
        every { bitacora.observarUltimaSincronizacion() } returns ultima
        repo = SincronizacionRepositoryImpl(bitacora, conciliador, programador)
    }

    @Test
    fun `contarPendientes filtra solo los registros del usuario indicado`() = runTest {
        val pendientes = listOf(
            PendienteSync("usr-1", "jornadas", "uuid-1"),
            PendienteSync("usr-1", "despachos", "uuid-2"),
            PendienteSync("usr-2", "jornadas", "uuid-3")
        )
        every { bitacora.listar() } returns pendientes

        val conteo = repo.contarPendientes("usr-1")

        assertEquals(2, conteo)
        assertTrue(repo.tienePendientes("usr-1"))
        assertFalse(repo.tienePendientes("usr-3"))
    }

    @Test
    fun `observarPendientes emite reactivamente cuando la bitacora cambia`() = runTest {
        flow.value = listOf(
            PendienteSync("usr-1", "jornadas", "uuid-1")
        )

        val primerValor = repo.observarPendientes("usr-1").first()
        assertEquals(1, primerValor)
    }

    @Test
    fun `HU-08 CA3 observarRechazados filtra por usuario`() = runTest {
        val propio = RegistroRechazado("usr-1", "jornadas", "uuid-1", 2, true, 10L)
        val ajeno = propio.copy(userId = "usr-2")
        rechazados.value = listOf(propio, ajeno)

        assertEquals(listOf(propio), repo.observarRechazados("usr-1").first())
    }

    @Test
    fun `observarEstado combina pendientes, rechazados y ultimo envio del usuario`() = runTest {
        flow.value = listOf(
            PendienteSync("usr-1", "jornadas", "uuid-1"),
            PendienteSync("usr-1", "jornadas", "uuid-1", 2),
            PendienteSync("usr-2", "gastos", "uuid-9")
        )
        rechazados.value = listOf(RegistroRechazado("usr-1", "gastos", "uuid-3", 1, false, 10L))
        ultima.value = 1_000L

        assertEquals(EstadoSincronizacion(2, 1, 1_000L), repo.observarEstado("usr-1").first())
        assertEquals(EstadoSincronizacion(1, 0, 1_000L), repo.observarEstado("usr-2").first())
    }

    @Test
    fun `solicitarSincronizacion concilia en primer plano y programa el worker`() {
        repo.solicitarSincronizacion()

        verify(exactly = 1) { conciliador.solicitar() }
        verify(exactly = 1) { programador.programarInmediata() }
    }
}
