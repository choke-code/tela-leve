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
 * Personalidade: serena, confiavel, artesanal. O azul-oceano profundo e a cor
 * de marca; superficies em azul claro (quase branco no claro, azul-noite no
 * escuro) carregam o resto. O tom petroleo existe so para dar profundidade a
 * poucos detalhes. Nada de gradientes chamativos ou cartoes iguais em toda parte.
 */

// ------- Paleta base (nao use direto nas telas; use MaterialTheme.colorScheme) -------
private val Ocean = Color(0xFF1B5E9E)        // azul escuro de marca
private val OceanDeep = Color(0xFF0E3F6B)    // azul quase noite
private val OceanSoft = Color(0xFF9CC6F2)    // azul claro (modo escuro)
private val Azure = Color(0xFF4A7FB5)        // azul medio
private val AzureSoft = Color(0xFFA9C6E2)
private val Lagoon = Color(0xFF2A7E9C)       // petroleo, profundidade
private val Clay = Color(0xFFB3261E)         // erro

private val LightColorScheme = lightColorScheme(
    primary = Ocean,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD7E7FA),
    onPrimaryContainer = Color(0xFF0B2F52),

    secondary = Azure,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE1EDFA),
    onSecondaryContainer = Color(0xFF123A5C),

    tertiary = Lagoon,
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFD5EDF6),
    onTertiaryContainer = Color(0xFF073543),

    error = Clay,
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),

    background = Color(0xFFF3F7FC),
    onBackground = Color(0xFF0F1B28),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F1B28),
    surfaceVariant = Color(0xFFE6EEF7),
    onSurfaceVariant = Color(0xFF47566B),
    surfaceTint = Ocean,

    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFAFCFF),
    surfaceContainer = Color(0xFFEFF4FA),
    surfaceContainerHigh = Color(0xFFE9F0F8),
    surfaceContainerHighest = Color(0xFFE1EAF4),

    outline = Color(0xFF7B8A9C),
    outlineVariant = Color(0xFFDAE4EF),
    inverseSurface = Color(0xFF21303F),
    inverseOnSurface = Color(0xFFE9F1F9),
    inversePrimary = OceanSoft,
    scrim = Color(0xFF000000)
)

private val DarkColorScheme = darkColorScheme(
    primary = OceanSoft,
    onPrimary = Color(0xFF06294B),
    primaryContainer = Color(0xFF0F3F6A),
    onPrimaryContainer = Color(0xFFD3E6FF),

    secondary = AzureSoft,
    onSecondary = Color(0xFF0D2C44),
    secondaryContainer = Color(0xFF22415C),
    onSecondaryContainer = Color(0xFFD5E7F7),

    tertiary = Color(0xFF86CFE6),
    onTertiary = Color(0xFF00323F),
    tertiaryContainer = Color(0xFF124A5B),
    onTertiaryContainer = Color(0xFFC4EDF9),

    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),

    background = Color(0xFF0B1119),
    onBackground = Color(0xFFE2EAF3),
    surface = Color(0xFF111823),
    onSurface = Color(0xFFE2EAF3),
    surfaceVariant = Color(0xFF1E2A36),
    onSurfaceVariant = Color(0xFFA7B6C6),
    surfaceTint = OceanSoft,

    surfaceContainerLowest = Color(0xFF070C12),
    surfaceContainerLow = Color(0xFF121A24),
    surfaceContainer = Color(0xFF16202B),
    surfaceContainerHigh = Color(0xFF1C2733),
    surfaceContainerHighest = Color(0xFF23303D),

    outline = Color(0xFF71869A),
    outlineVariant = Color(0xFF25313D),
    inverseSurface = Color(0xFFE2EAF3),
    inverseOnSurface = Color(0xFF1C2833),
    inversePrimary = Ocean,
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
    val Green = Ocean
    val GreenLight = OceanSoft
    val GreenDark = OceanDeep
    val Accent = Azure
    val Success = Color(0xFF2E7D5B)
    val Warning = Color(0xFFB26B1F)
    val Info = Lagoon
    val Danger = Clay
    val Ink = Color(0xFF0F1B28)
    val Mist = Color(0xFFF3F7FC)
}
