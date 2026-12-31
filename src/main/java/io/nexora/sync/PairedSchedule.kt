package io.nexora.sync

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.work.*
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*

private fun name(id:String)="paired-$id"
internal fun stopPairedSchedule(ctx:Context,id:String){
    ctx.getSharedPreferences("pairedSchedules",0).edit().remove(id).remove("last-$id").apply()
    WorkManager.getInstance(ctx).cancelUniqueWork(name(id))
}

class PairedWorker(ctx:Context,params:WorkerParameters):CoroutineWorker(ctx,params){
    override suspend fun doWork():Result=withContext(Dispatchers.IO){
        val id=inputData.getString("id")?:return@withContext Result.failure()
        val prefs=applicationContext.getSharedPreferences("pairedSchedules",0)
        val tree=Uri.parse(inputData.getString("tree")?:return@withContext Result.failure())
        val mac=inputData.getString("mac").orEmpty()
        fun report(text:String){
            prefs.edit().putString("last-$id",java.util.Date().toString()+" • "+text.take(500)).apply()
        }
        try{
            if(prefs.getString(id,null)!=tree.toString())return@withContext Result.failure()
            val peer=TeamClient(Accounts(applicationContext,"team.devices").load(id).getString("link"))
            val listing=try{peer.list()}catch(e:java.io.IOException){
                if(mac.isBlank())throw e
                ensureActive()
                Lan.wake(mac)
                report("Wake requested. Waiting for paired host.")
                delay(45000)
                peer.list()
            }
            check(listing.role.startsWith("Contributor")){"Contributor access required"}
            ensureActive()
            val result=runInterruptible{
                liveLock.lockInterruptibly()
                try{
                    check(prefs.getString(id,null)==tree.toString())
                    LiveSync(peer,PhoneFolder(applicationContext,tree),File(applicationContext.filesDir,"live-state"),tree.toString()).cycle()
                }finally{liveLock.unlock()}
            }
            report(result)
            Result.success()
        }catch(e:CancellationException){throw e}
        catch(e:Exception){report("Could not sync. Check host, pairing, role and folder access.");Result.failure()}
    }
}

@Composable
internal fun PairedSchedule(id:String,mac:String)=key(id){
    val ctx=LocalContext.current
    val prefs=remember{ctx.getSharedPreferences("pairedSchedules",0)}
    var active by remember{mutableStateOf(prefs.contains(id))}
    var show by remember{mutableStateOf(false)}
    var note by remember{mutableStateOf(prefs.getString("last-$id","").orEmpty())}
    var wake by remember{mutableStateOf("")}
    DisposableEffect(id){
        val listener=android.content.SharedPreferences.OnSharedPreferenceChangeListener{p,k->
            if(k=="last-$id")note=p.getString(k,"").orEmpty()
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose{prefs.unregisterOnSharedPreferenceChangeListener(listener)}
    }
    val picker=rememberLauncherForActivityResult(OpenDocumentTree()){uri->
        if(uri!=null)try{
            treeId(uri)
            ctx.contentResolver.takePersistableUriPermission(uri,android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            val request=PeriodicWorkRequestBuilder<PairedWorker>(1,TimeUnit.HOURS)
                .setInputData(workDataOf("id" to id,"tree" to uri.toString(),"mac" to wake))
                .setConstraints(Constraints.Builder().setRequiresStorageNotLow(true).setRequiredNetworkType(NetworkType.UNMETERED).build()).build()
            prefs.edit().putString(id,uri.toString()).apply()
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(name(id),ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE,request)
            active=true;note="Scheduled"
        }catch(e:Exception){stopPairedSchedule(ctx,id);note="Cannot schedule folder"}
    }
    if(active){
        Text("Hourly two-way folder • "+prefs.getString(id,""))
        TextButton({stopPairedSchedule(ctx,id);active=false;note=""}){Text("Stop paired schedule")}
    }else TextButton({show=true}){Text("Schedule hourly live folder sync")}
    if(note.isNotBlank())Text(note)
    if(show)AlertDialog(onDismissRequest={show=false},title={Text("Share a folder with this team?")},
        text={Text("Every team member can read the folder. Contributors can edit it. Missing files may return. Use a dedicated test folder. Jobs run on unmetered networks, including while locked. Enter a MAC above for optional wake on connection failure.")},
        confirmButton={TextButton({show=false;wake="";picker.launch(null)}){Text("Choose folder")}},
        dismissButton={TextButton({
            if(runCatching{Lan.magic(mac)}.isSuccess){show=false;wake=mac;picker.launch(null)}
            else{show=false;note="Enter a valid MAC address first"}
        }){Text("Choose with wake")}})
}
