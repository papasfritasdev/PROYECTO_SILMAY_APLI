package ec.silmay.app.data.sync

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import ec.silmay.app.domain.repository.NetworkMonitor
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** HU-18 CA3 + HU-07 CA4: hora del servidor y catálogos al día al conectar, con límite de frecuencia. */
@OptIn(ExperimentalCoroutinesApi::class)
class TareasAlConectarTest {

    private val auth: FirebaseAuth = mockk()
    private val red: NetworkMonitor = mockk()
    private val usuario: FirebaseUser = mockk()
    private var ahora = 0L
    private var horaServidor: Long? = 1_765_000_000_000L
    private var catalogosOk = true
    private val anclas = mutableListOf<Long>()
    private var actualizaciones = 0

    private val revalidaciones = mutableListOf<String>()
    private val perdidas = mutableListOf<String>()
    private val orden = mutableListOf<String>()

    @Before
    fun setUp() {
        every { usuario.uid } returns "op-1"
        every { auth.currentUser } returns usuario
        every { red.estaConectado() } returns true
    }

    private fun TestScope.tareas(reloj: () -> Long = { ahora }) = TareasAlConectar(
        auth = auth,
        networkMonitor = red,
        alcance = backgroundScope,
        obtenerHoraServidorMs = { orden += "ancla"; horaServidor },
        registrarAnclaHora = { anclas += it },
        actualizarCatalogos = { actualizaciones++; catalogosOk },
        revalidarSesion = { revalidaciones += it; orden += "revalidar" },
        alPerderSesion = { perdidas += it },
        relojMonotonicoMs = reloj,
        intervaloMinimoMs = 600_000L,
        intervaloRevalidacionMs = 60_000L
    )

    @Test
    fun `registra el ancla de hora y actualiza catalogos`() = runTest {
        assertTrue(tareas().ejecutar(forzar = false))
        assertEquals(listOf(1_765_000_000_000L), anclas)
        assertEquals(1, actualizaciones)
        // HU-17: con red tambien se revalida la cuenta del usuario actual.
        assertEquals(listOf("op-1"), revalidaciones)
    }

    @Test
    fun `no repite antes del intervalo salvo que se fuerce`() = runTest {
        val t = tareas()
        t.ejecutar(false)
        ahora = 300_000L
        assertFalse(t.ejecutar(false))
        assertTrue(t.ejecutar(forzar = true))
        ahora = 1_000_000L
        assertTrue(t.ejecutar(false))
        assertEquals(3, actualizaciones)
    }

    @Test
    fun `si algo falla no cuenta para el intervalo y se reintenta en la siguiente conexion`() = runTest {
        val t = tareas()
        catalogosOk = false
        t.ejecutar(false)
        catalogosOk = true
        ahora = 1_000L
        assertTrue(t.ejecutar(false))
        assertEquals(2, actualizaciones)
    }

    @Test
    fun `un usuario nuevo ejecuta aunque no haya pasado el intervalo`() = runTest {
        val t = tareas()
        t.ejecutar(false)
        every { usuario.uid } returns "op-2"
        assertTrue(t.ejecutar(false))
    }

    @Test
    fun `sin sesion o sin red no hace nada`() = runTest {
        every { red.estaConectado() } returns false
        assertFalse(tareas().ejecutar(true))
        every { red.estaConectado() } returns true
        every { auth.currentUser } returns null
        assertFalse(tareas().ejecutar(true))
        assertEquals(0, actualizaciones)
    }

    @Test
    fun `un token sin iat no registra ancla pero si actualiza catalogos`() = runTest {
        horaServidor = null
        tareas().ejecutar(false)
        assertTrue(anclas.isEmpty())
        assertEquals(1, actualizaciones)
    }

    @Test
    fun `HU-17 - revalida antes de forzar el token del ancla`() = runTest {
        tareas().ejecutar(forzar = true)
        assertEquals(listOf("revalidar", "ancla"), orden)
    }

    @Test
    fun `HU-17 CA3 - avisa cuando Firebase cierra la sesion del usuario observado`() = runTest {
        val oyente = io.mockk.slot<FirebaseAuth.AuthStateListener>()
        every { auth.addAuthStateListener(capture(oyente)) } returns Unit
        every { red.esOnline } returns kotlinx.coroutines.flow.emptyFlow()
        tareas().iniciar()
        oyente.captured.onAuthStateChanged(auth)
        runCurrent()
        assertTrue(perdidas.isEmpty())
        every { auth.currentUser } returns null
        oyente.captured.onAuthStateChanged(auth)
        runCurrent()
        assertEquals(listOf("op-1"), perdidas)
    }

