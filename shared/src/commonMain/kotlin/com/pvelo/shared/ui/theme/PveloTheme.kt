package com.pvelo.shared.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.pvelo.domain.model.ThemeMode
import com.pvelo.shared.generated.resources.Res
import com.pvelo.shared.generated.resources.ibmplexsans_regular
import com.pvelo.shared.generated.resources.instrumentserif_regular
import org.jetbrains.compose.resources.Font

val Ink = Color(0xFF10141A)
val Graphite = Color(0xFF1C232B)
val Steel = Color(0xFF5B6572)
val Fog = Color(0xFFE6EBF0)
val Paper = Color(0xFFF5F7F9)
val Signal = Color(0xFF1FA971)
val SignalDeep = Color(0xFF147A50)
val MistLine = Color(0xFFCED7E0)

/** Brighter accent for dark surfaces — same brand green, higher luminance. */
val SignalNight = Color(0xFF3DDB96)

private val PveloLightColors = lightColorScheme(
    primary = Signal,
    onPrimary = Color.White,
    secondary = Graphite,
    onSecondary = Color.White,
    tertiary = Steel,
    background = Paper,
    onBackground = Ink,
    surface = Color.White,
    onSurface = Ink,
    surfaceVariant = Fog,
    onSurfaceVariant = Steel,
    outline = MistLine,
)

private val PveloDarkColors = darkColorScheme(
    primary = SignalNight,
    onPrimary = Color(0xFF062416),
    secondary = Color(0xFF2A323C),
    onSecondary = Color(0xFFF2F5F8),
    tertiary = Color(0xFFB0BBC8),
    background = Color(0xFF0B0F14),
    onBackground = Color(0xFFF2F5F8),
    surface = Color(0xFF141A21),
    onSurface = Color(0xFFF2F5F8),
    surfaceVariant = Color(0xFF1C2430),
    onSurfaceVariant = Color(0xFFB8C2CE),
    outline = Color(0xFF3A4654),
)

@Composable
private fun pveloTypography(contentColor: Color): Typography {
    val display = FontFamily(Font(Res.font.instrumentserif_regular))
    val body = FontFamily(Font(Res.font.ibmplexsans_regular))
    return Typography(
        displayLarge = TextStyle(
            fontFamily = display,
            fontWeight = FontWeight.Normal,
            fontSize = 56.sp,
            lineHeight = 58.sp,
            letterSpacing = (-1.2).sp,
            color = contentColor,
        ),
        headlineMedium = TextStyle(
            fontFamily = display,
            fontWeight = FontWeight.Normal,
            fontSize = 30.sp,
            letterSpacing = (-0.4).sp,
            color = contentColor,
        ),
        titleLarge = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.SemiBold,
            fontSize = 18.sp,
            letterSpacing = 0.1.sp,
            color = contentColor,
        ),
        bodyLarge = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.Normal,
            fontSize = 16.sp,
            lineHeight = 24.sp,
            color = contentColor,
        ),
        bodyMedium = TextStyle(
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Normal,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            color = contentColor,
        ),
        labelLarge = TextStyle(
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            letterSpacing = 0.4.sp,
            color = contentColor,
        ),
    )
}

@Composable
fun PveloTheme(
    themeMode: ThemeMode = ThemeMode.System,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
        ThemeMode.System -> isSystemInDarkTheme()
    }
    val scheme = if (dark) PveloDarkColors else PveloLightColors
    MaterialTheme(
        colorScheme = scheme,
        typography = pveloTypography(scheme.onBackground),
    ) {
        // Material3 does not set this outside Surface; without it Text falls back to black.
        CompositionLocalProvider(LocalContentColor provides scheme.onBackground) {
            content()
        }
    }
}

@Composable
fun PveloBackground(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.background.luminance() < 0.5f
    // Static gradient — continuous animated brushes were forcing full-screen redraws
    // and made Android feel janky / unresponsive during imports and compression.
    val colors = if (dark) {
        listOf(
            Color(0xFF0B0F14),
            Color(0xFF10161D),
            Color(0xFF0E1714),
        )
    } else {
        listOf(
            Color(0xFFF3F6F8),
            Color(0xFFE7EEF2),
            Color(0xFFDDE8E3),
        )
    }
    val line = scheme.outline

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colors = colors,
                    start = Offset(0f, 180f),
                    end = Offset(1100f, 920f),
                ),
            ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to Color.Transparent,
                            0.55f to Color.Transparent,
                            0.56f to line.copy(alpha = if (dark) 0.45f else 0.35f),
                            0.57f to Color.Transparent,
                            1f to Color.Transparent,
                        ),
                    ),
                ),
        )
        CompositionLocalProvider(LocalContentColor provides scheme.onBackground) {
            content()
        }
    }
}
