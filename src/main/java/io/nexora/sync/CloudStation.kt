package io.nexora.sync

import java.io.*
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.util.UUID

/** Shared JVM adapters for the packaged Windows client. */
class CloudStation(private val pipe:Pipe,private val home:File){
    interface Pipe{
        fun list(path:String):Array<String>
        fun size(path:String):Long
        fun mkdir(path:String)
        fun get(path:String):ByteArray
        fun put(path:String,bytes:ByteArray)
        fun publish(path:String,to:String)
        fun expire(path:String,hash:String)
    }
    private class Remote(val pipe:Pipe,val path:String,override val folder:Boolean):Entry{
        override val name get()=path.substringAfterLast('/')
        override val storedBytes get()=pipe.size(path)
        override val cloudFolder=true
        private fun child(n:String):String{
            require(n.isNotEmpty() && n!="." && n!=".." && '/' !in n)
            return if(path.isEmpty())n else "$path/$n"
        }
        override fun children()=pipe.list(path).map{Remote(pipe,child(it.drop(1)),it.startsWith("D"))}
        override fun create(name:String,directory:Boolean):Entry{
            val p=child(name)
            if(directory)pipe.mkdir(p)
            return Remote(pipe,p,directory)
        }
        override fun read()=pipe.get(path).inputStream()
        private var output=ByteArrayOutputStream()
        override fun write()=output
        override fun finishWrite(){pipe.put(path,output.toByteArray());output=ByteArrayOutputStream()}
        override fun publish(name:String)=pipe.publish(path,path.dropLast(this.name.length)+name)
        override fun expire(expected:String)=pipe.expire(path,expected)
    }
    private class Disk(var path:Path,val root:Path):Entry{
        override val storedBytes get()=Files.size(path)
        override fun expire(expected:String){
            checkPath()
            check(path.parent.fileName.toString()==DeltaStore.SEALED && !folder)
            check(name.matches(Regex("(block-|rev-[0-9]{12}-)[a-f0-9]{64}")) && read().use{TeamClient.hashStream(it)}==expected)
            Files.delete(path)
        }
        override val folder get()=Files.isDirectory(path,NOFOLLOW_LINKS)
        override val name get()=path.fileName.toString()
        private fun checkPath(){
            check(!Files.isSymbolicLink(path) && path.toRealPath().startsWith(root)){"Unsupported link"}
        }
        override fun children():List<Entry>{
            checkPath()
            return Files.newDirectoryStream(path).use{stream->stream.map{
                check(!Files.isSymbolicLink(it) && (Files.isDirectory(it,NOFOLLOW_LINKS)||Files.isRegularFile(it,NOFOLLOW_LINKS)))
                Disk(it,root).also{d->d.checkPath()}
            }}
        }
        private fun safe(n:String):Path{
            require(n.isNotBlank() && n!="." && n!=".." && !n.endsWith('.') && !n.endsWith(' ') &&
                n.none{it.code<32||it in "<>:\"/\\|?*"} && !Regex("(?i)(con|prn|aux|nul|com[0-9]|lpt[0-9])([.].*)?").matches(n))
            return path.resolve(n)
        }
        override fun create(name:String,directory:Boolean):Entry{
            checkPath()
            val p=safe(name)
            return Disk(if(directory)Files.createDirectory(p) else Files.createFile(p),root)
        }
        override fun read():InputStream{checkPath();return Files.newInputStream(path,NOFOLLOW_LINKS)}
        override fun write():OutputStream{checkPath();return Files.newOutputStream(path,StandardOpenOption.WRITE,NOFOLLOW_LINKS)}
        override fun publish(name:String){
            checkPath()
            val next=Disk(path.parent,root).safe(name)
            path=Files.move(path,next)
        }
    }
    companion object{
        @JvmStatic fun paired(source:File,destination:File,home:File,token:String):Array<String>{
            val a=source.toPath().toRealPath()
            val b=destination.toPath().toRealPath()
            val state=home.canonicalFile.toPath()
            require(a.parent!=null && b.parent!=null && !a.startsWith(b) && !b.startsWith(a) &&
                !state.startsWith(a) && !state.startsWith(b) && !a.startsWith(state) && !b.startsWith(state)){"Choose separate data folders"}
            Files.createDirectories(state)
            val log=Journal(home)
            val path=state.resolve(LiveSync.key("$a|$b")+".pair")
            val base=java.util.Properties()
            if(Files.exists(path))Files.newInputStream(path).use{base.load(it)}
            if(token.isNotEmpty())log.begin(UUID.randomUUID().toString())
            val result=EngineMirror(Disk(a,a),Disk(b,b),a.toString(),b.toString(),emptySet(),log).paired(base,token)
            if(token.isNotEmpty()){
                val temp=Files.createTempFile(state,"pair",".tmp")
                try{
                    FileOutputStream(temp.toFile()).use{base.store(it,null);it.fd.sync()}
                    Files.move(temp,path,java.nio.file.StandardCopyOption.ATOMIC_MOVE,java.nio.file.StandardCopyOption.REPLACE_EXISTING)
                }finally{Files.deleteIfExists(temp)}
            }
            return arrayOf(result.first,result.second)
        }
        @JvmStatic fun mirror(source:File,destination:File,log:Journal,token:String):Array<String>{
            val a=source.toPath().toRealPath()
            val b=destination.toPath().toRealPath()
            require(a.parent!=null && b.parent!=null && !a.startsWith(b) && !b.startsWith(a)){"Choose separate non-root folders"}
            if(token.isNotEmpty())log.begin(UUID.randomUUID().toString())
            val result=EngineMirror(Disk(a,a),Disk(b,b),a.toString(),b.toString(),emptySet(),log).run(token)
            return arrayOf(result.first,result.second)
        }
        @JvmStatic fun unzip(source:File,destination:File):String{
            val root=destination.toPath().toRealPath()
            return extractZip(source,Disk(root,root))
        }
        @JvmStatic fun undo(log:Journal,rows:List<Journal.Row>):Int{
            if(rows.isEmpty())return 0
            return Rollback(log){s->
                val root=File(s).toPath().toRealPath()
                check(root.parent!=null)
                Disk(root,root)
            }.run(rows)
        }
    }
    private val journal=Journal(home)
    private fun store(path:String,password:CharArray,keep:Int=0):DeltaStore{
        journal.begin(UUID.randomUUID().toString())
        return DeltaStore(Remote(pipe,path,true),journal,"desktop-cloud/$path").encrypted(password,keep)
    }
    fun upload(path:String,password:CharArray,keep:Int,source:File)=backup(path,password,keep,source,null,0)
    fun backup(path:String,password:CharArray,keep:Int,source:File,second:File?,cap:Long):String{
        val p=source.toPath().toRealPath()
        require(p.parent!=null && !home.canonicalFile.toPath().startsWith(p)){"Choose a dedicated source folder"}
        val disk=Disk(p,p)
        fun save(repo:DeltaStore):String{
            repo.limit(cap).upload(disk,true,emptySet(),true)
            return repo.upload(disk,false,emptySet(),true)
        }
        var failed=false
        val copy=try{second?.let{
            val other=it.toPath().toRealPath()
            require(Files.isDirectory(other) && other.parent!=null && !p.startsWith(other) && !other.startsWith(p) &&
                Files.getFileStore(p)!=Files.getFileStore(other)){"Use a dedicated secondary folder on another volume"}
            save(DeltaStore(Disk(other,other),journal,other.toString()).encrypted(password,keep))
        }}catch(e:Exception){
            if(e is InterruptedIOException || e is InterruptedException || e is IllegalArgumentException ||
                e.message?.contains("Guard blocked")==true || Thread.currentThread().isInterrupted)throw e
            failed=true
            "failed - "+e.message
        }
        val offsite=try{
            if(path.isNotEmpty())pipe.mkdir(path)
            save(store(path,password,keep))
        }catch(e:Exception){
            if(copy==null)throw e
            throw IOException("Secondary: $copy. Cloud failed - "+e.message,e)
        }
        if(failed)throw IOException("Secondary: $copy. Cloud: $offsite")
        return if(copy==null)offsite else "Secondary: $copy. Cloud: $offsite"
    }
    object Recovery{
    @JvmStatic fun recoverDisk(parent:File,password:CharArray,target:File,home:File):String{
        val journal=Journal(home)
        val p=parent.toPath().toRealPath()
        val t=target.toPath().toRealPath()
        val dest=Disk(t,t)
        require(!t.startsWith(p)&&!p.startsWith(t)&&dest.children().isEmpty()){"Choose a separate empty recovery folder"}
        val tree=DeltaStore(Disk(p,p),journal,p.toString()).encrypted(password,0).source()
        val engine=Engine(false)
        engine.scan(tree,dest)
        return engine.report()
    }
    }
    fun download(path:String,password:CharArray,target:File)=recoverSelected(path,password,target,"")
    fun paths(path:String,password:CharArray,version:String)=store(path,password).paths(version).toTypedArray()
    fun recoverSelected(path:String,password:CharArray,target:File,selection:String)=recoverVersion(path,password,target,selection,"")
    fun recoverVersion(path:String,password:CharArray,target:File,selection:String,version:String):String{
        val p=target.toPath().toRealPath()
        val disk=Disk(p,p)
        check(p.parent!=null && disk.children().isEmpty()){"Choose an empty recovery folder"}
        val engine=Engine(false,log=journal,destination=p.toString())
        engine.scan(store(path,password).source(selection,version),disk)
        return engine.report()
    }
    fun versions(path:String,password:CharArray)=store(path,password).versions().toTypedArray()
    fun restore(path:String,password:CharArray,current:String,version:String){
        store(path,password).prepareRevision(current,version)()
    }
}
