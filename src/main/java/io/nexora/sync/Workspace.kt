package io.nexora.sync

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.*
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

@Composable
fun StoragePool() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var rows by remember { mutableStateOf(emptyList<String>()) }
    var results by remember { mutableStateOf(emptyList<String>()) }
    var summary by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    Text("Cloud storage", style = MaterialTheme.typography.headlineMedium)
    Text("Compare connected accounts. Free space is summed where reported. Duplicate accounts can inflate the total. Each provider keeps its own files and limits.")
    OutlinedTextField(query, { query = it }, enabled = !busy, singleLine = true, label = { Text("Optional root filename search") })
    Button(enabled = !busy, onClick = {
        val accounts = Accounts(context).labels()
        busy = true
        rows = emptyList()
        results = emptyList()
        summary = if (accounts.isEmpty()) "Add an account under Backup first." else "Reading provider quotas…"
        scope.launch {
            try {
                var free = 0L
                var known = 0
                var best = -1L
                var suggested = ""
                fun format(bytes: Long) = if (bytes < 0) "unknown" else Formatter.formatFileSize(context, bytes)
                for ((id, label) in accounts) {
                    try {
                        val (quota, matches) = withContext(Dispatchers.IO) {
                            Cloud(context, id).use { c ->
                                val usage = runCatching { c.call("about", "").optJSONObject("Usage") }.getOrNull()
                                val files = if (query.isBlank()) emptyList() else RemoteEntry(c, "").children()
                                    .filter { it.name.contains(query.trim(), true) }.take(40).map { "$label / ${it.name}" }
                                usage to files
                            }
                        }
                        results = results + matches
                        val left = quota?.optLong("free", -1) ?: -1
                        val used = quota?.optLong("used", -1) ?: -1
                        if (left >= 0) { free += left; known++ }
                        if (left > best) { best = left; suggested = label }
                        rows = rows + "$label\n${format(used)} used · ${format(left)} free"
                    } catch (e: CancellationException) { throw e }
                    catch (_: Exception) { rows = rows + "$label\nUnavailable. Check sign-in and connection." }
                }
                if (accounts.isNotEmpty()) summary = if (known == 0) "No available quota data."
                    else "${format(free)} free across $known accounts\nMost space · $suggested"
            } finally { busy = false }
        }
    }) { Text("Check storage & search") }
    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    Text(summary, style = MaterialTheme.typography.titleMedium)
    rows.forEach { Text(it); HorizontalDivider() }
    if (results.isNotEmpty()) Text("Matches · up to 40 per account")
    results.forEach { Text(it) }
    BalancePanel()
}

