package ec.silmay.app.data.sync

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import ec.silmay.app.domain.repository.NetworkMonitor
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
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

    private fun TestScope.tareas() = TareasAlConectar(
        auth = auth,
        networkMonitor = red,
        alcance = backgroundScope,
        obtenerHoraServidorMs = { orden += "ancla"; horaServidor },
        registrarAnclaHora = { anclas += it },
        actualizarCatalogos = { actualizaciones++; catalogosOk },
        revalidarSesion = { revalidaciones += it; orden += "revalidar" },
        alPerderSesion = { perdidas += it },
        relojMonotonicoMs = { ahora },
        intervaloMinimoMs = 600_000L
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
}
