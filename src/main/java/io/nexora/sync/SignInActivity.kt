package io.nexora.sync

import android.accounts.Account
import android.accounts.AccountManager
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Tasks
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URL
import java.util.concurrent.TimeUnit
import javax.net.ssl.HttpsURLConnection

private const val DRIVE_SCOPE = "https://www.googleapis.com/auth/drive"

private fun googleRequest(email: String) = AuthorizationRequest.builder()
    .setAccount(Account(email, "com.google"))
    .setRequestedScopes(listOf(Scope(DRIVE_SCOPE))).build()

private fun googleToken(result: AuthorizationResult): String {
    val token = result.accessToken
    check(!result.hasResolution() && !token.isNullOrBlank() && DRIVE_SCOPE in result.grantedScopes) {
        "Google Drive needs file access. Sign in again to grant permission."
    }
    return JSONObject().put("access_token", token).put("token_type", "Bearer").toString()
}

// Google Play services manages account selection and token renewal. Never pass
// a Google refresh token to the Rclone desktop OAuth client.
fun Accounts.sessionConfig(context: Context, id: String): JSONObject {
    val config = load(id)
    if (config.has("googleAccount")) {
        val email = config.getString("googleAccount")
        val result = try {
            Tasks.await(Identity.getAuthorizationClient(context).authorize(googleRequest(email)), 45, TimeUnit.SECONDS)
        } catch (_: Exception) { error("Google Drive authorization failed. Check connectivity and reconnect.") }
        config.put("token", googleToken(result))
        config.remove("googleAccount")
    }
    return config
}

fun Context.bridgeDns(): JSONArray {
    val manager = getSystemService(ConnectivityManager::class.java)
    return JSONArray(manager.getLinkProperties(manager.activeNetwork)?.dnsServers.orEmpty().map { it.hostAddress })
}

fun Context.startBridge(): Process = ProcessBuilder(File(applicationInfo.nativeLibraryDir, "libstarsync.so").path)
    .directory(cacheDir).redirectError(ProcessBuilder.Redirect.to(File("/dev/null"))).start()

class SignInActivity : ComponentActivity() {
    private val provider by lazy { intent.getStringExtra("provider").orEmpty() }
    private val work = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var account = ""
    @Volatile private var bridge: Process? = null
    private var message by mutableStateOf("Opening sign-in…")
    private var failed by mutableStateOf(false)

    private fun fail(reason: String) {
        if (isFinishing || isDestroyed) return
        message = reason
        failed = true
    }

    private fun save(remote: RemoteConfig) {
        work.launch {
            message = "Saving account…"
            try {
                val id = withContext(Dispatchers.IO) { Accounts(applicationContext).add(remote) }
                setResult(Activity.RESULT_OK, Intent().putExtra("account", id))
                finish()
            } catch (_: Exception) { fail("Could not save the account on this device.") }
        }
    }

    private fun googleError(e: Exception) {
        val code = (e as? ApiException)?.statusCode
        fail(when (code) {
            10 -> "Google does not recognize this build. Check its Android OAuth package and signing certificate in Google Cloud."
            12501, 16 -> "Google sign-in cancelled."
            else -> "Google Drive authorization failed${code?.let { " ($it)" }.orEmpty()}. Check Google Play services, OAuth registration and Drive access."
        })
    }

    private val consent = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { event ->
        if (event.resultCode != Activity.RESULT_OK) finish()
        else try {
            acceptGoogle(Identity.getAuthorizationClient(this).getAuthorizationResultFromIntent(event.data))
        } catch (e: Exception) { googleError(e) }
    }

    private fun acceptGoogle(result: AuthorizationResult) {
        try {
            if (result.hasResolution()) {
                consent.launch(IntentSenderRequest.Builder(requireNotNull(result.pendingIntent)).build())
            } else {
                googleToken(result)
                require(account.isNotBlank())
                save(RemoteConfig(account, mapOf("type" to "drive", "googleAccount" to account, "scope" to "drive")))
            }
        } catch (e: Exception) { googleError(e) }
    }

