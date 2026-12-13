package com.example.ui.theme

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
import com.example.R

val BgObsidian = Color(0xFF07090E)
val PanelGlass = Color(0xD60C0F18)
val PanelSolid = Color(0xF50E111A)
val CardFill = Color(0x12FFFFFF)
val LineSubtle = Color(0x1FFFFFFF)
val TextPrimary = Color(0xFFE9EDF5)
val TextMuted = Color(0xFF8B94A7)
val RacingRed = Color(0xFFFF2B3A)
val RacingOrange = Color(0xFFFF6A2B)
val ElectricBlue = Color(0xFF2B8BFF)
val CyanAccent = Color(0xFF5FE3FF)
val GoldCoin = Color(0xFFFFC83A)
val GreenFree = Color(0xFF7BE37B)

val OrbitronFamily = FontFamily(
    Font(R.font.orbitron, FontWeight.Normal),
    Font(R.font.orbitron, FontWeight.Bold),
    Font(R.font.orbitron, FontWeight.Black)
)

val JakartaFamily = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans, FontWeight.Bold)
)

private val CityRushColorScheme = darkColorScheme(
    primary = ElectricBlue,
    onPrimary = Color.White,
    secondary = RacingRed,
    onSecondary = Color.White,
    tertiary = GoldCoin,
    onTertiary = Color(0xFF111318),
    background = BgObsidian,
    onBackground = TextPrimary,
    surface = PanelSolid,
    onSurface = TextPrimary,
    surfaceVariant = Color(0xFF151A28),
    onSurfaceVariant = TextMuted,
    outline = LineSubtle,
    error = RacingRed,
    onError = Color.White
)

private val CityRushTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = OrbitronFamily,
        fontWeight = FontWeight.Black,
        fontSize = 48.sp,
        lineHeight = 52.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = OrbitronFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        letterSpacing = 0.8.sp
    ),
    titleMedium = TextStyle(
        fontFamily = JakartaFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = JakartaFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        lineHeight = 19.sp
    ),
    labelMedium = TextStyle(
        fontFamily = JakartaFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.5.sp
    )
)

@Composable
fun CityRushTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = CityRushColorScheme,
        typography = CityRushTypography,
        content = content
    )
}
