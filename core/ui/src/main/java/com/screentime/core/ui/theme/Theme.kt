package com.screentime.core.ui.theme

import android.app.Activity
import android.provider.Settings
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

/*
 * Tela Leve — design system Material 3 Expressive (Android 16)
 * -----------------------------------------------------------------
 * Direcao: "calmo e preciso" com a energia do M3 Expressive. A paleta azul
 * de marca ocupa os 48 papeis do ColorScheme (inclusive os 12 tons fixos),
 * a tipografia tem variantes *Emphasized* para os momentos editoriais, as
 * formas alternam entre tokens arredondados e MaterialShapes (poligonos),
 * e o movimento usa os tokens de MaterialTheme.motionScheme (springs).
 *
 * Acessibilidade: quando o sistema pede "Remover animacoes"
 * (ANIMATOR_DURATION_SCALE == 0), trocamos o esquema Expressive por um
 * esquema com snap() -- tudo continua legivel, sem movimento.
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
    inversePrimary = OceanSoft,

    secondary = Azure,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDCEBFA),
    onSecondaryContainer = Color(0xFF123A5C),

    tertiary = Lagoon,
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFD0EDF7),
    onTertiaryContainer = Color(0xFF073543),

    error = Clay,
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),

    background = Color(0xFFF3F7FC),
    onBackground = Color(0xFF0F1B28),
    surface = Color(0xFFF8FBFF),
    onSurface = Color(0xFF0F1B28),
    surfaceVariant = Color(0xFFE3ECF6),
    onSurfaceVariant = Color(0xFF47566B),
    surfaceTint = Ocean,

    inverseSurface = Color(0xFF26323F),
    inverseOnSurface = Color(0xFFEEF3FA),
    outline = Color(0xFF74849A),
    outlineVariant = Color(0xFFD7E2EE),
    scrim = Color(0xFF000000),

    // Profundidade por niveis de container (sem sombras/opacidade)
    surfaceBright = Color(0xFFF8FBFF),
    surfaceDim = Color(0xFFD9E4F0),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF7FAFE),
    surfaceContainer = Color(0xFFEEF4FB),
    surfaceContainerHigh = Color(0xFFE7EFF8),
    surfaceContainerHighest = Color(0xFFDFE9F4),

    // Tons fixos (nao mudam entre claro/escuro)
    primaryFixed = Color(0xFFD7E7FA),
    primaryFixedDim = OceanSoft,
    onPrimaryFixed = Color(0xFF0B2F52),
    onPrimaryFixedVariant = Color(0xFF17497A),

    secondaryFixed = Color(0xFFDCEBFA),
    secondaryFixedDim = AzureSoft,
    onSecondaryFixed = Color(0xFF0D2C44),
    onSecondaryFixedVariant = Color(0xFF2C5A85),

    tertiaryFixed = Color(0xFFD0EDF7),
    tertiaryFixedDim = Color(0xFF86CFE6),
    onTertiaryFixed = Color(0xFF073543),
    onTertiaryFixedVariant = Color(0xFF17566A)
)

private val DarkColorScheme = darkColorScheme(
    primary = OceanSoft,
    onPrimary = Color(0xFF06294B),
    primaryContainer = Color(0xFF0F3F6A),
    onPrimaryContainer = Color(0xFFD3E6FF),
    inversePrimary = Ocean,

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
    surface = Color(0xFF0F1722),
    onSurface = Color(0xFFE2EAF3),
    surfaceVariant = Color(0xFF1E2A36),
    onSurfaceVariant = Color(0xFFA7B6C6),
    surfaceTint = OceanSoft,

    inverseSurface = Color(0xFFE2EAF3),
    inverseOnSurface = Color(0xFF1C2833),
    outline = Color(0xFF8A9DB0),
    outlineVariant = Color(0xFF2A3644),
    scrim = Color(0xFF000000),

    surfaceBright = Color(0xFF27323F),
    surfaceDim = Color(0xFF0B1119),
    surfaceContainerLowest = Color(0xFF070C12),
    surfaceContainerLow = Color(0xFF121A24),
    surfaceContainer = Color(0xFF16202B),
    surfaceContainerHigh = Color(0xFF1C2733),
    surfaceContainerHighest = Color(0xFF23303D),

    primaryFixed = Color(0xFFD7E7FA),
    primaryFixedDim = OceanSoft,
    onPrimaryFixed = Color(0xFF0B2F52),
    onPrimaryFixedVariant = Color(0xFF17497A),

    secondaryFixed = Color(0xFFDCEBFA),
    secondaryFixedDim = AzureSoft,
    onSecondaryFixed = Color(0xFF0D2C44),
    onSecondaryFixedVariant = Color(0xFF2C5A85),

    tertiaryFixed = Color(0xFFD0EDF7),
    tertiaryFixedDim = Color(0xFF86CFE6),
    onTertiaryFixed = Color(0xFF073543),
    onTertiaryFixedVariant = Color(0xFF17566A)
)

/** Esquema de movimento para quando o sistema pede para remover animacoes. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private object ReducedMotionScheme : MotionScheme {
    override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> slowEffectsSpec(): FiniteAnimationSpec<T> = snap()
}

@Composable
private fun rememberReduceMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        }.getOrDefault(false)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ScreenTimeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val context = LocalContext.current
    val reduceMotion = rememberReduceMotion()
    val motionScheme = remember(reduceMotion) {
        if (reduceMotion) ReducedMotionScheme else MotionScheme.expressive()
    }

    SideEffect {
        val activity = (context as? Activity) ?: return@SideEffect
        val window = activity.window
        runCatching {
            // Edge-to-edge: as barras do sistema sao transparentes e o
            // conteudo desenha atras; so ajustamos o contraste dos icones.
            WindowCompat.getInsetsController(window, window.decorView)
                .isAppearanceLightStatusBars = !darkTheme
            WindowCompat.getInsetsController(window, window.decorView)
                .isAppearanceLightNavigationBars = !darkTheme
        }
    }

    MaterialExpressiveTheme(
        colorScheme = colorScheme,
        motionScheme = motionScheme,
        typography = Typography,
        shapes = Shapes,
        content = content
    )
}

/*
 * Tipografia editorial: titulos apertados e pesados, corpo leve e legivel.
 * As variantes *Emphasized* (peso maior) sao reservadas para heroes,
 * cabecalhos e numeros-chave -- o contraste cria o ritmo visual do app.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
val Typography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold,
        fontSize = 52.sp, lineHeight = 56.sp, letterSpacing = (-1.6).sp
    ),
    displayMedium = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold,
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
        fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold,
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
    ),
    displayLargeEmphasized = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.ExtraBold,
        fontSize = 56.sp, lineHeight = 60.sp, letterSpacing = (-1.8).sp
    ),
    displayMediumEmphasized = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.ExtraBold,
        fontSize = 46.sp, lineHeight = 50.sp, letterSpacing = (-1.4).sp
    ),
    displaySmallEmphasized = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.ExtraBold,
        fontSize = 38.sp, lineHeight = 44.sp, letterSpacing = (-1.0).sp
    ),
    headlineLargeEmphasized = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.ExtraBold,
        fontSize = 32.sp, lineHeight = 38.sp, letterSpacing = (-0.6).sp
    ),
    headlineMediumEmphasized = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.ExtraBold,
        fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.4).sp
    ),
    headlineSmallEmphasized = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold,
        fontSize = 24.sp, lineHeight = 30.sp, letterSpacing = (-0.2).sp
    ),
    titleLargeEmphasized = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold,
        fontSize = 20.sp, lineHeight = 26.sp, letterSpacing = (-0.2).sp
    ),
    titleMediumEmphasized = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold,
        fontSize = 16.sp, lineHeight = 22.sp, letterSpacing = 0.sp
    ),
    titleSmallEmphasized = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold,
        fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.1.sp
    ),
    bodyLargeEmphasized = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium,
        fontSize = 15.sp, lineHeight = 22.sp, letterSpacing = 0.1.sp
    ),
    bodyMediumEmphasized = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium,
        fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.1.sp
    ),
    bodySmallEmphasized = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium,
        fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.2.sp
    ),
    labelLargeEmphasized = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold,
        fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.1.sp
    ),
    labelMediumEmphasized = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold,
        fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.3.sp
    ),
    labelSmallEmphasized = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold,
        fontSize = 11.sp, lineHeight = 15.sp, letterSpacing = 0.4.sp
    )
)

/*
 * Formas: raios generosos no nivel de container (One UI) e contraste
 * deliberado -- pilulas para chips, poligonos (MaterialShapes) em icones
 * e decoracoes, 28-36dp para cartoes.
 */
val Shapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp)
)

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