    private val picker = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { event ->
        account = event.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME).orEmpty()
        if (event.resultCode != Activity.RESULT_OK || account.isBlank()) finish()
        else {
            message = "Waiting for Google Drive access…"
            Identity.getAuthorizationClient(this).authorize(googleRequest(account))
                .addOnSuccessListener { if (!isFinishing && !isDestroyed) acceptGoogle(it) }
                .addOnFailureListener { googleError(it) }
        }
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.safeDrawingPadding().padding(28.dp), verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(providers[provider].orEmpty(), style = MaterialTheme.typography.headlineMedium)
                        Spacer(Modifier.height(18.dp))
                        if (!failed) CircularProgressIndicator()
                        Text(message, Modifier.padding(vertical = 20.dp))
                        OutlinedButton({ finish() }) { Text(if (failed) "Close" else "Cancel") }
                    }
                }
            }
        }
        if (state != null) { fail("Sign-in was interrupted. Close this screen and try again."); return }
        when (provider) {
            "drive" -> try {
                picker.launch(AccountManager.newChooseAccountIntent(null, null, arrayOf("com.google"),
                    "Choose an account for StarSync", null, null, null))
            } catch (e: Exception) { googleError(e) }
            "dropbox", "onedrive" -> work.launch {
                try {
                    val remote = withContext(Dispatchers.IO) { authorizeBrowser() }
                    save(remote)
                } catch (_: CancellationException) { }
                catch (_: Exception) { fail("Sign-in was cancelled, timed out or could not connect. Retry with a browser and an available cloud account.") }
            }
            else -> finish()
        }
    }

    private suspend fun authorizeBrowser(): RemoteConfig {
        val process = startBridge()
        bridge = process
        try {
            currentCoroutineContext().ensureActive()
            val request = JSONObject().put("Op", "authorize").put("DNS", bridgeDns())
                .put("Config", JSONObject().put("type", provider))
            process.outputStream.bufferedWriter().use { it.write(request.toString()); it.newLine() }
            val input = process.inputStream.bufferedReader()
            val link = Uri.parse(JSONObject(input.readLine() ?: error("Bridge stopped")).getString("URL"))
            val host = if (provider == "dropbox") "www.dropbox.com" else "login.microsoftonline.com"
            require(link.scheme == "https" && link.authority == host)
            withContext(Dispatchers.Main) {
                message = "Approve Rclone access in your browser, then return to StarSync. This request expires in five minutes."
                startActivity(Intent(Intent.ACTION_VIEW, link).addCategory(Intent.CATEGORY_BROWSABLE))
            }
            val token = JSONObject(input.readLine() ?: error("Bridge stopped")).getString("Token")
            val access = JSONObject(token).getString("access_token")
            currentCoroutineContext().ensureActive()
            val config = mutableMapOf("type" to provider, "token" to token)
            val name = if (provider == "onedrive") {
                val drive = profile("https://graph.microsoft.com/v1.0/me/drive?%24select=id,driveType,owner", access, false)
                config["drive_id"] = drive.getString("id")
                config["drive_type"] = drive.getString("driveType")
                drive.optJSONObject("owner")?.optJSONObject("user")?.optString("displayName")
            } else {
                runCatching { profile("https://api.dropboxapi.com/2/users/get_current_account", access, true)
                    .optJSONObject("name")?.optString("display_name") }.getOrNull()
            }
            return RemoteConfig(name?.takeIf { it.isNotBlank() } ?: "Account ${System.currentTimeMillis() % 10000}", config)
        } finally {
            process.destroyForcibly()
            bridge = null
        }
    }

    private fun profile(endpoint: String, token: String, post: Boolean): JSONObject {
        val conn = URL(endpoint).openConnection() as HttpsURLConnection
        try {
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 15000
            conn.readTimeout = 20000
            conn.setRequestProperty("Authorization", "Bearer $token")
            if (post) {
                conn.requestMethod = "POST"
                conn.setRequestProperty("Content-Type", "application/json")
                conn.doOutput = true
                conn.outputStream.use { it.write("null".toByteArray()) }
            }
            check(conn.responseCode == 200)
            return conn.inputStream.bufferedReader().use { JSONObject(it.readText()) }
        } finally { conn.disconnect() }
    }

    override fun onDestroy() {
        work.cancel()
        bridge?.destroyForcibly()
        super.onDestroy()
    }
}
