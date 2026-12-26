package app.plainwright.scan.ui

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.plainwright.scan.R
import app.plainwright.scan.model.Languages
import app.plainwright.scan.text.TextLanguages
import kotlinx.coroutines.launch

/** Where Tesseract keeps its languages, one small file each. Opened in the browser; ScanWright itself never goes online. */
private const val MORE_LANGUAGES = "https://github.com/tesseract-ocr/tessdata_fast"

/** Picks the languages text is read in, adds one from a file, and reads the saved scans again. Choices apply at once. */
@Composable
fun LanguagesDialog(languages: TextLanguages, onReadAgain: () -> Unit, onDismiss: () -> Unit) {
    val available by languages.available.collectAsStateWithLifecycle()
    val chosen by languages.chosen.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val uri = LocalUriHandler.current
    var note by rememberSaveable { mutableStateOf<Int?>(null) }
    var busy by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { file ->
        if (file != null) {
            busy = true
            scope.launch {
                note = when (languages.add(file)) {
                    TextLanguages.Added.DONE -> R.string.language_added
                    TextLanguages.Added.ALREADY -> R.string.language_already
                    TextLanguages.Added.NOT_A_LANGUAGE -> R.string.language_wrong_file
                    TextLanguages.Added.FAILED -> R.string.language_failed
                }
                busy = false
            }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.text_languages)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.text_languages_body, Languages.MAX))
                available.forEach { language ->
                    val on = language in chosen
                    // One must stay on, and no more than a few can.
                    val enabled = if (on) chosen.size > 1 else chosen.size < Languages.MAX
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Row(
                            Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .toggleable(on, enabled = enabled, role = Role.Checkbox) { now ->
                                    languages.choose(if (now) chosen + language else chosen - language)
                                },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = on, onCheckedChange = null, enabled = enabled)
                            Text(Languages.nameOf(language), modifier = Modifier.padding(start = 12.dp))
                        }
                        if (language !in languages.bundled) {
                            IconButton(onClick = { languages.remove(language) }) {
                                Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.remove_language, Languages.nameOf(language)))
                            }
                        }
                    }
                }
                note?.let {
                    Text(
                        stringResource(it),
                        modifier = Modifier.padding(vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Text(
                    stringResource(R.string.more_languages_body),
                    modifier = Modifier.padding(top = 12.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(Modifier.fillMaxWidth()) {
                    TextButton(onClick = { uri.openUri(MORE_LANGUAGES) }) { Text(stringResource(R.string.open_page)) }
                    TextButton(
                        enabled = !busy,
                        onClick = {
                            note = null
                            // These files have no type of their own, so every file is offered.
                            try {
                                pick.launch(arrayOf("*/*"))
                            } catch (_: ActivityNotFoundException) {
                                note = R.string.language_failed
                            }
                        },
                    ) { Text(stringResource(R.string.add_language)) }
                }
                TextButton(onClick = { onReadAgain(); note = R.string.reading_again }) { Text(stringResource(R.string.read_again)) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.done)) } },
    )
}
