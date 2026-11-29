# NexTv 3.5.0 — Diário técnico: trailers no banner

Última atualização: 2026-11-29 (revisão de continuidade)

## Objetivo
Transportar para o banner principal da NexTv 3.5.0 o comportamento de trailers do Sidstuga, mantendo o layout e a navegação próprios da NexTv. O código Sidstuga fornecido pelo utilizador é a referência funcional.

## Fonte de referência
- Ficheiro recebido: `sidstuga-firetv.zip`
- Conteúdo: APK Android extraída em estrutura ZIP, com `classes.dex`, `classes2.dex`, `resources.arsc`, `AndroidManifest.xml`, recursos e bibliotecas nativas.
- Metadata de build: revision `f85780205708fb054ade47aea1cc610bb2274ae8`.
- Não é código-fonte Kotlin original; as classes DEX precisam de descompilação para reconstruir integralmente os métodos.

## Factos confirmados nos recursos e strings da APK Sidstuga
- Os textos da própria aplicação dizem que os trailers são reproduzidos dentro da aplicação no destaque/hero e nas páginas de detalhes, em TV e telemóvel.
- O destaque tem preferência de autoplay `autoPlayHeroTrailer`, com função `toggleAutoPlayHeroTrailer()`.
- A preferência do atraso é `pref_trailer_auto_start_delay_sec`; os recursos incluem a opção de 5 segundos.
- Os textos dizem que o trailer é reproduzido com som.
- Os textos de navegação dizem que OK e BACK param o trailer e devolvem o foco ao botão.
- Quando a reprodução incorporada não é possível, a aplicação apresenta uma mensagem e disponibiliza a opção de abrir o vídeo no YouTube.
- Recursos/strings identificados: `trailerCrossDissolveAlpha`, `trailerFirstFrameAlpha`, `heroBackdropAlpha`, `heroBackdropCrossfade`, `trailerThumbUrl`, `getTrailerKey`, `getTrailerThumb`, `getYoutubeTrailer`, `getAutoPlayHeroTrailer`, `openTrailerAutoStartDelayPicker`.
- A página de detalhes e o banner têm kill switches separados: `trailerEmbedDetailKillSwitch` e `trailerEmbedHeroKillSwitch`.

## Componentes/classes Sidstuga identificados
Pacote `sidstuga.app.vod.trailer`:
- `InAppYouTubeExtractor`
- `TrailerPlaybackSource`
- `YoutubeChunkedDataSourceFactory`
- `YouTubeClient`
- `WatchConfig`
- `StreamCandidate`
- `ManifestCandidate`
- `ManifestBestVariant`
- `RequestResponse`
- `LruDeFontes`
- `IPv4FirstDns`

Pacote `sidstuga.app.vod.tmdb`:
- `TmdbRepository` contém métodos/identificadores `trailerKey` e `trailerKeys`.
- Existe lógica `ordenarChavesDeTrailer`, indicando seleção/ordenação de chaves de trailer.

Outros identificadores relevantes:
- `hero_trailer_autoplay`
- `trailer_auto_start_delay`
- `trailer_delay`
- `hero_trailer`
- `youtube_trailer`
- `HUB_HERO_TMDB_BACKDROP_SIZE`
- `resolveMovieHero`
- `resolveSeriesHero`

## Limite da análise atual
Os nomes de classes, métodos, preferências e recursos foram extraídos diretamente dos DEX e dos recursos da APK. Ainda não foi possível ler o corpo dos métodos Kotlin: não há JADX nem baksmali instalados no ambiente e o acesso de rede do ambiente de execução não permitiu descarregar o decompilador. Portanto, ainda não está confirmado:
- como o Sidstuga obtém/seleciona a chave do trailer para cada item TMDB;
- como chama o extractor e resolve os streams;
- como o ExoPlayer/Media3 é ligado ao player inline do hero;
- como é feito o ciclo de vida ao trocar de slide, perder foco, navegar ou parar;
- a lógica exata do cross-dissolve e da primeira frame;
- os critérios de fallback entre fontes/formatos e a cache.

## NexTv 3.5.0 — análise existente (NÃO REPETIR)