@Composable
fun Utilities() {
    val ctx = LocalContext.current
    val resolver = ctx.contentResolver
    val scope = rememberCoroutineScope()
    var photo by remember { mutableStateOf<Bitmap?>(null) }
    var text by remember { mutableStateOf("") }
    var caption by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    fun task(action: suspend () -> String) {
        busy = true
        status = ""
        scope.launch {
            try { status = withContext(Dispatchers.IO) { action() } }
            catch (e: Exception) { status = e.message ?: "Could not process this file." }
            finally { busy = false }
        }
    }
    val pick = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if (uri != null) {
            photo = null
            caption = ""
            text = ""
            task {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                check(bounds.outWidth > 0 && bounds.outHeight > 0) { "Select a readable image." }
                var factor = 1
                while (maxOf(bounds.outHeight,bounds.outWidth) / factor > 2400) factor *= 2
                val image = resolver.openInputStream(uri)?.use { input ->
                    BitmapFactory.decodeStream(input, null, BitmapFactory.Options().apply { inSampleSize = factor })
                } ?: error("Cannot decode image.")
                withContext(Dispatchers.Main) { photo = image }
                val frame = InputImage.fromBitmap(image, 0)
                val ocr = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                val labeler = ImageLabeling.getClient(ImageLabelerOptions.DEFAULT_OPTIONS)
                try {
                    val recognized = Tasks.await(ocr.process(frame), 60, TimeUnit.SECONDS).text
                    val labels = Tasks.await(labeler.process(frame), 60, TimeUnit.SECONDS)
                        .take(6).joinToString(" · ") { it.text }
                    withContext(Dispatchers.Main) { text = recognized; caption = labels }
                    if (recognized.isBlank()) "No Latin text recognized." else "Review the text before exporting."
                } finally { ocr.close(); labeler.close() }
            }
        }
    }
    val hash = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if (uri != null) task {
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(65536)
            val input = resolver.openInputStream(uri) ?: error("Cannot open file.")
            input.use {
                while (true) {
                    val n = it.read(buffer)
                    if (n < 0) break
                    digest.update(buffer,0,n)
                }
            }
            "SHA-256\n" + digest.digest().joinToString("") { "%02x".format(it) }
        }
    }
    val share = rememberLauncherForActivityResult(OpenMultipleDocuments()) { files ->
        if (files.isNotEmpty()) {
            val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = "*/*"
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(files))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            ctx.startActivity(Intent.createChooser(intent, "Share selected files"))
        }
    }
    fun save(uri: Uri?, kind: String) {
        if (uri == null) return
        task {
            val stream = resolver.openOutputStream(uri) ?: error("Cannot save output.")
            stream.use { out ->
                when (kind) {
                    "text" -> out.write(text.toByteArray())
                    "jpeg" -> check(requireNotNull(photo).compress(Bitmap.CompressFormat.JPEG, 82, out))
                    else -> {
                        val bitmap = requireNotNull(photo)
                        val pdf = PdfDocument()
                        try {
                            val page = pdf.startPage(PdfDocument.PageInfo.Builder(bitmap.width, bitmap.height, 1).create())
                            page.canvas.drawBitmap(bitmap, 0f,0f,null)
                            pdf.finishPage(page)
                            pdf.writeTo(out)
                        } finally { pdf.close() }
                    }
                }
            }
            "Saved successfully."
        }
    }
    val pdf = rememberLauncherForActivityResult(CreateDocument("application/pdf")) { save(it,"pdf") }
    val jpeg = rememberLauncherForActivityResult(CreateDocument("image/jpeg")) { save(it,"jpeg") }
    val txt = rememberLauncherForActivityResult(CreateDocument("text/plain")) { save(it,"text") }
    Text("File tools", style = MaterialTheme.typography.headlineMedium)
    ImageSearch()
    HorizontalDivider()
    Text("Choose files to send through Android sharing, including Quick Share on supported devices.")
    OutlinedButton({ share.launch(arrayOf("*/*")) }, enabled = !busy) { Text("Share files") }
    OutlinedButton({ hash.launch(arrayOf("*/*")) }, enabled = !busy) { Text("Calculate SHA-256") }
    HorizontalDivider()
    Text("Offline image tools", style = MaterialTheme.typography.titleLarge)
    Text("Recognize Latin text and suggest image labels on this device. PDF and JPEG exports use the preview resolution.")
    Button({ pick.launch(arrayOf("image/*")) }, enabled = !busy) { Text("Analyze image") }
    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    SelectionContainer { Text(status) }
    photo?.let {
        Image(it.asImageBitmap(), "Selected image", Modifier.fillMaxWidth().height(180.dp))
        Text(caption)
        Row {
            TextButton({ pdf.launch("StarSync.pdf") }, enabled = !busy) { Text("Image to PDF") }
            TextButton({ jpeg.launch("StarSync.jpg") }, enabled = !busy) { Text("Save JPEG") }
        }
        OutlinedTextField(text, { value -> text = value }, enabled = !busy, label = { Text("Recognized text") }, maxLines = 10)
        OutlinedButton({ txt.launch("StarSync.txt") }, enabled = !busy && text.isNotBlank()) { Text("Export text") }
    }
}



