package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val CloudDarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = CloudNavy950,
    primaryContainer = CyanContainerDark,
    onPrimaryContainer = CyanContainerLight,
    secondary = AuroraMint,
    onSecondary = CloudNavy950,
    secondaryContainer = MintContainerDark,
    onSecondaryContainer = MintContainerLight,
    tertiary = SolarAmber,
    onTertiary = CloudNavy950,
    background = CloudNavy950,
    onBackground = TextOnDark,
    surface = CloudNavy900,
    onSurface = TextOnDark,
    surfaceVariant = CloudNavy800,
    onSurfaceVariant = TextMutedDark,
    surfaceContainerLowest = CloudNavy950,
    surfaceContainerLow = CloudNavy900,
    surfaceContainer = CloudNavy800,
    surfaceContainerHigh = CloudNavy700,
    outline = Color(0xFF284D7E),
    outlineVariant = Color(0xFF1A355B),
    error = CoralAlert,
    onError = Color.White,
    errorContainer = CoralDark,
    onErrorContainer = Color(0xFFFFDAD6)
)

private val CloudLightColorScheme = lightColorScheme(
    primary = DeepCyan,
    onPrimary = Color.White,
    primaryContainer = CyanContainerLight,
    onPrimaryContainer = CloudNavy900,
    secondary = DeepMint,
    onSecondary = Color.White,
    secondaryContainer = MintContainerLight,
    onSecondaryContainer = CloudNavy950,
    tertiary = Color(0xFFB36B00),
    onTertiary = Color.White,
    background = CloudSlate50,
    onBackground = TextOnLight,
    surface = Color.White,
    onSurface = TextOnLight,
    surfaceVariant = CloudSlate100,
    onSurfaceVariant = TextMutedLight,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = CloudSlate50,
    surfaceContainer = CloudSlate100,
    surfaceContainerHigh = Color(0xFFDCE9F8),
    outline = Color(0xFF9EB5D1),
    outlineVariant = Color(0xFFD0E0F2),
    error = Color(0xFFBA1A1A),
    onError = Color.White
)

private val CloudShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun CloudDroidTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) CloudDarkColorScheme else CloudLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = CloudTypography,
        shapes = CloudShapes,
        content = content
    )
}
