package ec.silmay.app.data.repository

import com.google.firebase.Timestamp
import ec.silmay.app.domain.model.CierreCaja
import ec.silmay.app.domain.model.TotalesCaja
import ec.silmay.app.domain.tiempo.FuenteTiempo
import ec.silmay.app.domain.tiempo.MarcaTiempo
import org.junit.Assert.assertEquals
import org.junit.Test
import java.math.BigDecimal
import java.util.Date

/** HU-19: documento `cierresCaja` y su lectura sin perder centavos. */
class CierreCajaRepositoryImplTest {

    private fun usd(v: String) = BigDecimal(v)

    private val cierre = CierreCaja(
        uuid = "c-1", fecha = "2026-12-11", saldoInicialUSD = usd("20.00"),
        totales = TotalesCaja(usd("180.00"), usd("120.00"), usd("0.00"), usd("45.50"), usd("0.00"), usd("0.00"), 2, 1),
        efectivoEsperadoUSD = usd("154.50"), efectivoContadoUSD = usd("150.00"), diferenciaUSD = usd("-4.50"),
        motivoDiferencia = "Vuelto", entregadoUSD = usd("150.00"), saldoFinalUSD = usd("0.00"),
        despachosIds = listOf("d1", "d2"), gastosIds = listOf("g1"),
        userId = "u", deviceId = "d", zona = "z", createdAtClientMillis = 1_765_000_000_000L,
        secuenciaDispositivo = 4, controlTiempo = MarcaTiempo(1_765_000_000_000L, 2L, FuenteTiempo.SERVIDOR, 0L, false)
    )

    @Test
    fun `el documento tiene los totales en numeros y los IDs congelados`() {
        val doc = CierreCajaRepositoryImpl.aDocumento(cierre)
        assertEquals(154.5, doc["efectivoEsperadoUSD"])
        assertEquals(-4.5, doc["diferenciaUSD"])
        assertEquals(2L, doc["cantidadDespachos"])
        assertEquals(listOf("d1", "d2"), doc["despachosIds"])
        assertEquals("pendiente", doc["estadoValidacion"])
    }

    @Test
    fun `ida y vuelta conserva el cierre`() {
        val datos = CierreCajaRepositoryImpl.aDocumento(cierre) + mapOf(
            "uuid" to "c-1", "userId" to "u", "deviceId" to "d", "zona" to "z",
            "createdAtClient" to Timestamp(Date(1_765_000_000_000L))
        )
        assertEquals(cierre, CierreCajaRepositoryImpl.mapearCierre(instantanea("c-1", datos)))
    }
}
