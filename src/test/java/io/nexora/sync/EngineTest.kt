package io.nexora.sync

import org.junit.Test
import org.junit.Assert.*
import java.io.*

class EngineTest {
    @Test fun durableDeletesAndForks(){
        val home=java.nio.file.Files.createTempDirectory("review").toFile()
        try{
            val log=Journal(home);log.begin("review")
            val a=Fake();val b=Fake()
            var base=java.util.Properties()
            val job=EngineMirror(a,b,"a","b",emptySet(),log)
            fun apply(){
                job.paired(base,job.paired(base).first)
                val bytes=ByteArrayOutputStream().also{base.store(it,null)}.toByteArray()
                base=java.util.Properties().apply{load(bytes.inputStream())}
            }
            a.create("anchor",false).data="stable"
            a.create("note.txt",false).data="first"
            apply()
            val left=a.items.single{it.name=="note.txt"}
            left.data="left"
            b.items.single{it.name=="note.txt"}.data="right"
            assertTrue(job.paired(base).second.contains("conflict"))
            apply()
            for(dir in listOf(a,b)){
                assertEquals("left",dir.items.single{it.name=="note.txt"}.data)
                assertEquals("right",dir.items.single{it.name.contains("conflict")}.data)
            }
            a.items.remove(left)
            apply()
            b.create("note.txt",false).data="left"
            val normal=Engine(false,baseline=base)
            normal.scan(b,a)
            assertEquals(1,normal.conflicts)
            assertTrue(job.paired(base).second.contains("Recycle 1"))
            apply()
            assertFalse(b.items.any{it.name=="note.txt"})
            a.create("note.txt",false).data="new"
            apply()
            assertEquals("new",b.items.single{it.name=="note.txt"}.data)
        }finally{home.deleteRecursively()}
    }
    @Test fun reviewedPair(){
        val home=java.nio.file.Files.createTempDirectory("pair-test").toFile()
        try{
            val log=Journal(home)
            log.begin("pair")
            val a=Fake();val b=Fake()
            val base=java.util.Properties()
            val job=EngineMirror(a,b,"a","b",emptySet(),log)
            fun apply(){job.paired(base,job.paired(base).first)}
            a.create("note",false).data="1"
            b.create("anchor",false).data="stay"
            apply()
            assertEquals(2,base.size)
            val note=a.items.single{it.name=="note"}
            note.data="2"
            apply()
            val other=b.items.single{it.name=="note"}
            assertEquals("2",other.data)
            a.items.remove(note)
            val token=job.paired(base).first
            other.data="edit"
            assertTrue(runCatching{job.paired(base,token)}.isFailure)
            other.data="2"
            val anchor=a.items.single()
            a.items.clear()
            assertTrue(runCatching{apply()}.isFailure)
            a.items.add(anchor)
            apply()
            assertFalse(base.containsKey("note"))
            assertTrue(other.name.endsWith(".previous"))
        }finally{home.deleteRecursively()}
    }
    @Test fun mirrorRecovery(){
        val home=java.nio.file.Files.createTempDirectory("mirror").toFile()
        try{
            val log=Journal(home)
            log.begin("mirror")
            val src=Fake()
            val dst=Fake()
            val mirror=EngineMirror(src,dst,"a","b",setOf("keep"),log)
            assertTrue(runCatching{mirror.run()}.isFailure)
            src.create("note",false).data="new"
            dst.create("note",false).data="old"
            dst.create("keep",false).data="excluded"
            val extra=dst.create("extra",false).apply{data="first"}
            val token=mirror.run().first
            extra.data="changed"
            assertTrue(runCatching{mirror.run(token)}.isFailure)
            assertEquals("old",dst.items.single{it.name=="note"}.data)
            mirror.run(mirror.run().first)
            assertEquals("new",dst.items.single{it.name=="note"}.data)
            assertTrue(extra.name.endsWith(".previous"))
            assertTrue(dst.items.any{it.name=="keep"})
            Rollback(log){dst}.run(log.bin().filter{it.path=="extra"})
            assertEquals("changed",dst.items.single{it.name=="extra"}.data)
        }finally{home.deleteRecursively()}
    }
    @Test fun compressedArchive(){
        val key="test passphrase".toCharArray()
        val bytes=ByteArray(800000){42}
        val out=ByteArrayOutputStream()
        val w=Vault.Writer(out,key,true)
        w.add("data",bytes.inputStream());w.finish()
        assertTrue(out.size()<10000)
        assertEquals(1,Vault.read(out.toByteArray().inputStream(),key,null))
        val broken=out.toByteArray()
        broken[100]=(broken[100].toInt() xor 1).toByte()
        assertTrue(runCatching{Vault.read(broken.inputStream(),key,null)}.isFailure)
        assertTrue(sensitiveText("patient id 42"))
    }
    @Test fun multiShareNames(){
        assertEquals("1-.._photo.jpg",sharedName(0,"../photo.jpg"))
        assertEquals("2-file",sharedName(1,null))
        assertNotEquals(sharedName(1,"a"),sharedName(2,"a"))
    }
    @Test fun limitedCopy(){
        val from=Fake()
        from.items.add(Fake("note",false).apply{data="a".repeat(16384)})
        val dest=Fake()
        val start=System.nanoTime()
        Engine(false).rateLimit(128).scan(from,dest)
        assertTrue(System.nanoTime()-start>=120000000L)
        assertEquals(from.items.single().data,dest.items.single().data)
    }
    @Test fun zipRecovery(){
        val tmp=File.createTempFile("zip-test",".zip")
        try{
            fun pack(vararg paths:String){
                java.util.zip.ZipOutputStream(tmp.outputStream()).use{out->
                    paths.forEach{out.putNextEntry(java.util.zip.ZipEntry(it));out.write("ok".toByteArray());out.closeEntry()}
                }
            }
            val root=Fake()
            for(name in listOf("../outside","/abs","A.txt","NUL.txt","a.txt/nested")){
                pack("a.txt",name)
                assertTrue(runCatching{extractZip(tmp,root)}.isFailure)
                assertTrue(root.items.isEmpty())
            }
            pack("nested/file.txt")
            extractZip(tmp,root)
            assertEquals("ok",root.items.single().items.single().items.single().data)
        }finally{tmp.delete()}
    }
    private class Fake(override var name: String = "", override val folder: Boolean = true): Entry {
        val items = mutableListOf<Fake>()
        var bytes=byteArrayOf()
        var data:String
            get()=bytes.toString(Charsets.UTF_8)
            set(value){bytes=value.toByteArray()}
        var parent:Fake?=null
        override fun expire(expected:String){
            check(TeamClient.hex(TeamClient.digest().digest(bytes))==expected)
            check(parent!!.items.remove(this))
        }
        var corrupt = false
        override fun children() = items.toList()
        override fun create(name: String, directory: Boolean) =
            Fake(name, directory).also { items.add(it); it.parent=this; it.corrupt = corrupt }
        var reads=0
        override fun read() = bytes.inputStream().also{reads++}
        override fun write() = object: ByteArrayOutputStream() {
            override fun close() { bytes = if(corrupt)toByteArray()+33.toByte() else toByteArray() }
        }
        var appended=false
        override fun append()=object:ByteArrayOutputStream(){
            override fun close(){data+=toString("UTF-8");appended=true}
        }
        override fun publish(name: String) { this.name = name }
    }
    private val src = Fake()
    private val dst = Fake()
    private val original = src.create("docs", true).create("note", false).apply { data = "hello" }

