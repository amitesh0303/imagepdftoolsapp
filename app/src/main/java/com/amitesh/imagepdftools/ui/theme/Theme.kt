package com.amitesh.imagepdftools.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val Indigo = Color(0xFF2F4B7C)
private val IndigoLight = Color(0xFF7A93C7)
private val Teal = Color(0xFF2E7D6F)
private val Amber = Color(0xFFB4690E)

private val LightColors = lightColorScheme(
    primary = Indigo,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE4F6),
    onPrimaryContainer = Color(0xFF14243D),
    secondary = Teal,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCFE9E2),
    onSecondaryContainer = Color(0xFF0C302A),
    tertiary = Amber,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFCE4C4),
    onTertiaryContainer = Color(0xFF3A2200),
    background = Color(0xFFF9FAFC),
    onBackground = Color(0xFF1A1C1F),
    surface = Color(0xFFF9FAFC),
    onSurface = Color(0xFF1A1C1F),
    surfaceVariant = Color(0xFFE3E6EC),
    onSurfaceVariant = Color(0xFF44474E),
    outline = Color(0xFF74777F),
    error = Color(0xFFB3261E),
    onError = Color.White,
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
)

private val DarkColors = darkColorScheme(
    primary = IndigoLight,
    onPrimary = Color(0xFF11213A),
    primaryContainer = Color(0xFF3B537F),
    onPrimaryContainer = Color(0xFFDCE4F6),
    secondary = Color(0xFF8FD2C4),
    onSecondary = Color(0xFF00382F),
    secondaryContainer = Color(0xFF1F5147),
    onSecondaryContainer = Color(0xFFCFE9E2),
    tertiary = Color(0xFFF3BF74),
    onTertiary = Color(0xFF432C00),
    tertiaryContainer = Color(0xFF7A4E05),
    onTertiaryContainer = Color(0xFFFCE4C4),
    background = Color(0xFF121316),
    onBackground = Color(0xFFE3E2E6),
    surface = Color(0xFF121316),
    onSurface = Color(0xFFE3E2E6),
    surfaceVariant = Color(0xFF44474E),
    onSurfaceVariant = Color(0xFFC4C6CF),
    outline = Color(0xFF8E9099),
)

private val AppTypography = Typography(
    headlineSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
)

@Composable
fun ImagePdfToolsTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val colors = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        darkTheme -> DarkColors
        else -> LightColors
    }
    MaterialTheme(
        colorScheme = colors,
        typography = AppTypography,
        content = content,
    )
}
