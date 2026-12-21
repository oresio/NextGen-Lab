package com.rflex.iptv.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rflex.iptv.data.XtreamAccount
import com.rflex.iptv.ui.home.RflexMainTab
import com.rflex.iptv.ui.theme.RflexBrandLogo
import com.rflex.iptv.ui.theme.RflexDeepNavy

private enum class SettingsSection(val label: String, val icon: ImageVector) {
    CONTA("Conta Xtream", Icons.Rounded.Person),
    REPRODUCAO("Reprodução e Media3", Icons.Rounded.PlayCircle),
    CACHE("Cache e Metadados", Icons.Rounded.Storage),
    SOBRE("Sobre a App", Icons.Rounded.Info)
}

@Composable
fun RflexSettingsScreen(
    account: XtreamAccount,
    onRefreshPlaylist: () -> Unit,
    onSwitchAccount: () -> Unit,
    onLogout: () -> Unit,
    onClearCache: () -> Unit,
    onSelectTab: (RflexMainTab) -> Unit,
    onOpenSearch: () -> Unit,
    onBack: () -> Unit
) {
    var activeSection by remember { mutableStateOf(SettingsSection.CONTA) }
    var autoPlayTrailers by remember { mutableStateOf(true) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    val firstCategoryFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { firstCategoryFocus.requestFocus() } }
    BackHandler { onBack() }

    Column(Modifier.fillMaxSize().background(RflexDeepNavy).padding(horizontal = 48.dp, vertical = 22.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            RflexBrandLogo()
            Row(Modifier.background(Color(0x800E1B2E), CircleShape).border(1.dp, Color(0x4D38BDF8), CircleShape).padding(horizontal = 8.dp, vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                RflexMainTab.values().forEach { tab ->
                    var focused by remember { mutableStateOf(false) }
                    Surface(onClick = { onSelectTab(tab) }, color = if (focused) Color(0xFF00B4FF) else Color.Transparent, shape = CircleShape,
                        modifier = Modifier.height(38.dp).onFocusChanged { focused = it.isFocused }.focusable()) {
                        Row(Modifier.padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(tab.icon, null, tint = Color.White, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
                            Text(tab.label, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SettingsCircleBtn(Icons.Rounded.Search, false, onOpenSearch)
                SettingsCircleBtn(Icons.Rounded.Person, true) {}
            }
        }
        Spacer(Modifier.height(24.dp))
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Column(Modifier.width(280.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SettingsSection.values().forEachIndexed { index, section ->
                    var focused by remember { mutableStateOf(false) }
                    val selected = activeSection == section
                    val focusModifier = if (index == 0) Modifier.focusRequester(firstCategoryFocus) else Modifier
                    Surface(onClick = { activeSection = section; statusMessage = null },
                        color = if (focused) Color(0xFF00B4FF) else if (selected) Color(0xFF0077FF) else Color(0x660E1B2E),
                        shape = RoundedCornerShape(14.dp),
                        modifier = focusModifier.fillMaxWidth().onFocusChanged { focused = it.isFocused; if (it.isFocused) activeSection = section }.focusable()
                            .border(if (focused) 2.dp else 1.dp, if (focused) Color(0xFF00E5FF) else Color(0x26FFFFFF), RoundedCornerShape(14.dp))) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(section.icon, null, tint = Color.White, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(12.dp))
                            Text(section.label, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(20.dp)).background(Color(0x800E1B2E))
                .border(1.dp, Color(0x4D38BDF8), RoundedCornerShape(20.dp)).padding(28.dp),
                verticalArrangement = Arrangement.SpaceBetween) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(activeSection.label.uppercase(), color = Color(0xFF00E5FF), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    HorizontalDivider(color = Color(0x26FFFFFF))
                    when (activeSection) {
                        SettingsSection.CONTA -> {
                            SettingsInfoRow("Lista Ativa", account.listName.ifBlank { "Principal" })
                            SettingsInfoRow("Servidor", account.server)
                            SettingsInfoRow("Utilizador", account.username)
                            SettingsInfoRow("Estado", "● Conectado", Color(0xFF00E5FF))
                        }
                        SettingsSection.REPRODUCAO -> {
                            SettingsInfoRow("Motor de Vídeo", "AndroidX Media3 1.6.1 (ExoPlayer)")
                            SettingsActionPill("Trailers no Banner: ${if (autoPlayTrailers) "Ativado (5s)" else "Desativado"}") { autoPlayTrailers = !autoPlayTrailers }
                        }
                        SettingsSection.CACHE -> {
                            SettingsInfoRow("Metadados", "TMDB & OMDb Cache Local")
                            SettingsActionPill("Limpar Cache de Imagens e Metadados") {
                                onClearCache()
                                statusMessage = "Pedido de limpeza de cache executado."
                            }
                        }
                        SettingsSection.SOBRE -> {
                            SettingsInfoRow("Aplicação", "Rflex IPTV")
                            SettingsInfoRow("Compatibilidade", "Android TV • Google TV • Fire OS 8 (API 23+)")
                        }
                    }
                    statusMessage?.let { Text(it, color = Color(0xFF00E5FF), fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
                }
                if (activeSection == SettingsSection.CONTA) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        SettingsActionPill("Atualizar Lista", true) { onRefreshPlaylist(); statusMessage = "A atualizar catálogo e canais..." }
                        SettingsActionPill("Trocar Conta") { onSwitchAccount() }
                        SettingsActionPill("Sair", isDanger = true) { onLogout() }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsInfoRow(label: String, value: String, valueColor: Color = Color.White) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = Color(0xFF94A3B8), fontSize = 15.sp)
        Text(value, color = valueColor, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun SettingsActionPill(text: String, isPrimary: Boolean = false, isDanger: Boolean = false, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val bg = when {
        focused && isDanger -> Color(0xFFDC2626)
        focused -> Color(0xFF00B4FF)
        isDanger -> Color(0x33EF4444)
        isPrimary -> Color(0xFF0077FF)
        else -> Color(0x660E1B2E)
    }
    Surface(onClick = onClick, color = bg, shape = CircleShape,
        modifier = Modifier.height(42.dp).onFocusChanged { focused = it.isFocused }.focusable()
            .border(if (focused) 2.dp else 1.dp, if (focused) Color(0xFF00E5FF) else if (isDanger) Color(0x66EF4444) else Color(0x4D38BDF8), CircleShape)) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 20.dp)) {
            Text(text, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun SettingsCircleBtn(icon: ImageVector, isActive: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Surface(onClick = onClick, color = if (focused || isActive) Color(0xFF0077FF) else Color(0x800E1B2E), shape = CircleShape,
        modifier = Modifier.size(44.dp).onFocusChanged { focused = it.isFocused }.focusable()
            .border(1.5.dp, if (focused || isActive) Color(0xFF00E5FF) else Color(0x4D38BDF8), CircleShape)) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, null, tint = Color.White, modifier = Modifier.size(20.dp)) }
    }
}
