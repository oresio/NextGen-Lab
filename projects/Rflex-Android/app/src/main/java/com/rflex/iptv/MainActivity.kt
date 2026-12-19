package com.rflex.iptv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
 override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); setContent { RflexShell() } }
}

@Composable private fun RflexShell() {
 MaterialTheme {
  Row(Modifier.fillMaxSize().background(Color(0xFF071421)).padding(42.dp), verticalAlignment = Alignment.CenterVertically) {
   Column(Modifier.width(220.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
    Text("RFLEX", color=Color(0xFF00D4FF), fontSize=30.sp)
    listOf("Início", "TV", "Filmes", "Séries", "Definições").forEachIndexed { index, item -> Text(item, color=if(index==0) Color(0xFF00D4FF) else Color.White, fontSize=20.sp, modifier=Modifier.focusable()) }
   }
   Spacer(Modifier.width(40.dp))
   Column(verticalArrangement=Arrangement.spacedBy(12.dp)) {
    Text("Rflex IPTV", color=Color.White, fontSize=34.sp)
    Text("A tua televisão, filmes e séries num só lugar.", color=Color(0xFF9FB2C4), fontSize=18.sp)
    Text("Base Android TV / Fire OS criada.", color=Color(0xFF00D4FF), fontSize=14.sp)
   }
  }
 }
}
