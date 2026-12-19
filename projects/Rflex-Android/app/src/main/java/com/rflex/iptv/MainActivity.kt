package com.rflex.iptv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

private val Night = Color(0xFF061521)
private val Panel = Color(0xD91B3040)
private val Panel2 = Color(0xB9273D4D)
private val Cyan = Color(0xFF19D8F5)
private val Blue = Color(0xFF087CF0)
private val Muted = Color(0xFFA8BBC8)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(6, 21, 33)
        window.navigationBarColor = android.graphics.Color.rgb(6, 21, 33)
        setContent { RflexApp() }
    }
}

@Composable
private fun RflexApp() {
    var page by remember { mutableStateOf("Início") }
    MaterialTheme {
        Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF071521), Color(0xFF09283A), Night)))) {
            Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 12.dp)) {
                Header(page) { page = it }
                Spacer(Modifier.height(18.dp))
                when (page) {
                    "TV" -> TvScreen()
                    "Filmes" -> CatalogScreen("Filmes Populares", listOf("The Batman", "Oppenheimer", "Dune: Parte Dois", "Blade Runner 2049", "Interstellar", "Matrix"))
                    "Séries" -> CatalogScreen("Séries em Alta", listOf("The Last of Us", "House of the Dragon", "Shogun", "Stranger Things", "The Boys", "Fallout"))
                    "Pesquisar" -> SearchScreen()
                    "Perfil" -> SettingsScreen()
                    "Adicionar lista" -> AddListScreen()
                    else -> HomeScreen()
                }
            }
        }
    }
}

@Composable
private fun Header(selected: String, onSelect: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(62.dp)
            .background(Brush.horizontalGradient(listOf(Color(0xE8172B3A), Color(0xC90B1C2A))), RoundedCornerShape(28.dp))
            .border(1.dp, Color(0x664A8298), RoundedCornerShape(28.dp))
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("▶", color = Cyan, fontSize = 31.sp, fontWeight = FontWeight.Black)
        Spacer(Modifier.width(8.dp))
        Text("Rflex ", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
        Text("IPTV", color = Cyan, fontSize = 25.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(34.dp))
        listOf("Início", "TV", "Filmes", "Séries").forEach { item -> NavItem(item, selected == item) { onSelect(item) } }
        Spacer(Modifier.weight(1f))
        NavItem("⌕", selected == "Pesquisar") { onSelect("Pesquisar") }
        NavItem("♙", selected == "Perfil") { onSelect("Perfil") }
        Spacer(Modifier.width(12.dp))
        Text("13:42", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun NavItem(label: String, active: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val chosen = active || focused
    Surface(onClick = onClick, modifier = Modifier.padding(horizontal = 4.dp).onFocusChanged { focused = it.isFocused },
        shape = RoundedCornerShape(24.dp), color = if (chosen) Blue else Color.Transparent,
        border = if (chosen) BorderStroke(1.dp, Cyan) else null) {
        Text(label, Modifier.padding(horizontal = 17.dp, vertical = 10.dp), color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun SectionTitle(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(4.dp).height(25.dp).background(Cyan, RoundedCornerShape(3.dp)))
        Spacer(Modifier.width(10.dp))
        Text(text, color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun HomeScreen() {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        BannerHero()
        PosterRow("Mais Vistos", listOf("Dune: Parte Dois", "The Batman", "Oppenheimer", "The Last of Us", "Blade Runner 2049", "Interstellar", "Matrix", "Spider-Man"))
        PosterRow("Continuar a Ver", listOf("The Last of Us", "Dune", "Oppenheimer", "Matrix", "Interstellar"))
    }
}

@Composable
private fun BannerHero() {
    var trailerStarted by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(5_000)
        trailerStarted = true
    }

    Box(
        Modifier.fillMaxWidth().height(330.dp).background(Color(0xFF142A38), RoundedCornerShape(18.dp))
    ) {
        // Layer 1: poster before timeout, then the inline trailer surface replaces it.
        if (trailerStarted) {
            Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF6A5036), Color(0xFF183443), Color(0xFF071521)))))
            Text("TRAILER · superfície de vídeo", Modifier.align(Alignment.Center), color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        } else {
            Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF8A6948), Color(0xFF334B56), Color(0xFF071521)))))
            Text("CARTAZ", Modifier.align(Alignment.Center), color = Color(0x99FFFFFF), fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
        // Layer 2: gradients stay above the video/poster for text readability.
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color(0xF0061521), Color(0xA0061521), Color(0x22061521)))))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x66061521)))))
        // Layer 3: every banner element is drawn above the trailer surface.
        Column(Modifier.fillMaxHeight().fillMaxWidth(0.66f).padding(start = 22.dp, top = 24.dp, bottom = 20.dp), verticalArrangement = Arrangement.Center) {
            Text("D U N E", color = Color.White, fontSize = 42.sp, fontWeight = FontWeight.Light)
            Text("2024   Ação   Ficção Científica   4K   Dolby Atmos", color = Muted, fontSize = 14.sp)
            Spacer(Modifier.height(12.dp))
            Text("TMDB  8.7     IMDb  8.6", color = Cyan, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text("Paul Atreides une-se a Chani e aos Fremen numa jornada de vingança contra os conspiradores que destruíram a sua família.", color = Color.White, fontSize = 16.sp)
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ActionPill("▶  Assistir", true)
                ActionPill("ⓘ  Detalhes", false)
            }
        }
        if (trailerStarted) {
            Text("TRAILER", Modifier.align(Alignment.TopEnd).padding(18.dp).background(Color(0x9906111B), RoundedCornerShape(8.dp)).padding(horizontal = 12.dp, vertical = 6.dp), color = Color.White, fontSize = 14.sp)
        }
    }
}

