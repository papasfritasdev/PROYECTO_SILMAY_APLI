package ec.silmay.app.domain.usecase

import ec.silmay.app.domain.model.AppMessage
import ec.silmay.app.domain.model.AppResult
import ec.silmay.app.domain.model.Despacho
import ec.silmay.app.domain.model.EstadoValidacion
import ec.silmay.app.domain.model.MetodoCobro
import ec.silmay.app.domain.model.TipoCatalogo
import ec.silmay.app.domain.model.UnidadMedida
import ec.silmay.app.domain.repository.AuthRepository
import ec.silmay.app.domain.repository.CatalogoRepository
import ec.silmay.app.domain.repository.DespachoRepository
import ec.silmay.app.domain.repository.DispositivoRepository
import ec.silmay.app.domain.repository.JornadaRepository
import ec.silmay.app.domain.sync.GeneradorUuid
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.math.BigDecimal

/** HU-03 + HU-18 CA4/CA5: despacho con precio de catálogo, sin preselecciones. */
class RegistrarDespachoUseCaseTest {
    private var bloqueoCaptura: ec.silmay.app.domain.model.AppMessage? = null
    private val guardia = ec.silmay.app.domain.seguridad.GuardiaCaptura { bloqueoCaptura }

    private val authRepository: AuthRepository = mockk()
    private val dispositivoRepository: DispositivoRepository = mockk()
    private val jornadaRepository: JornadaRepository = mockk()
    private val despachoRepository: DespachoRepository = mockk()
    private val catalogoRepository: CatalogoRepository = mockk()
    private val cierres: ec.silmay.app.domain.repository.CierreCajaRepository = mockk {
        io.mockk.coEvery { obtenerCierre(any(), any()) } returns AppResult.Success(null)
    }
    private val reloj = RelojProgramado(millis = Fixtures.INICIO + 3_600_000L)
    private val secuencia = SecuenciaEnMemoria(actual = 9)
    private val guardado = slot<Despacho>()
    private lateinit var useCase: RegistrarDespachoUseCase

    private fun params(
        materialId: String? = "arena-fina",
        unidad: UnidadMedida? = UnidadMedida.M3,
        cantidad: Double? = 12.5,
        clienteId: String? = "cliente-1",
        volquetaId: String? = "VOL-03",
        metodo: MetodoCobro? = MetodoCobro.EFECTIVO,
        descuento: Double = 0.0,
        motivo: String? = null
    ) = RegistrarDespachoParams(materialId, unidad, cantidad, clienteId, volquetaId, metodo, null, descuento, motivo)

    @Before
    fun setUp() {
        coEvery { authRepository.obtenerSesionActual() } returns Fixtures.sesion
        every { dispositivoRepository.obtenerDeviceId() } returns "dev-1"
        coEvery { jornadaRepository.obtenerJornadaAbierta("op-42") } returns AppResult.Success(Fixtures.jornadaAbierta())
        coEvery { catalogoRepository.obtenerItems(TipoCatalogo.MATERIALES, true) } returns
            AppResult.Success(listOf(Fixtures.arenaFina, Fixtures.ripioSinPrecio))
        coEvery { despachoRepository.guardarDespacho(capture(guardado)) } returns AppResult.Success("desp-1")
        useCase = RegistrarDespachoUseCase(
            authRepository, dispositivoRepository, jornadaRepository, despachoRepository,
            catalogoRepository, cierres, secuencia, GeneradorUuid { "desp-1" }, reloj, guardia
        )
    }

    @Test
    fun `CA5 - el valor es cantidad por precio de catalogo, con lugar heredado y correlativo`() = runTest {
        val despacho = (useCase(params()) as AppResult.Success).data

        assertEquals(15.0, despacho.precioUnitarioUSD, 0.0)
        assertEquals(187.5, despacho.valorCatalogoUSD, 0.0)
        assertEquals(0.0, despacho.descuentoUSD, 0.0)
        assertEquals(187.5, despacho.valorUSD, 0.0)
        assertNull(despacho.motivoDescuento)
        assertEquals("frente-1", despacho.lugarId)
        assertEquals(10L, despacho.secuenciaDispositivo)
        assertEquals(EstadoValidacion.PENDIENTE, despacho.estadoValidacion)
        assertEquals(Fixtures.INICIO + 3_600_000L, despacho.fechaHoraMillis)
        assertEquals("desp-1", guardado.captured.uuid)
    }

