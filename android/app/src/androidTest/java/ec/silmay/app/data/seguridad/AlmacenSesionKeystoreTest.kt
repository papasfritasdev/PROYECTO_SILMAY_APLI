package ec.silmay.app.data.seguridad

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import ec.silmay.app.domain.seguridad.EstadoSesionLocal
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** HU-17 CA2 / D-6: el estado de la sesión se guarda cifrado con una clave del Android Keystore. */
@RunWith(AndroidJUnit4::class)
class AlmacenSesionKeystoreTest {

    private val contexto = ApplicationProvider.getApplicationContext<Context>()
    private val prefs = contexto.getSharedPreferences("prueba_sesion_segura", Context.MODE_PRIVATE)
    private val almacen = AlmacenSesionKeystore(prefs, CifradorKeystore(alias = "prueba_sesion_segura"))

    private val estado = EstadoSesionLocal(
        uid = "op-1",
        pinHash = "aGFzaA==",
        pinSal = "c2Fs",
        intentosFallidos = 2,
        ultimaValidacionServidorMillis = 1_765_000_000_000L,
        cuentaDesactivada = false,
        requiereContrasena = true
    )

    @Before
    @After
    fun limpiar() {
        prefs.edit().clear().commit()
    }

    @Test
    fun guardaYLeeElEstadoSinDejarloEnClaro() = runBlocking {
        almacen.guardar(estado)
        assertEquals(estado, almacen.leer())
        val crudo = prefs.all.values.joinToString()
        listOf("op-1", "aGFzaA==", "c2Fs", "1765000000000").forEach { assertFalse(it, crudo.contains(it)) }
    }

    @Test
    fun conservaLosValoresNulos() = runBlocking {
        val minimo = EstadoSesionLocal(uid = "op-2")
        almacen.guardar(minimo)
        assertEquals(minimo, almacen.leer())
    }

    @Test
    fun unArchivoAlteradoSeDescartaYExigeLogin() = runBlocking {
        almacen.guardar(estado)
        val clave = prefs.all.keys.single()
        val original = prefs.getString(clave, null)!!
        val alterado = (if (original[20] == 'A') 'B' else 'A').let { original.substring(0, 20) + it + original.substring(21) }
        prefs.edit().putString(clave, alterado).commit()
        assertNull(almacen.leer())
    }

    @Test
    fun borrarEliminaElEstado() = runBlocking {
        almacen.guardar(estado)
        almacen.borrar()
        assertNull(almacen.leer())
    }
}
