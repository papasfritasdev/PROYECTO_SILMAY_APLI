package ec.silmay.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import ec.silmay.app.domain.model.EstadoSincronizacion
import ec.silmay.app.presentation.comun.Formatos
import ec.silmay.app.presentation.sincronizacion.DatosBarraSincronizacion
import ec.silmay.app.presentation.sincronizacion.LocalBarraSincronizacion
import ec.silmay.app.ui.componentes.BarraSincronizacion
import ec.silmay.app.ui.componentes.BotonPrimario
import ec.silmay.app.ui.componentes.CampoCalculado
import ec.silmay.app.ui.componentes.CampoNumerico
import ec.silmay.app.ui.componentes.CampoSeleccion
import ec.silmay.app.ui.componentes.CampoTexto
import ec.silmay.app.ui.componentes.SelectorOpciones
import ec.silmay.app.ui.componentes.SilmayScaffold
import ec.silmay.app.ui.theme.SilmayTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** HU-20a: el sistema de diseño cumple las medidas y comportamientos de la guía de estilo. */
@RunWith(AndroidJUnit4::class)
class ComponentesSilmayTest {

    @get:Rule
    val regla = createComposeRule()

    private val ultimoEnvio = 1_765_480_000_000L

    @Test
    fun botonPrimarioMide56dpYDeshabilitadoNoResponde() {
        var clics = 0
        var habilitado by mutableStateOf(true)
        regla.setContent {
            SilmayTheme { BotonPrimario("Iniciar jornada", onClick = { clics++ }, habilitado = habilitado) }
        }
        regla.onNode(hasClickAction()).assertHeightIsAtLeast(56.dp).performClick()
        assertEquals(1, clics)

        habilitado = false
        regla.onNode(hasClickAction()).assertIsNotEnabled()
    }

    @Test
    fun barraSinSenalMuestraPendientesUltimoEnvioYSeTocaParaSincronizar() {
        var solicitudes = 0
        regla.setContent {
            SilmayTheme {
                BarraSincronizacion(
                    DatosBarraSincronizacion(
                        online = false,
                        estado = EstadoSincronizacion(pendientes = 4, ultimaSincronizacionMillis = ultimoEnvio),
                        onSincronizar = { solicitudes++ }
                    )
                )
            }
        }
        regla.onNodeWithText("Sin señal · 4 pendientes · último envío ${Formatos.hora(ultimoEnvio)}")
            .assertIsDisplayed()
        regla.onNode(hasClickAction()).assertHeightIsAtLeast(48.dp).assertHasClickAction().performClick()
        assertEquals(1, solicitudes)
    }

    @Test
    fun barraPriorizaRechazadosYUsaSingular() {
        regla.setContent {
            SilmayTheme {
                BarraSincronizacion(DatosBarraSincronizacion(true, EstadoSincronizacion(pendientes = 1, rechazados = 1)) {})
            }
        }
        regla.onNodeWithText("1 registro rechazado · revise sus registros").assertIsDisplayed()
    }

    @Test
    fun barraConRechazadosAbreMisRegistrosYSinRechazadosSincroniza() {
        var estado by mutableStateOf(EstadoSincronizacion(rechazados = 1))
        var vistas = 0
        var sincronizaciones = 0
        regla.setContent {
            SilmayTheme {
                BarraSincronizacion(
                    DatosBarraSincronizacion(true, estado, onVerRegistros = { vistas++ }) { sincronizaciones++ }
                )
            }
        }
        regla.onNodeWithText("1 registro rechazado · revise sus registros").performClick()
        assertEquals(1, vistas)
        assertEquals(0, sincronizaciones)

        estado = EstadoSincronizacion(pendientes = 1)
        regla.onNodeWithText("Enviando · 1 pendiente").performClick()
        assertEquals(1, vistas)
        assertEquals(1, sincronizaciones)
    }

