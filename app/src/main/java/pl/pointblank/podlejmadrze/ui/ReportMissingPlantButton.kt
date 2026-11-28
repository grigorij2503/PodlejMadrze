package pl.pointblank.podlejmadrze.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import pl.pointblank.podlejmadrze.R

@Composable
internal fun ReportMissingPlantButton(plantName: String, enabled: Boolean = true) {
    val context = LocalContext.current
    val recipient = stringResource(R.string.catalogue_suggestion_email)
    val subject = stringResource(R.string.catalogue_suggestion_subject)
    val name = plantName.trim()
    var showMailFallback by rememberSaveable(name) { mutableStateOf(false) }

    TextButton(enabled = enabled && name.isNotEmpty(), onClick = {
        val body = name.lineSequence().joinToString("\r\n")
        val address = Uri.parse("mailto:$recipient?subject=${Uri.encode(subject)}&body=${Uri.encode(body)}")
        try {
            context.startActivity(Intent(Intent.ACTION_SENDTO, address))
        } catch (_: ActivityNotFoundException) {
            showMailFallback = true
        }
    }) {
        Text(stringResource(R.string.report_missing_plant))
    }

    if (showMailFallback) {
        val draft = stringResource(R.string.catalogue_suggestion_draft, recipient, subject, name)
        AlertDialog(
            onDismissRequest = { showMailFallback = false },
            title = { Text(stringResource(R.string.catalogue_suggestion_no_mail_app)) },
            text = { SelectionContainer { Text(draft) } },
            confirmButton = {
                TextButton(onClick = {
                    context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(subject, draft))
                    showMailFallback = false
                }) { Text(stringResource(R.string.catalogue_suggestion_copy)) }
            },
            dismissButton = {
                TextButton(onClick = { showMailFallback = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}
