# Aviso de Bateria

Aplicativo Android nativo que acompanha o estado da bateria e reproduz alertas por voz em português brasileiro. O projeto também registra uma estratégia de QA com testes unitários, testes instrumentados e procedimentos manuais verificáveis.

> Projeto pessoal de desenvolvimento e prática de Quality Assurance. Não representa experiência profissional declarada.

## Funcionalidades

- Detecta conexão e desconexão do carregador.
- Alerta sobre bateria fraca, com limite ajustável entre 5% e 95%.
- Alerta quando a bateria chega a 100% durante o carregamento.
- Reproduz quatro frases exatas por TextToSpeech (`pt-BR`).
- Permite ativar cada alerta individualmente e configurar de 1 a 5 repetições.
- Permite ajustar o intervalo entre repetições, de 1 a 30 segundos.
- Mantém as preferências entre execuções.
- Usa fila única de voz para serializar alertas e reduzir duplicidades.
- Executa monitoramento opcional por serviço em primeiro plano e tenta retomá-lo após reinicialização.
- Mostra nível em indicador circular animado, estado de carga e, quando enviados pelo Android, temperatura, tensão e tecnologia da bateria, com horário da leitura.
- Oferece seis paletas predefinidas (Grafite e azul, Floresta, Oceano, Roxo, Âmbar e Claro), com amostras e preferência persistente.
- Reúne versão instalada, estado do monitoramento, resultado/horário da última consulta, progresso e histórico na Central de informações.
- Consulta atualizações estáveis pelo GitHub Releases; permite cancelar downloads e valida tamanho, SHA-256, applicationId, versão e assinatura antes de abrir o instalador oficial.
- Permite adiar a atualização; a instalação sempre depende da confirmação do usuário no Android.

## Tecnologias

- Kotlin, Android SDK (compile/target API 36), minSdk 23.
- Gradle Wrapper 8.13, Android Gradle Plugin 8.13.2, Java 17.
- AndroidX Core/AppCompat, Material Components.
- AndroidX WorkManager para a verificação periódica de versões.
- JUnit 4, Robolectric, AndroidX Test, Espresso e Gradle.
- ADB para instalação, diagnóstico e validação em emulador ou dispositivo.

Playwright não é utilizado: não há interface web neste aplicativo.

## Arquitetura

`MainActivity` apresenta o estado e configurações. `AppPreferences` persiste preferências. `BatteryReadingParser` valida o nível e lê conexão exclusivamente do extra físico `EXTRA_PLUGGED`; `BatteryStateMachine` é uma regra de domínio pura para transições e disparo único. `BatteryMonitorService` recebe mudanças do sistema, mantém o serviço em primeiro plano e encaminha alertas. `SpeechManager` centraliza TextToSpeech e a fila serial, valida o idioma e reporta erros. `BootReceiver` tenta restaurar monitoramento se o usuário o deixou ativo.

```text
app/src/main/java/br/com/adalton/aviso/bateria/
  MainActivity.kt
  AppPreferences.kt
  BatteryReadingParser.kt
  BatteryStateMachine.kt
  BatteryMonitorService.kt
  SpeechManager.kt
  SpeechPlaybackQueue.kt
  BootReceiver.kt
  AlertType.kt
```

## Configuração e execução

Requisitos: JDK 17 e Android SDK com Platform 36 e Build Tools 35 ou compatíveis. O caminho local do SDK é guardado em `local.properties` (ignorado pelo Git). Para outro computador, ajuste `sdk.dir` ao caminho do SDK local.

```powershell
.\gradlew.bat testDebugUnitTest lintDebug
.\gradlew.bat assembleDebug
```

Para executar os testes instrumentados, conecte um dispositivo/emulador com depuração USB habilitada:

```powershell
.\gradlew.bat connectedDebugAndroidTest
```

Os comandos de build podem criar artefatos temporários em `app/build/`.

## Atualização e distribuição

