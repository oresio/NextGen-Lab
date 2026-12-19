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

## Análise Sidstuga — resultados da descompilação (2026-11-29)

Workflow concluído com sucesso: run `46206213024`, artifact `sidstuga-trailer-analysis` (ID `15288335193`, 19.036.816 bytes). O ZIP foi descarregado e inspecionado localmente. JADX gerou 12.742 ficheiros Java a partir de 2 DEX; registou 600 erros de reconstrução, pelo que algumas funções Kotlin aparecem como `Method not decompiled` ou blocos incompletos. Os métodos e classes abaixo foram lidos diretamente nos ficheiros descompilados.

### Fluxo TMDB → chave do trailer
- `TmdbRepository.trailerKey(int, VodKind, String, Continuation)` chama `trailerKeys(...)` e devolve a primeira chave da lista.
- `TmdbRepository.trailerKeys(...)` usa cache em memória/disco, com chave `trailerkeys3:<kind>:<id>:<language>` e TTL observado de 30 dias (`2592000000 ms`).
- Idioma da consulta: idioma TMDB atual, com fallback/inclusão de `en` (`idioma, en`). A resposta de vídeos é ordenada por `IdiomaRecuoKt.ordenarChavesDeTrailer(...)`.
- `l31.invokeSuspend(...)` obtém a chave para `VodKind.MOVIE` ou `SERIES` e só grava o resultado no `VodDetail` se o pedido ainda corresponder ao item atualmente selecionado (`request id == ChannelViewModel.X0`). Isto evita aplicar a chave de um item antigo ao destaque atual.

### Ligação do trailer ao conteúdo selecionado
- `l31.invokeSuspend(...)` confirma o fluxo assíncrono: recebe o ID TMDB, determina `VodKind.SERIES` ou `MOVIE`, chama `TmdbRepository.trailerKey(...)` com o idioma TMDB atual e só atualiza o `VodDetail` se o token de pedido ainda for o atual (`this.h == ChannelViewModel.X0`). Remove também o ID da fila `c1` no fim.
- `j83` constrói o modelo visual do conteúdo selecionado: lê `VodDetail.getTrailerKey()`, gera a thumbnail com `ArtworkResolverKt.trailerThumbUrl(...)`, resolve o backdrop com `ArtworkSources.resolveMovieHero()` e passa a `trailerKey` para o modelo de apresentação `ol0`. Assim, o trailer e a imagem de fundo derivam do mesmo detalhe TMDB.
- `d55.l(id, videoId, ...)` é o composable reutilizável do player. O chamador de destaque observado em `yv5` obtém o atraso da preferência `C().g1` (default 5 s, convertido para ms) e chama `d55.l`; a página de detalhe também chama `d55.l` a partir de `vfa`/`cu7`, portanto não confundir os dois contextos.

### Extractor YouTube
- `InAppYouTubeExtractor.extractPlaybackSource(url, maxHeight, ..., clientTag, ..., Continuation)` executa o trabalho em dispatcher IO (`vw.V(vx1.h, ...)`).
- `extractVideoId(...)` aceita ID ou URL YouTube e normaliza o identificador.
- Cache de fontes resolvidas: máximo 64 entradas, TTL 3 horas (`RESOLVED_SOURCE_CACHE_MAX=64`, `RESOLVED_SOURCE_CACHE_TTL_MS=10800000`). Configuração do extractor também tem TTL 3 horas.
- `TrailerPlaybackSource` contém `videoUrl` obrigatório e `audioUrl` opcional: Sidstuga suporta streams separados de vídeo e áudio.
- `extractPlaybackSource(...)` corre no dispatcher IO e tem dois caminhos sequenciais, cada um com timeout de 30 s: primeira tentativa `extractPlaybackSourceInternal(..., false, ...)`; se não devolver fonte, segunda tentativa com `true`. `CancellationException` é propagada, não convertida em falha comum.
- O cache do extractor é indexado por URL/ID, altura máxima, flags de prioridade de resolução e H.264 (`url|height|priorizarResolucao|soH264`), com até 64 fontes e TTL 3 h. A normalização aceita ID puro, `youtu.be`, `?v=` e URLs YouTube com caminho.
- O extractor filtra candidatos por capacidade de descodificação do hardware quando aplicável, classifica por cliente/qualidade/codec e inclui resolução de URLs alcançáveis. O corpo de `extractPlaybackSourceInternal` não foi reconstruído pelo JADX (3.247 unidades); não assumir ainda os detalhes internos dos formatos/clientes.
- A classe `YoutubeChunkedDataSourceFactory` existe e é usada para acesso aos streams segmentados; a implementação completa precisa de revisão própria.

### Player inline do hero
- `d55.l(...)` é o composable/player inline: valida se existe `videoId`, evita iniciar quando a aplicação está em estado de bloqueio e verifica conectividade antes de criar/reutilizar o player.
- Cria um `ExoPlayer` Media3 com buffer configurado (30 s mínimo, 120 s máximo; arranque/rebuffer de 1 s) e obtém `InAppYouTubeExtractor` a partir de `SidstugaApp`.
- A coroutine `an3` (ramo 0) chama `extractPlaybackSource("https://www.youtube.com/watch?v=" + videoId, ..., "rail-hero", true)`; ao obter a fonte, guarda `TrailerPlaybackSource` no estado. Em falha limpa o estado de reprodução e desativa o indicador de trailer.
- O player recebe a fonte e o callback em `c43.g(...)`. A imagem/backdrop permanece como camada inferior e a superfície do vídeo é sobreposta por alpha.
- `d55.l` usa `trailerCrossDissolveAlpha` com animação de 480 ms para a transição da imagem para vídeo.
- `c43.g` usa `trailerFirstFrameAlpha` com animação de 300 ms para só revelar o vídeo quando a primeira frame está pronta; também instala listeners/callbacks no ExoPlayer.
- A `PlayerView` é criada sem controlos (`setUseController(false)`), sem foco e sem clique, com `setKeepContentOnPlayerReset(true)` e `setKeepScreenOn(true)`. O `PlayerView` é apenas a camada de vídeo; a UI e o backdrop continuam na composição externa.
- `PlayerView` usa `resizeMode=4` (no layout de hero) e fundo transparente. O `ExoPlayer` é guardado como estado de composição, configurado com `playWhenReady` inicialmente falso (`U(false)`), e recebe listener via `kf6.j(...)`.
- A troca da fonte é observada por `kf6.o(trailerPlaybackSource, exoPlayer, ...)`; a instalação/atualização da view é feita por `kf6.n(...)` e `o25.b(...)`. A implementação de `q40.invokeSuspend` está omitida pelo JADX, por isso não declarar ainda que `kf6.n` liberta o player ou qual a ação exata de dispose.
- O `ExoPlayer` tem `LoadControl` com `bufferForPlaybackMs=1000`, `bufferForPlaybackAfterRebufferMs=1000`, `minBufferMs=30000` e `maxBufferMs=120000`. `playWhenReady` é ativado após a fonte ficar pronta e o gate de autoplay permitir.
- No chamador do hero `yv5`, o atraso é lido de `SidstugaApp.C().g1`, com default 5 s e conversão para milissegundos; a preferência de autoplay vem de `C().f1`. O chamador passa esses valores ao `d55.l`. Isto confirma 5 s como configuração de origem, sem substituir o requisito NexTv de 5 s fixos/default.
- A implementação chama `c43.g(exoPlayer, trailerPlaybackSource, ...)` com callbacks separados para estado de primeira frame e estado de reprodução.
- `an3` inicia a reprodução com `playWhenReady` quando o estado de carregamento termina e a preferência/condição de autoplay permite; callbacks atualizam o estado e limpam em falha.
- `zm3` gere espera/adiamento e pausa: se autoplay não deve ocorrer, pausa o player, repõe o estado visual e notifica o callback. O atraso pode vir do parâmetro `Long` fornecido pelo chamador; defaults observados neste coroutine são 3000/3500 ms, não confundir com o requisito NexTv de 5 s.
- `d55.l` recria/atualiza coroutines com as chaves do item e mantém o ExoPlayer no estado Compose; falta confirmar todos os eventos de dispose/foco com a leitura das lambdas auxiliares.

### Definições Sidstuga observadas
- `hero_trailer_autoplay` é a definição de ativar/desativar autoplay no grupo `canais_e_vod`.
- `trailer_auto_start_delay` usa a preferência `pref_trailer_auto_start_delay_sec`; o valor inicial observado na definição é 5 segundos.
- `SettingsSnapshot.getAutoPlayHeroTrailer()` expõe o valor da preferência.
- O identificador `auto_play_trailer` aparece também no armazenamento/migração de preferências; não assumir que é a mesma chave sem rastrear o mapper.

### Ciclo de vida — evidência adicional
- O composable recebe `videoId` e a chave do item como chaves do efeito. Quando `videoId == null`, sai sem criar player; quando a app está em estado de bloqueio ou sem rede, também não inicia a extração.
- Ao fechar o gate de reprodução, o coroutine `zm3` chama `ExoPlayer.pause()` (`U(false)`), repõe o estado visual e chama o callback com `false`. Quando o gate permite, aguarda o atraso e muda para o estado de reprodução; `an3` confirma `playWhenReady` (`U(true)`) e chama o callback com `true`.
- A composição liga e atualiza `PlayerView` com o player atual; a extração é keyed por `videoId`. Não foi possível confirmar `release()` no dispose, pois a lambda `q40.invokeSuspend` está omitida no output do JADX. Portanto, a implementação NexTv deve implementar explicitamente `stop + clearMediaItems + release` no fim de vida e cancelar a extração anterior ao trocar o item.

### Limites que permanecem
- JADX terminou com 600 erros; `extractPlaybackSourceInternal(...)` e algumas coroutines são parcialmente reconstruídas.
- Ainda falta rastrear integralmente as lambdas auxiliares de pause/dispose/foco (uma das funções auxiliares `q40.invokeSuspend` não foi reconstruída pelo JADX) e o ponto exato que associa o `VodDetail.trailerKey` ao item de destaque.
- Ainda falta confirmar a rotina de libertação do `ExoPlayer` ao sair do composable. O que está confirmado é a paragem (`U(false)`) quando o gate de reprodução fecha; não confundir pausa com `release()`.
- A integração NexTv não foi iniciada nem a APK original foi alterada. A investigação NexTv já existente continua a ser a referência; não repetir.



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
- [x] Descompilar os DEX da Sidstuga (com 600 erros parciais do JADX).
- [x] Analisar os principais métodos de TMDB, extractor e player inline e registar conclusões concretas.
- [ ] Concluir rastreio de lifecycle/foco/dispose e ligação exata do trailer ao item hero (ainda sem prova do `release()` no dispose).
- [ ] Implementar no banner NexTv usando a análise NexTv já existente.
- [ ] Compilar e assinar APK de teste.
- [ ] Testar no Fire TV.

### Início da integração — 2026-11-29
- Confirmação adicional: o ID de trailer já existe no modelo VOD (`md/f.Q()` → `md/k$c.getValue()`); não é necessário inventar uma nova chamada TMDB para o primeiro teste.
- Criado `tools/nextv350-patches/analyze_sidstuga_dependencies.py`, que calcula o fecho de dependências das classes `sidstuga.app.vod.trailer` em relação ao que já existe na NexTv. O script não modifica APKs.
- Criado workflow `.github/workflows/nextv-3.5.0-trailer-integration-prep.yml` para descodificar as duas APKs, verificar SHA-256 da NexTv original e preparar apenas as classes Sidstuga em falta para auditoria.
- Execução atual: run `46207354265`, URL https://github.com/oresio/NextGen-Lab/actions/runs/46207354265; estado `in_progress` na última verificação.
- O primeiro ponto visual localizado (`Kb/k`) é o hero/backdrop da ficha VOD (`VodDetailsScreen.LoadedContent`), não o `HomeScreen`. A extração do modelo já prova que a ficha VOD tem `youtubeTrailer` e `YoutubeId`. Antes de injetar o player, confirmar se o pedido de “banner principal” se refere a este hero da ficha ou ao destaque da página inicial; não alterar a UI errada.
- Primeira etapa técnica será portar o extractor de forma isolada e ligar o ID já presente no modelo ao hero correto; só depois ligar o Media3 inline. Não tocar na navegação nem no layout estrutural.

### Última execução de análise
- Workflow: `Sidstuga - trailer reverse engineering`.
- Run ID: `46206213024`.
- URL: https://github.com/oresio/NextGen-Lab/actions/runs/46206213024
- Job `inspect` (ID `141169389390`): concluído com sucesso. Validação R2, localização/extração do ZIP, descompilação e upload do artefacto concluídos.
- Artifact `sidstuga-trailer-analysis` (ID `15288335193`, 19.036.816 bytes) descarregado e inspecionado; 12.742 ficheiros Java gerados.
- Próxima ação: retomar este run e obter o artefacto `sidstuga-trailer-analysis`. Não iniciar nova análise da APK NexTv 3.5.0.

