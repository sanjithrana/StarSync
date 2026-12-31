package io.nexora.sync

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract as Docs
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.*
import java.io.*
import java.security.MessageDigest
import java.util.UUID

private fun Context.localTree(uri: Uri) = Local(contentResolver,
    Docs.buildDocumentUriUsingTree(uri, treeId(uri)), treeId(uri), true)

private class Restore(private val root: Entry) : Vault.Target {
    private val dirs = mutableMapOf("" to root)
    private lateinit var temp: Entry
    private fun parent(path: String) = dirs.getValue(path.substringBeforeLast('/', ""))
    override fun directory(path: String) {
        dirs[path] = parent(path).create(path.substringAfterLast('/'), true)
    }
    override fun create(path: String): OutputStream {
        temp = parent(path).create(".starsync-${UUID.randomUUID()}.part", false)
        return temp.write()
    }
    override fun verify(path: String, sha256: ByteArray) {
        temp.finishWrite()
        Vault.check(temp.read(), sha256)
        val name = path.substringAfterLast('/')
        check(parent(path).children().none { it.name.equals(name, true) })
        temp.publish(name)
    }
}

internal suspend fun Context.capture(source: Uri, file: File, password: CharArray, compress:Boolean=false): Int {
    val job = currentCoroutineContext()
    var cloud: Cloud? = null
    var count = 0
    try {
        val tree = if (source.cloud()) {
            val client = Cloud(this, source.authority!!)
            cloud = client
            RemoteEntry(client, source.remotePath())
        } else localTree(source)
        file.outputStream().use { output ->
            val writer = Vault.Writer(output, password,compress)
            fun walk(folder: Entry, prefix: String) {
                for (child in folder.children()) {
                    job.ensureActive()
                    val path = prefix + child.name
                    if (child.name.startsWith(".starsync-") && child.name.endsWith(".part")) continue
                    if (child.folder) {
                        writer.add(path, null)
                        walk(child, "$path/")
                    } else {
                        child.read().use { writer.add(path, it) }
                        count++
                    }
                }
            }
            walk(tree, "")
            writer.finish()
        }
        check(file.inputStream().use { Vault.read(it, password, null) } == count)
        return count
    } finally { cloud?.close() }
}

private fun Context.shareFile(file: File, type: String) {
    val uri = FileProvider.getUriForFile(this, "$packageName.exports", file)
    startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
        this.type = type
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }, "Share with a device"))
}

