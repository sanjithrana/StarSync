package io.nexora.sync

import android.content.*
import android.net.Uri
import androidx.work.*
import java.security.MessageDigest
import org.json.JSONObject

/** A caller can only request an already configured pair. Never accept worker options via IPC. */
class PairTrigger:BroadcastReceiver(){
    override fun onReceive(context:Context,intent:Intent){
        if(intent.action!="io.nexora.sync.RUN_PAIR")return
        runCatching {
            val pair=intent.getIntExtra("pair",0)
            if(pair<1)return
            val token=intent.getStringExtra("token")?:return
            if(token.length!=36)return
            val suffix=if(pair==1)"" else "-$pair"
            val prefs=context.getSharedPreferences("pair$suffix",0)
            val saved=prefs.getString("trigger",null)?:return
            if(prefs.getInt("hours",0)<=0 || !MessageDigest.isEqual(saved.toByteArray(),token.toByteArray()))return
            val json=JSONObject(prefs.getString("triggerOptions",null)?:return)
            val builder=Data.Builder()
            for(key in json.keys()){
                when(val item=json.get(key)){
                    is String->builder.putString(key,item)
                    is Boolean->builder.putBoolean(key,item)
                    is Number->if(key=="cap")builder.putLong(key,item.toLong()) else builder.putInt(key,item.toInt())
                }
            }
            val options=builder.putBoolean("guard",true).putBoolean("scheduled",true)
                .putString("triggerId",LiveSync.key(token)).putInt("keep",0).build()
            val cloud=listOf("from","to").any{Uri.parse(options.getString(it)!!).cloud()}
            val limits=Constraints.Builder().setRequiresStorageNotLow(true)
                .setRequiresBatteryNotLow(prefs.getBoolean("battery",false))
                .setRequiresCharging(prefs.getBoolean("charging",false))
                .setRequiredNetworkType(when{
                    !cloud->NetworkType.NOT_REQUIRED
                    prefs.getBoolean("wifi",false)->NetworkType.UNMETERED
                    else->NetworkType.CONNECTED
                }).build()
            val job=OneTimeWorkRequestBuilder<Backup>().setInputData(options).setConstraints(limits).build()
            WorkManager.getInstance(context).enqueueUniqueWork("trigger$suffix",ExistingWorkPolicy.KEEP,job)
        }
    }
}
