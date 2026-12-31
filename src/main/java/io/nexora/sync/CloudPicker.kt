package io.nexora.sync

import android.net.Uri
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.*

@Composable
fun CloudPicker(onClose: () -> Unit, choose: (Uri) -> Unit) {
    val ctx = LocalContext.current
    val accounts = remember { Accounts(ctx) }
    val scope = rememberCoroutineScope()
    var labels by remember { mutableStateOf(accounts.labels()) }
    var available by remember { mutableStateOf(emptyList<RemoteConfig>()) }
    var error by remember { mutableStateOf("") }
    var current by remember { mutableStateOf<Uri?>(null) }
    var rows by remember { mutableStateOf(emptyList<RemoteEntry>()) }
    var quota by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf("") }
    fun launchTask(block: suspend () -> Unit) {
        busy = true
        error = ""
        scope.launch {
            try { block() }
            catch (e: Exception) { error = e.message ?: "Could not open this account." }
            finally { busy = false }
        }
    }
    val importer = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if (uri != null) launchTask {
            available = withContext(Dispatchers.IO) {
                val stream = ctx.contentResolver.openInputStream(uri) ?: error("Cannot read file.")
                val text = stream.bufferedReader().use { reader ->
                    val buffer = CharArray(8192)
                    buildString {
                        while (length <= 1048576) {
                            val n = reader.read(buffer)
                            if (n < 0) break
                            append(buffer, 0, n)
                        }
                    }
                }
                parseRemotes(text)
            }
        }
    }
    fun browse(uri: Uri) = launchTask {
        val (entries, usage) = withContext(Dispatchers.IO) {
            Cloud(ctx, uri.authority!!).use { client ->
                val files = RemoteEntry(client, uri.remotePath()).children()
                val about = runCatching { client.call("about", "").optJSONObject("Usage") }.getOrNull()
                val space = listOf("used", "free").mapNotNull { key ->
                    about?.optLong(key, -1)?.takeIf { it >= 0 }?.let { "${Formatter.formatFileSize(ctx,it)} $key" }
                }.joinToString(" · ")
                files.sortedWith(compareBy({ !it.folder }, { it.name.lowercase() })) to space
            }
        }
        rows = entries
        quota = usage
        filter = ""
        current = uri
    }
    val signIn = rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) { result ->
        val id = result.data?.getStringExtra("account")
        if (result.resultCode == android.app.Activity.RESULT_OK && id != null) {
            labels = accounts.labels()
            browse(remoteUri(id, ""))
        }
    }
    Dialog(onDismissRequest = onClose) {
        Surface(shape = MaterialTheme.shapes.extraLarge) {
            Column(Modifier.fillMaxWidth().fillMaxHeight(.85f).padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val here = current
                Text(if (here == null) "Cloud accounts" else labels[here.authority] ?: "Cloud", style = MaterialTheme.typography.titleLarge)
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error)
                if (here == null) {
                    LazyColumn(Modifier.weight(1f)) {
                        item {
                            Text("Connect an account", style = MaterialTheme.typography.titleMedium)
                            Text("Grant file access to browse and back up folders. Google uses Android account permissions. Dropbox and OneDrive open your browser and show Rclone on the consent screen.", style = MaterialTheme.typography.bodySmall)
                            providers.forEach { (key, label) ->
                                Button(modifier = Modifier.fillMaxWidth(), enabled = !busy, onClick = {
                                    error = ""
                                    signIn.launch(android.content.Intent(ctx, SignInActivity::class.java).putExtra("provider", key))
                                }) { Text("Sign in to $label") }
                            }
                        }
                        items(available) { remote ->
                            Button(enabled = !busy, onClick = {
                                launchTask {
                                    val id = withContext(Dispatchers.IO) { accounts.add(remote) }
                                    labels = accounts.labels()
                                    available = available - remote
                                    browse(remoteUri(id, ""))
                                }
                            }) { Text("Import ${remote.label}") }
                        }
                        items(labels.keys.toList()) { id ->
                            HorizontalDivider()
                            TextButton(enabled = !busy, onClick = { browse(remoteUri(id, "")) }) { Text("Browse · ${labels[id]}") }
                            TextButton(enabled = !busy, onClick = { accounts.remove(id); labels = accounts.labels() }) { Text("Forget on device") }
                        }
                    }
                    OutlinedButton({ importer.launch(arrayOf("*/*")) }, enabled = !busy) { Text("Advanced · Import config") }
                } else {
                    Text(here.path.orEmpty(), maxLines = 2)
                    if (quota.isNotBlank()) Text(quota, style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(filter, { filter = it }, singleLine = true, label = { Text("Find in this folder") })
                    LazyColumn(Modifier.weight(1f)) {
                        items(rows.filter { it.name.contains(filter, true) }) { entry ->
                            if (entry.folder) TextButton(enabled = !busy, onClick = {
                                browse(remoteUri(here.authority!!, entry.path))
                            }) { Text("›  ${entry.name}") }
                            else Text("${entry.name} · ${Formatter.formatFileSize(ctx, entry.size)}", Modifier.padding(vertical = 6.dp))
                        }
                    }
                    Button({ choose(here) }, enabled = !busy) { Text("Use this folder") }
                }
                Row {
                    if (here != null) TextButton(enabled = !busy, onClick = {
                        if (here.remotePath().isEmpty()) current = null
                        else browse(remoteUri(here.authority!!, here.remotePath().substringBeforeLast('/', "")))
                    }) { Text("Back") }
                    TextButton(onClose) { Text("Close") }
                }
            }
        }
    }
}

