# Plano de testes

## Ambiente

- Windows 11; JDK Temurin 17.
- Gradle Wrapper 8.13; Android Gradle Plugin 8.13.2.
- Android SDK Platform 36, Build Tools 35.0.0/36.0.0.
- AVD `Medium_Phone_API_37.0` disponível para testes instrumentados.
- Nenhum telefone/carregador físico conectado para esta execução.

## Seleção e execução

| Grupo | Escopo | Ferramenta | Evidência |
|---|---|---|---|
| Unidade/domínio | Estados, limites, duplicidade, fila e falhas TTS simuladas | JUnit | `testDebugUnitTest` |
| Preferências | Defaults, isolação, clamps e reload | JUnit + Robolectric | `testDebugUnitTest` |
| Interface | Controles, labels e persistência de interação | AndroidX Test + Espresso | `connectedDebugAndroidTest` |
| Ciclo de vida | Receiver BOOT_COMPLETED e serviço em foreground | ADB + reinicialização de AVD API 37 | `evidencias/avd-api37-boot-receiver-retest.txt` |
| Estático | Manifesto, recursos, práticas e acessibilidade básica | `lintDebug`, `lintRelease` | Relatórios Lint Debug/Release |
| Compilação | Código/recursos Debug, Kotlin Release e fontes dos testes | Gradle | `testDebugUnitTest`, `connectedDebugAndroidTest`, `compileReleaseKotlin` |
| Manual físico | Conectar/desconectar, áudio, tela bloqueada e reboot | Aparelho Android | Registro manual futuro |

## Exploração manual proposta

1. Ativar monitoramento e permitir notificações; verificar notificação persistente.
2. Tocar em “Testar” em cada uma das quatro linhas e contar o áudio conforme a configuração.
3. Alterar cada repetição de modo independente; sair e reabrir o aplicativo.
4. Alterar o limite para mínimo, máximo e valor intermediário; confirmar o valor exibido.
5. Com o telefone em repouso, conectar/desconectar o carregador e registrar imediatamente se o áudio esperado ocorreu uma única vez.
6. Desligar a tela, repetir as transições e manter o telefone bloqueado; registrar restrições do fabricante.
7. Testar queda até o limite, permanência abaixo dele, recuperação acima e nova queda.
8. Testar ciclo abaixo de 100%, carga completa, permanência em 100% e um novo ciclo.
9. Reiniciar com monitoramento ativo/inativo; confirmar retomada somente no estado habilitado.
10. Desabilitar notificações ou remover dados de voz `pt-BR` apenas em ambiente controlado e registrar o feedback.

Nenhum passo físico acima é marcado como executado sem aparelho e evidência.

## Critérios de saída

- Suíte unitária sem falhas.
- Android Lint Debug e Release sem erros/avisos.
- Compilação Debug e compilação de testes instrumentados bem-sucedidas.
- A compilação de fontes Release passa sem executar `assembleRelease` ou produzir APK Release.
- Cada limitação física identificada como bloqueada/não executada.
- Defeitos reproduzíveis registrados e retestados.
