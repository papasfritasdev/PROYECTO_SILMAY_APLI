package ec.silmay.app.domain.seguridad

import ec.silmay.app.data.seguridad.ProtectorPinPbkdf2
import ec.silmay.app.domain.model.AppMessage
import ec.silmay.app.domain.model.AppResult
import ec.silmay.app.domain.model.ParametrosSistema
import ec.silmay.app.domain.repository.CatalogoRepository
import ec.silmay.app.domain.tiempo.FuenteTiempo
import ec.silmay.app.domain.tiempo.MarcaTiempo
import ec.silmay.app.domain.tiempo.RelojConfiable
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** HU-17 CA1–CA3 con el almacén en memoria y PBKDF2 real (pocas iteraciones). */
class GestorSesionSeguraTest {

    private class AlmacenEnMemoria : AlmacenSesionSegura {
        var dato: EstadoSesionLocal? = null
        override suspend fun leer() = dato
        override suspend fun guardar(estado: EstadoSesionLocal) { dato = estado }
        override suspend fun borrar() { dato = null }
    }

    private class Reloj(
        var millis: Long,
        var fuente: FuenteTiempo = FuenteTiempo.SERVIDOR,
        var sospechoso: Boolean = false,
        var adelantado: Boolean = false
    ) : RelojConfiable {
        override fun marcar() = MarcaTiempo(millis, 1L, fuente, 0L, sospechoso, adelantado)
    }

    private val hora = 3_600_000L
    private val inicio = 1_765_000_000_000L
    private val almacen = AlmacenEnMemoria()
    private val reloj = Reloj(inicio)
    private val catalogo: CatalogoRepository = mockk {
        coEvery { obtenerParametros() } returns ParametrosSistema(horasCaducidadSesionOffline = 72)
    }
    private val gestor = GestorSesionSegura(almacen, ProtectorPinPbkdf2(iteraciones = 1_000), catalogo, reloj)

    private suspend fun conPin(pin: String = "4729") {
        gestor.registrarLoginExitoso("op-1")
        assertEquals(AppResult.Success(Unit), gestor.configurarPin(pin, pin))
    }

    @Test
    fun `D-6 - el PIN se guarda derivado con sal, nunca en claro`() = runTest {
        conPin("4729")
        val e = almacen.dato!!
        assertTrue(e.tienePin)
        assertFalse(e.pinHash!!.contains("4729"))
        // Misma clave, otra sal: otra derivación.
        gestor.configurarPin("4729", "4729")
        assertTrue(e.pinHash != almacen.dato!!.pinHash)
    }

    @Test
    fun `D-6 - formato invalido (MSG_30) y confirmacion distinta (MSG_31)`() = runTest {
        gestor.registrarLoginExitoso("op-1")
        listOf("123", "1234567", "12a4", "1111", "1234", "9876", "654321").forEach {
            assertEquals(it, AppResult.Error(AppMessage.MSG_30), gestor.configurarPin(it, it))
        }
        assertEquals(AppResult.Error(AppMessage.MSG_31), gestor.configurarPin("4729", "4728"))
        assertFalse(almacen.dato!!.tienePin)
    }

    @Test
    fun `CA2 - se reabre con PIN y el quinto fallo lo bloquea (MSG_33)`() = runTest {
        conPin()
        assertEquals(AccesoSesion.SolicitarPin(5), gestor.accesoAlReabrir("op-1"))
        assertEquals(ResultadoPin.Incorrecto(4), gestor.verificarPin("0000"))
        assertEquals(ResultadoPin.Incorrecto(3), gestor.verificarPin("1111"))
        assertEquals(AccesoSesion.SolicitarPin(3), gestor.accesoAlReabrir("op-1"))
        // Un acierto reinicia el contador.
        assertEquals(ResultadoPin.Correcto, gestor.verificarPin("4729"))
        assertEquals(0, almacen.dato!!.intentosFallidos)
        repeat(4) { gestor.verificarPin("9999") }
        assertEquals(ResultadoPin.Bloqueado, gestor.verificarPin("9999"))
        // Bloqueado: ni el PIN correcto lo abre; exige correo y contraseña.
        assertEquals(ResultadoPin.Bloqueado, gestor.verificarPin("4729"))
        assertEquals(AccesoSesion.RequiereContrasena(AppMessage.MSG_33), gestor.accesoAlReabrir("op-1"))
        // El login con red lo restablece.
        gestor.registrarLoginExitoso("op-1")
        assertFalse(almacen.dato!!.pinBloqueado)
    }

    @Test
    fun `CA2 - sin PIN, sin estado o con otra cuenta se exige el login con red (MSG_34)`() = runTest {
        assertEquals(AccesoSesion.RequiereContrasena(AppMessage.MSG_34), gestor.accesoAlReabrir("op-1"))
        gestor.registrarLoginExitoso("op-1")
        assertEquals(AccesoSesion.RequiereContrasena(AppMessage.MSG_34), gestor.accesoAlReabrir("op-1"))
        gestor.configurarPin("4729", "4729")
        assertEquals(AccesoSesion.RequiereContrasena(AppMessage.MSG_34), gestor.accesoAlReabrir("op-2"))
        assertEquals(ResultadoPin.Bloqueado, GestorSesionSegura(AlmacenEnMemoria(), ProtectorPinPbkdf2(1_000), catalogo, reloj).verificarPin("4729"))
    }