    @Test fun deltaRoundTripRollbackAndReuse(){
        val home=java.nio.file.Files.createTempDirectory("versions").toFile()
        try{
            val log=Journal(home)
            val cloud=Fake()
            val repo=DeltaStore(cloud,log,"remote")
            val baseline=java.util.Properties()
            val prior="a".repeat(4*1024*1024)
            original.data=prior+"x"
            log.begin("first")
            assertTrue(repo.upload(src,true,emptySet(),false).contains("2 new"))
            assertTrue(cloud.items.isEmpty())
            repo.upload(src,false,emptySet(),false)
            val saved=log.recent().first()
            val dir=cloud.items.single()
            val block=dir.items.single{it.name=="block-"+LiveSync.key(prior)}
            fun download(){Engine(false,baseline=baseline).scan(repo.source(),dst)}
            download()
            val reads=block.reads
            original.data=prior+"y"
            log.begin("second")
            assertTrue(repo.upload(src,false,emptySet(),false).contains("1 new blocks"))
            assertEquals(3,dir.items.count{it.name.startsWith("block-")})
            download()
            assertEquals(reads,block.reads)
            fun current()=dst.items.single().items.single{it.name=="note"}
            assertEquals(prior+"y",current().data)
            assertThrows(IllegalStateException::class.java){repo.prepareRollback(saved)}
            Rollback(log){cloud}.run(log.changes("second"))
            assertTrue(log.changes("second").isEmpty())
            download()
            assertEquals(prior+"x",current().data)
            assertEquals(3,dir.items.count{it.name.startsWith("rev-")})
            val versions=repo.versions()
            assertTrue(repo.paths(versions.last()).containsAll(listOf("docs/","docs/note")))
            val portion=Fake()
            Engine(false).scan(repo.source("docs/",versions.last()),portion)
            assertEquals("docs",portion.items.single().name)
            val history=Fake()
            Engine(false).scan(repo.source("docs/note",versions.last()),history)
            assertEquals(prior+"x",history.items.single().items.single().data)
            assertTrue(repo.previewRevision(versions.last()).contains("docs/note"))
            val plan=repo.prepareRevision(versions.first(),versions[1])
            plan()
            assertThrows(IllegalStateException::class.java){plan()}
            download()
            assertEquals(prior+"y",current().data)
            current().data="user change"
            download()
            assertEquals("user change",current().data)
            block.data="tampered"
            assertThrows(IllegalStateException::class.java){Engine(false).scan(repo.source(),Fake())}
        }finally{home.deleteRecursively()}
    }
    @Test fun entireJobStopsBeforeChangingStaleFiles(){
        val home=java.nio.file.Files.createTempDirectory("rollback").toFile()
        try{
            val log=Journal(home)
            val state=java.util.Properties()
            Engine(false,baseline=state).scan(src,dst)
            original.data="version 2"
            src.create("new.txt",false).data="new"
            log.begin("test")
            Engine(false,baseline=state,log=log,destination="dst").scan(src,dst)
            val ops=log.changes("test")
            assertEquals(2,ops.size)
            val file=dst.items.single{it.name=="docs"}.items.single{it.name=="note"}
            file.data="changed"
            val restore=Rollback(log){dst}
            assertThrows(IllegalStateException::class.java){restore.run(ops)}
            assertTrue(dst.items.any{it.name=="new.txt"})
            file.data="version 2"
            assertEquals(2,restore.run(ops))
            assertTrue(log.changes("test").isEmpty())
            assertFalse(dst.items.any{it.name=="new.txt"})
            assertTrue(dst.items.any{it.name.endsWith(".previous")&&it.data=="new"})
            assertEquals("hello",dst.items.single{it.name=="docs"}.items.single{it.name=="note"}.data)
        }finally{home.deleteRecursively()}
    }
    @Test fun encryptedRetentionAndRestore(){
        val home=java.nio.file.Files.createTempDirectory("sealed").toFile()
        try{
            val cloud=Fake()
            val log=Journal(home)
            val pass="disposable password"
            fun repo()=DeltaStore(cloud,log,"remote").encrypted(pass.toCharArray(),2)
            val store=repo()
            src.create("constant",false).data="retained data"
            for(i in 1..4){
                original.data="confidential text number $i"
                store.upload(src,false,emptySet(),true)
            }
            val files=cloud.items.single().items
            assertEquals(2,files.count{it.name.startsWith("rev-")})
            assertEquals(3,files.count{it.name.startsWith("block-")})
            assertTrue(files.none{"confidential" in it.data||"docs/note" in it.data||"retained data" in it.data})
            assertThrows(IllegalStateException::class.java){store.let{DeltaStore(cloud,log,"remote").encrypted("not the password".toCharArray(),2)}}
            val reopened=repo()
            Engine(false).scan(reopened.source(),dst)
            assertEquals(original.data,dst.items.single{it.name=="docs"}.items.single().data)
            val head=files.single{it.name==reopened.versions().first()}
            head.bytes[13]=(head.bytes[13].toInt() xor 1).toByte()
            assertThrows(Exception::class.java){reopened.source()}
        }finally{home.deleteRecursively()}
    }
    @Test fun interruptedRollbackReopens(){
        val home=java.nio.file.Files.createTempDirectory("undo").toFile()
        try{
            val log=Journal(home)
            val state=java.util.Properties()
            Engine(false,baseline=state).scan(src,dst)
            original.data="new content"
            log.begin("recovery")
            Engine(false,baseline=state,log=log,destination="root").scan(src,dst)
            val pending=log.changes("recovery").single()
            val keep=".starsync-abc.previous"
            log.intent(pending,keep)
            val docs=dst.items.single()
            docs.items.single{it.name=="note"}.publish(keep)
            val again=Journal(home)
            val event=again.recent().first()
            assertEquals("Undo pending",event.action)
            Rollback(again){dst}.run(again.resume(event))
            assertFalse(again.recent().any{it.action=="Undo pending"})
            assertEquals("hello",docs.items.single{it.name=="note"}.data)
            assertTrue(again.changes("recovery").isEmpty())
        }finally{home.deleteRecursively()}
    }
    @Test fun interruptedBatchOnlyResumesPendingFiles(){
        val home=java.nio.file.Files.createTempDirectory("batch").toFile()
        try{
            val log=Journal(home)
            log.begin("batch")
            src.create("other",false).data="another"
            Engine(false,log=log,destination="root").scan(src,dst)
            val rows=log.changes("batch")
            log.batch("batch",true)
            val keep=".starsync-abc.previous"
            log.intent(rows.first(),keep)
            dst.items.single{it.name=="other"}.publish(keep)
            for(i in 1..205)log.add("Sent","root","noise$i",null,null,null)
            val again=Journal(home)
            val recovery=again.recent().first()
            assertEquals("Resume job",recovery.action)
            assertEquals(2,Rollback(again){dst}.run(again.resume(recovery)))
            assertTrue(again.changes("batch").isEmpty())
            assertFalse(again.recent().any{it.action=="Resume job"})
        }finally{home.deleteRecursively()}
    }
    @Test fun kitsAndQuota(){
        val pass="secret backup phrase".toCharArray()
        val code="independent phrase".toCharArray()
        val bytes=Kit.create(pass,code,"archive")
        assertEquals(String(pass),Kit.open(bytes,code)[1])
        bytes[bytes.lastIndex]=(bytes.last().toInt() xor 1).toByte()
        assertThrows(Exception::class.java){Kit.open(bytes,code)}
        val home=java.nio.file.Files.createTempDirectory("quota").toFile()
        try{
            val repo=DeltaStore(dst,Journal(home),"store").encrypted(pass,3).limit(50)
            assertThrows(IllegalStateException::class.java){repo.upload(src,true,emptySet(),false)}
            assertTrue(dst.items.isEmpty())
        }finally{home.deleteRecursively()}
    }
    @Test fun guardedTwoWayEdits(){
        val base=java.util.Properties()
        fun cycle(){
            Engine(false,baseline=base).scan(src,dst)
            Engine(false,baseline=base).scan(dst,src)
        }
        cycle()
        original.data="forward"
        cycle()
        fun other()=dst.items.single().items.single{it.name=="note"}
        assertEquals("forward",other().data)
        assertTrue(dst.items.single().items.any{it.name.endsWith(".previous")&&it.data=="hello"})
        other().data="reverse"
        cycle()
        assertEquals("reverse",src.items.single().items.single{it.name=="note"}.data)
        other().data="cloud"
        src.items.single().items.single{it.name=="note"}.data="phone"
        cycle()
        assertEquals("cloud",other().data)
        assertEquals("phone",src.items.single().items.single{it.name=="note"}.data)
    }
    @Test fun vaultRetentionIsScoped(){
        val day=86400000L
        val dates=(1L..4L).map{"Scheduled-test-"+it*day+".star"}
        val files=dates+listOf("Scheduled-other-1.star","Scheduled-test-1.part","manual.star","Scheduled-test-01.star")
        assertEquals(dates.take(2).reversed(),expiredArchives(files,"test",7,40*day))
        assertTrue(expiredArchives(files,"test",0,40*day).isEmpty())
        assertTrue(expiredArchives(files,"test",7,8*day).isEmpty())
    }
    @Test fun guardThresholdsExposeBlindSpots(){
        val home=java.nio.file.Files.createTempDirectory("guard-boundary").toFile()
        try{
            val repo=DeltaStore(dst,Journal(home),"cloud")
            val docs=(0 until 20).map{src.create("page$it.txt",false).also{it.data="before"}}
            repo.upload(src,false,emptySet(),true)
            val baseline=repo.versions()
            // Small rewrites can evade the heuristic. Legitimate batch edits can trigger it.
            docs.take(9).forEach{it.data="opaque bytes"}
            repo.upload(src,true,emptySet(),true)
            docs.take(10).forEach{it.data="ordinary format update"}
            assertThrows(IllegalStateException::class.java){repo.upload(src,true,emptySet(),true)}
            docs.forEach{it.data="before"}
            repeat(2){src.create("test$it.locked",false).data="fixture"}
            repo.upload(src,true,emptySet(),true)
            src.create("third.LOCKED",false).data="fixture"
            assertThrows(IllegalStateException::class.java){repo.upload(src,true,emptySet(),true)}
            assertEquals(baseline,repo.versions())
        }finally{home.deleteRecursively()}
    }
    @Test fun protectionAndSelection(){
        val home=java.nio.file.Files.createTempDirectory("guard").toFile()
        try{
            val repo=DeltaStore(dst,Journal(home),"cloud")
            repeat(12){src.create("n$it",false).data="original"}
            repo.upload(src,false,emptySet(),true)
            val chosen=Fake()
            Engine(false).scan(repo.source("docs/note"),chosen)
            assertEquals("docs",chosen.items.single().name)
            src.items.filter{!it.folder}.forEach{it.data="changed"}
            assertThrows(IllegalStateException::class.java){repo.upload(src,true,emptySet(),true)}
            assertEquals(1,repo.versions().size)
        }finally{home.deleteRecursively()}
    }
    @Test fun offlinePhotoReview(){
        val day=java.time.LocalDate.of(2026,12,31)
        val q=queryDay("find the photo of a receipt last Tuesday",day)
        assertEquals("receipt",q.first)
        assertEquals(day.minusDays(2),q.second)
        assertTrue(sensitiveText("Passport and photo"))
        assertTrue(sensitiveText("contact someone@example.com"))
        assertFalse(sensitiveText("Sky and clouds"))
        assertTrue(extractSummary("shop\nline\nline\nTotal 30").startsWith("Total"))
        val hash=photoHash(IntArray(72){it})
        assertTrue(similar(hash,hash xor 7))
        assertFalse(similar(hash,hash.inv()))
        assertFalse(similar(null,hash))
    }
    @Test fun ordinaryRecycleDoesNotOverwrite(){
        val home=java.nio.file.Files.createTempDirectory("ordinaryBin").toFile()
        try{
            val log=Journal(home)
            log.begin("ordinary")
            val recovery=Rollback(log){src}
            recovery.recycle("tree","docs/note")
            val directory=src.items.single()
            assertTrue(directory.items.single().name.endsWith(".previous"))
            val newer=directory.create("note",false).apply{data="new"}
            assertThrows(IOException::class.java){recovery.run(log.bin())}
            assertEquals("new",newer.data)
            newer.publish("separate")
            recovery.run(log.bin())
            assertEquals("hello",directory.items.single{it.name=="note"}.data)
            assertTrue(log.bin().isEmpty())
        }finally{home.deleteRecursively()}
    }
    @Test fun recoverSetAside(){
        val home=java.nio.file.Files.createTempDirectory("bin").toFile()
        try{
            val log=Journal(home)
            log.begin("bin-test")
            Engine(false,log=log,destination="target").scan(src,dst)
            val undo=Rollback(log){dst}
            undo.run(log.changes("bin-test"))
            assertEquals(1,log.bin().size)
            undo.run(log.bin())
            assertTrue(log.bin().isEmpty())
            assertTrue(dst.items.single().items.any{it.name=="note"&&it.data=="hello"})
        }finally{home.deleteRecursively()}
    }
    @Test fun previewDoesNotWrite() {
        val engine = Engine(true)
        engine.scan(src, dst)
        assertTrue(engine.report().contains("1 new"))
        assertTrue(dst.items.isEmpty())
    }
    @Test fun repeatAndConflict() {
        Engine(false).scan(src, dst)
        val copy = dst.items.single().items.single()
        assertEquals("hello", copy.data)
        val second = Engine(false)
        second.scan(src, dst)
        assertTrue(second.report().contains("1 matched"))
        original.data = "world"
        val third = Engine(false)
        third.scan(src, dst)
        assertTrue(third.report().contains("1 conflicts"))
        assertEquals("hello", copy.data)
        assertEquals("world", original.data)
    }
    @Test fun corruptCopyNeverPublished() {
        dst.corrupt = true
        assertThrows(IllegalStateException::class.java) { Engine(false).scan(src, dst) }
        assertTrue(dst.items.single().items.single().name.endsWith(".part"))
    }
    @Test fun interruptedCopyCanRetry() {
        var calls = 0
        assertThrows(InterruptedIOException::class.java) {
            Engine(false) { if (++calls == 5) throw InterruptedIOException() }.scan(src, dst)
        }
        assertTrue(dst.items.single().items.none { it.name == "note" })
        Engine(false).scan(src, dst)
        assertEquals("hello", dst.items.single().items.single { it.name == "note" }.data)
    }
    @Test fun disallowNestedTrees() {
        assertTrue(overlaps("primary:DCIM", "primary:dcim/photos"))
        assertTrue(overlaps("primary:", "primary:DCIM"))
        assertFalse(overlaps("primary:DCIM", "primary:DCIM2"))
    }
    @Test fun duplicatesMatchContentsAcrossFolders() {
        src.create("other", false).data = "hello"
        src.create("another", false).data = "world"
        assertEquals(listOf(listOf("docs/note", "other")), findDuplicates(src) {})
    }
    @Test fun ambiguousDestinationAbortsBeforeCopy() {
        dst.create("A", false)
        dst.create("a", false)
        assertThrows(IllegalArgumentException::class.java) { Engine(false).scan(src, dst) }
        assertEquals(2, dst.items.size)
    }
    @Test fun excludesSelectedNamesAndDetectsMassChanges() {
        repeat(10) {
            src.create("file$it",false).data = "changed"
            dst.create("file$it",false).data = "original"
        }
        val dry = Engine(true, setOf("docs"))
        dry.scan(src,dst)
        assertNotNull(dry.warning)
        assertTrue(dry.report().startsWith("0 new"))
        assertEquals(10,dst.items.size)
    }
    @Test fun suspiciousExtensions() {
        repeat(3) { src.create("image$it.locked",false) }
        val dry = Engine(true)
        dry.scan(src,dst)
        assertNotNull(dry.warning)
    }
    @Test fun snapshotRoundTrip() {
        val key = "an example passphrase".toCharArray()
        val buffer = ByteArrayOutputStream()
        val writer = Vault.Writer(buffer,key)
        writer.add("folder",null)
        writer.add("folder/file",ByteArray(310000).inputStream())
        writer.finish()
        val data = buffer.toByteArray()
        assertEquals(1,Vault.read(data.inputStream(),key,null))
        assertThrows(IOException::class.java) { Vault.read(data.copyOf(data.size - 1).inputStream(),key,null) }
    }
    @Test fun temporaryShareServesOneArchive() {
        val file = File.createTempFile("starsync-fixture", ".star")
        try {
            file.outputStream().use { out -> Vault.Writer(out,"long enough phrase".toCharArray()).finish() }
            LanLink(java.net.InetAddress.getByName("127.0.0.1"),file).use { link ->
                val url = java.net.URL(link.url())
                val task = java.util.concurrent.FutureTask { link.serve() }
                kotlin.concurrent.thread(isDaemon = true) { task.run() }
                val invalid = java.net.URL(url,"/invalid").openConnection() as java.net.HttpURLConnection
                assertEquals(404,invalid.responseCode)
                assertArrayEquals(file.readBytes(),url.readBytes())
                task.get(5,java.util.concurrent.TimeUnit.SECONDS)
                assertThrows(IOException::class.java) { url.readBytes() }
            }
        } finally { file.delete() }
    }
    @Test fun independentPairHistoryAndConflicts(){
        val state=java.util.Properties()
        fun sync(a:Fake,b:Fake)=Engine(false,baseline=state).apply{scan(a,b)}
        sync(src,dst)
        val docs=dst.items.single()
        original.data="changed"
        assertEquals(1,Engine(false,baseline=java.util.Properties()).apply{scan(src,dst)}.conflicts)
        sync(src,dst)
        val file=docs.items.single{it.name=="note"}
        assertEquals("changed",file.data)
        assertEquals("hello",docs.items.single{it.name.endsWith(".previous")}.data)
        file.data="reverse"
        sync(src,dst);sync(dst,src)
        val local=src.items.single().items.single{it.name=="note"}
        assertEquals("reverse",local.data)
        file.data="right";local.data="left"
        assertEquals(1,sync(src,dst).conflicts)
        assertEquals("right",file.data)
    }
    @Test fun journalTracksVerifiedUpdatesOnly(){
        val home=java.nio.file.Files.createTempDirectory("journal").toFile()
        try{
            val journal=Journal(home)
            val state=java.util.Properties()
            fun run(preview:Boolean)=Engine(preview,baseline=state,log=journal,destination="dest").scan(src,dst)
            run(true)
            assertTrue(journal.recent().isEmpty())
            run(false)
            assertEquals("Copied",journal.recent().single().action)
            original.data="edited"
            run(false)
            val event=journal.recent().first()
            assertTrue(event.reversible())
            assertEquals("dest",event.root)
            assertEquals(LiveSync.key("hello"),event.before)
            assertEquals(LiveSync.key("edited"),event.after)
            assertEquals("hello",dst.items.single().items.single{it.name==event.backup}.data)
        }finally{home.deleteRecursively()}
    }
    @Test fun checkpointReopensVerifiedPrefix(){
        for(valid in listOf(true,false)){
            val folder=java.nio.file.Files.createTempDirectory("resume").toFile()
            val target=Fake()
            val part=target.create(".starsync-test.part",false)
            part.data=if(valid)"he" else "xx"
            File(folder,LiveSync.key("file")).writeText(part.name)
            val input=Fake()
            input.create("file",false).data="hello"
            Engine(false,checkpointDir=folder).scan(input,target)
            assertEquals(valid,part.appended)
            assertEquals("hello",target.items.single{it.name=="file"}.data)
            assertTrue(folder.delete())
        }
    }
}
