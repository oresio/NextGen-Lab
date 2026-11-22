package app.nextgen.lab

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch

private val XGreen = Color(0xFF39FF14)
private val XWhite = Color(0xFFF4F6F4)
private val XMuted = Color(0xFF9AA39A)
private val XPanel = Color(0xFF151915)

@Composable
fun XtreamSettingsPage(onConnected: (XtreamSource) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("Minha lista") }
    var server by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var epg by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Introduz os dados Xtream Codes para ligar a tua lista.") }
    var busy by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(PlaylistRepository.saved(context)) }
    var selectedId by remember { mutableStateOf("") }
    val scroll = rememberScrollState()

    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(bottom = 24.dp)) {
        Text("Fontes Xtream Codes", color = XWhite, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Text("A ligação é guardada localmente neste equipamento.", color = XMuted, fontSize = 13.sp)
        Spacer(Modifier.height(18.dp))
        FormField("Nome da lista", name, { name = it })
        FormField("Endereço do servidor", server, { server = it }, hint = "https://servidor:porta")
        FormField("Utilizador", username, { username = it })
        FormField("Palavra-passe", password, { password = it }, secret = true)
        FormField("URL EPG XMLTV (opcional)", epg, { epg = it }, hint = "https://.../xmltv.php")
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FocusAction("Testar e guardar", enabled = !busy && server.isNotBlank() && username.isNotBlank() && password.isNotBlank()) {
                scope.launch {
                    busy = true
                    status = "A testar ligação Xtream Codes…"
                    val source = XtreamSource(java.util.UUID.randomUUID().toString(), name.ifBlank { "Minha lista" }, server.trim().trimEnd('/'), username.trim(), password, epg.trim())
                    try {
                        PlaylistRepository.testConnection(source)
                        PlaylistRepository.save(context, source)
                        saved = PlaylistRepository.saved(context)
                        selectedId = source.id
                        status = "Ligação validada. A carregar catálogo…"
                        onConnected(source)
                    } catch (e: Exception) { status = e.message ?: "Não foi possível ligar ao servidor." }
                    finally { busy = false }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(status, color = if (status.startsWith("Ligação validada")) XGreen else XMuted, fontSize = 13.sp)
        if (saved.isNotEmpty()) {
            Spacer(Modifier.height(24.dp))
            Text("Listas guardadas", color = XWhite, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            saved.forEach { source ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).background(XPanel, RoundedCornerShape(8.dp)).border(1.dp, if (selectedId == source.id) XGreen else Color(0xFF303830), RoundedCornerShape(8.dp)).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(source.name, color = XWhite, fontWeight = FontWeight.Bold)
                        Text(source.serverUrl, color = XMuted, fontSize = 11.sp)
                    }
                    FocusAction("Ligar", enabled = !busy) {
                        scope.launch {
                            busy = true
                            status = "A validar ${source.name}…"
                            try { PlaylistRepository.testConnection(source); selectedId = source.id; status = "Ligação validada."; onConnected(source) }
                            catch (e: Exception) { status = e.message ?: "Erro de ligação." }
                            finally { busy = false }
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    FocusAction("Apagar", enabled = !busy) { PlaylistRepository.remove(context, source.id); saved = PlaylistRepository.saved(context); if (selectedId == source.id) selectedId = "" }
                }
            }
        }
    }
}

@Composable
private fun FormField(label: String, value: String, onValue: (String) -> Unit, hint: String = "", secret: Boolean = false) {
    Column(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
        Text(label, color = XWhite, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(5.dp))
        BasicTextField(value = value, onValueChange = onValue, singleLine = true,
            visualTransformation = if (secret) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
            modifier = Modifier.fillMaxWidth().background(XPanel, RoundedCornerShape(7.dp)).border(1.dp, Color(0xFF303830), RoundedCornerShape(7.dp)).padding(horizontal = 12.dp, vertical = 13.dp),
            textStyle = TextStyle(color = XWhite, fontSize = 15.sp),
            decorationBox = { inner -> Box { if (value.isEmpty() && hint.isNotEmpty()) Text(hint, color = XMuted); inner() } })
    }
}

@Composable
private fun FocusAction(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(Modifier.background(if (focused) XGreen else Color(0xFF263026), RoundedCornerShape(7.dp))
        .onFocusChanged { focused = it.isFocused }.focusable().clickable(enabled = enabled, onClick = onClick)
        .padding(horizontal = 13.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
        Text(label, color = if (focused) Color.Black else if (enabled) XWhite else XMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}
