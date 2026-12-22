package app.plainwright.scan.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.plainwright.scan.R
import app.plainwright.scan.data.BackupWork
import app.plainwright.scan.model.BackupContents
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Says what is in a backup that has been read. Nothing changes until Restore. */
@Composable
fun RestoreDialog(contents: BackupContents, onRestore: () -> Unit, onCancel: () -> Unit) {
    val scans = pluralStringResource(R.plurals.scans_count, contents.scans.size, contents.scans.size)
    val made = contents.exportedAt?.let {
        Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate()
            .format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
    }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.restore_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (made != null) stringResource(R.string.restore_contents_dated, made, scans)
                    else stringResource(R.string.restore_contents, scans),
                )
                Text(stringResource(R.string.restore_explain))
            }
        },
        confirmButton = { TextButton(onClick = onRestore) { Text(stringResource(R.string.restore)) } },
        dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Shows how far a backup or restore is, and keeps the screen on so the phone doesn't doze off in the middle. */
@Composable
fun BackupBusyDialog(work: BackupWork) {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    BusyDialog(
        when {
            work.total == 0 -> stringResource(if (work.saving) R.string.backup_saving else R.string.restore_working)
            else -> stringResource(if (work.saving) R.string.backup_saving_n else R.string.restore_working_n, work.done, work.total)
        },
    )
}
