package io.nexora.sync

import java.io.*
import java.util.Base64
import java.util.UUID

private const val BLOCK_SIZE=4*1024*1024
private const val MAX_INDEX=32*1024*1024
private val digestName=Regex("[0-9a-f]{64}")
private val revisionName=Regex("rev-[0-9]{12}-[0-9a-f]{64}")
private fun sha(bytes:ByteArray)=TeamClient.hex(TeamClient.digest().digest(bytes))

private fun InputStream.fillBlock(buffer:ByteArray):Int {
    var pos=0
    while(pos<buffer.size){
        val n=read(buffer,pos,buffer.size-pos)
        if(n<0)break
        check(n>0)
        pos+=n
    }
    return pos
}
private fun Entry.bounded(limit:Int):ByteArray=read().use{input->
    val buffer=ByteArray(limit.coerceAtMost(65536))
    val out=ByteArrayOutputStream()
    while(true){
        val n=input.read(buffer)
        if(n<0)break
        require(out.size()+n<=limit){"Oversized repository object"}
        out.write(buffer,0,n)
    }
    out.toByteArray()
}

// Read-only manifest tree. Engine asks materialize for bytes only when a write is needed.
internal class DeltaNode(override val name:String,val expected:String="",val blocks:List<String> = emptyList(),
                        val fetch:(String)->ByteArray):Entry{
    val entries=linkedMapOf<String,DeltaNode>()
    override val folder get()=expected.isEmpty()
    override fun children()=entries.values.toList()
    override fun read():InputStream=error("Use block reader")
    override fun create(name:String,directory:Boolean):Entry=error("Read only")
    override fun publish(name:String):Unit=error("Read only")
    override fun write():OutputStream=error("Read only")
    fun materialize(old:Entry?,out:OutputStream,checkRunning:()->Unit):ByteArray {
        val hash=TeamClient.digest()
        old?.read().use{prior->
            val buffer=if(prior!=null)ByteArray(BLOCK_SIZE) else null
            for(id in blocks){
                checkRunning()
                val n=if(prior!=null)prior.fillBlock(buffer!!) else 0
                val match=n>0 && TeamClient.hex(TeamClient.digest().run{update(buffer!!,0,n);digest()})==id
                val bytes=if(match)buffer!! else fetch(id)
                val count=if(match)n else bytes.size
                hash.update(bytes,0,count)
                out.write(bytes,0,count)
            }
        }
        return hash.digest().also{check(TeamClient.hex(it)==expected){"File verification failed"}}
    }
}

