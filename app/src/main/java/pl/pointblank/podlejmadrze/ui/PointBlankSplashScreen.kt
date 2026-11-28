package pl.pointblank.podlejmadrze.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.random.Random
import kotlinx.coroutines.delay
import pl.pointblank.podlejmadrze.R

private val orbitron = FontFamily(Font(R.font.orbitron))

@Composable
internal fun PointBlankSplashScreen(onFinished: () -> Unit) {
    val finished = rememberUpdatedState(onFinished)
    val progress = remember { Animatable(0f) }
    val captionOpacity = remember { Animatable(0f) }
    val initialOffsets = remember {
        List(logoPixels.size) { Offset(Random.nextFloat() * 3f - 1.5f, Random.nextFloat() * 3f - 1.5f) }
    }

    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(durationMillis = 1_200, easing = FastOutSlowInEasing))
        captionOpacity.animateTo(1f, tween(durationMillis = 400))
        delay(800)
        finished.value()
    }

    Box(Modifier.fillMaxSize().background(colorResource(R.color.point_blank_background))) {
        Canvas(Modifier.fillMaxSize()) {
            val scale = minOf(size.width * 0.82f, 360.dp.toPx()) / 774f
            val fraction = progress.value
            logoPixels.forEachIndexed { index, pixel ->
                val start = initialOffsets[index]
                val origin = Offset(start.x * size.width, start.y * size.height)
                val destination = pixel.position * scale
                val position = center + origin + (destination - origin) * fraction
                if (fraction > 0.9f) {
                    drawRect(pixel.color.copy(alpha = 0.4f), position - Offset(2f, 2f) * scale, Size(12f, 12f) * scale)
                }
                drawRect(pixel.color, position, Size(8f, 8f) * scale)
            }
        }

        Column(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 56.dp)
                .graphicsLayer { alpha = captionOpacity.value },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                stringResource(R.string.point_blank_studio), color = Color.White, fontFamily = orbitron,
                fontSize = 14.sp, letterSpacing = 4.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center,
            )
            Text(
                stringResource(R.string.point_blank_production), color = Color.Gray, fontFamily = orbitron,
                fontSize = 10.sp, letterSpacing = 8.sp, textAlign = TextAlign.Center,
            )
        }
    }
}

private data class LogoPixel(val position: Offset, val color: Color)

private val glyphs = mapOf(
    'P' to listOf("XXXX ", "X   X", "XXXX ", "X    ", "X    "),
    'O' to listOf(" XXX ", "X   X", "X   X", "X   X", " XXX "),
    'I' to listOf(" XXX ", "  X  ", "  X  ", "  X  ", " XXX "),
    'N' to listOf("X   X", "XX  X", "X X X", "X  XX", "X   X"),
    'T' to listOf("XXXXX", "  X  ", "  X  ", "  X  ", "  X  "),
    '-' to listOf("     ", "     ", " XXX ", "     ", "     "),
    'B' to listOf("XXXX ", "X   X", "XXXX ", "X   X", "XXXX "),
    'L' to listOf("X    ", "X    ", "X    ", "X    ", "XXXXX"),
    'A' to listOf(" XXX ", "X   X", "XXXXX", "X   X", "X   X"),
    'K' to listOf("X  X ", "X X  ", "XX   ", "X X  ", "X  X "),
)

private val logoPixels = buildList {
    fun addWord(word: String, left: Float, color: Color) {
        word.forEachIndexed { letter, glyph ->
            glyphs.getValue(glyph).forEachIndexed { row, cells ->
                cells.forEachIndexed { column, cell ->
                    if (cell == 'X') add(LogoPixel(Offset(left + letter * 70f + column * 12f, row * 12f - 50f), color))
                }
            }
        }
    }
    addWord("POINT-", -387f, Color(0xFFFF1744))
    addWord("BLANK", 63f, Color(0xFF00E5FF))
}
