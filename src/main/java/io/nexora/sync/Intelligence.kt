package io.nexora.sync

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenMultipleDocuments
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.*
import org.json.JSONObject
import java.util.concurrent.TimeUnit

internal fun analyzePhoto(ctx: Context,uri: Uri, fingerprint:((Long)->Unit)?=null): String {
    val bitmap=ctx.smallBitmap(uri)
    val ocr=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    val labels=ImageLabeling.getClient(ImageLabelerOptions.DEFAULT_OPTIONS)
    return try {
        if(fingerprint!=null){
            val thumb=android.graphics.Bitmap.createScaledBitmap(bitmap,9,8,true)
            val values=IntArray(72){i->
                val color=thumb.getPixel(i%9,i/9)
                299*android.graphics.Color.red(color)+587*android.graphics.Color.green(color)+114*android.graphics.Color.blue(color)
            }
            fingerprint(photoHash(values))
        }
        val photo=InputImage.fromBitmap(bitmap,0)
        val terms=Tasks.await(labels.process(photo),60,TimeUnit.SECONDS).take(12).joinToString(" · "){it.text}
        val words=Tasks.await(ocr.process(photo),60,TimeUnit.SECONDS).text
        "$terms\n$words".trim().take(6000)
    }finally{ocr.close();labels.close()}
}

internal fun photoHash(values:IntArray):Long{
    require(values.size==72)
    var bits=0L
    repeat(64){i->
        val x=i+i/8
        if(values[x]>values[x+1])bits=bits or (1L shl i)
    }
    return bits
}
internal fun similar(a:Long?,b:Long?)=a!=null && b!=null && java.lang.Long.bitCount(a xor b)<=6
private val sensitivePattern=Regex("""(?i)\b(?:passport|password|bank account|aadhaar|social security|one.time passcode|routing number|iban|swift code|private key|recovery phrase|secret key|tax identification|medical record|patient id|credit card|debit card|security code|pan card|driving licen[cs]e)\b|[\w.+-]+@[\w.-]+\.\w+|(?:\d[ -]?){12,19}""")
internal fun sensitiveText(text:String)=sensitivePattern.containsMatchIn(text)
internal fun extractSummary(text:String):String{
    val lines=text.lines().map{it.trim()}.filter{it.isNotEmpty()}
    return lines.sortedByDescending{line->if(Regex("(?i)total|invoice|date|due|amount|receipt").containsMatchIn(line))1 else 0}
        .take(3).joinToString(" • ").take(200)
}
private data class Indexed(val id:String,val name:String,val uri:Uri,val text:String,val hash:Long?,val modified:Long){
    val sensitive=sensitiveText(text)
}
internal fun queryDay(query:String,today:java.time.LocalDate):Pair<String,java.time.LocalDate?>{
    val pattern=Regex("""\b(today|yesterday|last (monday|tuesday|wednesday|thursday|friday|saturday|sunday))\b""",RegexOption.IGNORE_CASE)
    val match=pattern.find(query)
    val date=when(match?.value?.lowercase()){
        null->null
        "today"->today
        "yesterday"->today.minusDays(1)
        else->today.with(java.time.temporal.TemporalAdjusters.previous(java.time.DayOfWeek.valueOf(match.groupValues[2].uppercase())))
    }
    val terms=query.replace(pattern,"").replace(Regex("""(?i)\b(find|show|me|the|a|an|of|from|on|photo|photos|image|images)\b""")," ").trim()
    return terms to date
}