@Composable
fun Recovery(source: String,pair:Int) {
    PrivateView()
    val ctx = LocalContext.current
    val resolver = ctx.contentResolver
    val scope = rememberCoroutineScope()
    var compress by remember{mutableStateOf(false)}
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var archive by remember { mutableStateOf<Uri?>(null) }
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var snapshots by remember { mutableStateOf(emptyList<File>()) }
    val home = remember { File(ctx.filesDir, "snapshots") }
    fun refresh() { snapshots = home.listFiles()?.filter { it.extension == "star" }?.sortedByDescending { it.name }.orEmpty() }
    LaunchedEffect(Unit) { refresh() }
    fun run(label: String, block: suspend (CharArray) -> String) {
        busy = true
        status = label
        val secret = password.toCharArray()
        password = ""
        confirmation = ""
        scope.launch {
            try { status = withContext(Dispatchers.IO) { block(secret) }; refresh() }
            catch (e: Exception) { status = "Stopped. " + (e.message ?: "Check archive integrity, passphrase and free space.") }
            finally { secret.fill(' '); busy = false }
        }
    }
    var paths by remember(archive){mutableStateOf<List<String>?>(null)}
    var query by remember(archive){mutableStateOf("")}
    var selected by remember(archive){mutableStateOf("")}
    val importer = rememberLauncherForActivityResult(OpenDocument()) { if (it != null) archive = it }
    val restore = rememberLauncherForActivityResult(OpenDocumentTree()) { dest ->
        val uri = archive
        if (dest != null && uri != null) run("Checking snapshot before restore…") { key ->
            fun input() = resolver.openInputStream(uri) ?: error("Cannot open this archive.")
            val choice=selected
            input().use {
                if(choice.isEmpty()) Vault.read(it,key,null)
                else check(choice in Vault.index(it,key)){"Selection missing from archive"}
            }
            val name = "StarSync-Recovery-${UUID.randomUUID().toString().take(10)}"
            val root = ctx.localTree(dest).create(name, true)
            val files = input().use { Vault.extract(it, key, Restore(root),choice) }
            "Restored and verified $files files in $name"
        }
    }
    val export = rememberLauncherForActivityResult(CreateDocument("application/octet-stream")) { dest ->
        val uri = archive
        if (dest != null && uri != null) run("Exporting encrypted snapshot…") {
            val digest = MessageDigest.getInstance("SHA-256")
            val src = resolver.openInputStream(uri) ?: error("Cannot open archive.")
            java.security.DigestInputStream(src, digest).use { input ->
                val out = resolver.openOutputStream(dest) ?: error("Cannot write archive.")
                out.use { input.copyTo(it) }
            }
            Vault.check(resolver.openInputStream(dest) ?: error("Cannot verify saved copy."), digest.digest())
            "Export verified. Keep the passphrase separately."
        }
    }
    Text("Vault & recovery", style = MaterialTheme.typography.headlineMedium)
    Text("Save a full encrypted version of the Copy from folder. Keep this screen open. Export a copy before uninstalling. A lost passphrase cannot be reset.")
    if (source.isEmpty()) Text("Choose a source under Backup first.")
    Row{Checkbox(compress,{compress=it});Text("Compress manual archive (requires StarSync 0.16+)")}
    OutlinedTextField(password, { password = it }, label = { Text("Passphrase · 12+ characters") },
        singleLine = true, enabled = !busy, visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
    OutlinedTextField(confirmation, { confirmation = it }, label = { Text("Confirm for new snapshot only") },
        singleLine = true, enabled = !busy, visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
    Button(enabled = !busy && source.isNotEmpty() && password.length >= 12 && password == confirmation, onClick = {
        run("Encrypting and checking files…") { key ->
            home.mkdirs()
            val temp = File.createTempFile("snapshot-", ".part", home)
            try {
                val n = ctx.capture(Uri.parse(source), temp, key,compress)
                val stamp = java.text.SimpleDateFormat("yyyyMMdd-HHmmss-SSS", java.util.Locale.US).format(java.util.Date())
                val out = File(home, "StarSync-$stamp.star")
                check(!out.exists() && temp.renameTo(out))
                withContext(Dispatchers.Main) { archive = Uri.fromFile(out) }
                "Saved and checked $n files."
            } finally { temp.delete() }
        }
    }) { Text("Create encrypted snapshot") }
    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    Text(status)
    OutlinedButton({ importer.launch(arrayOf("*/*")) }, enabled = !busy) { Text("Open external .star file") }
    VaultSchedule(pair,source,password,confirmation,!busy){password="";confirmation=""}
    Text("Versions on this device · ${snapshots.size}", style = MaterialTheme.typography.titleMedium)
    snapshots.forEach { file ->
        TextButton({ archive = Uri.fromFile(file) }, enabled = !busy) { Text(file.name) }
    }
    archive?.let { uri ->
        Text("Selected · ${uri.lastPathSegment}")
        val ready = !busy && password.length >= 12
        Row {
            TextButton(enabled = ready, onClick = {
                run("Testing snapshot…") { key ->
                    val input = resolver.openInputStream(uri) ?: error("Cannot open snapshot.")
                    "Verified " + input.use { Vault.read(it, key, null) } + " files."
                }
            }) { Text("Verify") }
            TextButton({ restore.launch(null) }, enabled = ready) { Text("Restore to new folder") }
        }
        TextButton(enabled=ready,onClick={
            run("Verifying archive..."){key->
                val index=resolver.openInputStream(uri)!!.use{Vault.index(it,key)}
                withContext(Dispatchers.Main){paths=index}
                "Enter your passphrase again before recovery."
            }
        }){Text("Browse files and folders")}
        paths?.let{entries->
            OutlinedTextField(query,{query=it},label={Text("Filter archive paths")})
            androidx.compose.foundation.lazy.LazyColumn(Modifier.height(180.dp)){
                val matches=entries.filter{it.contains(query,true)}
                items(matches.size){i->TextButton({selected=matches[i]},enabled=!busy){Text(matches[i])}}
            }
            TextButton({selected="";paths=null},enabled=!busy){Text("Clear selection and close list")}
        }
        Text(if(selected.isEmpty())"Recovery scope • Entire archive" else "Recovery scope • $selected")
        if (uri.scheme == "file" && !busy) SendSnapshot(File(uri.path!!))
        if (uri.scheme == "file") Row {
            TextButton({ export.launch(uri.lastPathSegment!!) }, enabled = !busy) { Text("Export") }
            TextButton({ ctx.shareFile(File(uri.path!!), "application/octet-stream") }, enabled = !busy) { Text("Share / Quick Share") }
        }
    }
}



@Composable
fun SharedVault(intent:Intent,close:()->Unit){
    PrivateView()
    val ctx=LocalContext.current
    val scope=rememberCoroutineScope()
    val streams=remember(intent){runCatching{
        if(intent.action==Intent.ACTION_SEND_MULTIPLE)intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty().toList()
        else listOfNotNull(intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))
    }.getOrDefault(emptyList())}
    val granted=streams.size in 1..100 && runCatching{streams.all{uri->
        uri.scheme=="content" && uri.authority!=ctx.packageName+".exports" &&
        ctx.checkUriPermission(uri,android.os.Process.myPid(),android.os.Process.myUid(),Intent.FLAG_GRANT_READ_URI_PERMISSION)==android.content.pm.PackageManager.PERMISSION_GRANTED
    }}.getOrDefault(false)
    var name by remember{mutableStateOf("Shared-file")}
    var key by remember{mutableStateOf("")}
    var repeat by remember{mutableStateOf("")}
    var busy by remember{mutableStateOf(false)}
    var saved by remember{mutableStateOf<File?>(null)}
    var status by remember{mutableStateOf("")}
    Column(Modifier.fillMaxSize().padding(24.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)){
        Text("Encrypt shared file",style=MaterialTheme.typography.headlineMedium)
        if(!granted)Text("Share 1 to 100 readable files with StarSync.")
        else if(saved==null){
            if(streams.size>1)Text("Encrypt all "+streams.size+" files into one archive with numbered filenames.") else Text("From "+streams.first().authority+". Choose a filename with its extension. The encrypted snapshot stays in Vault & recovery.")
            if(streams.size==1)OutlinedTextField(name,{name=it},enabled=!busy,label={Text("Filename")},singleLine=true)
            OutlinedTextField(key,{key=it},enabled=!busy,label={Text("Passphrase • 12+ characters")},visualTransformation=PasswordVisualTransformation())
            OutlinedTextField(repeat,{repeat=it},enabled=!busy,label={Text("Confirm passphrase")},visualTransformation=PasswordVisualTransformation())
            Button(enabled=!busy && key.length>=12 && key==repeat && name.isNotBlank() && name.none{it in "/\\:"},onClick={
                val secret=key.toCharArray()
                val filename=name
                key="";repeat="";busy=true;status="Encrypting and verifying..."
                scope.launch{
                    try{
                        saved=withContext(Dispatchers.IO){
                            val dir=File(ctx.filesDir,"snapshots").apply{mkdirs()}
                            val temp=File.createTempFile("shared-",".part",dir)
                            try{
                                temp.outputStream().use{out->
                                    val writer=Vault.Writer(out,secret)
                                    streams.forEachIndexed{index,uri->
                                        val entry=if(streams.size==1)filename else {
                                            val original=runCatching{ctx.contentResolver.query(uri,arrayOf("_display_name"),null,null,null)?.use{if(it.moveToFirst())it.getString(0) else null}}.getOrNull()
                                            sharedName(index,original)
                                        }
                                        ctx.contentResolver.openInputStream(uri)!!.use{writer.add(entry,it)}
                                    }
                                    writer.finish()
                                }
                                check(temp.inputStream().use{Vault.read(it,secret,null)}==streams.size)
                                val final=File(dir,"Shared-"+UUID.randomUUID()+".star")
                                check(temp.renameTo(final))
                                final
                            }finally{temp.delete()}
                        }
                        status="Saved and verified. Keep your passphrase separately."
                    }catch(e:Exception){status=e.message?:"Cannot import file"}
                    finally{secret.fill(' ');busy=false}
                }
            }){Text("Create encrypted snapshot")}
        }
        Text(status)
        saved?.let{file->Button({ctx.shareFile(file,"application/octet-stream")}){Text("Send encrypted copy")}}
        TextButton(close,enabled=!busy){Text("Close")}
    }
}
