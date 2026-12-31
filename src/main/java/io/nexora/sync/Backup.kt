package io.nexora.sync

import android.content.*
import android.net.Uri
import android.provider.DocumentsContract as Docs
import android.provider.DocumentsContract.Document as Doc
import androidx.work.*
import java.io.*

fun treeId(uri: Uri): String {
    require(uri.authority == "com.android.externalstorage.documents") { "Select internal storage or an SD card." }
    return Docs.getTreeDocumentId(uri)
}

internal class Local(private val resolver: ContentResolver, var uri: Uri,
                    override val name: String, override val folder: Boolean, val size: Long = -1,val modified:Long=0): Entry {
    override val storedBytes get()=size
    override fun expire(expected:String){
        val path=Docs.getDocumentId(uri)
        check(path.substringBeforeLast('/').substringAfterLast('/').substringAfterLast(':')==DeltaStore.SEALED)
        check(name.matches(Regex("(block-|rev-[0-9]{12}-)[a-f0-9]{64}")))
        check(read().use{TeamClient.hashStream(it)}==expected)
        check(Docs.deleteDocument(resolver,uri))
    }
    override fun children() = buildList {
        val list = Docs.buildChildDocumentsUriUsingTree(uri, Docs.getDocumentId(uri))
        val columns = arrayOf(Doc.COLUMN_DOCUMENT_ID, Doc.COLUMN_DISPLAY_NAME, Doc.COLUMN_MIME_TYPE, Doc.COLUMN_SIZE,Doc.COLUMN_LAST_MODIFIED)
        val cursor = resolver.query(list, columns, null, null, null) ?: throw IOException("Cannot list $name")
        cursor.use {
            check(!it.extras.getBoolean(Docs.EXTRA_LOADING) && !it.extras.containsKey(Docs.EXTRA_ERROR))
            while (it.moveToNext()) {
                add(Local(resolver, Docs.buildDocumentUriUsingTree(uri, it.getString(0)),
                    it.getString(1), it.getString(2) == Doc.MIME_TYPE_DIR, if (it.isNull(3)) -1 else it.getLong(3),it.getLong(4)))
            }
        }
    }
    override fun create(name: String, directory: Boolean): Entry {
        val created = Docs.createDocument(resolver, uri, if (directory) Doc.MIME_TYPE_DIR else "application/octet-stream", name)
            ?: throw IOException("Can't create $name. Check storage space and access.")
        check(Docs.getDocumentId(created).substringAfterLast('/').substringAfterLast(':') == name) {
            "Storage changed the filename. Check $name."
        }
        return Local(resolver, created, name, directory)
    }
    override fun read() = resolver.openInputStream(uri) ?: throw IOException("Can't read $name")
    override fun append() = runCatching { resolver.openOutputStream(uri,"wa") }.getOrNull()
    override fun write() = resolver.openOutputStream(uri) ?: throw IOException("Can't write $name")
    override fun publish(name: String) {
        uri = Docs.renameDocument(resolver, uri, name) ?: throw IOException("Can't rename temporary file")
        check(Docs.getDocumentId(uri).substringAfterLast('/') == name) { "Check renamed file $name" }
    }
}


class Backup(context: Context, params: WorkerParameters): Worker(context, params) {
    private val clients = java.util.concurrent.CopyOnWriteArrayList<Cloud>()
    override fun onStopped() { clients.forEach { it.stop() } }

