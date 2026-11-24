package ec.silmay.app.domain.usecase

import ec.silmay.app.domain.model.AppMessage
import ec.silmay.app.domain.model.AppResult
import ec.silmay.app.domain.model.CierreCaja
import ec.silmay.app.domain.model.Despacho
import ec.silmay.app.domain.model.Gasto
import ec.silmay.app.domain.model.MetodoCobro
import ec.silmay.app.domain.model.RubroGasto
import ec.silmay.app.domain.model.TotalesCaja
import ec.silmay.app.domain.model.UnidadMedida
import ec.silmay.app.domain.repository.AuthRepository
import ec.silmay.app.domain.repository.CierreCajaRepository
import ec.silmay.app.domain.repository.DespachoRepository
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

/** HU-19 CA1–CA3: cuadre calculado por el sistema y cierre de caja diario. */
class CierreCajaUseCaseTest {
    private var bloqueoCaptura: ec.silmay.app.domain.model.AppMessage? = null
    private val guardia = ec.silmay.app.domain.seguridad.GuardiaCaptura { bloqueoCaptura }

    private val auth: AuthRepository = mockk()
    private val dispositivo: DispositivoRepository = mockk()
    private val despachos: DespachoRepository = mockk()
    private val gastos: GastoRepository = mockk()
    private val cierres: CierreCajaRepository = mockk()
    private val reloj = RelojProgramado()
    private val secuencia = SecuenciaEnMemoria(actual = 10)
    private val guardado = slot<CierreCaja>()
    private val dia = DiaOperativo.de(Fixtures.INICIO)
    private lateinit var cuadre: CuadreCaja
    private lateinit var cerrar: CerrarCajaUseCase

    private fun despacho(id: String, valor: Double, metodo: MetodoCobro) = Despacho(
        uuid = id, materialId = "arena-fina", unidadMedida = UnidadMedida.M3, cantidad = 1.0, clienteId = "c",
        volquetaId = "v", lugarId = "l", metodoCobro = metodo, valorUSD = valor, fechaHoraMillis = Fixtures.INICIO,
        userId = "op-42", deviceId = "d", zona = "z", createdAtClientMillis = Fixtures.INICIO
    )

    private fun gasto(id: String, monto: Double, metodo: MetodoCobro) = Gasto(
        id, RubroGasto.COMBUSTIBLE, null, monto, "c", "EX-01", metodo, Fixtures.INICIO,
        userId = "op-42", deviceId = "d", zona = "z", createdAtClientMillis = Fixtures.INICIO
    )

    private fun cierreAnterior(saldoFinal: String): CierreCaja = mockk { every { saldoFinalUSD } returns BigDecimal(saldoFinal) }

    @Before
    fun setUp() {
        coEvery { auth.obtenerSesionActual() } returns Fixtures.sesion
        every { dispositivo.obtenerDeviceId() } returns "dev-1"
        coEvery { despachos.listarDespachos("op-42", dia.desdeMillis, dia.hastaMillis) } returns AppResult.Success(
            listOf(
                despacho("d2", 120.0, MetodoCobro.TRANSFERENCIA),
                despacho("d1", 180.0, MetodoCobro.EFECTIVO),
                despacho("d3", 50.0, MetodoCobro.CREDITO)
            )
        )
        coEvery { gastos.listarGastos("op-42", dia.desdeMillis, dia.hastaMillis) } returns AppResult.Success(
            listOf(gasto("g1", 45.5, MetodoCobro.EFECTIVO), gasto("g2", 10.0, MetodoCobro.TRANSFERENCIA))
        )
        coEvery { cierres.obtenerUltimoCierreAntesDe("op-42", dia.clave) } returns AppResult.Success(cierreAnterior("20.00"))
        coEvery { cierres.obtenerCierre("op-42", dia.clave) } returns AppResult.Success(null)
        coEvery { cierres.guardarCierre(capture(guardado)) } returns AppResult.Success("cierre-1")
        cuadre = CuadreCaja(despachos, gastos, cierres)
        cerrar = CerrarCajaUseCase(auth, dispositivo, cierres, cuadre, secuencia, GeneradorUuid { "cierre-1" }, reloj, guardia)
    }