    @Test
    fun `CA1 - la captura se permite dentro del plazo y se bloquea al pasar 72 h (MSG_29)`() = runTest {
        conPin()
        assertNull(gestor.verificar())
        reloj.millis = inicio + 72 * hora
        assertNull(gestor.verificar())
        reloj.millis = inicio + 72 * hora + 1
        assertEquals(AppMessage.MSG_29, gestor.verificar())
        // La revalidación con red renueva el plazo.
        gestor.aplicarRevalidacion("op-1", ResultadoRevalidacion.Vigente)
        assertNull(gestor.verificar())
        assertEquals(reloj.millis, almacen.dato!!.ultimaValidacionServidorMillis)
    }

    @Test
    fun `CA1 - el plazo es parametrizable`() = runTest {
        coEvery { catalogo.obtenerParametros() } returns ParametrosSistema(horasCaducidadSesionOffline = 24)
        conPin()
        reloj.millis = inicio + 25 * hora
        assertEquals(AppMessage.MSG_29, gestor.verificar())
    }

    @Test
    fun `CA1 - atrasar el reloj para estirar el plazo bloquea la captura`() = runTest {
        conPin()
        reloj.millis = inicio - 2 * GestorSesionSegura.TOLERANCIA_RETROCESO_MS
        assertEquals(AppMessage.MSG_29, gestor.verificar())
        // Sin ancla del servidor y con retroceso detectado por el reloj confiable.
        reloj.millis = inicio + hora
        reloj.fuente = FuenteTiempo.DISPOSITIVO
        reloj.sospechoso = true
        assertEquals(AppMessage.MSG_29, gestor.verificar())
        // Hora del servidor con desfase del teléfono: la hora es confiable, se permite.
        reloj.fuente = FuenteTiempo.SERVIDOR
        assertNull(gestor.verificar())
    }

    @Test
    fun `DEF-03 - un adelanto sin ancla no bloquea la captura (lo marca la jornada) pero el plazo sigue contando`() = runTest {
        conPin()
        reloj.fuente = FuenteTiempo.DISPOSITIVO
        reloj.sospechoso = true
        reloj.adelantado = true
        reloj.millis = inicio + 5 * hora
        assertNull(gestor.verificar())
        reloj.millis = inicio + 73 * hora
        assertEquals(AppMessage.MSG_29, gestor.verificar())
    }

    @Test
    fun `CA1 - sin estado o sin validacion registrada no se captura`() = runTest {
        assertEquals(AppMessage.MSG_29, gestor.verificar())
        almacen.dato = EstadoSesionLocal(uid = "op-1", pinHash = "x", pinSal = "y")
        assertEquals(AppMessage.MSG_29, gestor.verificar())
    }

    @Test
    fun `CA3 - la baja bloquea con MSG_03, la revocacion con MSG_34 y la reactivacion libera`() = runTest {
        conPin()
        gestor.aplicarRevalidacion("op-1", ResultadoRevalidacion.Desactivada)
        assertEquals(AppMessage.MSG_03, gestor.verificar())
        assertEquals(AccesoSesion.CuentaDesactivada, gestor.accesoAlReabrir("op-1"))
        assertTrue(gestor.estado.value!!.cuentaDesactivada)
        // Sin red no cambia nada; otra cuenta tampoco.
        gestor.aplicarRevalidacion("op-1", ResultadoRevalidacion.SinRed)
        gestor.aplicarRevalidacion("op-2", ResultadoRevalidacion.Vigente)
        assertEquals(AppMessage.MSG_03, gestor.verificar())
        gestor.aplicarRevalidacion("op-1", ResultadoRevalidacion.Vigente)
        assertNull(gestor.verificar())

        gestor.aplicarRevalidacion("op-1", ResultadoRevalidacion.Revocada)
        assertEquals(AppMessage.MSG_34, gestor.verificar())
        assertEquals(AccesoSesion.RequiereContrasena(AppMessage.MSG_34), gestor.accesoAlReabrir("op-1"))
    }

    @Test
    fun `cerrar sesion olvida el PIN y el estado`() = runTest {
        conPin()
        gestor.olvidar()
        assertNull(almacen.dato)
        assertNull(gestor.estado.value)
        assertEquals(AppResult.Error(AppMessage.MSG_34), gestor.configurarPin("4729", "4729"))
    }

    @Test
    fun `politica del PIN`() {
        assertTrue(PoliticaPin.esValido("4729"))
        assertTrue(PoliticaPin.esValido("135790"))
        assertTrue(PoliticaPin.esValido("1123"))
        assertFalse(PoliticaPin.esValido("000000"))
        assertFalse(PoliticaPin.esValido("012345"))
        assertFalse(PoliticaPin.esValido("4 29"))
    }
}
