package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val RachibFlowColorScheme = darkColorScheme(
    primary = FlowPillWhite,
    onPrimary = FlowPillBlack,
    primaryContainer = StudioSurfaceBright,
    onPrimaryContainer = InkPrimary,
    secondary = FlowCyan,
    onSecondary = Color(0xFF001E28),
    secondaryContainer = FlowCyanMuted,
    onSecondaryContainer = FlowCyanSoft,
    tertiary = StudioSuccess,
    onTertiary = Color(0xFF00291B),
    background = StudioBackground,
    onBackground = InkPrimary,
    surface = StudioSurface,
    onSurface = InkPrimary,
    surfaceVariant = StudioSurfaceElevated,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLowest = StudioBackground,
    surfaceContainerLow = StudioSurface,
    surfaceContainer = StudioSurfaceElevated,
    surfaceContainerHigh = StudioSurfaceBright,
    outline = StudioOutline,
    outlineVariant = StudioOutlineSubtle,
    error = StudioError,
    onError = Color(0xFF3B080C),
    errorContainer = StudioErrorContainer,
    onErrorContainer = Color(0xFFFEE2E2)
)

val StudioShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun RachibFlowTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = RachibFlowColorScheme,
        typography = Typography,
        shapes = StudioShapes,
        content = content
    )
}