O aplicativo consulta `https://api.github.com/repos/Adalton01/bateria-app/releases/latest` ao abrir e agenda uma verificação periódica diária. Novos Releases estáveis devem anexar o asset `bateria-app.apk`; o GitHub deve fornecer o digest SHA-256 do asset. Para compatibilidade com Releases antigos, o atualizador também reconhece APKs com nomes versionados. O link permanente de download é:

`https://github.com/Adalton01/bateria-app/releases/latest/download/bateria-app.apk`

O fluxo do aplicativo não instala silenciosamente: valida o APK e encaminha-o ao instalador oficial do Android, que solicita a confirmação do usuário. Em Android 8 ou superior, o sistema pode solicitar que o usuário permita instalações iniciadas por este aplicativo.

### Instalar pelo GitHub Releases

1. Abra a página pública de [Releases](https://github.com/Adalton01/bateria-app/releases) no Android e baixe `bateria-app.apk` do Release mais recente.
2. Abra o APK pela notificação de download ou pelo gerenciador de arquivos.
3. Se solicitado, permita temporariamente a instalação de aplicativos para o navegador ou gerenciador de arquivos usado.
4. Revise o pedido do instalador oficial do Android e confirme a instalação.

Não desinstale uma versão existente para atualizá-la. Uma atualização válida usa o mesmo pacote e certificado de assinatura e preserva os dados do aplicativo. Se o Android indicar incompatibilidade de assinatura, cancele a instalação e obtenha o APK somente pela página oficial de Releases.

## Compatibilidade e permissões do Android

O `minSdk` é 23. Em Android 8+ (API 26), a instalação de fontes desconhecidas é uma permissão por aplicativo e o usuário precisa habilitá-la nas configurações do sistema. Em Android 13+ (API 33), a permissão de notificações é solicitada em tempo de execução; se negada, o Android pode ocultar a notificação do serviço. A partir do Android 14 (API 34), o serviço declara o tipo `specialUse` e sua permissão correspondente. WorkManager respeita as restrições de conectividade e execução em segundo plano do sistema.

O receptor de boot tenta iniciar o monitoramento se a preferência estiver ativa, mas o sistema ou o fabricante pode atrasar ou bloquear esse início. Um force-stop deliberado pelo usuário impede a retomada até o aplicativo ser aberto novamente; não há promessa de execução contra force-stop ou encerramento imposto pelo sistema. O Android também controla o estilo visual da notificação: o app pode fornecer uma cor de destaque, mas não forçar cores de texto/fundo. Permissões negadas e restrições de economia de bateria podem limitar recursos.

O workflow [`release.yml`](.github/workflows/release.yml) é acionado ao enviar uma tag `vMAJOR.MINOR.PATCH`, valida que o `versionCode` calculado cresce em relação às tags semânticas existentes, constrói o APK assinado, verifica a assinatura e cria um GitHub Release anexando `bateria-app.apk`. A fórmula é `MAJOR * 1000000 + MINOR * 1000 + PATCH`; cada componente deve estar entre 0 e 999.

**A chave de produção foi criada e está armazenada fora do repositório.** Nunca adicione a keystore, cópias de recuperação ou senhas ao Git. Não distribua um APK Release construído sem assinatura de produção. Para gerar localmente o APK assinado com o nome canônico, forneça as variáveis de ambiente `RELEASE_KEYSTORE_PATH`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS` e `RELEASE_KEY_PASSWORD` antes de executar `.\gradlew.bat :app:copyReleaseApk`. O artefato será criado em `app/build/outputs/canonical/release/bateria-app.apk`, separado dos outputs gerenciados pelo Android Gradle Plugin. Para o workflow, configure os Secrets do repositório `RELEASE_KEYSTORE_BASE64`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS` e `RELEASE_KEY_PASSWORD`. `RELEASE_KEYSTORE_BASE64` deve conter a codificação Base64 da keystore de produção; não gere uma chave substituta para atualizações destinadas aos mesmos usuários. O workflow só poderá gerar o asset público depois que esses Secrets estiverem configurados e uma Release for concluída com sucesso.

### Backup e recuperação da assinatura

Mantenha uma cópia da keystore em mídia criptografada e offline, separada do computador principal. Guarde alias e senhas em um gerenciador de senhas independente, com recuperação própria; não armazene a senha junto da keystore nem no repositório. Um arquivo de credenciais protegido por DPAPI só pode ser recuperado pelo perfil Windows correspondente e não substitui esse backup portátil.

Para recuperar em outro computador, restaure a keystore e as credenciais pelo meio seguro de backup, configure-as apenas no ambiente local de build e confira o fingerprint do certificado contra a identidade de produção antes de gerar qualquer APK. Se não for possível recuperar a keystore e suas senhas, não publique uma chave substituta como atualização: o Android a tratará como outro assinante.

Preserve o mesmo `applicationId` (`br.com.adalton.aviso.bateria`) e o mesmo certificado de assinatura em todas as versões. Perder ou substituir a chave impede a atualização sobre as instalações assinadas com o certificado anterior. O workflow não será executado até que uma tag `vMAJOR.MINOR.PATCH` seja enviada ao GitHub; essa tag inicia o build e, se ele for aprovado, cria a Release pública.

## QA

Documentação, casos e cenários estão em [`docs/qa/`](docs/qa/):

- [Estratégia de testes](docs/qa/estrategia-de-testes.md)
- [Plano de testes](docs/qa/plano-de-testes.md)
- [Casos de teste](docs/qa/casos-de-teste.md)
- [Cenários BDD](docs/qa/cenarios-bdd.md)
- [Relatório de testes](docs/qa/relatorio-de-testes.md)
- [Defeitos registrados](docs/qa/bugs/)
- [Evidências](docs/qa/evidencias/)

Os resultados documentados distinguem testes unitários, testes instrumentados em emulador e validações físicas. Uma aprovação de regra de domínio não é apresentada como prova de áudio ou funcionamento físico.

As validações funcionais foram executadas em etapas anteriores do projeto. Consulte o relatório para os resultados registrados e limites pendentes; não interprete a existência de testes ou configurações como evidência de uma validação que não foi executada.

## Resultado de validação

Consulte o [relatório de execução](docs/qa/relatorio-de-testes.md), que registra comandos, contagens reais, defeitos corrigidos e validações pendentes. Não há evidência de testes físicos anexada.

## Limitações conhecidas

- TextToSpeech depende de um mecanismo instalado e de dados de voz `pt-BR` disponíveis no aparelho. O aplicativo informa/loga a falha, mas não instala dados de voz.
- Android 13+ pode ocultar notificações se a permissão for negada. O usuário é avisado; a apresentação do aviso do serviço também depende das configurações de notificação do sistema.
- O Android, fabricantes e modos de economia podem interromper serviços e atrasar eventos. O usuário deve permitir notificações e revisar otimizações de bateria do fabricante.
- `specialUse` é o tipo de Foreground Service usado porque o monitoramento contínuo não se enquadra nos tipos especializados existentes. Distribuição pela Play Store requer justificativa/declaracão conforme a política vigente.
- Retomada após boot ocorre quando o Android entrega `BOOT_COMPLETED`, normalmente após desbloqueio do usuário; force-stop impede a retomada até abrir o aplicativo novamente.
- No AVD API 37, o receiver recebeu `BOOT_COMPLETED` e iniciou o serviço em foreground, mas houve atraso observado de aproximadamente 1 min 15 s. Reboot físico e diferenças entre fabricantes continuam pendentes.
- O funcionamento com tela apagada, áudio real e restrições OEM precisa ser aprovado em aparelho físico. API 23 também não foi exercitada.

## Melhorias futuras

- Validar manualmente em diferentes aparelhos e registrar evidências reais.
- Avaliar migração de preferências para DataStore caso os requisitos cresçam.
- Acrescentar testes instrumentados para rotação, reinício do processo e estados de permissão.
- Verificar requisitos Play Store para o tipo `specialUse` antes de uma publicação futura.
