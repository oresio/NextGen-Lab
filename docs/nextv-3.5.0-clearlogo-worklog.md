# NexTv 3.5.0 — Diário técnico: clearlogo no player VOD

Última atualização: 2026-11-28

Este ficheiro é a memória de trabalho do projeto. **Ler antes de voltar a inspecionar a APK ou alterar código.** Atualizar este documento sempre que uma descoberta, alteração, build ou teste for concluído. Não repetir investigações já registadas sem uma razão concreta.

## Objetivo acordado

Adicionar o clearlogo TMDB ao overlay do player VOD, no canto superior esquerdo.

- Abranger filmes e episódios/séries.
- Filmes e séries usam a composição principal VOD partilhada, se confirmado no código.
- O tipo/ID do conteúdo já é usado no fluxo de metadados para selecionar os dados TMDB corretos; não criar uma nova consulta TMDB nem voltar a procurar o ID.
- Reutilizar o URL/logo já carregado.
- O clearlogo deve acompanhar a visibilidade do overlay/controlos.
- Não alterar o layout nem os controlos de TV em direto.
- Não alterar motores de reprodução, restantes metadados ou navegação.
- Preservar o patch de navegação já concluído.

## Base técnica e referências conhecidas

APK original:
- R2: `sources/nextv/3.5.0/NexTv_3.5.0_original.apk`
- SHA-256: `9fa0b0477d690cb3a0e8ad4086eafc36628601c5c1187590e9751425629fc2a6`

Repositório: `oresio/NextGen-Lab`

Classes/métodos identificados em análises anteriores:
- `Db.c`: composição principal do player VOD.
- `Eb.f`: camada associada ao overlay/opacidade; não assumir que é, por si só, a composição visual completa.
- `Lae/j.e(...)`: chamada de composição de controlos identificada dentro do fluxo VOD; confirmar assinatura diretamente no Smali antes de editar.
- `wa/t`: contrato/estado base do player.
- `wa/f`: implementação concreta do estado; `w()` foi identificado como getter do item atual.
- `Ca/l.T()`: método identificado como devolvendo o URL do logo a partir dos metadados em `Ca/l.P()` → `md/f.x()` → `LXc/u.d()`. **A assinatura e a disponibilidade do objeto no ponto de inserção têm de ser verificadas no código antes de usar.**
- `md/f.x().d()`: caminho de acesso ao logo nos metadados.
- `ge/t`: componente/serviço associado à obtenção dos dados de imagens TMDB.
- `ge/n`: resposta/listas de imagens TMDB; análises anteriores associaram as listas a backdrop/logo/poster, mas confirmar nomes e getters no Smali antes de codificar.
- Campos DB identificados: `mv-logo` (filmes) e `sr-logo` (séries).
- `Fb/y$a.smali`: patch de foco/navegação já aplicado.
- Patch preservado em `tools/nextv350-patches/apply_focus_navigation.py`.

## O que está confirmado vs. por confirmar

### Confirmado/estabelecido no trabalho anterior
- A alteração pretendida é exclusivamente no player VOD.
- O utilizador confirmou que TV em direto usa controlos/layout diferentes e não deve ser alterada.
- O objetivo é usar o logo associado ao conteúdo já identificado pelo fluxo TMDB, sem duplicar a consulta.
- Existe um patch funcional de navegação que tem de permanecer na build seguinte.

### Ainda não validado de forma suficiente
- O ponto exato da composição em `Db.c` onde inserir a imagem.
- O objeto concreto disponível nesse ponto para obter o URL do logo.
- A assinatura Compose exata e os registos Smali necessários para desenhar a imagem.
- Se o mesmo ramo/composição trata filmes e séries em todos os casos VOD.
- A ligação exata entre as listas de imagens TMDB no Início e a apresentação visual do banner.

**Não apresentar inferências anteriores como confirmação.** Se uma informação não estiver comprovada pelo Smali, marcá-la como pendente.

## Builds e assinatura

- Próximo nome esperado: `NexTv_3.5.0_teste_02.apk`.
- A build anterior de navegação foi testada pelo utilizador.
- Commit funcional de navegação: `18b094533a0636eae7a3ec94f1fea7814b101327`.
- Workflow run: `46172989015`.
- Artifact: `NexTv-3.5.0-focus-navigation`.
- Digest: `sha256:3606705a68376f69d71b8c83377da17ecb5b582149c2510ef1ab99e73d3543d0`.

Secrets já configurados no GitHub (não pedir ao utilizador):
- Assinatura: `SIGNING_KEYSTORE`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`.
- R2: `CLOUDFLARE_ACCOUNT_ID`, `R2_ACCESS_KEY_ID`, `R2_SECRET_ACCESS_KEY`.

A build seguinte deve preservar a assinatura existente para permitir instalar por cima. Não declarar build pronta até confirmar compilação, alinhamento, assinatura e artifact gerado.

## Próxima ação técnica — executar, não recomeçar a análise

1. Reabrir diretamente o Smali já extraído (se estiver disponível) ou descarregar o artifact de preparação existente. Não repetir pesquisa geral às classes.
2. Abrir apenas os métodos relevantes de `Db.c`, o ramo VOD de `Lae/j`, o caminho de dados `wa/f` e o getter do logo `Ca/l.T()`.
3. Resolver uma única questão: qual objeto/valor já disponível na composição VOD contém o URL do clearlogo, e qual chamada de imagem Compose existente pode desenhá-lo.
4. Implementar a primeira tentativa no patch Smali, preservando `apply_focus_navigation.py`.
5. Adaptar workflow para gerar `NexTv_3.5.0_teste_02.apk`, assinar com os secrets existentes e publicar artifact.
6. Registar aqui commit, workflow run, resultado da compilação e, depois, feedback do teste no dispositivo.

## Registo de alterações

| Data | Alteração/descoberta | Estado |
|---|---|---|
| 2026-11-28 | Criado este diário para evitar análises repetidas e manter o estado técnico entre conversas | Concluído |
| — | Implementação do clearlogo no overlay VOD | Por fazer |
| — | Build `NexTv_3.5.0_teste_02.apk` | Por fazer |
| — | Teste no dispositivo pelo utilizador | Por fazer |

## Regra de continuidade

Antes de responder ou agir:
1. Ler este diário.
2. Verificar o estado real do repositório/workflow.
3. Continuar a partir da primeira tarefa pendente.
4. Atualizar este diário após cada alteração concreta.
5. Nunca dizer que algo foi implementado, compilado ou testado sem evidência.