    override fun doWork(): Result = synchronized(lock) {
        inputData.getString("triggerId")?.let{expected->
            val settings=applicationContext.getSharedPreferences("pair"+inputData.getString("suffix").orEmpty(),0)
            val saved=settings.getString("trigger",null)
            if(saved==null || settings.getInt("hours",0)<=0 || LiveSync.key(saved)!=expected)return@synchronized Result.failure()
        }
        if(inputData.getBoolean("scheduled",false)){
            val minimum=inputData.getInt("minimum",0)
            val level=applicationContext.getSystemService(android.os.BatteryManager::class.java)
                .getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY)
            if(minimum>0 && level<minimum)return@synchronized Result.retry()
        }
        var nextBatteryCheck=0L
        fun checkRun(){
            if(isStopped)throw InterruptedIOException()
            val now=android.os.SystemClock.elapsedRealtime()
            if(now<nextBatteryCheck)return
            nextBatteryCheck=now+30000
            val threshold=inputData.getInt("minimum",0)
            if(threshold>0 && inputData.getBoolean("scheduled",false)){
                val level=applicationContext.getSystemService(android.os.BatteryManager::class.java)
                    .getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY)
                if(level<threshold)throw InterruptedIOException("Battery below scheduled minimum")
            }
        }
        val preview = inputData.getBoolean("preview", false)
        val reverse = inputData.getBoolean("both", false)
        val suffix=inputData.getString("suffix").orEmpty()
        val localPair=listOf("from","to").none { Uri.parse(inputData.getString(it)!!).cloud() }
        val delta=inputData.getBoolean("delta",false)
        val secure=delta && inputData.getBoolean("secure",false)
        val keep=if(secure)inputData.getInt("keep",0) else 0
        val download=delta && Uri.parse(inputData.getString("from")!!).cloud()
        val state=android.util.AtomicFile(File(applicationContext.filesDir,LiveSync.key("$suffix|${inputData.getString("from")}|${inputData.getString("to")}")+(if(secure)".sealed-state" else if(delta)".delta-state" else ".pair-state")))
        val baseline=if(download || (reverse && (localPair || inputData.getBoolean("cloudEdits",false)) && inputData.getBoolean("reconcile",false))) java.util.Properties() else null
        var lastProgress = 0L
        val excluded = inputData.getString("exclude").orEmpty().split(',').map { it.trim().lowercase() }.filter { it.isNotBlank() }.toSet()
        val log=Journal(applicationContext.noBackupFilesDir)
        val runs=applicationContext.getSharedPreferences("transfer-runs",Context.MODE_PRIVATE)
        val runKey=id.toString()
        if(!preview){
            val run=if(runAttemptCount>0)runs.getString(runKey,null) else null
            val key=run?:java.util.UUID.randomUUID().toString()
            check(runs.edit().putString(runKey,key).commit())
            log.begin(key)
        }
        fun engine(dry: Boolean = preview, back:Boolean=false) = Engine(dry, excluded, log=log, destination=inputData.getString(if(back)"from" else "to").orEmpty(), baseline=baseline, checkpointDir=if(localPair && !dry)File(applicationContext.filesDir,state.baseFile.name+".parts").apply{mkdirs()} else null, progress = { name ->
            val now = android.os.SystemClock.elapsedRealtime()
            if (now - lastProgress > 800) {
                setProgressAsync(workDataOf("path" to name.take(350)))
                lastProgress = now
            }
        }) { checkRun() }
        var active = engine().rateLimit(inputData.getInt("rate",0))
        fun result(message: String, status: String = "Failed"): Data {
            if(!preview)runs.edit().remove(runKey).apply()
            val report = message.take(1800)
            val title = if (preview) "Preview" else if (reverse) "Two-way copy" else "Backup"
            val history = applicationContext.getSharedPreferences("history$suffix", Context.MODE_PRIVATE)
            val rows = org.json.JSONArray(history.getString("rows", "[]"))
            rows.put("$title · $status · ${java.text.DateFormat.getDateTimeInstance().format(java.util.Date())}\n$report")
            while (rows.length() > 100) rows.remove(0)
            val edit = history.edit().putString("rows", rows.toString())
            if (!preview) edit.putLong("time", System.currentTimeMillis()).putString("status", status)
            edit.commit()
            return workDataOf("report" to report)
        }
        try {
            if(baseline!=null && state.baseFile.exists())state.openRead().use{baseline.load(it)}
            val a = Uri.parse(inputData.getString("from")!!)
            val b = Uri.parse(inputData.getString("to")!!)
            if (!a.cloud() && !b.cloud()) require(!overlaps(treeId(a), treeId(b))) { "Choose separate folders" }
            if (a.cloud() && b.cloud()) {
                val accounts = Accounts(applicationContext)
                require(accounts.load(a.authority!!).getString("type") != accounts.load(b.authority!!).getString("type")) {
                    "Choose two different cloud providers."
                }
            }
            fun root(u: Uri): Entry {
                if (!u.cloud()) return Local(applicationContext.contentResolver,
                    Docs.buildDocumentUriUsingTree(u, treeId(u)), treeId(u), true)
                val client = Cloud(applicationContext, u.authority!!)
                clients.add(client)
                return RemoteEntry(client, u.remotePath())
            }
            require(listOf(a,b).none{it.cloud() && it.remotePath().split('/').any{part->part==DeltaStore.FOLDER || part==DeltaStore.SEALED}}){"Choose the parent of the StarSync repository"}
            val target by lazy {root(b)}
            if(inputData.getBoolean("mirror",false)){
                require(localPair && (!reverse||baseline!=null) && !delta)
                val token=inputData.getString("approval").orEmpty()
                require(preview==token.isEmpty())
                val reviewer=EngineMirror(root(a),target,a.toString(),b.toString(),excluded,log){checkRun()}
                val rate=inputData.getInt("rate",0)
                val plan=if(reverse)reviewer.paired(requireNotNull(baseline),token,rate) else reviewer.run(token,rate)
                if(reverse && !preview){
                    val stream=state.startWrite()
                    try{requireNotNull(baseline).store(stream,null);state.finishWrite(stream)}
                    catch(e:Exception){state.failWrite(stream);throw e}
                }
                return@synchronized Result.success(Data.Builder().putAll(result(plan.second,"Completed")).putString("approval",plan.first).build())
            }
            if(delta){
                require(!reverse && a.cloud()!=b.cloud()){"Use one local and one cloud folder for delta mode"}
                if(!download){
                    fun cloudStore()=DeltaStore(target,log,b.toString()){checkRun()}.protectedBy(applicationContext,b.toString(),secure,keep)
                    val guard=inputData.getBoolean("guard",false)
                    val local=root(a)
                    require(keep==0 || keep in 2..1000){"Choose 2 to 1000 snapshots"}
                    val cap=inputData.getLong("cap",0)
                    fun save(repo:DeltaStore):String{
                        repo.limit(cap)
                        if(!preview && (guard||cap>0))repo.upload(local,true,excluded,guard)
                        return repo.upload(local,preview,excluded,guard && !preview)
                    }
                    val secondary=inputData.getString("second").orEmpty()
                    var partial=false
                    val extra=if(secure && secondary.isNotEmpty())try{
                        val u=Uri.parse(secondary)
                        require(!treeId(u).substringBefore(':').equals(treeId(a).substringBefore(':'),true)){"Select another storage volume"}
                        if(!preview)applicationContext.getSharedPreferences("replicas",Context.MODE_PRIVATE).edit().putString(u.toString(),b.toString()).commit()
                        save(DeltaStore(root(u),log,u.toString()){checkRun()}.protectedBy(applicationContext,b.toString(),true,keep))
                    }catch(e:Exception){
                        if(isStopped||e is InterruptedIOException||e.message?.contains("Guard blocked")==true)throw e
                        partial=true;"failed: "+e.message
                    }else null
                    val primary=try{save(cloudStore())}catch(e:Exception){
                        if(extra==null||isStopped)throw e
                        partial=true;"failed: "+e.message
                    }
                    val report=(extra?.let{"Secondary $it. Cloud "}?:"")+primary
                    if(partial)return@synchronized Result.failure(result(report,"Check destinations"))
                    return@synchronized Result.success(result(report,"Completed"))
                }
            }
            val source = if(download)DeltaStore(root(a),log,a.toString()){
                checkRun()
            }.protectedBy(applicationContext,a.toString(),secure).source() else root(a)
            if (!preview && inputData.getBoolean("guard", false)) {
                fun screen(left: Entry, right: Entry) {
                    active = engine(true)
                    active.scan(left, right)
                    active.warning?.let { throw IllegalStateException("$it No writes started. Preview and inspect your files before disabling the guard.") }
                }
                screen(source, target)
                if (reverse) screen(target, source)
                active = engine().rateLimit(inputData.getInt("rate",0))
            }
            active.scan(source, target)
            var report = listOfNotNull(active.warning, active.report()).joinToString("\n")
            var conflicts = active.conflicts
            if (reverse) {
                active = engine(back=true).rateLimit(inputData.getInt("rate",0))
                active.scan(target, source)
                conflicts += active.conflicts
                report = "Forward · $report\nReverse · ${active.warning.orEmpty()} ${active.report()}"
            }
            if(!preview && baseline!=null){
                val stream=state.startWrite()
                try{baseline.store(stream,null);state.finishWrite(stream)}
                catch(e:Exception){state.failWrite(stream);throw e}
            }
            Result.success(result(report, if (conflicts > 0) "Review conflicts" else "Completed"))
        } catch (e: Exception) {
            if (e is IOException && runAttemptCount < 2 && !isStopped) Result.retry()
            else Result.failure(result("Stopped at ${active.current}\n${e.message ?: e.javaClass.simpleName}\nCheck folder access and space, then retry."))
        } finally {
            clients.forEach { it.close() }
        }
    }
    companion object { internal val lock = Any() }
}





