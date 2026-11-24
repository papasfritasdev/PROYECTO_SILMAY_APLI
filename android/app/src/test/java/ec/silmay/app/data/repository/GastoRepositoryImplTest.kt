package ec.silmay.app.data.repository

import com.google.firebase.Timestamp
import ec.silmay.app.domain.model.Gasto
import ec.silmay.app.domain.model.MetodoCobro
import ec.silmay.app.domain.model.RubroGasto
import ec.silmay.app.domain.tiempo.FuenteTiempo
import ec.silmay.app.domain.tiempo.MarcaTiempo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date

/** HU-06: documento de gasto según el esquema y lectura con estado de sincronización. */
class GastoRepositoryImplTest {

    private val gasto = Gasto(
        uuid = "g-1", rubro = RubroGasto.VIATICOS, descripcion = null, montoUSD = 12.5,
        numeroComprobante = "001-001-9", unidadId = "EX-01", metodoPago = MetodoCobro.EFECTIVO,
        fechaHoraMillis = 1_765_000_000_000L, userId = "u", deviceId = "d", zona = "z",
        createdAtClientMillis = 1_765_000_000_000L, secuenciaDispositivo = 9,
        controlTiempo = MarcaTiempo(1_765_000_000_000L, 3L, FuenteTiempo.SERVIDOR, 0L, false)
    )

    @Test
    fun `el documento usa los literales del esquema y campos de control`() {
        val doc = GastoRepositoryImpl.aDocumento(gasto)
        assertEquals("viáticos", doc["rubro"]) // literal con tilde que exigen las reglas
        assertEquals("efectivo", doc["metodoPago"])
        assertEquals("pendiente", doc["estadoValidacion"])
        assertEquals(9L, doc["secuenciaDispositivo"])
        assertEquals(Timestamp(Date(1_765_000_000_000L)), doc["fechaHora"])
        assertTrue(doc.containsKey("validadoPor") && doc["validadoPor"] == null)
        assertEquals("servidor", (doc["controlTiempo"] as Map<*, *>)["fuente"])
    }

    @Test
    fun `la lectura marca el estado pendiente segun los metadatos locales`() {
        val datos = GastoRepositoryImpl.aDocumento(gasto) + mapOf(
            "uuid" to "g-1", "userId" to "u", "deviceId" to "d", "zona" to "z",
            "createdAtClient" to Timestamp(Date(1_765_000_000_000L))
        )
        val pendiente = GastoRepositoryImpl.mapearGasto(instantanea("g-1", datos, pendiente = true))
        assertEquals(gasto.copy(pendienteSincronizacion = true), pendiente)
        assertFalse(GastoRepositoryImpl.mapearGasto(instantanea("g-1", datos, pendiente = false)).pendienteSincronizacion)
    }
}
