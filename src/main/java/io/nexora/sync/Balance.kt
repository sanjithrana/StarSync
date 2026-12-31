package io.nexora.sync

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.*
import java.io.*
import java.util.UUID

data class Capacity(val id: String, var free: Long, val total: Long)
fun placeNext(pool: List<Capacity>, bytes: Long): Capacity? {
    if (bytes < 0) return null
    return pool.filter { it.free >= bytes && it.total > 0 && it.free <= it.total }
        .maxWithOrNull(compareBy<Capacity> { (it.free - bytes).toDouble()/it.total }.thenBy { it.free })
}

private class SnapshotSource(private val path: File, private val directory: Boolean=true):Entry {
    override val name get()=path.name
    override val folder get()=directory
    override fun children()=listOf(SnapshotSource(path,false))
    override fun read()=path.inputStream()
    override fun write():OutputStream=error("Read only")
    override fun create(name:String,directory:Boolean):Entry=error("Read only")
    override fun publish(name:String)=error("Read only")
}

private suspend fun distribute(ctx:Context, pool:Map<String,String>, versions:List<File>,replica:Boolean=false):String {
    val clients=linkedMapOf<String,Cloud>()
    val capacities=mutableListOf<Capacity>()
    val report=mutableListOf<String>()
    val receipts=ctx.getSharedPreferences("placements",Context.MODE_PRIVATE)
    val folders=mutableMapOf<String,Entry>()
    val job=currentCoroutineContext()
    try{
        for((id,label) in pool){
            job.ensureActive()
            try {
                val c=Cloud(ctx,id)
                clients[id]=c
                val usage=c.call("about","").getJSONObject("Usage")
                val free=usage.optLong("free",-1)
                val total=usage.optLong("total",-1)
                require(total>0 && free in 0..total)
                val root=RemoteEntry(c,"")
                val matches=root.children().filter { it.name.equals("StarSync",true) }
                require(matches.size<=1 && matches.all{it.folder && it.name=="StarSync"})
                if(matches.isNotEmpty())folders[id]=matches.single()
                capacities.add(Capacity(id,free,total))
            } catch(e:CancellationException){throw e}
            catch(_:Exception){report.add("$label · unavailable, ambiguous folder or unknown quota")}
        }
        for(file in versions.sortedByDescending { it.length() }){
            job.ensureActive()
            if(!replica && receipts.contains(file.name))continue
            val dest=placeNext(capacities,file.length())
            if(dest==null){report.add("${file.name} · no eligible space");continue}
            val id=dest.id
            val label=pool.getValue(id)
            try{
                val target=folders.getOrPut(id){RemoteEntry(clients.getValue(id),"").create("StarSync",true)}
                val engine=Engine(false,log=Journal(ctx.noBackupFilesDir),destination=remoteUri(id,"StarSync").toString()){job.ensureActive()}
                engine.scan(SnapshotSource(file),target)
                check(engine.conflicts==0)
                dest.free-=file.length()
                if(!replica)check(receipts.edit().putString(file.name,label).commit())
                report.add("${file.name} → $label · verified")
            }catch(e:CancellationException){throw e}
            catch(_:Exception){
                capacities.remove(dest)
                report.add("${file.name} · check $label for conflicts, available space or connectivity")
            }
        }
    }finally{clients.values.forEach{it.close()}}
    return report.joinToString("\n").ifBlank{"All versions already have placement records."}
}

private suspend fun inspectPool(ctx:Context,pool:Map<String,String>,hash:Boolean):String{
    val report=mutableListOf<String>()
    val matches=linkedMapOf<String,MutableList<String>>()
    var total=0L
    var available=0L
    var included=0
    for((id,label) in pool){
        currentCoroutineContext().ensureActive()
        try{
            Cloud(ctx,id).use{cloud->
                val usage=runCatching{cloud.call("about","").getJSONObject("Usage")}.getOrNull()
                val free=usage?.optLong("free",-1)?:-1L
                val size=usage?.optLong("total",-1)?:-1L
                if(size>0 && free in 0..size){
                    available+=free
                    total+=size
                    included++
                    report.add("$label • "+free/1048576+" of "+size/1048576+" MiB available")
                }else report.add("$label • quota unknown")
                val dirs=RemoteEntry(cloud,"").children().filter{it.name.equals("StarSync",true)}
                if(dirs.isNotEmpty()){
                    val folder=dirs.single()
                    check(folder.folder && folder.name=="StarSync")
                    for(file in folder.children().filter{!it.folder&&it.name.endsWith(".star",true)}){
                        currentCoroutineContext().ensureActive()
                        report.add("  "+file.name+" • "+file.size+" bytes")
                        if(hash){
                            val digest=file.read().use{TeamClient.hashStream(it)}
                            matches.getOrPut(digest){mutableListOf()}.add("$label / "+file.name)
                        }
                    }
                }
            }
        }catch(e:CancellationException){throw e}
        catch(e:Exception){report.add("$label • incomplete scan. Check access and available space.")}
    }
    val duplicates=matches.values.filter{it.size>1}
    if(hash){
        report.add("Matching encrypted files • "+duplicates.size+" groups")
        duplicates.forEach{report.add(it.joinToString(" = "))}
    }
    return "Reported free space • "+available/1048576+" of "+total/1048576+" MiB across $included connections\n"+report.joinToString("\n")
}

