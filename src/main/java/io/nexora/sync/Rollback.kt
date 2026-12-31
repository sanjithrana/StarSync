package io.nexora.sync

import java.io.IOException
import java.util.UUID

/** Preflight the full job, then apply inverse file operations newest first. */
internal class Rollback(private val log:Journal,private val unlock:(DeltaStore,String)->DeltaStore={_,_->error("Unlock encrypted repository first")},private val root:(String)->Entry){
    private fun sha(entry:Entry)=entry.read().use{TeamClient.hashStream(it)}
    fun recycle(location:String,path:String,expected:String?=null){
        val parts=path.split('/')
        require(parts.none{it.isBlank()||it=="."||it==".."||it.startsWith(".starsync-")||it in setOf(DeltaStore.FOLDER,DeltaStore.SEALED)})
        var folder=root(location)
        for(part in parts.dropLast(1))folder=folder.children().single{it.folder&&it.name==part}
        val item=folder.children().single{!it.folder&&it.name==parts.last()}
        val hash=sha(item)
        check(expected==null||expected==hash){"Destination changed"}
        val held=".starsync-"+UUID.randomUUID()+".previous"
        // Record the recovery location before the rename. A failed move leaves the original in place.
        log.add("Set aside",location,path,hash,null,held)
        item.shelve(held,hash)
        check(sha(item)==hash){"Contents changed. Inspect $held before recovery."}
    }
    private fun prepare(row:Journal.Row):()->Unit{
        val base=root(row.root)
        if(row.action=="Snapshot"){
            val store=DeltaStore(base,log,row.root)
            return (if(row.path==DeltaStore.SEALED)unlock(store,row.root) else store).prepareRollback(row)
        }
        require(row.reversible()||row.created()||row.action=="Set aside")
        val parts=row.path.split('/')
        require(parts.none{it.isBlank()||it=="."||it==".."})
        var folder=base
        for(part in parts.dropLast(1))folder=folder.children().single{it.name==part && it.folder}
        val name=parts.last()
        val entries=folder.children()
        if(row.action=="Set aside"){
            require(row.backup.matches(Regex("[.]starsync-[0-9a-f-]+[.]previous")))
            val held=entries.single{!it.folder&&it.name==row.backup}
            check(sha(held)==row.before){"Stored copy changed"}
            return {
                check(folder.children().none{it.name.equals(name,true)}){"Destination already exists"}
                val temp=folder.create(".starsync-"+UUID.randomUUID()+".part",false)
                temp.prepare(name)
                held.read().use{input->temp.write().use{input.copyTo(it)}}
                temp.finishWrite()
                check(sha(temp)==row.before && folder.children().none{it.name.equals(name,true)})
                temp.publish(name)
                log.add("Recovered copy",row.root,row.path,null,row.before,row.backup)
            }
        }
        if(row.intent.isNotEmpty()){
            require(row.intent.matches(Regex("[.]starsync-[0-9a-f-]+[.]previous")))
            val parked=entries.singleOrNull{!it.folder && it.name==row.intent}
            if(parked!=null){
                check(sha(parked)==row.after){"Recovery copy changed"}
                val now=entries.filter{it.name.equals(name,true)}
                if(row.created()){
                    check(now.isEmpty()){"A new file occupies the original path"}
                    return {log.add("Set aside",row.root,row.path,row.after,null,row.intent)}
                }
                val old=entries.singleOrNull{!it.folder && it.name==row.backup}
                if(now.isEmpty()){
                    check(old!=null && sha(old)==row.before){"Recovery source changed"}
                    return {
                        check(folder.children().none{it.name.equals(name,true)} && sha(old)==row.before && sha(parked)==row.after)
                        old.restoreHeld(name,row.before)
                        log.add("Restored",row.root,row.path,row.after,row.before,row.intent)
                    }
                }
                check(now.size==1 && now.single().name==name && sha(now.single())==row.before){"Unexpected destination after interruption"}
                return {log.add("Restored",row.root,row.path,row.after,row.before,row.intent)}
            }
        }
        val file=entries.singleOrNull{it.name==name && !it.folder}?:error("Missing or ambiguous: ${row.path}")
        val old=if(row.reversible()){
            require(row.backup.matches(Regex("[.]starsync-[0-9a-f-]+[.]previous")))
            entries.singleOrNull{it.name==row.backup && !it.folder}?:error("No previous copy: ${row.path}")
        }else null
        fun checkState(){
            check(sha(file)==row.after && (old==null || sha(old)==row.before)){"File changed: ${row.path}"}
        }
        checkState()
        return {
            checkState()
            val keep=".starsync-${UUID.randomUUID()}.previous"
            log.intent(row,keep)
            file.shelve(keep,row.after)
            if(old!=null){
                try{
                    check(sha(file)==row.after && sha(old)==row.before)
                    check(folder.children().none{it.name.equals(name,true)})
                    old.restoreHeld(name,row.before)
                }catch(e:Exception){
                    if(folder.children().none{it.name.equals(name,true)})file.restoreHeld(name,row.after)
                    throw e
                }
                log.add("Restored",row.root,row.path,row.after,row.before,keep)
            }else{
                check(sha(file)==row.after){"Moved file changed. Inspect $keep"}
                log.add("Set aside",row.root,row.path,row.after,null,keep)
            }
        }
    }
    fun run(rows:List<Journal.Row>):Int{
        require(rows.isNotEmpty()){"This job has no remaining file changes."}
        val steps=rows.map{prepare(it)}
        val job=rows.first().job
        if(rows.size>1){
            require(job.isNotEmpty() && rows.all{it.job==job})
            log.batch(job,true)
        }
        log.begin(UUID.randomUUID().toString())
        var done=0
        try{
            for((i,step) in steps.withIndex()){
                step()
                log.completed(rows[i])
                done++
            }
        }catch(e:Exception){throw IOException("Completed $done of ${steps.size}. Inspect the journal before retrying. ${e.message}",e)}
        if(job.isNotEmpty() && log.changes(job).isEmpty())log.batch(job,false)
        return done
    }
}