@Composable
private fun PosterRow(title: String, names: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(title)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) { items(names) { name -> PosterTile(name) } }
    }
}

@Composable
private fun PosterTile(name: String) {
    var focused by remember { mutableStateOf(false) }
    Box(Modifier.width(132.dp).height(174.dp).onFocusChanged { focused = it.isFocused }
        .background(Brush.verticalGradient(listOf(Color(0xFF31566A), Color(0xFF101E2B), Color(0xFF050D16))), RoundedCornerShape(12.dp))
        .border(if (focused) 3.dp else 1.dp, if (focused) Cyan else Color(0x885B7889), RoundedCornerShape(12.dp)).focusable(),
        contentAlignment = Alignment.BottomStart) {
        Text(name, Modifier.fillMaxWidth().background(Color(0x9906111B)).padding(8.dp), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ActionPill(text: String, primary: Boolean) {
    var focused by remember { mutableStateOf(false) }
    Surface(onClick = {}, modifier = Modifier.onFocusChanged { focused = it.isFocused }, shape = RoundedCornerShape(22.dp),
        color = if (primary || focused) Blue else Panel2,
        border = BorderStroke(if (focused) 2.dp else 1.dp, if (primary || focused) Cyan else Color(0x885B7889))) {
        Text(text, Modifier.padding(horizontal = 20.dp, vertical = 10.dp), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun CatalogScreen(title: String, items: List<String>) {
    Column(Modifier.fillMaxSize().padding(top = 22.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        SectionTitle(title)
        PosterRow("Destaques", items)
        PosterRow("Ação e Aventura", items.reversed())
    }
}

@Composable
private fun TvScreen() {
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(Modifier.weight(1.05f).fillMaxHeight().background(Panel, RoundedCornerShape(18.dp)).padding(16.dp)) {
            SectionTitle("Categorias")
            listOf("Todos", "Desporto", "Notícias", "Entretenimento", "Cinema").forEach { Text(it, color = Color.White, fontSize = 18.sp, modifier = Modifier.padding(vertical = 12.dp).focusable()) }
        }
        Column(Modifier.weight(1.25f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionTitle("Canais")
            listOf("SPORT TV 1 HD", "RTP 1 HD", "SIC HD", "TVI HD", "ELEVEN 1 HD", "CNN PORTUGAL").forEachIndexed { i, name ->
                Surface(onClick = {}, color = Panel2, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0x775B8294))) {
                    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${i + 1}", color = Muted, modifier = Modifier.width(28.dp))
                        Text(name, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        Box(Modifier.weight(1.2f).fillMaxHeight().background(Panel, RoundedCornerShape(18.dp)).border(1.dp, Cyan, RoundedCornerShape(18.dp)), contentAlignment = Alignment.Center) {
            Text("PRÉ-VISUALIZAÇÃO TV / EPG", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun SearchScreen() {
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("⌕  Pesquisar conteúdo", color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.Bold)
            Text("Introduza o título a procurar", color = Muted, fontSize = 17.sp)
            val rows = listOf("1 2 3 4 5 6 7 8 9 0", "Q W E R T Y U I O P", "A S D F G H J K L", "Z X C V B N M")
            rows.forEach { row -> Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                row.split(" ").forEach { key -> Surface(onClick = {}, color = Panel2, shape = RoundedCornerShape(7.dp), border = BorderStroke(1.dp, Color(0x775B8294))) { Text(key, Modifier.padding(horizontal = 12.dp, vertical = 10.dp), color = Color.White, fontSize = 18.sp) } }
            } }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            SectionTitle("Resultados")
            PosterRow("Todos", listOf("Dune: Parte Dois", "Dune", "Dune: Prophecy", "Blade Runner 2049"))
        }
    }
}

@Composable
private fun SettingsScreen() {
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        Column(Modifier.weight(1.1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionTitle("Definições")
            listOf("Conta e Subscrição", "Reprodução e Vídeo", "Áudio e Legendas", "Controlo Parental", "Rede e Armazenamento", "Acerca da App", "Adicionar lista IPTV").forEach { ActionPill(it, false) }
        }
        Column(Modifier.weight(0.9f).background(Panel, RoundedCornerShape(18.dp)).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("Conta e Subscrição", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            listOf("Perfil Ativo", "Estado da Subscrição", "Dispositivos Ligados", "Gerir Perfis", "Limpar Cache", "Terminar Sessão").forEach { Text(it, Modifier.fillMaxWidth().background(Panel2, RoundedCornerShape(10.dp)).padding(14.dp), color = Color.White, fontSize = 17.sp) }
        }
    }
}

@Composable
private fun AddListScreen() {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text("Adicionar Lista IPTV", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Text("Configure o seu acesso via Xtream Codes ou link M3U para começar", color = Muted, fontSize = 16.sp)
        Spacer(Modifier.height(18.dp))
        Column(Modifier.width(520.dp).background(Panel, RoundedCornerShape(18.dp)).border(1.dp, Color(0x885B8294), RoundedCornerShape(18.dp)).padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ActionPill("Xtream Codes API          URL Lista M3U", true)
            InputMock("Nome da Lista", "Minha Lista Rflex")
            InputMock("Utilizador (Username)", "Introduza o utilizador...")
            InputMock("Palavra-passe (Password)", "••••••••••••")
            InputMock("URL do Servidor", "http://exemplo.com:8080")
            ActionPill("✓  Entrar e Carregar Conteúdo", true)
            ActionPill("▦  Importar via QR Code (Telemóvel)", false)
        }
    }
}

@Composable
private fun InputMock(label: String, hint: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, color = Muted, fontSize = 14.sp)
        Text(hint, Modifier.fillMaxWidth().background(Panel2, RoundedCornerShape(8.dp)).border(1.dp, Color(0x775B8294), RoundedCornerShape(8.dp)).padding(12.dp), color = Color(0xFFD4E0E7), fontSize = 16.sp)
    }
}
