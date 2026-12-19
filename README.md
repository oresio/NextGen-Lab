
# ▶ Rflex — Modern IPTV & Media Player for Android TV & Fire OS

**Rflex** é um cliente moderno de IPTV e reprodutor multimédia desenvolvido nativamente para **Android TV** e **Amazon Fire OS**. Com uma interface cinematográfica em modo escuro (*glassmorphism* azul-marinho e destaques em ciano brilhante), foi desenhado de raiz para uma navegação fluida e intuitiva através do comando da TV (D-Pad).

---

## ✨ Funcionalidades Principais

* **Interface Otimizada para TV (10-Foot UI):** Navegação 100% adaptada ao comando (D-Pad) com animações de foco, bordas iluminadas e margens seguras (*overscan*).
* **TV ao Vivo com Guia EPG:** Lista de canais organizada por categorias, pré-visualização em direto, progresso do programa atual e programação seguinte.
* **Catálogo VOD (Filmes e Séries):** Ecrãs dedicados com *Hero Banner* dinâmico, trailers integrados, sinopses, seleção de temporadas/episódios e *clearlogos*.
* **Metadados e Avaliações Enriquecidas:** Integração com **TMDB API** e **OMDb / MDBList** para exibição automática de capas, fundos, classificações (**TMDB, IMDb e Rotten Tomatoes**) e selos técnicos (*4K, FHD, Dolby Atmos, 5.1*).
* **Reprodutor Avançado (Media3 / ExoPlayer):**
  * **Player VOD:** Barra de controlo translúcida com *clearlogo* no topo, *poster* em destaque, seleção de faixas de áudio/legendas e definições de qualidade.
  * **Player TV ao Vivo:** Troca rápida de canais, guia rápido, controlo de proporção de ecrã e estado *Ao Vivo*.
* **Suporte Multi-Protocolo:** Compatível com **Xtream Codes API** e listas **M3U / M3U8** (incluindo importação rápida via QR Code).
* **Perfis e Definições Estilo Android TV:** Gestão de múltiplos perfis (incluindo modo Crianças), controlo parental, cache e ajustes de reprodução em painel lateral.

---

## 🛠️ Tecnologias Utilizadas

* **Linguagem:** Kotlin
* **UI Framework:** Android XML Layouts & Custom Vector Drawables (Android TV / Leanback)
* **Reprodução de Vídeo:** Jetpack Media3 (ExoPlayer)
* **Carregamento de Imagens:** Coil / Glide
* **Rede e APIs:** Retrofit + OkHttp (Xtream Codes, TMDB API, OMDb API)

---

## 🚀 Como Compilar e Instalar

### Requisitos
* Android 7.0 (API 24) ou superior
* Dispositivo **Android TV**, **Google TV** ou **Amazon Fire TV Stick / Fire OS**

### Instalação via APK (Sideload)
1. Descarrega o ficheiro `.apk` mais recente na secção [Releases](../../releases).
2. Envia o ficheiro para a tua TV ou Fire Stick utilizando uma app como **Send Files to TV** ou via **ADB**:
   ```bash
   adb connect <IP_DA_TV>:5555
   adb install rflex-release.apk
   ```
3. Abre a **Rflex** a partir do menu principal da tua TV e configura a tua lista M3U ou Xtream Codes.

---

## ⚙️ Configuração das Chaves de API (Para Desenvolvedores)

Para ativar os metadados, capas, *clearlogos* e notas do IMDb/Rotten Tomatoes, adiciona as tuas chaves gratuitas no ficheiro `local.properties`:

```properties
TMDB_API_KEY="sua_chave_tmdb_aqui"
OMDB_API_KEY="sua_chave_omdb_aqui"
```

---

## ⚖️ Aviso Legal (Disclaimer)

> **Atenção:** A **Rflex** é apenas um reprodutor multimédia (*media player*). **A aplicação não fornece, aloja, distribui nem vende qualquer tipo de conteúdo, listas de canais, filmes ou séries.** O utilizador é o único responsável pelos conteúdos e listas (M3U / Xtream Codes) que adiciona e reproduz na aplicação.

---

## 📄 Licença

Distribuído sob a licença MIT. Consulta o ficheiro `LICENSE` para mais informações.

</div>