@Composable
fun BalancePanel(){
    val ctx=LocalContext.current
    val scope=rememberCoroutineScope()
    val labels=remember{Accounts(ctx).labels()}
    val versions=remember{File(ctx.filesDir,"snapshots").listFiles()?.filter{it.extension=="star"}.orEmpty()}
    var selected by remember{mutableStateOf(setOf<String>())}
    var working by remember{mutableStateOf(false)}
    var status by remember{mutableStateOf("")}
    var confirm by remember{mutableStateOf(false)}
    val receipts=ctx.getSharedPreferences("placements",Context.MODE_PRIVATE)
    var replica by remember{mutableStateOf<File?>(null)}
    fun inspect(hash:Boolean){
        working=true
        val pool=labels.filterKeys{it in selected}
        scope.launch{
            try{status=withContext(Dispatchers.IO){inspectPool(ctx,pool,hash)}}
            finally{working=false}
        }
    }
    val waiting=versions.count{!receipts.contains(it.name)}
    HorizontalDivider()
    Text("Automatic placement",style=MaterialTheme.typography.titleLarge)
    Text("Choose where new encrypted Vault versions may go. The largest files go first, to the account with the highest projected free percentage. Existing copies stay in place.")
    if(labels.isEmpty())Text("Connect accounts in Backup first.")
    labels.forEach { (id,label)->
        Row(verticalAlignment=Alignment.CenterVertically){
            Checkbox(id in selected,{selected=if(it)selected+id else selected-id},enabled=!working)
            Text(label)
        }
    }
    Text("Pool totals may count duplicate sign-ins twice. The index lists .star files directly under StarSync. SHA-256 scanning downloads every listed file and compares encrypted bytes.")
    TextButton({inspect(false)},enabled=!working&&selected.isNotEmpty()){Text("View pool and available space")}
    TextButton({inspect(true)},enabled=!working&&selected.isNotEmpty()){Text("Download and check for exact duplicates")}
    if(selected.size==1){
        Text("Copy a local snapshot to the selected account. Existing copies stay in place.")
        versions.forEach{file->
            TextButton({replica=file},enabled=!working){Text("Copy "+file.name)}
        }
    }
    replica?.let{file->
        AlertDialog(onDismissRequest={replica=null},title={Text("Copy and verify snapshot?")},
            text={Text(file.name+" → "+labels[selected.single()]+"/StarSync. Verification downloads the copy.")},
            confirmButton={TextButton({
                val pool=labels.filterKeys{it in selected}
                replica=null;working=true
                scope.launch{
                    try{status=withContext(Dispatchers.IO){distribute(ctx,pool,listOf(file),true)}}
                    finally{working=false}
                }
            }){Text("Copy")}},dismissButton={TextButton({replica=null}){Text("Cancel")}})
    }
    Button(enabled=!working && selected.isNotEmpty() && waiting>0,onClick={confirm=true}){Text("Distribute $waiting new snapshots")}
    if(working) LinearProgressIndicator()
    if(status.isNotBlank()) Text(status)
    versions.forEach{file->
        receipts.getString(file.name,null)?.let{Text("${file.name} → $it",style=MaterialTheme.typography.bodySmall)}
    }
    if(confirm)AlertDialog(onDismissRequest={confirm=false},title={Text("Copy encrypted versions?")},
        text={Text("Copy up to $waiting snapshots into StarSync folders across the selected accounts. Verification downloads each copy. Keep this screen open. This action can use mobile data.")},
        confirmButton={TextButton({
            confirm=false;working=true
            scope.launch{
                try{status=withContext(Dispatchers.IO){distribute(ctx,labels.filterKeys{it in selected},versions)}}
                finally{working=false}
            }
        }){Text("Copy now")}},dismissButton={TextButton({confirm=false}){Text("Cancel")}})
}
