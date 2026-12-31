package io.nexora.sync

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract as Docs
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.*
import java.io.*
import java.util.UUID

internal class PhoneFolder(ctx:Context, private val tree:Uri): LiveSync.Folder {
    private val journal=Journal(ctx.noBackupFilesDir)
    override fun beginCycle(){journal.begin(UUID.randomUUID().toString())}
    override fun sent(path:String,sha:String){journal.add("Sent",tree.toString(),path,null,sha,null)}
    private val root=Local(ctx.contentResolver,Docs.buildDocumentUriUsingTree(tree,treeId(tree)),treeId(tree),true)
    override fun scan():Map<String,String>{
        val files=mutableMapOf<String,String>()
        fun walk(dir:Entry,prefix:String){
            for(child in dir.children()){
                if(Thread.interrupted())throw InterruptedIOException()
                if(child.name.startsWith("."))continue
                val path=prefix+child.name
                require(LiveSync.valid(path)){"Unsupported name: $path"}
                if(child.folder)walk(child,"$path/")
                else files[path]=child.read().use{TeamClient.hashStream(it)}
            }
        }
        walk(root,"")
        return files
    }
    private fun parent(path:String,create:Boolean):Entry{
        require(LiveSync.valid(path))
        var dir:Entry=root
        for(name in path.split('/').dropLast(1)){
            val match=dir.children().singleOrNull{it.name.equals(name,true)}
            dir=match ?: if(create)dir.create(name,true) else error("Folder changed")
            check(dir.folder && dir.name==name)
        }
        return dir
    }
    override fun open(path:String)=parent(path,false).children().single{it.name==path.substringAfterLast('/')}.read()
    override fun install(path:String,verified:File,expectedOld:String?,newSha:String){
        val dir=parent(path,true)
        val name=path.substringAfterLast('/')
        val temp=dir.create(".starsync-${UUID.randomUUID()}.part",false)
        verified.inputStream().use{src->temp.write().use{src.copyTo(it)}}
        check(temp.read().use{TeamClient.hashStream(it)}==newSha){"Staging failed"}
        val old=dir.children().singleOrNull{it.name.equals(name,true)}
        check(old?.name==name || old==null)
        check(old?.read()?.use{TeamClient.hashStream(it)}==expectedOld){"Concurrent edit. Retry."}
        val backup=if(old==null) "" else ".starsync-${UUID.randomUUID()}.previous"
        if(old!=null)journal.add("Replacing",tree.toString(),path,expectedOld,newSha,backup)
        old?.publish(backup)
        try{
            if(old!=null)check(old.read().use{TeamClient.hashStream(it)}==expectedOld)
            check(dir.children().none{it.name.equals(name,true)})
            temp.publish(name)
            journal.add(if(old==null)"Received" else "Updated",tree.toString(),path,expectedOld,newSha,backup)
        }catch(e:Exception){
            if(old!=null && dir.children().none{it.name.equals(name,true)})old.publish(name)
            throw e
        }
    }
}

internal val liveLock=java.util.concurrent.locks.ReentrantLock()

@Composable
fun LivePanel(peer:TeamClient){
    val ctx=LocalContext.current
    var tree by remember(peer){mutableStateOf<Uri?>(null)}
    var ask by remember{mutableStateOf(false)}
    var message by remember{mutableStateOf("")}
    val picker=rememberLauncherForActivityResult(OpenDocumentTree()){tree=it}
    if(ask)AlertDialog(onDismissRequest={ask=false},title={Text("Share a live folder?")},
        text={Text("All team members can read it. Contributors can update files. Use a dedicated folder. Deletions can return. Keep Team open while syncing.")},
        confirmButton={TextButton({ask=false;picker.launch(null)}){Text("Choose folder")}},
        dismissButton={TextButton({ask=false}){Text("Cancel")}})
    val selected=tree
    if(selected==null)OutlinedButton({ask=true}){Text("Start two-way live sync")}
    else {
        LaunchedEffect(peer,selected){
            message="Connecting…"
            while(isActive){
                try{
                    message=runInterruptible(Dispatchers.IO){
                        liveLock.lockInterruptibly()
                        try{
                            LiveSync(peer,PhoneFolder(ctx,selected),File(ctx.filesDir,"live-state"),selected.toString()).cycle()
                        }finally{liveLock.unlock()}
                    }
                }catch(e:CancellationException){throw e}
                catch(e:Exception){message="Retrying · "+(e.message?:"Connection interrupted")}
                delay(3000)
            }
        }
        Text("Live · $message")
        OutlinedButton({tree=null}){Text("Stop live sync")}
    }
}
