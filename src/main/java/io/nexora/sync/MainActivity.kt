package io.nexora.sync

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.*
import androidx.work.*
import java.util.UUID

private val ink = Color(0xff102249)
private val blue = Color(0xff154adf)

class MainActivity : ComponentActivity() {
    private val security by lazy {getSharedPreferences("security",MODE_PRIVATE)}
    private var locked by mutableStateOf(false)
    private var lockEnabled by mutableStateOf(false)
    private fun authenticate(enable:Boolean){
        if(android.os.Build.VERSION.SDK_INT<28)return
        android.hardware.biometrics.BiometricPrompt.Builder(this).setTitle("Unlock StarSync")
            .setNegativeButton("Cancel",mainExecutor){_,_->}.build()
            .authenticate(android.os.CancellationSignal(),mainExecutor,object:android.hardware.biometrics.BiometricPrompt.AuthenticationCallback(){
                override fun onAuthenticationSucceeded(result:android.hardware.biometrics.BiometricPrompt.AuthenticationResult){
                    lockEnabled=enable;security.edit().putBoolean("lock",enable).apply();locked=false
                }
                override fun onAuthenticationError(code:Int,msg:CharSequence){
                    android.widget.Toast.makeText(this@MainActivity,msg,android.widget.Toast.LENGTH_LONG).show()
                }
            })
    }
    private var backgroundAt=0L
    override fun onStop(){
        if(lockEnabled)backgroundAt=android.os.SystemClock.elapsedRealtime()
        super.onStop()
    }
    override fun onStart(){
        super.onStart()
        if(lockEnabled && backgroundAt>0 && android.os.SystemClock.elapsedRealtime()-backgroundAt>=security.getInt("timeout",60)*1000L)locked=true
        backgroundAt=0L
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        locked=security.getBoolean("lock",false);lockEnabled=locked
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = blue, onSurface = ink)) {
                if(locked) androidx.compose.foundation.layout.Box(Modifier.fillMaxSize(),contentAlignment=androidx.compose.ui.Alignment.Center){
                    Button({authenticate(true)}){Text("Unlock with biometrics")}
                }else if(intent.action==Intent.ACTION_SEND || intent.action==Intent.ACTION_SEND_MULTIPLE) SharedVault(intent){finish()}
                else Dashboard()
            }
        }
    }

    @Composable
    private fun Dashboard() {
        val registry = remember { getSharedPreferences("pairs", MODE_PRIVATE) }
        var pair by remember { mutableIntStateOf(registry.getInt("active",1)) }
        key(pair) { PairDashboard(pair, registry.getInt("count",1)) { id ->
            registry.edit().putInt("count",maxOf(id,registry.getInt("count",1))).putInt("active",id).apply()
            pair=id
        } }
    }

    @Composable
    private fun PairDashboard(pair:Int,count:Int,selectPair:(Int)->Unit) {
        val suffix=if(pair==1) "" else "-$pair"
        val prefs = remember { getSharedPreferences("pair$suffix", MODE_PRIVATE) }
        var label by remember { mutableStateOf(prefs.getString("label","Pair $pair")!!) }
        var useDelta by remember { mutableStateOf(prefs.getBoolean("delta",false)) }
        var cloudEdits by remember {mutableStateOf(prefs.getBoolean("cloudEdits",false))}
        var reconcile by remember { mutableStateOf(prefs.getBoolean("reconcile",false)) }
        var from by remember { mutableStateOf(prefs.getString("from", "")!!) }
        var to by remember { mutableStateOf(prefs.getString("to", "")!!) }
        var job by remember { mutableStateOf(prefs.getString("job", null)) }
        var error by remember { mutableStateOf("") }
        val manager = remember { WorkManager.getInstance(this) }
        val info = job?.let { id ->
            key(id) { remember(id) { manager.getWorkInfoByIdFlow(UUID.fromString(id)) }.collectAsState(null).value }
        }
        var inspect by remember { mutableStateOf<Uri?>(null) }
        var chooser by remember { mutableStateOf<Boolean?>(null) }
        var page by remember { mutableIntStateOf(0) }
        var charging by remember { mutableStateOf(prefs.getBoolean("charging", false)) }
        var rate by remember{mutableStateOf(prefs.getInt("rate",0))}
        var minimum by remember{mutableStateOf(prefs.getInt("minimum",0))}
        var battery by remember { mutableStateOf(prefs.getBoolean("battery", false)) }
        var guard by remember { mutableStateOf(prefs.getBoolean("guard", true)) }
        var exclude by remember { mutableStateOf(prefs.getString("exclude", "").orEmpty()) }
        var both by remember { mutableStateOf(prefs.getBoolean("both", false)) }
        var wifi by remember { mutableStateOf(prefs.getBoolean("wifi", false)) }
        var schedule by remember { mutableStateOf(prefs.getInt("hours", 0)) }
        var history by remember { mutableStateOf<List<String>?>(null) }
        val journal = remember { getSharedPreferences("history$suffix", MODE_PRIVATE) }
        var updated by remember { mutableLongStateOf(journal.getLong("time", 0L)) }
        DisposableEffect(journal) {
            val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { prefs, _ ->
                updated = prefs.getLong("time", 0L)
            }
            journal.registerOnSharedPreferenceChangeListener(listener)
            onDispose { journal.unregisterOnSharedPreferenceChangeListener(listener) }
        }
        val busy = info != null && !info.state.isFinished
        fun select(uri: Uri?, source: Boolean) {
            if (uri == null) return
            try {
                if (!uri.cloud()) {
                val id = treeId(uri)
                val other = if (source) to else from
                require(other.isEmpty() || Uri.parse(other).cloud() || !overlaps(id, treeId(Uri.parse(other)))) {
                    "Folders must be separate. Neither can contain the other."
                }
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                }
                if (source) from = uri.toString() else to = uri.toString()
                job = null
                cloudEdits=false
                prefs.edit().putBoolean("cloudEdits",false).putString("from", from).putString("to", to).remove("job").apply()
                error = ""
            } catch (e: Exception) { error = e.message ?: "Folder access denied" }
        }
        val pickSource = rememberLauncherForActivityResult(OpenDocumentTree()) { select(it, true) }
        val pickTarget = rememberLauncherForActivityResult(OpenDocumentTree()) { select(it, false) }
        val deltaAvailable=!both && (Uri.parse(from).cloud()!=Uri.parse(to).cloud())
        val delta=deltaAvailable && useDelta
        val location=if(Uri.parse(to).cloud())to else from
        var secure by remember { mutableStateOf(prefs.getBoolean("secure",false)) }
        var prune by remember(location){ mutableStateOf(prefs.getBoolean("prune-"+LiveSync.key(location),false)) }
        val secrets=remember{Accounts(this,"sealed-v1")}
        val alias=LiveSync.key(location)
        var saved by remember(location){mutableStateOf(alias in secrets.labels())}
        var password by remember(location){mutableStateOf("")}
        var keepCount by remember{mutableStateOf(prefs.getString("keepCount","10")!!)}
        var quota by remember{mutableStateOf(prefs.getString("quota","0")!!)}
        var second by remember{mutableStateOf(prefs.getString("second","")!!)}
        val pickSecond=rememberLauncherForActivityResult(OpenDocumentTree()){u->
            if(u!=null)try{
                treeId(u)
                contentResolver.takePersistableUriPermission(u,android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                second=u.toString();prefs.edit().putString("second",second).apply()
            }catch(e:Exception){error="Select a writable external folder"}
        }
        val cloudPair=Uri.parse(from).cloud()||Uri.parse(to).cloud()
        fun options(preview: Boolean) = workDataOf("rate" to rate,"minimum" to minimum,"secure" to (delta&&secure),"keep" to (if(prune)keepCount.toIntOrNull()?:-1 else 0),"cap" to ((quota.toLongOrNull()?:0)*1048576L),"second" to second,"delta" to delta,"suffix" to suffix,"cloudEdits" to (cloudPair && cloudEdits),"reconcile" to (both && (if(cloudPair)cloudEdits else reconcile)),"from" to from, "to" to to, "preview" to preview, "both" to both, "exclude" to exclude, "guard" to guard)
        fun limits() = androidx.work.Constraints.Builder().setRequiredNetworkType(when {
            !Uri.parse(from).cloud() && !Uri.parse(to).cloud() -> NetworkType.NOT_REQUIRED
            wifi -> NetworkType.UNMETERED
            else -> NetworkType.CONNECTED
        }).setRequiresStorageNotLow(true).setRequiresCharging(charging).setRequiresBatteryNotLow(battery).build()
        var trigger by remember{mutableStateOf(prefs.getString("trigger",null))}
        fun revokeTrigger(){
            prefs.edit().remove("trigger").remove("triggerOptions").apply()
            trigger=null
            manager.cancelUniqueWork("trigger$suffix")
        }
        fun repeatEvery(hours: Int) {
            revokeTrigger()
            if (hours == 0) manager.cancelUniqueWork("scheduled$suffix")
            else {
                val unit = java.util.concurrent.TimeUnit.HOURS
                val req = PeriodicWorkRequestBuilder<Backup>(hours.toLong(), unit)
                    .setInitialDelay(hours.toLong(), unit).setInputData(Data.Builder().putAll(options(false)).putBoolean("scheduled",true).build()).setConstraints(limits()).build()
                manager.enqueueUniquePeriodicWork("scheduled$suffix", ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE, req)
            }
            schedule = hours
            prefs.edit().putInt("hours", hours).putLong("since", System.currentTimeMillis()).apply()
        }
        fun runBackup(preview: Boolean,mirror:Boolean=false,approval:String="") {
            val request = OneTimeWorkRequestBuilder<Backup>().setInputData(
                Data.Builder().putAll(options(preview)).putBoolean("mirror",mirror).putString("approval",approval).build()
            ).setConstraints(limits()).addTag(if (preview) "Preview" else "Backup").build()
            job = request.id.toString()
            prefs.edit().putString("job", job).apply()
            manager.enqueueUniqueWork("backup$suffix", ExistingWorkPolicy.KEEP, request)
        }
        inspect?.let { uri -> LocalBrowser(uri) { inspect = null } }
        chooser?.let { source ->
            CloudPicker({ chooser = null }) { select(it, source); chooser = null }
        }
        val exportRuns=rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("text/plain")){dest->
            if(dest!=null)runCatching{
                contentResolver.openOutputStream(dest)!!.bufferedWriter().use{writer->
                    writer.write(history.orEmpty().joinToString("\n\n"))
                }
            }.onFailure{error="Cannot export recent runs"}
        }
        history?.let { logs ->
            AlertDialog(onDismissRequest = { history = null }, title = { Text("Recent runs") },
                text = { Text(logs.joinToString("\n\n").ifEmpty { "No runs recorded yet." }, Modifier.verticalScroll(rememberScrollState())) },
                dismissButton = { TextButton({exportRuns.launch("StarSync-pair-$pair.txt")},enabled=logs.isNotEmpty()){Text("Export text")} },
                confirmButton = { TextButton({ history = null }) { Text("Done") } })
        }
        val editable = !busy && schedule == 0
        val needsEncryption=secure && useDelta && !deltaAvailable && (Uri.parse(from).cloud()||Uri.parse(to).cloud())
        val ready = !needsEncryption && (!delta || !secure || saved) && !busy && from.isNotEmpty() && to.isNotEmpty()
        key(page) {
        Column(Modifier.fillMaxSize().background(Color(0xfff4f7fd)).safeDrawingPadding()
            .verticalScroll(rememberScrollState()).padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Image(androidx.compose.ui.res.painterResource(R.drawable.starsync), null, Modifier.size(40.dp))
                Text("StarSync", color = ink, style = MaterialTheme.typography.titleLarge, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("Backup", "Vault", "Cloud", "Team", "Tools").forEachIndexed { i, label ->
                    TextButton({ page = i }, contentPadding = PaddingValues(horizontal = 6.dp),
                        colors = ButtonDefaults.textButtonColors(containerColor = if (i == page) Color(0xffdce7ff) else Color.Transparent)) { Text(label) }
                }
            }
            when (page) {
                1 -> Recovery(from,pair)
                2 -> StoragePool()
                3 -> TeamScreen()
                4 -> Utilities()
                else -> {
            Row(Modifier.horizontalScroll(rememberScrollState())){
                for(i in 1..count){
                    TextButton({selectPair(i)},enabled=i!=pair){Text(if(i==pair)label else getSharedPreferences(if(i==1)"pair" else "pair-$i",MODE_PRIVATE).getString("label","Pair $i")!!)}
                }
                TextButton({selectPair(count+1)}){Text("+ Add pair")}
            }
            OutlinedTextField(label,{label=it.take(40);prefs.edit().putString("label",label).apply()},singleLine=true,label={Text("Pair name")})
            Text("Folder backup", style = MaterialTheme.typography.headlineLarge, color = ink)
            Surface(shape = RoundedCornerShape(22.dp), color = ink, contentColor = Color.White) {
                Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val edits = both && (if(cloudPair)cloudEdits else reconcile)
                    Text(if (edits) "TWO WAY   ↔   TRACK EDITS" else if (both) "TWO WAY   ↔   MISSING FILES" else "ONE WAY   →   BACKUP", color = Color(0xff99d7ff), style = MaterialTheme.typography.labelMedium)
                    Text(if(delta) "Cloud block sync" else if (edits) "Sync new files and one-sided edits" else "Copy missing files", style = MaterialTheme.typography.titleLarge)
                    Text("New copies are checked with SHA-256. Conflicting edits stay separate.")
                }
            }
            var wizard by remember{mutableStateOf(false)}
            TextButton({wizard=!wizard},enabled=editable){Text(if(wizard)"Close setup" else "Set up a 3-2-1 backup")}
            if(wizard && editable){
                Text("Use a dedicated pair. Changes are saved as you go. Keep the original, a second physical drive and an offsite cloud copy.")
                when{
                    from.isBlank() || Uri.parse(from).cloud()->Button({pickSource.launch(null)}){Text("1. Select local source")}
                    !Uri.parse(to).cloud()->Button({chooser=false}){Text("2. Choose offsite cloud folder")}
                    !delta || !secure || both || !guard -> Button({
                        both=false;useDelta=true;secure=true;guard=true
                        prefs.edit().putBoolean("both",false).putBoolean("delta",true).putBoolean("secure",true).putBoolean("guard",true).apply()
                    }){Text("3. Enable one-way encrypted blocks and guard")}
                    !saved->Text("4. Save the repository passphrase below and keep a separate recovery copy.")
                    second.isEmpty()->Button({pickSecond.launch(null)}){Text("5. Select separate physical storage")}
                    else->{
                        Text("Check the selected folders below. Verify that the secondary volume is physically independent. Preview, then use Back up and test recovery from each destination.")
                        Button({runBackup(true)},enabled=ready){Text("Preview both destinations")}
                    }
                }
            }
            Folder("01   Copy from", from, editable, { chooser = true }) { pickSource.launch(null) }
            Folder("02   Save to", to, editable, { chooser = false }) { pickTarget.launch(null) }
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Checkbox(both, { both = it; prefs.edit().putBoolean("both", it).apply() }, enabled = editable)
                Text("Copy missing files both ways")
            }
            if(needsEncryption)Text("Encrypted pairs need one cloud folder, one local folder and one-way copy. Adjust the folders or turn off two-way copy.",color=MaterialTheme.colorScheme.error)
            if(deltaAvailable){
                Setting("Cloud block sync",useDelta,editable){useDelta=it;prefs.edit().putBoolean("delta",it).apply()}
                if(delta){
                    Setting("Encrypt blocks and filenames",secure,editable){secure=it;prefs.edit().putBoolean("secure",it).apply()}
                    if(secure){
                        Text("Uses StarSync-Sealed-v1 separately. Keep a copy of your passphrase. It cannot be reset. Use only one writer.")
                        KitPanel(location,saved,editable){password=it}
                        if(!saved){
                            OutlinedTextField(password,{password=it},singleLine=true,label={Text("Repository passphrase · 12+ characters")},
                                visualTransformation=androidx.compose.ui.text.input.PasswordVisualTransformation())
                            OutlinedButton({
                                try{
                                    secrets.save(alias,org.json.JSONObject().put("pass",password),"Repository")
                                    saved=true;password="";error=""
                                }catch(e:Exception){error="Could not save key on this device"}
                            },enabled=password.length>=12 && !busy){Text("Save on this device for scheduled runs")}
                        }else TextButton({secrets.remove(alias);saved=false},enabled=editable){Text("Forget saved passphrase")}
                        if(Uri.parse(to).cloud()){
                            OutlinedTextField(quota,{if(it.length<=9&&it.all(Char::isDigit)){quota=it;prefs.edit().putString("quota",it).apply()}},enabled=editable,label={Text("Quota per repository in MiB (0 unlimited)")})
                            OutlinedButton({pickSecond.launch(null)},enabled=editable){Text("3-2-1 backup: add another volume")}
                            if(second.isNotEmpty())TextButton({second="";prefs.edit().remove("second").apply()},enabled=editable){Text("Remove secondary "+Uri.parse(second).path)}
                            if(second.isNotEmpty() && saved)SecondaryRecovery(second,location,editable)
                            if(prune)OutlinedTextField(keepCount,{if(it.length<=4&&it.all(Char::isDigit)){keepCount=it;prefs.edit().putString("keepCount",it).apply()}},enabled=editable,label={Text("Snapshots per destination (2–1000)")})
                            Setting("Automatically prune encrypted snapshots",prune,editable){
                                prune=it;prefs.edit().putBoolean("prune-"+alias,it).apply()
                            }
                            Text("When enabled, successful backups on both destinations remove older revisions and unused encrypted blocks from this repository. Removal may be permanent.")
                        }
                    }
                    if(!secure||saved)CloudVersions(location,editable,secure)
                }
                if(delta && !secure)Text(if(Uri.parse(to).cloud())
                    "Use a dedicated cloud folder for one source. Stores readable blocks and version manifests in StarSync-Delta-v1. Open through StarSync. No encryption."
                    else "Choose the parent of StarSync-Delta-v1. Updates unchanged local versions and keeps conflicting edits. Missing files are not deleted.")
            }
            if(both && cloudPair){
                Setting("Apply one-sided cloud edits • Preview",cloudEdits,editable){
                    cloudEdits=it;prefs.edit().putBoolean("cloudEdits",it).apply()
                }
                Text("Use test folders. Matching files establish a baseline. One-sided changes replace the older copy after setting it aside. Conflicts stay separate. Missing files are copied back. No deletion propagation.")
            }
            if(both && !cloudPair){
                Setting("Apply one-sided edits",reconcile,editable){reconcile=it;prefs.edit().putBoolean("reconcile",it).apply()}
                Text("Uses the last matching version. Keeps the old file as a hidden .previous copy. Concurrent changes stay separate.")
            }
            if (Uri.parse(from).cloud() || Uri.parse(to).cloud()) {
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Checkbox(wifi, { wifi = it; prefs.edit().putBoolean("wifi", it).apply() }, enabled = editable)
                    Text("Unmetered network only")
                }
                Text("Verification downloads file contents. Keep free space for two copies of the largest file. Google Docs and Drive shortcuts are skipped.", style = MaterialTheme.typography.bodySmall)
            }
            listOf(from, to).firstOrNull { it.isNotEmpty() && !Uri.parse(it).cloud() }?.let { local ->
                TextButton({ inspect = Uri.parse(local) }, enabled = !busy) { Text("Browse device folder & find duplicates") }
            }
            HorizontalDivider()
            Text("Automation & protection", style = MaterialTheme.typography.titleMedium)
            Setting("Pause on suspicious changes", guard, editable) { guard = it; prefs.edit().putBoolean("guard", it).apply() }
            if (guard) Text("Adds a preview scan. Pauses on 3 suspicious extensions or large batches of edits, removals or conflicts (10+ and at least 25%). This can miss attacks or flag normal changes.", style = MaterialTheme.typography.bodySmall)
            Setting("Require charging", charging, editable) { charging = it; prefs.edit().putBoolean("charging", it).apply() }
            Setting("Wait if battery is low", battery, editable) { battery = it; prefs.edit().putBoolean("battery", it).apply() }
            if(!delta){
                TextButton(enabled=editable,onClick={
                    val choices=listOf(0,128,512,1024,2048,5120,10240)
                    rate=choices[(choices.indexOf(rate)+1)%choices.size]
                    prefs.edit().putInt("rate",rate).apply()
                }){Text("Copy rate • "+if(rate==0)"Unlimited" else "$rate KiB/s")}
            }
            Text("Minimum battery during scheduled copies • $minimum%")
            Slider(minimum.toFloat(),{minimum=it.toInt()},enabled=editable,valueRange=0f..100f,steps=19,
                onValueChangeFinished={prefs.edit().putInt("minimum",minimum).apply()})
            Text("Reapply the schedule after changing rules. Manual jobs ignore this threshold.")
            OutlinedTextField(exclude, { exclude = it.take(300); prefs.edit().putString("exclude", exclude).apply() },
                enabled = editable, modifier = Modifier.fillMaxWidth(), label = { Text("Skip names · comma separated") },
                supportingText = { Text("Exact names at any depth, both directions. Vault snapshots include the full source.") })
            if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error)
            if (busy) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                info?.progress?.getString("path")?.let { Text(it, maxLines = 2) }
                OutlinedButton({ manager.cancelWorkById(info!!.id) }) { Text("Cancel") }
            } else Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton({ runBackup(true) }, Modifier.weight(1f), enabled = ready) { Text("Preview") }
                Button({ runBackup(false) }, Modifier.weight(1f), enabled = ready) { Text(if (both) "Sync" else "Back up") }
            }
            if(ready && editable && (!both||reconcile) && !cloudPair && !delta){
                val token=info?.outputData?.getString("approval").orEmpty()
                var confirm by remember(token){mutableStateOf(false)}
                TextButton({runBackup(true,true)}){Text(if(both)"Preview two-way with deletions" else "Preview local mirror")}
                if(token.isNotBlank() && token.startsWith("pair-")==both)TextButton({confirm=true}){Text("Review changes")}
                if(confirm)AlertDialog(onDismissRequest={confirm=false},title={Text(if(both)"Apply two-way changes?" else "Mirror into destination?")},
                    text={Text((if(both)"Check both drives. Missing files may indicate lost access. Listed counterparts move to Recycle bin. Left is Copy from. Pause writers.\n" else "Source versions replace different files. Destination-only files go to Recycle bin. Preview lists examples. Pause other writers.\n")+info?.outputData?.getString("report"))},
                    confirmButton={TextButton({confirm=false;runBackup(false,true,token)}){Text("Apply changes")}},
                    dismissButton={TextButton({confirm=false}){Text("Cancel")}})
            }
            if (info != null) {
                val type = if ("Preview" in info.tags) "Preview" else "Backup"
                Text("$type · ${info.state.name.lowercase()}", style = MaterialTheme.typography.titleMedium, color = blue)
                info.outputData.getString("report")?.let { Text(it) }
                if (busy && info.runAttemptCount > 1) Text("Retrying after a storage error")
            }
            if (updated > 0L) {
                val last = java.text.DateFormat.getDateTimeInstance().format(java.util.Date(updated))
                Text("Last backup for this pair · ${journal.getString("status", "")}\n$last",
                    style = MaterialTheme.typography.bodySmall)
            }
            if (schedule > 0) {
                val since = maxOf(updated, prefs.getLong("since", 0L))
                if (System.currentTimeMillis() - since > (schedule + 2L) * 3600000L)
                    Text("Backup overdue. Check network, storage and background permissions.", color = MaterialTheme.colorScheme.error)
                Text("Scheduled every $schedule hours. Stop the schedule to edit this pair.")
                Text("Tasker / MacroDroid • Allow extra runs of this pair with the guard enabled and retention cleanup disabled. Anyone with the token can trigger this schedule.")
                if(trigger==null){
                    TextButton({
                        val token=UUID.randomUUID().toString()
                        prefs.edit().putString("trigger",token).putString("triggerOptions",org.json.JSONObject(options(false).keyValueMap).toString()).apply()
                        trigger=token
                    }){Text("Enable automation trigger")}
                }else{
                    Text("Explicit broadcast • io.nexora.sync.RUN_PAIR • pair $pair")
                    TextButton({
                        val clip=android.content.ClipData.newPlainText("StarSync automation",trigger)
                        if(android.os.Build.VERSION.SDK_INT>=33)clip.description.extras=android.os.PersistableBundle().apply{putBoolean("android.content.extra.IS_SENSITIVE",true)}
                        getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(clip)
                    }){Text("Copy secret token")}
                    TextButton({revokeTrigger()}){Text("Revoke token")}
                }
                OutlinedButton({ repeatEvery(0) }) { Text("Stop schedule") }
            } else if (ready) {
                var customHours by remember{mutableStateOf("")}
                OutlinedTextField(customHours,{if(it.length<=3&&it.all(Char::isDigit))customHours=it},label={Text("Custom interval in hours (1 to 720)")})
                TextButton(enabled=(customHours.toIntOrNull()?:0) in 1..720,onClick={repeatEvery(customHours.toInt())}){Text("Schedule custom interval")}
                Text("Schedule this pair", style = MaterialTheme.typography.titleMedium)
                Row {
                    listOf(1 to "Hourly", 24 to "Daily", 168 to "Weekly").forEach { (hours, label) ->
                        TextButton({ repeatEvery(hours) }) { Text(label) }
                    }
                }
            }
            TextButton({
                val rows = org.json.JSONArray(getSharedPreferences("history$suffix", MODE_PRIVATE).getString("rows", "[]"))
                history = List(rows.length()) { rows.getString(rows.length() - 1 - it) }
            }) { Text("Recent runs") }
            TransferHistory()
            if(android.os.Build.VERSION.SDK_INT>=28){
                var privacy by remember{mutableStateOf(false)}
                TextButton({privacy=true}){Text("Privacy dashboard")}
                if(privacy){
                    val grants=contentResolver.persistedUriPermissions
                    val archives=java.io.File(filesDir,"snapshots").listFiles()?.count{it.extension=="star"}?:0
                    AlertDialog(onDismissRequest={privacy=false},title={Text("Local data and access")},
                        text={Column{
                            Text("Biometric lock "+if(lockEnabled)"on" else "off")
                            Text("Stored folder and file grants: "+grants.size)
                            Text("Writable grants: "+grants.count{it.isWritePermission})
                            Text("Local vault archives: "+archives)
                            Text("Recent runs retain up to 100 summaries per pair. Exported reports and ZIP files are readable. Revoke provider access separately.")
                        }},confirmButton={TextButton({privacy=false}){Text("Close")}})
                }
                TextButton({authenticate(!lockEnabled)}){Text(if(lockEnabled)"Disable biometric lock" else "Enable biometric launch lock")}
                if(lockEnabled){
                    var seconds by remember{mutableStateOf(security.getInt("timeout",60))}
                    Text("Lock after leaving StarSync")
                    Row{
                        listOf(0,30,60,300).forEach{n->
                            TextButton({seconds=n;security.edit().putInt("timeout",n).apply()},enabled=n!=seconds){Text(if(n==0)"Now" else "${n}s")}
                        }
                    }
                    TextButton({locked=true}){Text("Lock now")}
                }
            }
            Text("Preview reads both folders without changing files. Scheduling uses Android background jobs and may be delayed.",
                style = MaterialTheme.typography.bodySmall)
            }
          }
        }
        }
    }
}

@Composable
private fun Folder(label: String, value: String, enabled: Boolean, cloudPicker: () -> Unit, pick: () -> Unit) {
    val uri = Uri.parse(value)
    val title = when {
        value.isEmpty() -> "Choose a folder"
        uri.cloud() -> (Accounts(androidx.compose.ui.platform.LocalContext.current).labels()[uri.authority] ?: "Disconnected") + uri.path
        else -> treeId(uri)
    }
    Surface(shape = RoundedCornerShape(18.dp), color = Color.White) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp)) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = blue)
            Text(title, style = MaterialTheme.typography.titleMedium)
            Row {
                TextButton(pick, enabled = enabled) { Text("Device") }
                TextButton(cloudPicker, enabled = enabled) { Text("Cloud accounts") }
            }
        }
    }
}




@Composable
private fun Setting(label: String, value: Boolean, enabled: Boolean, change: (Boolean) -> Unit) {
    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Checkbox(value, change, enabled = enabled)
        Text(label)
    }
}


