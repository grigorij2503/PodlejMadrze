package pl.pointblank.podlejmadrze.data

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.tensorflow.lite.Interpreter

internal class PlantPhotoIdentifier(private val context: Context) {
    private val labels by lazy {
        val metadata = context.assets.open("iris9/model.json").bufferedReader().use {
            JSONObject(it.readText())
        }
        val names = metadata.getJSONObject("species")
        context.assets.open("iris9/labels.txt").bufferedReader().useLines { lines ->
            lines.filter(String::isNotBlank).map(names::getString).toList()
        }.also { check(it.size == metadata.getInt("classes")) }
    }

    private val model by lazy {
        val asset = context.assets.openFd("iris9/plants.tflite")
        asset.createInputStream().use { stream ->
            stream.channel.map(FileChannel.MapMode.READ_ONLY, asset.startOffset, asset.length)
        }
    }

    suspend fun identify(uri: Uri): PlantPhotoMatches = withContext(Dispatchers.IO) {
        val photo = decodePickedPhoto(context, uri, 1200)
        val input = try {
            irisInput(photo)
        } finally {
            photo.recycle()
        }
        val scores = FloatArray(labels.size)
        val options = Interpreter.Options().setNumThreads(2)
        Interpreter(model.duplicate().order(ByteOrder.nativeOrder()), options).use { interpreter ->
            interpreter.run(input, arrayOf(scores))
        }
        rankPlantPhotoMatches(labels, scores)
    }
}

internal data class PlantPhotoMatches(val names: List<String>, val uncertain: Boolean)

internal fun rankPlantPhotoMatches(labels: List<String>, scores: FloatArray): PlantPhotoMatches {
    require(labels.size == scores.size)
    val ranked = scores.indices.filter { scores[it].isFinite() && scores[it] >= 0.10f }
        .sortedByDescending { scores[it] }
    val bestScore = ranked.firstOrNull()?.let { scores[it] } ?: 0f
    val names = if (bestScore >= 0.35f) ranked.asSequence().map(labels::get).distinct().take(3).toList() else emptyList()
    return PlantPhotoMatches(names, uncertain = bestScore < 0.70f)
}

private fun irisInput(photo: Bitmap): ByteBuffer {
    val inputSize = 320
    val loadSize = 366
    val sourceSize = 448
    val side = minOf(photo.width, photo.height)
    val square = Bitmap.createBitmap(photo, (photo.width - side) / 2, (photo.height - side) / 2, side, side)
    val source = if (side > sourceSize) Bitmap.createScaledBitmap(square, sourceSize, sourceSize, true) else square
    val scaled = Bitmap.createScaledBitmap(source, loadSize, loadSize, true)
    val pixels = IntArray(inputSize * inputSize)
    try {
        val edge = (loadSize - inputSize) / 2
        scaled.getPixels(pixels, 0, inputSize, edge, edge, inputSize, inputSize)
    } finally {
        if (scaled !== source) scaled.recycle()
        if (source !== square) source.recycle()
        if (square !== photo) square.recycle()
    }
    // Iris 9 accepts RGB floats in the 0–255 range and normalizes inside the model.
    return ByteBuffer.allocateDirect(pixels.size * 3 * Float.SIZE_BYTES).order(ByteOrder.nativeOrder()).apply {
        for (pixel in pixels) {
            putFloat(((pixel shr 16) and 255).toFloat())
            putFloat(((pixel shr 8) and 255).toFloat())
            putFloat((pixel and 255).toFloat())
        }
        rewind()
    }
}
