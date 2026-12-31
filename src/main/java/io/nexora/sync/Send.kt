package io.nexora.sync

import android.app.Activity
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.view.WindowManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.*
import java.io.File
import java.net.Inet4Address

@Composable
fun PrivateView() {
    val activity = androidx.activity.compose.LocalActivity.current
    DisposableEffect(activity) {
        val flag = WindowManager.LayoutParams.FLAG_SECURE
        val window = activity?.window
        val keep = window != null && window.attributes.flags and flag != 0
        window?.addFlags(flag)
        onDispose { if (!keep) window?.clearFlags(flag) }
    }
}

@Composable
fun SendSnapshot(file: File) {
    val context = LocalContext.current
    var active by remember(file) { mutableStateOf(false) }
    var status by remember(file) { mutableStateOf("") }
    var code by remember(file) { mutableStateOf<Bitmap?>(null) }
    var link by remember(file) { mutableStateOf("") }
    if (active) {
        val scope = rememberCoroutineScope()
        DisposableEffect(file) {
            val holder = java.util.concurrent.atomic.AtomicReference<LanLink>()
            val task = scope.launch {
                try {
                    val cm = context.getSystemService(ConnectivityManager::class.java)
                    val network = cm.activeNetwork
                    require(cm.getNetworkCapabilities(network)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true) {
                        "Connect to a trusted Wi-Fi network."
                    }
                    val ip = cm.getLinkProperties(network)?.linkAddresses?.map { it.address }
                        ?.firstOrNull { it is Inet4Address && it.isSiteLocalAddress } ?: error("No private Wi-Fi address found.")
                    withContext(Dispatchers.IO) {
                        LanLink(ip, file).use { current ->
                            holder.set(current)
                            val url = current.url()
                            val matrix = QRCodeWriter().encode(url, BarcodeFormat.QR_CODE, 512, 512)
                            val pixels = IntArray(512 * 512) { if (matrix[it % 512, it / 512]) 0xff000000.toInt() else -1 }
                            val bitmap = Bitmap.createBitmap(pixels,512,512,Bitmap.Config.ARGB_8888)
                            withContext(Dispatchers.Main) { code = bitmap; link = url }
                            current.serve()
                        }
                    }
                    status = "Link used. Verify the snapshot on the receiving device."
                } catch (_: CancellationException) { }
                catch (e: Exception) { status = e.message ?: "Transfer stopped." }
                finally { active = false; code = null; link = "" }
            }
            val timeout = scope.launch {
                delay(300000)
                active = false
                status = "Sharing expired."
            }
            onDispose {
                task.cancel()
                timeout.cancel()
                runCatching { holder.get()?.close() }
            }
        }
    }
    Text("Trusted Wi-Fi only. Anyone with the link can download this encrypted snapshot once over HTTP. Keep the screen open. Share the passphrase separately.", style = MaterialTheme.typography.bodySmall)
    if (active) {
        code?.let { Image(it.asImageBitmap(), "One-time download link", Modifier.fillMaxWidth().height(225.dp)) }
        SelectionContainer { Text(link) }
        OutlinedButton({ active = false; status = "Sharing stopped." }) { Text("Stop sharing") }
    } else {
        OutlinedButton({ active = true; status = "" }) { Text("Share by QR for 5 minutes") }
    }
    Text(status)
}
