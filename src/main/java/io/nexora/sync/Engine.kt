package io.nexora.sync

import java.io.*
import java.security.MessageDigest

private fun deletionKey(path:String)="\u0000deleted/"+path

fun sharedName(index:Int,original:String?):String{
    val safe=original.orEmpty().take(100).map{if(it.isLetterOrDigit()||it in "._ -")it else '_'}.joinToString("").trimEnd(' ','.').ifEmpty{"file"}
    return (index+1).toString()+"-"+safe
}

fun overlaps(a: String, b: String): Boolean {
    fun path(s: String) = s.replace(":", "/").trimEnd('/') + "/"
    return path(a).startsWith(path(b), true) || path(b).startsWith(path(a), true)
}

interface Entry {
    val name: String
    val folder: Boolean
    fun children(): List<Entry>
    fun create(name: String, directory: Boolean): Entry
    fun read(): InputStream
    fun write(): OutputStream
    fun append():OutputStream? = null
    val storedBytes:Long get() = -1
    val cloudFolder:Boolean get()=false
    fun prepare(destination:String) {}
    fun finishWrite() {}
    fun expire(expected:String):Unit=error("Retention unavailable")
    fun shelve(name:String,expected:String){ publish(name) }
    fun restoreHeld(name:String,expected:String){publish(name)}
    fun publish(name: String)
}

class Engine(private val preview: Boolean, private val excluded: Set<String> = emptySet(), private val baseline: java.util.Properties? = null, private val checkpointDir: File? = null, private val log:Journal?=null, private val destination:String="", private val progress: (String) -> Unit = {}, private val checkRunning: () -> Unit = {}) {
    private var rate=0
    fun rateLimit(kib:Int):Engine{
        require(kib in 0..1048576)
        rate=kib
        return this
    }
    private fun pace(bytes:Int){
        if(rate==0)return
        val deadline=System.nanoTime()+bytes*1000000000L/(rate*1024L)
        while(true){
            checkRunning()
            val left=deadline-System.nanoTime()
            if(left<=0)return
            java.util.concurrent.TimeUnit.NANOSECONDS.sleep(minOf(left,100000000L))
        }
    }
    private var suspicious = 0
    private var replacements=0
    val warning: String?
        get() = when {
            suspicious >= 3 -> "Change guard · $suspicious files have suspicious extensions."
            replacements>=10 && replacements.toLong()*4>=same.toLong()+replacements -> "Protection paused bulk replacements. Review affected files."
            conflicts >= 10 && conflicts.toLong() * 4 >= same.toLong() + conflicts ->
                "Change guard · $conflicts conflicts affect at least a quarter of existing matches."
            else -> null
        }
    private var added = 0
    private var same = 0
    var conflicts = 0
        private set
    private val details = mutableListOf<String>()
    var current = ""
    fun report() = "$added ${if (preview) "new" else "copied"} · $same matched · $conflicts conflicts" +
        details.joinToString("") { "\n$it" }

    private fun hash(file: Entry, output: OutputStream? = null): ByteArray {
        if(file is DeltaNode){
            if(output!=null)return file.materialize(null,output,checkRunning)
            return ByteArray(32){i->file.expected.substring(i*2,i*2+2).toInt(16).toByte()}
        }
        val digest = MessageDigest.getInstance("SHA-256")
        file.read().use { input ->
            val buffer = ByteArray(65536)
            while (true) {
                checkRunning()
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
                if(output!=null){pace(count);output.write(buffer, 0, count)}
            }
        }
        return digest.digest()
    }

