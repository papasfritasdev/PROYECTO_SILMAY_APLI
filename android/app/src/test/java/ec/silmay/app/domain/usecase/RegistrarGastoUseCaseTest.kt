package ec.silmay.app.domain.usecase

import ec.silmay.app.domain.model.AppMessage
import ec.silmay.app.domain.model.AppResult
import ec.silmay.app.domain.model.EstadoValidacion
import ec.silmay.app.domain.model.Gasto
import ec.silmay.app.domain.model.MetodoCobro
import ec.silmay.app.domain.model.RubroGasto
import ec.silmay.app.domain.repository.AuthRepository
import ec.silmay.app.domain.repository.DispositivoRepository
import ec.silmay.app.domain.repository.GastoRepository
import ec.silmay.app.domain.sync.GeneradorUuid
import ec.silmay.app.domain.tiempo.DiaOperativo
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/** HU-06 CA1–CA4 + HU-18: gastos de campo con comprobante y método de pago. */
class RegistrarGastoUseCaseTest {
    private var bloqueoCaptura: ec.silmay.app.domain.model.AppMessage? = null
    private val guardia = ec.silmay.app.domain.seguridad.GuardiaCaptura { bloqueoCaptura }

    private val auth: AuthRepository = mockk()
    private val dispositivo: DispositivoRepository = mockk()
    private val repo: GastoRepository = mockk()
    private val cierres: ec.silmay.app.domain.repository.CierreCajaRepository = mockk {
        io.mockk.coEvery { obtenerCierre(any(), any()) } returns AppResult.Success(null)
    }
    private val reloj = RelojProgramado()
    private val secuencia = SecuenciaEnMemoria(actual = 4)
    private val guardado = slot<Gasto>()
    private lateinit var useCase: RegistrarGastoUseCase

    private fun params(
        rubro: RubroGasto? = RubroGasto.COMBUSTIBLE,
        monto: Double? = 45.5,
        comprobante: String? = "001-002-000123",
        unidad: String? = "EX-01",
        metodo: MetodoCobro? = MetodoCobro.EFECTIVO,
        descripcion: String? = null
    ) = RegistrarGastoParams(rubro, monto, comprobante, unidad, metodo, descripcion)

    @Before
    fun setUp() {
        coEvery { auth.obtenerSesionActual() } returns Fixtures.sesion
        every { dispositivo.obtenerDeviceId() } returns "dev-1"
        coEvery { repo.guardarGasto(capture(guardado)) } returns AppResult.Success("g-1")
        useCase = RegistrarGastoUseCase(auth, dispositivo, repo, cierres, secuencia, GeneradorUuid { "g-1" }, reloj, guardia)
    }

    @Test
    fun `CA1 - guarda con hora del sistema, correlativo y estado pendiente`() = runTest {
        val gasto = (useCase(params()) as AppResult.Success).data
        assertEquals(45.5, gasto.montoUSD, 0.0)
        assertEquals("001-002-000123", gasto.numeroComprobante)
        assertEquals(MetodoCobro.EFECTIVO, gasto.metodoPago)
        assertEquals(Fixtures.INICIO, gasto.fechaHoraMillis)
        assertEquals(5L, gasto.secuenciaDispositivo)
        assertEquals(EstadoValidacion.PENDIENTE, gasto.estadoValidacion)
        assertEquals("g-1", guardado.captured.uuid)
    }

    @Test
    fun `CA2 - monto invalido o no positivo es MSG_07 y se redondea a 2 decimales`() = runTest {
        listOf(0.0, -3.0, null, Double.NaN).forEach { m ->
            assertEquals(AppMessage.MSG_07, (useCase(params(monto = m)) as AppResult.Error).message)
        }
        assertEquals(12.35, (useCase(params(monto = 12.345)) as AppResult.Success).data.montoUSD, 0.0)
        coVerify(exactly = 1) { repo.guardarGasto(any()) }
    }

