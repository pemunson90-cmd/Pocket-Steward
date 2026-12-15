package com.pocketsteward.app.ui.share

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import android.webkit.MimeTypeMap
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import com.pocketsteward.app.ui.scan.formatBytes
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pocketsteward.app.MainActivity
import com.pocketsteward.app.plan.PlannedOperation
import com.pocketsteward.app.storage.FileRef
import com.pocketsteward.app.storage.rawValue
import com.pocketsteward.app.ui.theme.PocketStewardTheme

/** A one-file copy uses the system picker; several files to one folder, and organized imports, use approved Copy tasks. */
class ShareIntakeActivity : ComponentActivity() {
    private val model: ShareIntakeViewModel by viewModels()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        @Suppress("DEPRECATION")
        val incoming = when (intent.action) {
            Intent.ACTION_SEND -> listOfNotNull(intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))
            Intent.ACTION_SEND_MULTIPLE -> intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
            else -> emptyList()
        }.distinct()
        if (incoming.isEmpty()) { finish(); return }
        incoming.forEach { uri ->
            if (intent.flags and Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION != 0) runCatching {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        model.load(incoming.map(Uri::toString))
        setContent {
            PocketStewardTheme {
                val state by model.state.collectAsState()
                val tasks by model.tasks.collectAsState(initial = emptyList())
                var project by rememberSaveable { mutableStateOf("") }
                var selected by remember(state.files) { mutableStateOf<Set<String>>(state.files.mapTo(hashSetOf()) { it.stableRef }) }
                var pickerError by rememberSaveable { mutableStateOf<String?>(null) }
                var pendingCopy by rememberSaveable { mutableStateOf<String?>(null) }
                val copyPicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
                    val source = pendingCopy
                    pendingCopy = null
                    val destination = result.data?.data
                    if (result.resultCode == Activity.RESULT_OK && destination != null && source != null) {
                        model.saveCopy(source, destination)
                    }
                }
                val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
                    if (uri != null) {
                        runCatching {
                            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                            DocumentsContract.buildDocumentUriUsingTree(uri, DocumentsContract.getTreeDocumentId(uri)).toString()
                        }.onSuccess { model.prepare(it, project, selected) }.onFailure { pickerError = it.message }
                    }
                }
                val flatPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
                    if (uri != null) {
                        runCatching {
                            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                            DocumentsContract.buildDocumentUriUsingTree(uri, DocumentsContract.getTreeDocumentId(uri)).toString()
                        }.onSuccess { model.prepareFlat(it, selected) }.onFailure { pickerError = it.message }
                    }
                }
                Scaffold { padding ->
                    LazyColumn(modifier = Modifier.fillMaxSize().padding(padding).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        item {
                            Text("Import shared files", style = MaterialTheme.typography.headlineMedium)
                            Text("Save copies where you choose, or pick Organize copies to have them filed into folders for you. The originals are never changed.")
                            Text("Keep this screen open if the source app shared the file temporarily.", style = MaterialTheme.typography.bodySmall)
                            state.copyNotice?.let { Text(it) }
                            if (state.loading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            (pickerError ?: state.error)?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                        }
                        if (state.taskId != null) {
                            item {
                                Text("Task ${state.taskId} · ${tasks.firstOrNull { it.id == state.taskId }?.summary ?: "Queued"}")
                                Text("Progress, recovery and undo are available in Tasks. If temporary source access expires, share the files again rather than retrying without access.")
                            }
                        } else if (state.preview == null) {
                            item {
                                OutlinedTextField(project, { project = it }, label = { Text("Project title (optional)") }, supportingText = { Text("A title keeps documents and images in one project. Leave blank to use type folders.") }, modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = !state.loading)
                                Text("${selected.size} of ${state.files.size} selected", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                                val single = state.files.singleOrNull { it.stableRef in selected }
                                val busy = state.loading || pendingCopy != null
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                                    if (selected.size <= 1) {
                                        Button(
                                            enabled = single != null && !busy,
                                            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                                            onClick = {
                                                val file = single ?: return@Button
                                                pickerError = null
                                                model.clearCopyNotice()
                                                pendingCopy = file.stableRef
                                                val mimeType = MimeTypeMap.getSingleton()
                                                    .getMimeTypeFromExtension(file.extension.lowercase())
                                                    ?: "application/octet-stream"
                                                try {
                                                    copyPicker.launch(
                                                        Intent(Intent.ACTION_CREATE_DOCUMENT)
                                                            .addCategory(Intent.CATEGORY_OPENABLE)
                                                            .setType(mimeType)
                                                            .putExtra(Intent.EXTRA_TITLE, file.displayName)
                                                    )
                                                } catch (_: ActivityNotFoundException) {
                                                    pendingCopy = null
                                                    pickerError = "Android's file picker is unavailable."
                                                }
                                            },
                                        ) { Text("Save a copy") }
                                    } else {
                                        // Several files: one folder pick, then one review, instead of saving them one at a time.
                                        Button(
                                            enabled = !busy,
                                            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                                            onClick = {
                                                pickerError = null
                                                model.clearCopyNotice()
                                                try {
                                                    flatPicker.launch(null)
                                                } catch (_: ActivityNotFoundException) {
                                                    pickerError = "Android's folder picker is unavailable."
                                                }
                                            },
                                        ) { Text("Save ${selected.size} copies to one folder") }
                                    }
                                    OutlinedButton(
                                        onClick = { pickerError = null; picker.launch(null) },
                                        enabled = selected.isNotEmpty() && !busy,
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                                    ) { Text("Organize copies and review") }
                                }
                            }
                            items(state.files, key = { it.stableRef }) { file ->
                                val checked = file.stableRef in selected
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .toggleable(
                                            value = checked,
                                            enabled = !state.loading,
                                            role = Role.Checkbox,
                                            onValueChange = { on -> selected = if (on) selected + file.stableRef else selected - file.stableRef },
                                        )
                                        .heightIn(min = 56.dp),
                                ) {
                                    Checkbox(checked, onCheckedChange = null, enabled = !state.loading, modifier = Modifier.padding(end = 16.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(file.displayName, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        Text(formatBytes(file.sizeBytes), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        } else {
                            val preview = requireNotNull(state.preview)
                            item {
                                Text("Review ${preview.files.size} copies", style = MaterialTheme.typography.titleLarge)
                                Text("Destination: ${preview.root.rawValue()}")
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                                    Button(onClick = model::approve, enabled = !state.loading, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Approve and copy ${preview.files.size} files") }
                                    OutlinedButton(onClick = model::edit, enabled = !state.loading, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Change selection or destination") }
                                }
                            }
                            items(preview.operations) { operation ->
                                when (operation) {
                                    is PlannedOperation.Copy -> Text("Copy ${preview.files.first { it.stableRef == operation.source.rawValue() }.displayName} → ${relativePath(operation.destination)}")
                                    is PlannedOperation.CreateDirectory -> Text("Create folder: ${relativePath(FileRef.Child(operation.parent, operation.name))}")
                                    else -> Unit
                                }
                            }
                        }
                        item { OutlinedButton(onClick = { startActivity(Intent(this@ShareIntakeActivity, MainActivity::class.java)) }) { Text("Open Pocket Steward") } }
                    }
                }
            }
        }
    }
}

private fun relativePath(ref: FileRef): String {
    val parts = mutableListOf<String>()
    var current = ref
    while (current is FileRef.Child) { parts += current.name; current = current.parent }
    return parts.asReversed().joinToString(" / ").ifEmpty { ref.rawValue() }
}
