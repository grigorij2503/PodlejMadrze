package pl.pointblank.podlejmadrze.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val light = lightColorScheme(
    primary = Color(0xFF365C3B), onPrimary = Color.White,
    primaryContainer = Color(0xFFDDEBCC), onPrimaryContainer = Color(0xFF1C3824),
    secondary = Color(0xFF55634E), onSecondary = Color.White,
    secondaryContainer = Color(0xFFE6ECDC), onSecondaryContainer = Color(0xFF313F2D),
    tertiary = Color(0xFF865033), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFF8E4D2), onTertiaryContainer = Color(0xFF633921),
    background = Color(0xFFF8F8EF), onBackground = Color(0xFF202920),
    surface = Color(0xFFF8F8EF), onSurface = Color(0xFF202920),
    surfaceVariant = Color(0xFFE8ECDF), onSurfaceVariant = Color(0xFF4F5A4B),
    surfaceContainer = Color(0xFFF0F2E7), surfaceContainerLow = Color(0xFFF3F5EA),
    surfaceContainerLowest = Color(0xFFFFFFF9), surfaceContainerHigh = Color(0xFFE8ECDF),
    outline = Color(0xFF727C6E), outlineVariant = Color(0xFFD7DDD0),
)

private val dark = darkColorScheme(
    primary = Color(0xFFA9D4A2), onPrimary = Color(0xFF183822),
    primaryContainer = Color(0xFF2A4831), onPrimaryContainer = Color(0xFFDEEDD1),
    secondary = Color(0xFFB7C8B0), onSecondary = Color(0xFF263526),
    secondaryContainer = Color(0xFF303E30), onSecondaryContainer = Color(0xFFDCE9D6),
    tertiary = Color(0xFFFFB993), onTertiary = Color(0xFF4D2815),
    tertiaryContainer = Color(0xFF573925), onTertiaryContainer = Color(0xFFFFDBBF),
    background = Color(0xFF151B16), onBackground = Color(0xFFE6EDE2),
    surface = Color(0xFF151B16), onSurface = Color(0xFFE6EDE2),
    surfaceVariant = Color(0xFF303B30), onSurfaceVariant = Color(0xFFC4CFC1),
    surfaceContainer = Color(0xFF202921), surfaceContainerLow = Color(0xFF1C241D),
    surfaceContainerLowest = Color(0xFF131813), surfaceContainerHigh = Color(0xFF293329),
    outline = Color(0xFF95A092), outlineVariant = Color(0xFF3E4A3D),
)

private val typography = Typography(
    headlineLarge = TextStyle(fontFamily = FontFamily.Serif, fontSize = 34.sp, lineHeight = 40.sp),
    headlineMedium = TextStyle(fontFamily = FontFamily.Serif, fontSize = 28.sp, lineHeight = 34.sp),
    headlineSmall = TextStyle(fontFamily = FontFamily.Serif, fontSize = 23.sp, lineHeight = 29.sp),
    titleLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 21.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
)

@Composable
fun SoilTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) dark else light,
        typography = typography,
        content = content,
    )
}