    @Test
    fun barraAlDiaYEnviando() {
        var estado by mutableStateOf(EstadoSincronizacion())
        regla.setContent { SilmayTheme { BarraSincronizacion(DatosBarraSincronizacion(true, estado) {}) } }
        regla.onNodeWithText("Todo sincronizado").assertIsDisplayed()

        estado = EstadoSincronizacion(pendientes = 1)
        regla.onNodeWithText("Enviando · 1 pendiente").assertIsDisplayed()
    }

    @Test
    fun campoNumericoConBotonesDe56dpYCompatibleConComa() {
        var valor by mutableStateOf("1250.0")
        regla.setContent {
            SilmayTheme { CampoNumerico("Horómetro", valor, onCambio = { valor = it }, paso = 0.1) }
        }
        regla.onNodeWithContentDescription("Aumentar Horómetro").assertHeightIsAtLeast(56.dp).performClick()
        regla.waitForIdle()
        assertEquals("1250.1", valor)
        regla.onNodeWithContentDescription("Disminuir Horómetro").assertHeightIsAtLeast(56.dp).performClick()
        regla.onNodeWithContentDescription("Disminuir Horómetro").performClick()
        regla.waitForIdle()
        assertEquals("1249.9", valor)

        valor = ""
        regla.onNodeWithContentDescription("Horómetro").performTextInput("12,5")
        regla.waitForIdle()
        assertEquals("12.5", valor)
    }

    @Test
    fun campoCalculadoNoEsEditableYAnunciaQueLoCalculaElSistema() {
        regla.setContent { SilmayTheme { CampoCalculado("Horas efectivas", "7,5", unidad = "h") } }
        regla.onNodeWithContentDescription("Horas efectivas: 7,5 h. Calculado por el sistema")
            .assertIsDisplayed()
            .assert(SemanticsMatcher.keyNotDefined(SemanticsActions.SetText))
    }

    @Test
    fun seleccionArrancaSinPreseleccion() {
        regla.setContent {
            SilmayTheme {
                CampoSeleccion("Cliente", listOf("Áridos del Sur"), seleccionado = null, textoDe = { it }, onSeleccion = {})
            }
        }
        regla.onNode(hasText("Seleccione…")).assertIsDisplayed()
    }

    @Test
    fun contrasenaOcultaSePuedeMostrar() {
        regla.setContent {
            SilmayTheme { CampoTexto("Contraseña", "secreta1", onCambio = {}, esContrasena = true) }
        }
        regla.onNodeWithContentDescription("Mostrar contraseña").assertHeightIsAtLeast(48.dp).performClick()
        regla.onNodeWithContentDescription("Ocultar contraseña").assertIsDisplayed()
    }

    @Test
    fun scaffoldMuestraLaBarraSoloConSesion() {
        var datos by mutableStateOf<DatosBarraSincronizacion?>(null)
        regla.setContent {
            SilmayTheme {
                CompositionLocalProvider(LocalBarraSincronizacion provides datos) {
                    SilmayScaffold(titulo = "Despacho", onVolver = {}) { Text("contenido") }
                }
            }
        }
        regla.onNodeWithText("Despacho").assertIsDisplayed()
        regla.onNodeWithContentDescription("Volver").assertHeightIsAtLeast(48.dp)
        regla.onNodeWithText("Todo sincronizado").assertDoesNotExist()

        datos = DatosBarraSincronizacion(true, EstadoSincronizacion()) {}
        regla.onNodeWithText("Todo sincronizado").assertIsDisplayed()
    }

    @Test
    fun selectorSinPreseleccionConSeleccionUnicaYObjetivosDe56dp() {
        var elegido by mutableStateOf<String?>(null)
        val opciones = listOf("Combustible", "Viáticos", "Repuestos", "Otros")
        regla.setContent {
            SilmayTheme {
                SelectorOpciones("Rubro", opciones, elegido, textoDe = { it }, onSeleccion = { elegido = it })
            }
        }
        opciones.forEach { regla.onNodeWithText(it).assertIsNotSelected().assertHeightIsAtLeast(56.dp) }
        regla.onNodeWithText("Repuestos").performClick()
        regla.onNodeWithText("Repuestos").assertIsSelected()
        regla.onNodeWithText("Otros").assertIsNotSelected()
        assertEquals("Repuestos", elegido)
    }
}