    @Test
    fun `OBS-08 - revalidar la cuenta respeta su intervalo salvo que se fuerce o cambie el usuario`() = runTest {
        val t = tareas()
        t.ejecutar(false) // el ciclo completo también cuenta como revalidación
        ahora = 30_000L
        assertFalse(t.revalidarCuenta(forzar = false))
        assertTrue(t.revalidarCuenta(forzar = true))
        ahora = 100_000L
        assertTrue(t.revalidarCuenta(forzar = false))
        every { usuario.uid } returns "op-2"
        assertTrue(t.revalidarCuenta(forzar = false))
        assertEquals(listOf("op-1", "op-1", "op-1", "op-2"), revalidaciones)
        // Solo revalida: no fuerza el token del ancla ni descarga catálogos.
        assertEquals(1, actualizaciones)
        assertEquals(1, anclas.size)
    }

    @Test
    fun `OBS-08 - sin red o sin sesion no revalida, y un error no cuenta para el intervalo`() = runTest {
        every { red.estaConectado() } returns false
        assertFalse(tareas().revalidarCuenta(true))
        every { red.estaConectado() } returns true
        var falla = true
        val t = TareasAlConectar(
            auth = auth, networkMonitor = red, alcance = backgroundScope,
            obtenerHoraServidorMs = { null }, registrarAnclaHora = {}, actualizarCatalogos = { true },
            revalidarSesion = { revalidaciones += it; if (falla) error("sin respuesta") },
            relojMonotonicoMs = { ahora }
        )
        assertTrue(t.revalidarCuenta(false))
        falla = false
        assertTrue(t.revalidarCuenta(false))
        assertEquals(2, revalidaciones.size)
        every { auth.currentUser } returns null
        assertFalse(t.revalidarCuenta(true))
    }

    @Test
    fun `OBS-08 - en primer plano revalida al entrar y repite el ciclo cada 10 min hasta salir`() = runTest {
        val t = tareas(reloj = { testScheduler.currentTime })
        t.alCambiarVisibilidad(true)
        runCurrent()
        assertEquals(1, revalidaciones.size)
        assertEquals(0, actualizaciones)

        advanceTimeBy(600_001L)
        assertEquals(2, revalidaciones.size)
        assertEquals(1, actualizaciones)
        advanceTimeBy(600_000L)
        assertEquals(2, actualizaciones)

        t.alCambiarVisibilidad(false)
        advanceTimeBy(3_000_000L)
        assertEquals(2, actualizaciones)
    }

    @Test
    fun `OBS-08 - volver al primer plano antes de un minuto no repite la revalidacion`() = runTest {
        val t = tareas(reloj = { testScheduler.currentTime })
        t.alCambiarVisibilidad(true)
        runCurrent()
        t.alCambiarVisibilidad(false)
        advanceTimeBy(30_000L)
        t.alCambiarVisibilidad(true)
        runCurrent()
        assertEquals(1, revalidaciones.size)
        t.alCambiarVisibilidad(false)
    }

    @Test
    fun `OBS-08 - un rechazo del servidor revalida de inmediato aunque se haya revalidado hace poco`() = runTest {
        val t = tareas()
        t.ejecutar(false)
        t.alRechazarEscritura()
        runCurrent()
        assertEquals(listOf("op-1", "op-1"), revalidaciones)
    }

    @Test
    fun `OBS-08 - al recuperar la red dentro del intervalo del ciclo igual revalida la cuenta`() = runTest {
        val enLinea = kotlinx.coroutines.flow.MutableStateFlow(false)
        every { red.esOnline } returns enLinea
        every { auth.addAuthStateListener(any()) } returns Unit
        val t = tareas()
        t.ejecutar(false)
        t.iniciar()
        ahora = 120_000L // pasaron 2 min: el ciclo completo se omite, la revalidación no
        enLinea.value = true
        runCurrent()
        assertEquals(listOf("op-1", "op-1"), revalidaciones)
        assertEquals(1, actualizaciones)
    }
}
