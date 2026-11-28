# NexTv 3.5.0 — Diário técnico: clearlogo no player VOD

Última atualização: 2026-11-28

Este ficheiro é a memória de trabalho do projeto. Ler antes de voltar a inspecionar a APK ou alterar código. Atualizar após cada descoberta, alteração, build ou teste. Não repetir investigações já registadas.

## Objetivo acordado

Adicionar o clearlogo TMDB ao overlay do player VOD, no canto superior esquerdo.

- Abranger filmes e episódios/séries.
- Reutilizar o URL/logo já carregado pelo fluxo de metadados; não criar consulta TMDB nova nem voltar a procurar o ID.
- O clearlogo acompanha a visibilidade do overlay/controlos.
- TV em direto fica intocada.
- Não alterar motores de reprodução, restantes metadados ou navegação.
- Preservar o patch de navegação já concluído.

## Base técnica

APK original:
- R2: `sources/nextv/3.5.0/NexTv_3.5.0_original.apk`
- SHA-256: `9fa0b0477d690cb3a0e8ad4086eafc36628601c5c1187590e9751425629fc2a6`

Repositório: `oresio/NextGen-Lab`

## Código verificado nesta sessão

- `Db.c`: composição Compose principal `PlayerScreen`; recebe `Lwa/t;` como estado do player.
- `Db.c` chama `Lae/j.e(...)` para a composição dos controlos e `Eb.f.b(...)` para `PlayerOverlay`.
- `Eb.f.b(e, wa/t, composer, ...)` consulta `wa/t.o()` para determinar a opacidade/visibilidade do overlay. É a composição do overlay, não o getter do logo.
- `wa/f` é implementação concreta de `wa/t`. O método `wa/f.w()` devolve o item atual `LXc/m`.
- `LXc/m` é um content/playback wrapper Parcelable com dois campos: `a:LXc/m$b` (wrappedValue) e `b:LXc/n` (playback). Não contém diretamente um URL de logo.
- `Ca/l.T()` devolve `P()?.x()?.d()`, mas a pesquisa global nesta APK só encontrou a sua referência dentro da própria classe `Ca/l`. **Não existe chamada de `Ca/l.T()` em `Db.c`, `Eb.f` ou no fluxo do player que foi pesquisado.** A afirmação anterior de que bastava chamar `Ca/l.T()` no player não está sustentada e não deve ser repetida.
- A base de dados tem colunas `mv-logo` e `sr-logo`, confirmadas no schema Room.
- `Db.c` não recebe um `Ca/l`; logo, inserir diretamente `Ca/l.T()` nesta composição seria inválido sem introduzir/obter esse objeto.

## Nova descoberta — fluxo VOD até ao estado de apresentação (2026-11-28)

- `LXc/m$b$b` é inequivocamente o item de série: contém `seriesId` e `episodeId`.
- `LXc/m$b$d` é inequivocamente o item de filme: contém `movieId`.
- `wa/s` trata explicitamente os dois tipos e consulta `LCd/a.t(id, scope, continuation)` com os IDs corretos.
- A resposta bem-sucedida para filmes/séries é convertida em `md/f`.
- `md/f.x()` devolve `LXc/u`; o método `d()` desse objeto é a cadeia/URL de logo já identificada.
- O coroutine `wa/m$c$b` consome o resultado de `wa/s.a(currentItem)`, mas atualmente extrai apenas `md/f.getName()` e constrói `wa/v` com o título e os itens anterior/seguinte. O URL do logo ainda não é transportado para a UI.
- `wa/v` contém atualmente dois campos String (`a`, `b`) e dois campos `LXc/m` (`c`, `d`). Existem sete chamadas ao construtor no fluxo `wa/s`; qualquer extensão do contrato exige atualizar todas as chamadas e os consumidores.


## Verificação adicional do estado de transporte (2026-11-28)

Foi inspecionado o código Smali local real em `/mnt/data/nextv-smali/_temp/decoded/smali/` (não apenas o resumo anterior).

