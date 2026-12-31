package io.nexora.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.Uri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.*
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val alias = "starsync.accounts.v1"
class Accounts(context: Context, private val space: String = "accounts") {
    private val prefs = context.getSharedPreferences(space, Context.MODE_PRIVATE)
    fun labels() = prefs.all.filterKeys { it.startsWith("label.") }
        .mapKeys { it.key.removePrefix("label.") }.mapValues { it.value.toString() }
    private fun key(): SecretKey = synchronized(Accounts::class.java) {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        store.getKey(alias, null) as? SecretKey ?: KeyGenerator.getInstance("AES", "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes("GCM").setEncryptionPaddings("NoPadding").build())
            generateKey()
        }
    }
    fun add(remote: RemoteConfig): String {
        if (remote.options.containsKey("googleAccount")) {
            require(remote.options["type"] == "drive" && !remote.options["googleAccount"].isNullOrBlank())
        } else {
        val token = try { JSONObject(remote.options.getValue("token")) } catch (_: Exception) { null }
        require(!token?.optString("access_token").isNullOrBlank()) { "Invalid OAuth token. Reconnect this account." }
        }
        val id = UUID.randomUUID().toString()
        save(id, JSONObject(remote.options), remote.label)
        return id
    }
    fun save(id: String, options: JSONObject, label: String? = null) = synchronized(Accounts::class.java) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        cipher.updateAAD((if (space == "accounts") id else "$space/$id").toByteArray())
        val encoded = Base64.encodeToString(cipher.iv + cipher.doFinal(options.toString().toByteArray()), Base64.NO_WRAP)
        val edit = prefs.edit()
        if (label != null) edit.putString("label.$id", label)
        else check(prefs.contains(id)) { "Account removed" }
        check(edit.putString(id, encoded).commit()) { "Account could not be saved." }
    }
    fun load(id: String): JSONObject {
        val data = Base64.decode(prefs.getString(id, null) ?: error("Reconnect this account."), Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, data, 0, 12))
        cipher.updateAAD((if (space == "accounts") id else "$space/$id").toByteArray())
        return JSONObject(String(cipher.doFinal(data, 12, data.size - 12), Charsets.UTF_8))
    }
    fun remove(id: String) = synchronized(Accounts::class.java) {
        prefs.edit().remove(id).remove("label.$id").commit()
    }
}

internal fun DeltaStore.protectedBy(ctx:Context,location:String,enabled:Boolean,keep:Int=0):DeltaStore{
    if(!enabled)return this
    val pass=Accounts(ctx,"sealed-v1").load(LiveSync.key(location)).getString("pass").toCharArray()
    return try{encrypted(pass,keep)}finally{pass.fill(' ')}
}
fun Uri.cloud() = scheme == "starsync"
fun Uri.remotePath() = path.orEmpty().trim('/')
fun remoteUri(id: String, path: String) = Uri.Builder().scheme("starsync").authority(id).path("/$path").build()