A investigação da APK NexTv 3.5.0 já foi realizada em trabalho anterior. Este diário é a fonte de continuidade: não voltar a pesquisar/descompilar a NexTv 3.5.0 nem repetir a identificação do banner sem uma razão concreta ou uma nova evidência. Reutilizar os pontos de integração abaixo e avançar para a análise Sidstuga e para o patch.

## NexTv 3.5.0 — ponto de integração já identificado em análise anterior
- A imagem de banner existente é criada no fluxo de `Kb/k`.
- `Ca/q.f()` fornece a imagem do banner.
- O carregamento de imagem existente usa `Lf5/t.a(...)` (Coil AsyncImage).
- A APK original NexTv 3.5.0 está em R2: `sources/nextv/3.5.0/NexTv_3.5.0_original.apk`.
- SHA-256 esperado: `9fa0b0477d690cb3a0e8ad4086eafc36628601c5c1187590e9751425629fc2a6`.
- Preservar o patch de navegação já concluído.

## Próxima tarefa técnica
1. Descompilar os dois DEX da Sidstuga para obter os corpos dos métodos das classes acima.
2. Seguir o fluxo TMDB: item do hero → trailerKey → extractor → TrailerPlaybackSource → player inline.
3. Inspecionar o ciclo de vida do player e as transições/fallbacks.
4. Mapear o fluxo para o banner NexTv 3.5.0 sem substituir a UI/estrutura de navegação NexTv.
5. Implementar a preferência de autoplay e atraso no estilo de definições NexTv, com 5 segundos por omissão conforme pedido do utilizador.
6. Compilar, assinar e validar a build antes de a apresentar.

## Requisitos funcionais acordados
- Banner principal reproduz o trailer correspondente ao conteúdo em destaque.
- Apresenta primeiro a imagem de backdrop/poster e faz transição gradual para o vídeo.
- Fire TV: autoplay após 5 segundos, com som.
- Ao mudar o conteúdo, interrompe/liberta o player anterior e prepara o trailer do novo conteúdo.
- Definição para ativar/desativar trailers.
- Telemóvel: não iniciar trailers automaticamente.
- Manter o layout e a navegação da NexTv 3.5.0.
- A implementação Sidstuga é referência de comportamento; não copiar o layout Sidstuga.

## Estado e controlo de continuidade
- [x] Receber e inspecionar o ZIP Sidstuga.
- [x] Identificar classes e preferências relacionadas com trailers.
- [x] Extrair os requisitos de comportamento presentes nos recursos/textos da APK.
- [x] Investigar a NexTv 3.5.0 e registar o ponto de integração do banner (não repetir esta investigação).
- [x] Criar workflow GitHub Actions para descompilar a Sidstuga: `.github/workflows/sidstuga-trailer-analysis.yml`.
- [x] Corrigir a localização do ZIP na R2; objeto confirmado em `sources/nextv/3.5.0/sidstuga-firetv.zip`.
- [ ] Descompilar os DEX da Sidstuga e reconstruir o fluxo real de reprodução.
- [ ] Analisar os métodos descompilados e atualizar este diário com classes/métodos e conclusões concretas.
- [ ] Implementar no banner NexTv usando a análise NexTv já existente.
- [ ] Compilar e assinar APK de teste.
- [ ] Testar no Fire TV.

### Última execução de análise
- Workflow: `Sidstuga - trailer reverse engineering`.
- Run ID: `46206213024`.
- URL: https://github.com/oresio/NextGen-Lab/actions/runs/46206213024
- Job `inspect` (ID `141169389390`): a validação das credenciais R2, instalação de ferramentas e localização/extração do ZIP terminaram com sucesso; a etapa `Decompile Sidstuga DEX files` estava em execução na última verificação; upload do artefacto ainda pendente.
- Próxima ação: retomar este run e obter o artefacto `sidstuga-trailer-analysis`. Não iniciar nova análise da APK NexTv 3.5.0.

### Regra de manutenção deste diário
Atualizar este ficheiro no fim de cada etapa relevante: execução/workflow, classes e métodos descobertos, decisões de implementação, alterações efetuadas, versão de teste, erros e resultados de testes no Fire TV. Antes de qualquer pesquisa, consultar este diário e pesquisar apenas o ponto ainda em falta. Não marcar como concluído algo que não tenha sido efetivamente verificado.