    @Test
    fun `CA5 - un descuento con motivo reduce el total y queda registrado`() = runTest {
        val despacho = (useCase(params(descuento = 7.5, motivo = "Cliente frecuente")) as AppResult.Success).data
        assertEquals(180.0, despacho.valorUSD, 0.0)
        assertEquals(7.5, despacho.descuentoUSD, 0.0)
        assertEquals("Cliente frecuente", despacho.motivoDescuento)
    }

    @Test
    fun `CA5 - descuento sin motivo es MSG_22 y descuento fuera de rango es MSG_23`() = runTest {
        assertEquals(AppMessage.MSG_22, (useCase(params(descuento = 5.0)) as AppResult.Error).message)
        assertEquals(AppMessage.MSG_23, (useCase(params(descuento = 187.5, motivo = "x")) as AppResult.Error).message)
        assertEquals(AppMessage.MSG_23, (useCase(params(descuento = -1.0, motivo = "x")) as AppResult.Error).message)
        coVerify(exactly = 0) { despachoRepository.guardarDespacho(any()) }
    }

    @Test
    fun `material sin precio de catalogo es MSG_21`() = runTest {
        assertEquals(AppMessage.MSG_21, (useCase(params(materialId = "ripio")) as AppResult.Error).message)
    }

    @Test
    fun `sin preselecciones - cualquier seleccion vacia es MSG_24`() = runTest {
        listOf(
            params(materialId = null), params(unidad = null), params(cantidad = null),
            params(clienteId = " "), params(volquetaId = null), params(metodo = null), params(cantidad = 0.0)
        ).forEach { p -> assertEquals(AppMessage.MSG_24, (useCase(p) as AppResult.Error).message) }
    }

    @Test
    fun `viajes deben ser enteros (MSG_26) y usan el precio por viaje`() = runTest {
        assertEquals(AppMessage.MSG_26, (useCase(params(unidad = UnidadMedida.VIAJES, cantidad = 2.5)) as AppResult.Error).message)
        val despacho = (useCase(params(unidad = UnidadMedida.VIAJES, cantidad = 3.0)) as AppResult.Success).data
        assertEquals(360.0, despacho.valorUSD, 0.0)
    }

    @Test
    fun `sin jornada abierta el lugar es obligatorio`() = runTest {
        coEvery { jornadaRepository.obtenerJornadaAbierta("op-42") } returns AppResult.Success(null)
        assertEquals(AppMessage.MSG_24, (useCase(params()) as AppResult.Error).message)
        val conLugar = params().copy(lugarId = "frente-2")
        assertEquals("frente-2", (useCase(conLugar) as AppResult.Success).data.lugarId)
    }

    @Test
    fun `CA3 - memoria llena devuelve MSG_04 y libera el correlativo`() = runTest {
        coEvery { despachoRepository.guardarDespacho(any()) } returns AppResult.Error(AppMessage.MSG_04)
        assertEquals(AppMessage.MSG_04, (useCase(params()) as AppResult.Error).message)
        assertEquals(listOf(10L), secuencia.liberadas)
    }

    @Test
    fun `cotizador redondea en USD a 2 decimales con BigDecimal`() {
        val material = Fixtures.arenaFina.copy(precioM3USD = 13.335)
        val cotizacion = (CotizadorDespacho.cotizar(material, UnidadMedida.M3, 3.3, 0.0, null) as AppResult.Success).data
        assertEquals(BigDecimal("13.34"), cotizacion.precioUnitarioUSD)
        assertEquals(BigDecimal("44.02"), cotizacion.valorCatalogoUSD) // 13,34 × 3,3 = 44,022
        assertEquals(BigDecimal("44.02"), cotizacion.valorTotalUSD)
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
