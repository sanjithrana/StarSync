package io.nexora.sync

import android.net.Uri
import android.provider.DocumentsContract
import android.text.format.Formatter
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
import java.security.MessageDigest

internal fun findDuplicates(root: Entry, check: () -> Unit): List<List<String>> {
    val groups = linkedMapOf<List<Byte>, MutableList<String>>()
    val buffer = ByteArray(65536)
    fun scan(folder: Entry, prefix: String) {
        check()
        for (file in folder.children()) {
            check()
            val path = prefix + file.name
            if (file.folder) {
                scan(file, "$path/")
                continue
            }
            val digest = MessageDigest.getInstance("SHA-256")
            file.read().use {
                while (true) {
                    check()
                    val count = it.read(buffer)
                    if (count < 0) break
                    digest.update(buffer, 0, count)
                }
            }
            groups.getOrPut(digest.digest().toList()) { mutableListOf() }.add(path)
        }
    }
    scan(root, "")
    return groups.values.filter { it.size > 1 }
}

@Composable
fun LocalBrowser(tree: Uri, close: () -> Unit) {
    val ctx = LocalContext.current
    val root = remember(tree) {
        Local(ctx.contentResolver, DocumentsContract.buildDocumentUriUsingTree(tree, treeId(tree)), treeId(tree), true)
    }
    var stack by remember { mutableStateOf(listOf(root)) }
    var rows by remember { mutableStateOf(emptyList<Local>()) }
    var filter by remember { mutableStateOf("") }
    var largeFirst by remember { mutableStateOf(false) }
    var duplicates by remember { mutableStateOf(false) }
    var groups by remember { mutableStateOf(emptyList<List<String>>()) }
    var busy by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    val prefs=remember{ctx.getSharedPreferences("fileStars",0)}
    val scope=rememberCoroutineScope()
    var revision by remember{mutableIntStateOf(0)}
    var tag by remember{mutableStateOf("")}
    var hidden by remember{mutableStateOf(false)}
    var oldOnly by remember{mutableStateOf(false)}
    var starred by remember{mutableStateOf(false)}
    var focus by remember{mutableStateOf<Local?>(null)}
    var action by remember{mutableStateOf("")}
    var value by remember{mutableStateOf("")}
    var chart by remember{mutableStateOf<Map<String,Long>?>(null)}
    var message by remember{mutableStateOf("")}
    chart?.let{groups->
        val sum=groups.values.sum().coerceAtLeast(1)
        AlertDialog(onDismissRequest={chart=null},title={Text("Storage by type")},text={Column{
            groups.entries.sortedByDescending{it.value}.forEach{(label,size)->
                val ratio=size.toFloat()/sum
                Text(label+" "+Formatter.formatFileSize(ctx,size)+" ("+(ratio*100).toInt()+"%)")
                LinearProgressIndicator(progress={ratio},modifier=Modifier.fillMaxWidth())
            }
            Text(message)
        }},confirmButton={TextButton({chart=null}){Text("Close")}})
    }
    fun work(block:()->String){
        busy=true
        action=""
        scope.launch{
            try{message=withContext(Dispatchers.IO){synchronized(Backup.lock){block()}}}
            catch(e:Exception){message=e.message?:"Operation failed"}
            finally{revision++;busy=false}
        }
    }
    val zip=androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/zip")){dest->
        val source=focus
        if(dest!=null && source!=null)work{
            check(dest!=source.uri && DocumentsContract.getDocumentId(source.uri)!=runCatching{DocumentsContract.getDocumentId(dest)}.getOrNull())
            val hash=MessageDigest.getInstance("SHA-256")
            java.util.zip.ZipOutputStream(ctx.contentResolver.openOutputStream(dest)!!).use{out->
                out.putNextEntry(java.util.zip.ZipEntry(source.name))
                java.security.DigestInputStream(source.read(),hash).use{it.copyTo(out)}
                out.closeEntry()
            }
            java.util.zip.ZipInputStream(ctx.contentResolver.openInputStream(dest)!!).use{input->
                check(input.nextEntry?.name==source.name)
                Vault.check(input,hash.digest())
            }
            "ZIP saved and verified"
        }
    }
    LaunchedEffect(stack, duplicates, revision) {
        busy = true
        error = ""
        filter = ""
        val current = stack.last()
        try {
            if (duplicates) groups = withContext(Dispatchers.IO) { findDuplicates(current) { ensureActive() } }
            else rows = withContext(Dispatchers.IO) { current.children() }
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) { error = e.message ?: "Cannot read this folder." }
        finally { busy = false }
    }
    Dialog(onDismissRequest = close) {
        Surface(shape = MaterialTheme.shapes.extraLarge) {
            Column(Modifier.fillMaxWidth().fillMaxHeight(.85f).padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (duplicates) "Exact duplicates" else "Device files", style = MaterialTheme.typography.titleLarge)
                Text(stack.joinToString("/") { it.name }, maxLines = 2)
                if(message.isNotBlank())TextButton({message=""}){Text(message,maxLines=4)}
                when {
                    busy -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    error.isNotEmpty() -> Text(error, color = MaterialTheme.colorScheme.error)
                    duplicates -> {
                        Text("${groups.size} matching groups by SHA-256. No files were changed.")
                        LazyColumn(Modifier.weight(1f)) {
                            items(groups) {
                                HorizontalDivider()
                                Text(it.joinToString("\n"), Modifier.padding(vertical = 10.dp))
                            }
                        }
                    }
                    else -> {
                        OutlinedTextField(filter, { filter = it }, label = { Text("Find names or tags") }, singleLine = true)
                        TextButton({ largeFirst = !largeFirst }) { Text(if (largeFirst) "Sort by name" else "Show largest first") }
                        Row{
                            TextButton({hidden=!hidden}){Text(if(hidden)"Hide dotfiles" else "Show hidden")}
                            TextButton({starred=!starred}){Text(if(starred)"All" else "Favorites")}
                            TextButton({focus=null;value="";action="New folder"}){Text("+ Folder")}
                        }
                        TextButton({oldOnly=!oldOnly}){Text(if(oldOnly)"Show all ages" else "Files older than 90 days")}
                        val cutoff=System.currentTimeMillis()-90L*86400000
                        val visible = rows.filter { (!oldOnly||it.folder||it.modified in 1L..cutoff) && (hidden||!it.name.startsWith(".")) && (!starred||prefs.getBoolean(it.uri.toString(),false)) && (it.name.contains(filter,true)||prefs.getString("tag:"+it.uri,"").orEmpty().contains(filter,true)) }
                        LazyColumn(Modifier.weight(1f)) {
                            items(if (largeFirst) visible.sortedByDescending { it.size } else visible.sortedBy { it.name.lowercase() }) { file ->
                                Row{
                                    val key=file.uri.toString()
                                    val star=prefs.getBoolean(key,false)
                                    TextButton({prefs.edit().putBoolean(key,!star).apply();revision++}){Text(if(star)"★" else "☆")}
                                    TextButton({
                                        if(file.folder)stack=stack+file else{focus=file;tag=prefs.getString("tag:"+file.uri,"").orEmpty();action="File"}
                                    },Modifier.weight(1f)){
                                        Text(if(file.folder)"› "+file.name else file.name+" · "+Formatter.formatFileSize(ctx,file.size.coerceAtLeast(0))+" "+prefs.getString("tag:"+file.uri,"").orEmpty())
                                    }
                                    if(!file.name.startsWith(".starsync-"))TextButton({focus=file;value=file.name;action="Rename"}){Text("Rename")}
                                }
                            }
                        }
                        Row{
                            TextButton({ duplicates = true }) { Text("Duplicates") }
                            TextButton({val current=stack.last();busy=true;scope.launch{
                                try{
                                    val groups=mutableMapOf<String,Long>()
                                    message=withContext(Dispatchers.IO){synchronized(Backup.lock){storageReport(current,groups)}}
                                    chart=groups
                                }catch(e:Exception){message=e.message?:"Scan failed"}finally{busy=false}
                            }}){Text("Storage report")}
                        }
                    }
                }
                Row {
                    if (duplicates || stack.size > 1) TextButton({
                        if (duplicates) duplicates = false else stack = stack.dropLast(1)
                    }) { Text("Back") }
                    TextButton(close) { Text("Close") }
                }
            }
        }
    }
    if(action=="File")focus?.let{file->
        AlertDialog(onDismissRequest={action=""},title={Text(file.name)},text={Column{
            TextButton({action=""
                runCatching{ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW).setDataAndType(file.uri,ctx.contentResolver.getType(file.uri)?:"*/*").addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION))}
                    .onFailure{message="No viewer available"}
            }){Text("Open with")}
            OutlinedTextField(tag,{tag=it.take(100)},singleLine=true,label={Text("Tags")})
            TextButton({prefs.edit().putString("tag:"+file.uri,tag.trim()).apply();revision++;action=""}){Text("Save tags")}
            if(!file.name.startsWith(".starsync-"))TextButton({action="Recycle"}){Text("Move to recycle bin")}
            if(file.name.endsWith(".zip",true))TextButton({
                val parent=stack.last()
                work{
                    val tmp=java.io.File.createTempFile("archive",".zip",ctx.cacheDir)
                    try{
                        file.read().use{input->tmp.outputStream().use{out->
                            val buf=ByteArray(65536)
                            var bytes=0L
                            while(true){
                                val n=input.read(buf)
                                if(n<0)break
                                bytes+=n
                                require(bytes<=512L*1024*1024){"Maximum ZIP size is 512 MiB"}
                                out.write(buf,0,n)
                            }
                        }}
                        extractZip(tmp,parent)
                    }finally{tmp.delete()}
                }
            }){Text("Extract ZIP into new folder")}
            TextButton({action="";zip.launch(file.name+".zip")}){Text("Export verified ZIP")}
            TextButton({work{file.read().use{TeamClient.hashStream(it)}}}){Text("Calculate SHA-256")}
        }},confirmButton={TextButton({action=""}){Text("Close")}})
    }
    if(action=="Recycle")focus?.let{file->
        AlertDialog(onDismissRequest={action=""},title={Text("Set aside "+file.name+"?")},
            text={Text("Keeps a hidden copy in the same folder. No space is freed. Two-way sync may copy it back. Use Recycle bin in Backup to recover.")},
            confirmButton={TextButton({
                val path=(stack.drop(1).map{it.name}+file.name).joinToString("/")
                work{
                    val log=Journal(ctx.noBackupFilesDir)
                    log.begin(java.util.UUID.randomUUID().toString())
                    Rollback(log){root}.recycle(tree.toString(),path)
                    "File moved to recycle bin"
                }
            }){Text("Set aside")}},dismissButton={TextButton({action=""}){Text("Cancel")}})
    }
    if(action=="New folder"||action=="Rename"){
        val name=value.trim()
        val valid=name.isNotEmpty()&&name!="."&&name!=".."&&!name.startsWith(".starsync-")&&name.none{it in "/\\:"||it.code<32}
        AlertDialog(onDismissRequest={action=""},title={Text(action)},text={
            OutlinedTextField(value,{value=it},singleLine=true,label={Text("Name")})
        },confirmButton={TextButton({
            val current=stack.last()
            val item=focus
            work{
                check(current.children().none{it.name.equals(name,true)}){"Name already exists"}
                if(item==null)current.create(name,true) else{
                    val old=item.uri.toString()
                    item.publish(name)
                    if(prefs.contains("tag:"+old))prefs.edit().putString("tag:"+item.uri,prefs.getString("tag:"+old,"")).remove("tag:"+old).apply()
                    if(prefs.getBoolean(old,false))prefs.edit().remove(old).putBoolean(item.uri.toString(),true).apply()
                }
                "Saved $name"
            }
        },enabled=valid){Text("Save")}},dismissButton={TextButton({action=""}){Text("Cancel")}})
    }
}