    @Test
    fun `CA4 - el rubro otros exige descripcion`() = runTest {
        assertEquals(AppMessage.MSG_24, (useCase(params(rubro = RubroGasto.OTROS, descripcion = "  ")) as AppResult.Error).message)
        val gasto = (useCase(params(rubro = RubroGasto.OTROS, descripcion = " Cadena de seguridad ")) as AppResult.Success).data
        assertEquals("Cadena de seguridad", gasto.descripcion)
    }

    @Test
    fun `comprobante, unidad, rubro y metodo de pago son obligatorios (MSG_24)`() = runTest {
        listOf(params(rubro = null), params(comprobante = " "), params(unidad = null), params(metodo = null)).forEach {
            assertEquals(AppMessage.MSG_24, (useCase(it) as AppResult.Error).message)
        }
    }

    @Test
    fun `si el guardado falla libera el correlativo (MSG_04)`() = runTest {
        coEvery { repo.guardarGasto(any()) } returns AppResult.Error(AppMessage.MSG_04)
        assertEquals(AppMessage.MSG_04, (useCase(params()) as AppResult.Error).message)
        assertEquals(listOf(5L), secuencia.liberadas)
    }

    @Test
    fun `CA3 - resumen del dia con BigDecimal por metodo y rubro`() {
        fun g(monto: Double, metodo: MetodoCobro, rubro: RubroGasto) = Gasto(
            "x", rubro, null, monto, "c", "EX-01", metodo, 0L, userId = "u", deviceId = "d", zona = "z", createdAtClientMillis = 0L
        )
        val r = ResumenGastos.de(
            listOf(
                g(0.1, MetodoCobro.EFECTIVO, RubroGasto.COMBUSTIBLE),
                g(0.2, MetodoCobro.EFECTIVO, RubroGasto.VIATICOS),
                g(10.0, MetodoCobro.TRANSFERENCIA, RubroGasto.COMBUSTIBLE)
            )
        )
        assertEquals(BigDecimal("10.30"), r.total) // sin error de coma flotante
        assertEquals(BigDecimal("0.30"), r.porMetodo[MetodoCobro.EFECTIVO])
        assertEquals(BigDecimal("10.10"), r.porRubro[RubroGasto.COMBUSTIBLE])
        assertEquals(3, r.cantidad)
        assertNull(r.porMetodo[MetodoCobro.CREDITO])
    }

    @Test
    fun `dia operativo en America Guayaquil, independiente de la zona del telefono`() {
        val zona = ZoneId.of("America/Guayaquil")
        val dia = DiaOperativo(LocalDate.of(2026, 12, 11))
        assertEquals(ZonedDateTime.of(2026, 12, 11, 0, 0, 0, 0, zona).toInstant().toEpochMilli(), dia.desdeMillis)
        assertEquals(ZonedDateTime.of(2026, 12, 12, 0, 0, 0, 0, zona).toInstant().toEpochMilli(), dia.hastaMillis)
        // 23:30 en Guayaquil (04:30 UTC del día siguiente) sigue siendo el 11.
        val tarde = ZonedDateTime.of(2026, 12, 11, 23, 30, 0, 0, zona).toInstant().toEpochMilli()
        assertEquals("2026-12-11", DiaOperativo.de(tarde).clave)
        assertTrue(dia.contiene(tarde))
        assertFalse(dia.contiene(dia.hastaMillis))
    }

    @Test
    fun `HU-19 CA3 - con la caja del dia cerrada no se registra (MSG_28)`() = runTest {
        coEvery { cierres.obtenerCierre(any(), any()) } returns AppResult.Success(mockk())
        assertEquals(AppMessage.MSG_28, (useCase(params()) as AppResult.Error).message)
    }

    @Test
    fun `HU-17 CA1 - con la sesion offline caducada no se captura (MSG_29)`() = runTest {
        bloqueoCaptura = AppMessage.MSG_29
        assertEquals(AppMessage.MSG_29, (useCase(params()) as AppResult.Error).message)
    }
}
