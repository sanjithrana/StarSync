package io.nexora.sync

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.work.*
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import org.json.JSONObject

internal fun expiredArchives(names:List<String>,id:String,days:Int,now:Long):List<String>{
    if(days !in setOf(7,30,90))return emptyList()
    val prefix="Scheduled-$id-"
    val cutoff=now-TimeUnit.DAYS.toMillis(days.toLong())
    return names.filter{it.startsWith(prefix)&&it.endsWith(".star")}
        .mapNotNull{n->n.removePrefix(prefix).removeSuffix(".star").toLongOrNull()?.let{n to it}}
        .filter{it.second in 1..now && it.first==prefix+it.second+".star"}
        .sortedByDescending{it.second}.drop(2).filter{it.second<cutoff}.map{it.first}
}

class VaultScheduleWorker(ctx:Context,params:WorkerParameters):CoroutineWorker(ctx,params){
    override suspend fun doWork():Result=withContext(Dispatchers.IO){
        val id=inputData.getString("id")?:return@withContext Result.failure()
        val ctx=applicationContext
        val accounts=Accounts(ctx,"vaultSchedules")
        val state=ctx.getSharedPreferences("vaultRuns",0)
        fun report(text:String){
            state.edit().putString(id,java.util.Date().toString()+" • "+text).apply()
        }
        try{
            val config=accounts.load(id)
            val key=config.getString("pass").toCharArray()
            val dir=File(ctx.filesDir,"snapshots").apply{mkdirs()}
            val temp=File.createTempFile("scheduled-",".part",dir)
            try{
                val count=ctx.capture(Uri.parse(config.getString("source")),temp,key)
                ensureActive()
                check(count>0){"Empty source. Previous archives kept."}
                check(accounts.labels().containsKey(id))
                val now=System.currentTimeMillis()
                val target=File(dir,"Scheduled-$id-$now.star")
                check(!target.exists()&&temp.renameTo(target))
                val expired=expiredArchives(dir.list().orEmpty().toList(),id,config.getInt("days"),now)
                var removed=0
                for(name in expired){
                    ensureActive()
                    val file=File(dir,name)
                    if(file.isFile && !java.nio.file.Files.isSymbolicLink(file.toPath()) && file.delete())removed++
                }
                report("Verified $count files. Cleared $removed of ${expired.size} expired archives.")
                Result.success()
            }finally{temp.delete();key.fill(' ')}
        }catch(e:CancellationException){throw e}
        catch(e:Exception){report("Failed. Check source access, available storage and schedule settings.");Result.failure()}
    }
}

@Composable
internal fun VaultSchedule(pair:Int,source:String,password:String,confirmation:String,enabled:Boolean,clear:()->Unit){
    val ctx=LocalContext.current
    val manager=remember{WorkManager.getInstance(ctx)}
    val name="vault-pair-$pair"
    val accounts=remember{Accounts(ctx,"vaultSchedules")}
    var id by remember{mutableStateOf(accounts.labels().entries.firstOrNull{it.value==name}?.key)}
    var days by remember{mutableIntStateOf(0)}
    var status by remember{mutableStateOf("")}
    val scope=rememberCoroutineScope()
    var working by remember{mutableStateOf(false)}
    Text("Scheduled encrypted archives • Pair $pair",style=MaterialTheme.typography.titleMedium)
    val current=id
    if(current==null){
        Text("Uses the current source until stopped. Stores the passphrase protected by Android Keystore for background use. Save a separate copy. Archives use private app storage.")
        Text("Delete archives from this schedule older than the chosen age after verification. Always keep at least two.")
        Row{
            listOf(0,7,30,90).forEach{n->
                TextButton({days=n},enabled=!working&&days!=n){Text(if(n==0)"Never" else "$n days")}
            }
        }
        Row{
            listOf(24,168).forEach{hours->
                TextButton(enabled=enabled&&!working&&source.isNotBlank()&&password.length>=12&&password==confirmation,onClick={
                    val token=UUID.randomUUID().toString()
                    val cfg=JSONObject().put("source",source).put("pass",password).put("days",days).put("hours",hours)
                    working=true;clear()
                    scope.launch{
                        try{
                            withContext(Dispatchers.IO){
                                val request=PeriodicWorkRequestBuilder<VaultScheduleWorker>(hours.toLong(),TimeUnit.HOURS)
                                    .setInputData(workDataOf("id" to token))
                                    .setConstraints(Constraints.Builder().setRequiresStorageNotLow(true)
                                        .setRequiredNetworkType(if(Uri.parse(source).cloud())NetworkType.CONNECTED else NetworkType.NOT_REQUIRED).build()).build()
                                accounts.save(token,cfg,name)
                                try{manager.enqueueUniquePeriodicWork(name,ExistingPeriodicWorkPolicy.KEEP,request).result.get()}
                                catch(e:Exception){accounts.remove(token);throw e}
                            }
                            id=token;status=""
                        }catch(e:Exception){status="Could not save schedule. Reopen this screen to check."}
                        finally{working=false}
                    }
                }){Text(if(hours==24)"Start daily" else "Start weekly")}
            }
        }
    }else{
        val state=ctx.getSharedPreferences("vaultRuns",0)
        var last by remember(current){mutableStateOf(state.getString(current,"Waiting for first run"))}
        DisposableEffect(current){
            val listener=android.content.SharedPreferences.OnSharedPreferenceChangeListener{prefs,k->if(k==current)last=prefs.getString(k,"")}
            state.registerOnSharedPreferenceChangeListener(listener)
            onDispose{state.unregisterOnSharedPreferenceChangeListener(listener)}
        }
        LaunchedEffect(current){
            status=withContext(Dispatchers.IO){
                runCatching{
                    val c=accounts.load(current)
                    "Every "+c.getInt("hours")+" hours • "+(if(c.getInt("days")==0)"Keep all" else "Keep "+c.getInt("days")+" days")+" • "+c.getString("source")
                }.getOrDefault("Schedule unavailable. Stop and configure again.")
            }
        }
        Text(last.orEmpty())
        TextButton(enabled=!working,onClick={
            working=true
            scope.launch{
                try{
                    withContext(Dispatchers.IO){
                        manager.cancelUniqueWork(name).result.get()
                        check(accounts.remove(current))
                        state.edit().remove(current).apply()
                    }
                    status="Stopped. Existing archives kept.";id=null
                }catch(e:Exception){status="Stop failed. Check schedule."}
                finally{working=false}
            }
        }){Text("Stop and forget scheduled passphrase")}
    }
    if(status.isNotBlank())Text(status)
}
