package co.finanzaspro.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val GreenPrimary = Color(0xFF087F5B)
val GreenSecondary = Color(0xFF10A66F)
val ExpenseRed = Color(0xFFE03131)
val SavingsBlue = Color(0xFF1C7ED6)
val AlertYellow = Color(0xFFF59F00)

private val LightColors = lightColorScheme(
    primary = GreenPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD3F2E5),
    onPrimaryContainer = Color(0xFF04382A),
    secondary = GreenSecondary,
    onSecondary = Color(0xFF00210F),
    secondaryContainer = Color(0xFFD9F5E8),
    onSecondaryContainer = Color(0xFF00210F),
    background = Color(0xFFF4F7F5),
    onBackground = Color(0xFF16201C),
    surface = Color.White,
    onSurface = Color(0xFF16201C),
    surfaceVariant = Color(0xFFE6EEEA),
    onSurfaceVariant = Color(0xFF45524C),
    error = ExpenseRed,
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF3DD6A0),
    onPrimary = Color(0xFF00382A),
    primaryContainer = Color(0xFF0B5C42),
    onPrimaryContainer = Color(0xFFCDEFE0),
    secondary = Color(0xFF4FD99B),
    onSecondary = Color(0xFF00210F),
    secondaryContainer = Color(0xFF1A3A2E),
    onSecondaryContainer = Color(0xFFD9F5E8),
    background = Color(0xFF0F1714),
    onBackground = Color(0xFFE3EAE6),
    surface = Color(0xFF17221E),
    onSurface = Color(0xFFE3EAE6),
    surfaceVariant = Color(0xFF26332D),
    onSurfaceVariant = Color(0xFFB4C2BB),
    error = Color(0xFFFF6B6B),
)

/** Colores semánticos (rojo gastos, azul ahorro, amarillo alertas) con variante para modo oscuro. */
object Fin {
    val expense: Color @Composable get() = if (isSystemInDarkTheme()) Color(0xFFFF6B6B) else ExpenseRed
    val income: Color @Composable get() = if (isSystemInDarkTheme()) Color(0xFF3DD6A0) else GreenPrimary
    val savings: Color @Composable get() = if (isSystemInDarkTheme()) Color(0xFF74C0FC) else SavingsBlue
    val alert: Color @Composable get() = AlertYellow
}

@Composable
fun FinTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors, content = content)
}
