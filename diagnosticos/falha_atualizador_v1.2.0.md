# Diagnostico da falha no atualizador - Aviso de Bateria v1.2.0

## Resumo

A Release publica esta acessivel, mas o aplicativo nao encontra o APK quando tenta consultar a atualizacao. A causa raiz identificada foi uma incompatibilidade de nome de asset:

- O cliente procura exclusivamente por `bateria-app.apk`.
- A Release v1.2.0 publicou o asset como `AvisoDeBateria-v1.2.0.apk`.
- A correcao feita depois da publicacao estava apenas no workspace local; o commit/tag remoto `v1.2.0` e o APK anexado ainda continham o seletor antigo.

## Evidencia tecnica

- Endpoint consultado: `https://api.github.com/repos/Adalton01/bateria-app/releases/latest`
- Resposta da API: HTTP 200.
- Release encontrada: tag `v1.2.0`.
- Asset publicado:
  - Nome: `AvisoDeBateria-v1.2.0.apk`
  - Tamanho: `2146401` bytes.
  - `browser_download_url`: `https://github.com/Adalton01/bateria-app/releases/download/v1.2.0/AvisoDeBateria-v1.2.0.apk`
  - Digest publicado pela API: `sha256:8e1f59e6d0deca203d2e971eb854f3ce64fe027a1c0b84c77d66b8380621ba98`
- Download direto realizado com sucesso.
- SHA-256 obtido localmente: `8E1F59E6D0DECA203D2E971EB854F3CE64FE027A1C0B84C77D66B8380621BA98`
- O SHA-256 coincide com o digest informado pela Release.

Excecao esperada no fluxo atual:

- Classe: `java.io.IOException`
- Mensagem: `O GitHub Release nao contem bateria-app.apk.`
- Origem no codigo publicado: `GitHubReleaseClient.kt`, busca do asset pelo nome fixo (linha 61 da tag `v1.2.0`).
- Etapa: consulta da lista de assets da API do GitHub.
- O `UpdateCheckWorker.doWork()` captura essa excecao em seu `catch (IOException)` (linhas 49-52), registra `STATUS_ERROR` e envia o resultado para a UI. A `MainActivity` mapeia esse status para `R.string.update_check_failed` (linhas 124-128), que e a mensagem generica observada.
- O Logcat real do aparelho nao foi capturado: nenhum dispositivo Android estava conectado. O erro acima e determinado pela comparacao do codigo exato da tag remota com a resposta real da API.

O cliente nao chega ao download nem ao instalador porque a consulta falha antes.

## Verificacao de assinatura e versao

- `applicationId`: `br.com.adalton.aviso.bateria`
- `versionCode`: `1002000`
- `versionName`: `1.2.0`
- Certificado SHA-256: `9973be9b9b856ad46ed3e16eaa4b83d365444a2844fa5409652e7ddc70120b3f`
- O APK Release foi validado pelas assinaturas APK v1 e v2.
- Nenhum dispositivo Android estava conectado durante o diagnostico, portanto a comparacao com o certificado de uma instalacao fisica nao pode ser confirmada neste momento.

## Fluxos verificados

- A API publica do GitHub responde: confirmado.
- A Release v1.2.0 esta publicada: confirmado.
- O asset existe e pode ser baixado: confirmado.
- O tamanho esta informado: `2146401` bytes.
- A URL de download esta correta: confirmado.
- SHA-256: confirmado.
- FileProvider e permissao de instalacao nao foram alcancados pelo fluxo falho atual.

## Correcao aplicada

- O `GitHubReleaseClient` passou a localizar assets APK pelo nome terminado em `.apk`, em vez de exigir exclusivamente `bateria-app.apk`.
- A preferencia continua sendo o nome legado `bateria-app.apk` quando ele existir; nomes versionados publicados pela Release tambem sao aceitos.
- Foi criado um teste unitario cobrindo o asset real `AvisoDeBateria-v1.2.0.apk`.
- A correcao nao estava na tag nem no APK publicado `v1.2.0`. A versao local corrigida foi preparada como `1.2.1` (`versionCode=1002001`) para que possa atualizar uma instalacao `1.2.0` depois de uma publicacao autorizada.
- O build local usa o nome canonico `bateria-app.apk` em `app/build/outputs/canonical/release/`; o workflow de Release usa o mesmo artefato e nome.
- SHA-256 do APK local assinado `1.2.1`: `BB34BDD7ADA2B22AA86D1CCCABFBF0FC13F9133F08BA97FD8294526867F81EC2`.
- Certificado SHA-256 do APK local `1.2.1` igual ao APK publicado `1.2.0`: `9973be9b9b856ad46ed3e16eaa4b83d365444a2844fa5409652e7ddc70120b3f`.

## Testes

- `:app:testDebugUnitTest`: 71 testes aprovados, 0 falhas e 0 erros.
- O conjunto existente de testes de download SHA-256 continua incluido na suite unitario.
- `:app:copyReleaseApk`: aprovado; gera o APK Release assinado com o nome canonico.
- APK assinavel verificado com APK Signature Schemes v1 e v2.
- Metadados do APK corrigido:
  - `applicationId`: `br.com.adalton.aviso.bateria`
  - `versionCode`: `1002001`
  - `versionName`: `1.2.1`
- SHA-256 da build corrigida: `BB34BDD7ADA2B22AA86D1CCCABFBF0FC13F9133F08BA97FD8294526867F81EC2`

## Resultado do teste ponta a ponta

- Consulta publica da API: aprovado.
- Identificacao do asset versionado: aprovado por teste unitario.
- Download direto do asset publicado: aprovado.
- Validacao SHA-256: aprovado.
- Build Release: aprovado.
- Instalacao em Android fisico ou emulador conectado: nao executada nesta etapa porque nao havia dispositivo Android conectado.
- Nenhuma Release ou tag nova foi criada ou publicada.

## Evidencia e logcat

Para confirmar a excecao no dispositivo quando estiver conectado:

```powershell
adb logcat -c
adb logcat -v threadtime -s UpdateCheckWorker:W
```

Com o segundo comando em execucao, tocar em Atualizar e aguardar o resultado. O `IOException` e o stack trace sao registrados com a tag `UpdateCheckWorker`. Nenhuma linha do Logcat foi obtida nesta sessao.
