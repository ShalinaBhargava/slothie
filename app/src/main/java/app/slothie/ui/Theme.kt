package app.slothie.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.slothie.R

/** Warm, dim, bedtime colours. The whole app is dark on purpose: it is meant to be glanced at. */
object Palette {
    val bg = Color(0xFF1B1A17)
    val surface = Color(0xFF26241F)
    val surfaceHigh = Color(0xFF312E27)
    val moss = Color(0xFF8FB996)
    val mossDim = Color(0xFF4F6B55)
    val bark = Color(0xFF6B4F3A)
    val fur = Color(0xFFB49A7C)
    val furLight = Color(0xFFEEDFC8)
    val furDark = Color(0xFF4A3426)
    val ochre = Color(0xFFF5B726)
    val ember = Color(0xFFE97B77)
    val sky = Color(0xFF8BB2DE)
    val text = Color(0xFFF2EFE6)
    val textDim = Color(0xFFB8B2A4)
}

private val scheme = darkColorScheme(
    primary = Palette.moss,
    onPrimary = Palette.bg,
    primaryContainer = Palette.mossDim,
    onPrimaryContainer = Palette.text,
    secondary = Palette.ochre,
    onSecondary = Palette.bg,
    tertiary = Palette.sky,
    error = Palette.ember,
    background = Palette.bg,
    onBackground = Palette.text,
    surface = Palette.surface,
    onSurface = Palette.text,
    surfaceVariant = Palette.surfaceHigh,
    onSurfaceVariant = Palette.textDim,
    surfaceContainer = Palette.surface,
    surfaceContainerHigh = Palette.surfaceHigh,
    outline = Color(0xFF4A463D),
)

/** Fredoka (SIL OFL) for headings and numbers, Inter (SIL OFL) for everything else, as in Kumo. */
val DisplayFamily: FontFamily = FontFamily(
    Font(R.font.fredoka_regular, FontWeight.Normal),
    Font(R.font.fredoka_medium, FontWeight.Medium),
    Font(R.font.fredoka_semibold, FontWeight.SemiBold),
    Font(R.font.fredoka_bold, FontWeight.Bold),
)

val BodyFamily: FontFamily = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
)

private val base = Typography()
private val typography = Typography(
    displayLarge = base.displayLarge.copy(fontFamily = DisplayFamily, fontWeight = FontWeight.SemiBold),
    displayMedium = base.displayMedium.copy(fontFamily = DisplayFamily, fontWeight = FontWeight.SemiBold),
    displaySmall = base.displaySmall.copy(fontFamily = DisplayFamily, fontWeight = FontWeight.SemiBold),
    headlineLarge = base.headlineLarge.copy(fontFamily = DisplayFamily, fontWeight = FontWeight.SemiBold),
    headlineMedium = base.headlineMedium.copy(fontFamily = DisplayFamily, fontWeight = FontWeight.SemiBold),
    headlineSmall = base.headlineSmall.copy(fontFamily = DisplayFamily, fontWeight = FontWeight.SemiBold),
    titleLarge = base.titleLarge.copy(fontFamily = DisplayFamily, fontWeight = FontWeight.SemiBold),
    titleMedium = base.titleMedium.copy(fontFamily = DisplayFamily, fontWeight = FontWeight.SemiBold),
    titleSmall = base.titleSmall.copy(fontFamily = DisplayFamily, fontWeight = FontWeight.SemiBold),
    bodyLarge = base.bodyLarge.copy(fontFamily = BodyFamily, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = base.bodyMedium.copy(fontFamily = BodyFamily, fontSize = 15.sp, lineHeight = 21.sp),
    bodySmall = base.bodySmall.copy(fontFamily = BodyFamily, fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge = base.labelLarge.copy(fontFamily = BodyFamily, fontSize = 14.sp, fontWeight = FontWeight.Medium),
    labelMedium = base.labelMedium.copy(fontFamily = BodyFamily, fontSize = 13.sp, fontWeight = FontWeight.Medium),
    labelSmall = base.labelSmall.copy(fontFamily = BodyFamily, fontSize = 11.sp, fontWeight = FontWeight.Medium),
)

@Composable
fun SlothieTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = typography, content = content)
}
