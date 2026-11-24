package ec.silmay.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

/**
 * Esquema "Exterior" (guía §2.3): claro y de alto contraste para pleno sol. Sin color
 * dinámico (la identidad no depende del fondo de pantalla del teléfono) y sin seguir el
 * modo oscuro del sistema; el modo "Cabina" se difiere al Sprint 5.
 */
internal val EsquemaExterior = lightColorScheme(
    primary = PaletaSilmay.Ambar500,
    onPrimary = PaletaSilmay.Basalto900,
    primaryContainer = PaletaSilmay.Ambar100,
    onPrimaryContainer = PaletaSilmay.Basalto900,
    secondary = PaletaSilmay.Acero700,
    onSecondary = PaletaSilmay.Blanco,
    secondaryContainer = PaletaSilmay.Arena100,
    onSecondaryContainer = PaletaSilmay.Basalto900,
    tertiary = PaletaSilmay.AzulAcero600,
    onTertiary = PaletaSilmay.Blanco,
    tertiaryContainer = PaletaSilmay.InfoFondo,
    onTertiaryContainer = PaletaSilmay.AzulAcero600,
    background = PaletaSilmay.Arena50,
    onBackground = PaletaSilmay.Basalto900,
    surface = PaletaSilmay.Blanco,
    onSurface = PaletaSilmay.Basalto900,
    surfaceVariant = PaletaSilmay.Arena100,
    onSurfaceVariant = PaletaSilmay.Pizarra600,
    surfaceTint = PaletaSilmay.Blanco,
    inverseSurface = PaletaSilmay.Grafito800,
    inverseOnSurface = PaletaSilmay.Blanco,
    inversePrimary = PaletaSilmay.Ambar500,
    outline = PaletaSilmay.Pizarra600,
    outlineVariant = PaletaSilmay.Piedra300,
    error = PaletaSilmay.Peligro700,
    onError = PaletaSilmay.Blanco,
    errorContainer = PaletaSilmay.PeligroFondo,
    onErrorContainer = PaletaSilmay.Peligro700,
    scrim = PaletaSilmay.Basalto900,
    surfaceBright = PaletaSilmay.Blanco,
    surfaceDim = PaletaSilmay.Arena100,
    surfaceContainerLowest = PaletaSilmay.Blanco,
    surfaceContainerLow = PaletaSilmay.Blanco,
    surfaceContainer = PaletaSilmay.Blanco,
    surfaceContainerHigh = PaletaSilmay.Arena50,
    surfaceContainerHighest = PaletaSilmay.Arena100
)

@Composable
fun SilmayTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = EsquemaExterior,
        typography = Typography,
        content = content
    )
}
