package io.nexora.sync

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract as Docs
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.*
import java.util.UUID
import kotlin.concurrent.withLock

private fun restore(ctx:Context,log:Journal,rows:List<Journal.Row>)=synchronized(Backup.lock){
    liveLock.withLock{
        val clients=mutableMapOf<String,Cloud>()
        val roots=mutableMapOf<String,Entry>()
        try{
            Rollback(log,{store,uri->store.protectedBy(ctx,ctx.getSharedPreferences("replicas",Context.MODE_PRIVATE).getString(uri,uri)!!,true)}){key->
                roots.getOrPut(key){
                    val tree=Uri.parse(key)
                    if(tree.cloud()){
                        val id=tree.authority!!
                        RemoteEntry(clients.getOrPut(id){Cloud(ctx,id)},tree.remotePath())
                    }else{
                        val id=treeId(tree)
                        Local(ctx.contentResolver,Docs.buildDocumentUriUsingTree(tree,id),id,true)
                    }
                }
            }.run(rows)
        }finally{clients.values.forEach{it.close()}}
    }
}

@Composable
fun TransferHistory(){
    val ctx=LocalContext.current
    val scope=rememberCoroutineScope()
    val log=remember{Journal(ctx.noBackupFilesDir)}
    var rows by remember{mutableStateOf<List<Journal.Row>?>(null)}
    var choice by remember{mutableStateOf<List<Journal.Row>?>(null)}
    var bin by remember{mutableStateOf(false)}
    var whole by remember{mutableStateOf(false)}
    var message by remember{mutableStateOf("")}
    var busy by remember{mutableStateOf(false)}
    fun load(selected:List<Journal.Row>?=null){
        busy=true
        message=if(selected==null)"Loading…" else "Checking both versions…"
        scope.launch{
            try{
                rows=withContext(Dispatchers.IO){
                    if(selected!=null)restore(ctx,log,selected)
                    if(bin)log.bin() else log.recent()
                }
                message=if(selected!=null)"Rolled back ${selected.size} changes. Displaced data retained." else "Latest 200 events across all pairs and live folders"
            }catch(e:Exception){message=e.message?:"Check journal and folder access."}
            finally{busy=false}
        }
    }
    TextButton({bin=true;load()},enabled=!busy){Text("Recycle bin")}
    TextButton({bin=false;load()},enabled=!busy){Text("Transfer journal")}
    if(rows==null && message.isNotEmpty())Text(message)
    rows?.let{list->
        AlertDialog(onDismissRequest={if(!busy){rows=null;message=""}},title={Text(if(bin)"Recycle bin" else "Transfer journal")},
            text={Column{
                Text(if(bin && !busy && message.startsWith("Latest"))"Set-aside files. Existing destinations are never overwritten." else message)
                if(list.isEmpty())Text("No transfers yet.")
                LazyColumn{
                    items(list){entry->
                        Text(entry.toString(),style=MaterialTheme.typography.bodyMedium)
                        if(bin)TextButton({whole=false;choice=listOf(entry)},enabled=!busy){Text("Recover copy")}
                        if(entry.change())TextButton({whole=false;choice=listOf(entry)},enabled=!busy){
                            Text(when{entry.action=="Snapshot"->"Roll back cloud snapshot";entry.created()->"Set aside new copy";else->"Restore previous version"})
                        }
                        if(entry.job.isNotEmpty() && (entry.change() || entry.action=="Undo pending" || entry.action=="Resume job") && list.firstOrNull{it.job==entry.job && (it.change()||it.action=="Undo pending" || it.action=="Resume job")}===entry){
                            TextButton({
                                busy=true
                                scope.launch{
                                    try{
                                        val pending=withContext(Dispatchers.IO){log.resume(entry)}
                                        if(pending.isEmpty())message="Already rolled back."
                                        else{whole=entry.action!="Undo pending";choice=pending}
                                    }catch(e:Exception){message=e.message?:"Cannot load job"}
                                    finally{busy=false}
                                }
                            },enabled=!busy){Text((if(entry.action=="Undo pending" || entry.action=="Resume job"||entry.intent.isNotEmpty())"Resume undo · " else "Undo job · ")+entry.job.take(8))}
                        }
                        HorizontalDivider()
                    }
                }
            }},confirmButton={TextButton({rows=null;message=""},enabled=!busy){Text("Done")}})
    }
    if(bin)choice?.let{items->
        AlertDialog(onDismissRequest={choice=null},title={Text("Recover this copy?")},text={Text(items.first().path)},
            confirmButton={TextButton({choice=null;load(items)}){Text("Recover")}})
    }
    if(!bin)choice?.let{pending->
        val first=pending.first()
        AlertDialog(onDismissRequest={choice=null},title={Text(if(whole)"Undo job "+first.job.take(8)+"?" else "Roll back change?")},
            text={Text("${pending.size} changes in ${pending.distinctBy{it.root}.size} destinations.\n"+
                pending.take(4).joinToString("\n"){it.path+" · "+Uri.parse(it.root).path}+
                "\nNew files move to hidden .previous copies. Older snapshots become current. Live sends stay on the host. Pause schedules and live sync first. A failure can leave a partial rollback.")},
            confirmButton={TextButton({choice=null;load(pending)}){Text("Roll back")}},
            dismissButton={TextButton({choice=null}){Text("Cancel")}})
    }
}
