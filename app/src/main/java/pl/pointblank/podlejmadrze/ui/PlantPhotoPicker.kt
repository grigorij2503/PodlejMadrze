package pl.pointblank.podlejmadrze.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pl.pointblank.podlejmadrze.R
import pl.pointblank.podlejmadrze.data.createCameraFile
import pl.pointblank.podlejmadrze.data.discardCameraFile

internal class PlantPhotoPicker(
    val busy: Boolean,
    val error: Int?,
    val takePhoto: (() -> Unit)?,
    val choosePhoto: () -> Unit,
)

@Composable
internal fun rememberPlantPhotoPicker(busy: Boolean = false, onPhoto: (String) -> Unit): PlantPhotoPicker {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val selectPhoto by rememberUpdatedState(onPhoto)
    var pendingCapture by rememberSaveable { mutableStateOf<String?>(null) }
    var preparingCapture by remember { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf<Int?>(null) }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) selectPhoto(uri.toString())
    }
    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { captured ->
        val uri = pendingCapture
        pendingCapture = null
        if (uri != null) {
            if (captured) selectPhoto(uri) else discardDraftPhoto(context, scope, uri)
        }
    }

    fun openCamera() {
        if (preparingCapture || pendingCapture != null || busy) return
        error = null
        preparingCapture = true
        scope.launch {
            try {
                val uri = createCameraFile(context)
                pendingCapture = uri.toString()
                takePicture.launch(uri)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                discardDraftPhoto(context, scope, pendingCapture)
                pendingCapture = null
                error = R.string.camera_launch_failed
            } finally {
                preparingCapture = false
            }
        }
    }

    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) openCamera() else error = R.string.camera_permission_needed
    }
    val takePhoto: (() -> Unit)? = if (context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)) {
        {
            if (context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                openCamera()
            } else {
                cameraPermission.launch(Manifest.permission.CAMERA)
            }
        }
    } else null

    return PlantPhotoPicker(busy || preparingCapture || pendingCapture != null, error, takePhoto) {
        error = null
        try {
            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        } catch (_: ActivityNotFoundException) {
            error = R.string.gallery_launch_failed
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PlantPhotoButtons(picker: PlantPhotoPicker, onRemove: (() -> Unit)? = null) {
    FlowRow(Modifier.padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        picker.takePhoto?.let { takePhoto ->
            OutlinedButton(enabled = !picker.busy, onClick = takePhoto) { Text(stringResource(R.string.take_photo)) }
        }
        OutlinedButton(enabled = !picker.busy, onClick = picker.choosePhoto) {
            Text(stringResource(R.string.choose_from_gallery))
        }
        if (onRemove != null) {
            TextButton(enabled = !picker.busy, onClick = onRemove) { Text(stringResource(R.string.remove_photo)) }
        }
    }
    picker.error?.let { message ->
        Text(stringResource(message), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        if (message == R.string.camera_permission_needed) {
            val context = LocalContext.current
            TextButton(onClick = {
                context.startActivity(Intent(ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
            }) { Text(stringResource(R.string.open_app_settings)) }
        }
    }
}

internal fun discardDraftPhoto(context: Context, scope: CoroutineScope, uri: String?) {
    if (uri != null) scope.launch(start = CoroutineStart.UNDISPATCHED) {
        withContext(NonCancellable) { discardCameraFile(context, uri.toUri()) }
    }
}
