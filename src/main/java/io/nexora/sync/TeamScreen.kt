package io.nexora.sync

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import kotlinx.coroutines.*
import org.json.JSONObject
import java.io.File
import java.util.UUID

internal fun Context.displayName(uri: Uri): String =
    contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
        if (it.moveToFirst()) it.getString(0) else null
    } ?: "Shared file"

internal fun Context.smallBitmap(uri: Uri): Bitmap {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Cannot open this image." }
    var factor = 1
    while (maxOf(bounds.outHeight,bounds.outWidth)/factor > 2048) factor *= 2
    return contentResolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = factor })
    } ?: error("Cannot decode image.")
}

private fun readInvite(bitmap: Bitmap): String {
    val w=bitmap.width
    val h=bitmap.height
    val pixels=IntArray(w*h)
    bitmap.getPixels(pixels,0,w,0,0,w,h)
    val source=RGBLuminanceSource(w,h,pixels)
    return QRCodeReader().decode(BinaryBitmap(HybridBinarizer(source))).text
}

@Composable
fun TeamScreen() {
    PrivateView()
    val ctx=LocalContext.current
    val vault=remember { Accounts(ctx, "team.devices") }
    val scope=rememberCoroutineScope()
    var devices by remember { mutableStateOf(vault.labels()) }
    var client by remember { mutableStateOf<TeamClient?>(null) }
    var listing by remember { mutableStateOf<TeamClient.Listing?>(null) }
    var code by remember { mutableStateOf("") }
    var device by remember { mutableStateOf(android.os.Build.MODEL.take(48)) }
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var selection by remember { mutableStateOf<TeamClient.Item?>(null) }
    var comment by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf<Uri?>(null) }
    var name by remember { mutableStateOf("") }
    var tags by remember { mutableStateOf("") }
    var limit by remember { mutableIntStateOf(25) }
    val cameraFile = remember { File(File(ctx.cacheDir,"inviteCamera").apply { mkdirs() }, "invite.jpg") }
    val cameraUri=remember { FileProvider.getUriForFile(ctx,ctx.packageName+".exports",cameraFile) }
    fun task(block: suspend () -> String) {
        busy=true
        status=""
        scope.launch {
            try { status=block() }
            catch(e: CancellationException){ throw e }
            catch(e: Exception){status=e.message ?: "Could not complete the request. Check the host, pairing and Wi-Fi."}
            finally {busy=false}
        }
    }
    suspend fun refresh(c: TeamClient) {
        val rows=withContext(Dispatchers.IO){ c.list() }
        listing=rows
        client=c
        selection=rows.files.firstOrNull { it.id==selection?.id }
    }
    val camera=rememberLauncherForActivityResult(TakePicture()) { ok ->
        if(ok) task {
            code=withContext(Dispatchers.IO){
                try{readInvite(ctx.smallBitmap(cameraUri))}
                catch(_:Exception){error("Cannot read the QR. Fill the frame or paste the invitation.")}
                finally{cameraFile.delete()}
            }
            "Invite scanned. Check the device name and tap Pair."
        } else cameraFile.delete()
    }
    val upload=rememberLauncherForActivityResult(OpenDocument()){ uri ->
        if(uri!=null)task{
            name=withContext(Dispatchers.IO){ctx.displayName(uri)}
            pending=uri
            tags=""
            "Review before sharing."
        }
    }
    val save=rememberLauncherForActivityResult(CreateDocument("application/octet-stream")){ uri ->
        val item=selection
        val c=client
        if(uri!=null && c!=null && item!=null)task{
            withContext(Dispatchers.IO){
                val temp=File(ctx.filesDir,LiveSync.key(c.pin+"|"+item.id)+".part")
                try {
                    c.receive(item,temp){_,_->}
                    val out=ctx.contentResolver.openOutputStream(uri) ?: error("Cannot save here.")
                    out.use { stream->temp.inputStream().use { it.copyTo(stream) } }
                    val check=ctx.contentResolver.openInputStream(uri) ?: error("Cannot verify saved copy.")
                    val sha=check.use { input->
                        TeamClient.copy(input,object:java.io.OutputStream(){
                            override fun write(b:Int) {}
                            override fun write(b:ByteArray,off:Int,len:Int) {}
                        },item.size)
                    }
                    check(sha==item.sha){"Saved copy failed verification."}
                } finally{if(temp.length()==item.size && TeamClient.hashFile(temp)==item.sha)temp.delete()}
            }
            "Download verified."
        }
    }
    Text("Private cloud",style=MaterialTheme.typography.headlineMedium)
    if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    if(status.isNotBlank()) Text(status)
    val current=client
    val data=listing
    if(current==null || data==null) {
        var wakeMac by remember { mutableStateOf("") }
        LaunchedEffect(Unit){if(!busy)status=withContext(Dispatchers.IO){runCatching{Lan.discover()}.getOrDefault("Discovery unavailable")}}
        TextButton(enabled=!busy,onClick={task{withContext(Dispatchers.IO){Lan.discover()}}}){Text("Find LAN hosts")}
        OutlinedTextField(wakeMac,{wakeMac=it},label={Text("Windows PC MAC address")})
        TextButton(enabled=!busy,onClick={task{withContext(Dispatchers.IO){Lan.wake(wakeMac)}}}){Text("Wake PC")}
        Text("Start the Windows host on your LAN or private VPN. Open Invite device, then scan or paste the one-time invitation here.")
        devices.forEach { (id,label) ->
            HorizontalDivider()
            Text(label)
            PairedSchedule(id,wakeMac)
            Row {
                TextButton(enabled=!busy,onClick={task{
                    refresh(withContext(Dispatchers.IO){ TeamClient(vault.load(id).getString("link")) })
                    "Connected."
                }}){Text("Connect")}
                TextButton(enabled=!busy,onClick={stopPairedSchedule(ctx,id);vault.remove(id);devices=vault.labels();status="Forgot local pairing. Revoke it on the host too."}){Text("Forget")}
            }
        }
        OutlinedTextField(device,{device=it.take(50)},enabled=!busy,label={Text("Device name shown to the team")})
        OutlinedTextField(code,{code=it.trim()},enabled=!busy,visualTransformation=PasswordVisualTransformation(),singleLine=true,label={Text("Private invitation")})
        Row {
            OutlinedButton(enabled=!busy,onClick={
                runCatching {camera.launch(cameraUri)}.onFailure{status="Camera unavailable. Paste an invite instead."}
            }){ Text("Scan QR") }
            Spacer(Modifier.width(10.dp))
            Button(enabled=!busy && code.isNotBlank() && device.isNotBlank(),onClick={task{
                val peer=withContext(Dispatchers.IO){
                    val link=TeamClient(code).pair(device)
                    val c=TeamClient(link)
                    vault.save(UUID.randomUUID().toString(),JSONObject().put("link",link),"$device · ${c.ip}")
                    c
                }
                code=""
                devices=vault.labels()
                refresh(peer)
                "Device paired."
            }}){Text("Pair")}
        }
    } else {
        Text("${current.ip} · ${data.role}",style=MaterialTheme.typography.titleMedium)
        Row {
            TextButton(enabled=!busy,onClick={task{refresh(current);"Updated."}}){ Text("Refresh") }
            TextButton(enabled=!busy,onClick={client=null;listing=null;selection=null;pending=null;status="";comment="";query=""}){ Text("Disconnect") }
        }
        val write=data.role.startsWith("Contributor")
        if(write) {
            LivePanel(current)
            OutlinedButton(enabled=!busy,onClick={upload.launch(arrayOf("*/*"))}){ Text("Choose a file to share") }
            pending?.let { uri ->
                Text("$name · Everyone on this host can read the file and search text. Stored as a new copy.")
                OutlinedTextField(tags,{tags=it.take(2000)},enabled=!busy,label={ Text("Optional shared search text") })
                TextButton(enabled=!busy,onClick={task{
                    tags=withContext(Dispatchers.IO){ analyzePhoto(ctx,uri).take(2000) }
                    "Review image labels and OCR. Remove anything sensitive before uploading."
                }}){Text("Suggest image tags & text offline")}
                Row {
                    Button(enabled=!busy,onClick={task{
                        withContext(Dispatchers.IO){
                            val temp=File.createTempFile("team-",".upload",ctx.cacheDir)
                            try{
                                val input=ctx.contentResolver.openInputStream(uri) ?: error("Cannot read this file.")
                                input.use { src->temp.outputStream().use { dest->
                                    val buf=ByteArray(65536)
                                    var total=0L
                                    while(true){
                                        val n=src.read(buf)
                                        if(n<0)break
                                        total+=n
                                        require(total<=TeamClient.MAX){"File exceeds 16 GiB limit."}
                                        dest.write(buf,0,n)
                                    }
                                } }
                                current.upload(temp,name,tags)
                            }finally{temp.delete()}
                        }
                        pending=null;tags=""
                        refresh(current)
                        "Host verified the upload."
                    }}){Text("Upload to team")}
                    TextButton(enabled=!busy,onClick={pending=null;tags=""}){Text("Cancel")}
                }
            }
        }
        OutlinedTextField(query,{query=it;limit=25},label={Text("Search names, labels, OCR & comments")})
        val sorted=remember(data,query){
            data.files.map { it to TeamClient.rank(query,it.name,it.keywords,it.notes) }.filter { it.second>0 }
                .sortedWith(compareByDescending<Pair<TeamClient.Item,Int>> { it.second }.thenByDescending { it.first.time })
        }
        Text("${sorted.size} matches")
        sorted.take(limit).forEach { (item,_) ->
            HorizontalDivider()
            TextButton(enabled=!busy,onClick={selection=if(selection?.id==item.id)null else item;comment=""}){ Text(item.name) }
            Text("${item.owner} · ${Formatter.formatFileSize(ctx,item.size)} · ${java.util.Date(item.time)}",style=MaterialTheme.typography.bodySmall)
            if(selection?.id==item.id){
                if(item.keywords.isNotBlank())Text(item.keywords)
                OutlinedButton(enabled=!busy,onClick={save.launch(item.name)}){Text("Download & verify")}
                Text(item.notes.ifBlank{"No comments yet."})
                if(write){
                    OutlinedTextField(comment,{comment=it.take(500)},enabled=!busy,label={Text("Add team comment")})
                    TextButton(enabled=!busy && comment.isNotBlank(),onClick={task{
                        withContext(Dispatchers.IO){current.comment(item.id,comment)}
                        comment=""
                        refresh(current)
                        "Comment posted."
                    }}){Text("Post comment")}
                }
            }
        }
        if(sorted.size>limit) TextButton({limit+=25}){Text("Show more")}
    }
}


