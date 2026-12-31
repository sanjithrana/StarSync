package io.nexora.sync

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import kotlinx.coroutines.*
import java.io.ByteArrayOutputStream

@Composable
fun KitPanel(location:String,saved:Boolean,editable:Boolean,onImport:(String)->Unit)=key(location){
    val ctx=LocalContext.current
    val scope=rememberCoroutineScope()
    var dialog by remember{mutableStateOf(false)}
    var phrase by remember{mutableStateOf("")}
    var confirm by remember{mutableStateOf("")}
    var status by remember{mutableStateOf("")}
    var busy by remember{mutableStateOf(false)}
    fun handle(uri:Uri?,export:Boolean){
        if(uri==null)return
        val code=phrase.toCharArray()
        phrase="";confirm="";dialog=false;busy=true
        scope.launch{
            try{
                val result=withContext(Dispatchers.IO){
                    if(export){
                        val password=Accounts(ctx,"sealed-v1").load(LiveSync.key(location)).getString("pass").toCharArray()
                        val sealed=try{Kit.create(password,code,Uri.parse(location).remotePath())}finally{password.fill(' ')}
                        requireNotNull(ctx.contentResolver.openOutputStream(uri,"wt")).use{it.write(sealed)}
                        null
                    }else{
                        val bytes=ByteArrayOutputStream()
                        requireNotNull(ctx.contentResolver.openInputStream(uri)).use{input->
                            val buf=ByteArray(8192)
                            while(true){
                                val n=input.read(buf)
                                if(n<0)break
                                require(bytes.size()+n<=150000)
                                bytes.write(buf,0,n)
                            }
                        }
                        Kit.open(bytes.toByteArray(),code)
                    }
                }
                if(result==null)status="Kit saved. Keep the recovery phrase separately."
                else{
                    onImport(result[1])
                    status="Loaded the passphrase for "+result[0].ifEmpty{"account root"}+". Check the selected folder before saving."
                }
            }catch(e:Exception){status=e.message?:"Cannot open recovery kit"}
            finally{code.fill(' ');busy=false}
        }
    }
    val save=rememberLauncherForActivityResult(CreateDocument("application/octet-stream")){handle(it,true)}
    val load=rememberLauncherForActivityResult(OpenDocument()){handle(it,false)}
    TextButton({dialog=true},enabled=!busy&&editable){Text(if(saved)"Export recovery kit" else "Import recovery kit")}
    if(status.isNotEmpty())Text(status)
    if(dialog)AlertDialog(onDismissRequest={dialog=false;phrase="";confirm=""},title={Text("Repository recovery kit")},
        text={Column{
            Text("Protects your repository passphrase and folder hint. Keep the complete repository and account access separately.")
            OutlinedTextField(phrase,{phrase=it},label={Text("Separate recovery phrase · 12+ characters")},visualTransformation=PasswordVisualTransformation())
            if(saved)OutlinedTextField(confirm,{confirm=it},label={Text("Repeat recovery phrase")},visualTransformation=PasswordVisualTransformation())
        }},
        confirmButton={TextButton({
            if(saved)save.launch("StarSync-recovery.sskit") else load.launch(arrayOf("*/*"))
        },enabled=phrase.length>=12&&(!saved||phrase==confirm)){Text(if(saved)"Save kit" else "Open kit")}})
}

@Composable
fun SecondaryRecovery(second:String,location:String,editable:Boolean){
    val ctx=LocalContext.current
    val scope=rememberCoroutineScope()
    var state by remember{mutableStateOf("")}
    val picker=rememberLauncherForActivityResult(OpenDocumentTree()){target->
        if(target!=null)scope.launch{
            state="Restoring..."
            try{
                state=withContext(Dispatchers.IO){
                    synchronized(Backup.lock){
                        fun local(uri:Uri)=Local(ctx.contentResolver,android.provider.DocumentsContract.buildDocumentUriUsingTree(uri,treeId(uri)),treeId(uri),true)
                        val source=Uri.parse(second)
                        val dest=local(target)
                        require(!overlaps(treeId(source),treeId(target)) && dest.children().isEmpty()){"Choose a separate empty folder"}
                        val tree=DeltaStore(local(source),Journal(ctx.noBackupFilesDir),second).protectedBy(ctx,location,true).source()
                        val engine=Engine(false)
                        engine.scan(tree,dest)
                        engine.report()
                    }
                }
            }catch(e:Exception){state=e.message?:"Recovery failed"}
        }
    }
    TextButton({picker.launch(null)},enabled=editable && state!="Restoring..."){Text("Recover secondary into empty folder")}
    Text(state)
}