- `wa/v` tem quatro campos: `a:String`, `b:String`, `c:LXc/m`, `d:LXc/m`.
- Getters reais: `wa/v.a()` devolve `b`; `wa/v.d()` devolve `a`; `wa/v.b()` devolve `c`; `wa/v.c()` devolve `d`.
- O consumidor em `wa/m$c` faz `wa/f.H(wa/v.d())` e `wa/f.G(wa/v.a())`, depois atualiza os itens anterior/seguinte.
- `wa/f.H(String)` e `wa/f.G(String)` são os setters existentes dos dois textos atualmente apresentados no estado.
- O caminho de sucesso em `wa/s.c` (por volta das linhas Smali 2459–2502) recebe `md/f`, extrai apenas `getName()`, e cria `wa/v(null, title, null, null)`. O getter do logo não é chamado nesse caminho.
- A interface `md/f` tem método `x():LXc/u`; `LXc/u.d()` é o URL do logo. O padrão completo de leitura está confirmado em `tc/j.smali` e `Ca/l.smali`.
- Há vários outros construtores `wa/v` (sete no total); estes caminhos incluem estados de erro/sem detalhes e navegação. Uma extensão do construtor exigiria alterar todos os sete callsites ou, mais seguro, manter o construtor existente e introduzir um setter/estado de logo separado em `wa/f`.
- A composição Compose da imagem existente foi identificada como `coil3.compose.AsyncImage` (em `f5/t` segundo a análise anterior), mas ainda não foi inspecionada a assinatura exata e o padrão de chamada dentro do overlay.

**Implicação de implementação:** não alterar os quatro campos atuais de `wa/v` nem reordenar os argumentos. O caminho mais conservador é adicionar estado separado de URL de logo em `wa/f`, preenchê-lo apenas no ramo de sucesso VOD de `wa/s.c` usando `md/f.x().d()`, e limpar esse estado nos ramos sem detalhes/troca de item para não mostrar logo antigo. Depois ligar o estado ao overlay VOD com a mesma condição de visibilidade já existente. Isto ainda é um plano técnico; não foi aplicado nem compilado.

## Estado real

### Confirmado
- Player VOD usa `Db.c`.
- A composição do overlay é `Eb.f.b` e recebe o estado `wa/t`.
- O estado concreto `wa/f` expõe o item atual `LXc/m`.
- O item `LXc/m` não contém diretamente o URL do logo.
- `Ca/l.T()` não é uma chamada reutilizável diretamente a partir de `Db.c`.
- TV em direto tem fluxo/controlos diferentes, segundo confirmação do utilizador.

### Pendente — bloqueio técnico exato
Identificar, a partir de `LXc/m$b` e do fluxo de criação/atualização de `wa/f`, como o item VOD é associado ao registo Room de filme/série que contém `mv-logo` ou `sr-logo`. O URL deve ser obtido do resultado já carregado, sem fazer uma segunda consulta TMDB.

Depois disso:
1. Identificar a chamada Coil/Compose existente para imagem e a forma de a posicionar no overlay.
2. Inserir a imagem no overlay VOD com visibilidade ligada a `wa/t.o()`.
3. Compilar, assinar e publicar a build de teste.

Não voltar a pesquisar genericamente `Db.c`, `Eb.f`, `Ca/l.T()` ou os campos DB. A próxima inspeção deve focar apenas nas subclasses de `LXc/m$b` e no fluxo que cria/atualiza o estado `wa/f`.

## Builds, patch e assinatura

- Próximo nome: `NexTv_3.5.0_teste_02.apk`.
- Patch de navegação funcional: commit `18b094533a0636eae7a3ec94f1fea7814b101327`.
- Workflow run: `46172989015`.
- Artifact: `NexTv-3.5.0-focus-navigation`.
- Digest: `sha256:3606705a68376f69d71b8c83377da17ecb5b582149c2510ef1ab99e73d3543d0`.
- Preservar `tools/nextv350-patches/apply_focus_navigation.py`.

Secrets já configurados; não pedir novamente:
- `SIGNING_KEYSTORE`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`.
- `CLOUDFLARE_ACCOUNT_ID`, `R2_ACCESS_KEY_ID`, `R2_SECRET_ACCESS_KEY`.

## Registo

| Data | Alteração/descoberta | Estado |
|---|---|---|
| 2026-11-28 | Criado diário técnico | Concluído |
| 2026-11-28 | Verificado o contrato real de `Db.c`, overlay `Eb.f`, estado `wa/f` e item `LXc/m` | Concluído |
| 2026-11-28 | Corrigida a hipótese anterior: `Ca/l.T()` não é chamado no player e não pode ser invocado diretamente em `Db.c` | Concluído |\n| 2026-11-28 | Identificados os IDs tipados de filme/série, a consulta Room já existente e o resultado `md/f`; confirmado que o coroutine só encaminha atualmente o título para `wa/v` | Concluído |
| — | Resolver associação do item VOD ao registo Room que contém `mv-logo`/`sr-logo` | Pendente |
| — | Inserir clearlogo no overlay VOD | Por fazer |
| — | Build `NexTv_3.5.0_teste_02.apk` | Por fazer |
| — | Teste no dispositivo | Por fazer |

## Regra de continuidade

Ler este diário antes de trabalhar. Retomar da primeira tarefa pendente. Atualizar após cada alteração concreta. Nunca declarar implementação, compilação ou teste sem evidência.