    // The checkpoint points to an app-created random staging name. The
    // persisted staging file length is the exact durable byte offset.
    private fun stage(source:Entry,target:Entry,dest:List<Entry>):Pair<Entry,ByteArray>{
        if(source is DeltaNode){
            val stage=target.create(".starsync-"+java.util.UUID.randomUUID()+".part",false)
            val old=dest.singleOrNull{it.name==source.name}
            return stage to stage.write().use{source.materialize(old,it,checkRunning)}
        }
        val marker=checkpointDir?.let{ File(it,LiveSync.key(current)) }
        val saved=marker?.takeIf{it.isFile}?.readText()
        val partial=dest.singleOrNull{!it.folder && it.name==saved && it.name.startsWith(".starsync-") && it.name.endsWith(".part")}
        if(partial!=null){
            source.read().use{input->
                val digest=MessageDigest.getInstance("SHA-256")
                val prefixHash=MessageDigest.getInstance("SHA-256")
                val buf=ByteArray(65536)
                val match=partial.read().use prefix@{ prior->
                    val actual=MessageDigest.getInstance("SHA-256")
                    var left=0L
                    while(true){
                        checkRunning()
                        val n=prior.read(buf)
                        if(n<0)break
                        actual.update(buf,0,n);left+=n
                    }
                    while(left>0){
                        checkRunning()
                        val n=input.read(buf,0,minOf(left,buf.size.toLong()).toInt())
                        if(n<0)return@prefix false
                        digest.update(buf,0,n);prefixHash.update(buf,0,n);left-=n
                    }
                    actual.digest().contentEquals(prefixHash.digest())
                }
                if(match)partial.append()?.use{output->
                    while(true){
                        checkRunning()
                        val n=input.read(buf)
                        if(n<0)break
                        pace(n);output.write(buf,0,n)
                        digest.update(buf,0,n)
                    }
                    return partial to digest.digest()
                }
            }
        }
        val temp=target.create(".starsync-${java.util.UUID.randomUUID()}.part",false)
        temp.prepare(source.name)
        marker?.writeText(temp.name)
        return temp to temp.write().use{hash(source,it)}
    }

    fun scan(source: Entry, target: Entry?, prefix: String = "") {
        checkRunning()
        val dest = target?.children().orEmpty()
        val sourceEntries = source.children()
        val existing = dest.associateBy { it.name.lowercase() }
        require(existing.size == dest.size && sourceEntries.distinctBy { it.name.lowercase() }.size == sourceEntries.size) {
            "Duplicate or case-ambiguous names in $prefix. Rename them and retry."
        }
        for (item in sourceEntries) {
            checkRunning()
            val name = item.name
            if (name.lowercase() in excluded || (source.cloudFolder && name in setOf(DeltaStore.FOLDER,DeltaStore.SEALED))) continue
            if (!item.folder && name.substringAfterLast('.', "").lowercase() in setOf("locked","crypt","encrypted","enciphered","lockbit")) suspicious++
            if (name.startsWith(".starsync-") && (name.endsWith(".part") || name.endsWith(".previous"))) continue
            current = prefix + name
            progress(current)
            require(name.isNotBlank() && name !in listOf(".", "..") && '/' !in name)
            val other = existing[name.lowercase()]
            when {
                other != null && (other.name != name || item.folder != other.folder) -> conflict()
                item.folder -> scan(item, other ?: if (preview) null else target!!.create(name, true), "$current/")
                other != null -> {
                    val src=TeamClient.hex(hash(item))
                    val dst=TeamClient.hex(hash(other))
                    val base=baseline?.getProperty(current)
                    when {
                        src==dst -> { same++; if(!preview)baseline?.setProperty(current,src) }
                        base==src && item !is DeltaNode -> Unit // reverse pass applies the change
                        base!=dst -> conflict()
                        else -> {
                            replacements++
                            if(!preview){
                                val (tmp,sent)=stage(item,target!!,dest)
                                tmp.finishWrite()
                                check(TeamClient.hex(sent)==src && hash(tmp).contentEquals(sent) && hash(item).contentEquals(sent))
                                check(TeamClient.hex(hash(other))==dst){"Destination changed"}
                                val backup=".starsync-${java.util.UUID.randomUUID()}.previous"
                                log?.add("Replacing",destination,current,dst,src,backup)
                                other.shelve(backup,dst)
                                try{
                                    check(TeamClient.hex(hash(other))==dst)
                                    check(target.children().none{it.name.equals(name,true)})
                                    tmp.publish(name)
                                    checkpointDir?.let{File(it,LiveSync.key(current)).delete()}
                                }catch(e:Exception){
                                    if(target.children().none{it.name.equals(name,true)})other.restoreHeld(name,dst)
                                    throw e
                                }
                                baseline?.setProperty(current,src)
                                log?.add("Updated",destination,current,dst,src,backup)
                            }
                            added++
                            if(details.size<8)details.add("Update $current")
                        }
                    }
                }
                else -> {
                    if(baseline?.getProperty(deletionKey(current))?.let{it==TeamClient.hex(hash(item))}==true){
                        conflict()
                        continue
                    }
                    if (!preview) {
                        val (temp,sent) = stage(item,target!!,dest)
                        temp.finishWrite()
                        check(sent.contentEquals(hash(temp)) && sent.contentEquals(hash(item))) {
                            "Verification failed. Check the source and retry."
                        }
                        check(target.children().none { it.name.equals(name, true) }) { "Destination changed. Retry." }
                        temp.publish(name)
                        log?.add("Copied",destination,current,null,TeamClient.hex(sent),null)
                        checkpointDir?.let{File(it,LiveSync.key(current)).delete()}
                        baseline?.setProperty(current,TeamClient.hex(sent))
                    }
                    added++
                    if (details.size < 8) details.add("+ $current")
                }
            }
        }
    }

