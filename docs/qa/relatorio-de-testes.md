# Relatório final de execução de QA

## Ambiente e escopo

- Windows, JDK 17, Gradle Wrapper 8.13, Android Gradle Plugin 8.13.2.
- Android SDK Platform 36; projeto com `compileSdk`/`targetSdk` 36 e `minSdk` 23.
- AVD `Medium_Phone_API_37.0`; nenhum aparelho físico conectado.
- Foram executados os testes unitários, Lint, compilação de fontes Release sem empacotar Release, Espresso no AVD e uma simulação de transições de bateria via ADB.
- As simulações ADB não representam conexão de carregador, áudio audível ou teste em telefone real.

## Resumo quantitativo

### Casos documentados

| Planejados | Executados/aprovados | Reprovados | Bloqueados | Não executados |
|---:|---:|---:|---:|---:|
| 20 | 16 | 0 | 3 | 1 |

CT-010 passou em reinicialização do AVD, mas o reboot físico permanece pendente. Os 3 bloqueados para validação em aparelho são CT-011, CT-012 e CT-020. CT-013 não foi executado como teste de integração com engine Android indisponível; suas regras têm cobertura unitária com engine falso. Consulte [casos-de-teste.md](casos-de-teste.md) para os resultados por caso.

### Execuções automatizadas e estáticas

| Suíte/verificação | Planejados | Executados | Aprovados | Reprovados | Bloqueados | Não executados |
|---|---:|---:|---:|---:|---:|---:|
| JUnit/Robolectric | 39 | 39 | 39 | 0 | 0 | 0 |
| AndroidX Test/Espresso no AVD API 37 | 1 | 1 | 1 | 0 | 0 | 0 |
| Android Lint (`lintDebug`, `lintRelease`) | 2 | 2 | 2 | 0 | 0 | 0 |
| Build/compilação | 1 regressão Gradle | 1 | 1 | 0 | 0 | 0 |
| Transições ADB simuladas | 1 sequência | 1 | 1 | 0 | 0 | 0 |

`BUILD SUCCESSFUL` para `testDebugUnitTest lintDebug lintRelease compileReleaseKotlin connectedDebugAndroidTest`, repetido após ajustar o receiver de boot para `exported=false`. Os relatórios Lint Debug e Release registraram zero erros, avisos ou issues. A compilação Debug, a compilação Kotlin Release e o teste instrumentado passaram. A tarefa instrumentada montou APKs Debug temporários para instalação no AVD. Não foi executado `assembleRelease` nem gerado APK Release.

## Validação das transições via ADB

Sequência observada no AVD API 37: baseline desconectada em 50%, conectar, desconectar, atingir 20%, reduzir para 19%, reconectar e carregar até 100%. O log registrou:

- 2 alertas `CONNECTED`, cada um com 2 repetições configuradas.
- 1 alerta `DISCONNECTED`, com 2 repetições configuradas.
- 1 alerta `LOW_BATTERY` em 20%; nenhuma repetição ao reduzir para 19%.
- 1 alerta `FULL_BATTERY` em 100% conectado.

O estado de bateria do AVD foi restaurado ao final da simulação. Evidência: [avd-api37-battery-events-retest.txt](evidencias/avd-api37-battery-events-retest.txt). Isso valida integração com broadcasts simulados, não hardware.

## Receiver de boot e serviço em foreground

Após instalar e abrir o app no AVD API 37, reiniciamos o emulador com `adb reboot`. O broadcast `BOOT_COMPLETED` foi entregue pelo sistema ao receiver, e `BatteryMonitorService` entrou em foreground com a notificação persistente no canal `battery_monitor`. A entrega observada ocorreu com atraso de aproximadamente 1 min 15 s após o boot; portanto, não se afirma retomada imediata. Evidência: [avd-api37-boot-receiver-retest.txt](evidencias/avd-api37-boot-receiver-retest.txt). Isso não substitui reboot em telefone físico nem valida políticas de fabricantes.

## TextToSpeech

O AVD registrou uma falha de inicialização `TextToSpeech` com status `-1` em uma execução anterior. Em execução posterior, o serviço Google TTS conectou; durante a sequência final não houve erro de voz nos logs do serviço. A causa da falha inicial não foi confirmada e o cenário controlado sem mecanismo/dados `pt-BR` não foi executado. A síntese/logs não comprovam que o som foi audível: CT-013 e a validação de áudio real permanecem pendentes.

## Defeitos e retestes

Os seis defeitos anteriores (BUG-001 a BUG-006) foram revisados; as evidências de reteste constam em cada registro. Esta auditoria acrescentou BUG-007 (recuperação de falha TTS) e BUG-008 (insets Android recente), retestados por cinco casos unitários de SpeechManager, compilação, Lint e Espresso. O status -1 histórico do TextToSpeech foi tratado com retry/timeout, mas sua causa real não foi reproduzida de forma controlada.

- Defeitos de código corrigidos nesta auditoria: BUG-007 e BUG-008; seus limites de validação estão explícitos nos registros.
- Risco não resolvido: a causa do status -1 do mecanismo TTS no AVD não foi confirmada; a recuperação foi testada com fake, não induzindo falha no engine Android.
- Não há evidência inventada ou registro de teste físico executado.

## Evidências

- [Eventos de bateria simulados](evidencias/avd-api37-battery-events-retest.txt).
- [Reteste de boot e serviço foreground no AVD](evidencias/avd-api37-boot-receiver-retest.txt).
- [Captura da interface no AVD](evidencias/ui-avd-api37.png).
- [Captura anterior ao reparo de controles duplicados](evidencias/bug-005-duplicated-controls-avd-api37.png).
- Não foi mantida uma captura visual final: a tentativa posterior mostrou diálogo de ANR do System UI no AVD. O teste Espresso final passou, mas a inspeção visual final ficou inconclusiva.
- Relatórios Gradle/Lint e XMLs de teste disponíveis em `app/build/reports/` e `app/build/test-results/` no ambiente local.

## Pendências e limitações

- Testar conexão/desconexão com carregador físico e confirmar áudio audível em português brasileiro.
- Testar com tela bloqueada, Doze/economia de bateria e políticas de fabricantes diferentes.
- Validar retomada após reinicialização física e monitoramento desativado após reboot; o AVD só confirmou retomada com configuração ativa.
- Testar instalação e fluxo de execução em Android API 23; este ambiente só tem o AVD API 37.
- Reproduzir de forma controlada a inicialização TTS indisponível em mecanismo Android real e conferir o feedback da interface.
- Repetir inspeção visual em AVD estável ou aparelho; o System UI entrou em ANR após reinicialização durante esta auditoria.
- `specialUse`, permissões de notificação e boot podem ter comportamentos diferentes conforme OS/OEM; força-stop impede retomada automática até o usuário abrir o app.

## Situação da entrega

- Compilação e verificações realizadas: aprovadas.
- Configuração Release (minificação/remoção de recursos) presente; compilação Kotlin Release e Lint Release passaram. `assembleRelease` não foi executado.
- Nenhum APK Release foi gerado.
- Não houve commit, push ou publicação.
