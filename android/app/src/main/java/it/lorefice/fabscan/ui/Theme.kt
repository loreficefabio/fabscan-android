package it.lorefice.fabscan.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val LightColors = lightColorScheme(
    primary = Color(0xFFE2583E),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFDE3DA),
    onPrimaryContainer = Color(0xFFC2412A),
    secondary = Color(0xFF7A4C3C),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF5EBE4),
    onSecondaryContainer = Color(0xFF7A4C3C),
    tertiary = Color(0xFF8A5A44),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFF5EBE4),
    onTertiaryContainer = Color(0xFF7A4C3C),
    background = Color(0xFFFBF7F4),
    onBackground = Color(0xFF2B1D17),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF2B1D17),
    surfaceVariant = Color(0xFFF5EBE4),
    onSurfaceVariant = Color(0xFF7A4C3C),
    surfaceTint = Color(0xFFE2583E),
    outline = Color(0xFFF0E4DC),
    outlineVariant = Color(0xFFF5EBE4),
    inverseSurface = Color(0xFF2B1D17),
    inverseOnSurface = Color(0xFFF6EAE4),
    inversePrimary = Color(0xFFF07A61),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFBF7F4),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFF5EBE4),
    surfaceContainerHighest = Color(0xFFF0E4DC),
    scrim = Color(0xFF000000),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFF07A61),
    onPrimary = Color(0xFF401508),
    primaryContainer = Color(0xFF4A2219),
    onPrimaryContainer = Color(0xFFF6C9BB),
    secondary = Color(0xFFC9A99C),
    onSecondary = Color(0xFF241A17),
    secondaryContainer = Color(0xFF33241F),
    onSecondaryContainer = Color(0xFFC9A99C),
    tertiary = Color(0xFFC9A99C),
    onTertiary = Color(0xFF241A17),
    tertiaryContainer = Color(0xFF33241F),
    onTertiaryContainer = Color(0xFFC9A99C),
    background = Color(0xFF1A1210),
    onBackground = Color(0xFFF6EAE4),
    surface = Color(0xFF241A17),
    onSurface = Color(0xFFF6EAE4),
    surfaceVariant = Color(0xFF33241F),
    onSurfaceVariant = Color(0xFFC9A99C),
    surfaceTint = Color(0xFFF07A61),
    outline = Color(0xFF3D2C26),
    outlineVariant = Color(0xFF33241F),
    inverseSurface = Color(0xFFF6EAE4),
    inverseOnSurface = Color(0xFF2B1D17),
    inversePrimary = Color(0xFFE2583E),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    surfaceContainerLowest = Color(0xFF140D0B),
    surfaceContainerLow = Color(0xFF1F1613),
    surfaceContainer = Color(0xFF241A17),
    surfaceContainerHigh = Color(0xFF33241F),
    surfaceContainerHighest = Color(0xFF3D2C26),
    scrim = Color(0xFF000000),
)

private val FabScanTypography = Typography(
    headlineSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.15.sp,
    ),
    titleSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp,
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.15.sp,
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.25.sp,
    ),
    bodySmall = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.4.sp,
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp,
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.5.sp,
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.5.sp,
    ),
)

private val FabScanShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun FabScanTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        typography = FabScanTypography,
        shapes = FabScanShapes,
        content = content,
    )
}