    private fun conflict() {
        conflicts++
        if (details.size < 12) details.add("Kept both unchanged · $current")
    }
}






fun extractZip(source:File,parent:Entry):String{
    val limit=512L*1024*1024
    require(source.length()<=limit){"Maximum ZIP size is 512 MiB"}
    java.util.zip.ZipFile(source).use{zip->
        require(zip.size() in 1..10000){"Expected 1 to 10,000 ZIP entries"}
        val names=HashMap<String,String>()
        val explicit=HashSet<String>()
        var remaining=limit
        val plan=zip.entries().asSequence().map{e->
            require(e.size in 0..remaining && (!e.isDirectory || e.size==0L)){"Invalid entry or expanded ZIP exceeds 512 MiB"}
            remaining-=e.size
            val path=e.name.removeSuffix("/")
            val parts=path.split('/')
            require(path.length<=512 && parts.size<=32 && explicit.add(path)){"Duplicate or deep ZIP path"}
            var prefix=""
            for((i,n) in parts.withIndex()){
                require(n.isNotBlank() && n.length<=200 && !n.endsWith('.') && !n.endsWith(' ') &&
                    n.none{it.code<32||it in "<>:\"/\\|?*"} && !Regex("(?i)(con|prn|aux|nul|com[0-9]|lpt[0-9])([.].*)?").matches(n)){"Unsafe ZIP path"}
                prefix+="/"+n
                val kind=prefix+if(i<parts.lastIndex||e.isDirectory)"/" else ""
                val old=names.put(prefix.lowercase(),kind)
                require((old==null||old==kind)&&names.size<=20000){"Conflicting or excessive ZIP paths"}
            }
            e to parts
        }.toList()
        val folder=parent.create("Extract-"+java.util.UUID.randomUUID(),true)
        val dirs=hashMapOf("" to folder)
        val buffer=ByteArray(65536)
        for((entry,parts) in plan){
            var dir=folder
            var key=""
            for(part in parts.take(if(entry.isDirectory)parts.size else parts.size-1)){
                key+="/"+part
                dir=dirs.getOrPut(key){dir.create(part,true)}
            }
            if(entry.isDirectory)continue
            val file=dir.create(parts.last(),false)
            val crc=java.util.zip.CRC32()
            var count=0L
            zip.getInputStream(entry).use{input->file.write().use{out->
                while(true){
                    val n=input.read(buffer)
                    if(n<0)break
                    count+=n
                    require(count<=entry.size){"ZIP size mismatch"}
                    crc.update(buffer,0,n)
                    out.write(buffer,0,n)
                }
            }}
            check(count==entry.size && crc.value==entry.crc){"ZIP integrity check failed"}
        }
        return "Extracted "+plan.size+" entries into "+folder.name
    }
}