### Regra de manutenção deste diário
Atualizar este ficheiro no fim de cada etapa relevante: execução/workflow, classes e métodos descobertos, decisões de implementação, alterações efetuadas, versão de teste, erros e resultados de testes no Fire TV. Antes de qualquer pesquisa, consultar este diário e pesquisar apenas o ponto ainda em falta. Não marcar como concluído algo que não tenha sido efetivamente verificado.



### Decisão de âmbito — 2026-11-29
- O utilizador confirmou que a primeira integração deve ser no **Home** (destaque da página inicial), e não na ficha de detalhes VOD.
- `xb/g.g(...)` contém o marcador `HomeScreen.kt:16`, mas é o composable de raiz/encaminhamento do Home; ainda não foi identificado o composable visual que desenha o destaque. Não injetar o player em `Kb/k` (detalhes VOD) nem em `Ob/g` (VodPreviewScreen).
- A análise do workflow de dependências terminou com sucesso (run `46207354265`; artifact `15288103595`), mas o resultado não é um fecho mínimo utilizável: reporta 13.890 classes ausentes, 13.891 examinadas, e 0 já fornecidas pela NexTv. O `REF_RE` atual segue todas as referências de tipos de forma demasiado abrangente, incluindo classes obfuscadas e dependências não necessárias ao caminho de reprodução. **Não importar este conjunto nem alterar a APK com base neste artefacto.**
- A auditoria serve apenas para provar que a estratégia de cópia integral de dependências Sidstuga não é segura. A integração deve preferir reutilizar o Media3 já presente na NexTv e implementar/portar apenas o resolvedor mínimo necessário, depois de separar dependências reais de referências Kotlin/AndroidX e classes internas da Sidstuga.
- Próximo passo: seguir a navegação a partir de `xb/g` e identificar o composable do hero da Home; em paralelo, reduzir a análise do extractor a dependências diretas por método/bytecode e não ao fecho global do pacote.


### Localização do Home — continuação 2026-11-29
- Reaberta a descodificação local já existente (/tmp/nextv350/_temp/decoded); não foi repetida a descarga/descompilação da APK.
- xb/g.g(...) confirma o marcador HomeScreen.kt:16, mas a sua função é criar o navigator Circuit (vc/f) e encaminhar os estados de navegação. Não desenha diretamente um hero/banner.
- tc/i.e(...) é o content host do navigator; ya/j fornece os mapas de presenters/decorators e a backstack. Portanto, xb/g não é um alvo seguro para sobrepor o player.
- Ab/g.g(...) é o VodScreen.kt:16, o ecrã VOD dentro da área Home. A sua composição encaminha para presenter md/j e conteúdo de catálogo; não contém diretamente o banner hero.
- A pesquisa das chamadas Coil (Lf5/t.a) encontrou Kb/k para VodDetailsScreen.LoadedContent, oc/c$a para RegularCard, mc/d$c para PendingCard e outros cards/listas. Não apareceu um composable de hero de Home com ligação direta ao modelo youtubeTrailer.
- O acesso ao trailer no modelo (md/f.Q()) continua confirmado apenas no estado de detalhe (Ca/l) e num adapter de detalhe (Rc/d$b). Logo, não é seguro reaproveitar esse getter no Home sem primeiro identificar como o conteúdo em destaque é selecionado/representado.
- Decisão: ainda não injetar o player. O próximo alvo de investigação é o presenter/modelo do HomeScreen e a fonte de dados do conteúdo destacado. A integração deve acrescentar o banner ao content host da Home sem substituir o navigator, e resolver o trailer do item selecionado via modelo TMDB/VOD apropriado.
- Nenhuma APK foi modificada ou compilada nesta etapa.

- Continuação da inspeção do modelo de dados: ge/t é uma implementação do repositório TMDB NexTv e contém chamadas para api.themoviedb.org; no fluxo de detalhe de filme usa append_to_response images,videos. md/d mantém os campos tmdbId e youtubeTrailer. Isto confirma que a NexTv já tem infraestrutura TMDB capaz de obter vídeos, mas ainda não prova que o Home tenha um item destacado nem que o seu presenter carregue esses metadados.


### Mapeamento de rotas Home — 2026-11-29
- Confirmado no dispatcher `Fb/t$b` (RootScreen.kt:86) que o estado `Lla/b$d` encaminha para `xb/g` (`HomeScreen`), `Lla/b$a` para `vb/g` (`ChannelsScreen`), `Lla/b$f` para `Ab/g` (`VodScreen`, Movie/Series) e os restantes estados para outros ecrãs.
- `Fb/c` mantém o mapa de focus keys para seis destinos: Home, Channels, EPG/preview, Search e VOD Movie/Series. `ya/a` inicializa o estado de navegação em `Lla/b$d`, pelo que Home é de facto a rota inicial.
- `HomeScreen` (`xb/g`) não é um banner isolado: cria um `vc/f` a partir do estado de navegação `ya/j` e entrega-o ao content host `tc/i.e` (TvScaffold). O `tc/i.e` é o host/estrutura de navegação e foco, não deve receber uma camada de vídeo global sem controlar a rota ativa.
- O root dispatcher já distingue explicitamente a rota Home da rota VOD. O ponto visual do destaque continua por identificar dentro do conteúdo apresentado pela rota Home; não é correto substituir o host nem sobrepor vídeo no root.
- Nenhuma alteração à APK. Próximo passo: seguir o presenter de `HomeScreen` (`ya/j`/`vc/f`) e a configuração de `Lla/b$d` para identificar o conteúdo efetivamente carregado no estado inicial; depois ligar trailer apenas enquanto a rota Home estiver ativa.


### Alteração de alvo confirmada pelo utilizador — 2026-11-29
- O utilizador alterou explicitamente o destino da primeira integração: o trailer deve aparecer no ecrã de detalhes VOD, aberto ao selecionar/clicar num filme ou série, e não no Home.
- Alvo visual já identificado e confirmado na análise NexTv: `Kb/k` (`VodDetailsScreen.LoadedContent`, `VodDetailsScreen.kt:66`). Não confundir com HomeScreen nem com `VodPreviewScreen`.
- Estado/modelo do detalhe: `Ca/l` implementa `Ca/q`; `Ca/l.f()` fornece a imagem/backdrop do hero; `Ca/l.P()` fornece o item selecionado (`Lmd/f`); `Lmd/f.Q()` fornece `youtubeTrailer` (`Lmd/k`); `Lmd/k$c.getValue()` devolve o ID do YouTube.
- A implementação deve usar o backdrop atual como camada inferior, sobrepor Media3 PlayerView sem controlos, extrair a fonte com o resolvedor Sidstuga ou equivalente mínimo, reproduzir com som após 5 s no Fire TV, sem autoplay em telemóvel, e fazer stop/clear/release e cancelar extração ao trocar de item ou sair do detalhe.
- Manter layout e navegação originais da NexTv 3.5.0; não alterar a Home nem copiar o layout Sidstuga. A auditoria de dependências global (13.890 classes) não pode ser importada. Reutilizar Media3 já incluído e portar apenas dependências justificadas.
- Próxima etapa: inspecionar em detalhe `Kb/k.smali`, `Ca/l.smali`, modelos `md/f`, `md/k$c` e recursos/layout do detalhe para desenhar patch mínimo; depois implementar e compilar `NexTv_3.5.0_teste_01` preservando assinatura de atualização. Ainda não há patch nem APK criada.


### Validação do alvo de detalhe — 2026-11-29
- Reaberta a smali já descodificada localmente, sem repetir a análise global da NexTv.
- `Kb/k.k(androidx.compose.ui.e, Ca/q, Composer, ...)` é o composable principal `VodDetailsScreen.LoadedContent`; contém a composição do hero/backdrop. Chama `Ca/q.f()` para obter a imagem e `Lf5/t.a(...)` (Coil) para a desenhar. Foram encontrados dois usos Coil dentro deste composable, relativos às camadas/imagens da área hero.
- `Ca/l.P()` devolve o item atualmente selecionado (`md/f`); `md/f.Q()` devolve `md/k`. `Ca/l.E()` também consulta `Q()` e, quando o valor é `md/k$c`, cria `Ca/q$a$i`, confirmando que a ficha de detalhes reconhece a existência de um trailer YouTube no item.
- `md/k$c.getValue()` é o getter do ID YouTube. `md/d.Q()` é a implementação concreta do campo `youtubeTrailer`.
- NexTv inclui Media3 ExoPlayer (`androidx.media3.exoplayer.ExoPlayer`) e já tem integração de player VOD em `Xd/f`; `Xd/f` gere o player principal de reprodução e faz `release()` no seu próprio ciclo de vida. Não reutilizar essa instância para o trailer: criar uma instância isolada do hero para não interromper o VOD principal.
- `Kb/k` é Compose e o APK não expõe o source Kotlin original. A injeção precisa respeitar os slots/ordem de composição existentes e criar o overlay de vídeo no container do backdrop. Não foi encontrado até agora um uso de `PlayerView` diretamente no composable de detalhe; a presença de Media3 no player principal não prova por si só que o UI toolkit do detalhe já tenha um wrapper AndroidView pronto.
- Confirmado: o alvo agora é exclusivamente a ficha de detalhes de filme/série, conforme a última instrução do utilizador. O alvo Home fica cancelado para esta primeira integração.
- Estado: alvo e dados de trailer confirmados; ainda sem patch. Próximo trabalho é preparar uma classe auxiliar isolada para player inline (Media3), localizar a API Compose AndroidView compatível com as versões incluídas e inserir o composable no container do backdrop de `Kb/k`; implementar extração de URL, delay 5 s Fire TV, gate mobile, toggle de definições e release/cancelamento.


### Preparação do overlay Media3 no hero de detalhes — 2026-11-29
- Inspecionada a composição completa de `Kb/k.k(...)` (LoadedContent). O backdrop principal é carregado via `Ls5/f$a` usando `Ca/q.f()` e desenhado com Coil em `Lf5/t.a(...)`; a mesma composição também cria uma segunda camada de imagem/efeito. O ponto de overlay do vídeo deve respeitar essa pilha de camadas e manter a imagem de backdrop por baixo até existir primeira frame válida.
- A NexTv inclui a ponte Compose `AndroidView` (implementação em `u1/e.a(...)` e restantes overloads), pelo que é tecnicamente possível alojar uma view Android dentro do composable sem introduzir uma nova versão do Compose.
- A NexTv inclui `androidx.media3.exoplayer.ExoPlayer`, mas **não inclui `androidx.media3.ui.PlayerView`**. A integração não pode instanciar `PlayerView` da Sidstuga nem assumir essa classe. A opção mínima compatível é um `SurfaceView` Android criado no `AndroidView`, ligado ao ExoPlayer através do método de associação a `SurfaceView` existente no ExoPlayer (`h.p(SurfaceView)` na implementação minificada), com listeners de superfície e remoção explícita ao desmontar.
- `md/f` confirma `Q():Lmd/k`; `md/k$c` contém o campo `a:String` e getter `getValue()`. O estado `Ca/l.P()` devolve `md/f`. Assim, o ID pode ser lido do item atualmente selecionado e deve ser usado como chave do efeito/cancelamento para impedir que um trailer antigo apareça sobre outro título.
- Não foi ainda implementado o extractor. O import global das dependências Sidstuga permanece rejeitado. Próxima etapa: identificar o menor caminho de extração YouTube que possa ser portado sem dependências desnecessárias; em seguida criar a classe de controlo do hero e integrar a chamada AndroidView no bloco de backdrop. Não declarar como feito até compilar, assinar e instalar.
- Nenhuma APK alterada nesta etapa.


