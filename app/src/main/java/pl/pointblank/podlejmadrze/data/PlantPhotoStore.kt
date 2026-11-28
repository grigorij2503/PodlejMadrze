package pl.pointblank.podlejmadrze.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import androidx.core.net.toUri
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal fun plantPhotoDirectory(context: Context) = File(context.filesDir, "plant_photos")

class PlantPhotoStore(private val context: Context, private val directory: File = plantPhotoDirectory(context)) {

    suspend fun import(uri: String): String = withContext(Dispatchers.IO) {
        val bitmap = decodePickedPhoto(context, uri.toUri(), 1200)
        val name = "${UUID.randomUUID()}.jpg"
        val file = File(directory, name)
        try {
            directory.mkdirs()
            file.outputStream().use {
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it)) {
                    throw IOException("Could not encode the plant photo")
                }
            }
            name
        } catch (failure: Exception) {
            file.delete()
            throw failure
        } finally {
            bitmap.recycle()
        }
    }

    suspend fun delete(name: String?) = withContext(Dispatchers.IO) {
        if (name != null) File(directory, name).delete()
    }

    suspend fun discardCapture(uri: String) = discardCameraFile(context, uri.toUri())
}

internal fun decodePickedPhoto(context: Context, uri: Uri, maxSize: Int): Bitmap {
    val resolver = context.contentResolver
    if (Build.VERSION.SDK_INT >= 28) {
        return ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
            val largest = maxOf(info.size.width, info.size.height)
            val scale = (maxSize.toDouble() / largest).coerceAtMost(1.0)
            decoder.setTargetSize(
                (info.size.width * scale).roundToInt().coerceAtLeast(1),
                (info.size.height * scale).roundToInt().coerceAtLeast(1),
            )
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    val options = BitmapFactory.Options()
    while (maxOf(bounds.outWidth, bounds.outHeight) / options.inSampleSize.coerceAtLeast(1) > maxSize * 2) {
        options.inSampleSize = options.inSampleSize.coerceAtLeast(1) * 2
    }
    val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        ?: throw IOException("Could not read the plant photo")
    val exif = try {
        resolver.openInputStream(uri)?.use { ExifInterface(it) }
    } catch (_: IOException) {
        null
    }
    val rotation = exif?.rotationDegrees ?: 0
    val flipped = exif?.isFlipped == true
    val scale = (maxSize.toFloat() / maxOf(decoded.width, decoded.height)).coerceAtMost(1f)
    if (!flipped && rotation == 0 && scale == 1f) return decoded
    val matrix = Matrix().apply {
        setScale(if (flipped) -scale else scale, scale)
        postRotate(rotation.toFloat())
    }
    return Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        .also { if (it !== decoded) decoded.recycle() }
}