internal class DeltaStore(private val cloud:Entry,private val log:Journal,private val root:String,
                          private val running:()->Unit={}){
    companion object {
        const val FOLDER="StarSync-Delta-v1"
        const val SEALED="StarSync-Sealed-v1"
        private const val HEADER="repository.keyinfo"
    }
    private var keys:BlockKeys?=null
    private var retain=0
    private var maxBytes=0L
    fun limit(bytes:Long):DeltaStore{
        require(bytes>=0)
        maxBytes=bytes
        return this
    }
    private var directory=FOLDER
    fun encrypted(password:CharArray,keep:Int):DeltaStore{
        require(keep==0||keep in 2..1000)
        directory=SEALED
        val files=index(folder())
        val header=files[HEADER]?.bounded(48)
        check(header!=null || files.keys.all{it.startsWith(".starsync-")&&it.endsWith(".part")}){"Missing encrypted repository header"}
        keys=BlockKeys(password,header)
        retain=keep
        return this
    }
    private fun id(hash:String)=keys?.id(hash)?:hash
    private fun load(entry:Entry,limit:Int):ByteArray{
        val stored=entry.bounded(limit+28)
        val plain=keys?.open(entry.name,stored)?:stored
        check(plain.size<=limit && id(sha(plain))==entry.name.substringAfterLast('-')){"Repository integrity check failed"}
        return plain
    }
    private fun collect(dir:Entry):Int{
        val k=keys?:return 0
        if(retain==0)return 0
        val all=index(dir)
        val latest=head(all)
        val versions=all.keys.filter{revisionName.matches(it)}.sortedDescending()
        if(versions.isEmpty())return 0
        val live=mutableSetOf<String>()
        fun mark(n:DeltaNode){
            if(n.folder)n.children().forEach(::mark)
            else n.blocks.forEach{live.add("block-"+id(it))}
        }
        for(v in versions.take(retain))mark(tree(all,manifest(all,v)))
        val garbage=all.keys.filter{it.startsWith("block-")&&digestName.matches(it.removePrefix("block-"))&&it !in live}
        val expired=versions.drop(retain)
        var count=0
        // Remove old references first. A stopped sweep can leave extra blocks only.
        for(name in expired+garbage){
            running()
            val entry=all.getValue(name)
            val raw=entry.bounded((if(name.startsWith("rev-"))MAX_INDEX else BLOCK_SIZE)+28)
            val plain=k.open(name,raw)
            check(id(sha(plain))==name.substringAfterLast('-'))
            val current=index(dir)
            check(head(current)==latest && current.keys.filter{revisionName.matches(it)}.sortedDescending()==versions.filterNot{it in expired.take(count)}){"Retention paused. Cloud changed."}
            entry.expire(sha(raw))
            count++
        }
        return count
    }
    private fun folder():Entry?{
        val matches=cloud.children().filter{it.name.equals(directory,true)}
        require(matches.size<=1 && matches.all{it.folder && it.name==directory}){"Ambiguous repository"}
        return matches.singleOrNull()
    }
    private fun index(dir:Entry?):Map<String,Entry>{
        val items=dir?.children().orEmpty()
        val map=items.associateBy{it.name}
        check(map.size==items.size){"Duplicate repository objects"}
        return map
    }
    private fun head(map:Map<String,Entry>):String{
        val versions=map.keys.filter{it.startsWith("rev-")}
        check(versions.all{revisionName.matches(it)} && versions.distinctBy{it.take(16)}.size==versions.size){
            "Conflicting revisions. Stop other writers and inspect the repository."
        }
        return versions.maxOrNull().orEmpty()
    }
    private fun put(dir:Entry,name:String,plain:ByteArray){
        val bytes=if(name==HEADER)plain else keys?.seal(name,plain)?:plain
        running()
        val temp=dir.create(".starsync-${UUID.randomUUID()}.part",false)
        temp.prepare(name)
        temp.write().use{it.write(bytes)}
        temp.finishWrite()
        check(temp.read().use{TeamClient.hashStream(it)}==sha(bytes)){"Cloud staging failed"}
        temp.publish(name)
    }
    private fun commit(dir:Entry,prior:String,bytes:ByteArray):String{
        require(bytes.size<=MAX_INDEX){"Manifest exceeds 32 MiB"}
        check(head(index(dir))==prior){"Cloud changed during transfer"}
        val seq=if(prior.isEmpty())1L else prior.substring(4,16).toLong()+1
        val name="rev-"+seq.toString().padStart(12,'0')+"-"+id(sha(bytes))
        put(dir,name,bytes)
        check(head(index(dir))==name){"Cloud revision conflict"}
        log.add("Snapshot",root,directory,prior,name,"")
        return name
    }
    fun upload(source:Entry,preview:Boolean,exclude:Set<String>,guard:Boolean):String{
        var dir=folder()
        val map=index(dir)
        val prior=head(map)
        var used=0L
        fun charge(n:Long){
            if(maxBytes==0L)return
            require(n>=0){"Cannot enforce quota without object sizes"}
            check(n<=maxBytes-used){"Repository quota exceeded. Increase the cap before retrying."}
            used+=n
        }
        if(maxBytes>0){
            map.values.filterNot{it.folder}.forEach{charge(it.storedBytes)}
            if(keys!=null && HEADER !in map)charge(48)
        }
        if(!preview && keys!=null && HEADER !in map){
            if(dir==null)dir=cloud.create(directory,true)
            put(dir!!,HEADER,keys!!.descriptor)
            check(index(dir)[HEADER]?.bounded(48)?.contentEquals(keys!!.descriptor)==true)
        }
        if(prior.isNotEmpty())manifest(map,prior)
        val known=map.keys.filter{it.startsWith("block-")}.toMutableSet()
        val manifest=StringBuilder("StarSync1\n")
        var count=0
        var sent=0
        var reused=0
        var suspicious=0
        fun hold(reason:String):Nothing{
            log.add("Quarantined batch",root,reason,prior,null,null)
            error("Guard blocked snapshot and cleanup. $reason Inspect the source before retrying.")
        }
        val buffer=ByteArray(BLOCK_SIZE)
        fun walk(local:Entry,prefix:String){
            val children=local.children().sortedBy{it.name}
            require(children.distinctBy{it.name.lowercase()}.size==children.size){"Ambiguous file names"}
            for(item in children){
                running()
                val name=item.name
                if(name.lowercase() in exclude || name.startsWith(".starsync-") && (name.endsWith(".part")||name.endsWith(".previous")))continue
                require(name!=FOLDER && name!=SEALED){"Reserved name in source. Exclude StarSync-Delta-v1 explicitly."}
                require(name.isNotBlank() && name!="." && name!=".." && '/' !in name)
                val path=prefix+name
                require(path.length<=4096 && path.count{it=='/'}<256 && '\\' !in name && '\u0000' !in name)
                if(item.folder){walk(item,"$path/");continue}
                if(name.substringAfterLast('.').lowercase() in setOf("locked","crypt","encrypted","enciphered","lockbit"))suspicious++
                val ids=mutableListOf<String>()
                val digest=TeamClient.digest()
                item.read().use{input->
                    while(true){
                        running()
                        val n=input.fillBlock(buffer)
                        if(n==0)break
                        digest.update(buffer,0,n)
                        val payload=if(n==buffer.size)buffer else buffer.copyOf(n)
                        val id=sha(payload)
                        ids.add(id)
                        val key="block-"+this@DeltaStore.id(id)
                        if(known.add(key)){
                            charge(n.toLong()+if(keys!=null)28L else 0L)
                            sent++
                            if(!preview){
                                if(dir==null)dir=cloud.create(directory,true)
                                put(dir!!,key,payload)
                            }
                        }else reused++
                    }
                }
                val sum=TeamClient.hex(digest.digest())
                if(!preview)check(item.read().use{TeamClient.hashStream(it)}==sum){"Source changed: $path"}
                manifest.append(Base64.getEncoder().encodeToString(path.toByteArray())).append('\t')
                    .append(sum).append('\t').append(ids.joinToString(",")).append('\n')
                require(manifest.length<=MAX_INDEX){"Manifest exceeds 32 MiB"}
                count++
            }
        }
        walk(source,"")
        if(guard && suspicious>=3)hold("$suspicious suspicious file extensions.")
        val bytes=manifest.toString().toByteArray()
        if(guard && prior.isNotEmpty()){
            fun records(data:ByteArray)=data.toString(Charsets.UTF_8).lineSequence().drop(1).filter{it.isNotEmpty()}.associate{it.substringBefore('\t') to it.substringAfter('\t').substringBefore('\t')}
            val previous=records(manifest(map,prior))
            val next=records(bytes)
            val edits=previous.count{next[it.key]!=it.value}
            if(edits>=10 && edits*4>=previous.size)hold("$edits previous files changed or disappeared.")
        }
        val changed=prior.substringAfterLast('-')!=id(sha(bytes))
        if(changed)charge(bytes.size.toLong()+if(keys!=null)28L else 0L)
        if(!preview && changed){
            if(dir==null)dir=cloud.create(directory,true)
            commit(dir!!,prior,bytes)
        }
        val cleanup=if(!preview && retain>0)try{
            " · "+collect(requireNotNull(dir))+" expired objects removed"
        }catch(e:Exception){" · Cleanup paused: "+e.message}else ""
        return "$count files · $sent new blocks · $reused reused$cleanup · "+when{
            !changed->"Already current"
            preview->"Preview only"
            else->"Cloud snapshot saved"
        }
    }
    private fun manifest(map:Map<String,Entry>,version:String):ByteArray{
        if(version.isEmpty())return "StarSync1\n".toByteArray()
        require(revisionName.matches(version))
        return load(map.getValue(version),MAX_INDEX)
    }
    private fun tree(map:Map<String,Entry>,bytes:ByteArray):DeltaNode{
        val fetch:(String)->ByteArray={id->running();load(map.getValue("block-"+this.id(id)),BLOCK_SIZE)}
        val top=DeltaNode("",fetch=fetch)
        val lines=bytes.toString(Charsets.UTF_8).lineSequence().iterator()
        require(lines.next()=="StarSync1")
        for(line in lines){
            if(line.isEmpty())continue
            val fields=line.split('\t')
            require(fields.size==3 && digestName.matches(fields[1]))
            val path=String(Base64.getDecoder().decode(fields[0]),Charsets.UTF_8)
            require(path.length<=4096)
            val parts=path.split('/')
            require(parts.size<=256 && parts.none{it.isBlank()||it=="."||it==".."||'\\' in it||'\u0000' in it||it.startsWith(".starsync-") && (it.endsWith(".part")||it.endsWith(".previous"))})
            var dir=top
            for(part in parts.dropLast(1)){
                dir=dir.entries.getOrPut(part.lowercase()){DeltaNode(part,fetch=fetch)}
                require(dir.folder && dir.name==part)
            }
            val ids=if(fields[2].isEmpty())emptyList() else fields[2].split(',')
            require(ids.all{digestName.matches(it)&&map["block-"+id(it)]?.folder==false}){"Missing cloud block"}
            val leaf=parts.last()
            require(dir.entries.put(leaf.lowercase(),DeltaNode(leaf,fields[1],ids,fetch))==null)
        }
        return top
    }
    fun source(selection:String="",version:String=""):DeltaNode{
        val map=index(folder())
        val current=version.ifEmpty{head(map)}
        check(current.isNotEmpty()){"No snapshots in this cloud folder"}
        val top=tree(map,manifest(map,current))
        if(selection.isNotEmpty()){
            var node=top
            require(selection!="/")
            for(part in selection.removeSuffix("/").split('/')){
                require(part.isNotEmpty() && part!="." && part!="..")
                val key=part.lowercase()
                val child=node.entries[key]?:error("Path not found in snapshot")
                node.entries.keys.retainAll(setOf(key))
                node=child
            }
        }
        return top
    }
    fun versions():List<String>{
        val map=index(folder())
        head(map)
        return map.keys.filter{revisionName.matches(it)}.sortedDescending()
    }
    fun paths(version:String):List<String>{
        val map=index(folder())
        val bytes=manifest(map,version)
        val root=tree(map,bytes)
        val paths=mutableListOf<String>()
        fun visit(dir:DeltaNode,prefix:String){
            for(node in dir.entries.values){
                val path=prefix+node.name
                if(node.folder){paths.add("$path/");visit(node,"$path/")}else paths.add(path)
            }
        }
        visit(root,"")
        return paths
    }
    fun previewRevision(revision:String):String{
        val map=index(folder())
        val bytes=manifest(map,revision)
        tree(map,bytes)
        val lines=bytes.toString(Charsets.UTF_8).lineSequence().drop(1).filter{it.isNotEmpty()}
        val sample=lines.take(4).joinToString("\n"){String(Base64.getDecoder().decode(it.substringBefore('\t')),Charsets.UTF_8)}
        return "${lines.count()} files\n$sample"
    }
    fun prepareRollback(row:Journal.Row):()->Unit{
        if(row.intent.isNotEmpty()){
            val current=index(folder())
            if(head(current)==row.intent){
                check(manifest(current,row.intent).contentEquals(manifest(current,row.before)))
                return {log.add("Recovered snapshot",root,directory,row.after,row.intent,"")}
            }
        }
        val plan=prepareRevision(row.after,row.before)
        val next=(row.after.substring(4,16).toLong()+1).toString().padStart(12,'0')
        val bytes=manifest(index(folder()),row.before)
        return {log.intent(row,"rev-"+next+"-"+id(sha(bytes)));plan()}
    }
    fun prepareRevision(current:String,prior:String):()->Unit{
        val dir=requireNotNull(folder())
        val map=index(dir)
        check(head(map)==current){"Cloud changed. Refresh cloud versions."}
        val bytes=manifest(map,prior)
        val top=tree(map,bytes)
        fun verify(node:DeltaNode){
            if(node.folder)node.children().forEach{verify(it)}
            else node.materialize(null,object:OutputStream(){
                override fun write(b:Int){}
                override fun write(b:ByteArray,off:Int,len:Int){}
            },running)
        }
        verify(top)
        return {commit(dir,current,bytes);Unit}
    }
}