@Composable
fun ImageSearch(){
    val ctx=LocalContext.current
    val vault=remember{Accounts(ctx,"photo.search")}
    val scope=rememberCoroutineScope()
    var entries by remember{mutableStateOf(emptyList<Indexed>())}
    var busy by remember{mutableStateOf(true)}
    var query by remember{mutableStateOf("")}
    var state by remember{mutableStateOf("")}
    var confirm by remember{mutableStateOf(false)}
    var limit by remember{mutableIntStateOf(15)}
    suspend fun reload(){
        entries=withContext(Dispatchers.IO){
            vault.labels().keys.mapNotNull{id->
                runCatching{
                    val json=vault.load(id)
                    Indexed(id,json.getString("name"),Uri.parse(json.getString("uri")),json.getString("text"),json.optString("hash").toLongOrNull(),json.optLong("modified"))
                }.getOrNull()
            }
        }
    }
    LaunchedEffect(Unit){reload();busy=false}
    val picker=rememberLauncherForActivityResult(OpenMultipleDocuments()){ uris->
        if(uris.isNotEmpty())scope.launch{
            busy=true
            var errors=0
            try{
                for((index,uri) in uris.take(40).withIndex()){
                    state="Indexing ${index+1} of ${minOf(40,uris.size)}"
                    try{
                        withContext(Dispatchers.IO){
                            val id=TeamClient.hex(TeamClient.digest().digest(uri.toString().toByteArray()))
                            val name=ctx.displayName(uri)
                            var hash=0L
                            val text=analyzePhoto(ctx,uri){hash=it}
                            val modified=runCatching{
                                ctx.contentResolver.query(uri,arrayOf(android.provider.DocumentsContract.Document.COLUMN_LAST_MODIFIED),null,null,null)?.use{
                                    if(it.moveToFirst())it.getLong(0) else 0L
                                }
                            }.getOrNull()?:0L
                            runCatching { ctx.contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                            vault.save(id,JSONObject().put("name",name).put("hash",hash.toString()).put("modified",modified).put("text",text).put("uri",uri.toString()),"photo")
                        }
                    }catch(e:CancellationException){throw e}
                    catch(_:Exception){errors++}
                }
                reload()
                state="Indexed ${minOf(40,uris.size)-errors} · $errors failed" + if(uris.size>40)" · select remaining images separately" else ""
            }finally{busy=false}
        }
    }
    Text("Offline AI search",style=MaterialTheme.typography.titleLarge)
    Text("Select up to 40 images per batch. Labels, Latin OCR and file references are encrypted on this device. Results rank names, recognized text and related terms. Re-index changed images.")
    OutlinedButton({picker.launch(arrayOf("image/*"))},enabled=!busy){Text("Index selected images")}
    if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
    if(state.isNotEmpty())Text(state)
    if(entries.isNotEmpty()){
        OutlinedTextField(query,{query=it;limit=15},label={Text("Try puppy, invoice or seaside")})
        var privateOnly by remember{mutableStateOf(false)}
        var reference by remember{mutableStateOf<Indexed?>(null)}
        Text("Try yesterday or last Tuesday using available modification dates. Re-index older entries to enable similarity. Sensitive text flags can miss private data.")
        TextButton({privateOnly=!privateOnly;limit=15}){Text(if(privateOnly)"Show all sensitivity levels" else "Review potentially sensitive text")}
        if(reference!=null)TextButton({reference=null}){Text("Clear visual similarity filter")}
        val matches=remember(entries,query,privateOnly,reference){
            val (terms,day)=queryDay(query,java.time.LocalDate.now())
            entries.filter{item->
                (!privateOnly||item.sensitive) &&
                (reference==null || (item.id!=reference?.id&&similar(item.hash,reference?.hash))) &&
                (day==null || (item.modified>0 && java.time.Instant.ofEpochMilli(item.modified).atZone(java.time.ZoneId.systemDefault()).toLocalDate()==day))
            }.map{it to TeamClient.rank(terms,it.name,it.text,"")}.filter{it.second>0}.sortedByDescending{it.second}
        }
        Text("${matches.size} matches · ${entries.size} indexed")
        matches.take(limit).forEach{(item,_)->
            TextButton({
                runCatching{
                    ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(item.uri,"image/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                }.onFailure{state="Cannot open original. Choose it again to refresh access."}
            }){Text(item.name)}
            var reveal by remember(item.id){mutableStateOf(false)}
            if(item.sensitive)TextButton({reveal=!reveal}){Text(if(reveal)"Hide sensitive text" else "Potentially sensitive • Show excerpt")}
            if(!item.sensitive||reveal){
                Text(extractSummary(item.text),style=MaterialTheme.typography.bodySmall)
                if(!item.sensitive){
                    val hint=item.text.lineSequence().firstOrNull().orEmpty().lowercase().replace(Regex("[^a-z0-9]+"),"-").trim('-').take(52)
                    if(hint.isNotBlank())Text("Suggested name • "+hint,style=MaterialTheme.typography.bodySmall)
                }
            }
            if(item.hash!=null)TextButton({reference=item;query="";limit=15}){Text("Find visually similar images")}
        }
        if(matches.size>limit)TextButton({limit+=15}){Text("Show more")}
        TextButton({confirm=true},enabled=!busy){Text("Clear search index")}
    }
    if(confirm)AlertDialog(onDismissRequest={confirm=false},title={Text("Clear local index?")},text={Text("Original photos will stay where they are.")},
        confirmButton={TextButton({
            confirm=false
            busy=true
            scope.launch {
                withContext(Dispatchers.IO){vault.labels().keys.forEach{vault.remove(it)}}
                entries=emptyList();busy=false;state="Index cleared."
            }
        }){Text("Clear")}},dismissButton={TextButton({confirm=false}){Text("Cancel")}})
}
