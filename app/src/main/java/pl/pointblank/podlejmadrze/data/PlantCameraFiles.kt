package pl.pointblank.podlejmadrze.data

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.time.Duration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class PlantCameraFileProvider : FileProvider()

private fun cameraAuthority(context: Context) = "${context.packageName}.plant_camera"

internal suspend fun createCameraFile(context: Context): Uri = withContext(Dispatchers.IO) {
    val directory = File(context.cacheDir, "plant_camera")
    directory.mkdirs()
    val expiry = System.currentTimeMillis() - Duration.ofDays(1).toMillis()
    directory.listFiles()?.forEach { file ->
        if (file.lastModified() < expiry) file.delete()
    }
    val file = File.createTempFile("plant_", ".jpg", directory)
    try {
        FileProvider.getUriForFile(context, cameraAuthority(context), file)
    } catch (failure: IllegalArgumentException) {
        file.delete()
        throw failure
    }
}

internal suspend fun discardCameraFile(context: Context, uri: Uri) {
    if (uri.scheme == "content" && uri.authority == cameraAuthority(context)) {
        withContext(Dispatchers.IO) {
            runCatching { context.contentResolver.delete(uri, null, null) }
        }
    }
}
