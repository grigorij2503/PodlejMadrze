package pl.pointblank.podlejmadrze.ui

import android.content.Context
import android.content.ContextWrapper
import android.graphics.BitmapFactory
import androidx.activity.ComponentActivity
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.os.ConfigurationCompat
import androidx.core.net.toUri
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import pl.pointblank.podlejmadrze.R
import pl.pointblank.podlejmadrze.data.decodePickedPhoto
import pl.pointblank.podlejmadrze.data.plantPhotoDirectory
import pl.pointblank.podlejmadrze.domain.LightPreference
import pl.pointblank.podlejmadrze.domain.PlantCategory

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SoilTopBar(title: String, onBack: (() -> Unit)? = null, actions: @Composable () -> Unit = {}) {
    TopAppBar(
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        navigationIcon = {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                }
            }
        },
        actions = { actions() },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
    )
}

@Composable
fun ContentColumn(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 20.dp)) { content() }
    }
}

internal val LocalPlantPhotoDirectory = staticCompositionLocalOf<File?> { null }

@Composable
fun PlantPhoto(
    name: String?,
    modifier: Modifier,
    label: String? = null,
    pickedUri: String? = null,
    previewSize: Int = 1000,
) {
    val context = LocalContext.current
    val directory = LocalPlantPhotoDirectory.current ?: plantPhotoDirectory(context)
    val image by produceState<ImageBitmap?>(null, directory, name, pickedUri, previewSize) {
        value = null
        value = withContext(Dispatchers.IO) {
            try {
                val bitmap = if (pickedUri != null) {
                    decodePickedPhoto(context, pickedUri.toUri(), previewSize)
                } else if (name != null) {
                    val path = File(directory, name).path
                    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(path, options)
                    var sample = 1
                    while (maxOf(options.outWidth, options.outHeight) / sample > previewSize * 2) sample *= 2
                    BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
                } else null
                bitmap?.asImageBitmap()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
        }
    }
    Box(
        modifier.clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        val bitmap = image
        if (bitmap != null) {
            Image(bitmap, label, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        } else {
            Icon(
                painterResource(R.drawable.ic_water), contentDescription = null,
                modifier = Modifier.size(26.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
}

@Composable
fun dueLabel(days: Long): String = when {
    days <= 0 -> stringResource(R.string.check_today)
    days == 1L -> stringResource(R.string.check_tomorrow)
    else -> pluralStringResource(R.plurals.days_until, days.toInt(), days.toInt())
}

@Composable
fun DuePill(days: Long) {
    val colors = MaterialTheme.colorScheme
    val due = days <= 0
    Surface(
        shape = RoundedCornerShape(50),
        color = if (due) colors.tertiaryContainer else colors.secondaryContainer,
        contentColor = if (due) colors.onTertiaryContainer else colors.onSecondaryContainer,
    ) {
        Text(dueLabel(days), Modifier.padding(horizontal = 9.dp, vertical = 4.dp), style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
fun SectionHeading(title: String) {
    Text(title, Modifier.padding(top = 14.dp, bottom = 8.dp), style = MaterialTheme.typography.titleMedium)
}

@Composable
fun LabelValue(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.Top) {
        Text(label, Modifier.weight(1f).padding(end = 12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
fun currentLocale(): Locale =
    ConfigurationCompat.getLocales(LocalConfiguration.current)[0] ?: Locale.getDefault()

@Composable
fun displayDate(date: LocalDate): String =
    date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(currentLocale()))

internal fun Context.hostActivity(): ComponentActivity? {
    var context = this
    while (context is ContextWrapper) {
        if (context is ComponentActivity) return context
        context = context.baseContext
    }
    return null
}

@StringRes
internal fun moistureLabel(level: Int): Int = when (level) {
    1 -> R.string.moisture_bone_dry
    2 -> R.string.moisture_dry
    3 -> R.string.moisture_slightly_moist
    4 -> R.string.moisture_wet
    else -> R.string.moisture_soaked
}

@StringRes
internal fun categoryLabel(category: PlantCategory): Int = when (category) {
    PlantCategory.SUCCULENT -> R.string.category_succulent
    PlantCategory.TROPICAL -> R.string.category_tropical
    PlantCategory.FERN -> R.string.category_fern
    PlantCategory.CACTUS -> R.string.category_cactus
    PlantCategory.HERB -> R.string.category_herb
    PlantCategory.FLOWERING -> R.string.category_flowering
}

@StringRes
internal fun lightLabel(light: LightPreference): Int = when (light) {
    LightPreference.LOW -> R.string.light_low
    LightPreference.MEDIUM -> R.string.light_medium
    LightPreference.BRIGHT_INDIRECT -> R.string.light_bright_indirect
    LightPreference.DIRECT_SUN -> R.string.light_direct_sun
}