class Cloud(private val context: Context, private val id: String) : Closeable {
    private val accounts = Accounts(context)
    private val config = accounts.sessionConfig(context, id)
    private val process = context.startBridge()
    private val input = process.inputStream.bufferedReader()
    private val output = process.outputStream.bufferedWriter()
    private val files = mutableSetOf<File>()
    init {
        try {
            val dns = context.bridgeDns()
            call("open", "", JSONObject().put("Config", config).put("DNS", dns))
        } catch (e: Exception) { close(); throw e }
    }
    fun call(op: String, path: String, args: JSONObject = JSONObject()): JSONObject {
        output.write(args.put("Op", op).put("Path", path).toString())
        output.newLine()
        output.flush()
        val result = JSONObject(input.readLine() ?: throw IOException("Rclone stopped. Retry the job."))
        val token = result.optString("Token")
        if (token.isNotEmpty() && token != config.optString("token") && !accounts.load(id).has("googleAccount")) accounts.save(id, config.put("token", token))
        val error = result.optString("Error")
        if (error.isNotEmpty()) throw IOException(error)
        return result
    }
    fun ensureSpace(bytes: Long) {
        if (bytes > 0 && bytes > context.cacheDir.usableSpace) throw IOException("Insufficient device space for this cloud file.")
    }
    private fun checkpoint(path:String):File {
        val dir=File(context.noBackupFilesDir,"transfers").apply{mkdirs()}
        return File(dir,LiveSync.key("$id|$path"))
    }
    // Serialize identical checkpoints even when different screens own separate bridges.
    private companion object { val stripes=Array(32){Any()} }
    private fun stripe(path:String)=stripes[(id+path).hashCode() and 31]
    fun fetch(path:String,size:Long):File = synchronized(stripe(path)) {
        val state=checkpoint("get:$path")
        val file=File(state.path+".part")
        ensureSpace(size-file.length())
        call("get",path,JSONObject().put("File",file.path).put("State",state.path))
        val result=temp()
        if(!file.renameTo(result)){
            file.copyTo(result,true)
            file.delete()
        }
        state.delete()
        return result
    }
    fun upload(path:String,file:File) = synchronized(stripe(path)) {
        call("put",path,JSONObject().put("File",file.path).put("State",checkpoint("put:$path").path))
    }
    fun temp() = File.createTempFile("starsync-", ".cache", context.cacheDir).also { files.add(it) }
    fun discard(file: File) { if (file.delete()) files.remove(file) }
    fun stop() { process.destroyForcibly() }
    override fun close() {
        stop()
        files.forEach { it.delete() }
        runCatching { output.close() }
        runCatching { input.close() }
    }
}

class RemoteEntry(private val cloud: Cloud, var path: String, override val folder: Boolean = true,
                  val size: Long = -1) : Entry {
    override val storedBytes get()=size
    override val cloudFolder get()=folder
    override val name get() = path.substringAfterLast('/')
    private fun child(name: String) = if (path.isEmpty()) name else "$path/$name"
    override fun children(): List<RemoteEntry> {
        val list = cloud.call("list", path).getJSONArray("Items")
        return List(list.length()) {
            val item = list.getJSONObject(it)
            RemoteEntry(cloud, child(item.getString("Name")), item.getBoolean("Folder"), item.getLong("Size"))
        }
    }
    override fun create(name: String, directory: Boolean): Entry {
        val dest = child(name)
        if (directory) cloud.call("mkdir", dest)
        return RemoteEntry(cloud, dest, directory)
    }
    override fun read(): InputStream {
        val file=cloud.fetch(path,size)
        return object : FileInputStream(file) {
            override fun close() { super.close(); cloud.discard(file) }
        }
    }
    private var finalName:String?=null
    override fun prepare(destination:String){finalName=destination}
    private var staged: File? = null
    override fun write(): OutputStream = cloud.temp().also { staged = it }.outputStream()
    override fun finishWrite() {
        val file = requireNotNull(staged)
        val folderPath=path.dropLast(name.length)
        if(finalName!=null) path=folderPath+".starsync-"+LiveSync.key(finalName+"|"+TeamClient.hashFile(file))+".part"
        cloud.upload(path,file)
        cloud.discard(file)
    }
    override fun expire(expected:String){
        cloud.call("expire",path,JSONObject().put("Expected",expected))
    }
    override fun shelve(name:String,expected:String){
        val dest=path.dropLast(this.name.length)+name
        cloud.call("shelve",path,JSONObject().put("To",dest).put("Expected",expected))
        path=dest
    }
    override fun restoreHeld(name:String,expected:String){
        require(this.name.startsWith(".starsync-") && this.name.endsWith(".previous"))
        val tmp=RemoteEntry(cloud,path.dropLast(this.name.length)+".starsync-"+UUID.randomUUID()+".part",false)
        read().use{input->tmp.write().use{input.copyTo(it)}}
        tmp.finishWrite()
        check(tmp.read().use{TeamClient.hashStream(it)}==expected){"Restored bytes changed"}
        tmp.publish(name)
    }
    override fun publish(name: String) {
        val dest = path.dropLast(this.name.length) + name
        cloud.call("publish", path, JSONObject().put("To", dest))
    }
}



