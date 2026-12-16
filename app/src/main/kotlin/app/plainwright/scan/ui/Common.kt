package app.plainwright.scan.ui

import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.clickable
import app.plainwright.scan.R
import app.plainwright.scan.image.Images
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import app.plainwright.scan.MainActivity
import app.plainwright.scan.data.ScanDocument

/** A picture file loaded in the background, no larger than [maxSide]. Null while it loads or if it is missing. */
@Composable
fun rememberFileBitmap(file: File, maxSide: Int): State<ImageBitmap?> =
    produceState<ImageBitmap?>(null, file.path, maxSide) {
        value = withContext(Dispatchers.IO) { runCatching { Images.decodeFile(file, maxSide)?.asImageBitmap() }.getOrNull() }
    }

/** An icon with a short label under it, for the toolbars along the bottom of the scan screens. */
@Composable
fun ToolButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = LocalContentColor.current,
) {
    val color = if (enabled) tint else tint.copy(alpha = 0.38f)
    Column(
        modifier = modifier
            .widthIn(min = 64.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(24.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = color, textAlign = TextAlign.Center)
    }
}

@Composable
fun EmptyState(title: String, body: String?, modifier: Modifier = Modifier) {
    Column(modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        if (body != null) {
            Text(
                body,
                modifier = Modifier.padding(top = 8.dp),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Asks before a scan in progress is thrown away. */
@Composable
fun DiscardDialog(pages: Int, onDiscard: () -> Unit, onKeep: () -> Unit) {
    AlertDialog(
        onDismissRequest = onKeep,
        title = { Text(stringResource(R.string.discard_title)) },
        text = { Text(pluralStringResource(R.plurals.discard_body, pages, pages)) },
        confirmButton = {
            TextButton(onClick = onDiscard) { Text(stringResource(R.string.discard), color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = onKeep) { Text(stringResource(R.string.keep_scanning)) } },
    )
}

/**
 * Asks for a new name. The keyboard's Done key saves too. Saving the name unchanged just closes the dialog,
 * so the scan doesn't jump to the top of "Last changed" when nothing changed.
 */
@Composable
fun RenameDialog(current: String, onRename: (String) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(current, TextRange(0, current.length)))
    }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    fun submit() {
        val name = text.text.trim()
        when {
            name.isEmpty() -> Unit
            name == current -> onDismiss()
            else -> onRename(name)
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.rename)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                label = { Text(stringResource(R.string.name)) },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                modifier = Modifier.focusRequester(focus),
            )
        },
        confirmButton = {
            TextButton(enabled = text.text.isNotBlank(), onClick = { submit() }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** A small box with a spinner and [text], for work the person has to wait for. Back doesn't close it. */
@Composable
fun BusyDialog(text: String) {
    Dialog(onDismissRequest = {}, properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)) {
        Surface(shape = RoundedCornerShape(16.dp)) {
            Row(Modifier.padding(24.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(28.dp))
                Text(text, modifier = Modifier.padding(start = 16.dp))
            }
        }
    }
}

/**
 * Opens Android's share sheet for files [DocumentsViewModel] made for sharing: one file with SEND, several with
 * SEND_MULTIPLE. ScanWright itself is left out of the list, as it takes shared photos in.
 */
fun shareFiles(context: Context, uris: List<Uri>, mimeType: String, subject: String) {
    if (uris.isEmpty()) return
    val send = if (uris.size == 1) {
        Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
    }.apply {
        type = mimeType
        putExtra(Intent.EXTRA_SUBJECT, subject)
        clipData = ClipData.newRawUri(subject, uris[0]).also { clip -> uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) } }
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val chooser = Intent.createChooser(send, context.getString(R.string.share))
        .putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(ComponentName(context, MainActivity::class.java)))
    context.startActivity(chooser)
}

enum class ShareAs { PDF, PICTURES }

/** Asks how to share one scan or several: as PDF (one file per scan), or as JPG pictures, one per page. */
@Composable
fun ShareChoiceDialog(pageCount: Int, onChoose: (ShareAs) -> Unit, onDismiss: () -> Unit, scanCount: Int = 1) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.share_as)) },
        text = {
            Column {
                val pdfDetail = if (scanCount == 1) {
                    stringResource(R.string.share_as_pdf_detail)
                } else {
                    pluralStringResource(R.plurals.share_as_pdfs_detail, scanCount, scanCount)
                }
                ChoiceRow(Icons.Outlined.PictureAsPdf, stringResource(R.string.share_as_pdf), pdfDetail) { onChoose(ShareAs.PDF) }
                ChoiceRow(
                    Icons.Outlined.Image,
                    stringResource(R.string.share_as_pictures),
                    pluralStringResource(R.plurals.share_as_pictures_detail, pageCount, pageCount),
                ) { onChoose(ShareAs.PICTURES) }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun ChoiceRow(icon: ImageVector, title: String, detail: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(vertical = 12.dp, horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.padding(start = 16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Makes the PDFs or pictures of [documents] and opens the share sheet. False if they couldn't be made. */
suspend fun shareScans(context: Context, vm: DocumentsViewModel, documents: List<ScanDocument>, how: ShareAs): Boolean =
    runCatching {
        val subject = documents.singleOrNull()?.name
            ?: context.resources.getQuantityString(R.plurals.scans_count, documents.size, documents.size)
        when (how) {
            ShareAs.PDF -> shareFiles(context, vm.pdfsForSharing(documents), "application/pdf", subject)
            ShareAs.PICTURES -> shareFiles(context, vm.picturesForSharing(documents), "image/jpeg", subject)
        }
    }.isSuccess