private fun storageReport(root:Local,groups:MutableMap<String,Long>):String{
    var screenshots=0
    var videos=0
    var empty=0
    var old=0
    var total=0L
    val cutoff=System.currentTimeMillis()-365L*86400000
    fun scan(folder:Local){
        val children=folder.children()
        if(children.isEmpty())empty++
        for(entry in children){
            if(entry.folder){scan(entry);continue}
            val category=when(entry.name.substringAfterLast('.', "").lowercase()){
                "jpg","jpeg","png","webp","gif","heic"->"Photos"
                "mp4","mov","mkv","avi","webm"->"Video"
                "mp3","m4a","flac","ogg","wav"->"Audio"
                "pdf","txt","doc","docx","xlsx","csv"->"Documents"
                "zip","star","gz","7z"->"Archives"
                else->"Other"
            }
            groups[category]=(groups[category]?:0L)+entry.size.coerceAtLeast(0)
            total+=entry.size.coerceAtLeast(0)
            if(entry.name.contains("screenshot",true))screenshots++
            if(entry.name.substringAfterLast('.').lowercase() in setOf("mp4","mov","mkv","avi","webm"))videos++
            if(entry.modified in 1L..cutoff)old++
        }
    }
    scan(root)
    return "$total bytes • $videos videos • $screenshots screenshot names • $empty empty folders • $old files over a year old"
}