### Auditoria refinada do extractor — 2026-11-29
- Leitura dos Java descompilados Sidstuga confirma que `InAppYouTubeExtractor.extractPlaybackSourceInternal(...)` foi omitido pelo JADX (`Method not decompiled`); não é possível reconstruir a lógica apenas a partir do Java gerado.
- A classe tem construtor público sem argumentos, mas o construtor injeta internamente um cliente HTTP (`dl6`), Gson e sincronização (`ff6`); a API pública `extractPlaybackSource(...)` é suspend e usa uma cadeia de dependências obfuscadas (`defpackage.*`). Não é seguro copiar só a classe principal nem reimplementar a partir do pseudocódigo parcial.
- O scanner anterior seguia todas as referências de tipos/metadata e resultou em 13.890 classes, claramente excessivo. Foi alterado para seguir apenas referências em instruções Smali executáveis (`invoke`, `new-instance`, `check-cast`, `sget/iget`, etc.), excluindo anotações e metadados.
- Novo scanner commit `40a874ec7d6793d9b9eb2450e938554946e812c5`. Workflow acionado: run `46208943456` (https://github.com/oresio/NextGen-Lab/actions/runs/46208943456); em execução no momento do registo. O workflow de focus patch também foi acionado pelo push, run `46208943370`; não confundir esse artefacto com a integração do trailer.
- Ponto de UI preparado: `Kb/k.k(...)` contém o backdrop Coil; Compose `AndroidView` está disponível (`u1/e.a(...)`); `PlayerView` da Media3 UI não está empacotado. A opção técnica viável é uma view Android própria com `SurfaceView`, hospedada por AndroidView e ligada a uma instância ExoPlayer isolada. A camada de imagem mantém-se visível até à primeira frame.
- Nenhuma APK alterada/compilada nesta etapa. Não iniciar transplante até ler o resultado da auditoria refinada e rever conflitos.


### Correção da auditoria Smali — 2026-11-29
- O run `46208943456` falhou no passo de análise porque o scanner não encontrou classes Sidstuga; a causa foi identificada no código: regex raw-string com escapes duplicados (`\\\\.`/`\\\\s`) impedia o reconhecimento de linhas `.class` e `\n` estava a ser escrito literalmente.
- Corrigido no commit `49633ae80ab351636a7bb8a9d22517542b31386b`: expressões regulares agora usam escapes corretos e o scanner reporta a contagem de classes indexadas e exemplos de descritores se voltar a não encontrar o pacote.
- Workflow acionado novamente: run `46209347015` (commit `49633ae...`) e run redundante `46209359420` (commit `65a19b0...`, atualização de trigger). No momento deste registo, ambos ainda estavam em execução; o run `46209347015` já tinha concluído instalação de ferramentas e estava a descarregar as APKs da R2.
- Não houve alterações à APK; não existe ainda artefacto de dependências validado nem build `teste_01`.


### Resultado da auditoria corrigida — 2026-11-29
- Workflow run `46209383213` concluiu com sucesso (job `dependency-audit`); o artefacto `NexTv-3.5.0-Sidstuga-trailer-dependency-audit` foi gerado.
- O scanner reconheceu 14.338 classes Sidstuga e 51 classes em `sidstuga.app.vod.trailer`. Porém, a closure por classe ainda é demasiado ampla: 13.682 classes examinadas e 13.681 ausentes na NexTv. O manifesto inclui referências de métodos não chamados no percurso público e não deve ser importado.
- Confirmação adicional no Java JADX: `extractPlaybackSource(...)` é o ponto público de entrada e cria a coroutine `AnonymousClass2`, que chama `extractPlaybackSourceInternal(...)`; a implementação deste último foi omitida pelo JADX como `Method not decompiled`. O fluxo também usa `ensureWatchConfig`, `performRequest` e continuations geradas pelo Kotlin.
- Conclusão: auditoria de classes corrigida tecnicamente, mas resultado não utilizável para transplante. Não copiar os 13.681 ficheiros e não alterar a APK.
- Próxima etapa: fazer análise por método (call graph iniciado em `extractPlaybackSource`, seguindo apenas métodos efetivamente invocados e continuations/coroutines correspondentes), e comparar as dependências resultantes com as bibliotecas já incluídas na NexTv. Se o percurso continuar a puxar grande parte da aplicação Sidstuga, abandonar o transplante binário e portar apenas o protocolo/extrator mínimo com dependências já disponíveis.
- Estado da integração: nenhuma alteração à APK; nenhum `NexTv_3.5.0_teste_01` criado.


### Auditoria por método do extractor — 2026-11-29
- Criado `tools/nextv350-patches/analyze_sidstuga_method_closure.py` (commit inicial `6ba50234`, correção de escapes `c9a91c51`). O novo scanner começa no método público `InAppYouTubeExtractor.extractPlaybackSource(String,int,boolean,String,boolean,Continuation)`, percorre os métodos efetivamente invocados e inclui referências de tipo/campo encontradas nas instruções desses métodos. A intenção é evitar a closure por classe que puxou 13.681 classes.
- Atualizado o workflow para usar o scanner por método (commit `7268d7c6`). A execução falhou antes de criar jobs porque a lista `paths` recebeu um literal `\\n`; corrigido em `44a0473a` e workflow voltou a ser acionado.
- Run atual: `46209724216` (https://github.com/oresio/NextGen-Lab/actions/runs/46209724216), em execução no momento do registo; passo de instalação das ferramentas em curso. Ainda sem resultado da closure por método.
- Nenhuma APK alterada ou compilada. Não importar ainda classes nem criar `teste_01`; aguardar o relatório, validar o parser e rever dependências/compatibilidade.


### Resultado da análise por método — 2026-11-29
- Workflow run `46209724216` concluiu com sucesso; artefacto `NexTv-3.5.0-Sidstuga-trailer-dependency-audit` (ID `15289086306`). Logs: 14.338 classes Sidstuga indexadas, 31.670 classes NexTv, 180 métodos alcançados, 130 classes Sidstuga alcançadas/ausentes e 319 arestas invoke.
- A redução de 13.681 para 130 classes confirma que o scanner por método é mais seletivo, mas o relatório ainda não é uma closure completa e validada: a extração é suspend/coroutine e o fluxo continua através de `InAppYouTubeExtractor$extractPlaybackSource$2`/continuations. O relatório lista só o construtor desta classe interna, não o corpo real da coroutine e das chamadas suspend subsequentes. Não se pode importar automaticamente as 130 classes.
- Próxima etapa técnica: analisar os corpos `invokeSuspend`/estados das continuations e o método interno omitido pelo JADX, distinguir classes de runtime Kotlin/coroutines que a NexTv já tem (o scanner está a contar classes de nomes ofuscados que podem mapear a bibliotecas já empacotadas) e confirmar o percurso HTTP real. Só depois decidir entre transplantar subset mínimo ou implementar extractor independente compatível com dependências já presentes.
- Nenhuma alteração/compilação da APK. Nenhum `teste_01` criado.


### Expansão da closure para coroutines Kotlin — 2026-11-29
- Inspecionado diretamente o Smali gerado para `InAppYouTubeExtractor$extractPlaybackSource$2`: a chamada pública cria uma coroutine suspend; a lógica de extração está no método `invokeSuspend`, que não era alcançado pelo call graph estático porque o runtime Kotlin entra nele por dispatch de função/coroutine.
- O relatório anterior de 180 métodos/130 classes estava incompleto e não deve ser usado para transplante.
- Atualizado o scanner no commit `3f09b08a` para, ao encontrar uma classe criada por `new-instance`, também percorrer os métodos gerados `invokeSuspend`, `invoke` e `create` dessa classe. Isto deverá expor as chamadas reais da coroutine e das lambdas aninhadas. A auditoria foi acionada novamente: run `46209864026` (https://github.com/oresio/NextGen-Lab/actions/runs/46209864026), em fila no momento do registo; outro run `46209849587` foi acionado pelo commit de atualização do diário e é redundante.
- Ainda não integrar classes nem compilar APK; aguardar nova contagem e verificar a closure com as continuations aninhadas.


## Auditoria de dependências por método — 2026-11-29 (run 46209864026)
- Scanner corrigido para seguir `invokeSuspend`, `invoke` e `create` das coroutines Kotlin. Workflow concluído com sucesso; artefacto `NexTv-3.5.0-Sidstuga-trailer-dependency-audit` (ID `15288319939`, SHA-256 `8a9bd08ec352d1c73ba9e7fad685d5a330dece8e2ccbd23b6f7deea1157e1f89`).
- Resultado: 29.127 métodos, 128.286 arestas de chamadas, 10.243 classes Sidstuga alcançadas e 10.218 ausentes na NexTv. Este conjunto é demasiado amplo para ser uma lista de dependências transplantáveis; a resolução de chamadas virtuais/implementações e código obfuscado sobreaproxima o grafo. Não copiar as 10 mil classes.
- A classe `InAppYouTubeExtractor` tem uma implementação extensa (329 KB em smali) com parsing de respostas YouTube, `Gson`, cliente HTTP Sidstuga (`dl6` e wrappers obfuscados), configuração Watch, sondagem/resolução de URLs, seleção de codecs, cache e coroutines. A implementação não é uma dependência pequena isolada.
- Decisão técnica: não transplantar cegamente o extractor nem as bibliotecas Sidstuga. Próxima etapa é identificar bibliotecas HTTP/JSON e APIs já existentes no APK NexTv e implementar um extractor próprio mínimo compatível, usando o ID `youtubeTrailer` que já existe no modelo VOD. Só reconsiderar transplante se a compatibilidade das dependências for demonstrada por classes concretas e APIs binárias.
- A auditoria não alterou a APK original, não criou APK de teste e não concluiu a integração visual. Alvo continua a ser a página de detalhes VOD em `Kb/k`, não o Home.


## Clarificação visual do utilizador — 2026-11-29
- O trailer na página de detalhes deve fazer parte integrante do banner/backdrop, não ser apresentado como vídeo embutido ou painel independente.
- A superfície de vídeo deve preencher exatamente a área visual do backdrop, sem moldura, caixa, margens ou limites próprios; manter o enquadramento/crop do banner.
- Não apresentar controlos de reprodução, barra de progresso, temporizador, ícones, cabeçalho, título, logótipo/branding do YouTube, marca de água, sugestões ou overlays do YouTube.
- Os elementos próprios da NexTv (clearlogo, sinopse, classificação e restantes metadados) mantêm a posição e composição atuais; o trailer substitui apenas a imagem de fundo.
- O backdrop original fica visível até à primeira frame de vídeo válida e a transição deve ser suave, sem flash preto ou área vazia.
- Requisito visual é obrigatório para o detalhe de filmes e séries; não basta esconder os controlos de uma PlayerView se a superfície continuar a parecer um player separado. Preferir superfície transparente/sem UI, sem foco e sem clique, alinhada ao backdrop.


## Referência visual confirmada — Sidstuga (2026-11-29)
- O utilizador confirmou que a apresentação do trailer na Sidstuga corresponde exatamente ao resultado visual pretendido. A Sidstuga passa a ser a referência visual e funcional direta para o trailer integrado, não apenas uma referência genérica de extração.
- Na NexTv 3.5.0, reproduzir o mesmo efeito visual observado na Sidstuga: vídeo sem interface própria, sem controlos nem branding/elementos YouTube, integrado no banner/backdrop como se fosse o próprio fundo animado.
- Preservar a composição original da NexTv (clearlogo, sinopse, ratings e metadados); transportar apenas o comportamento de reprodução/apresentação do trailer, sem importar o layout completo Sidstuga.
- Validar a correspondência visual lado a lado com a Sidstuga antes de aprovar o teste. A referência técnica já identificada é o composable `d55.l(...)` e a camada de vídeo `c43.g(...)`, incluindo a lógica de primeira frame/transição; continuar a investigar o ciclo de vida e as condições de reprodução dessas funções.


## Reprodução visual Sidstuga — inspeção adicional de Smali (2026-11-29)
- A camada inline do trailer em `c43.g(...)` mantém um estado de primeira frame e anima `trailerFirstFrameAlpha` durante 300 ms. O player é revelado só quando o callback/listener assinala a primeira frame; a superfície é atualizada através de `AndroidView`/Compose e o alpha é aplicado à própria view.
- O callback de atualização `mg` aplica `PlayerView.setResizeMode(4)` (zoom/crop), `setAlpha(...)` e `setScaleX/ScaleY(1.35f)`. Este scale adicional é relevante para o efeito de banner: o vídeo é ampliado para preencher a área visual sem barras laterais/letterbox.
- A factory `voa` cria a `PlayerView` do trailer com `setUseController(false)` e `setKeepContentOnPlayerReset(false)`. Isto confirma que a view de trailer não tem controlos nem conserva um frame antigo durante reset. O helper `mg` não é a factory; apenas atualiza player, resize e transformações.
- A referência visual Sidstuga, portanto, é: camada PlayerView sem controller; crop em modo 4; escala 1.35; alpha 0 até primeira frame, depois fade-in de 300 ms. O backdrop continua por baixo. Na NexTv reproduzir o mesmo efeito no retângulo do banner, mas com superfície de vídeo sem qualquer chrome/overlay e mantendo os elementos da NexTv fora da área de vídeo.
- O `PlayerView` completo não existe no APK NexTv original (a dependência `media3-ui` não foi encontrada no smali NexTv). Para não adicionar UI desnecessária nem aumentar o APK com componentes que não são precisos, preferir uma `SurfaceView`/`TextureView` diretamente ligada ao ExoPlayer, com crop/scale equivalente e alpha controlado pela primeira frame. A NexTv já tem Media3 ExoPlayer.
- A factory visual da Sidstuga foi confirmada; a libertação do ExoPlayer ao sair do composable continua sem prova no código descompilado. Na NexTv implementar explicitamente cancelamento da extração e `stop/clearMediaItems/release` ao trocar item ou sair do detalhe.


## Protocolo de extração YouTube — análise do método real (2026-11-29)
- `fetchPlayerResponse(...)` constrói um pedido POST para `https://www.youtube.com/youtubei/v1/player?key=<API key>`; cabeçalhos incluem `content-type: application/json`, `origin: https://www.youtube.com`, `x-youtube-client-name`, `x-youtube-client-version`, `user-agent` e, quando disponíveis, `x-goog-visitor-id`/cookie.
- Corpo InnerTube contém `videoId`, flags `contentCheckOk`/`racyCheckOk`, objeto `context.client` (varia por `YouTubeClient`) e `playbackContext.contentPlaybackContext.html5Preference = HTML5_PREF_WANTS`.
- A API key e `visitorData` são extraídos da página HTML `https://www.youtube.com/watch?v=<id>` por padrões regex (`getWatchConfig`). O método `ensureWatchConfig` faz cache de configuração.
- O cliente HTTP Sidstuga é um OkHttp reempacotado/obfuscado (`dl6`/`cl6` e wrappers `nv7`, `pv7`, `hn7`); o extractor usa Gson para serializar o body e converter o JSON de resposta em Map. NexTv não contém Gson nem o pacote OkHttp público completo, mas tem Ktor Client e pode usar `org.json`/parser já presente no Android para evitar transplante dessas dependências.
- O método `extractPlaybackSourceInternal` tenta vários perfis `YouTubeClient`, lê `streamingData` (`formats`, `adaptiveFormats`, `hlsManifestUrl`/DASH quando aplicável), classifica candidatos e escolhe URL de vídeo/áudio. A seleção de streams separados é suportada pelo modelo `TrailerPlaybackSource`; para a primeira implementação NexTv priorizar stream progressivo muxed compatível com Media3 e usar HLS/áudio separado como fallback apenas se o player e a implementação estiverem validados.
- Estratégia de portabilidade definida: implementar o POST InnerTube e a leitura de `streamingData` usando HTTP já disponível na NexTv (preferir Ktor Client existente; alternativa `HttpURLConnection` em IO) e parser JSON já disponível, sem importar Gson/OkHttp Sidstuga. Não depender de URL de embed/iframe do YouTube, pois isso introduziria interface/branding e não entregaria a reprodução limpa do banner.
- Antes de fixar o cliente YouTube, auditar a lista de `YouTubeClient` e os campos de contexto/priority do Sidstuga, para selecionar um perfil que funcione no Fire OS. O endpoint e a estrutura do pedido estão confirmados por Smali, mas a estabilidade atual do protocolo ainda terá de ser validada com uma extração real.


## Perfis InnerTube identificados — 2026-11-29
- `InAppYouTubeExtractorKt.<clinit>` declara três perfis: `VISIONOS` (cliente 101, versão 1.02, prioridade 0), `ANDROID` (cliente 3, versão 20.10.35, prioridade 1; Android 14/MOBILE; user-agent `com.google.android.youtube/20.10.35 ...`), e `IOS` (cliente 5, versão 20.10.1, prioridade 2).
- Os cabeçalhos base Sidstuga incluem `Accept-Language: en-US,en;q=0.9` e user-agent de Chrome/Android TV. Para NexTv/Fire OS, testar primeiro perfil ANDROID, mantendo fallback IOS apenas se necessário; não assumir que o perfil VisionOS é compatível.
- Para a primeira versão, manter o extractor focado em obter URL de reprodução que Media3 consiga abrir diretamente; não implementar a complexa escolha de codecs/resolução do Sidstuga antes de confirmar a primeira reprodução. Se só existirem formatos adaptativos separados, implementar sincronização de áudio/vídeo numa fase seguinte.


## Auditoria das bibliotecas NexTv e caminho de integração — 2026-11-29
- Verificado o Smali original disponível localmente: `androidx.media3.exoplayer.ExoPlayer` está presente; não foi encontrada a classe `androidx.media3.ui.PlayerView`. Existem apenas classes isoladas `androidx.media3.ui`, pelo que a integração visual deve usar `SurfaceView`/`TextureView` diretamente, não depender de PlayerView.
- A pesquisa por classes de rede mostrou que o APK não contém o pacote completo `io.ktor.client` (só classes pontuais de Ktor utils) nem Gson; as classes `okhttp3` identificáveis são residuais/limitadas e não demonstram uma API OkHttp pronta a reutilizar. Não assumir que existe um Ktor Client disponível.
- A opção mínima compatível com o Android é `HttpURLConnection` em executor/dispatcher IO e `org.json.JSONObject` (framework Android), sem adicionar bibliotecas. O APK já possui verificações/referências a `android.permission.INTERNET` e `ACCESS_NETWORK_STATE`; validar o manifesto no passo de rebuild.
- Sidstuga `fetchPlayerResponse` confirmado: POST `https://www.youtube.com/youtubei/v1/player?key=<key>`, headers `content-type`, `origin`, `x-youtube-client-name`, `x-youtube-client-version`, `user-agent`, `x-goog-visitor-id` opcional e cookie opcional. Body contém `videoId`, `contentCheckOk=true`, `racyCheckOk=true`, `context.client` e `playbackContext.contentPlaybackContext.html5Preference=HTML5_PREF_WANTS`.
- `ensureWatchConfig` obtém a página `https://www.youtube.com/watch?v=dQw4w9WgXcQ&hl=en`, extrai `INNERTUBE_API_KEY` e `VISITOR_DATA` por regex, usa uma API key de fallback e guarda a configuração. Para evitar depender do vídeo de fallback, a implementação NexTv deve obter config a partir da própria página do trailer e atualizar cache com TTL limitado.
- O método `extractPlaybackSourceInternal` não foi reconstruído pelo JADX, mas o Smali mostra a sequência de controlo: normaliza ID, verifica cache, obtém WatchConfig, percorre `CLIENTS`, chama `fetchPlayerResponse`, verifica `playabilityStatus.status`, recolhe candidatos e escolhe a fonte; há tratamento específico para `LOGIN_REQUIRED`/visitor stale. Os detalhes completos de seleção adaptativa continuam por reconstruir, por isso não declarar suporte a streams separados até ser testado.
- O repositório GitHub `oresio/NextGen-Lab` não contém o código-fonte da aplicação NexTv 3.5.0. O diretório `app/` é o projeto experimental `app.nextgen.lab`, já excluído como fonte para esta integração. A via disponível é patch da APK original com apktool/Smali, como já usado no workflow `nextv-3.5.0-focus-patch.yml`, mantendo verificação SHA-256 e assinatura de projeto.
- Âmbito vigente (corrige notas antigas contraditórias no diário): o utilizador pediu explicitamente o trailer no ecrã de detalhes de filmes/séries (`Kb/k`, `VodDetailsScreen.LoadedContent`), não no Home. As notas antigas que dizem Home são históricas e não devem orientar o patch atual.
- Estado: investigação técnica avançou, mas ainda não existe código de extractor NexTv, patch Smali da UI, APK `NexTv_3.5.0_teste_01` ou validação Fire TV. Próxima etapa real é criar uma alteração pequena e isolada para extractor + view sem controlos e integrar no composable de detalhe; não usar o app experimental como substituto.


## Primeira implementação isolada — 2026-11-29
- Criado `tools/nextv350-patches/src/app/nextv/trailer/YouTubeTrailerExtractor.java`: protótipo InnerTube usando apenas `HttpURLConnection` e `org.json`, sem bibliotecas externas. Obtém `INNERTUBE_API_KEY` e `VISITOR_DATA` da página do próprio vídeo, faz POST com perfil Android, valida `playabilityStatus`, seleciona stream progressivo com URL direta e usa HLS como fallback. Cache LRU de 64 IDs/3 h. Não escolhe `adaptiveFormats` sem mux áudio/vídeo, para não produzir trailer sem som.
- Criado `tools/nextv350-patches/src/app/nextv/trailer/TrailerBannerView.java`: camada `FrameLayout` + `SurfaceView`, ligada ao Media3 ExoPlayer por reflexão para não adicionar dependências de compilação. Sem controlos, clique ou foco; som ligado; escala 1,35; alpha 0 até `onRenderedFirstFrame` e fade 300 ms; autoplay apenas em modo TV e com deadline de 5 s desde a seleção; cancelamento de extração e `stop/clearMediaItems/release` ao trocar ou sair.
- Criado workflow `.github/workflows/nextv-3.5.0-trailer-prototype.yml` para compilar os dois componentes contra Android 35, converter para DEX e validar os descritores. Run `46245154847` iniciado; ainda sem resultado no momento desta nota.
- Limitações ainda abertas antes de integrar: o extractor só usa streams progressivos com URL direta ou HLS; não implementa decipher de `signatureCipher` nem sincronização adaptativa separada. O protótipo ainda não está ligado ao composable `Kb/k`/`VodDetailsScreen`; ainda não foi gerada APK NexTv de teste. A integração tem de adicionar a view como camada exatamente sobre o backdrop, sem mexer nos elementos do banner. Só depois de compilar e validar a extração real será criado `NexTv_3.5.0_teste_01`.


## Ligação do protótipo ao composable de detalhe — 2026-11-29
- Criado `TrailerCompose.java`, ponte para obter o `youtubeTrailer` do modelo atual (`Ca/l.P() -> md/f.Q() -> md/k$c.getValue()`) e fornecer callbacks `Function1` à ponte `u1/e.a` (`AndroidView`) já existente na NexTv. O acesso ao modelo é feito por reflexão para não introduzir dependências obfuscadas na compilação.
- Criado `tools/nextv350-patches/patch_detail_trailer.py`: valida a estrutura conhecida de `Kb/k.smali` e injeta o `AndroidView` imediatamente após o primeiro `Lf5/t.a` (imagem backdrop), reutilizando o modificador de backdrop e o composer atuais. O poster e restantes elementos de detalhe permanecem depois/acima da camada de vídeo.
- A injeção preserva os registos de Compose que são usados mais tarde no método (`v3` blur state e `v4` scroll state); callbacks e argumentos são colocados em registos livres que são posteriormente reinicializados pelo método original. Flags Compose ajustadas para `0x1b6` com defaults `0`, à semelhança de chamada `AndroidView` existente no próprio APK.
- Primeira compilação DEX falhou porque o javac gerou `LambdaMetafactory` para lambdas Java e D8 não encontrou a implementação de bootstrap no Android bootclasspath. As lambdas foram substituídas por classes anónimas e o build regressou a source/target 8 (compatível com JDK 17 e sem invokedynamic). Runs anteriores falhados são apenas tentativas de compilação; run atual de APK teste é `46245551710`.
- O workflow `nextv-3.5.0-trailer-test01.yml` descarrega a APK original e verifica SHA-256, injeta a camada no detalhe, compila os helpers para DEX, acrescenta `smali_classes6`, reconstrói, zipalign, assina com o keystore de projeto e compara o certificado original. Nome esperado do artefacto: `NexTv_3.5.0_teste_01.apk`.
- Limitações que ainda exigem validação: o extractor mínimo não implementa decipher de `signatureCipher` nem mux de formatos adaptativos separados; usa formatos progressivos com URL direta e HLS como fallback. A extração YouTube real ainda não foi exercitada num dispositivo; a APK teste, mesmo que compile, não pode ser declarada funcional sem instalação/teste Fire TV. A opção de desligar trailers nas Definições ainda não foi integrada nesta primeira passagem.


## Mapeamento das APIs Media3 ofuscadas — 2026-11-29
- Confirmado no Smali que R8 ofuscou os nomes de métodos Media3: `ExoPlayer.Builder` é `androidx.media3.exoplayer.ExoPlayer$b`, o construtor recebe `Context` e `h()` cria a instância.
- Interface `ExoPlayer` mantém `release()` e `L(LL2/b)` regista o AnalyticsListener. A interface de player `C2.B` contém `p(SurfaceView)` (surface de vídeo), `u(List,int,long)` (lista de media items), `a()` (prepare), `w(boolean)` (playWhenReady) e `stop()`.
- O MediaItem de reprodução é `C2.t`; `C2.t.b(String)` constrói o item a partir do URL. `C2.I` é metadata de playlist e não deve ser usado como MediaItem.
- AnalyticsListener ofuscado é `L2.b`; o callback `N(LL2/b$a,Object,long)` corresponde ao evento com objeto/frame renderizado e é usado para revelar o vídeo. A camada Java foi atualizada para usar estes nomes binários reais; não utilizar `setVideoSurface`, `setMediaItem`, `prepare`, `setPlayWhenReady` ou `addAnalyticsListener` por nome público, porque não existem assim na APK.
- Esta descoberta corrige a implementação inicial que refletia nomes públicos de Media3. O run atual com o mapeamento corrigido é `46245916047`.


## Compilação DEX e primeiro rebuild da APK — 2026-11-29
- Workflow `nextv-3.5.0-trailer-prototype.yml` concluiu com sucesso (run `46245916029`): os três helpers compilam em Java 8, D8 produz DEX e a verificação de strings/descriptors passa. Artefacto `NexTv-3.5.0-trailer-prototype-dex` foi publicado.
- O primeiro rebuild de integração (`46245677290`) passou a descodificação da APK original, patch do composable e compilação do helper DEX; falhou na assembleia Smali porque a invocação Compose usava seis registos numa instrução `invoke-static` limitada a cinco. A chamada foi convertida para `invoke-static/range` com registos contíguos, preservando o estado `v3` e o estado de scroll `v4`.
- O workflow de teste foi alterado para adicionar `classes6.dex` diretamente ao APK reconstruído, sem depender de um jar baksmali standalone; o DEX é armazenado sem compressão e depois alinhado com zipalign.
- Mapeamento de Media3 corrigido para os nomes reais obfuscados da NexTv: builder `ExoPlayer$b.h()`, Surface `C2.B.p(SurfaceView)`, media list `C2.B.u(List,int,long)`, prepare `C2.B.a()`, playWhenReady `C2.B.w(boolean)`, MediaItem `C2.t.b(String)`, analytics listener `L2.b`/`ExoPlayer.L(...)` e callback de primeira frame `N(...)`.
- Run atual com a invocação `invoke-static/range` corrigida: `46245970957`. Ainda falta reconstruir/assinar e obter o artefacto `NexTv_3.5.0_teste_01.apk`; depois disso é necessário instalar e testar no Fire TV. Não marcar concluído com base apenas na compilação DEX.


## Assinatura dos testes — esclarecimento (2026-11-29)
- O primeiro APK de integração (`46245970957`) foi reconstruído, zipalign e assinado com sucesso; a etapa final falhou apenas porque o workflow comparava o certificado de teste com o certificado oficial da APK original.
- Certificado da APK original R2: `97b94044b324ade7809745a2acb1bfa73c14304db472e13fb98cc36c5cc9b1ec`.
- Certificado da chave de testes do projeto (mesma secret `SIGNING_KEYSTORE` usada nas compilações anteriores): `61ce9688a70eef0436eb31e1b2dfb3b7f6899d8ccca80d44e07fce616d110473`.
- Esta diferença é esperada: a APK oficial original não foi assinada pela chave privada de teste do projeto. Para manter a capacidade de atualizar por cima das APKs de teste anteriores, o teste deve continuar a ser assinado pela chave do projeto e a validação passa a comparar com o fingerprint estável dessa chave, não com o certificado oficial. Isto não permite atualizar por cima da APK oficial intacta; essa limitação é inerente à assinatura Android.
- Workflow ajustado no commit `4e1497350bdaac5bd65a81dcaa95cbce38680f57`; nova execução `46246180555`. O APK anterior foi produzido mas não publicado como artefacto porque a validação de certificado terminou com erro.


## APK de teste 01 gerada — 2026-11-29
- Run GitHub Actions `46246180555` terminou com sucesso. Artifact ID `15303304334`, nome `NexTv_3.5.0_teste_01`, 29.026.831 bytes no ZIP de artefacto.
- APK reconstruída a partir da original verificada por SHA-256, patch `Kb/k` aplicado, helpers compilados e incluídos como `classes6.dex`, zipalign concluído, assinatura v2/v3 verificada e fingerprint da chave de teste confirmado (`61ce9688a70eef0436eb31e1b2dfb3b7f6899d8ccca80d44e07fce616d110473`). SHA-256 da APK: `cafc4d1c66765f1ad3c4d79530296ae306661985e19c2b3818c5a420c3eeac25`.
- A APK de teste foi descarregada para o ambiente e verificada como ZIP/APK íntegro; contém `classes.dex` até `classes6.dex`. Ainda não foi instalada num Fire TV nesta sessão.
- Importante: a chave de teste permite atualizar por cima de builds anteriores assinados com a chave do projeto; não permite atualizar por cima da APK oficial intacta, cujo certificado é diferente. Se o dispositivo estiver a executar a versão de teste anterior, deve aceitar a atualização.
- Estado da funcionalidade: a primeira integração visual e de player está empacotada no `teste_01`; falta validar a extração real do YouTube e a reprodução no Fire TV. O extractor inicial não descodifica `signatureCipher` nem sincroniza streams adaptativos separados, e a opção para desativar trailers nas Definições ainda não foi acrescentada. Não declarar funcionalidade concluída antes do teste de dispositivo e da correção dessas limitações, se forem observadas.



## Correção da posição do trailer — 2026-11-29
- O utilizador reportou que o `teste_01` abre, mas fecha ao entrar nos detalhes de filmes/séries. Não foi possível recolher logcat no Fire TV.
- Foi confirmado que a integração anterior estava no local errado: `patch_detail_trailer.py` injetava o AndroidView imediatamente após a primeira imagem Coil do composable `Kb/k`, antes da conclusão do cabeçalho com clearlogo, banner, sinopse e metadados. Esta sobreposição não respeitava a ordem visual pedida e é uma causa plausível de conflito na composição.
- A nova integração deixa de modificar `Kb/k.smali`. O patch passa a inserir um item independente chamado `TrailerInline` na LazyColumn do detalhe, imediatamente depois do item `VodDetailsHeader`, que chama `Nb/m.f(...)` para renderizar o cabeçalho completo. Assim, o trailer é composto depois do logótipo, banner, sinopse e metadados, e não entre as imagens do cabeçalho.
- `TrailerCompose.lazyItem(state)` fornece o callback `Function3` da LazyColumn e chama `AndroidView` apenas quando o novo item é composto. A view recebeu altura inicial de 240 dp.
- Alterações commitadas:
  - patch Smali: `6ac0fc18ca8a6c3a1c09967a471fb57e2dd965e3`
  - ponte Compose: `6a4906199a61f25871e40eabb7ab371e606c58a9`
  - dimensão da view: `411184eb9abf7324f897ffe92ec5c026429060ff`
  - workflow com nomenclatura `teste_02`: `f9923ad0d094214414e69e726f19225e3d6971be`
- Workflow de build em execução na revisão `411184eb9abf7324f897ffe92ec5c026429060ff` (run `46256522469`). A validação Smali/DEX e a APK final ainda estão pendentes. Não entregar como funcional até build bem-sucedida e novo teste no Fire TV.



## Requisito visual corrigido — trailer dentro do banner (2026-11-29)
- O utilizador esclareceu explicitamente: o trailer deve abrir dentro do banner/backdrop original, não como uma secção abaixo do cabeçalho.
- Comportamento visual pretendido: manter a composição atual do banner (imagem/backdrop, clearlogo, sinopse e metadados) no mesmo local e nas mesmas posições; o vídeo ocupa apenas a área de imagem/backdrop, como camada de fundo, ficando os elementos informativos existentes por cima. Manter a imagem até à primeira frame válida e depois fazer crossfade.
- A proposta anterior de inserir `TrailerInline` como novo item da LazyColumn depois de `VodDetailsHeader` está incorreta para este requisito e NÃO deve ser usada nem entregue. O build associado a essa abordagem não deve ser considerado candidato de teste.
- Auditoria do Smali confirma que `Kb/k$b.c(LCa/q;LH/w;)` constrói a LazyColumn e insere `VodDetailsHeader` seguido por filas de episódios/atores/recomendações. Inserir um item depois do header colocaria o vídeo abaixo do banner, exatamente o que o utilizador não pretende.
- `Kb/k.k(...)` é o composable `VodDetailsScreen.LoadedContent`; contém a chamada Coil do backdrop (primeira chamada `Lf5/t.a`, alimentada por `LCa/q.f()`) e a chamada Coil do poster (segunda chamada). A composição utiliza uma coluna vertical (`LH/B.b` configura orientação Vertical), pelo que simplesmente colocar outro `AndroidView` após a primeira imagem não garante sobreposição e não deve ser repetido.
- Próximo passo técnico: reconstruir o bloco de backdrop como uma única camada composta (imagem original + SurfaceView do trailer) ou envolver explicitamente a imagem e o vídeo num Box overlay, mantendo o mesmo bounds/modifier do backdrop e a ordem z correta. O clearlogo/sinopse/metadados permanecem fora dessa camada e acima dela. Só depois desta alteração correta criar uma nova APK numerada `NexTv_3.5.0_teste_02`.
- Não entregar a APK produzida pela abordagem LazyColumn. Não declarar concluído sem compilar e testar no Fire TV.


### Integração do trailer dentro do backdrop — 2026-11-29
- Descartada definitivamente a inserção como item da LazyColumn. O patch novo atua em `Kb/k`, substituindo a chamada Coil do backdrop original por um único `AndroidView` com o mesmo modifier Compose.
- O novo `TrailerBannerView` é um `FrameLayout` com duas camadas: `ImageView` para o backdrop original e `SurfaceView` para o trailer. A superfície de vídeo começa transparente e só aparece após o callback da primeira frame, com fade de 300 ms.
- A altura do componente é calculada a partir da proporção real da imagem descarregada (fallback 16:9), respeitando constraints de altura exatas do Compose. O vídeo não cria uma nova linha nem uma nova secção.
- A extração do trailer e a descarga do backdrop correm em workers separados. A troca de conteúdo cancela a extração anterior, invalida callbacks antigos e liberta o ExoPlayer anterior.
- Ficheiros alterados: `patch_detail_trailer.py`, `TrailerBannerView.java`, `TrailerCompose.java`. O patch conserva a segunda chamada Coil existente e substitui apenas a primeira chamada do backdrop.
- Commit de integração: `f9152fca34093def626c5c56ad942086ed2af133`.
- Build de validação iniciado: run `46257396106` — [GitHub Actions](https://github.com/oresio/NextGen-Lab/actions/runs/46257396106). O build isolado dos helpers também foi iniciado no run `46257396087`.
- Estado: implementação em validação de compilação/patch. Ainda não existe APK teste_02 validada nem teste em Fire TV. Não marcar como concluído. A preferência de ativar/desativar trailers continua pendente.


### Build NexTv_3.5.0_teste_02 — 2026-11-29
- Workflow concluído com sucesso: run `46257396106` — [GitHub Actions](https://github.com/oresio/NextGen-Lab/actions/runs/46257396106).
- Patch do backdrop aplicado com sucesso; helpers Java compilados; APK reconstruída, alinhada, assinada e verificada pelo `apksigner`.
- Artefacto: `NexTv_3.5.0_teste_02`, ID `15308596897`.
- APK: `NexTv_3.5.0_teste_02.apk`, 30.038.261 bytes.
- SHA-256: `f66ecb4fe5387ae84154986787658d60aa15bb51db9ee6d7317032659da9b85f`.
- ZIP do artefacto validado sem erros; DEX adicionais presentes até `classes6.dex`; os helpers `TrailerBannerView` e `TrailerCompose` estão incluídos. Não foi encontrada a antiga etiqueta `TrailerInline` no DEX.
- Estado: build concluída, mas ainda **não instalada nem testada num Fire TV**. A validação visual do alinhamento e da sobreposição continua pendente.
- Instalação: assinada com a chave de teste do projeto. Pode atualizar uma build de teste assinada com a mesma chave; não pode atualizar diretamente a APK oficial original assinada com certificado diferente.


### Regressão reportada na teste_02 e correção em teste_03 — 2026-11-29
- O utilizador reportou dois problemas na `teste_02`: a navegação deixou de mudar de ecrã ao mover o foco sem carregar OK; e a app fecha ao abrir detalhes de filmes/séries.
- Causa confirmada da regressão de navegação: o workflow da `teste_02` reconstruía sempre a APK original e só aplicava `patch_detail_trailer.py`; não reaplicava o patch de navegação on-focus já existente em `apply_focus_navigation.py`. Assim, o comportamento acordado de abrir o separador quando recebe foco ficou ausente na APK de teste. A workflow `teste_03` passa agora a aplicar ambos os patches à mesma APK original.
- Salvaguardas acrescentadas à camada do banner: bloquear foco e acessibilidade nos descendentes (incluindo SurfaceView), impedir a vista de reter foco, downsample do backdrop para reduzir pressão de memória, e ciclo de vida seguro se Compose destacar/reatar a vista (não encerrar os executores em detach).
- Criada classe `TrailerDiagnostics`, que grava eventos e stack traces de exceções fatais em `NexTv_trailer_debug.log` na pasta externa privada da aplicação (fallback para filesDir), preservando o handler de exceções anterior.
- Workflow `nextv-3.5.0-trailer-test01.yml` atualizado para produzir `NexTv_3.5.0_teste_03`, aplicar os dois patches e compilar `TrailerDiagnostics.java`.
- Estado: build `teste_03` em validação. A causa exata do fecho ao abrir detalhes ainda não está confirmada sem stack trace; não declarar resolvido até a APK compilar e o utilizador validar no Fire TV.



### Diagnóstico acessível em Documents/Nextv — 2026-11-30
- O utilizador confirmou que o Fire OS restringe o acesso à pasta `Android/data`; foi pedido que o log fique disponível automaticamente na pasta pública `Documents/Nextv`.
- `TrailerDiagnostics.java` foi atualizado para manter a cópia privada existente e espelhar cada entrada do log para `Documents/Nextv/NexTv_trailer_debug.log` através do MediaStore, usando `Environment.DIRECTORY_DOCUMENTS` e `RELATIVE_PATH`. A pasta `Nextv` e o ficheiro são criados automaticamente, sem pedir acesso direto a `Android/data`.
- O URI MediaStore é guardado em SharedPreferences para reutilização; se ficar inválido, o código tenta criar novamente o registo.
- O utilizador esclareceu que o nome físico da pasta Android é `Documents`; `Environment.DIRECTORY_DOCUMENTS` já resolve para esse nome, independentemente do idioma apresentado pelo gestor de ficheiros.
- Commit do código de diagnóstico: `7eb5c8db49fa2daa17c682a3241528338f967337`.
- Workflow atualizado para gerar `NexTv_3.5.0_teste_05` e publicar a APK na R2 e numa GitHub Release: commit `f6296413bf6964ad7de92423dfaee246b7fc196f`.
- Ainda falta confirmar a execução do workflow, obter a APK e testar no Fire TV se o ficheiro é criado e atualizado em `/storage/emulated/0/Documents/Nextv/NexTv_trailer_debug.log`. Não declarar o acesso público validado até esse teste.


## Alteração de âmbito — 2026-12-01: trailers nos ecrãs principais

O utilizador alterou explicitamente o destino da funcionalidade. Esta decisão substitui as instruções históricas anteriores que colocavam o trailer nos detalhes.

### Âmbito atual obrigatório
- **Início:** trailer no banner/destaque principal.
- **Filmes:** trailer no banner/destaque do ecrã de filmes.
- **Séries:** trailer no banner/destaque do ecrã de séries.
- **Detalhes de filmes/séries:** não incluir trailer. Não aplicar qualquer patch em `Kb/k`, `VodDetailsScreen.LoadedContent` ou no banner dos detalhes.
- Manter o layout e a navegação da NexTv 3.5.0. O patch de navegação por foco que foi validado pelo utilizador deve continuar aplicado.
- Requisitos de reprodução mantêm-se: Fire TV autoplay após 5 s com som; telemóvel sem autoplay; imagem de backdrop fica até à primeira frame; troca de item cancela extração e liberta o player anterior; preferência para ativar/desativar trailers.

### Sidstuga — auditoria dos DEX originais concluída
- Novo workflow: `.github/workflows/sidstuga-trailer-smali.yml`.
- Commit do workflow: `e8d6f22e4bf2eea15cf74fe131c3bb48afb74ea9`.
- Run: `46557583103`, concluído com sucesso.
- Job: `142336447850`, todos os passos concluídos com sucesso.
- Artifact: `sidstuga-trailer-smali-audit`, ID `15444043266`, 59.512.153 bytes (ZIP externo; contém ZIP de relatório interno).
- O workflow descarregou o ZIP original de R2 `sources/nextv/3.5.0/sidstuga-firetv.zip`, desmontou os dois DEX originais com baksmali e executou JADX.
- Foram gerados 14.687 ficheiros Smali e identificados 47 ficheiros com referências de trailer.
- O método `InAppYouTubeExtractor.extractPlaybackSourceInternal(...)`, que o JADX não conseguia reconstruir, está integralmente presente no Smali original. O corpo contém a lógica de vários clientes YouTube, validação de `playabilityStatus`, leitura de `streamingData`, análise de `formats` e `adaptiveFormats`, seleção de vídeo/áudio, candidatos HLS e progressive, teste de alcançabilidade e cache.
- `TrailerPlaybackSource` contém `videoUrl` obrigatório e `audioUrl` opcional.
- `YoutubeChunkedDataSourceFactory` lê streams YouTube por segmentos HTTP range (10 MiB por segmento).
- O composable Sidstuga `d55.l(...)` é o player inline reutilizável do hero/banner. Usa o ID de trailer do item selecionado, cria/reutiliza ExoPlayer separado, faz crossfade `trailerCrossDissolveAlpha` (480 ms), e só revela o vídeo depois da primeira frame através de `c43.g(...)` / `trailerFirstFrameAlpha` (300 ms).
- A coroutine `an3` chama `extractPlaybackSource(..., 1080, true, "rail-hero", true, ...)`; ao mudar o ID do item, a composição atualiza a extração e o estado de reprodução. O player fica sem controlos.
- As referências a `d55.l` aparecem em vários chamadores de conteúdo/rails, incluindo `um3`, `cu7`, `yv5` e `vfa`. A integração Sidstuga confirma que o player é uma camada do hero, não uma secção de detalhes.
- O código Java descompilado é útil para compreender o fluxo de UI; para o extractor, usar o Smali original como fonte de verdade.

### Compatibilidade Media3 — diferença que impede cópia direta
- NexTv 3.5.0 contém Media3 **1.6.1** (confirmado em `androidx/media3/exoplayer/h.smali`).
- Sidstuga contém Media3 **1.11.1** (confirmado nas classes ExoPlayer, por exemplo `sw2.smali`).
- Não copiar classes Media3 da Sidstuga nem substituir a biblioteca da NexTv. O player deve ser implementado sobre o Media3 1.6.1 já incluído na NexTv.
- Também não importar cegamente todas as classes obfuscadas do extractor Sidstuga: muitos descritores pertencem a bibliotecas e dependências internas da Sidstuga e podem colidir com classes NexTv. Portar a lógica do extractor para código próprio e APIs disponíveis na NexTv, preservando o algoritmo e os comportamentos úteis.

### NexTv — estado de localização do UI
- `xb/g.g(...)` é o wrapper `HomeScreen.kt:16`, que cria o presenter/navigator `vc/f`; não é o próprio banner.
- `Ab/g.g(...)` é o wrapper `VodScreen.kt:16`, que recebe o tipo `md/j` (`Movie` ou `Series`) e encaminha para `vc/i`; não é o próprio banner.
- O primeiro alvo de imagem anteriormente identificado, `Kb/k`, é exclusivamente o detalhe VOD e está agora fora do âmbito.
- A pesquisa das chamadas Coil na NexTv não revelou um banner Home/Movies/Series no mesmo caminho; a lista de chamadas Coil está sobretudo em cartões, previews e detalhes. É necessário identificar o composable visual correto através da decompilação completa do código NexTv, sem inferir que `xb/g` ou `Ab/g` são o banner.
- Workflow de análise NexTv atualizado para procurar `Hero`, `Banner`, `Carousel`, `Featured`, `Spotlight`, `youtube_trailer_id`, `HomeScreen` e `VodScreen`: `.github/workflows/nextv-3.5.0-analysis.yml`.
- Commit: `75a53ddbf6f0cfb2e702216e2fd02a66037b396c`.
- Run: `46558986154`, estava em execução na última consulta. Obter o artifact `nextv-3.5.0-analysis` quando terminar e mapear os componentes visuais reais de Início, Filmes e Séries.

### Próximos passos — não saltar etapas
1. Obter e analisar o artifact do run `46558986154`; localizar os composables que desenham o banner real de Início e o banner/hero partilhado pelos ecrãs Filmes/Séries.
2. Confirmar se Filmes e Séries partilham o mesmo composable e identificar como cada banner recebe o item destacado, backdrop, clearlogo e trailer ID.
3. Portar o algoritmo Sidstuga do extractor para Java compatível com as dependências atuais da NexTv, incluindo streams adaptativos separados e HLS, sem copiar Media3 1.11.1 nem dependências obfuscadas cegamente.
4. Implementar um componente de hero reutilizável, isolado do player VOD, ligado ao Media3 1.6.1 da NexTv; só depois ligar o componente aos três ecrãs.
5. Remover qualquer integração de trailer dos detalhes; não modificar o layout do detalhe nem introduzir um item na sua LazyColumn.
6. Compilar uma APK com a numeração sequencial `NexTv_3.5.0_teste_08` (ou seguinte se o número tiver sido usado), validar assinatura/instalação e só declarar concluído depois do teste Fire TV.

### Estado atual
- [x] Âmbito alterado para Início, Filmes e Séries; detalhes excluídos.
- [x] Recuperado o método extractor Sidstuga a partir dos DEX originais.
- [x] Confirmada a arquitetura de player inline hero Sidstuga.
- [x] Confirmada diferença Media3 1.6.1 (NexTv) vs 1.11.1 (Sidstuga).
- [ ] Identificar os composables de banner reais da NexTv para os três ecrãs.
- [ ] Portar extractor e player para APIs NexTv.
- [ ] Integrar e compilar APK de teste.
- [ ] Validar no Fire TV.


### NexTv — ponto real de integração do hero identificado

A análise da decompilação completa (JADX) identificou finalmente o banner de fundo partilhado pelos ecrãs principais:

- `p396tc/i.e(...)` é o `TvScaffold` usado pelos wrappers `HomeScreen` (`xb/g`) e `VodScreen` (`Ab/g`).
- O `TvScaffold` chama `ScaffoldBackground`, método Smali `wc/g.f(Modifier, tc/j state, tc/j$c background, Composer, ...)`.
- Este componente desenha o backdrop selecionado e mantém o clearlogo, sinopse e metadados sobrepostos. É o ponto certo para colocar o vídeo como primeira camada do mesmo Box, por baixo dos elementos existentes.
- O estado de navegação `tc/j.j()` identifica Home através de `tc.j$e$b`; os ecrãs de catálogo usam `tc.j$e$c` cujo grupo é `fd.g` (`VodGroup`). A integração pode assim ser limitada a Home e a grupos VOD (Filmes/Séries), sem ativar em outros ecrãs.
- O builder do fundo `tc/j.d(md/f, Continuation)` recebe o modelo VOD focado. `md/f.Q()` devolve o trailer YouTube (`md/k`), e `md/f.a()` devolve o identificador do item. Foi criada `TrailerSelectionRegistry` para associar esse identificador ao ID YouTube, sem alterar a classe Parcelable de background.
- Novo patch `tools/nextv350-patches/patch_home_hero_trailer.py`:
  1. Regista o trailer do item selecionado em `tc/j.d`.
  2. Insere `TrailerCompose.hero(...)` como primeiro filho do Box em `wc/g.f`.
  3. Não toca em `Kb/k` nem na LazyColumn dos detalhes.
- Os pontos de inserção foram validados localmente contra os Smali originais; ambos os anchors foram encontrados e as chamadas foram inseridas nos métodos esperados.
- A ponte `TrailerCompose.hero` só permite `Home` ou `VodGroup`; consulta o ID registado e o backdrop do item atual, e não cria AndroidView se o item não tiver trailer.

### Extractor e player — primeira adaptação compilada

- Criados `TrailerPlaybackSourceV2.java` e `SidstugaCompatibleExtractor.java`.
- A versão adaptada usa vários perfis InnerTube (visionOS, Android e iOS), tenta formatos progressive/adaptive, seleciona vídeo H.264 até 1080p, seleciona áudio, e tem fallback para variantes HLS.
- `TrailerPlaybackSourceV2` mantém `videoUrl` e `audioUrl` separados.
- `TrailerBannerView` passou a chamar o novo extractor e, quando há áudio separado, constrói duas fontes Media3 e usa `W2.P` (MergingMediaSource) com o Media3 1.6.1 da NexTv. Para URLs muxed/HLS mantém uma única fonte.
- A implementação não importa classes Media3 da Sidstuga. O player continua isolado do player VOD principal.
- Workflow de compilação isolada `.github/workflows/nextv-3.5.0-trailer-prototype.yml` atualizado para compilar todos os Java do módulo.
- Run de compilação: `46560563963`, job `142346655927`, conclusão **success**. O DEX gerado contém `SidstugaCompatibleExtractor`, `TrailerPlaybackSourceV2`, `TrailerSelectionRegistry` e a ponte de UI.
- Esta compilação valida apenas a compilação Java/D8; ainda não valida a execução no Fire TV.

### Próximo APK de teste

- Workflow criado: `.github/workflows/nextv-3.5.0-hero-trailer-test09.yml`.
- Nome previsto: `NexTv_3.5.0_teste_09.apk`.
- O build aplica o patch de navegação por foco, o novo patch de hero, compila os helpers em `classes6.dex`, reconstrói e assina com o certificado habitual.
- O teste verifica explicitamente que não existe patch `TrailerCompose.backdrop` em `Kb/k.smali`.
- Ainda não considerar esta versão validada: é necessário que o workflow termine, que a APK seja instalada e que o utilizador teste os três ecrãs na Fire TV.


### Teste 09 — APK criada e publicada

- Workflow: `nextv-3.5.0-hero-trailer-test09.yml`
- Run: `46562073645`; job `142351784914`; conclusão **success**.
- A compilação aplicou o registo do trailer no modelo VOD focado e chamou a ponte no mesmo local do backdrop original do `ScaffoldBackground`, mantendo a imagem nativa por baixo como fallback.
- A integração não altera `Kb/k` (detalhes). O patch de navegação por foco foi mantido.
- Compilação Java/D8 concluída; `classes6.dex` incluído no APK (50.108 bytes).
- Assinatura verificada com o certificado habitual do projeto: SHA-256 `61ce9688a70eef0436eb31e1b2dfb3b7f6899d8ccca80d44e07fce616d110473`.
- APK publicada: `NexTv_3.5.0_teste_09.apk`, 30.042.357 bytes.
- Release: https://github.com/oresio/NextGen-Lab/releases/tag/nextv-3.5.0-teste-09
- SHA-256 do asset publicado: `0134f38759708fa610da831e1947511c0aa4d3bc669af2333c0354244c6a4887`. A verificação de download da release confirmou que o APK descarregado coincide com o ficheiro `.sha256` publicado.
- Estado: build e assinatura validados; **ainda falta instalar e testar no Fire TV**. Confirmar: abertura dos detalhes sem crash; trailer no Início, Filmes e Séries; clearlogo/sinopse/metadados visíveis; mudança de item sem reprodução antiga; som e autoplay aos 5 segundos.
- Falta ainda ligar a preferência de ativar/desativar trailers à interface de Definições antes de declarar a funcionalidade concluída.


### Auditoria do teste 09 — 2026-12-01
- O utilizador testou a APK e confirmou que o trailer não aparece, sem crash ou erro visível. O teste 09 fica classificado como compilação/assinatura validadas, mas funcionalidade não validada.
- Revisão do código fonte do patch revelou que o anchor usado em patch_home_hero_trailer.py é a chamada Lx/k;->a no fim de wc/g.f. Na decompilação Java da NexTv, esta chamada corresponde ao elemento k.a(...) no fim do conteúdo do ScaffoldBackground, depois do backdrop, título e restantes elementos. Portanto, o comentário do patch que diz inserir o vídeo como primeiro filho não está demonstrado pelo anchor atual; é necessário auditar os registos Smali e mover a camada de vídeo para a posição correta no Box, mantendo o texto/clearlogo por cima.
- A revisão de SidstugaCompatibleExtractor.java confirmou uma lacuna funcional: o método collect() ignora todos os formatos sem campo url, incluindo os que chegam como signatureCipher. Não existe atualmente descodificação da assinatura nem do parâmetro n. O extractor original Sidstuga inclui lógica adicional para obter e resolver candidatos e URLs alcançáveis; o port atual não é equivalente e não pode ser considerado um port completo.
- A API de AndroidView usada (u1.e.a(Function1, Modifier, Function1, Composer, int, int)) foi confirmada na decompilação NexTv. O método existe, mas a posição e o Modifier passados pelo patch ainda precisam de validação no Smali real.
- Criado workflow de auditoria .github/workflows/nextv-3.5.0-trailer-audit.yml, commit fdc777cb7802b9748ab586cb141d15121c6de60d, para descarregar a APK original e o teste 09 de R2, descodificar ambas e produzir os métodos Smali completos de wc/g.f e tc/j.d, mais os call-sites da integração. A auditoria é necessária antes de alterar novamente o ponto de inserção.
- Autorização do utilizador (2026-12-01): se necessário, atualizar a NexTv para Media3 1.11.1, a mesma versão usada pelo Sidstuga. A versão 1.6.1 deixa de ser uma restrição; primeiro comparar dependências, APIs e conflitos transitivos do projeto, depois alinhar player e extractor com a versão escolhida.
- Próxima sequência: (1) obter o artefacto da auditoria; (2) corrigir a posição/medida da camada hero; (3) completar o extractor com a lógica Sidstuga para cipher/decipher e URL reachability; (4) validar a migração para Media3 1.11.1 se necessária, incluindo compatibilidade e conflitos; (5) só então compilar NexTv_3.5.0_teste_10.apk.
- Não iniciar ainda outro teste de utilizador. Não declarar trailer funcional até o banner mostrar o vídeo e o áudio no Fire TV.

### Correção do player e NexTv_3.5.0_teste_10 — 2026-12-01
- A auditoria do teste 09 confirmou que TrailerCompose.hero(...) era inserido depois da composição do backdrop dentro do ScaffoldBackground; a chamada e o ponto de inserção existem no DEX. A falha mais concreta estava no player: TrailerBannerView tentava instanciar androidx.media3.exoplayer.ExoPlayer$b e invocar métodos/classes obfuscados de outra APK (C2.B, C2.t, W2.r, W2.D, W2.P). Esses nomes não são APIs públicas estáveis da NexTv e impediam a criação do player, sendo capturados pelo catch sem crash da aplicação.
- Corrigido TrailerBannerView.java para usar as APIs públicas Media3: ExoPlayer$Builder.build(), ExoPlayer.setVideoSurface, MediaItem.fromUri, DefaultHttpDataSource.Factory, DefaultDataSource.Factory, DefaultMediaSourceFactory, MergingMediaSource, ExoPlayer.prepare, Player.setPlayWhenReady, VideoListener.onRenderedFirstFrame e ExoPlayer.release.
- Mantida a versão Media3 1.6.1 incluída na NexTv. A migração para 1.11.1 não é necessária para esta correção: as APIs públicas usadas estão disponíveis na versão atual e evitamos substituir classes Media3 dentro da APK reconstruída. A autorização do utilizador para atualizar permanece válida se surgir uma incompatibilidade real.
- Compilação isolada Java/D8 concluída com sucesso no workflow nextv-3.5.0-trailer-prototype.yml, run 46731875544.
- APK NexTv_3.5.0_teste_10.apk criada, alinhada, assinada e verificada com sucesso no workflow .github/workflows/nextv-3.5.0-hero-trailer-test10.yml, run 46731919460.
- Certificado de teste confirmado: SHA-256 61ce9688a70eef0436eb31e1b2dfb3b7f6899d8ccca80d44e07fce616d110473 (igual ao certificado habitual, permite atualizar por cima de teste 09).
- Tamanho: 30.042.357 bytes. SHA-256: d51cfa8c1c05dbc8f2f5a95e000e8c2380e645a62804ae03b1695ee6be47a467.
- Publicada em R2: sources/nextv/releases/NexTv_3.5.0_teste_10.apk e no GitHub Release: https://github.com/oresio/NextGen-Lab/releases/tag/nextv-3.5.0-teste-10.
- Estado: build, assinatura, ZIP e publicação validados. Ainda falta instalar e testar no Fire TV; não declarar o trailer funcional até confirmar imagem, vídeo e áudio no banner de Início, Filmes e Séries. Os detalhes continuam sem integração de trailer.


### Resultado do teste 10 — feedback Fire TV, 2026-12-01
- O utilizador instalou/testou NexTv_3.5.0_teste_10 e confirmou que o comportamento continua igual: a aplicação não crasha, mas o trailer continua sem aparecer. Portanto, o teste 10 fica **reprovado funcionalmente**; a compilação e assinatura não constituem validação da funcionalidade.
- A correção do player para APIs públicas Media3 não resolveu a causa anterior à criação/reprodução do player. Não voltar a produzir uma APK que apenas repita esta correção.
- Duas lacunas já confirmadas no código continuam por resolver: (1) o patch atual acrescenta TrailerCompose.hero depois da chamada Coil do backdrop e depois dos elementos de texto/clearlogo, em vez de substituir a chamada Coil na posição original; (2) SidstugaCompatibleExtractor.collect() descarta formatos sem URL direta e não implementa signatureCipher/signature decipher nem decifração do parâmetro n. Ambas podem impedir o aparecimento do vídeo, mesmo com player correto.
- Próxima ação obrigatória: auditar o Smali real de wc/g.f e tc/j.d do APK teste 10 e comparar os registos com os call-sites do patch; reestruturar a integração para substituir a camada Coil/backdrop com AndroidView usando exatamente o Modifier/tamanho dessa camada, mantendo clearlogo/texto como elementos posteriores. Não anexar o AndroidView no fim do ScaffoldBackground.
- Em paralelo, completar o extractor a partir do método Smali original Sidstuga, incluindo decipher/signature, n e verificação de alcançabilidade, ou provar que os clientes escolhidos fornecem fontes diretas/HLS reproduzíveis. Não assumir que os perfis InnerTube atuais bastam.
- Reforçar os logs de diagnóstico para registar separadamente: chamada do ScaffoldBackground, classe do estado/ecrã, Identifier, resultado do registry, videoId, criação AndroidView, superfície disponível, início/fim da extração, candidato selecionado e erro Media3. O ficheiro deve permanecer em Documents/Nextv/NexTv_trailer_debug.log.
- Não pedir novo teste ao utilizador até haver uma correção estrutural comprovada por inspeção do Smali e validação de extração; próxima versão só após esses passos, com numeração teste 11.


### Auditoria Smali efetiva do teste 09 e correção estrutural — 2026-12-01
- Obtido o artifact real da auditoria: run `46569655491`, artifact `15450320645` (`nextv-trailer-audit`). A comparação do Smali original com teste 09 revelou a causa concreta da integração visual incorreta.
- Em `wc/g.f`, a chamada Coil original `Lf5/u;->a(...)` é o backdrop do banner. O seu Modifier é preparado em `v15` (altura de 75%) e o Composer ativo é `v5`. A implementação anterior ignorava essa chamada e acrescentava `TrailerCompose.hero` depois de `Lx/k;->a(...)`, que é o último overlay/gradiente do ScaffoldBackground; além disso passava `v14`, o Modifier do overlay e não o Modifier do backdrop. Assim, a AndroidView não estava a ocupar a camada/tamanho do backdrop pretendidos. Esta é uma falha concreta no patch anterior, não uma hipótese do extractor.
- A auditoria confirmou também que o registo em `tc/j.d` usa corretamente `v6` (Identifier) e `md/f.Q()` (trailer) depois da suspensão assíncrona; o join por Identifier é coerente com o modelo de fundo.
- Corrigido `patch_home_hero_trailer.py` para substituir diretamente a chamada Coil `Lf5/u;->a(...)` pela AndroidView `TrailerCompose.hero`, passando o Modifier original `v15` e o Composer `v5`. A imagem/backdrop passa a ser desenhada pela própria TrailerBannerView; clearlogo, título, sinopse e gradientes permanecem como elementos Compose posteriores. A injeção tardia depois de `Lx/k;->a` foi removida.
- O patch foi exercitado localmente sobre os métodos Smali originais extraídos do artifact: PASS. Verificações: chamada Coil removida, exatamente uma chamada hero na posição original do backdrop, antes do overlay final; registo do trailer continua correto.
- Correção da análise do extractor: o método Smali original Sidstuga também seleciona formatos com URL direta (`url`) e não lê diretamente `signatureCipher` neste fluxo; portanto não é correto afirmar que a ausência de decipher, por si só, seja a diferença face ao Sidstuga. Uma diferença ainda por portar é a rotina Sidstuga `resolveReachableUrl`/`sondarCandidato`, que testa URLs candidatas e escolhe uma fonte alcançável; o extractor NexTv atual ainda não replica esse fallback.
- Criado workflow `.github/workflows/nextv-3.5.0-hero-trailer-test11.yml` para reconstruir desde a APK original com a integração corrigida. Commit `1c8f5d77d640cba45cebaadfba13b8cf9b3110bf`; run `46737134805` estava queued às 20:23 UTC. Não disponibilizar a APK até concluir a compilação, assinatura e publicação.

- Implementada também a primeira portabilidade da sonda CDN Sidstuga em `SidstugaCompatibleExtractor`: `GET` com `Range: bytes=0-0`, timeouts curtos, aceitação de HTTP 200/206 e fallback sequencial entre candidatos ordenados para vídeo, áudio e progressive/muxed. O código regista no log o tipo/cliente/resolução e se o URL passou a sonda. Commit `8b4250dd3983041dc3cb11531c1267801829dce1`. Esta rotina reproduz o comportamento essencial de `sondarCandidato`/`resolveReachableUrl` do Sidstuga, sem importar as classes obfuscadas ou o OkHttp da outra APK.
- A alteração do extractor disparou automaticamente nova execução do workflow teste 11 com o código atualizado: run `46737258249`. A execução inicial do teste 11 (run `46737134805`) e os workflows antigos também foram disparados pelos filtros de caminho que incluem o diretório Java; aguardar e validar apenas a execução mais recente do teste 11 antes de considerar o asset final.


## NexTv 3.5.0 — TMDB trailer selection and clearlogo sizing (2026-12-01)

### Implementação
- O registo do banner deixou de guardar apenas o wrapper md/k$c com o ID YouTube. TrailerSelectionRegistry mantém agora o modelo VOD completo (md/c para filme, md/d para série), associado ao mesmo Identifier do ScaffoldBackground.
- Criado TmdbTrailerResolver. Obtém o ID TMDB através de md/f.Z() e da variante conhecida Xc.r$b; obtém a chave API através do provider já existente na NexTv (ge.L.d()), sem inserir uma chave nova.
- Consulta GET /3/movie/{id}/videos para filmes e GET /3/tv/{id}/videos para séries. Seleciona apenas resultados site=YouTube e type=Trailer, com prioridade pt-PT, pt-BR e en-US. O TMDB fornece a referência/chave; o vídeo continua alojado e reproduzido a partir do YouTube.
- Se o TMDB não devolver um trailer, o fluxo usa como fallback o youtubeTrailer antigo do próprio modelo, quando disponível. A resolução TMDB corre em background; a troca de conteúdo invalida o pedido anterior e mantém o atraso de autoplay de 5 segundos no Fire TV. Telemóvel continua sem autoplay.
- O patch do clearlogo foi identificado em wc/g.f (ScaffoldBackground): os limites Compose originais eram 60% de altura e 40% de largura. Aumentados para 85% e 65%, mantendo o mesmo slot, o padding de 48 dp/20 dp e a proporção de imagem (sem esticar).
- A página de detalhes (Kb/k) não foi alterada. O patch de navegação por foco foi reaplicado.

### Build NexTv_3.5.0_teste_15
- Workflow: .github/workflows/nextv-3.5.0-hero-trailer-test15.yml.
- Run final: 46768113282 — concluído com sucesso; patch Smali, compilação Java/D8, reconstrução APK, zipalign, assinatura, upload R2 e publicação GitHub Release concluídos.
- APK: NexTv_3.5.0_teste_15.apk, 30.046.453 bytes.
- SHA-256: 5e6c71ae43708f2f8732e5d40384d12cf344cf5a5505f3c3f9775e0ea2168002.
- Certificado da chave de teste: 61ce9688a70eef0436eb31e1b2dfb3b7f6899d8ccca80d44e07fce616d110473.
- R2: sources/nextv/releases/NexTv_3.5.0_teste_15.apk e respetivo .sha256.
- GitHub Release: https://github.com/oresio/NextGen-Lab/releases/tag/nextv-3.5.0-teste-15
- Estado funcional: build e assinatura validadas; ainda não instalada/testada pelo utilizador no Fire TV. Não declarar trailers TMDB ou dimensão do clearlogo aprovados até receber esse teste.


## Integração real do NexTv_trailer_extractor na Home — 2026-12-07

- O utilizador confirmou que o extractor próprio `NexTv_trailer_extractor` já tinha sido testado na Fire TV; não substituir, copiar nem voltar a experimentar outros extractors.
- Locale fixo do extractor: `en_US` (pedido HTTP usa `hl=en`, `gl=US` e `Accept-Language: en-US,en;q=0.9`). Não ler locale/localização do dispositivo.
- A integração foi portada para `main`, usando a base binária estável teste 50:
  - `TrailerBannerView.java`: ExoPlayer inline com Media3 1.6.1; usa diretamente o ID de trailer já existente no modelo VOD, recebido através de `TrailerSelectionRegistry`; não faz uma nova consulta TMDB.
  - `NexTv_trailer_extractor.java`: extractor app-owned, sem dependências de terceiros.
  - `TrailerPlaybackSourceV2.java`: mantém suporte a vídeo/áudio separados ou HLS.
  - `TrailerCompose.java` e `TrailerSelectionRegistry.java`: ponte Compose e associação do modelo VOD ao identificador do banner.
- O patch Smali `patch_home_hero_trailer.py` foi adaptado ao layout de registos real do teste 50 (`.locals` ou `.registers`) e remove a chamada antiga de overlay lateral antes de inserir o Box do hero.
- O workflow `.github/workflows/nextv-3.5.0-trailer-home-integration.yml` reconstrói a APK teste 50 com a ligação Home efetivamente aplicada. O teste 50 contém seis DEX originais; o runtime novo é acrescentado como `classes7.dex`.
- Antes de compilar, o workflow remove as classes antigas `app/nextv/trailer` e a biblioteca antiga `androidyoutubeplayer`, para evitar classes duplicadas e não incluir o player antigo. Também remove os recursos HTML/layout antigos e as respetivas declarações em `public.xml`.
- Histórico de execução:
  - Run `47917045533`: patch Home passou; dependências Media3 e compilação das classes passaram; rebuild falhou porque `public.xml` ainda declarava os dois recursos antigos removidos.
  - Run atual: `47917327075`, a executar com a correção das declarações de recursos. Ainda não declarar APK publicada ou reprodução validada.
- A compilação das classes do player/extractor já passou no run anterior; falta concluir rebuild, assinatura, publicação e validação runtime da integração completa na Fire TV.
- Não afirmar que a integração está funcional até a reprodução no banner da Home ser confirmada. O teste de extractor na Fire TV já foi feito anteriormente; a próxima validação é da APK integrada.


## Regressão teste 70 e correção — 2026-12-07

- O utilizador reportou que a APK teste 70 fecha imediatamente depois do splash screen, ao entrar na Home.
- A causa mais provável foi identificada na alteração de composição da Home: o patch substituiu a chamada original Coil `x/k.a(...)` por `TrailerCompose.heroBox(...)`, que cria um Compose Box por reflexão e volta a invocar Coil dentro de uma lambda dinâmica. Isto é precisamente a família de alteração que já tinha provocado crash em builds anteriores.
- Histórico recuperado: em 2026-12-03 o utilizador confirmou que teste 35 crashava e que a base seguinte devia ser teste 34, não teste 28. O teste 35 tinha trocado `TrailerCompose.hero()` por `heroBox()`, alterado Coil/Smali e o ciclo de vida. O diagnóstico anterior já suspeitava do caminho `heroBox`. Em 2026-12-07 foi repetida a mesma substituição na build 70, desta vez sobre a base visual teste 50. O crash após splash/Home é consistente com essa regressão.
- Não existe no contexto recuperado um FATAL EXCEPTION/logcat do crash 70; a causa ainda é uma conclusão técnica fortemente sustentada pela regressão repetida, não uma stack trace confirmada.
- Correção aplicada para teste 71:
  - manter a chamada original Coil exatamente como está;
  - usar `TrailerCompose.hero(...)` como AndroidView irmão imediatamente depois do Coil, no mesmo modifier/slot da imagem;
  - não chamar `heroBox()` nem substituir a composição original;
  - manter a associação do modelo VOD em `tc.j.d`, extractor próprio `NexTv_trailer_extractor`, locale `en_US` e Media3 1.6.1.
- O patch foi alterado em `tools/nextv350-patches/patch_home_hero_trailer.py`; o workflow passa a exigir a chamada `TrailerCompose.hero` e rejeitar `heroBox`.
- Teste 71 está em compilação a partir da base 50. Ainda não está validado em execução nem publicado. Não promover teste 70 nem declarar reprodução funcional.
- Em caso de nova falha, é obrigatório recolher logcat/FATAL EXCEPTION da entrada na Home antes de fazer mais alterações; não repetir mudanças especulativas ao Compose.


### Segunda falha encontrada na análise da base 50 — runtime Media3 incompleto

- O audit real da APK teste 50 (GitHub Actions run `47848030584`, 2026-12-07) enumerou os DEX: `classes.dex`, `classes2.dex`, `classes3.dex`, `classes4.dex`, `classes5.dex`, `classes6.dex`. O DEX adicional correto é `classes7.dex`; esta numeração estava correta.
- A mesma auditoria confirmou que teste 50 tem Media3 1.6.1 parcial: 114 classes Media3 retidas, incluindo `ExoPlayer` e `HlsMediaSource`, mas faltam `DefaultRenderersFactory`, `RenderersFactory`, `MediaCodecVideoRenderer`, `MediaCodecAudioRenderer`, `DefaultMediaSourceFactory`, `DefaultLoadControl`, `DefaultTrackSelector`, `MediaCodecSelector` e `ExoPlayer$Builder`.
- A build 70 compilou `TrailerBannerView` contra os AARs Media3, mas só acrescentou as classes da app em `classes7.dex`; não acrescentou as classes Media3 que faltavam na APK. Isto repete o problema de runtime já visto em `TRAILER 02` (`NoClassDefFoundError: DefaultRenderersFactory`).
- Correção incluída no pipeline teste 71: construir `media3-delta.jar` com as classes Media3 1.6.1 ausentes na base 50, excluindo descritores já existentes em qualquer DEX da APK, e passá-lo ao D8 junto com as classes NexTv. Verificações obrigatórias no DEX final: `DefaultRenderersFactory`, `RenderersFactory`, `ExoPlayer$Builder`, `MediaCodecVideoRenderer` e `MediaCodecAudioRenderer`.
- Não adicionar NewPipe, Rhino ou qualquer extractor externo. Só o delta dos AARs Media3 1.6.1.
- O teste 71 também usa o Android 11 API 30 emulator já existente no workflow de compatibilidade para arrancar a APK e confirmar que o processo continua vivo depois de 60 segundos; logcat é guardado como artifact.


## Integração inline do trailer nos detalhes — 2026-12-19

- O erro apresentado no Fire TV (No Activity found to handle Intent com vnd.youtube://) confirma que o botão de detalhes ainda tenta abrir o esquema externo do YouTube. O comportamento pretendido é reprodução inline, sem ACTION_VIEW nem dependência da app YouTube.
- A arquitetura escolhida é a mesma do banner: preservar a chamada Coil original do backdrop e inserir TrailerCompose.backdrop(...) como AndroidView irmão, imediatamente depois da imagem e com o mesmo Modifier/tamanho. Os elementos Compose seguintes permanecem à frente da superfície de vídeo.
- O segundo nó Coil do método de detalhes é mantido intacto; assim, o cartaz continua na composição e na sua ordem de desenho original. Não se substitui a imagem do cartaz nem se altera o layout.
- O TrailerBridgeProbe já existente confirmou que o estado de detalhes expõe o modelo selecionado por state.P() e que o ID legado do trailer é obtido por model.Q().getValue(). O bridge TrailerCompose.backdrop foi corrigido para usar esse modelo/ID, em vez de chamar videoId(state, null), que não podia corresponder a um Identifier válido.
- patch_detail_trailer.py foi alterado para manter ambas as chamadas Coil e inserir a AndroidView depois da primeira chamada, usando o mesmo Modifier (v7) e Composer (v16). A pesquisa do ficheiro Smali foi alargada a todos os diretórios smali*, incluindo smali_classesN.
- Teste local do script: sintaxe Python validada e fixture Smali com duas chamadas Coil passou; confirmou que as duas chamadas originais permanecem e que a ponte é inserida entre elas.
- Commits na branch fix/tmdb-poster-fallback-r11: bridge 24efa5013f23ddd4c7f029a4845cebf504defcb8; patch Smali 68e3d9125494e5ff6cedefb58f53f00a072b305c.
- Estado: alterações de código/patch preparadas na branch; ainda não reconstruídas numa APK nem testadas no Fire TV. Não incrementar release nem publicar APK até confirmar que o build integra o runtime app.nextv.trailer na r11, mantém a assinatura oficial e passa a validação de reprodução.


### Correção da estratégia de composição dos detalhes — 2026-12-19

- A primeira tentativa de adicionar a AndroidView como irmã da imagem foi descartada antes de qualquer build. O histórico técnico já demonstrava que Kb/k usa uma coluna vertical e que uma irmã após a primeira Coil não garante sobreposição.
- A implementação final substitui apenas o primeiro nó Coil (backdrop) por uma única TrailerBannerView que contém ImageView de fundo + SurfaceView de vídeo. A segunda chamada Coil, correspondente ao cartaz, permanece intacta. Assim, imagem e vídeo partilham o mesmo nó/bounds; o cartaz e o restante conteúdo não são redesenhados.
- TrailerBannerView recebeu um modo opcional renderBackdrop=true, mantendo o comportamento atual do banner inalterado. Nesse modo, descarrega o URL original para um ImageView CENTER_CROP por worker separado e mantém a superfície Media3 por cima, revelada apenas após a primeira frame.
- TrailerCompose.backdrop usa state.P() e model.Q().getValue(), confirmados pelo probe histórico, e cria o modo details com a mesma pipeline Media3 1.6.1 e NexTv_trailer_extractor. A versão normal do banner continua a usar o construtor anterior, sem duplicar o backdrop.
- patch_detail_trailer.py volta a substituir o primeiro Coil, em vez de inserir uma irmã; preserva exatamente a segunda chamada Coil do cartaz. O script foi validado com py_compile e fixture Smali de duas chamadas Coil.
- A tentativa anterior de irmã, commits d11745a8 e 68e3d912, foi supersedida por esta abordagem e não deve ser usada para build.
- Foi criado no main um workflow de auditoria específico para a APK r11, que será acionado pelas alterações desta branch. Vai recolher o call-site vnd.youtube/ACTION_VIEW, Kb/k.smali e a presença das classes Media3 antes de preparar o build. A auditoria é necessária porque o botão ainda pode conservar o encaminhamento externo; não declarar o erro resolvido até esse call-site ser identificado e substituído.
- Estado atual: patch do backdrop e bridge preparados; ainda sem APK. Não alterar versão, não publicar release e não entregar build até remover o ACTION_VIEW externo, compilar o runtime na APK r11 e verificar a assinatura oficial.

- Auditoria r11 dos detalhes: workflow atualizado para instalar Java antes do Apktool e recolher os call-sites externos; execução seguinte usa a versão corrigida do job.
