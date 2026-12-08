package com.screentime.core.ui.theme

import android.app.Activity
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

/*
 * Tela Leve design system
 * -----------------------
 * Direcao: "calmo e preciso" -- a suavidade do Samsung One UI (raios grandes,
 * superficies em camadas, bastante respiro) combinada com minimalismo premium
 * (paleta contida, tipografia editorial, profundidade sutil em vez de sombras).
 *
 * Personalidade: serena, confiavel, artesanal. O verde-pinho profundo e a cor
 * de marca; areia quente aparece so em momentos de destaque. Nada de gradientes
 * chamativos ou cartoes iguais em toda parte.
 */

// ------- Paleta base (nao use direto nas telas; use MaterialTheme.colorScheme) -------
private val Pine = Color(0xFF2F6B57)
private val PineDeep = Color(0xFF1E4A3B)
private val PineSoft = Color(0xFF8FC9AE)
private val Sand = Color(0xFFC08A4E)
private val SandSoft = Color(0xFFE0B784)
private val Sky = Color(0xFF5D7E96)
private val Clay = Color(0xFFB8533F)

private val LightColorScheme = lightColorScheme(
    primary = Pine,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDCEAE3),
    onPrimaryContainer = Color(0xFF16352A),

    secondary = Sand,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF6E8D8),
    onSecondaryContainer = Color(0xFF4A2F12),

    tertiary = Sky,
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFDEE9F0),
    onTertiaryContainer = Color(0xFF1E3543),

    error = Clay,
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF7E1DC),
    onErrorContainer = Color(0xFF5B1F15),

    background = Color(0xFFF4F5F7),
    onBackground = Color(0xFF171C19),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF171C19),
    surfaceVariant = Color(0xFFEDF0F2),
    onSurfaceVariant = Color(0xFF5A6360),
    surfaceTint = Pine,

    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFAFBFC),
    surfaceContainer = Color(0xFFF1F3F5),
    surfaceContainerHigh = Color(0xFFEBEEF1),
    surfaceContainerHighest = Color(0xFFE4E8EB),

    outline = Color(0xFF8A938F),
    outlineVariant = Color(0xFFE1E6E3),
    inverseSurface = Color(0xFF2B322E),
    inverseOnSurface = Color(0xFFEFF2EF),
    inversePrimary = PineSoft,
    scrim = Color(0xFF000000)
)

private val DarkColorScheme = darkColorScheme(
    primary = PineSoft,
    onPrimary = Color(0xFF0F2A20),
    primaryContainer = Color(0xFF234436),
    onPrimaryContainer = Color(0xFFCBE9DA),

    secondary = SandSoft,
    onSecondary = Color(0xFF3C2A14),
    secondaryContainer = Color(0xFF4A3722),
    onSecondaryContainer = Color(0xFFF7E3CB),

    tertiary = Color(0xFFA3C0D4),
    onTertiary = Color(0xFF16262F),
    tertiaryContainer = Color(0xFF2B4454),
    onTertiaryContainer = Color(0xFFD6E6F1),

    error = Color(0xFFF0A99B),
    onError = Color(0xFF4A150C),
    errorContainer = Color(0xFF4A241C),
    onErrorContainer = Color(0xFFF7DAD3),

    background = Color(0xFF0D100F),
    onBackground = Color(0xFFE7ECE8),
    surface = Color(0xFF141917),
    onSurface = Color(0xFFE7ECE8),
    surfaceVariant = Color(0xFF232A26),
    onSurfaceVariant = Color(0xFFA9B2AD),
    surfaceTint = PineSoft,

    surfaceContainerLowest = Color(0xFF0A0D0C),
    surfaceContainerLow = Color(0xFF161B19),
    surfaceContainer = Color(0xFF1B211E),
    surfaceContainerHigh = Color(0xFF222925),
    surfaceContainerHighest = Color(0xFF2A322D),

    outline = Color(0xFF717A75),
    outlineVariant = Color(0xFF2C332F),
    inverseSurface = Color(0xFFE7ECE8),
    inverseOnSurface = Color(0xFF2B322E),
    inversePrimary = Pine,
    scrim = Color(0xFF000000)
)

@Composable
fun ScreenTimeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val context = LocalContext.current

    SideEffect {
        val activity = (context as? Activity) ?: return@SideEffect
        val window = activity.window
        runCatching {
            window.statusBarColor = colorScheme.background.toArgb()
            window.navigationBarColor = colorScheme.background.toArgb()
            WindowCompat.getInsetsController(window, window.decorView)
                .isAppearanceLightStatusBars = !darkTheme
            WindowCompat.getInsetsController(window, window.decorView)
                .isAppearanceLightNavigationBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = Shapes,
        content = content
    )
}

/*
 * Tipografia editorial: titulos apertados e pesados, corpo leve e legivel.
 * O contraste entre peso ExtraBold (numeros/h�rois) e Medium (rotulos)
 * cria o ritmo visual que separa um app desenhado de um template.
 */
val Typography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.ExtraBold,
        fontSize = 52.sp, lineHeight = 56.sp, letterSpacing = (-1.6).sp
    ),
    displayMedium = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.ExtraBold,
        fontSize = 42.sp, lineHeight = 46.sp, letterSpacing = (-1.2).sp
    ),
    displaySmall = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold,
        fontSize = 34.sp, lineHeight = 40.sp, letterSpacing = (-0.8).sp
    ),
    headlineLarge = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold,
        fontSize = 30.sp, lineHeight = 36.sp, letterSpacing = (-0.5).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold,
        fontSize = 26.sp, lineHeight = 32.sp, letterSpacing = (-0.4).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp, lineHeight = 28.sp, letterSpacing = (-0.2).sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp, lineHeight = 26.sp, letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp, lineHeight = 22.sp, letterSpacing = 0.sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.1.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal,
        fontSize = 15.sp, lineHeight = 22.sp, letterSpacing = 0.1.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal,
        fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.1.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal,
        fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.2.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.1.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.3.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium,
        fontSize = 11.sp, lineHeight = 15.sp, letterSpacing = 0.4.sp
    )
)

/*
 * Formas: raios generosos no nivel de container (One UI) e contraste
 * deliberado -- pilulas para chips, squircle para icones, 26-32dp para cartoes.
 */
val Shapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

/** Tokens de movimento -- springs, nunca tweens. */
object LeveMotion {
    /** Posicao, tamanho, escala, rotacao. */
    val spatial: SpringSpec<Float> = spring(dampingRatio = 0.78f, stiffness = 380f)
    /** Elementos grandes (transicoes de tela, sheets). */
    val spatialSlow: SpringSpec<Float> = spring(dampingRatio = 0.82f, stiffness = 220f)
    /** Pequenos controles (switches, chips). */
    val spatialFast: SpringSpec<Float> = spring(dampingRatio = 0.75f, stiffness = 650f)
    /** Cor e opacidade -- criticamente amortecido, nunca passa do alvo. */
    val effects: SpringSpec<Float> = spring(dampingRatio = 1f, stiffness = 900f)
}

/** Espacamento consistente (4dp base). */
object LeveSpacing {
    val screen = 20.dp
    val section = 24.dp
    val item = 12.dp
    val tight = 8.dp
    val loose = 32.dp
}

/* Compatibilidade com telas existentes. */
object BrandColors {
    val Green = Pine
    val GreenLight = PineSoft
    val GreenDark = PineDeep
    val Accent = Sand
    val Success = Pine
    val Warning = Sand
    val Info = Sky
    val Danger = Clay
    val Ink = Color(0xFF171C19)
    val Mist = Color(0xFFF4F5F7)
}