class EngineMirror(private val source:Entry,private val target:Entry,private val from:String,
    private val to:String,private val skip:Set<String>,private val log:Journal,
    private val cancel:()->Unit={}){
    private fun inventory(root:Entry):Map<String,String>{
        val all=sortedMapOf<String,String>()
        fun walk(dir:Entry,prefix:String){
            val items=dir.children()
            require(items.distinctBy{it.name.lowercase()}.size==items.size){"Ambiguous names"}
            for(item in items){
                cancel()
                val n=item.name
                if(n.lowercase() in skip || n.startsWith(".starsync-") && (n.endsWith(".part")||n.endsWith(".previous")))continue
                require(n.isNotBlank() && n!="." && n!=".." && n.none{it=='/'||it=='\\'||it.code<32} &&
                    !n.startsWith(".starsync-") && n !in setOf(DeltaStore.FOLDER,DeltaStore.SEALED)){"Unsupported or reserved path"}
                val path=prefix+n
                require(all.size<100000 && path.length<4096){"Mirror inventory limit reached"}
                all[path]=if(item.folder)"" else item.read().use{TeamClient.hashStream(it)}
                if(item.folder)walk(item,"$path/")
            }
        }
        walk(root,"")
        return all
    }
    fun paired(base:java.util.Properties,approval:String="",rate:Int=0):Pair<String,String>{
        val left=inventory(source)
        val right=inventory(target)
        val paths=(left.keys+right.keys).toSortedSet()
        require(paths.distinctBy{it.lowercase()}.size==paths.size){"Resolve differently capitalized names first"}
        val missing=mutableListOf<String>()
        val forks=linkedMapOf<String,String>()
        val reserved=paths.mapTo(hashSetOf()){it.lowercase()}
        var anchors=0
        var transfers=0
        val digest=MessageDigest.getInstance("SHA-256")
        fun bind(s:String){digest.update(s.toByteArray());digest.update(0.toByte())}
        bind("two-way");bind(from);bind(to)
        for(p in paths){
            val l=left[p]
            val r=right[p]
            val old=base.getProperty(p)
            val deleted=base.getProperty(deletionKey(p))
            bind(deleted?:"")
            bind(p);bind(l?:"-");bind(r?:"-");bind(old?:"-")
            if(l==""||r==""){
                require(l.isNullOrEmpty()&&r.isNullOrEmpty()&&old==null){"File and folder conflict at $p"}
                continue
            }
            when{
                l==r->{if(old==l)anchors++}
                deleted!=null && (l==null||r==null) && (l?:r)==deleted->missing.add(p)
                old!=null && (l==null||r==null)->{
                    check((l?:r)==old){"A missing file was edited on the other side: $p"}
                    missing.add(p)
                }
                l==null||r==null||old==l||old==r->transfers++
                else->{
                    val filename=p.substringAfterLast('/')
                    val dot=filename.lastIndexOf('.').takeIf{it>0}?:filename.length
                    val alternate=p.dropLast(filename.length)+filename.take(dot)+" (conflict "+r.take(12)+")"+filename.drop(dot)
                    require(alternate.substringAfterLast('/').length<=200 && reserved.add(alternate.lowercase()) &&
                        alternate.substringAfterLast('/').lowercase() !in skip){"Choose a different name for the conflict at $p"}
                    forks[p]=alternate
                }
            }
        }
        require(missing.isEmpty()||anchors>0){"No unchanged shared file. Check both drives before recovery."}
        require(missing.size<=50){"More than 50 missing files. Check storage access."}
        val preflight=java.util.Properties().apply{putAll(base)}
        for(p in forks.keys)preflight.setProperty(p,right.getValue(p))
        for(p in missing)preflight.remove(deletionKey(p))
        for((a,b) in listOf(source to target,target to source)){
            val dry=Engine(true,skip,baseline=preflight,checkRunning=cancel)
            dry.scan(a,b)
            check(dry.conflicts==0 && dry.warning==null){dry.warning?:"Resolve conflicts first"}
        }
        val token="pair-"+TeamClient.hex(digest.digest())
        val summary=(if(forks.isEmpty())"" else "Both edited. Keep left at original path. Save right on both sides as:\n"+forks.values.joinToString("\n")+"\n")+"$transfers copies or updates. Recycle "+missing.size+" missing counterparts.\n"+
            missing.joinToString("\n"){(if(it in left)"Left: " else "Right: ")+it}
        require(summary.length<1700){"Review fewer missing files at once"}
        if(approval.isEmpty())return token to summary
        check(approval==token && inventory(source)==left && inventory(target)==right){"Pair changed. Preview again."}
        for((p,alternate) in forks){
            cancel()
            var dir=target
            for(part in p.split('/').dropLast(1))dir=dir.children().single{it.folder&&it.name==part}
            val item=dir.children().single{!it.folder&&it.name==p.substringAfterLast('/')}
            val staged=dir.create(".starsync-"+java.util.UUID.randomUUID()+".part",false)
            item.read().use{input->staged.write().use{out->
                val buf=ByteArray(65536)
                while(true){
                    cancel()
                    val n=input.read(buf)
                    if(n<0)break
                    out.write(buf,0,n)
                }
            }}
            staged.finishWrite()
            val expected=right.getValue(p)
            check(staged.read().use{TeamClient.hashStream(it)}==expected){"Conflict copy changed"}
            val name=alternate.substringAfterLast('/')
            check(dir.children().none{it.name.equals(name,true)})
            staged.publish(name)
            check(staged.read().use{TeamClient.hashStream(it)}==expected)
            log.add("Copied",to,alternate,null,expected,null)
            base.setProperty(p,expected)
        }
        for(p in missing){
            cancel()
            val onLeft=p in left
            val dir=if(onLeft)source else target
            Rollback(log){dir}.recycle(if(onLeft)from else to,p,left[p]?:right[p])
        }
        fun copy(a:Entry,b:Entry,dest:String){
            val job=Engine(false,skip,baseline=base,log=log,destination=dest,checkRunning=cancel).rateLimit(rate)
            job.scan(a,b)
            check(job.conflicts==0){"Conflict during sync. Inspect both folders."}
        }
        copy(source,target,to)
        copy(target,source,from)
        val final=inventory(source)
        check(final==inventory(target)){"Pair changed during sync. Review both folders."}
        for(p in base.stringPropertyNames()){
            if(!p.startsWith("\u0000") && p.split('/').none{it.lowercase() in skip} && p !in final){
                base.setProperty(deletionKey(p),base.getProperty(p))
                base.remove(p)
            }
        }
        for(p in final.keys)base.remove(deletionKey(p))
        return "" to "Verified both folders. "+summary
    }
    fun run(approval:String="",rate:Int=0):Pair<String,String>{
        val left=inventory(source)
        val right=inventory(target)
        require(left.values.any{it.isNotEmpty()}){"Empty source refused"}
        val old=java.util.Properties()
        right.forEach{(p,v)->if(v.isNotEmpty())old.setProperty(p,v)}
        val extra=right.filter{(p,v)->v.isNotEmpty() && p !in left}
        require(extra.size<=100){"More than 100 files would move to recycle. Use smaller folders."}
        val dry=Engine(true,skip,baseline=old,checkRunning=cancel)
        dry.scan(source,target)
        check(dry.conflicts==0 && dry.warning==null){dry.warning?:"Resolve name or type conflicts first"}
        val md=MessageDigest.getInstance("SHA-256")
        val stream=DataOutputStream(java.security.DigestOutputStream(object:OutputStream(){override fun write(b:Int){}},md))
        stream.writeUTF(from);stream.writeUTF(to)
        for(map in listOf(left,right)){
            stream.writeInt(map.size)
            map.forEach{(p,v)->stream.writeUTF(p);stream.writeUTF(v)}
        }
        val token=TeamClient.hex(md.digest())
        val summary="Recycle "+extra.size+" files. Empty folders stay.\n"+extra.keys.take(10).joinToString("\n")+"\n"+dry.report()
        if(approval.isEmpty())return token to summary
        check(approval==token){"Folders changed. Preview again."}
        val copy=Engine(false,skip,baseline=old,log=log,destination=to,checkRunning=cancel).rateLimit(rate)
        copy.scan(source,target)
        check(copy.conflicts==0 && inventory(source)==left){"Source changed. Inspect journal."}
        val after=inventory(target)
        check(left.all{after[it.key]==it.value} && extra.all{after[it.key]==it.value}){"Destination changed. Inspect journal."}
        val bin=Rollback(log){target}
        for((p,hash) in extra){
            cancel()
            bin.recycle(to,p,hash)
        }
        return "" to ("Recycled "+extra.size+" files. "+copy.report())
    }
}
