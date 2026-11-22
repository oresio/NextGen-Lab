package app.nextgen.lab

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Environment
import androidx.core.content.FileProvider\nimport androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class AppUpdate(val version: String, val versionCode: Int, val apkUrl: String, val sha256: String, val notes: String)

object UpdateRepository {
    private const val MANIFEST_URL = "https://nextgen-lab.oresio.workers.dev/manifest.json"
    private const val DOWNLOAD_BASE = "https://nextgen-lab.oresio.workers.dev/"

    suspend fun check(currentVersionCode: Int): AppUpdate? = withContext(Dispatchers.IO) {
        val connection = URL(MANIFEST_URL).openConnection() as HttpURLConnection
        connection.connectTimeout = 12000
        connection.readTimeout = 15000
        connection.setRequestProperty("Cache-Control", "no-cache")
        try {
            if (connection.responseCode !in 200..299) throw IllegalStateException("Não foi possível consultar as atualizações (${connection.responseCode}).")
            val json = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            if (json.optString("packageName") != "app.nextgen.lab") throw IllegalStateException("Manifesto de atualização inválido.")
            val code = json.optInt("versionCode")
            val path = json.optString("apkPath")
            if (code <= currentVersionCode) return@withContext null
            if (!path.matches(Regex("releases/NextGen_Lab_[0-9]+\\.[0-9]+\\.[0-9]+\\.apk"))) throw IllegalStateException("O endereço do APK no manifesto é inválido.")
            val digest = json.optString("sha256")
            if (!digest.matches(Regex("[a-fA-F0-9]{64}"))) throw IllegalStateException("O checksum da atualização é inválido.")
            AppUpdate(json.optString("version"), code, DOWNLOAD_BASE + path, digest.lowercase(), json.optString("releaseNotes"))
        } finally { connection.disconnect() }
    }

    fun downloadAndInstall(context: Context, update: AppUpdate, onStatus: (String) -> Unit) {
        val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val filename = "NextGen_Lab_${update.version}.apk"
        val request = DownloadManager.Request(Uri.parse(update.apkUrl))
            .setTitle("NextGen Lab ${update.version}")
            .setDescription("A transferir atualização…")
            .setMimeType("application/vnd.android.package-archive")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, filename)
        val id = manager.enqueue(request)
        onStatus("Transferência iniciada. Aguarda a notificação de conclusão.")
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L) != id) return
                try {
                    manager.query(DownloadManager.Query().setFilterById(id)).use { cursor ->
                        if (!cursor.moveToFirst() || cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)) != DownloadManager.STATUS_SUCCESSFUL) {
                            onStatus("A transferência falhou. Podes tentar novamente.")
                            return
                        }
                    }
                    val file = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), filename)
                    if (!sha256(file).equals(update.sha256, true)) {
                        file.delete()
                        onStatus("A verificação de segurança falhou. O APK foi eliminado.")
                        return
                    }
                    val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
                    val install = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    context.startActivity(install)
                    onStatus("Transferência verificada. Confirma a instalação no Android.")
                } catch (e: Exception) { onStatus(e.message ?: "Não foi possível iniciar a instalação.") }
                finally { try { context.unregisterReceiver(this) } catch (_: Exception) {} }
            }
        }
        ContextCompat.registerReceiver(context, receiver, IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE), ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(8192)
            while (true) { val count = input.read(buffer); if (count < 0) break; digest.update(buffer, 0, count) }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