    @Test
    fun `CA1 - el cuadre lo calcula el sistema por metodo con saldo del cierre anterior`() = runTest {
        val resumen = (cuadre.calcular("op-42", dia) as AppResult.Success).data
        val t = resumen.totales
        assertEquals(BigDecimal("180.00"), t.cobradoEfectivo)
        assertEquals(BigDecimal("120.00"), t.cobradoTransferencia)
        assertEquals(BigDecimal("50.00"), t.cobradoCredito)
        assertEquals(BigDecimal("45.50"), t.gastosEfectivo)
        assertEquals(BigDecimal("20.00"), resumen.saldoInicial)
        // 20 + 180 − 45,50 (solo el efectivo entra y sale de la caja)
        assertEquals(BigDecimal("154.50"), resumen.efectivoEsperado)
        assertEquals(listOf("d1", "d2", "d3"), resumen.despachosIds)
        assertEquals(dia.clave, resumen.fecha)
    }

    @Test
    fun `sin cierre anterior el saldo inicial es cero`() = runTest {
        coEvery { cierres.obtenerUltimoCierreAntesDe("op-42", dia.clave) } returns AppResult.Success(null)
        assertEquals(BigDecimal("0.00"), (cuadre.calcular("op-42", dia) as AppResult.Success).data.saldoInicial)
    }

    @Test
    fun `cierre cuadrado se guarda con saldo final = contado − entregado`() = runTest {
        val cierre = (cerrar(CerrarCajaParams(154.5, entregadoUSD = 150.0)) as AppResult.Success).data
        assertEquals(BigDecimal("0.00"), cierre.diferenciaUSD)
        assertNull(cierre.motivoDiferencia)
        assertEquals(BigDecimal("4.50"), cierre.saldoFinalUSD)
        assertEquals(11L, cierre.secuenciaDispositivo)
        assertEquals(dia.clave, cierre.fecha)
        assertEquals("cierre-1", guardado.captured.uuid)
    }

    @Test
    fun `CA2 - un descuadre exige motivo (MSG_27) y queda registrado`() = runTest {
        assertEquals(AppMessage.MSG_27, (cerrar(CerrarCajaParams(150.0)) as AppResult.Error).message)
        coVerify(exactly = 0) { cierres.guardarCierre(any()) }
        val cierre = (cerrar(CerrarCajaParams(150.0, motivoDiferencia = " Vuelto mal entregado ")) as AppResult.Success).data
        assertEquals(BigDecimal("-4.50"), cierre.diferenciaUSD)
        assertEquals("Vuelto mal entregado", cierre.motivoDiferencia)
    }

    @Test
    fun `CA3 - no se cierra dos veces el mismo dia (MSG_28)`() = runTest {
        coEvery { cierres.obtenerCierre("op-42", dia.clave) } returns AppResult.Success(mockk())
        assertEquals(AppMessage.MSG_28, (cerrar(CerrarCajaParams(154.5)) as AppResult.Error).message)
    }

    @Test
    fun `montos invalidos o entregado mayor que contado son MSG_07`() = runTest {
        listOf(CerrarCajaParams(null), CerrarCajaParams(-1.0), CerrarCajaParams(10.0, entregadoUSD = 11.0)).forEach {
            assertEquals(AppMessage.MSG_07, (cerrar(it) as AppResult.Error).message)
        }
    }

    @Test
    fun `si el guardado falla se libera el correlativo`() = runTest {
        coEvery { cierres.guardarCierre(any()) } returns AppResult.Error(AppMessage.MSG_04)
        assertEquals(AppMessage.MSG_04, (cerrar(CerrarCajaParams(154.5)) as AppResult.Error).message)
        assertEquals(listOf(11L), secuencia.liberadas)
    }

    @Test
    fun `consultar la caja del dia indica si ya esta cerrada`() = runTest {
        val consultar = ConsultarCajaDelDiaUseCase(auth, cierres, cuadre, reloj)
        assertFalse((consultar() as AppResult.Success).data.cerrada)
        coEvery { cierres.obtenerCierre("op-42", dia.clave) } returns AppResult.Success(mockk())
        assertTrue((consultar() as AppResult.Success).data.cerrada)
    }

    @Test
    fun `totales vacios son cero exacto`() {
        val t = TotalesCaja.de(emptyList(), emptyList())
        assertEquals(BigDecimal("0.00"), t.totalCobrado)
        assertEquals(BigDecimal("0.00"), t.totalGastos)
    }

    @Test
    fun `HU-17 CA1 - con la sesion offline caducada no se captura (MSG_29)`() = runTest {
        bloqueoCaptura = AppMessage.MSG_29
        assertEquals(AppMessage.MSG_29, (cerrar(CerrarCajaParams(154.5)) as AppResult.Error).message)
    }
}
