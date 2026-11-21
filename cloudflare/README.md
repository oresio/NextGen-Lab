# NextGen Lab — Cloudflare Updates Worker

Este Worker serve o manifesto público de atualizações e o APK guardado num bucket R2 privado.

## Worker name
`nextgen-lab-updates`

## R2 binding obrigatório
No Worker, abre **Settings → Bindings → Add binding → R2 bucket**:
- Variable name: `NEXTGEN_BUCKET`
- Bucket: `nextgen-lab`

O bucket continua com Public Access desativado.

## Objetos esperados no R2
- `manifest.json`
- `releases/NextGen_Lab_0.0.1.apk` (e versões seguintes)

O manifesto deve conter `appName`, `packageName`, `version`, `versionCode`, `apkPath`, `sha256`, `releaseNotes` e `publishedAt`. O campo `apkPath` deve apontar para um caminho no formato `releases/NextGen_Lab_X.Y.Z.apk`.

## Endpoints
- `GET /health` — estado do serviço
- `GET /manifest.json` — manifesto da versão mais recente
- `GET /download` ou `GET /download/latest` — descarrega o APK apontado pelo manifesto

## Publicação segura
1. Criar o Worker no painel Cloudflare com o nome `nextgen-lab-updates`.
2. Substituir o código Hello World pelo conteúdo de `worker.js`.
3. Adicionar o binding R2 acima.
4. Só depois fazer Deploy.

Não ativar Public Development URL no bucket e não tornar o bucket público. O Worker é a única camada pública de leitura.

## Importante
Este Worker não faz upload de APKs. O upload é feito pelo workflow GitHub Actions usando as credenciais S3/R2 guardadas como GitHub Secrets. O Worker apenas lê objetos do bucket privado.


Build note: the Android Gradle plugin is resolved explicitly from Google Maven in the build workflow.
