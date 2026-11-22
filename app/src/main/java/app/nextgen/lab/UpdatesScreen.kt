package app.nextgen.lab

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

@Composable
fun UpdatesScreen(initialUpdate: AppUpdate?, initialStatus: String, onUpdateFound: (AppUpdate?) -> Unit, onStatus: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var update by remember { mutableStateOf(initialUpdate) }
    var status by remember { mutableStateOf(initialStatus) }
    var checking by remember { mutableStateOf(false) }
    fun checkUpdates() {
        scope.launch {
            checking = true
            status = "A verificar a versão mais recente…"
            try {
                val info = context.packageManager.getPackageInfo(context.packageName, 0)
                @Suppress("DEPRECATION")\n                val code = if (android.os.Build.VERSION.SDK_INT >= 28) info.longVersionCode.toInt() else info.versionCode
                update = UpdateRepository.check(code)
                onUpdateFound(update)
                status = if (update == null) "A aplicação já está atualizada." else "Está disponível a versão ${update?.version}."
            } catch (e: Exception) { status = e.message ?: "Não foi possível verificar atualizações." }
            finally { checking = false; onStatus(status) }
        }
    }
    Column(Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Atualizações", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Text("As versões são verificadas diretamente no servidor NextGen Lab. Não precisas de copiar APKs por FTP ou SMB.", color = Color(0xFF9AA39A), fontSize = 13.sp)
        Text(status, color = Color(0xFF39FF14), fontSize = 14.sp)
        if (update != null) {
            Column(Modifier.fillMaxWidth().background(Color(0xFF151915), RoundedCornerShape(9.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("NextGen Lab ${update?.version}", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                if (update?.notes?.isNotBlank() == true) Text(update!!.notes, color = Color(0xFF9AA39A), fontSize = 12.sp)
                UpdateAction("Transferir e instalar", enabled = !checking) {
                    update?.let { UpdateRepository.downloadAndInstall(context, it) { message -> status = message; onStatus(message) } }
                }
            }
        }
        UpdateAction(if (checking) "A verificar…" else "Procurar atualizações", enabled = !checking, onClick = { checkUpdates() })
    }
}

@Composable
private fun UpdateAction(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(Modifier.background(if (focused) Color(0xFF39FF14) else Color(0xFF263026), RoundedCornerShape(7.dp))
        .onFocusChanged { focused = it.isFocused }.focusable().clickable(enabled = enabled, onClick = onClick)
        .padding(horizontal = 16.dp, vertical = 12.dp), contentAlignment = Alignment.Center) {
        Text(label, color = if (focused) Color.Black else Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    }
}
