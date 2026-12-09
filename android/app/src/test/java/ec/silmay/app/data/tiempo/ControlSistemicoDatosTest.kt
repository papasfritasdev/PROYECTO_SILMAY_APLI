package ec.silmay.app.data.tiempo

import ec.silmay.app.data.device.SecuenciaDispositivoPreferencias
import ec.silmay.app.data.mapper.ControlTiempoMapper
import ec.silmay.app.data.sync.PreferenciasEnMemoria
import ec.silmay.app.domain.tiempo.FuenteTiempo
import ec.silmay.app.domain.tiempo.MarcaTiempo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** HU-18 CA3/CA4: reloj confiable persistente, correlativo del dispositivo y su mapeo. */
class ControlSistemicoDatosTest {

    private val servidor = 1_765_000_000_000L

    private class Fuentes(var dispositivo: Long, var elapsed: Long, var arranque: Int)

    private fun reloj(prefs: PreferenciasEnMemoria, f: Fuentes) =
        RelojConfiableAndroid(prefs, { f.dispositivo }, { f.elapsed }, { f.arranque })

    @Test
    fun `el ancla persiste entre reinicios de la app y proyecta la hora del servidor`() {
        val prefs = PreferenciasEnMemoria()
        val f = Fuentes(dispositivo = servidor, elapsed = 1_000L, arranque = 7)
        reloj(prefs, f).registrarAncla(servidor)

        // La app se cierra y se reabre (nueva instancia) 10 min después; el teléfono se atrasó 1 h.
        f.elapsed = 601_000L
        f.dispositivo = servidor + 600_000L - 3_600_000L
        val marca = reloj(prefs, f).marcar()

        assertEquals(servidor + 600_000L, marca.millis)
        assertEquals(FuenteTiempo.SERVIDOR, marca.fuente)
        assertTrue(marca.sospechoso)
    }

    @Test
    fun `sin ancla detecta un reloj atrasado respecto de la ultima marca persistida`() {
        val prefs = PreferenciasEnMemoria()
        val f = Fuentes(dispositivo = servidor, elapsed = 1L, arranque = 1)
        assertFalse(reloj(prefs, f).marcar().sospechoso)

        f.dispositivo = servidor - 2 * 3_600_000L
        val atrasada = reloj(prefs, f).marcar()
        assertTrue(atrasada.sospechoso)
        // La última marca no retrocede con una marca sospechosa.
        assertEquals(servidor, prefs.valores[RelojConfiableAndroid.ULTIMA_MARCA])
    }

    @Test
    fun `DEF-03 - sin ancla detecta un adelanto en el mismo arranque y no lo toma como base`() {
        val prefs = PreferenciasEnMemoria()
        val f = Fuentes(dispositivo = servidor, elapsed = 100_000L, arranque = 2)
        assertFalse(reloj(prefs, f).marcar().sospechoso)
        assertEquals(100_000L, prefs.valores[RelojConfiableAndroid.ULTIMA_MARCA_ELAPSED])

        // 10 min después (monotónico) el teléfono marca 5 h más.
        f.elapsed = 700_000L
        f.dispositivo = servidor + 5 * 3_600_000L + 600_000L
        val adelantada = reloj(prefs, f).marcar()
        assertTrue(adelantada.sospechoso)
        assertTrue(adelantada.adelantado)
        assertEquals(servidor, prefs.valores[RelojConfiableAndroid.ULTIMA_MARCA])

        // La siguiente marca con el reloj aún adelantado sigue siendo sospechosa.
        f.elapsed = 1_300_000L
        f.dispositivo += 600_000L
        assertTrue(reloj(prefs, f).marcar().sospechoso)
    }

    @Test
    fun `secuencia del dispositivo correlativa, persistente y segura ante concurrencia`() {
        val prefs = PreferenciasEnMemoria()
        val secuencia = SecuenciaDispositivoPreferencias(prefs)
        assertEquals(1L, secuencia.reservar())
        assertEquals(2L, SecuenciaDispositivoPreferencias(prefs).reservar())

        val hilos = Executors.newFixedThreadPool(8)
        val numeros = (1..200).map { hilos.submit<Long> { secuencia.reservar() } }.map { it.get() }
        hilos.shutdown()
        hilos.awaitTermination(5, TimeUnit.SECONDS)
        assertEquals(200, numeros.toSet().size)
        assertEquals(202L, numeros.max())
    }

    @Test
    fun `liberar solo devuelve el ultimo numero reservado`() {
        val secuencia = SecuenciaDispositivoPreferencias(PreferenciasEnMemoria())
        val a = secuencia.reservar()
        val b = secuencia.reservar()
        secuencia.liberar(a) // no es el último: no se toca (evita duplicar b)
        assertEquals(3L, secuencia.reservar())
        secuencia.liberar(3L)
        assertEquals(3L, secuencia.reservar())
        assertEquals(2L, b)
    }

    @Test
    fun `controlTiempo ida y vuelta sin duplicar la hora del evento`() {
        val marca = MarcaTiempo(servidor, 42L, FuenteTiempo.SERVIDOR, -3_600_000L, true)
        val mapa = ControlTiempoMapper.aMapa(marca)!!
        assertFalse(mapa.containsKey("millis"))
        assertEquals(marca, ControlTiempoMapper.desdeMapa(mapa, servidor))
        assertNull(ControlTiempoMapper.aMapa(null))
        assertNull(ControlTiempoMapper.desdeMapa(mapa, null))
        assertNull(ControlTiempoMapper.desdeMapa("basura", servidor))
    }
}
