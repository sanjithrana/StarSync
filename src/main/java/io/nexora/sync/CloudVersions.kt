package io.nexora.sync

import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.*
import java.util.UUID

@Composable
fun CloudVersions(location:String,editable:Boolean,secure:Boolean)=key(location,secure){
    val ctx=LocalContext.current
    val scope=rememberCoroutineScope()
    var versions by remember{mutableStateOf<List<String>?>(null)}
    var selected by remember{mutableStateOf<String?>(null)}
    var sample by remember{mutableStateOf("")}
    var status by remember{mutableStateOf("")}
    var files by remember{mutableStateOf<List<String>>(emptyList())}
    var query by remember{mutableStateOf("")}
    var restoreVersion by remember{mutableStateOf("")}
    var working by remember{mutableStateOf(false)}
    fun run(target:String?=null,apply:Boolean=false){
        working=true
        val expected=versions?.firstOrNull()
        status=if(apply)"Verifying blocks before restoring…" else "Reading versions…"
        scope.launch{
            try{
                val result=withContext(Dispatchers.IO){
                    synchronized(Backup.lock){
                        val tree=Uri.parse(location)
                        Cloud(ctx,tree.authority!!).use{client->
                            val log=Journal(ctx.noBackupFilesDir)
                            log.begin(UUID.randomUUID().toString())
                            val store=DeltaStore(RemoteEntry(client,tree.remotePath()),log,location).protectedBy(ctx,location,secure)
                            when{
                                target==null->store.versions() to ""
                                apply->{
                                    store.prepareRevision(requireNotNull(expected),target)()
                                    null to "Restored as a new cloud revision."
                                }
                                else->versions to store.paths(target).joinToString("\u0000")
                            }
                        }
                    }
                }
                versions=result.first
                if(target!=null && !apply){
                    files=result.second.split("\u0000").filter{it.isNotEmpty()};query="";sample="${files.size} paths"
                    selected=target
                    status=""
                }else status=result.second
            }catch(e:Exception){status=e.message?:"Unable to open cloud versions."}
            finally{working=false}
        }
    }
    var selection by remember{mutableStateOf("")}
    val picker=androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree()){u->
        if(u!=null)scope.launch{
            working=true;status="Recovering..."
            try{
                status=withContext(Dispatchers.IO){
                    synchronized(Backup.lock){
                        val tree=Uri.parse(location)
                        val dest=Local(ctx.contentResolver,android.provider.DocumentsContract.buildDocumentUriUsingTree(u,treeId(u)),treeId(u),true)
                        require(dest.children().isEmpty()){"Select an empty folder"}
                        Cloud(ctx,tree.authority!!).use{c->
                            val repo=DeltaStore(RemoteEntry(c,tree.remotePath()),Journal(ctx.noBackupFilesDir),location).protectedBy(ctx,location,secure)
                            val engine=Engine(false)
                            engine.scan(repo.source(selection,restoreVersion),dest)
                            engine.report()
                        }
                    }
                }
            }catch(e:Exception){status=e.message?:"Recovery failed"}finally{working=false}
        }
    }
    OutlinedTextField(selection,{selection=it},enabled=!working,label={Text("Current snapshot path, e.g. docs/report.pdf")})
    TextButton({restoreVersion="";picker.launch(null)},enabled=editable&&!working&&selection.isNotBlank()){Text("Restore selected path into empty folder")}
    TextButton({run()},enabled=editable&&!working){Text("Cloud versions")}
    if(versions==null && status.isNotEmpty())Text(status)
    versions?.let{list->
        AlertDialog(onDismissRequest={if(!working)versions=null},title={Text("Cloud versions")},
            text={Column{
                Text("Newest first · "+Uri.parse(location).remotePath().ifEmpty{"Account root"})
                if(list.isEmpty())Text("No snapshots in this folder.")
                Text(status)
                if(list.size>1){
                    var index by remember(list){mutableIntStateOf(0)}
                    Slider(index.toFloat(),{index=it.toInt()},enabled=!working,valueRange=0f..list.lastIndex.toFloat())
                    TextButton({run(list[index])},enabled=!working){Text("Browse revision "+list[index].substring(4,16).toLong()+" (newest first)")}
                }
                LazyColumn{
                    items(list){revision->
                        TextButton({run(revision)},enabled=!working){
                            Text("Version "+revision.substring(4,16).toLong()+" · "+revision.takeLast(10)+
                                if(revision==list.first())" · current · browse" else " · preview")
                        }
                    }
                }
            }},confirmButton={TextButton({versions=null},enabled=!working){Text("Close")}})
    }
    selected?.let{target->
        AlertDialog(onDismissRequest={selected=null},title={Text("Restore version "+target.substring(4,16).toLong()+"?")},
            text={Column{
                OutlinedTextField(query,{query=it},label={Text("Search paths")})
                Text("Tap a file or folder to recover into an empty folder")
                LazyColumn(androidx.compose.ui.Modifier.weight(1f,false)){
                    items(files.filter{it.contains(query,true)}){path->
                        TextButton({selection=path;restoreVersion=target;selected=null;versions=null;picker.launch(null)}){Text(path)}
                    }
                }
                Text(sample+"\nThis makes the selected snapshot current for every reader. Newer versions stay available. Pause other writers first.")}},
            confirmButton={TextButton({selected=null;run(target,true)},enabled=editable&&!working&&target!=versions?.firstOrNull()){Text("Restore in cloud")}},
            dismissButton={TextButton({selected=null}){Text("Cancel")}})
    }
}
